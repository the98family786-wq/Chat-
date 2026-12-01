package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.authentication.AuthRepository
import com.example.authentication.AuthScreen
import com.example.authentication.AuthViewModel
import com.example.calls.ActiveCallScreen
import com.example.calls.CallViewModel
import com.example.calls.CallsTabScreen
import com.example.chat.ArchivedChatsScreen
import com.example.chat.ChatRoomScreen
import com.example.chat.ChatViewModel
import com.example.chat.ChatsListScreen
import com.example.chat.MediaManagerScreen
import com.example.chat.StarredMessagesScreen
import com.example.communities.CommunitiesTabScreen
import com.example.contacts.ContactsScreen
import com.example.contacts.SocialViewModel
import com.example.database.SettingsDataStore
import com.example.firebase.CallStatus
import com.example.firebase.FirebaseModule
import com.example.firebase.UiState
import com.example.firebase.UserProfile
import com.example.firebase.authStateFlow
import com.example.groups.GroupInfoScreen
import com.example.notifications.NotificationsScreen
import com.example.profile.ProfileScreen
import com.example.settings.ProfileSettingsViewModel
import com.example.settings.SettingsScreen
import com.example.status.StatusTabScreen
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.The98ChatTheme
import com.example.utils.BiometricLockHelper
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable data class ChatRoomRoute(val chatId: String)
@Serializable object ContactsRoute
@Serializable object ProfileRoute
@Serializable object SettingsRoute
@Serializable object ArchivedRoute
@Serializable object StarredRoute
@Serializable object MediaManagerRoute
@Serializable object NotificationsRoute
@Serializable data class GroupInfoRoute(val groupId: String)
@Serializable data class ActiveCallRoute(val callId: String)

