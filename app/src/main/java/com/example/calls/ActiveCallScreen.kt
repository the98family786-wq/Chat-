package com.example.calls

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.CallStatus
import com.example.firebase.CallType
import com.example.ui.components.UserAvatar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.utils.DateTimeUtils
import org.webrtc.SurfaceViewRenderer

@Composable
fun ActiveCallScreen(
    callId: String,
    currentUserId: String,
    callViewModel: CallViewModel,
    onClose: () -> Unit
) {
    val uiState by callViewModel.activeCallUi.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    LaunchedEffect(callId) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
        callViewModel.observeIncomingOrActiveCall(callId)
    }

    val call = uiState.activeCall
    LaunchedEffect(call?.status) {
        if (call?.status in listOf(CallStatus.ENDED.name, CallStatus.DECLINED.name, CallStatus.MISSED.name)) {
            onClose()
        }
    }

    BackHandler {
        callViewModel.endCurrentCall()
        onClose()
    }

    val isIncomingRinging = call != null &&
        call.calleeId == currentUserId &&
        call.status == CallStatus.RINGING.name
    val isVideo = call?.callType == CallType.VIDEO.name
    val peerName = if (call?.callerId == currentUserId) call.calleeName else call?.callerName ?: "THE98 Call"
    val peerPhoto = if (call?.callerId == currentUserId) call.calleePhotoUrl else call?.callerPhotoUrl ?: ""

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A241C), Color(0xFF0B141A))
                )
            )
    ) {
        if (isVideo && call?.status == CallStatus.ACTIVE.name) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { renderer ->
                        callViewModel.attachRemoteRenderer(renderer)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { renderer ->
                        callViewModel.attachLocalRenderer(renderer)
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(width = 112.dp, height = 160.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 36.dp)
            ) {
                if (!isVideo || call?.status != CallStatus.ACTIVE.name) {
                    UserAvatar(name = peerName, photoUrl = peerPhoto, size = 104.dp)
                    Spacer(Modifier.height(18.dp))
                }
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (uiState.durationSeconds > 0)
                        DateTimeUtils.formatDurationSeconds(uiState.durationSeconds)
                    else uiState.connectionLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.8f)
                )
                uiState.errorMessage?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Text(err, color = DangerRed, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (isIncomingRinging && call != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FloatingActionButton(
                        onClick = {
                            callViewModel.declineIncomingCall(call.id)
                            onClose()
                        },
                        containerColor = DangerRed,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("decline_call_button")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline call", modifier = Modifier.size(30.dp))
                    }
                    FloatingActionButton(
                        onClick = { callViewModel.acceptIncomingCall(call) },
                        containerColor = EmeraldVibrant,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("accept_call_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Accept call", modifier = Modifier.size(30.dp))
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { callViewModel.toggleMute() },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isMuted) Color.White else EmeraldPrimary.copy(alpha = 0.45f))
                                .testTag("call_mute_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Toggle microphone",
                                tint = if (uiState.isMuted) Color.Black else Color.White
                            )
                        }
                        IconButton(
                            onClick = { callViewModel.toggleSpeaker() },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isSpeakerOn) Color.White else EmeraldPrimary.copy(alpha = 0.45f))
                                .testTag("call_speaker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Toggle speaker",
                                tint = if (uiState.isSpeakerOn) Color.Black else Color.White
                            )
                        }
                        if (isVideo) {
                            IconButton(
                                onClick = { callViewModel.switchCamera() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary.copy(alpha = 0.45f))
                                    .testTag("call_switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Switch camera",
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                callViewModel.endCurrentCall()
                                onClose()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(DangerRed)
                                .testTag("call_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "End call",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
