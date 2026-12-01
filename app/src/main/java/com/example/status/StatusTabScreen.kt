package com.example.status

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.firebase.StatusPrivacy
import com.example.firebase.StatusType
import com.example.firebase.StatusUpdate
import com.example.firebase.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.utils.DateTimeUtils

@Composable
fun StatusTabScreen(
    currentUser: UserProfile,
    statuses: List<StatusUpdate>,
    isPosting: Boolean,
    onPostTextStatus: (String, String, StatusPrivacy) -> Unit,
    onPostMediaStatus: (Uri, StatusType, String, StatusPrivacy) -> Unit,
    onMarkViewed: (StatusUpdate) -> Unit,
    onReplyStatus: (StatusUpdate, String) -> Unit
) {
    val context = LocalContext.current
    var showTextCreator by remember { mutableStateOf(false) }
    var activeViewerStatus by remember { mutableStateOf<StatusUpdate?>(null) }
    var selectedPrivacy by remember { mutableStateOf(StatusPrivacy.EVERYONE) }
    var mediaCaption by remember { mutableStateOf("") }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val type = if (mime.startsWith("video")) StatusType.VIDEO else StatusType.IMAGE
            onPostMediaStatus(uri, type, mediaCaption, selectedPrivacy)
            mediaCaption = ""
        }
    }

    val myStatuses = statuses.filter { it.userId == currentUser.userId }
    val othersStatuses = statuses.filter { it.userId != currentUser.userId }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isPosting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item {
                ListItem(
                    modifier = Modifier
                        .clickable {
                            if (myStatuses.isNotEmpty()) activeViewerStatus = myStatuses.first()
                            else showTextCreator = true
                        }
                        .testTag("my_status_row"),
                    leadingContent = {
                        Box {
                            UserAvatar(
                                name = currentUser.displayName,
                                photoUrl = currentUser.photoUrl,
                                size = 50.dp
                            )
                            Surface(
                                shape = CircleShape,
                                color = EmeraldVibrant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .align(Alignment.BottomEnd)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.padding(2.dp))
                            }
                        }
                    },
                    headlineContent = { Text("My Status", fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(
                            if (myStatuses.isEmpty()) "Tap to share a 24-hour update"
                            else "${myStatuses.size} active update(s) • ${myStatuses.sumOf { it.viewerUids.size }} views"
                        )
                    },
                    trailingContent = {
                        Row {
                            IconButton(
                                onClick = { showTextCreator = true },
                                modifier = Modifier.testTag("create_text_status_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Post text status")
                            }
                            IconButton(
                                onClick = {
                                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                },
                                modifier = Modifier.testTag("create_media_status_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Post photo or video status")
                            }
                        }
                    }
                )
            }

            item {
                Text(
                    text = "Recent Updates (24h)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (othersStatuses.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.CameraAlt,
                        title = "No recent updates",
                        subtitle = "Share a text, photo, or video status with your contacts."
                    )
                }
            } else {
                items(othersStatuses, key = { it.id }) { status ->
                    val viewed = currentUser.userId in status.viewerUids
                    ListItem(
                        modifier = Modifier
                            .clickable { activeViewerStatus = status }
                            .testTag("status_item_${status.id}"),
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .border(
                                        width = 2.5.dp,
                                        color = if (viewed) MaterialTheme.colorScheme.outline else EmeraldVibrant,
                                        shape = CircleShape
                                    )
                                    .padding(3.dp)
                            ) {
                                UserAvatar(
                                    name = status.authorName,
                                    photoUrl = status.authorPhotoUrl,
                                    size = 48.dp
                                )
                            }
                        },
                        headlineContent = { Text(status.authorName, fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                "${DateTimeUtils.formatLastSeen(status.createdAt)} • ${status.statusType.lowercase()}"
                            )
                        }
                    )
                }
            }
        }
    }

    if (showTextCreator) {
        var text by remember { mutableStateOf("") }
        var selectedHex by remember { mutableStateOf("#0B6E4F") }
        AlertDialog(
            onDismissRequest = { showTextCreator = false },
            title = { Text("New Status Update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Type a status...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Privacy", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPrivacy.entries.forEach { p ->
                            FilterChip(
                                selected = selectedPrivacy == p,
                                onClick = { selectedPrivacy = p },
                                label = { Text(p.name.lowercase().replace('_', ' ')) }
                            )
                        }
                    }
                    Text("Color", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#0B6E4F", "#1D4ED8", "#7C3AED", "#BE123C", "#1E293B").forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .border(
                                        width = if (selectedHex == hex) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) {
                        onPostTextStatus(text, selectedHex, selectedPrivacy)
                        showTextCreator = false
                    }
                }) { Text("Post Status") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showTextCreator = false }) { Text("Cancel") }
            }
        )
    }

    activeViewerStatus?.let { status ->
        LaunchedEffect(status.id) {
            onMarkViewed(status)
        }
        var replyText by remember { mutableStateOf("") }
        val bgColor = remember(status.backgroundHex) {
            try {
                Color(android.graphics.Color.parseColor(status.backgroundHex))
            } catch (_: Exception) {
                EmeraldPrimary
            }
        }
        Dialog(
            onDismissRequest = { activeViewerStatus = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (status.statusType == StatusType.TEXT.name) bgColor else Color.Black)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                if (status.statusType == StatusType.IMAGE.name && status.mediaUrl.isNotBlank()) {
                    AsyncImage(
                        model = status.mediaUrl,
                        contentDescription = "Status photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatar(name = status.authorName, photoUrl = status.authorPhotoUrl, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(status.authorName, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(DateTimeUtils.formatLastSeen(status.createdAt), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                    }
                    if (status.userId == currentUser.userId) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${status.viewerUids.size}", color = Color.White)
                        }
                    }
                    IconButton(onClick = { activeViewerStatus = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close status", tint = Color.White)
                    }
                }

                // Text content
                if (status.textContent.isNotBlank()) {
                    Text(
                        text = status.textContent,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }

                // Reply bar (for other users' statuses)
                if (status.userId != currentUser.userId) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = { Text("Reply to status...", color = Color.White.copy(alpha = 0.7f)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                if (replyText.isNotBlank()) {
                                    onReplyStatus(status, replyText)
                                    replyText = ""
                                    activeViewerStatus = null
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send status reply", tint = EmeraldVibrant)
                            }
                        }
                    }
                }
            }
        }
    }
}
