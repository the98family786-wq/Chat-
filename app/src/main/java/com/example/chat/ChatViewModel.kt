package com.example.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.database.ScheduledMessageEntity
import com.example.firebase.Chat
import com.example.firebase.ChatFolder
import com.example.firebase.ChatMessage
import com.example.firebase.MessageType
import com.example.firebase.UiState
import com.example.firebase.UserProfile
import com.example.firebase.UserSettings
import com.example.firebase.unwrapFirestoreMessage
import com.example.utils.TranslationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatRoomUiState(
    val chat: Chat? = null,
    val messages: List<ChatMessage> = emptyList(),
    val scheduledMessages: List<ScheduledMessageEntity> = emptyList(),
    val replyingTo: ChatMessage? = null,
    val editingMessage: ChatMessage? = null,
    val forwardingMessage: ChatMessage? = null,
    val translations: Map<String, String> = emptyMap(),
    val isUploadingMedia: Boolean = false,
    val searchQuery: String = "",
    val feedbackMessage: String? = null
)

class ChatViewModel(
    private val context: Context,
    private val currentUserId: String,
    private val repository: ChatRepository = ChatRepository(context)
) : ViewModel() {

    val chatsState: StateFlow<UiState<List<Chat>>> = repository.observeChats(currentUserId)
        .map<List<Chat>, UiState<List<Chat>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException && error.cause == null) throw error
            emit(UiState.Error(error.unwrapFirestoreMessage("Failed to load chats")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val folders: StateFlow<List<ChatFolder>> = repository.observeFolders(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userSettings: StateFlow<UserSettings?> = repository.observeUserSettings(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val starredMessages: StateFlow<List<ChatMessage>> = repository.observeStarredMessages(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mediaMessages: StateFlow<List<ChatMessage>> = repository.observeUserMediaMessages(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _roomState = MutableStateFlow(ChatRoomUiState())
    val roomState: StateFlow<ChatRoomUiState> = _roomState.asStateFlow()

    private var chatJob: Job? = null
    private var messagesJob: Job? = null
    private var scheduledJob: Job? = null
    private var typingDebounceJob: Job? = null

    fun openChatRoom(chatId: String) {
        chatJob?.cancel()
        messagesJob?.cancel()
        scheduledJob?.cancel()
        _roomState.value = ChatRoomUiState()

        chatJob = viewModelScope.launch {
            repository.observeChat(chatId)
                .catch { }
                .collect { chat -> _roomState.update { it.copy(chat = chat) } }
        }
        messagesJob = viewModelScope.launch {
            repository.observeMessages(chatId, currentUserId)
                .catch { error ->
                    _roomState.update { it.copy(feedbackMessage = error.unwrapFirestoreMessage("Unable to load messages")) }
                }
                .collect { msgs ->
                    _roomState.update { it.copy(messages = msgs) }
                    val chat = _roomState.value.chat
                    if (chat != null) {
                        repository.markMessagesAsRead(chat, msgs)
                    }
                }
        }
        scheduledJob = viewModelScope.launch {
            repository.observeScheduledMessages(chatId).collect { scheduled ->
                _roomState.update { it.copy(scheduledMessages = scheduled) }
            }
        }
    }

    fun onTypingChanged(chatId: String, text: String) {
        typingDebounceJob?.cancel()
        if (text.isNotBlank()) {
            viewModelScope.launch { repository.setTypingStatus(chatId, true) }
            typingDebounceJob = viewModelScope.launch {
                delay(2500L)
                repository.setTypingStatus(chatId, false)
            }
        } else {
            viewModelScope.launch { repository.setTypingStatus(chatId, false) }
        }
    }

    fun sendTextOrSaveEdit(senderName: String, text: String) {
        val state = _roomState.value
        val chat = state.chat ?: return
        val editing = state.editingMessage
        viewModelScope.launch {
            repository.setTypingStatus(chat.id, false)
            if (editing != null) {
                repository.editMessage(editing.id, text)
                    .onSuccess { _roomState.update { it.copy(editingMessage = null) } }
                    .onFailure { e -> _roomState.update { it.copy(feedbackMessage = e.localizedMessage) } }
            } else {
                repository.sendTextMessage(chat, senderName, text, replyTo = state.replyingTo)
                    .onSuccess { _roomState.update { it.copy(replyingTo = null) } }
                    .onFailure { e -> _roomState.update { it.copy(feedbackMessage = e.localizedMessage) } }
            }
        }
    }

    fun sendMedia(senderName: String, uri: Uri, type: MessageType, fileName: String, durationSeconds: Long = 0L) {
        val chat = _roomState.value.chat ?: return
        viewModelScope.launch {
            _roomState.update { it.copy(isUploadingMedia = true) }
            repository.uploadAndSendMediaMessage(chat, senderName, uri, type, fileName, durationSeconds = durationSeconds)
                .onFailure { e -> _roomState.update { it.copy(feedbackMessage = e.localizedMessage ?: "Upload failed") } }
            _roomState.update { it.copy(isUploadingMedia = false) }
        }
    }

    fun sendPoll(senderName: String, question: String, options: List<String>) {
        val chat = _roomState.value.chat ?: return
        viewModelScope.launch {
            repository.sendPollMessage(chat, senderName, question, options)
                .onFailure { e -> _roomState.update { it.copy(feedbackMessage = e.localizedMessage) } }
        }
    }

    fun sendEvent(senderName: String, title: String, location: String, epochMillis: Long) {
        val chat = _roomState.value.chat ?: return
        viewModelScope.launch {
            repository.sendEventMessage(chat, senderName, title, location, epochMillis)
                .onFailure { e -> _roomState.update { it.copy(feedbackMessage = e.localizedMessage) } }
        }
    }

    fun votePoll(messageId: String, option: String) {
        viewModelScope.launch { repository.votePoll(messageId, option) }
    }

    fun scheduleMessage(senderName: String, text: String, delayMinutes: Long) {
        val chat = _roomState.value.chat ?: return
        viewModelScope.launch {
            repository.scheduleMessage(chat, senderName, text, delayMinutes)
                .onSuccess {
                    _roomState.update { it.copy(feedbackMessage = "Scheduled for $delayMinutes min from now") }
                }
                .onFailure { e ->
                    _roomState.update { it.copy(feedbackMessage = e.localizedMessage) }
                }
        }
    }

    fun cancelScheduledMessage(scheduleId: String) {
        viewModelScope.launch { repository.cancelScheduledMessage(scheduleId) }
    }

    fun setReplyingTo(message: ChatMessage?) {
        _roomState.update { it.copy(replyingTo = message, editingMessage = null) }
    }

    fun setEditingMessage(message: ChatMessage?) {
        _roomState.update { it.copy(editingMessage = message, replyingTo = null) }
    }

    fun setForwardingMessage(message: ChatMessage?) {
        _roomState.update { it.copy(forwardingMessage = message) }
    }

    fun forwardMessageToChat(targetChat: Chat, senderName: String, message: ChatMessage) {
        viewModelScope.launch {
            val content = message.text.ifBlank { message.mediaUrl }
            repository.sendTextMessage(
                chat = targetChat,
                senderName = senderName,
                text = content,
                forwardedFrom = message.senderName
            ).onSuccess {
                _roomState.update { it.copy(forwardingMessage = null, feedbackMessage = "Message forwarded") }
            }
        }
    }

    fun deleteForEveryone(messageId: String) {
        viewModelScope.launch { repository.deleteMessageForEveryone(messageId) }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch { repository.toggleReaction(message, emoji) }
    }

    fun toggleStar(message: ChatMessage) {
        viewModelScope.launch { repository.toggleStarMessage(message) }
    }

    fun togglePin(message: ChatMessage) {
        val chatId = _roomState.value.chat?.id ?: return
        viewModelScope.launch { repository.togglePinMessage(chatId, message) }
    }

    fun setDisappearingTimer(seconds: Long) {
        val chatId = _roomState.value.chat?.id ?: return
        viewModelScope.launch {
            repository.setDisappearingTimer(chatId, seconds)
                .onSuccess {
                    val label = if (seconds == 0L) "Off" else "${seconds / 3600}h"
                    _roomState.update { it.copy(feedbackMessage = "Disappearing messages: $label") }
                }
        }
    }

    fun translateMessage(message: ChatMessage, targetLang: String) {
        viewModelScope.launch {
            _roomState.update { it.copy(feedbackMessage = "Translating...") }
            TranslationManager.translateText(message.text, targetLang)
                .onSuccess { translated ->
                    _roomState.update { state ->
                        state.copy(
                            translations = state.translations + (message.id to translated),
                            feedbackMessage = null
                        )
                    }
                }
                .onFailure { e ->
                    _roomState.update {
                        it.copy(feedbackMessage = e.localizedMessage ?: "Translation model unavailable")
                    }
                }
        }
    }

    fun updateRoomSearchQuery(query: String) {
        _roomState.update { it.copy(searchQuery = query) }
    }

    fun clearFeedback() {
        _roomState.update { it.copy(feedbackMessage = null) }
    }

    fun toggleArchiveChat(chatId: String, currentlyArchived: Boolean) {
        viewModelScope.launch { repository.toggleArchiveChat(currentUserId, chatId, currentlyArchived) }
    }

    fun createFolder(name: String, chatIds: List<String>) {
        viewModelScope.launch { repository.createFolder(currentUserId, name, chatIds) }
    }

    class Factory(
        private val context: Context,
        private val currentUserId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(context.applicationContext, currentUserId) as T
        }
    }
}
