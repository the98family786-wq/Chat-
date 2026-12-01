package com.example.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.utils.DateTimeUtils
import com.example.utils.TranslationManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ProfileSettingsViewModel,
    onBack: () -> Unit,
    onOpenStarred: () -> Unit,
    onOpenMediaManager: () -> Unit
) {
    BackHandler { onBack() }

    val prefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val sessions by viewModel.deviceSessions.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showToneDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showSessionsDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(actionState.feedback) {
        actionState.feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings") }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Appearance Theme", fontWeight = FontWeight.SemiBold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (key, label) ->
                                FilterChip(
                                    selected = prefs.themeMode == key,
                                    onClick = { viewModel.setThemeMode(key) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        ListItem(
                            modifier = Modifier.clickable { showWallpaperDialog = true },
                            leadingContent = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
                            headlineContent = { Text("Chat Wallpaper") },
                            supportingContent = { Text(prefs.chatWallpaperId.replace('_', ' ')) }
                        )
                        ListItem(
                            modifier = Modifier.clickable { showToneDialog = true },
                            leadingContent = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                            headlineContent = { Text("Notification Tone") },
                            supportingContent = { Text(prefs.notificationTone) }
                        )
                        ListItem(
                            modifier = Modifier.clickable { showLanguageDialog = true },
                            leadingContent = { Icon(Icons.Default.Translate, contentDescription = null) },
                            headlineContent = { Text("Message Translation Language") },
                            supportingContent = {
                                Text(
                                    TranslationManager.supportedLanguages.firstOrNull { it.code == prefs.translationTargetLang }?.label
                                        ?: prefs.translationTargetLang
                                )
                            }
                        )
                        ListItem(
                            leadingContent = { Icon(Icons.Default.DataSaverOn, contentDescription = null) },
                            headlineContent = { Text("Data Saver") },
                            supportingContent = { Text("Reduce media auto-download on cellular") },
                            trailingContent = {
                                Switch(
                                    checked = prefs.dataSaverEnabled,
                                    onCheckedChange = { viewModel.setDataSaver(it) }
                                )
                            }
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        ListItem(
                            leadingContent = { Icon(Icons.Default.Fingerprint, contentDescription = null) },
                            headlineContent = { Text("App Lock & Biometrics") },
                            supportingContent = {
                                Text(if (prefs.appLockEnabled) "Enabled (Biometric / PIN)" else "Disabled")
                            },
                            trailingContent = {
                                Switch(
                                    checked = prefs.appLockEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) showPinDialog = true
                                        else viewModel.setAppLock(false, false, "")
                                    }
                                )
                            }
                        )
                        ListItem(
                            modifier = Modifier.clickable { showSessionsDialog = true },
                            leadingContent = { Icon(Icons.Default.Devices, contentDescription = null) },
                            headlineContent = { Text("Linked Devices & Sessions") },
                            supportingContent = { Text("${sessions.size} active device(s)") }
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        ListItem(
                            modifier = Modifier.clickable(onClick = onOpenStarred),
                            leadingContent = { Icon(Icons.Default.Star, contentDescription = null) },
                            headlineContent = { Text("Starred Messages") }
                        )
                        ListItem(
                            modifier = Modifier.clickable(onClick = onOpenMediaManager),
                            leadingContent = { Icon(Icons.Default.PermMedia, contentDescription = null) },
                            headlineContent = { Text("Media Manager") }
                        )
                        ListItem(
                            modifier = Modifier.clickable { viewModel.exportChatBackup() },
                            leadingContent = { Icon(Icons.Default.Backup, contentDescription = null) },
                            headlineContent = { Text("Export Chat Backup") },
                            supportingContent = { Text("Save encrypted-ready JSON snapshot") }
                        )
                        ListItem(
                            modifier = Modifier.clickable { viewModel.restoreChatBackup() },
                            leadingContent = { Icon(Icons.Default.Backup, contentDescription = null) },
                            headlineContent = { Text("Restore Chat Backup") },
                            supportingContent = { Text("Verify & restore latest local backup") }
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { viewModel.signOut() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Text("  Sign Out", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text("Choose Chat Wallpaper") },
            text = {
                Column {
                    listOf(
                        "classic_sand" to "Classic Sand",
                        "emerald_mist" to "Emerald Mist",
                        "midnight_teal" to "Midnight Teal",
                        "warm_dusk" to "Warm Dusk"
                    ).forEach { (id, label) ->
                        TextButton(onClick = {
                            viewModel.setChatWallpaper(id)
                            showWallpaperDialog = false
                        }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWallpaperDialog = false }) { Text("Close") } }
        )
    }

    if (showToneDialog) {
        AlertDialog(
            onDismissRequest = { showToneDialog = false },
            title = { Text("Notification Tone") },
            text = {
                Column {
                    listOf("the98_chime", "emerald_pulse", "soft_bell", "silent").forEach { tone ->
                        TextButton(onClick = {
                            viewModel.setNotificationTone(tone)
                            showToneDialog = false
                        }, modifier = Modifier.fillMaxWidth()) { Text(tone) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showToneDialog = false }) { Text("Close") } }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Translation Target Language") },
            text = {
                Column {
                    TranslationManager.supportedLanguages.forEach { lang ->
                        TextButton(onClick = {
                            viewModel.setTranslationLanguage(lang.code)
                            showLanguageDialog = false
                        }, modifier = Modifier.fillMaxWidth()) { Text(lang.label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text("Close") } }
        )
    }

    if (showSessionsDialog) {
        AlertDialog(
            onDismissRequest = { showSessionsDialog = false },
            title = { Text("Active Device Sessions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { session ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.deviceName, fontWeight = FontWeight.SemiBold)
                                Text("${session.platform} • ${DateTimeUtils.formatLastSeen(session.lastActiveAt)}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (session.id != prefs.deviceSessionId) {
                                TextButton(onClick = { viewModel.revokeSession(session.id) }) {
                                    Text("Revoke", color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                Text("This device", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSessionsDialog = false }) { Text("Done") } }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Enable App Lock") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(6) },
                    label = { Text("4-6 Digit Fallback PIN") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pin.length >= 4) {
                        viewModel.setAppLock(true, true, pin)
                        showPinDialog = false
                    }
                }) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}
