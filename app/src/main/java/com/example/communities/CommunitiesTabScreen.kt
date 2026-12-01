package com.example.communities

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.Community
import com.example.firebase.Group
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldPrimary

@Composable
fun CommunitiesTabScreen(
    communities: List<Community>,
    groups: List<Group>,
    currentUserId: String,
    onCreateCommunity: (String, String) -> Unit,
    onOpenChat: (String) -> Unit,
    onAddGroupToCommunity: (String, Group) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedCommunity by remember { mutableStateOf<Community?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCreateDialog = true }
                    .testTag("create_community_card")
            ) {
                ListItem(
                    leadingContent = {
                        Icon(Icons.Default.Add, contentDescription = null, tint = EmeraldPrimary)
                    },
                    headlineContent = { Text("New Community", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Organize related groups & broadcast announcements") }
                )
            }
        }

        if (communities.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = "Stay connected with Communities",
                    subtitle = "Bring members together in topic-based groups and reach everyone with announcement channels."
                )
            }
        } else {
            items(communities, key = { it.id }) { community ->
                val linkedGroups = groups.filter { it.id in community.groupIds || it.communityId == community.id }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        ListItem(
                            modifier = Modifier.clickable { selectedCommunity = community },
                            leadingContent = {
                                UserAvatar(name = community.name, photoUrl = community.photoUrl, isGroup = true)
                            },
                            headlineContent = { Text(community.name, fontWeight = FontWeight.Bold) },
                            supportingContent = {
                                Text("${linkedGroups.size} group(s) • ${community.memberUids.size} member(s)")
                            }
                        )
                        ListItem(
                            modifier = Modifier.clickable { onOpenChat(community.announcementChatId) },
                            leadingContent = {
                                Icon(Icons.Default.Campaign, contentDescription = null, tint = EmeraldPrimary)
                            },
                            headlineContent = { Text("Announcements", fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("Community-wide updates") }
                        )
                        linkedGroups.forEach { group ->
                            ListItem(
                                modifier = Modifier.clickable { onOpenChat(group.chatId) },
                                leadingContent = {
                                    UserAvatar(name = group.name, photoUrl = group.photoUrl, size = 36.dp, isGroup = true)
                                },
                                headlineContent = { Text(group.name) },
                                supportingContent = { Text("${group.memberUids.size} members") }
                            )
                        }
                        if (currentUserId in community.adminUids) {
                            TextButton(
                                onClick = { selectedCommunity = community },
                                modifier = Modifier.align(androidx.compose.ui.Alignment.End)
                            ) {
                                Text("Add Existing Group")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Community") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Community Name") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onCreateCommunity(name, desc)
                        showCreateDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    selectedCommunity?.let { community ->
        val availableGroups = groups.filter { it.id !in community.groupIds }
        AlertDialog(
            onDismissRequest = { selectedCommunity = null },
            title = { Text("Manage ${community.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(community.description.ifBlank { "Community admins: ${community.adminUids.size}" })
                    Spacer(Modifier.height(4.dp))
                    if (availableGroups.isEmpty()) {
                        Text("All your groups are already linked or create a new group first.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Tap a group to add it to this community:", style = MaterialTheme.typography.labelMedium)
                        availableGroups.forEach { g ->
                            TextButton(
                                onClick = {
                                    onAddGroupToCommunity(community.id, g)
                                    selectedCommunity = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("+ ${g.name}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCommunity = null }) { Text("Done") }
            }
        )
    }
}
