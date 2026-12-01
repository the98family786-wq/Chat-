package com.example.calls

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.CallSession
import com.example.firebase.CallStatus
import com.example.firebase.CallType
import com.example.firebase.UiState
import com.example.firebase.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldVibrant
import com.example.utils.DateTimeUtils

@Composable
fun CallsTabScreen(
    callsState: UiState<List<CallSession>>,
    contacts: List<UserProfile>,
    currentUserId: String,
    onStartCall: (UserProfile, CallType) -> Unit,
    onOpenCallSession: (String) -> Unit
) {
    when (callsState) {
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
                icon = Icons.Default.Call,
                title = "Unable to load calls",
                subtitle = callsState.message
            )
        }
        is UiState.Success -> {
            val calls = callsState.data
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                if (contacts.isNotEmpty()) {
                    item {
                        Text(
                            text = "Quick Call Contacts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    items(contacts.take(5), key = { "quick_${it.userId}" }) { peer ->
                        ListItem(
                            leadingContent = {
                                UserAvatar(
                                    name = peer.displayName,
                                    photoUrl = peer.photoUrl,
                                    size = 44.dp,
                                    isOnline = peer.onlineStatus == "ONLINE" && peer.showOnlineStatus
                                )
                            },
                            headlineContent = { Text(peer.displayName, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("@${peer.username}") },
                            trailingContent = {
                                Row {
                                    IconButton(
                                        onClick = { onStartCall(peer, CallType.AUDIO) },
                                        modifier = Modifier.testTag("start_audio_call_${peer.userId}")
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = "Audio call ${peer.displayName}", tint = EmeraldVibrant)
                                    }
                                    IconButton(
                                        onClick = { onStartCall(peer, CallType.VIDEO) },
                                        modifier = Modifier.testTag("start_video_call_${peer.userId}")
                                    ) {
                                        Icon(Icons.Default.Videocam, contentDescription = "Video call ${peer.displayName}", tint = EmeraldVibrant)
                                    }
                                }
                            }
                        )
                    }
                }

                item {
                    Text(
                        text = "Recent Calls",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                if (calls.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Call,
                            title = "No recent calls",
                            subtitle = "Start an encrypted WebRTC audio or video call from any chat or contact."
                        )
                    }
                } else {
                    items(calls, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == currentUserId
                        val peerName = if (isOutgoing) call.calleeName else call.callerName
                        val peerPhoto = if (isOutgoing) call.calleePhotoUrl else call.callerPhotoUrl
                        val isMissed = call.status == CallStatus.MISSED.name || call.status == CallStatus.DECLINED.name
                        ListItem(
                            modifier = Modifier.clickable {
                                if (call.status == CallStatus.RINGING.name || call.status == CallStatus.ACTIVE.name) {
                                    onOpenCallSession(call.id)
                                }
                            },
                            leadingContent = {
                                UserAvatar(name = peerName, photoUrl = peerPhoto, size = 46.dp)
                            },
                            headlineContent = {
                                Text(
                                    text = peerName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMissed) DangerRed else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            supportingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when {
                                            isMissed -> Icons.AutoMirrored.Filled.CallMissed
                                            isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                            else -> Icons.AutoMirrored.Filled.CallReceived
                                        },
                                        contentDescription = null,
                                        tint = if (isMissed) DangerRed else EmeraldVibrant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    val durationLabel = if (call.durationSeconds > 0) {
                                        " • ${DateTimeUtils.formatDurationSeconds(call.durationSeconds)}"
                                    } else ""
                                    Text("${DateTimeUtils.formatChatListTime(call.createdAt)}$durationLabel")
                                }
                            },
                            trailingContent = {
                                Icon(
                                    imageVector = if (call.callType == CallType.VIDEO.name) Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = call.callType,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
