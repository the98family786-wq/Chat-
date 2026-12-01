package com.example.groups

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.Group
import com.example.firebase.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    group: Group?,
    currentUserId: String,
    directoryUsers: List<UserProfile>,
    onBack: () -> Unit,
    onToggleAnnouncementOnly: (Group) -> Unit,
    onToggleAdmin: (Group, String, Boolean) -> Unit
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
                title = { Text(group?.name ?: "Group Info") }
            )
        }
    ) { innerPadding ->
        if (group == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Group details unavailable")
            }
            return@Scaffold
        }

        val isAdmin = currentUserId in group.adminUids
        val usersById = directoryUsers.associateBy { it.userId }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    UserAvatar(name = group.name, photoUrl = group.photoUrl, size = 80.dp, isGroup = true)
                    Spacer(Modifier.height(10.dp))
                    Text(group.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (group.description.isNotBlank()) {
                        Text(group.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (isAdmin) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Announcement-Only Mode", fontWeight = FontWeight.SemiBold)
                                Text("Only group admins can send messages", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = group.announcementOnly,
                                onCheckedChange = { onToggleAnnouncementOnly(group) }
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "${group.memberUids.size} Members",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            items(group.memberUids, key = { it }) { uid ->
                val member = usersById[uid]
                val memberIsAdmin = uid in group.adminUids
                val label = when {
                    uid == currentUserId -> "You"
                    member != null -> member.displayName
                    else -> uid
                }
                ListItem(
                    leadingContent = {
                        UserAvatar(name = label, photoUrl = member?.photoUrl.orEmpty(), size = 42.dp)
                    },
                    headlineContent = { Text(label, fontWeight = FontWeight.Medium) },
                    supportingContent = {
                        if (memberIsAdmin) Text("Group Admin", color = EmeraldPrimary)
                    },
                    trailingContent = {
                        if (isAdmin && uid != currentUserId && uid != group.creatorId) {
                            TextButton(onClick = { onToggleAdmin(group, uid, !memberIsAdmin) }) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                Text(if (memberIsAdmin) "Demote" else "Make Admin")
                            }
                        }
                    }
                )
            }
        }
    }
}
