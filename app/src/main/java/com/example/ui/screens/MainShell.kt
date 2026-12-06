package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.LaunchCallIntent
import com.example.data.model.DirectoryProfile
import com.example.data.model.UiState
import com.example.ui.auth.PhoneRegistrationScreen
import com.example.ui.auth.TwoFactorLockScreen
import com.example.ui.components.BartaBrandLogo
import com.example.ui.components.ContactQuickActionsSheet
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.viewmodel.BartaViewModel
import com.example.ui.viewmodel.SocialAiToolsViewModel
import com.example.util.Localization
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

object BartaRoutes {
    const val CHATS = "chats"
    const val SOCIAL = "social"
    const val AI_ASSISTANT = "ai_assistant"
    const val CALLS = "calls"
    const val SETTINGS = "settings"
    const val NEW_CHAT = "new_chat"
    const val FILE_VAULT = "file_vault"
    const val CHATBEE_PAY = "chatbee_pay"
    const val SCHEDULED_MESSAGES = "scheduled_messages"
    const val CHAT_DETAIL = "chat/{chatId}"
    const val ACTIVE_CALL = "call/{callId}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(
    activity: FragmentActivity,
    currentUserId: String,
    viewModel: BartaViewModel,
    toolsViewModel: SocialAiToolsViewModel,
    pendingCallIntent: LaunchCallIntent? = null,
    onCallIntentConsumed: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val languageCode by viewModel.languageCode.collectAsStateWithLifecycle()
    val strings = remember(languageCode) { Localization.get(languageCode) }
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val energySaverEnabled by viewModel.energySaverEnabled.collectAsStateWithLifecycle()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
    val screenshotProtectionEnabled by viewModel.screenshotProtectionEnabled.collectAsStateWithLifecycle()
    val isTwoFactorUnlocked by viewModel.isTwoFactorUnlocked.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val toolsBanner by toolsViewModel.toolsBanner.collectAsStateWithLifecycle()

    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val userAccountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val linkedDevicesState by viewModel.linkedDevicesState.collectAsStateWithLifecycle()
    val backupsState by viewModel.backupsState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val currentDeviceId by viewModel.currentDeviceId.collectAsStateWithLifecycle()
    val isProvisioningComplete by viewModel.isProvisioningComplete.collectAsStateWithLifecycle()
    val isRegistrationSubmitting by viewModel.isRegistrationSubmitting.collectAsStateWithLifecycle()
    val registrationError by viewModel.registrationError.collectAsStateWithLifecycle()
    val availabilityResult by viewModel.availabilityResult.collectAsStateWithLifecycle()
    val isDialingLookup by viewModel.isDialingLookup.collectAsStateWithLifecycle()
    val uploadProgressMap by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloadedFilesMap by viewModel.downloadedFiles.collectAsStateWithLifecycle()
    val expandedLongTextsMap by viewModel.expandedLongTexts.collectAsStateWithLifecycle()

    val inlineTranslationsMap by toolsViewModel.inlineTranslations.collectAsStateWithLifecycle()
    val chatSummaryState by toolsViewModel.chatSummaryState.collectAsStateWithLifecycle()
    val replySuggestionsState by toolsViewModel.replySuggestionsState.collectAsStateWithLifecycle()
    val voiceTranscriptState by toolsViewModel.voiceTranscriptState.collectAsStateWithLifecycle()

