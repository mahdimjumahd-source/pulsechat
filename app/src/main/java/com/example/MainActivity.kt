package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppPreferences
import com.example.data.CallSession
import com.example.data.ChatRepository
import com.example.data.Conversation
import com.example.data.FriendRequest
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.PulseChatViewModel
import com.example.ui.components.AboutAndDeveloperDialog
import com.example.ui.components.LanguageSelectorButton
import com.example.ui.components.SplashBrandScreen
import com.example.ui.components.ThemeToggleButton
import com.example.ui.components.WallpaperPickerDialog
import com.example.ui.components.YouTubeGlyph
import com.example.ui.components.openYouTubeChannel
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.IncomingCallBanner
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.conversationPeerUid
import com.example.audio.NotificationTone
import com.example.audio.PulseSoundEngine
import com.example.audio.RingtoneOption
import com.example.ai.configureAppCheck
import com.example.notifications.PulseNotificationHelper
import com.example.service.IncomingCallRingService
import com.example.ui.AiChatViewModel
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.FriendRequestsQueueCard
import com.example.ui.theme.LocalPulseColors
import com.example.ui.theme.PulseChatTheme
import com.example.util.performSignOut
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

private enum class MainTab(val testTag: String) {
    CHATS("tab_chats"),
    FRIENDS("tab_friends"),
    GROUPS("tab_groups"),
    AI("tab_ai"),
    PROFILE("tab_profile"),
}

