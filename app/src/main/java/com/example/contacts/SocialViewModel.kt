package com.example.contacts

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.firebase.AppNotification
import com.example.firebase.BlockedUser
import com.example.firebase.Community
import com.example.firebase.FriendRequest
import com.example.firebase.Group
import com.example.firebase.StatusPrivacy
import com.example.firebase.StatusType
import com.example.firebase.StatusUpdate
import com.example.firebase.UserProfile
import com.example.groups.GroupAndCommunityRepository
import com.example.notifications.NotificationsRepository
import com.example.status.StatusRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SocialActionState(
    val searchResults: List<UserProfile> = emptyList(),
    val isSearching: Boolean = false,
    val isPostingStatus: Boolean = false,
    val feedback: String? = null
)

class SocialViewModel(
    private val currentUserId: String,
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupRepo: GroupAndCommunityRepository = GroupAndCommunityRepository(),
    private val statusRepo: StatusRepository = StatusRepository(),
    private val notificationsRepo: NotificationsRepository = NotificationsRepository()
) : ViewModel() {

    val directoryUsers: StateFlow<List<UserProfile>> = contactsRepository.observeDirectoryUsers(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendRequests: StateFlow<List<FriendRequest>> = contactsRepository.observeFriendRequests(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUsers: StateFlow<List<BlockedUser>> = contactsRepository.observeBlockedUsers(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val groups: StateFlow<List<Group>> = groupRepo.observeGroups(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val communities: StateFlow<List<Community>> = groupRepo.observeCommunities(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val statuses: StateFlow<List<StatusUpdate>> = statusRepo.observeActiveStatuses(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> = notificationsRepo.observeNotifications(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _actionState = MutableStateFlow(SocialActionState())
    val actionState: StateFlow<SocialActionState> = _actionState.asStateFlow()

    init {
        viewModelScope.launch {
            notificationsRepo.syncCurrentFcmToken()
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(isSearching = true) }
            contactsRepository.searchUsers(query, currentUserId)
                .onSuccess { list -> _actionState.update { it.copy(searchResults = list, isSearching = false) } }
                .onFailure { e -> _actionState.update { it.copy(isSearching = false, feedback = e.localizedMessage) } }
        }
    }

    fun openDirectChat(currentUser: UserProfile, peer: UserProfile, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            contactsRepository.getOrCreateDirectChat(currentUser, peer)
                .onSuccess { chatId -> onChatReady(chatId) }
                .onFailure { e -> _actionState.update { it.copy(feedback = e.localizedMessage) } }
        }
    }

    fun openDirectChatByUid(currentUser: UserProfile, peerUidOrCode: String, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            val peer = contactsRepository.findUserByIdOrCode(peerUidOrCode)
            if (peer != null) {
                openDirectChat(currentUser, peer, onChatReady)
            } else {
                _actionState.update { it.copy(feedback = "User profile not found") }
            }
        }
    }

    fun sendFriendRequest(currentUser: UserProfile, target: UserProfile) {
        viewModelScope.launch {
            contactsRepository.sendFriendRequest(currentUser, target)
                .onSuccess { _actionState.update { it.copy(feedback = "Friend request sent to @${target.username}") } }
                .onFailure { e -> _actionState.update { it.copy(feedback = e.localizedMessage) } }
        }
    }

    fun respondToFriendRequest(requestId: String, accept: Boolean) {
        viewModelScope.launch {
            contactsRepository.respondToFriendRequest(requestId, accept)
        }
    }

    fun blockUser(target: UserProfile) {
        viewModelScope.launch {
            contactsRepository.blockUser(target)
                .onSuccess { _actionState.update { it.copy(feedback = "${target.displayName} blocked") } }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch { contactsRepository.unblockUser(blockedUid) }
    }

    fun toggleFavourite(targetUid: String, isCurrentlyFav: Boolean) {
        viewModelScope.launch { contactsRepository.toggleFavourite(currentUserId, targetUid, isCurrentlyFav) }
    }

    fun createGroup(name: String, description: String, memberUids: List<String>, creatorName: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            groupRepo.createGroup(name, description, memberUids, creatorName)
                .onSuccess { chatId -> onCreated(chatId) }
                .onFailure { e -> _actionState.update { it.copy(feedback = e.localizedMessage) } }
        }
    }

    fun createCommunity(name: String, description: String, creatorName: String, onCreated: () -> Unit = {}) {
        viewModelScope.launch {
            groupRepo.createCommunity(name, description, creatorName)
                .onSuccess {
                    _actionState.update { it.copy(feedback = "Community created") }
                    onCreated()
                }
                .onFailure { e -> _actionState.update { it.copy(feedback = e.localizedMessage) } }
        }
    }

    fun addGroupToCommunity(communityId: String, group: Group) {
        viewModelScope.launch {
            groupRepo.addGroupToCommunity(communityId, group)
                .onSuccess { _actionState.update { it.copy(feedback = "Added ${group.name} to community") } }
        }
    }

    fun toggleGroupAdmin(group: Group, targetUid: String, makeAdmin: Boolean) {
        viewModelScope.launch { groupRepo.toggleGroupAdmin(group, targetUid, makeAdmin) }
    }

    fun toggleAnnouncementOnly(group: Group) {
        viewModelScope.launch { groupRepo.toggleAnnouncementOnly(group) }
    }

    fun postTextStatus(author: UserProfile, text: String, hex: String, privacy: StatusPrivacy) {
        viewModelScope.launch {
            _actionState.update { it.copy(isPostingStatus = true) }
            val contactIds = directoryUsers.value.map { it.userId }
            statusRepo.postTextStatus(author, text, hex, privacy, contactIds)
                .onSuccess { _actionState.update { it.copy(isPostingStatus = false, feedback = "Status published") } }
                .onFailure { e -> _actionState.update { it.copy(isPostingStatus = false, feedback = e.localizedMessage) } }
        }
    }

    fun postMediaStatus(author: UserProfile, uri: Uri, type: StatusType, caption: String, privacy: StatusPrivacy) {
        viewModelScope.launch {
            _actionState.update { it.copy(isPostingStatus = true) }
            val contactIds = directoryUsers.value.map { it.userId }
            statusRepo.postMediaStatus(author, uri, type, caption, privacy, contactIds)
                .onSuccess { _actionState.update { it.copy(isPostingStatus = false, feedback = "Media status published") } }
                .onFailure { e -> _actionState.update { it.copy(isPostingStatus = false, feedback = e.localizedMessage) } }
        }
    }

    fun markStatusViewed(status: StatusUpdate) {
        viewModelScope.launch { statusRepo.markViewed(status) }
    }

    fun replyToStatus(currentUser: UserProfile, status: StatusUpdate, replyText: String) {
        viewModelScope.launch {
            statusRepo.replyToStatus(currentUser, status, replyText)
                .onSuccess { _actionState.update { it.copy(feedback = "Reply sent to ${status.authorName}") } }
                .onFailure { e -> _actionState.update { it.copy(feedback = e.localizedMessage) } }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { notificationsRepo.markAsRead(id) }
    }

    fun clearFeedback() {
        _actionState.update { it.copy(feedback = null) }
    }

    class Factory(private val currentUserId: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SocialViewModel(currentUserId) as T
        }
    }
}
