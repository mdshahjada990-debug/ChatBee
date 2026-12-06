package com.example.service

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.model.CallSession
import com.example.data.repository.BartaRepository
import com.example.util.CallRingtoneHelper
import com.example.util.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class CallForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observerJob: Job? = null
    private var activeUid: String? = null
    private val poppedCallIds = mutableSetOf<String>()
    private var lastForegroundCallId: String? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseCallLocks()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ACTIVE_CALL -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "ChatBee Call" }
                val callType = intent.getStringExtra(EXTRA_CALL_TYPE).orEmpty().ifBlank { "voice" }
                val isScreenShare = intent.getBooleanExtra(EXTRA_IS_SCREEN_SHARING, false)
                if (callId.isNotBlank()) {
                    lastForegroundCallId = callId
                    acquireCallLocks()
                    promoteToCallForeground(
                        peerName = peerName,
                        callType = callType,
                        callId = callId,
                        includeMediaProjection = isScreenShare
                    )
                } else {
                    promoteToListenerForeground()
                }
            }
            ACTION_SCREEN_SHARE -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "ChatBee Call" }
                val callType = intent.getStringExtra(EXTRA_CALL_TYPE).orEmpty().ifBlank { "video" }
                val enabled = intent.getBooleanExtra(EXTRA_IS_SCREEN_SHARING, true)
                if (callId.isNotBlank()) {
                    lastForegroundCallId = callId
                    acquireCallLocks()
                    promoteToCallForeground(
                        peerName = peerName,
                        callType = callType,
                        callId = callId,
                        includeMediaProjection = enabled
                    )
                }
            }
            ACTION_END_ACTIVE_CALL -> {
                lastForegroundCallId = null
                releaseCallLocks()
                CallRingtoneHelper.stopAll()
                promoteToListenerForeground()
            }
            else -> {
                if (lastForegroundCallId == null) {
                    promoteToListenerForeground()
                }
            }
        }

        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            releaseCallLocks()
            stopSelf()
            return START_NOT_STICKY
        }

        if (activeUid != uid || observerJob?.isActive != true) {
            activeUid = uid
            startObservingCalls(uid)
        }
        return START_STICKY
    }

    @Synchronized
    private fun acquireCallLocks() {
        runCatching {
            if (cpuWakeLock?.isHeld != true) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                cpuWakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "barta:ActiveCallCpuLock"
                ).apply {
                    setReferenceCounted(false)
                    acquire(4 * 60 * 60 * 1000L) // 4h max safety timeout
                }
            }
        }
        runCatching {
            if (wifiLock?.isHeld != true) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "barta:ActiveCallWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    @Synchronized
    private fun releaseCallLocks() {
        runCatching {
            if (cpuWakeLock?.isHeld == true) {
                cpuWakeLock?.release()
            }
        }
        cpuWakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        }
        wifiLock = null
    }

    private fun promoteToListenerForeground() {
        val notification = NotificationHelper.buildCallListenerNotification(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else 0
        runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.CALL_SERVICE_NOTIFICATION_ID,
                notification,
                type
            )
        }
    }

    private fun promoteToCallForeground(call: CallSession, includeMediaProjection: Boolean = false) {
        val peerName = if (call.callerId == activeUid) call.calleeName else call.callerName
        promoteToCallForeground(
            peerName = peerName,
            callType = call.callType,
            callId = call.id,
            includeMediaProjection = includeMediaProjection
        )
    }

    private fun promoteToCallForeground(
        peerName: String,
        callType: String,
        callId: String,
        includeMediaProjection: Boolean = false
    ) {
        val notification = NotificationHelper.buildOngoingCallNotification(
            context = this,
            peerName = peerName,
            callType = callType,
            callId = callId
        )
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var mask = ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            if (hasMic) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (callType == "video" && hasCam) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (includeMediaProjection && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            mask
        } else 0
        runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.CALL_SERVICE_NOTIFICATION_ID,
                notification,
                type
            )
        }
    }

    private fun startObservingCalls(uid: String) {
        observerJob?.cancel()
        val repository = BartaRepository(applicationContext)
        observerJob = serviceScope.launch {
            repository.observeCalls(uid)
                .catch { /* keep service alive cleanly */ }
                .collect { calls ->
                    val ringingIncoming = calls.firstOrNull {
                        it.status == "ringing" && it.calleeId == uid
                    }
                    val connectedCall = calls.firstOrNull { it.status == "connected" }
                    val activeCall = connectedCall ?: calls.firstOrNull { it.status == "ringing" }

                    if (ringingIncoming != null && poppedCallIds.add(ringingIncoming.id)) {
                        acquireCallLocks()
                        NotificationHelper.wakeScreenForIncomingCall(this@CallForegroundService)
                        CallRingtoneHelper.startIncomingRingtone(
                            this@CallForegroundService,
                            ringingIncoming.id
                        )
                        NotificationHelper.notifyIncomingCall(
                            this@CallForegroundService,
                            ringingIncoming.callerName,
                            ringingIncoming.callType,
                            ringingIncoming.id
                        )
                        // Launch full-screen incoming call Activity immediately to cover screen-off & lock-screen states
                        runCatching {
                            val popupIntent = Intent(this@CallForegroundService, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                )
                                putExtra("callId", ringingIncoming.id)
                            }
                            startActivity(popupIntent)
                        }
                    }

                    // Clean up notifications & ringtone for calls that left ringing state + fire missed call alert
                    calls.filter { it.status != "ringing" }.forEach { finished ->
                        NotificationHelper.cancelCallNotification(this@CallForegroundService, finished.id)
                        if (finished.status == "missed" && finished.calleeId == uid && poppedCallIds.contains(finished.id)) {
                            NotificationHelper.notifyMissedCall(
                                this@CallForegroundService,
                                finished.callerName,
                                finished.callType,
                                finished.id
                            )
                            poppedCallIds.remove(finished.id)
                        }
                    }

                    if (ringingIncoming == null && connectedCall != null) {
                        CallRingtoneHelper.stopAll()
                        acquireCallLocks()
                        if (lastForegroundCallId != connectedCall.id) {
                            lastForegroundCallId = connectedCall.id
                            promoteToCallForeground(connectedCall)
                        }
                    } else if (activeCall == null) {
                        CallRingtoneHelper.stopAll()
                        releaseCallLocks()
                        if (lastForegroundCallId != null) {
                            lastForegroundCallId = null
                            promoteToListenerForeground()
                        }
                    }
                }
        }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        CallRingtoneHelper.stopAll()
        releaseCallLocks()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.example.CALL_SERVICE_STOP"
        private const val ACTION_ACTIVE_CALL = "com.example.CALL_SERVICE_ACTIVE"
        private const val ACTION_SCREEN_SHARE = "com.example.CALL_SERVICE_SCREEN_SHARE"
        private const val ACTION_END_ACTIVE_CALL = "com.example.CALL_SERVICE_END_ACTIVE"
        private const val EXTRA_CALL_ID = "extra_call_id"
        private const val EXTRA_PEER_NAME = "extra_peer_name"
        private const val EXTRA_CALL_TYPE = "extra_call_type"
        private const val EXTRA_IS_SCREEN_SHARING = "extra_is_screen_sharing"

        fun start(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java)
            startCompat(context, intent)
        }

        fun startForActiveCall(
            context: Context,
            callId: String,
            peerName: String,
            callType: String
        ) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_ACTIVE_CALL
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_CALL_TYPE, callType)
                putExtra(EXTRA_IS_SCREEN_SHARING, false)
            }
            startCompat(context, intent)
        }

        fun setScreenSharingActive(
            context: Context,
            callId: String,
            peerName: String,
            callType: String,
            enabled: Boolean
        ) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_SCREEN_SHARE
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_CALL_TYPE, callType)
                putExtra(EXTRA_IS_SCREEN_SHARING, enabled)
            }
            startCompat(context, intent)
        }

        fun endActiveCall(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_END_ACTIVE_CALL
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        private fun startCompat(context: Context, intent: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