    val directoryMap = remember(directoryState) {
        (directoryState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }
    val myProfile = directoryMap[currentUserId]
    val otherContacts = remember(directoryState, currentUserId) {
        (directoryState as? UiState.Success)?.data.orEmpty().filter { it.userId != currentUserId }
    }

    // Start automatic background message scheduler dispatcher while shell is active
    LaunchedEffect(currentUserId) {
        toolsViewModel.startSchedulerDispatcher(
            getConversations = { (conversationsState as? UiState.Success)?.data.orEmpty() },
            getDirectory = { directoryMap },
            getKeyPair = { viewModel.identityKeyPair.value }
        )
    }

    val accountUi = userAccountState
    if (!isProvisioningComplete || accountUi is UiState.Loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (accountUi is UiState.Error) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(accountUi.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.size(16.dp))
                Button(onClick = onSignOut) { Text(strings.signOut) }
            }
        }
        return
    }

    val currentAccount = (accountUi as? UiState.Success)?.data
    if (currentAccount == null || !currentAccount.registrationComplete) {
        val googleUser = Firebase.auth.currentUser
        val fallbackName = myProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: googleUser?.displayName?.takeIf { it.isNotBlank() }
            ?: ""
        val fallbackId = myProfile?.handle?.takeIf { it.isNotBlank() } ?: ""
        PhoneRegistrationScreen(
            strings = strings,
            initialDisplayName = fallbackName,
            initialUniqueId = fallbackId,
            isSubmitting = isRegistrationSubmitting,
            registrationError = registrationError,
            availabilityResult = availabilityResult,
            onCheckAvailability = { cc, phone, uid -> viewModel.checkPhoneAndIdAvailability(cc, phone, uid) },
            onRegister = { name, cc, phone, uid -> viewModel.registerPhoneAndUniqueId(name, cc, phone, uid) },
            onClearError = { viewModel.clearRegistrationFeedback() },
            onSignOut = onSignOut
        )
        return
    }

    val context = LocalContext.current
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }
    LaunchedEffect(toolsBanner) {
        val msg = toolsBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            toolsViewModel.clearToolsBanner()
        }
    }

    val callsList = (callsState as? UiState.Success)?.data.orEmpty()
    val ringingIncomingCall = remember(callsList, currentUserId) {
        callsList.firstOrNull {
            it.status == "ringing" &&
                (it.calleeId == currentUserId || (it.isGroupCall && currentUserId in it.memberUids && currentUserId !in it.participantUids))
        }
    }
    var autoAcceptCallId by remember { mutableStateOf<String?>(null) }
    var selectedContactForActions by remember { mutableStateOf<DirectoryProfile?>(null) }

    val hasIncomingOrActiveCallScreen = ringingIncomingCall != null ||
        currentRoute == BartaRoutes.ACTIVE_CALL ||
        pendingCallIntent != null

    if (isTwoFactorUnlocked == false && !hasIncomingOrActiveCallScreen) {
        TwoFactorLockScreen(
            strings = strings,
            activity = activity,
            twoFactorEnabled = currentAccount.twoFactorEnabled,
            biometricEnabled = currentAccount.biometricLockEnabled || biometricLockEnabled,
            onVerifyPin = { pin -> viewModel.verifyTwoFactorPin(pin) },
            onBiometricUnlock = { viewModel.unlockWithBiometric() },
            onSignOut = onSignOut
        )
        return
    }

    LaunchedEffect(pendingCallIntent?.sequence) {
        val req = pendingCallIntent ?: return@LaunchedEffect
        if (req.autoAccept) autoAcceptCallId = req.callId
        viewModel.openCallScreen(req.callId)
        navController.navigate("call/${req.callId}") { launchSingleTop = true }
        onCallIntentConsumed()
    }

    val autoOpenedCallIds = remember { mutableStateListOf<String>() }
    LaunchedEffect(ringingIncomingCall?.id, currentRoute) {
        val incoming = ringingIncomingCall
        if (incoming != null && incoming.id !in autoOpenedCallIds && currentRoute != BartaRoutes.ACTIVE_CALL) {
            autoOpenedCallIds.add(incoming.id)
            viewModel.openCallScreen(incoming.id)
            navController.navigate("call/${incoming.id}") { launchSingleTop = true }
        }
    }

    val topLevelRoutes = setOf(
        BartaRoutes.CHATS,
        BartaRoutes.SOCIAL,
        BartaRoutes.AI_ASSISTANT,
        BartaRoutes.CALLS,
        BartaRoutes.SETTINGS
    )
    val isTopLevelTab = currentRoute in topLevelRoutes

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (isTopLevelTab) {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BartaBrandLogo(size = 34.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(11.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("E2EE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { navController.navigate(BartaRoutes.FILE_VAULT) },
                                modifier = Modifier.testTag("topbar_vault_button")
                            ) {
                                Icon(Icons.Filled.FolderZip, contentDescription = strings.fileVault, tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(
                                onClick = { navController.navigate(BartaRoutes.CHATBEE_PAY) },
                                modifier = Modifier.testTag("topbar_pay_button")
                            ) {
                                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = strings.chatBeePay, tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                    )
                }
            },
            bottomBar = {
                if (isTopLevelTab && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationBarItem(
                            selected = currentRoute == BartaRoutes.CHATS,
                            onClick = { navController.navigate(BartaRoutes.CHATS) { launchSingleTop = true; popUpTo(BartaRoutes.CHATS) } },
                            icon = { Icon(if (currentRoute == BartaRoutes.CHATS) Icons.Filled.Chat else Icons.Outlined.Chat, contentDescription = strings.chats) },
                            label = { Text(strings.chats) },
                            modifier = Modifier.testTag("nav_chats")
                        )
                        NavigationBarItem(
                            selected = currentRoute == BartaRoutes.SOCIAL,
                            onClick = { navController.navigate(BartaRoutes.SOCIAL) { launchSingleTop = true; popUpTo(BartaRoutes.CHATS) } },
                            icon = { Icon(if (currentRoute == BartaRoutes.SOCIAL) Icons.Filled.Explore else Icons.Outlined.Explore, contentDescription = strings.social) },
                            label = { Text(strings.social) },
                            modifier = Modifier.testTag("nav_social")
                        )
                        NavigationBarItem(
                            selected = currentRoute == BartaRoutes.AI_ASSISTANT,
                            onClick = { navController.navigate(BartaRoutes.AI_ASSISTANT) { launchSingleTop = true; popUpTo(BartaRoutes.CHATS) } },
                            icon = { Icon(if (currentRoute == BartaRoutes.AI_ASSISTANT) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome, contentDescription = strings.aiAssistant) },
                            label = { Text(strings.aiAssistant) },
                            modifier = Modifier.testTag("nav_ai")
                        )
                        NavigationBarItem(
                            selected = currentRoute == BartaRoutes.CALLS,
                            onClick = { navController.navigate(BartaRoutes.CALLS) { launchSingleTop = true; popUpTo(BartaRoutes.CHATS) } },
                            icon = { Icon(if (currentRoute == BartaRoutes.CALLS) Icons.Filled.Call else Icons.Outlined.Call, contentDescription = strings.calls) },
                            label = { Text(strings.calls) },
                            modifier = Modifier.testTag("nav_calls")
                        )
                        NavigationBarItem(
                            selected = currentRoute == BartaRoutes.SETTINGS,
                            onClick = { navController.navigate(BartaRoutes.SETTINGS) { launchSingleTop = true; popUpTo(BartaRoutes.CHATS) } },
                            icon = { Icon(if (currentRoute == BartaRoutes.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings, contentDescription = strings.settings) },
                            label = { Text(strings.settings) },
                            modifier = Modifier.testTag("nav_settings")
                        )
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == BartaRoutes.CHATS) {
                    FloatingActionButton(
                        onClick = { navController.navigate(BartaRoutes.NEW_CHAT) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("new_chat_fab")
                    ) {
                        Icon(Icons.Filled.AddComment, contentDescription = strings.newChat)
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (isTopLevelTab && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxHeight()) {
                        NavigationRailItem(selected = currentRoute == BartaRoutes.CHATS, onClick = { navController.navigate(BartaRoutes.CHATS) { launchSingleTop = true } }, icon = { Icon(Icons.Filled.Chat, contentDescription = strings.chats) }, label = { Text(strings.chats) })
                        NavigationRailItem(selected = currentRoute == BartaRoutes.SOCIAL, onClick = { navController.navigate(BartaRoutes.SOCIAL) { launchSingleTop = true } }, icon = { Icon(Icons.Filled.Explore, contentDescription = strings.social) }, label = { Text(strings.social) })
                        NavigationRailItem(selected = currentRoute == BartaRoutes.AI_ASSISTANT, onClick = { navController.navigate(BartaRoutes.AI_ASSISTANT) { launchSingleTop = true } }, icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = strings.aiAssistant) }, label = { Text(strings.aiAssistant) })
                        NavigationRailItem(selected = currentRoute == BartaRoutes.CALLS, onClick = { navController.navigate(BartaRoutes.CALLS) { launchSingleTop = true } }, icon = { Icon(Icons.Filled.Call, contentDescription = strings.calls) }, label = { Text(strings.calls) })
                        NavigationRailItem(selected = currentRoute == BartaRoutes.SETTINGS, onClick = { navController.navigate(BartaRoutes.SETTINGS) { launchSingleTop = true } }, icon = { Icon(Icons.Filled.Settings, contentDescription = strings.settings) }, label = { Text(strings.settings) })
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    OfflineStatusBanner(isOnline = isOnline, text = strings.offlineBanner)

                    if (ringingIncomingCall != null && currentRoute != BartaRoutes.ACTIVE_CALL) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ringingIncomingCall.callerName, style = MaterialTheme.typography.titleSmall)
                                    Text(strings.incomingCall, style = MaterialTheme.typography.bodySmall)
                                }
                                Button(onClick = {
                                    viewModel.openCallScreen(ringingIncomingCall.id)
                                    navController.navigate("call/${ringingIncomingCall.id}")
                                }) { Text("Open") }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(navController = navController, startDestination = BartaRoutes.CHATS) {
                            composable(BartaRoutes.CHATS) {
                                LaunchedEffect(Unit) { viewModel.openChat(null) }
                                ChatsListScreen(
                                    strings = strings,
                                    currentUserId = currentUserId,
                                    conversationsState = conversationsState,
                                    directoryState = directoryState,
                                    toDisplay = { conv, dir -> viewModel.toConversationDisplay(conv, dir) },
                                    onChatClick = { chatId ->
                                        viewModel.openChat(chatId)
                                        navController.navigate("chat/$chatId")
                                    },
                                    onContactClick = { contact -> selectedContactForActions = contact }
                                )
                            }

                            composable(BartaRoutes.SOCIAL) {
                                SocialScreen(
                                    strings = strings,
                                    currentUserId = currentUserId,
                                    myProfile = myProfile,
                                    directoryState = directoryState,
                                    toolsViewModel = toolsViewModel,
                                    onToggleFollowUser = { uid, following -> viewModel.toggleFollowUser(uid, following) },
                                    onContactClick = { contact -> selectedContactForActions = contact }
                                )
                            }

                            composable(BartaRoutes.AI_ASSISTANT) {
                                AiAssistantScreen(strings = strings, toolsViewModel = toolsViewModel)
                            }

                            composable(BartaRoutes.CALLS) {
                                CallsScreen(
                                    strings = strings,
                                    currentUserId = currentUserId,
                                    callsState = callsState,
                                    directoryState = directoryState,
                                    isDialingLookup = isDialingLookup,
                                    onContactClick = { contact -> selectedContactForActions = contact },
                                    onCallContact = { contact, callType ->
                                        val sorted = listOf(currentUserId, contact.userId).sorted()
                                        val chatId = "dm_${sorted[0].take(20)}_${sorted[1].take(20)}"
                                        viewModel.startCall(chatId, contact, callType) { callId ->
                                            navController.navigate("call/$callId")
                                        }
                                    },
                                    onDialPhoneOrId = { input, callType ->
                                        viewModel.dialByPhoneOrId(input, callType) { callId ->
                                            navController.navigate("call/$callId")
                                        }
                                    },
                                    onDeleteCall = { callId -> viewModel.deleteCallFromHistory(callId) },
                                    onClearCallHistory = { callIds -> viewModel.clearAllCallHistory(callIds) },
                                    onStartGroupVideoCall = { title, selectedPeers ->
                                        viewModel.createGroupChat(title, selectedPeers) { groupChatId ->
                                            val resolved = viewModel.resolveConversation(groupChatId)
                                            if (resolved != null) {
                                                viewModel.startGroupCall(resolved, "video") { callId ->
                                                    navController.navigate("call/$callId")
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            composable(BartaRoutes.SETTINGS) {
                                SettingsScreen(
                                    strings = strings,
                                    currentUserId = currentUserId,
                                    currentDeviceId = currentDeviceId,
                                    myProfile = myProfile,
                                    contacts = otherContacts,
                                    userAccountState = userAccountState,
                                    linkedDevicesState = linkedDevicesState,
                                    backupsState = backupsState,
                                    themeMode = themeMode,
                                    energySaverEnabled = energySaverEnabled,
                                    languageCode = languageCode,
                                    biometricLockEnabled = biometricLockEnabled,
                                    screenshotProtectionEnabled = screenshotProtectionEnabled,
                                    onUpdateProfile = { name, bio, avatar -> viewModel.updateProfile(name, bio, avatar) },
                                    onUpdateCoverPhoto = { cover -> viewModel.updateCoverPhoto(cover) },
                                    onUpdateSettings = { notif, receipts, saver, theme, lang -> viewModel.updateSettings(notif, receipts, saver, theme, lang) },
                                    onSetTwoFactorPin = { pin -> viewModel.enableTwoFactorPin(pin) },
                                    onDisableTwoFactor = { viewModel.disableTwoFactorPin() },
                                    onLockAppNow = { viewModel.lockAppManually() },
                                    onSetBiometricLock = { viewModel.setBiometricLock(it) },
                                    onSetScreenshotProtection = { viewModel.setScreenshotProtection(it) },
                                    onToggleHideLastSeen = { uid, hidden -> viewModel.toggleHideLastSeenFrom(uid, hidden) },
                                    onToggleBlockUser = { uid, blocked -> viewModel.toggleBlockUser(uid, blocked) },
                                    onRevokeDevice = { devId -> viewModel.revokeDevice(devId) },
                                    onTriggerBackup = { viewModel.triggerCloudBackup() },
                                    onOpenVault = { navController.navigate(BartaRoutes.FILE_VAULT) },
                                    onOpenPay = { navController.navigate(BartaRoutes.CHATBEE_PAY) },
                                    onOpenScheduler = { navController.navigate(BartaRoutes.SCHEDULED_MESSAGES) },
                                    onSignOut = onSignOut
                                )
                            }

                            composable(BartaRoutes.FILE_VAULT) {
                                FileVaultScreen(
                                    strings = strings,
                                    toolsViewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(BartaRoutes.CHATBEE_PAY) {
                                ChatBeePayScreen(
                                    strings = strings,
                                    contacts = otherContacts,
                                    toolsViewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(BartaRoutes.SCHEDULED_MESSAGES) {
                                ScheduledMessagesScreen(
                                    strings = strings,
                                    toolsViewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(BartaRoutes.NEW_CHAT) {
                                NewChatScreen(
                                    strings = strings,
                                    currentUserId = currentUserId,
                                    directoryState = directoryState,
                                    isDialingLookup = isDialingLookup,
                                    onBack = { navController.popBackStack() },
                                    onContactClick = { contact -> selectedContactForActions = contact },
                                    onStartDirectChat = { peer ->
                                        viewModel.startDirectChat(peer) { chatId ->
                                            navController.navigate("chat/$chatId") { popUpTo(BartaRoutes.CHATS) }
                                        }
                                    },
                                    onLookupByPhoneOrId = { input ->
                                        viewModel.findAndChatByPhoneOrId(input) { chatId ->
                                            navController.navigate("chat/$chatId") { popUpTo(BartaRoutes.CHATS) }
                                        }
                                    },
                                    onCreateGroupChat = { title, members ->
                                        viewModel.createGroupChat(title, members) { chatId ->
                                            navController.navigate("chat/$chatId") { popUpTo(BartaRoutes.CHATS) }
                                        }
                                    }
                                )
                            }

                            composable(
                                route = BartaRoutes.CHAT_DETAIL,
                                arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                            ) { entry ->
                                val chatId = entry.arguments?.getString("chatId").orEmpty()
                                LaunchedEffect(chatId) { viewModel.openChat(chatId) }

                                val conv = viewModel.resolveConversation(chatId)
                                if (conv != null) {
                                    val display = viewModel.toConversationDisplay(conv, directoryMap)
                                    val allConvs = (conversationsState as? UiState.Success)?.data.orEmpty()
                                    ChatDetailScreen(
                                        strings = strings,
                                        currentUserId = currentUserId,
                                        themeMode = themeMode,
                                        display = display,
                                        allConversations = allConvs,
                                        directoryMap = directoryMap,
                                        blockedUids = currentAccount.blockedUids,
                                        messagesState = activeMessagesState,
                                        uploadProgress = uploadProgressMap[chatId],
                                        downloadProgressMap = downloadProgressMap,
                                        downloadedFilesMap = downloadedFilesMap,
                                        expandedLongTextsMap = expandedLongTextsMap,
                                        inlineTranslationsMap = inlineTranslationsMap,
                                        chatSummaryState = chatSummaryState,
                                        replySuggestionsState = replySuggestionsState,
                                        voiceTranscriptState = voiceTranscriptState,
                                        decryptMessage = { m, c, d -> viewModel.decryptMessageText(m, c, d) },
                                        onBack = {
                                            toolsViewModel.clearReplySuggestions()
                                            viewModel.openChat(null)
                                            navController.popBackStack()
                                        },
                                        onSendMessage = { text, type, mData, mName, mMime, mSize, replyId ->
                                            viewModel.sendMessage(
                                                conversation = conv,
                                                plaintext = text,
                                                messageType = type,
                                                mediaData = mData,
                                                mediaName = mName,
                                                mediaMime = mMime,
                                                mediaSizeBytes = mSize,
                                                replyToMessageId = replyId
                                            )
                                        },
                                        onSendMediaOrFileUri = { uri, caption, forceDoc, replyId ->
                                            viewModel.sendMediaOrFileUri(conv, uri, caption, forceDoc, replyId)
                                        },
                                        onDownloadAttachment = { msg, onReady -> viewModel.downloadAttachment(conv, msg, onReady) },
                                        onLoadFullLongText = { msg -> viewModel.loadFullLongText(conv, msg) },
                                        onMarkRead = { msgs -> viewModel.markActiveChatRead(conv, msgs) },
                                        onTypingChanged = { typing -> viewModel.setTyping(chatId, typing) },
                                        onStartVoiceCall = { peer ->
                                            viewModel.startCall(chatId, peer, "voice") { callId ->
                                                navController.navigate("call/$callId")
                                            }
                                        },
                                        onStartVideoCall = { peer ->
                                            viewModel.startCall(chatId, peer, "video") { callId ->
                                                navController.navigate("call/$callId")
                                            }
                                        },
                                        onStartGroupVideoCall = {
                                            viewModel.startGroupCall(conv, "video") { callId ->
                                                navController.navigate("call/$callId")
                                            }
                                        },
                                        onEditMessage = { msg, newText -> viewModel.editMessage(conv, msg, newText) },
                                        onDeleteMessage = { msg -> viewModel.deleteMessageForEveryone(conv, msg) },
                                        onToggleReaction = { msg, emoji -> viewModel.toggleMessageReaction(chatId, msg, emoji) },
                                        onForwardMessage = { targetConv, plain, origSender ->
                                            viewModel.forwardMessageToChat(targetConv, plain, origSender)
                                        },
                                        onTranslateMessage = { msg, plain, targetLang ->
                                            toolsViewModel.translateMessageInline(msg.id, plain, targetLang)
                                        },
                                        onSendLiveLocation = { viewModel.sendLiveLocation(conv) },
                                        onScheduleMessage = { plain, delayMin ->
                                            toolsViewModel.scheduleMessage(chatId, display.title, plain, delayMin)
                                        },
                                        onSetDisappearingTimer = { sec -> viewModel.setDisappearingTimer(chatId, sec) },
                                        onSummarizeChat = { lines -> toolsViewModel.summarizeChat(lines, languageCode) },
                                        onClearSummary = { toolsViewModel.clearSummary() },
                                        onGenerateSmartReplies = { recent, draft -> toolsViewModel.generateSmartReplies(recent, draft, languageCode) },
                                        onTranscribeVoiceBytes = { bytes, mime -> toolsViewModel.transcribeVoiceBytes(bytes, mime) },
                                        onSaveFileToVault = { title, mime, file -> toolsViewModel.saveMessageFileToVault(title, mime, file) },
                                        onToggleBlockPeer = { peer, currentlyBlocked -> viewModel.toggleBlockUser(peer.userId, currentlyBlocked) },
                                        onReportPeer = { peer, reason, details -> viewModel.submitReport(peer.userId, reason, details) }
                                    )
                                } else {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }

                            composable(
                                route = BartaRoutes.ACTIVE_CALL,
                                arguments = listOf(navArgument("callId") { type = NavType.StringType })
                            ) { entry ->
                                val callId = entry.arguments?.getString("callId").orEmpty()
                                val liveCall by remember(callId) {
                                    viewModel.observeCallSession(callId)
                                }.collectAsStateWithLifecycle(initialValue = callsList.firstOrNull { it.id == callId })
                                val iceCandidates by remember(callId) {
                                    viewModel.observeIceCandidates(callId)
                                }.collectAsStateWithLifecycle(initialValue = emptyList())
                                val groupSignals by remember(callId) {
                                    viewModel.observeGroupSignals(callId)
                                }.collectAsStateWithLifecycle(initialValue = emptyList())
                                val resolvedCall = liveCall ?: callsList.firstOrNull { it.id == callId }
                                if (resolvedCall != null) {
                                    val peerLabel = if (resolvedCall.callerId == currentUserId) resolvedCall.calleeName else resolvedCall.callerName
                                    ActiveCallScreen(
                                        strings = strings,
                                        currentUserId = currentUserId,
                                        call = resolvedCall,
                                        iceCandidates = iceCandidates,
                                        groupSignals = groupSignals,
                                        autoAccept = autoAcceptCallId == callId,
                                        onPublishOffer = { sdp -> viewModel.publishOfferSdp(callId, sdp) },
                                        onPublishAnswer = { sdp -> viewModel.publishAnswerSdp(callId, sdp) },
                                        onSendIceCandidate = { mid, idx, cand ->
                                            viewModel.sendIceCandidate(callId, resolvedCall.memberUids, mid, idx, cand)
                                        },
                                        onJoinGroupCall = { viewModel.joinGroupCall(callId) },
                                        onSendGroupSignal = { toUid, sigType, payload, mid, idx ->
                                            viewModel.sendGroupSignal(callId, toUid, resolvedCall.memberUids, sigType, payload, mid, idx)
                                        },
                                        onScreenShareChanged = { sharing ->
                                            viewModel.updateScreenShareState(callId, peerLabel, resolvedCall.callType, sharing)
                                        },
                                        onAccept = {
                                            autoAcceptCallId = null
                                            if (resolvedCall.isGroupCall) viewModel.joinGroupCall(callId)
                                            viewModel.updateCallStatus(callId, "connected")
                                        },
                                        onDecline = {
                                            autoAcceptCallId = null
                                            viewModel.updateCallStatus(callId, "declined")
                                        },
                                        onEndCall = {
                                            autoAcceptCallId = null
                                            viewModel.updateCallStatus(callId, "ended")
                                        },
                                        onCloseScreen = {
                                            autoAcceptCallId = null
                                            viewModel.openCallScreen(null)
                                            navController.popBackStack()
                                        }
                                    )
                                } else {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val contactForSheet = selectedContactForActions
        if (contactForSheet != null) {
            val isFollowing = contactForSheet.userId in (myProfile?.followingUids.orEmpty())
            val isBlocked = contactForSheet.userId in currentAccount.blockedUids
            ContactQuickActionsSheet(
                contact = contactForSheet,
                currentUserId = currentUserId,
                strings = strings,
                isFollowing = isFollowing,
                isBlocked = isBlocked,
                onDismiss = { selectedContactForActions = null },
                onMessage = { peer ->
                    viewModel.startDirectChat(peer) { chatId ->
                        navController.navigate("chat/$chatId") {
                            popUpTo(BartaRoutes.CHATS)
                        }
                    }
                },
                onVoiceCall = { peer ->
                    val sorted = listOf(currentUserId, peer.userId).sorted()
                    val chatId = "dm_${sorted[0].take(20)}_${sorted[1].take(20)}"
                    viewModel.startCall(chatId, peer, "voice") { callId ->
                        navController.navigate("call/$callId")
                    }
                },
                onVideoCall = { peer ->
                    val sorted = listOf(currentUserId, peer.userId).sorted()
                    val chatId = "dm_${sorted[0].take(20)}_${sorted[1].take(20)}"
                    viewModel.startCall(chatId, peer, "video") { callId ->
                        navController.navigate("call/$callId")
                    }
                },
                onToggleFollow = { peer -> viewModel.toggleFollowUser(peer.userId, isFollowing) },
                onToggleBlock = { peer -> viewModel.toggleBlockUser(peer.userId, isBlocked) },
                onReport = { peer, reason, details -> viewModel.submitReport(peer.userId, reason, details) }
            )
        }
    }
}
