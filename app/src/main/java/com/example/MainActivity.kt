package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.ChatBeeAiRepository
import com.example.data.local.LocalPreferences
import com.example.data.model.UiState
import com.example.data.repository.BartaRepository
import com.example.data.repository.ChatActionsRepository
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.SocialToolsRepository
import com.example.service.CallForegroundService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CredentialManagerHelper
import com.example.ui.screens.MainShell
import com.example.ui.theme.BartaTheme
import com.example.ui.viewmodel.BartaViewModel
import com.example.ui.viewmodel.SocialAiToolsViewModel
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LaunchCallIntent(
    val callId: String,
    val autoAccept: Boolean,
    val sequence: Long
)

class MainActivity : FragmentActivity() {
    private val _launchCallIntent = MutableStateFlow<LaunchCallIntent?>(null)
    private var intentSeq = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            val pendingCallIntent by _launchCallIntent.collectAsStateWithLifecycle()
            BartaAppContent(
                activity = this,
                pendingCallIntent = pendingCallIntent,
                onCallIntentConsumed = { _launchCallIntent.value = null },
                onCallLockScreenStateChanged = { showOverLockScreen ->
                    applyCallWindowFlags(showOverLockScreen)
                },
                onScreenshotProtectionChanged = { enabled ->
                    applyScreenshotProtection(enabled)
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val callId = intent?.getStringExtra("callId").orEmpty()
        if (callId.isNotBlank()) {
            applyCallWindowFlags(true)
            val autoAccept = intent?.getStringExtra("callAction") == "accept"
            intentSeq++
            _launchCallIntent.value = LaunchCallIntent(
                callId = callId,
                autoAccept = autoAccept,
                sequence = intentSeq
            )
        }
    }

    private fun applyScreenshotProtection(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun applyCallWindowFlags(showOverLockScreen: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(showOverLockScreen)
            setTurnScreenOn(showOverLockScreen)
        } else {
            @Suppress("DEPRECATION")
            if (showOverLockScreen) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
        if (showOverLockScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
fun BartaAppContent(
    activity: FragmentActivity,
    pendingCallIntent: LaunchCallIntent?,
    onCallIntentConsumed: () -> Unit,
    onCallLockScreenStateChanged: (Boolean) -> Unit,
    onScreenshotProtectionChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localPrefs = remember(context) { LocalPreferences(context.applicationContext) }
    val cachedThemeMode by localPrefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = "amoled")
    val screenshotProtection by localPrefs.screenshotProtectionFlow.collectAsStateWithLifecycle(initialValue = false)

    LaunchedEffect(screenshotProtection) {
        onScreenshotProtectionChanged(screenshotProtection)
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        LaunchedEffect(Unit) {
            onCallLockScreenStateChanged(false)
            CallForegroundService.stop(context.applicationContext)
        }
        BartaTheme(themeMode = cachedThemeMode) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: BartaViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val db = FirestoreProvider.getDatabase(app)
                        val prefs = LocalPreferences(app)
                        val repo = BartaRepository(db, prefs)
                        val actionsRepo = ChatActionsRepository(db, prefs)
                        BartaViewModel(
                            repository = repo,
                            chatActionsRepository = actionsRepo,
                            localPreferences = prefs,
                            currentUserId = uid,
                            appContext = app
                        )
                    }
                }
            )

            val toolsViewModel: SocialAiToolsViewModel = viewModel(
                key = "tools_$uid",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val db = FirestoreProvider.getDatabase(app)
                        val prefs = LocalPreferences(app)
                        SocialAiToolsViewModel(
                            socialRepo = SocialToolsRepository(db),
                            aiRepo = ChatBeeAiRepository(),
                            coreRepo = BartaRepository(db, prefs),
                            currentUserId = uid,
                            appContext = app
                        )
                    }
                }
            )

            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val callsState by viewModel.callsState.collectAsStateWithLifecycle()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val hasActiveOrRingingCall = remember(callsState) {
                (callsState as? UiState.Success)?.data?.any {
                    it.status == "ringing" || it.status == "connected"
                } ?: false
            }

            LaunchedEffect(hasActiveOrRingingCall) {
                onCallLockScreenStateChanged(hasActiveOrRingingCall)
            }

            LaunchedEffect(uid) {
                CallForegroundService.start(context.applicationContext)
            }

            DisposableEffect(uid) {
                viewModel.setOnline(true)
                onDispose {
                    viewModel.setOnline(false)
                }
            }

            BartaTheme(themeMode = themeMode) {
                MainShell(
                    activity = activity,
                    currentUserId = uid,
                    viewModel = viewModel,
                    toolsViewModel = toolsViewModel,
                    pendingCallIntent = pendingCallIntent,
                    onCallIntentConsumed = onCallIntentConsumed,
                    onSignOut = {
                        CallForegroundService.stop(context.applicationContext)
                        CredentialManagerHelper.signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = {
                                FirestoreProvider.getDatabase(context.applicationContext)
                                    .collection("directory")
                                    .document(uid)
                                    .update("onlineStatus", "offline")
                            },
                            onSignOutComplete = {
                                currentUser = null
                            }
                        )
                    }
                )
            }
        }
    }
}
