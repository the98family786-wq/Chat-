package com.example.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.firebase.Chat
import com.example.firebase.ChatFolder
import com.example.firebase.ChatType
import com.example.firebase.UiState
import com.example.firebase.UserProfile
import com.example.firebase.UserSettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldVibrant
import com.example.utils.DateTimeUtils

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsListScreen(
    chatsState: UiState<List<Chat>>,
    folders: List<ChatFolder>,
    userSettings: UserSettings?,
    directoryUsers: List<UserProfile>,
    currentUserId: String,
    searchQuery: String,
    onOpenChat: (String) -> Unit,
    onOpenArchived: () -> Unit,
    onToggleArchive: (String, Boolean) -> Unit,
    onCreateFolder: (String, List<String>) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var selectedChatForMenu by remember { mutableStateOf<Chat?>(null) }

    val archivedIds = userSettings?.archivedChatIds.orEmpty()
    val usersById = remember(directoryUsers) { directoryUsers.associateBy { it.userId } }

    when (chatsState) {
        is UiState.Loading -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            EmptyStateCard(
                icon = Icons.Default.Chat,
                title = "Unable to load chats",
                subtitle = chatsState.message
            )
        }
        is UiState.Success -> {
            val allChats = chatsState.data
            val archivedCount = allChats.count { it.id in archivedIds }
            val activeChats = allChats.filter { it.id !in archivedIds }

            val filteredChats = activeChats.filter { chat ->
                val matchesSearch = searchQuery.isBlank() ||
                    chat.resolvedTitle(currentUserId).contains(searchQuery, ignoreCase = true) ||
                    chat.lastMessageText.contains(searchQuery, ignoreCase = true)
                val matchesFilter = when (selectedFilter) {
                    "ALL" -> true
                    "GROUPS" -> chat.chatType == ChatType.GROUP.name || chat.chatType == ChatType.ANNOUNCEMENT.name
                    "DIRECT" -> chat.chatType == ChatType.DIRECT.name
                    else -> {
                        val folder = folders.firstOrNull { it.id == selectedFilter }
                        folder == null || chat.id in folder.chatIds
                    }
                }
                matchesSearch && matchesFilter
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Chat folders filter bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = selectedFilter == "DIRECT",
                        onClick = { selectedFilter = "DIRECT" },
                        label = { Text("Direct") }
                    )
                    FilterChip(
                        selected = selectedFilter == "GROUPS",
                        onClick = { selectedFilter = "GROUPS" },
                        label = { Text("Groups") }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFilter == folder.id,
                            onClick = { selectedFilter = folder.id },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(folder.name) }
                        )
                    }
                    IconButton(
                        onClick = { showCreateFolderDialog = true },
                        modifier = Modifier.testTag("add_chat_folder_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create chat folder")
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    if (archivedCount > 0) {
                        item(key = "archived_banner") {
                            ListItem(
                                modifier = Modifier
                                    .combinedClickable(onClick = onOpenArchived)
                                    .testTag("archived_chats_row"),
                                leadingContent = {
                                    Surface(
                                        modifier = Modifier.size(44.dp),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = "Archived",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                },
                                headlineContent = { Text("Archived", fontWeight = FontWeight.SemiBold) },
                                trailingContent = {
                                    Text(
                                        text = archivedCount.toString(),
                                        color = EmeraldVibrant,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }

                    if (filteredChats.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Chat,
                                title = "No conversations yet",
                                subtitle = "Tap the + button to find friends by @username or THE98 ID and start chatting."
                            )
                        }
                    } else {
                        items(filteredChats, key = { it.id }) { chat ->
                            val peerUid = chat.peerUid(currentUserId)
                            val peerProfile = peerUid?.let { usersById[it] }
                            val isOnline = peerProfile != null &&
                                peerProfile.onlineStatus == "ONLINE" &&
                                peerProfile.showOnlineStatus
                            val isTyping = chat.typingUids.any { it != currentUserId }
                            val title = chat.resolvedTitle(currentUserId)
                            val avatarUrl = peerProfile?.photoUrl?.takeIf { it.isNotBlank() } ?: chat.photoUrl

                            ListItem(
                                modifier = Modifier
                                    .combinedClickable(
                                        onClick = { onOpenChat(chat.id) },
                                        onLongClick = { selectedChatForMenu = chat }
                                    )
                                    .testTag("chat_item_${chat.id}"),
                                leadingContent = {
                                    UserAvatar(
                                        name = title,
                                        photoUrl = avatarUrl,
                                        size = 50.dp,
                                        isOnline = isOnline,
                                        isGroup = chat.chatType != ChatType.DIRECT.name
                                    )
                                },
                                headlineContent = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = title,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = DateTimeUtils.formatChatListTime(chat.lastMessageAt ?: chat.updatedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                supportingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (chat.pinnedMessageId.isNotBlank()) {
                                            Icon(
                                                Icons.Default.PushPin,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = if (isTyping) "typing..." else chat.lastMessageText.ifBlank { "Tap to send a message" },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isTyping) EmeraldVibrant else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 78.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }

            if (showCreateFolderDialog) {
                AlertDialog(
                    onDismissRequest = { showCreateFolderDialog = false },
                    title = { Text("New Chat Folder") },
                    text = {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            label = { Text("Folder Name (e.g. Work, Family)") },
                            singleLine = true
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (newFolderName.isNotBlank()) {
                                onCreateFolder(newFolderName, activeChats.take(5).map { it.id })
                                newFolderName = ""
                                showCreateFolderDialog = false
                            }
                        }) { Text("Create") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
                    }
                )
            }

            selectedChatForMenu?.let { chat ->
                AlertDialog(
                    onDismissRequest = { selectedChatForMenu = null },
                    title = { Text(chat.resolvedTitle(currentUserId)) },
                    text = { Text("Manage this conversation") },
                    confirmButton = {
                        TextButton(onClick = {
                            onToggleArchive(chat.id, false)
                            selectedChatForMenu = null
                        }) { Text("Archive Chat") }
                    },
                    dismissButton = {
                        TextButton(onClick = { selectedChatForMenu = null }) { Text("Close") }
                    }
                )
            }
        }
    }
}