@Composable
fun The98AppRoot(
    deepLinkType: String? = null,
    deepLinkTargetId: String? = null
) {
    val context = LocalContext.current
    val settingsStore = remember { SettingsDataStore(context.applicationContext) }
    val localPrefs by settingsStore.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = com.example.database.LocalAppPreferences()
    )

    The98ChatTheme(themeMode = localPrefs.themeMode) {
        val currentUser by FirebaseModule.auth.authStateFlow()
            .collectAsStateWithLifecycle(initialValue = FirebaseModule.auth.currentUser)

        val user = currentUser
        if (user == null) {
            val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory(context))
            AuthScreen(viewModel = authViewModel, isOnboardingProfile = false)
        } else {
            val uid = user.uid
            key(uid) {
                val authViewModel: AuthViewModel = viewModel(key = "auth_$uid", factory = AuthViewModel.Factory(context))
                val profileState by authViewModel.observeProfileState(uid)
                    .collectAsStateWithLifecycle(initialValue = AuthRepository.ProfileLoadState.Loading)

                when (val state = profileState) {
                    AuthRepository.ProfileLoadState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    AuthRepository.ProfileLoadState.Missing -> {
                        AuthScreen(viewModel = authViewModel, isOnboardingProfile = true)
                    }
                    is AuthRepository.ProfileLoadState.Error -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Firebase Setup Needed", style = MaterialTheme.typography.titleLarge)
                                Text(state.message, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = { authViewModel.signOut() }) {
                                    Text("Back to Sign In")
                                }
                            }
                        }
                    }
                    is AuthRepository.ProfileLoadState.Loaded -> {
                        var isUnlocked by rememberSaveable(uid, localPrefs.appLockEnabled) {
                            mutableStateOf(!localPrefs.appLockEnabled)
                        }
                        if (!isUnlocked && localPrefs.appLockEnabled) {
                            AppLockGateScreen(
                                expectedPin = localPrefs.appLockPin,
                                onUnlocked = { isUnlocked = true }
                            )
                        } else {
                            AuthenticatedAppShell(
                                currentUserId = uid,
                                currentUser = state.profile,
                                deepLinkType = deepLinkType,
                                deepLinkTargetId = deepLinkTargetId
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockGateScreen(
    expectedPin: String,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (activity != null && BiometricLockHelper.isBiometricAvailable(activity)) {
            BiometricLockHelper.authenticate(
                activity = activity,
                onSuccess = onUnlocked,
                onError = { errorText = it }
            )
        }
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text("THE98 CHAT Locked", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it.filter(Char::isDigit).take(6); errorText = null },
                label = { Text("Enter PIN") },
                singleLine = true
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                if (expectedPin.isBlank() || pinInput == expectedPin) onUnlocked()
                else errorText = "Incorrect PIN"
            }) { Text("Unlock") }
            if (activity != null && BiometricLockHelper.isBiometricAvailable(activity)) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    BiometricLockHelper.authenticate(
                        activity = activity,
                        onSuccess = onUnlocked,
                        onError = { errorText = it }
                    )
                }) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Use Biometrics")
                }
            }
            errorText?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    currentUser: UserProfile,
    deepLinkType: String?,
    deepLinkTargetId: String?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val chatViewModel: ChatViewModel = viewModel(
        key = "chat_$currentUserId",
        factory = ChatViewModel.Factory(context, currentUserId)
    )
    val socialViewModel: SocialViewModel = viewModel(
        key = "social_$currentUserId",
        factory = SocialViewModel.Factory(currentUserId)
    )
    val callViewModel: CallViewModel = viewModel(
        key = "call_$currentUserId",
        factory = CallViewModel.Factory(context, currentUserId)
    )
    val settingsViewModel: ProfileSettingsViewModel = viewModel(
        key = "settings_$currentUserId",
        factory = ProfileSettingsViewModel.Factory(context, currentUserId)
    )

    val chatsState by chatViewModel.chatsState.collectAsStateWithLifecycle()
    val folders by chatViewModel.folders.collectAsStateWithLifecycle()
    val userSettings by chatViewModel.userSettings.collectAsStateWithLifecycle()
    val starredMessages by chatViewModel.starredMessages.collectAsStateWithLifecycle()
    val mediaMessages by chatViewModel.mediaMessages.collectAsStateWithLifecycle()

    val directoryUsers by socialViewModel.directoryUsers.collectAsStateWithLifecycle()
    val friendRequests by socialViewModel.friendRequests.collectAsStateWithLifecycle()
    val blockedUsers by socialViewModel.blockedUsers.collectAsStateWithLifecycle()
    val groups by socialViewModel.groups.collectAsStateWithLifecycle()
    val communities by socialViewModel.communities.collectAsStateWithLifecycle()
    val statuses by socialViewModel.statuses.collectAsStateWithLifecycle()
    val notifications by socialViewModel.notifications.collectAsStateWithLifecycle()
    val socialAction by socialViewModel.actionState.collectAsStateWithLifecycle()

    val callsState by callViewModel.callHistoryState.collectAsStateWithLifecycle()
    val localPrefs by settingsViewModel.localPrefs.collectAsStateWithLifecycle()

    // Request POST_NOTIFICATIONS on Android 13+
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(socialAction.feedback) {
        socialAction.feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            socialViewModel.clearFeedback()
        }
    }

    // Handle FCM notification tap-to-open navigation
    LaunchedEffect(deepLinkType, deepLinkTargetId) {
        if (!deepLinkTargetId.isNullOrBlank()) {
            when (deepLinkType) {
                "INCOMING_CALL" -> navController.navigate(ActiveCallRoute(deepLinkTargetId))
                "PRIVATE_MESSAGE", "GROUP_MESSAGE", "GROUP_INVITE", "STATUS_REPLY" ->
                    navController.navigate(ChatRoomRoute(deepLinkTargetId))
                "FRIEND_REQUEST" -> navController.navigate(ContactsRoute)
            }
        }
    }

    // Incoming call real-time detector
    val ringingIncomingCall = (callsState as? UiState.Success)?.data?.firstOrNull {
        it.calleeId == currentUserId && it.status == CallStatus.RINGING.name
    }

    val unreadNotifCount = notifications.count { !it.read }
    val allChats = (chatsState as? UiState.Success)?.data.orEmpty()

    NavHost(navController = navController, startDestination = HomeRoute) {
        composable<HomeRoute> {
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var showSearch by rememberSaveable { mutableStateOf(false) }
            var searchQuery by rememberSaveable { mutableStateOf("") }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        Column {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = EmeraldPrimary,
                                    titleContentColor = Color.White,
                                    actionIconContentColor = Color.White
                                ),
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Image(
                                            painter = painterResource(id = R.drawable.the98_chat_logo_1795948512836),
                                            contentDescription = "THE98 CHAT",
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("THE98 CHAT", fontWeight = FontWeight.Bold)
                                    }
                                },
                                actions = {
                                    IconButton(
                                        onClick = { showSearch = !showSearch },
                                        modifier = Modifier.testTag("home_search_button")
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = "Search")
                                    }
                                    IconButton(
                                        onClick = { navController.navigate(NotificationsRoute) },
                                        modifier = Modifier.testTag("home_notifications_button")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (unreadNotifCount > 0) {
                                                    Badge { Text(unreadNotifCount.toString()) }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                        }
                                    }
                                    IconButton(
                                        onClick = { navController.navigate(ProfileRoute) },
                                        modifier = Modifier.testTag("home_profile_button")
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = "Profile")
                                    }
                                    IconButton(
                                        onClick = { navController.navigate(SettingsRoute) },
                                        modifier = Modifier.testTag("home_settings_button")
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                                    }
                                }
                            )
                            if (showSearch) {
                                Surface(color = MaterialTheme.colorScheme.surface) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search chats, messages, people...") },
                                        singleLine = true,
                                        trailingIcon = {
                                            IconButton(onClick = {
                                                searchQuery = ""
                                                showSearch = false
                                            }) { Icon(Icons.Default.Close, contentDescription = "Close") }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (ringingIncomingCall != null) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = EmeraldVibrant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Incoming ${ringingIncomingCall.callType} Call", color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(ringingIncomingCall.callerName, color = Color.White)
                                        }
                                        Button(onClick = {
                                            navController.navigate(ActiveCallRoute(ringingIncomingCall.id))
                                        }) {
                                            Text("Answer")
                                        }
                                    }
                                }
                            }
                        }
                    },
                    floatingActionButton = {
                        if (selectedTab == 0) {
                            FloatingActionButton(
                                onClick = { navController.navigate(ContactsRoute) },
                                containerColor = EmeraldVibrant,
                                contentColor = Color.White,
                                modifier = Modifier.testTag("new_chat_fab")
                            ) {
                                Icon(Icons.Default.AddComment, contentDescription = "New Chat or Group")
                            }
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                                val navItems = listOf(
                                    Triple(0, "Chats", Icons.Default.Chat),
                                    Triple(1, "Updates", Icons.Default.Update),
                                    Triple(2, "Communities", Icons.Default.Groups),
                                    Triple(3, "Calls", Icons.Default.Call)
                                )
                                navItems.forEach { (idx, label, icon) ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("nav_tab_${label.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail {
                                listOf(
                                    Triple(0, "Chats", Icons.Default.Chat),
                                    Triple(1, "Updates", Icons.Default.Update),
                                    Triple(2, "Communities", Icons.Default.Groups),
                                    Triple(3, "Calls", Icons.Default.Call)
                                ).forEach { (idx, label, icon) ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (selectedTab) {
                                0 -> ChatsListScreen(
                                    chatsState = chatsState,
                                    folders = folders,
                                    userSettings = userSettings,
                                    directoryUsers = directoryUsers,
                                    currentUserId = currentUserId,
                                    searchQuery = searchQuery,
                                    onOpenChat = { chatId -> navController.navigate(ChatRoomRoute(chatId)) },
                                    onOpenArchived = { navController.navigate(ArchivedRoute) },
                                    onToggleArchive = { chatId, archived -> chatViewModel.toggleArchiveChat(chatId, archived) },
                                    onCreateFolder = { name, ids -> chatViewModel.createFolder(name, ids) }
                                )
                                1 -> StatusTabScreen(
                                    currentUser = currentUser,
                                    statuses = statuses,
                                    isPosting = socialAction.isPostingStatus,
                                    onPostTextStatus = { text, hex, privacy ->
                                        socialViewModel.postTextStatus(currentUser, text, hex, privacy)
                                    },
                                    onPostMediaStatus = { uri, type, caption, privacy ->
                                        socialViewModel.postMediaStatus(currentUser, uri, type, caption, privacy)
                                    },
                                    onMarkViewed = { socialViewModel.markStatusViewed(it) },
                                    onReplyStatus = { status, reply ->
                                        socialViewModel.replyToStatus(currentUser, status, reply)
                                    }
                                )
                                2 -> CommunitiesTabScreen(
                                    communities = communities,
                                    groups = groups,
                                    currentUserId = currentUserId,
                                    onCreateCommunity = { name, desc ->
                                        socialViewModel.createCommunity(name, desc, currentUser.displayName)
                                    },
                                    onOpenChat = { chatId -> navController.navigate(ChatRoomRoute(chatId)) },
                                    onAddGroupToCommunity = { commId, group ->
                                        socialViewModel.addGroupToCommunity(commId, group)
                                    }
                                )
                                3 -> CallsTabScreen(
                                    callsState = callsState,
                                    contacts = directoryUsers,
                                    currentUserId = currentUserId,
                                    onStartCall = { peer, type ->
                                        callViewModel.startOutgoingCall(currentUser, peer, type) { callId ->
                                            navController.navigate(ActiveCallRoute(callId))
                                        }
                                    },
                                    onOpenCallSession = { callId ->
                                        navController.navigate(ActiveCallRoute(callId))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        composable<ChatRoomRoute> { entry ->
            val route = entry.toRoute<ChatRoomRoute>()
            ChatRoomScreen(
                chatId = route.chatId,
                currentUser = currentUser,
                allChats = allChats,
                directoryUsers = directoryUsers,
                wallpaperId = localPrefs.chatWallpaperId,
                translationLang = localPrefs.translationTargetLang,
                chatViewModel = chatViewModel,
                onBack = { navController.popBackStack() },
                onStartCall = { peer, type ->
                    callViewModel.startOutgoingCall(currentUser, peer, type) { callId ->
                        navController.navigate(ActiveCallRoute(callId))
                    }
                },
                onOpenGroupInfo = { groupId ->
                    navController.navigate(GroupInfoRoute(groupId))
                }
            )
        }

        composable<ContactsRoute> {
            ContactsScreen(
                currentUser = currentUser,
                directoryUsers = directoryUsers,
                searchResults = socialAction.searchResults,
                friendRequests = friendRequests,
                blockedUsers = blockedUsers,
                favouriteUids = userSettings?.favouriteUids.orEmpty(),
                onBack = { navController.popBackStack() },
                onSearch = { q -> socialViewModel.searchUsers(q) },
                onOpenDirectChat = { peer ->
                    socialViewModel.openDirectChat(currentUser, peer) { chatId ->
                        navController.navigate(ChatRoomRoute(chatId))
                    }
                },
                onSendFriendRequest = { target -> socialViewModel.sendFriendRequest(currentUser, target) },
                onRespondRequest = { id, accept -> socialViewModel.respondToFriendRequest(id, accept) },
                onBlockUser = { target -> socialViewModel.blockUser(target) },
                onUnblockUser = { uid -> socialViewModel.unblockUser(uid) },
                onToggleFavourite = { uid, isFav -> socialViewModel.toggleFavourite(uid, isFav) },
                onCreateGroup = { name, desc, members ->
                    socialViewModel.createGroup(name, desc, members, currentUser.displayName) { chatId ->
                        navController.navigate(ChatRoomRoute(chatId))
                    }
                },
                onOpenChatByQr = { uidOrCode ->
                    socialViewModel.openDirectChatByUid(currentUser, uidOrCode) { chatId ->
                        navController.navigate(ChatRoomRoute(chatId))
                    }
                }
            )
        }

        composable<ProfileRoute> {
            ProfileScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
                onOpenStarred = { navController.navigate(StarredRoute) },
                onOpenMediaManager = { navController.navigate(MediaManagerRoute) }
            )
        }

        composable<ArchivedRoute> {
            val archivedIds = userSettings?.archivedChatIds.orEmpty()
            ArchivedChatsScreen(
                archivedChats = allChats.filter { it.id in archivedIds },
                currentUserId = currentUserId,
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId -> navController.navigate(ChatRoomRoute(chatId)) },
                onUnarchive = { chatId -> chatViewModel.toggleArchiveChat(chatId, true) }
            )
        }

        composable<StarredRoute> {
            StarredMessagesScreen(
                starredMessages = starredMessages,
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId -> navController.navigate(ChatRoomRoute(chatId)) }
            )
        }

        composable<MediaManagerRoute> {
            MediaManagerScreen(
                mediaMessages = mediaMessages,
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId -> navController.navigate(ChatRoomRoute(chatId)) }
            )
        }

        composable<NotificationsRoute> {
            NotificationsScreen(
                notifications = notifications,
                onBack = { navController.popBackStack() },
                onNotificationClick = { item ->
                    socialViewModel.markNotificationRead(item.id)
                    when (item.notificationType) {
                        "INCOMING_CALL" -> if (item.targetId.isNotBlank()) navController.navigate(ActiveCallRoute(item.targetId))
                        "FRIEND_REQUEST" -> navController.navigate(ContactsRoute)
                        else -> if (item.targetId.isNotBlank()) navController.navigate(ChatRoomRoute(item.targetId))
                    }
                }
            )
        }

        composable<GroupInfoRoute> { entry ->
            val route = entry.toRoute<GroupInfoRoute>()
            val group = groups.firstOrNull { it.id == route.groupId }
            GroupInfoScreen(
                group = group,
                currentUserId = currentUserId,
                directoryUsers = directoryUsers,
                onBack = { navController.popBackStack() },
                onToggleAnnouncementOnly = { socialViewModel.toggleAnnouncementOnly(it) },
                onToggleAdmin = { g, uid, makeAdmin -> socialViewModel.toggleGroupAdmin(g, uid, makeAdmin) }
            )
        }

        composable<ActiveCallRoute> { entry ->
            val route = entry.toRoute<ActiveCallRoute>()
            ActiveCallScreen(
                callId = route.callId,
                currentUserId = currentUserId,
                callViewModel = callViewModel,
                onClose = { navController.popBackStack() }
            )
        }
    }
}
