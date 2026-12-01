package com.example.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.firebase.CallType
import com.example.firebase.Chat
import com.example.firebase.ChatMessage
import com.example.firebase.ChatType
import com.example.firebase.MessageType
import com.example.firebase.UserProfile
import com.example.ui.components.ChatWallpaperBackground
import com.example.ui.components.MessageDeliveryTicks
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.IncomingBubbleDark
import com.example.ui.theme.IncomingBubbleLight
import com.example.ui.theme.OutgoingBubbleDark
import com.example.ui.theme.OutgoingBubbleLight
import com.example.utils.DateTimeUtils
import com.example.utils.VoiceRecorderPlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    chatId: String,
    currentUser: UserProfile,
    allChats: List<Chat>,
    directoryUsers: List<UserProfile>,
    wallpaperId: String,
    translationLang: String,
    chatViewModel: ChatViewModel,
    onBack: () -> Unit,
    onStartCall: (UserProfile, CallType) -> Unit,
    onOpenGroupInfo: (String) -> Unit
) {
    val state by chatViewModel.roomState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val voiceHelper = remember(context) { VoiceRecorderPlayer(context) }

    DisposableEffect(Unit) {
        onDispose { voiceHelper.stopPlayback() }
    }

    LaunchedEffect(chatId) {
        chatViewModel.openChatRoom(chatId)
    }

    LaunchedEffect(state.feedbackMessage) {
        state.feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            chatViewModel.clearFeedback()
        }
    }

    BackHandler { onBack() }

    val chat = state.chat
    val peerUid = chat?.peerUid(currentUser.userId)
    val peerProfile = peerUid?.let { uid -> directoryUsers.firstOrNull { it.userId == uid } }
    val title = chat?.resolvedTitle(currentUser.userId) ?: "Chat"
    val isTyping = chat?.typingUids?.any { it != currentUser.userId } == true

    var inputText by remember { mutableStateOf("") }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showDisappearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.editingMessage) {
        state.editingMessage?.let { inputText = it.text }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val msgType = if (mime.startsWith("video")) MessageType.VIDEO else MessageType.IMAGE
            val name = if (msgType == MessageType.VIDEO) "video_${System.currentTimeMillis()}.mp4"
            else "photo_${System.currentTimeMillis()}.jpg"
            chatViewModel.sendMedia(currentUser.displayName, uri, msgType, name)
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
            chatViewModel.sendMedia(currentUser.displayName, uri, MessageType.DOCUMENT, name)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceHelper.startRecording().onSuccess { isRecordingVoice = true }
        }
    }

    val visibleMessages = remember(state.messages, state.searchQuery) {
        if (state.searchQuery.isBlank()) state.messages
        else state.messages.filter { it.text.contains(state.searchQuery, ignoreCase = true) }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            if (chat?.groupId?.isNotBlank() == true) {
                                onOpenGroupInfo(chat.groupId)
                            }
                        }
                    ) {
                        UserAvatar(
                            name = title,
                            photoUrl = peerProfile?.photoUrl ?: chat?.photoUrl.orEmpty(),
                            size = 38.dp,
                            isOnline = peerProfile?.onlineStatus == "ONLINE" && peerProfile.showOnlineStatus,
                            isGroup = chat?.chatType != ChatType.DIRECT.name
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val subtitle = when {
                                isTyping -> "typing..."
                                peerProfile != null && peerProfile.showOnlineStatus && peerProfile.onlineStatus == "ONLINE" -> "Online"
                                peerProfile != null && peerProfile.showLastSeen && peerProfile.lastSeen != null ->
                                    "Last seen ${DateTimeUtils.formatLastSeen(peerProfile.lastSeen)}"
                                chat?.chatType == ChatType.GROUP.name -> "${chat.participantUids.size} members"
                                else -> "THE98 encrypted"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTyping) EmeraldVibrant else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (peerProfile != null) {
                        IconButton(
                            onClick = { onStartCall(peerProfile, CallType.AUDIO) },
                            modifier = Modifier.testTag("chat_audio_call_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call")
                        }
                        IconButton(
                            onClick = { onStartCall(peerProfile, CallType.VIDEO) },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call")
                        }
                    }
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Search Messages") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            onClick = {
                                showSearchBar = !showSearchBar
                                showMoreMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Disappearing Messages") },
                            leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                            onClick = {
                                showDisappearDialog = true
                                showMoreMenu = false
                            }
                        )
                        if (chat?.groupId?.isNotBlank() == true) {
                            DropdownMenuItem(
                                text = { Text("Group Info & Admins") },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenGroupInfo(chat.groupId)
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        ChatWallpaperBackground(
            wallpaperId = wallpaperId,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showSearchBar) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = chatViewModel::updateRoomSearchQuery,
                        placeholder = { Text("Search messages in this chat...") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                chatViewModel.updateRoomSearchQuery("")
                                showSearchBar = false
                            }) { Icon(Icons.Default.Close, contentDescription = "Close search") }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(8.dp)
                    )
                }

                val pinnedMsg = state.messages.firstOrNull { it.pinned }
                if (pinnedMsg != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PushPin, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = pinnedMsg.text,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (state.isUploadingMedia) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleMessages, key = { it.id }) { msg ->
                        MessageBubbleItem(
                            message = msg,
                            isMine = msg.senderId == currentUser.userId,
                            currentUserId = currentUser.userId,
                            translatedText = state.translations[msg.id],
                            onLongClick = { selectedMessage = msg },
                            onVotePoll = { opt -> chatViewModel.votePoll(msg.id, opt) },
                            onPlayVoice = { url ->
                                voiceHelper.playUrl(url, onCompletion = {}, onError = {})
                            },
                            onOpenMedia = { url ->
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                context.startActivity(intent)
                            }
                        )
                    }
                }

                if (state.scheduledMessages.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${state.scheduledMessages.size} scheduled message(s) queued",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                chatViewModel.cancelScheduledMessage(state.scheduledMessages.first().scheduleId)
                            }) { Text("Cancel Next") }
                        }
                    }
                }

                val bannerText = when {
                    state.editingMessage != null -> "Editing: ${state.editingMessage?.text.orEmpty()}"
                    state.replyingTo != null -> "Replying to ${state.replyingTo?.senderName}: ${state.replyingTo?.text.orEmpty()}"
                    else -> null
                }
                if (bannerText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                chatViewModel.setReplyingTo(null)
                                chatViewModel.setEditingMessage(null)
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Composer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Box {
                                IconButton(
                                    onClick = { showAttachMenu = true },
                                    modifier = Modifier.testTag("chat_attach_button")
                                ) {
                                    Icon(Icons.Default.AttachFile, contentDescription = "Attach media or poll")
                                }
                                DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Photo / Video") },
                                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("PDF / Document") },
                                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            docPicker.launch(arrayOf("application/pdf", "*/*"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Create Poll") },
                                        leadingIcon = { Icon(Icons.Default.Poll, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            showPollDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Group Event") },
                                        leadingIcon = { Icon(Icons.Default.Event, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            showEventDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Schedule Message") },
                                        leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                                        onClick = {
                                            showAttachMenu = false
                                            showScheduleDialog = true
                                        }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = inputText,
                                onValueChange = {
                                    inputText = it
                                    chatViewModel.onTypingChanged(chatId, it)
                                },
                                placeholder = {
                                    Text(if (isRecordingVoice) "Recording voice note..." else "Message")
                                },
                                maxLines = 4,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    if (inputText.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldVibrant,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_send_button")
                        ) {
                            IconButton(onClick = {
                                val textToSend = inputText
                                inputText = ""
                                chatViewModel.sendTextOrSaveEdit(currentUser.displayName, textToSend)
                            }) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = if (isRecordingVoice) MaterialTheme.colorScheme.error else EmeraldPrimary,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_voice_button")
                        ) {
                            IconButton(onClick = {
                                if (isRecordingVoice) {
                                    val (file, duration) = voiceHelper.stopRecording()
                                    isRecordingVoice = false
                                    if (file != null) {
                                        chatViewModel.sendMedia(
                                            currentUser.displayName,
                                            Uri.fromFile(file),
                                            MessageType.VOICE,
                                            file.name,
                                            durationSeconds = duration
                                        )
                                    }
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        voiceHelper.startRecording().onSuccess { isRecordingVoice = true }
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            }) {
                                Icon(
                                    imageVector = if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = if (isRecordingVoice) "Stop recording" else "Record voice note",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Actions Sheet/Dialog
    selectedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            title = { Text("Message Actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("👍", "❤️", "😂", "😮", "😢", "🙏").forEach { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier
                                    .clickable {
                                        chatViewModel.toggleReaction(msg, emoji)
                                        selectedMessage = null
                                    }
                                    .padding(6.dp)
                            )
                        }
                    }
                    TextButton(onClick = {
                        chatViewModel.setReplyingTo(msg)
                        selectedMessage = null
                    }) { Text("Reply") }
                    TextButton(onClick = {
                        chatViewModel.setForwardingMessage(msg)
                        selectedMessage = null
                    }) { Text("Forward") }
                    TextButton(onClick = {
                        chatViewModel.toggleStar(msg)
                        selectedMessage = null
                    }) { Text(if (currentUser.userId in msg.starredByUids) "Unstar Message" else "Star Message") }
                    TextButton(onClick = {
                        chatViewModel.togglePin(msg)
                        selectedMessage = null
                    }) { Text(if (msg.pinned) "Unpin Message" else "Pin Message") }
                    if (msg.text.isNotBlank()) {
                        TextButton(onClick = {
                            chatViewModel.translateMessage(msg, translationLang)
                            selectedMessage = null
                        }) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Translate ($translationLang)")
                        }
                    }
                    if (msg.senderId == currentUser.userId && !msg.deletedForEveryone) {
                        TextButton(onClick = {
                            chatViewModel.setEditingMessage(msg)
                            selectedMessage = null
                        }) { Text("Edit Message") }
                        TextButton(onClick = {
                            chatViewModel.deleteForEveryone(msg.id)
                            selectedMessage = null
                        }) { Text("Delete for Everyone", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessage = null }) { Text("Close") }
            }
        )
    }

    // Forward Message Dialog
    state.forwardingMessage?.let { msgToForward ->
        AlertDialog(
            onDismissRequest = { chatViewModel.setForwardingMessage(null) },
            title = { Text("Forward to Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allChats.take(8).forEach { target ->
                        TextButton(
                            onClick = { chatViewModel.forwardMessageToChat(target, currentUser.displayName, msgToForward) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(target.resolvedTitle(currentUser.userId))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chatViewModel.setForwardingMessage(null) }) { Text("Cancel") }
            }
        )
    }

    if (showPollDialog) {
        var question by remember { mutableStateOf("") }
        var opt1 by remember { mutableStateOf("") }
        var opt2 by remember { mutableStateOf("") }
        var opt3 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPollDialog = false },
            title = { Text("Create Poll") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("Question") })
                    OutlinedTextField(value = opt1, onValueChange = { opt1 = it }, label = { Text("Option 1") })
                    OutlinedTextField(value = opt2, onValueChange = { opt2 = it }, label = { Text("Option 2") })
                    OutlinedTextField(value = opt3, onValueChange = { opt3 = it }, label = { Text("Option 3 (optional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    chatViewModel.sendPoll(currentUser.displayName, question, listOf(opt1, opt2, opt3))
                    showPollDialog = false
                }) { Text("Send Poll") }
            },
            dismissButton = {
                TextButton(onClick = { showPollDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEventDialog) {
        var eventTitle by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Create Group Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = eventTitle, onValueChange = { eventTitle = it }, label = { Text("Event Title") })
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location / Link") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    chatViewModel.sendEvent(
                        currentUser.displayName,
                        eventTitle,
                        location,
                        System.currentTimeMillis() + 86_400_000L
                    )
                    showEventDialog = false
                }) { Text("Share Event") }
            },
            dismissButton = {
                TextButton(onClick = { showEventDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showScheduleDialog) {
        var schedText by remember { mutableStateOf(inputText) }
        var delayMin by remember { mutableStateOf("5") }
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Schedule Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = schedText, onValueChange = { schedText = it }, label = { Text("Message") })
                    OutlinedTextField(value = delayMin, onValueChange = { delayMin = it }, label = { Text("Send in (minutes)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mins = delayMin.toLongOrNull() ?: 5L
                    chatViewModel.scheduleMessage(currentUser.displayName, schedText, mins)
                    inputText = ""
                    showScheduleDialog = false
                }) { Text("Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDisappearDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearDialog = false },
            title = { Text("Disappearing Messages") },
            text = {
                Column {
                    listOf(0L to "Off", 3600L to "1 Hour", 86400L to "24 Hours", 604800L to "7 Days").forEach { (secs, label) ->
                        TextButton(onClick = {
                            chatViewModel.setDisappearingTimer(secs)
                            showDisappearDialog = false
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearDialog = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    currentUserId: String,
    translatedText: String?,
    onLongClick: () -> Unit,
    onVotePoll: (String) -> Unit,
    onPlayVoice: (String) -> Unit,
    onOpenMedia: (String) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val bubbleColor = when {
        isMine && isDark -> OutgoingBubbleDark
        isMine -> OutgoingBubbleLight
        isDark -> IncomingBubbleDark
        else -> IncomingBubbleLight
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .combinedClickable(onClick = {}, onLongClick = onLongClick)
                .testTag("message_bubble_${message.id}")
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (message.forwardedFrom.isNotBlank()) {
                    Text(
                        text = "Forwarded from ${message.forwardedFrom}",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (message.replyToPreview.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = message.replyToPreview,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }

                when (message.safeType()) {
                    MessageType.IMAGE -> {
                        if (message.mediaUrl.isNotBlank()) {
                            AsyncImage(
                                model = message.mediaUrl,
                                contentDescription = "Shared photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenMedia(message.mediaUrl) }
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        if (message.text.isNotBlank()) {
                            Text(message.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    MessageType.VIDEO -> {
                        Surface(
                            color = Color.Black.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMedia(message.mediaUrl) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play video")
                                Spacer(Modifier.width(8.dp))
                                Text(message.mediaName.ifBlank { "Video attachment" })
                            }
                        }
                    }
                    MessageType.DOCUMENT -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMedia(message.mediaUrl) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = EmeraldPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(message.mediaName.ifBlank { "Document" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    MessageType.VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onPlayVoice(message.mediaUrl) }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play voice note", tint = EmeraldPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Voice note • ${DateTimeUtils.formatDurationSeconds(message.durationSeconds.coerceAtLeast(1L))}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    MessageType.POLL -> {
                        Text(message.pollQuestion, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        message.pollOptions.forEach { option ->
                            val votes = message.pollVotes.values.count { it == option }
                            val selected = message.pollVotes[currentUserId] == option
                            Surface(
                                color = if (selected) EmeraldVibrant.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable { onVotePoll(option) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(option, style = MaterialTheme.typography.bodySmall)
                                    Text("$votes", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    MessageType.EVENT -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(message.eventTitle, fontWeight = FontWeight.SemiBold)
                                if (message.eventLocation.isNotBlank()) {
                                    Text(message.eventLocation, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(DateTimeUtils.formatEpoch(message.eventEpochMillis), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = if (message.deletedForEveryone) FontStyle.Italic else FontStyle.Normal
                        )
                    }
                }

                if (!translatedText.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = "Translated: $translatedText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (currentUserId in message.starredByUids) {
                        Icon(Icons.Default.Star, contentDescription = "Starred", modifier = Modifier.size(12.dp), tint = EmeraldPrimary)
                    }
                    if (message.edited) {
                        Text("edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = DateTimeUtils.formatMessageTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isMine) {
                        MessageDeliveryTicks(status = message.safeDeliveryStatus())
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = message.reactions.values.distinct().joinToString(" ") + " ${message.reactions.size}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}
