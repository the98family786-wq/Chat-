package com.example.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.firebase.Chat
import com.example.firebase.ChatMessage
import com.example.firebase.MessageType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.utils.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedChatsScreen(
    archivedChats: List<Chat>,
    currentUserId: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onUnarchive: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Archived Chats") }
            )
        }
    ) { innerPadding ->
        if (archivedChats.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.Archive,
                title = "No archived chats",
                subtitle = "Long-press any chat to archive it.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(12.dp)
            ) {
                items(archivedChats, key = { it.id }) { chat ->
                    val title = chat.resolvedTitle(currentUserId)
                    ListItem(
                        modifier = Modifier.clickable { onOpenChat(chat.id) },
                        leadingContent = { UserAvatar(name = title, photoUrl = chat.photoUrl) },
                        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(chat.lastMessageText) },
                        trailingContent = {
                            IconButton(onClick = { onUnarchive(chat.id) }) {
                                Icon(Icons.Default.Unarchive, contentDescription = "Unarchive")
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredMessagesScreen(
    starredMessages: List<ChatMessage>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Starred Messages") }
            )
        }
    ) { innerPadding ->
        if (starredMessages.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.Star,
                title = "No starred messages",
                subtitle = "Long-press any message in a chat to star it for quick reference.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(starredMessages, key = { it.id }) { msg ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenChat(msg.chatId) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(msg.senderName, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                Text(DateTimeUtils.formatChatListTime(msg.createdAt), style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(msg.text.ifBlank { msg.mediaName })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaManagerScreen(
    mediaMessages: List<ChatMessage>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Media Manager (${mediaMessages.size})") }
            )
        }
    ) { innerPadding ->
        if (mediaMessages.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.PermMedia,
                title = "No shared media yet",
                subtitle = "Photos, videos, PDFs, and voice notes shared across chats appear here.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(mediaMessages, key = { it.id }) { msg ->
                    Card(
                        modifier = Modifier.height(110.dp).clickable { onOpenChat(msg.chatId) }
                    ) {
                        if (msg.safeType() == MessageType.IMAGE) {
                            AsyncImage(
                                model = msg.mediaUrl,
                                contentDescription = msg.mediaName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (msg.safeType() == MessageType.VOICE) Icons.Default.Mic else Icons.Default.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = msg.mediaName.ifBlank { msg.messageType },
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
