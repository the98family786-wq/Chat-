package com.example.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.firebase.BlockedUser
import com.example.firebase.FriendRequest
import com.example.firebase.FriendRequestStatus
import com.example.firebase.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldVibrant
import com.example.utils.QrUtils
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    currentUser: UserProfile,
    directoryUsers: List<UserProfile>,
    searchResults: List<UserProfile>,
    friendRequests: List<FriendRequest>,
    blockedUsers: List<BlockedUser>,
    favouriteUids: List<String>,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenDirectChat: (UserProfile) -> Unit,
    onSendFriendRequest: (UserProfile) -> Unit,
    onRespondRequest: (String, Boolean) -> Unit,
    onBlockUser: (UserProfile) -> Unit,
    onUnblockUser: (String) -> Unit,
    onToggleFavourite: (String, Boolean) -> Unit,
    onCreateGroup: (String, String, List<String>) -> Unit,
    onOpenChatByQr: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showNewGroupDialog by remember { mutableStateOf(false) }
    var showQrScannerDialog by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val blockedSet = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val pendingIncoming = remember(friendRequests, currentUser.userId) {
        friendRequests.filter { it.toUid == currentUser.userId && it.status == FriendRequestStatus.PENDING.name }
    }
    val displayedDirectory = remember(searchQuery, searchResults, directoryUsers, blockedSet) {
        val base = if (searchQuery.isNotBlank()) searchResults else directoryUsers
        base.filter { it.userId !in blockedSet }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Contacts & People") },
                actions = {
                    IconButton(
                        onClick = {
                            if (!hasCameraPermission) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                            showQrScannerDialog = true
                        },
                        modifier = Modifier.testTag("scan_qr_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR Profile")
                    }
                    IconButton(
                        onClick = { showNewGroupDialog = true },
                        modifier = Modifier.testTag("new_group_button")
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = "Create Group")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Find & Chat") })
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Requests (${pendingIncoming.size})") }
                )
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Blocked") })
            }

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            onSearch(it)
                        },
                        placeholder = { Text("Search @username or T98-XXXXXX...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("contacts_search_input")
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (displayedDirectory.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.PersonAdd,
                                    title = "No users found",
                                    subtitle = "Invite friends to join THE98 CHAT and search them by @username or THE98 ID."
                                )
                            }
                        } else {
                            items(displayedDirectory, key = { it.userId }) { user ->
                                val isFav = user.userId in favouriteUids
                                ListItem(
                                    modifier = Modifier.clickable { onOpenDirectChat(user) },
                                    leadingContent = {
                                        UserAvatar(
                                            name = user.displayName,
                                            photoUrl = user.photoUrl,
                                            isOnline = user.onlineStatus == "ONLINE" && user.showOnlineStatus
                                        )
                                    },
                                    headlineContent = { Text(user.displayName, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text("@${user.username} • ${user.the98Code}") },
                                    trailingContent = {
                                        Row {
                                            IconButton(onClick = { onToggleFavourite(user.userId, isFav) }) {
                                                Icon(
                                                    imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                                    contentDescription = "Favourite contact",
                                                    tint = if (isFav) EmeraldVibrant else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { onSendFriendRequest(user) }) {
                                                Icon(Icons.Default.PersonAdd, contentDescription = "Add friend")
                                            }
                                            IconButton(onClick = { onBlockUser(user) }) {
                                                Icon(Icons.Default.Block, contentDescription = "Block user")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    if (pendingIncoming.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.PersonAdd,
                            title = "No pending friend requests",
                            subtitle = "Incoming requests from other THE98 CHAT users appear here."
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(pendingIncoming, key = { it.id }) { req ->
                                ListItem(
                                    leadingContent = { UserAvatar(name = req.fromName, photoUrl = req.fromPhotoUrl) },
                                    headlineContent = { Text(req.fromName, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text("@${req.fromUsername}") },
                                    trailingContent = {
                                        Row {
                                            IconButton(onClick = { onRespondRequest(req.id, true) }) {
                                                Icon(Icons.Default.Check, contentDescription = "Accept", tint = EmeraldVibrant)
                                            }
                                            IconButton(onClick = { onRespondRequest(req.id, false) }) {
                                                Icon(Icons.Default.Close, contentDescription = "Decline", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                2 -> {
                    if (blockedUsers.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.Block,
                            title = "No blocked users",
                            subtitle = "Blocked contacts cannot message or call you."
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(blockedUsers, key = { it.id }) { blocked ->
                                ListItem(
                                    headlineContent = { Text(blocked.blockedName.ifBlank { blocked.blockedUid }) },
                                    trailingContent = {
                                        TextButton(onClick = { onUnblockUser(blocked.blockedUid) }) {
                                            Text("Unblock")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        val selectedMembers = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("Create New Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Group Name") })
                    OutlinedTextField(value = groupDesc, onValueChange = { groupDesc = it }, label = { Text("Description") })
                    Spacer(Modifier.height(4.dp))
                    Text("Select Members", style = MaterialTheme.typography.labelMedium)
                    directoryUsers.take(8).forEach { user ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (user.userId in selectedMembers) selectedMembers.remove(user.userId)
                                    else selectedMembers.add(user.userId)
                                }
                        ) {
                            Checkbox(
                                checked = user.userId in selectedMembers,
                                onCheckedChange = { checked ->
                                    if (checked) selectedMembers.add(user.userId)
                                    else selectedMembers.remove(user.userId)
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(user.displayName)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (groupName.isNotBlank()) {
                        onCreateGroup(groupName, groupDesc, selectedMembers.toList())
                        showNewGroupDialog = false
                    }
                }) { Text("Create Group") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showNewGroupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showQrScannerDialog) {
        QrProfileScannerDialog(
            hasCameraPermission = hasCameraPermission,
            onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onQrDetected = { raw ->
                val targetIdOrCode = QrUtils.parseUidFromQr(raw) ?: raw.trim()
                if (targetIdOrCode.isNotBlank()) {
                    showQrScannerDialog = false
                    onOpenChatByQr(targetIdOrCode)
                }
            },
            onDismiss = { showQrScannerDialog = false }
        )
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun QrProfileScannerDialog(
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onQrDetected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var manualInput by remember { mutableStateOf("") }
    var scannedOnce by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scan THE98 QR Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasCameraPermission) {
                    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                    val scanner = remember { BarcodeScanning.getClient() }
                    DisposableEffect(Unit) {
                        onDispose {
                            cameraExecutor.shutdown()
                            scanner.close()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    val cameraProvider = providerFuture.get()
                                    val preview = Preview.Builder().build().apply {
                                        surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null && !scannedOnce) {
                                            val input = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            scanner.process(input)
                                                .addOnSuccessListener { barcodes ->
                                                    val value = barcodes.firstNotNullOfOrNull { it.rawValue }
                                                    if (!value.isNullOrBlank() && !scannedOnce) {
                                                        scannedOnce = true
                                                        onQrDetected(value)
                                                    }
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }
                                    try {
                                        cameraProvider.unbindAll()
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    } catch (_: Exception) {
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            }
                        )
                    }
                } else {
                    Text(
                        "Camera permission is required to scan a THE98 CHAT QR code, or enter a THE98 ID below.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onRequestPermission) {
                        Text("Grant Camera Permission")
                    }
                }

                OutlinedTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it },
                    label = { Text("Or enter T98-XXXXXX / QR link") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (manualInput.isNotBlank()) onQrDetected(manualInput) },
                enabled = manualInput.isNotBlank()
            ) {
                Text("Open Chat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
