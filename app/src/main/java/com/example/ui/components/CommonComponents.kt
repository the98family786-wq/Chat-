package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.firebase.DeliveryStatus
import com.example.ui.theme.ChatWallpaperDefaultDark
import com.example.ui.theme.ChatWallpaperDefaultLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.ReadBlue
import com.example.utils.QrUtils

@Composable
fun UserAvatar(
    name: String,
    photoUrl: String = "",
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    isGroup: Boolean = false
) {
    Box(modifier = Modifier.size(size)) {
        if (photoUrl.isNotBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(EmeraldPrimary, EmeraldVibrant)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isGroup) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = "$name group icon",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.52f)
                    )
                } else {
                    Text(
                        text = initial,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.27f).coerceAtLeast(10.dp))
                    .clip(CircleShape)
                    .background(Color(0xFF25D366))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

@Composable
fun MessageDeliveryTicks(
    status: DeliveryStatus,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = when (status) {
        DeliveryStatus.SENT -> Icons.Default.Done to MaterialTheme.colorScheme.onSurfaceVariant
        DeliveryStatus.DELIVERED -> Icons.Default.DoneAll to MaterialTheme.colorScheme.onSurfaceVariant
        DeliveryStatus.READ -> Icons.Default.DoneAll to ReadBlue
    }
    Icon(
        imageVector = icon,
        contentDescription = status.name,
        tint = tint,
        modifier = modifier.size(16.dp)
    )
}

@Composable
fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ChatWallpaperBackground(
    wallpaperId: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val brush = when (wallpaperId) {
        "emerald_mist" -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF07231A), Color(0xFF0B141A))
            else listOf(Color(0xFFDFF7EE), Color(0xFFF2FAF7))
        )
        "midnight_teal" -> Brush.verticalGradient(
            listOf(Color(0xFF0A1D24), Color(0xFF0E2F2F))
        )
        "warm_dusk" -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF21171A), Color(0xFF131318))
            else listOf(Color(0xFFFDF2E9), Color(0xFFF5E6D3))
        )
        else -> Brush.verticalGradient(
            if (isDark) listOf(ChatWallpaperDefaultDark, ChatWallpaperDefaultDark)
            else listOf(ChatWallpaperDefaultLight, ChatWallpaperDefaultLight)
        )
    }
    Box(modifier = modifier.background(brush)) {
        content()
    }
}

@Composable
fun QrProfileDialog(
    displayName: String,
    username: String,
    the98Code: String,
    uid: String,
    onDismiss: () -> Unit
) {
    val qrUri = remember(uid, the98Code, username) {
        QrUtils.buildProfileUri(uid, the98Code, username)
    }
    val bitmap: Bitmap? = remember(qrUri) {
        QrUtils.generateQrBitmap(qrUri, 512)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("THE98 QR Profile") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(displayName, style = MaterialTheme.typography.titleMedium)
                Text("@$username • $the98Code", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR code for $username",
                        modifier = Modifier
                            .size(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(8.dp)
                    )
                }
                Text(
                    text = "Scan or share your THE98 ID to connect instantly.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