class MainActivity : ComponentActivity() {
    private val pendingConversationId = mutableStateOf<String?>(null)
    private val pendingTargetTab = mutableStateOf<String?>(null)
    private val pendingCallId = mutableStateOf<String?>(null)
    private val pendingCallAction = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        PulseNotificationHelper.createNotificationChannels(applicationContext)
        extractNotificationTarget(intent)
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    PulseNotificationHelper.saveFcmToken(applicationContext, token)
                }
            }
        } catch (_: Exception) {
            // Safe fallback if Play Services / FCM is unavailable on device
        }
        val preferences = AppPreferences(applicationContext)
        setContent {
            PulseChatRoot(
                preferences = preferences,
                pendingConversationId = pendingConversationId.value,
                pendingTargetTab = pendingTargetTab.value,
                pendingCallId = pendingCallId.value,
                pendingCallAction = pendingCallAction.value,
                onConsumeNotificationTarget = {
                    pendingConversationId.value = null
                    pendingTargetTab.value = null
                    pendingCallId.value = null
                    pendingCallAction.value = null
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationTarget(intent)
    }

    private fun extractNotificationTarget(intent: Intent?) {
        val convId = intent?.getStringExtra(PulseNotificationHelper.EXTRA_CONVERSATION_ID)
            ?: intent?.getStringExtra("conversationId")
        val type = intent?.getStringExtra("type")
        val tab = intent?.getStringExtra(PulseNotificationHelper.EXTRA_TARGET_TAB)
            ?: when (type) {
                "friend_request" -> PulseNotificationHelper.TAB_FRIENDS
                "message" -> if (!convId.isNullOrBlank()) PulseNotificationHelper.TAB_CHATS else null
                else -> null
            }
        val callId = intent?.getStringExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ID)
            ?: intent?.getStringExtra("callId")
        val callAction = intent?.getStringExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ACTION)
        if (!convId.isNullOrBlank()) pendingConversationId.value = convId
        if (!tab.isNullOrBlank()) pendingTargetTab.value = tab
        if (!callId.isNullOrBlank()) {
            pendingCallId.value = callId
            pendingCallAction.value = callAction
            enableShowOverLockScreen()
        }
    }

    private fun enableShowOverLockScreen() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun PulseChatRoot(
    preferences: AppPreferences,
    pendingConversationId: String? = null,
    pendingTargetTab: String? = null,
    pendingCallId: String? = null,
    pendingCallAction: String? = null,
    onConsumeNotificationTarget: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val savedLangCode by preferences.languageCode.collectAsStateWithLifecycle(initialValue = "ar")
    val themeMode by preferences.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val chatWallpaper by preferences.chatWallpaper.collectAsStateWithLifecycle(initialValue = "preset:emerald_mist")
    val soundEffectsMuted by preferences.soundEffectsMuted.collectAsStateWithLifecycle(initialValue = false)
    val vibrationEnabled by preferences.vibrationEnabled.collectAsStateWithLifecycle(initialValue = true)
    val notificationToneCode by preferences.notificationTone.collectAsStateWithLifecycle(initialValue = "horizon")
    val ringtoneCode by preferences.ringtoneOption.collectAsStateWithLifecycle(initialValue = "horizon_ring")

    LaunchedEffect(soundEffectsMuted, vibrationEnabled, notificationToneCode, ringtoneCode) {
        PulseSoundEngine.soundEffectsMuted = soundEffectsMuted
        PulseSoundEngine.vibrationEnabled = vibrationEnabled
        PulseSoundEngine.selectedNotificationTone = NotificationTone.fromCode(notificationToneCode)
        PulseSoundEngine.selectedRingtone = RingtoneOption.fromCode(ringtoneCode)
    }

    val language = remember(savedLangCode) { AppLanguage.fromCode(savedLangCode) }
    val strings = remember(language) { stringsFor(language) }
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val onSelectLanguage: (AppLanguage) -> Unit = { newLang ->
        scope.launch { preferences.setLanguage(newLang.code) }
    }
    val onSelectThemeMode: (ThemeMode) -> Unit = { newMode ->
        scope.launch { preferences.setThemeMode(newMode) }
    }
    val onToggleTheme: () -> Unit = {
        val next = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
        onSelectThemeMode(next)
    }

    var showSplash by remember { mutableStateOf(true) }
    val notifContext = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )
    LaunchedEffect(showSplash) {
        if (!showSplash && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                notifContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalAppStrings provides strings,
        LocalLayoutDirection provides language.layoutDirection,
    ) {
        PulseChatTheme(darkTheme = isDark, isArabic = language.isArabic) {
            val user = currentUser
            if (showSplash) {
                SplashBrandScreen(onFinish = { showSplash = false })
            } else if (user == null) {
                AuthScreen(
                    isDark = isDark,
                    onToggleTheme = onToggleTheme,
                    onSelectLanguage = onSelectLanguage,
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                )
            } else {
                key(user.uid) {
                    AuthenticatedPulseChat(
                        currentUserId = user.uid,
                        initialDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "PulseChat",
                        initialEmail = user.email.orEmpty(),
                        initialPhotoUrl = user.photoUrl?.toString(),
                        currentLanguage = language,
                        themeMode = themeMode,
                        isDark = isDark,
                        chatWallpaper = chatWallpaper,
                        onSelectLanguage = onSelectLanguage,
                        onSelectThemeMode = onSelectThemeMode,
                        onToggleTheme = onToggleTheme,
                        onSelectWallpaper = { value ->
                            scope.launch { preferences.setChatWallpaper(value) }
                        },
                        soundEffectsMuted = soundEffectsMuted,
                        vibrationEnabled = vibrationEnabled,
                        selectedNotificationTone = notificationToneCode,
                        selectedRingtone = ringtoneCode,
                        onToggleSoundMuted = { muted ->
                            PulseSoundEngine.soundEffectsMuted = muted
                            scope.launch { preferences.setSoundEffectsMuted(muted) }
                        },
                        onToggleVibration = { enabled ->
                            PulseSoundEngine.vibrationEnabled = enabled
                            scope.launch { preferences.setVibrationEnabled(enabled) }
                        },
                        onSelectNotificationTone = { code ->
                            PulseSoundEngine.selectedNotificationTone = NotificationTone.fromCode(code)
                            scope.launch { preferences.setNotificationTone(code) }
                        },
                        onSelectRingtone = { code ->
                            PulseSoundEngine.selectedRingtone = RingtoneOption.fromCode(code)
                            scope.launch { preferences.setRingtoneOption(code) }
                        },
                        pendingConversationId = pendingConversationId,
                        pendingTargetTab = pendingTargetTab,
                        pendingCallId = pendingCallId,
                        pendingCallAction = pendingCallAction,
                        onConsumeNotificationTarget = onConsumeNotificationTarget,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPulseChat(
    currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    initialPhotoUrl: String?,
    currentLanguage: AppLanguage,
    themeMode: ThemeMode,
    isDark: Boolean,
    chatWallpaper: String,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectWallpaper: (String) -> Unit,
    soundEffectsMuted: Boolean,
    vibrationEnabled: Boolean,
    selectedNotificationTone: String,
    selectedRingtone: String,
    onToggleSoundMuted: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onSelectNotificationTone: (String) -> Unit,
    onSelectRingtone: (String) -> Unit,
    pendingConversationId: String? = null,
    pendingTargetTab: String? = null,
    pendingCallId: String? = null,
    pendingCallAction: String? = null,
    onConsumeNotificationTarget: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PulseChatViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PulseChatViewModel(
                    repository = ChatRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                    initialEmail = initialEmail,
                    initialPhotoUrl = initialPhotoUrl,
                    initialLanguageCode = currentLanguage.code,
                    initialThemeMode = themeMode.code,
                )
            }
        },
    )

    var isAppInForeground by remember { mutableStateOf(true) }

    // Real-time online/offline presence tied to Activity lifecycle
    DisposableEffect(lifecycleOwner, currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    viewModel.setPresence(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    viewModel.setPresence(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val profileState by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val requestsState by viewModel.friendRequests.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val callsState by viewModel.calls.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessages.collectAsStateWithLifecycle()
    val activeCallId by viewModel.activeCallId.collectAsStateWithLifecycle()
    val peerProfile by viewModel.observedPeerProfile.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchPerformed by viewModel.searchPerformed.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val userPrivate = (profileState as? UiState.Success)?.data
    val requests = (requestsState as? UiState.Success)?.data.orEmpty()
    val allConversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val directAndGroupChats = allConversations
    val groups = remember(allConversations) {
        allConversations.filter { it.type == Conversation.TYPE_GROUP }
    }
    val friends = remember(requests) { viewModel.acceptedFriendsFrom(requests) }
    val calls = (callsState as? UiState.Success)?.data.orEmpty()

    val incomingPendingRequests = remember(requests, currentUserId) {
        requests.filter { it.status == FriendRequest.STATUS_PENDING && it.toUid == currentUserId }
    }
    val pendingIncomingCount = incomingPendingRequests.size
    val totalUnreadChats = remember(allConversations, currentUserId) {
        allConversations.sumOf { (it.unreadCounts[currentUserId] ?: 0L).toInt() }
    }

    val activeConversation = remember(allConversations, selectedConversationId) {
        allConversations.firstOrNull { it.id == selectedConversationId }
    }
    val activeMessages = (activeMessagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(activeConversation?.id) {
        val peerUid = activeConversation?.let { conversationPeerUid(it, currentUserId) }
        viewModel.observePeer(peerUid)
    }

    val incomingRingingCall = remember(calls, currentUserId, activeCallId) {
        calls.firstOrNull {
            it.status == CallSession.STATUS_RINGING &&
                it.calleeId == currentUserId &&
                it.id != activeCallId
        }
    }
    val activeCall = remember(calls, activeCallId) {
        activeCallId?.let { id ->
            calls.firstOrNull {
                it.id == id && (it.status == CallSession.STATUS_RINGING || it.status == CallSession.STATUS_ACCEPTED)
            }
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.CHATS) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showFriendRequestsSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val pulse = LocalPulseColors.current

    // Activity-scoped AI ViewModel so switching tabs NEVER cancels an in-flight Gemini request
    val aiChatViewModel: AiChatViewModel = viewModel()
    val aiState by aiChatViewModel.uiState.collectAsStateWithLifecycle()
    var lastHandledAiEvent by remember { mutableStateOf(aiState.completedEventCounter) }
    LaunchedEffect(aiState.completedEventCounter) {
        if (aiState.completedEventCounter > lastHandledAiEvent) {
            lastHandledAiEvent = aiState.completedEventCounter
            if (currentTab != MainTab.AI) {
                snackbarHostState.showSnackbar(strings.aiReplyReady)
            }
        }
    }

    // Sync saved/fresh FCM token to Firestore /users/{uid} so backend Cloud Functions can wake this device
    LaunchedEffect(userPrivate?.userId) {
        if (userPrivate != null) {
            val savedToken = PulseNotificationHelper.getSavedFcmToken(context)
            if (!savedToken.isNullOrBlank()) {
                viewModel.syncFcmToken(savedToken)
            }
            try {
                FirebaseMessaging.getInstance().token.addOnSuccessListener { fresh ->
                    if (!fresh.isNullOrBlank()) {
                        PulseNotificationHelper.saveFcmToken(context, fresh)
                        viewModel.syncFcmToken(fresh)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // Navigate directly to the conversation/tab or handle incoming call notification actions
    LaunchedEffect(pendingConversationId, pendingTargetTab, pendingCallId, pendingCallAction) {
        if (!pendingCallId.isNullOrBlank()) {
            IncomingCallRingService.stop(context)
            when (pendingCallAction) {
                "accept" -> viewModel.acceptCall(pendingCallId)
                "decline" -> viewModel.declineCall(pendingCallId)
            }
            onConsumeNotificationTarget()
        } else if (!pendingConversationId.isNullOrBlank()) {
            currentTab = MainTab.CHATS
            viewModel.selectConversation(pendingConversationId)
            onConsumeNotificationTarget()
        } else if (pendingTargetTab == PulseNotificationHelper.TAB_FRIENDS) {
            viewModel.selectConversation(null)
            currentTab = MainTab.FRIENDS
            onConsumeNotificationTarget()
        } else if (pendingTargetTab == PulseNotificationHelper.TAB_CHATS) {
            currentTab = MainTab.CHATS
            onConsumeNotificationTarget()
        }
    }

    // Track already-seen items so we only notify on genuinely new events after initial sync
    var requestsInitialized by remember { mutableStateOf(false) }
    val seenFriendRequestIds = remember { mutableSetOf<String>() }
    LaunchedEffect(requestsState) {
        if (requestsState is UiState.Success) {
            val list = (requestsState as UiState.Success<List<FriendRequest>>).data
            val incomingPending = list.filter {
                it.status == FriendRequest.STATUS_PENDING && it.toUid == currentUserId
            }
            if (!requestsInitialized) {
                seenFriendRequestIds.addAll(incomingPending.map { it.id })
                requestsInitialized = true
            } else {
                incomingPending.forEach { req ->
                    if (seenFriendRequestIds.add(req.id)) {
                        PulseNotificationHelper.showNotification(
                            context = context,
                            title = req.fromName.ifBlank { strings.appName },
                            body = strings.incomingRequests,
                            notificationId = ("fr_${req.id}").hashCode(),
                            targetTab = PulseNotificationHelper.TAB_FRIENDS,
                        )
                        PulseSoundEngine.playReceiveMessage(context)
                    }
                }
            }
        }
    }

    var callsInitialized by remember { mutableStateOf(false) }
    val seenCallIds = remember { mutableSetOf<String>() }
    LaunchedEffect(callsState) {
        if (callsState is UiState.Success) {
            val list = (callsState as UiState.Success<List<CallSession>>).data
            val ringing = list.filter {
                it.status == CallSession.STATUS_RINGING &&
                    it.calleeId == currentUserId &&
                    it.id != activeCallId
            }
            if (!callsInitialized) {
                seenCallIds.addAll(ringing.map { it.id })
                callsInitialized = true
            } else {
                ringing.forEach { call ->
                    if (seenCallIds.add(call.id)) {
                        val body = if (call.type == CallSession.TYPE_VIDEO) {
                            strings.incomingVideoCall
                        } else {
                            strings.incomingVoiceCall
                        }
                        PulseNotificationHelper.showNotification(
                            context = context,
                            title = call.callerName.ifBlank { strings.appName },
                            body = body,
                            notificationId = ("call_${call.id}").hashCode(),
                            conversationId = call.conversationId.ifBlank { null },
                            isCall = true,
                        )
                    }
                }
            }
        }
    }

    var conversationsInitialized by remember { mutableStateOf(false) }
    val lastUnreadByConversation = remember { mutableMapOf<String, Long>() }
    LaunchedEffect(conversationsState, selectedConversationId, isAppInForeground) {
        if (conversationsState is UiState.Success) {
            val list = (conversationsState as UiState.Success<List<Conversation>>).data
            if (!conversationsInitialized) {
                list.forEach { conv ->
                    lastUnreadByConversation[conv.id] = conv.unreadCounts[currentUserId] ?: 0L
                }
                conversationsInitialized = true
            } else {
                list.forEach { conv ->
                    val newUnread = conv.unreadCounts[currentUserId] ?: 0L
                    val prevUnread = lastUnreadByConversation[conv.id] ?: 0L
                    lastUnreadByConversation[conv.id] = newUnread
                    val isCurrentlyViewing = isAppInForeground && selectedConversationId == conv.id
                    if (newUnread > prevUnread &&
                        conv.lastMessageSenderId != currentUserId &&
                        !isCurrentlyViewing
                    ) {
                        val title = conv.lastMessageSenderName.ifBlank {
                            conv.title.ifBlank { strings.appName }
                        }
                        val body = conv.lastMessageText.ifBlank { strings.appName }
                        PulseNotificationHelper.showNotification(
                            context = context,
                            title = title,
                            body = body,
                            notificationId = conv.id.hashCode(),
                            conversationId = conv.id,
                            targetTab = PulseNotificationHelper.TAB_CHATS,
                        )
                        PulseSoundEngine.playReceiveMessage(context)
                    }
                }
            }
        }
    }

    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            activeCall != null -> {
                ActiveCallScreen(
                    call = activeCall,
                    currentUserId = currentUserId,
                    onEndCall = {
                        IncomingCallRingService.stop(context)
                        viewModel.endCall(activeCall.id)
                    },
                    onOfferSdp = { sdp -> viewModel.updateCallOfferSdp(activeCall.id, sdp) },
                    onAnswerSdp = { sdp -> viewModel.updateCallAnswerSdp(activeCall.id, sdp) },
                    onLocalIceCandidate = { isCaller, candidateJson ->
                        viewModel.appendIceCandidate(activeCall.id, isCaller, candidateJson)
                    },
                    onToggleScreenShare = { sharing ->
                        viewModel.setCallScreenSharing(activeCall.id, sharing)
                    },
                    onShowMessage = { msg -> viewModel.postFeedback(msg) },
                )
            }
            showQrScanner -> {
                QrScannerScreen(
                    onCodeScanned = { accountId ->
                        showQrScanner = false
                        currentTab = MainTab.FRIENDS
                        viewModel.searchUsers(accountId)
                    },
                    onClose = { showQrScanner = false },
                )
            }
            activeConversation != null -> {
                ChatDetailScreen(
                    conversation = activeConversation,
                    currentUserId = currentUserId,
                    messages = activeMessages,
                    peerProfile = peerProfile,
                    friends = friends,
                    onBack = { viewModel.selectConversation(null) },
                    onSendText = { text, replyTo ->
                        PulseSoundEngine.playSendMessage()
                        viewModel.sendTextMessage(activeConversation, text, replyTo)
                    },
                    onSendMedia = { type, label, name, mime, size, b64, replyTo ->
                        PulseSoundEngine.playSendMessage()
                        viewModel.sendMediaMessage(
                            conversation = activeConversation,
                            type = type,
                            label = label,
                            mediaName = name,
                            mediaMimeType = mime,
                            mediaSizeBytes = size,
                            mediaDataBase64 = b64,
                            replyTo = replyTo,
                        )
                    },
                    onMarkRead = { msgs -> viewModel.markRead(activeConversation, msgs) },
                    onSetTyping = { typing -> viewModel.setTyping(activeConversation, typing) },
                    onDeleteForMe = { msg -> viewModel.deleteMessageForMe(activeConversation.id, msg) },
                    onDeleteForEveryone = { msg -> viewModel.deleteMessageForEveryone(activeConversation.id, msg) },
                    onEditMessage = { msg, newText ->
                        viewModel.editMessage(activeConversation, msg, newText) { ok ->
                            if (ok) {
                                PulseSoundEngine.playClick()
                                viewModel.postFeedback(strings.messageEdited)
                            }
                        }
                    },
                    onStartVoiceCall = { peer ->
                        viewModel.initiateCall(activeConversation.id, peer, CallSession.TYPE_VOICE)
                    },
                    onStartVideoCall = { peer ->
                        viewModel.initiateCall(activeConversation.id, peer, CallSession.TYPE_VIDEO)
                    },
                    onAddMembers = { newMembers -> viewModel.addMembersToGroup(activeConversation, newMembers) },
                    onLeaveGroup = { viewModel.leaveGroup(activeConversation) {} },
                    onShowMessage = { msg -> viewModel.postFeedback(msg) },
                    chatWallpaper = chatWallpaper,
                    isDark = isDark,
                    onSelectWallpaper = { value ->
                        onSelectWallpaper(value)
                        viewModel.postFeedback(strings.wallpaperUpdated)
                    },
                )
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp
                    val screenTitle = when (currentTab) {
                        MainTab.CHATS -> strings.appName
                        MainTab.FRIENDS -> strings.tabFriends
                        MainTab.GROUPS -> strings.tabGroups
                        MainTab.AI -> strings.aiWelcomeTitle
                        MainTab.PROFILE -> strings.profileTitle
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(pulse.auroraGlowA, Color.Transparent),
                                    center = Offset(120f, 180f),
                                    radius = 900f,
                                ),
                            )
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(pulse.auroraGlowB, Color.Transparent),
                                    center = Offset(980f, 520f),
                                    radius = 850f,
                                ),
                            ),
                    ) {
                        val localDensity = LocalDensity.current
                        val isImeOpenForAi = !useRail && currentTab == MainTab.AI &&
                            WindowInsets.ime.getBottom(localDensity) > 0
                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                if (!isImeOpenForAi) {
                                TopAppBar(
                                    title = {
                                        if (currentTab == MainTab.CHATS) {
                                            Text(
                                                text = userPrivate?.accountId.orEmpty(),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                            )
                                        } else {
                                            Text(
                                                text = screenTitle,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                            )
                                        }
                                    },
                                    actions = {
                                        Surface(
                                            shape = CircleShape,
                                            color = pulse.glassSurface,
                                            border = BorderStroke(1.dp, pulse.glassBorder),
                                            modifier = Modifier.padding(end = 10.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 2.dp),
                                            ) {
                                                ThemeToggleButton(
                                                    isDark = isDark,
                                                    onToggle = {
                                                        val next = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                                                        onSelectThemeMode(next)
                                                        viewModel.updateThemePreference(next.code)
                                                    },
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .width(1.dp)
                                                        .height(18.dp)
                                                        .background(pulse.glassBorder),
                                                )
                                                LanguageSelectorButton(
                                                    onSelectLanguage = { newLang ->
                                                        onSelectLanguage(newLang)
                                                        viewModel.updateLanguagePreference(newLang.code)
                                                    },
                                                )
                                            }
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = pulse.glassSurface.copy(alpha = 0.85f),
                                    ),
                                )
                                }
                            },
                            bottomBar = {
                                if (!useRail && !isImeOpenForAi) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        shape = CircleShape,
                                        color = pulse.glassSurface,
                                        tonalElevation = 3.dp,
                                        shadowElevation = 10.dp,
                                        border = BorderStroke(1.dp, pulse.glassBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                val label = when (tab) {
                                                    MainTab.CHATS -> strings.tabChats
                                                    MainTab.FRIENDS -> strings.tabFriends
                                                    MainTab.GROUPS -> strings.tabGroups
                                                    MainTab.AI -> strings.tabAi
                                                    MainTab.PROFILE -> strings.tabProfile
                                                }
                                                val badgeCount = when (tab) {
                                                    MainTab.CHATS -> totalUnreadChats
                                                    MainTab.FRIENDS -> pendingIncomingCount
                                                    MainTab.AI -> if (aiState.isThinking && currentTab != MainTab.AI) 1 else 0
                                                    else -> 0
                                                }
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                    border = if (selected) {
                                                        BorderStroke(
                                                            1.dp,
                                                            Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd)),
                                                        )
                                                    } else {
                                                        null
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 56.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            PulseSoundEngine.playClick()
                                                            currentTab = tab
                                                        }
                                                        .testTag(tab.testTag),
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center,
                                                    ) {
                                                        val contentColor = if (selected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                        CompositionLocalProvider(
                                                            androidx.compose.material3.LocalContentColor provides contentColor,
                                                        ) {
                                                            TabIconWithBadge(
                                                                tab = tab,
                                                                selected = selected,
                                                                badgeCount = badgeCount,
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(3.dp))
                                                        Text(
                                                            text = label,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            ),
                                                            color = contentColor,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                            ) {
                                if (useRail) {
                                    NavigationRail(
                                        containerColor = pulse.glassSurface,
                                    ) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        val label = when (tab) {
                                            MainTab.CHATS -> strings.tabChats
                                            MainTab.FRIENDS -> strings.tabFriends
                                            MainTab.GROUPS -> strings.tabGroups
                                            MainTab.AI -> strings.tabAi
                                            MainTab.PROFILE -> strings.tabProfile
                                        }
                                        val badgeCount = when (tab) {
                                            MainTab.CHATS -> totalUnreadChats
                                            MainTab.FRIENDS -> pendingIncomingCount
                                            else -> 0
                                        }
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                PulseSoundEngine.playClick()
                                                currentTab = tab
                                            },
                                            icon = {
                                                TabIconWithBadge(
                                                    tab = tab,
                                                    selected = selected,
                                                    badgeCount = badgeCount,
                                                )
                                            },
                                            label = { Text(label, maxLines = 1) },
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 720.dp),
                                ) {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when (currentTab) {
                                            MainTab.CHATS -> ChatsListScreen(
                                                currentUserId = currentUserId,
                                                conversations = directAndGroupChats,
                                                friends = friends,
                                                onOpenConversation = { conv ->
                                                    PulseSoundEngine.playOpenChat()
                                                    viewModel.selectConversation(conv.id)
                                                },
                                                onStartDirectChat = { friend ->
                                                    PulseSoundEngine.playOpenChat()
                                                    viewModel.openDirectChat(friend) {}
                                                },
                                                onNavigateToFriends = {
                                                    PulseSoundEngine.playClick()
                                                    currentTab = MainTab.FRIENDS
                                                },
                                                onOpenQrScanner = {
                                                    PulseSoundEngine.playClick()
                                                    showQrScanner = true
                                                },
                                                pendingRequestsCount = pendingIncomingCount,
                                                onOpenFriendRequests = {
                                                    PulseSoundEngine.playClick()
                                                    showFriendRequestsSheet = true
                                                },
                                            )
                                            MainTab.FRIENDS -> FriendsScreen(
                                                currentUserId = currentUserId,
                                                friends = friends,
                                                requests = requests,
                                                searchResults = searchResults,
                                                isSearching = isSearching,
                                                searchPerformed = searchPerformed,
                                                onSearch = { q -> viewModel.searchUsers(q) },
                                                onClearSearch = { viewModel.clearSearch() },
                                                onSendRequest = { target ->
                                                    viewModel.sendFriendRequest(target) { ok ->
                                                        if (ok) {
                                                            PulseSoundEngine.playSendMessage()
                                                            viewModel.postFeedback(strings.requestSent)
                                                        }
                                                    }
                                                },
                                                onRespondRequest = { reqId, accept ->
                                                    if (accept) PulseSoundEngine.playAcceptFriend()
                                                    else PulseSoundEngine.playDeclineFriend()
                                                    viewModel.respondToRequest(reqId, accept)
                                                },
                                                onStartChat = { friend ->
                                                    PulseSoundEngine.playOpenChat()
                                                    viewModel.openDirectChat(friend) {}
                                                },
                                                onOpenQrScanner = {
                                                    PulseSoundEngine.playClick()
                                                    showQrScanner = true
                                                },
                                            )
                                            MainTab.GROUPS -> GroupsScreen(
                                                groups = groups,
                                                friends = friends,
                                                onOpenGroup = { grp ->
                                                    PulseSoundEngine.playOpenChat()
                                                    viewModel.selectConversation(grp.id)
                                                },
                                                onCreateGroup = { title, members ->
                                                    PulseSoundEngine.playSendMessage()
                                                    viewModel.createGroup(title, members) {}
                                                },
                                            )
                                            MainTab.AI -> AiChatScreen(
                                                aiViewModel = aiChatViewModel,
                                                onShowMessage = { msg -> viewModel.postFeedback(msg) },
                                            )
                                            MainTab.PROFILE -> ProfileScreen(
                                                user = userPrivate,
                                                themeMode = themeMode,
                                                soundEffectsMuted = soundEffectsMuted,
                                                vibrationEnabled = vibrationEnabled,
                                                selectedNotificationTone = selectedNotificationTone,
                                                selectedRingtone = selectedRingtone,
                                                onToggleSoundMuted = onToggleSoundMuted,
                                                onToggleVibration = onToggleVibration,
                                                onSelectNotificationTone = onSelectNotificationTone,
                                                onSelectRingtone = onSelectRingtone,
                                                onSelectLanguage = { newLang ->
                                                    onSelectLanguage(newLang)
                                                    viewModel.updateLanguagePreference(newLang.code)
                                                },
                                                onSelectThemeMode = { newMode ->
                                                    onSelectThemeMode(newMode)
                                                    viewModel.updateThemePreference(newMode.code)
                                                },
                                                onUpdateDisplayName = { name ->
                                                    viewModel.updateDisplayName(name)
                                                },
                                                onOpenWallpaper = { showWallpaperDialog = true },
                                                onOpenAbout = { showAboutDialog = true },
                                                onShowMessage = { msg -> viewModel.postFeedback(msg) },
                                                onSignOut = {
                                                    performSignOut(
                                                        credentialManager = credentialManager,
                                                        scope = scope,
                                                        beforeSignOut = { viewModel.prepareSignOut() },
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

        // Global incoming call banner overlay
        AnimatedVisibility(
            visible = incomingRingingCall != null && activeCall == null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            incomingRingingCall?.let { call ->
                IncomingCallBanner(
                    call = call,
                    onAccept = {
                        IncomingCallRingService.stop(context)
                        viewModel.acceptCall(call.id)
                    },
                    onDecline = {
                        IncomingCallRingService.stop(context)
                        viewModel.declineCall(call.id)
                    },
                )
            }
        }

        if (showAboutDialog) {
            AboutAndDeveloperDialog(onDismiss = { showAboutDialog = false })
        }

        if (showWallpaperDialog) {
            WallpaperPickerDialog(
                currentWallpaper = chatWallpaper,
                isDark = isDark,
                onSelectWallpaper = { value ->
                    onSelectWallpaper(value)
                    viewModel.postFeedback(strings.wallpaperUpdated)
                },
                onDismiss = { showWallpaperDialog = false },
            )
        }

        if (showFriendRequestsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showFriendRequestsSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .padding(bottom = 20.dp),
                ) {
                    FriendRequestsQueueCard(
                        incomingRequests = incomingPendingRequests,
                        onRespondRequest = { reqId, accept ->
                            if (accept) PulseSoundEngine.playAcceptFriend()
                            else PulseSoundEngine.playDeclineFriend()
                            viewModel.respondToRequest(reqId, accept)
                        },
                        onAcceptAll = {
                            if (incomingPendingRequests.isNotEmpty()) {
                                PulseSoundEngine.playAcceptFriend()
                                incomingPendingRequests.forEach { req ->
                                    viewModel.respondToRequest(req.id, true)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainTab,
    selected: Boolean,
    badgeCount: Int,
) {
    val icon = when (tab) {
        MainTab.CHATS -> if (selected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline
        MainTab.FRIENDS -> if (selected) Icons.Filled.People else Icons.Outlined.PeopleOutline
        MainTab.GROUPS -> if (selected) Icons.Filled.Groups else Icons.Outlined.Groups
        MainTab.AI -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
        MainTab.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.PersonOutline
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = androidx.compose.ui.graphics.Color(0xFFD93025),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                ) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}
