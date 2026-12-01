package com.example.notifications

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.AppNotification
import com.example.ui.components.EmptyStateCard
import com.example.utils.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onBack: () -> Unit,
    onNotificationClick: (AppNotification) -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Notifications") }
            )
        }
    ) { innerPadding ->
        if (notifications.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.Notifications,
                title = "You're all caught up",
                subtitle = "Messages, call alerts, friend requests, and status replies appear here.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(notifications, key = { it.id }) { item ->
                    val icon = when (item.notificationType) {
                        "INCOMING_CALL", "MISSED_CALL" -> Icons.Default.Call
                        "FRIEND_REQUEST" -> Icons.Default.PersonAdd
                        "GROUP_INVITE" -> Icons.Default.GroupAdd
                        else -> Icons.Default.Chat
                    }
                    ListItem(
                        modifier = Modifier.clickable { onNotificationClick(item) },
                        leadingContent = {
                            Icon(
                                imageVector = icon,
                                contentDescription = item.notificationType,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        headlineContent = {
                            Text(
                                text = item.title,
                                fontWeight = if (!item.read) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        supportingContent = { Text(item.body) },
                        trailingContent = {
                            if (!item.read) {
                                Badge { Text("New") }
                            } else {
                                Text(
                                    text = DateTimeUtils.formatChatListTime(item.createdAt),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
