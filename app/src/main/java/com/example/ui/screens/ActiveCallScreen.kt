package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.GroupCallWebRtcHub
import com.example.call.WebRtcCallManager
import com.example.data.model.CallSession
import com.example.data.model.GroupCallSignal
import com.example.data.model.IceCandidateRecord
import com.example.ui.components.AvatarView
import com.example.ui.theme.Emerald10
import com.example.ui.theme.Emerald50
import com.example.ui.theme.ErrorRed
import com.example.util.BartaStrings
import com.example.util.CallRingtoneHelper
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun ActiveCallScreen(
    strings: BartaStrings,
    currentUserId: String,
    call: CallSession,
    iceCandidates: List<IceCandidateRecord>,
    groupSignals: List<GroupCallSignal> = emptyList(),
    autoAccept: Boolean = false,
    onPublishOffer: (String) -> Unit,
    onPublishAnswer: (String) -> Unit,
    onSendIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
    onJoinGroupCall: () -> Unit = {},
    onSendGroupSignal: (toUid: String, signalType: String, payload: String, sdpMid: String?, sdpMLineIndex: Int?) -> Unit = { _, _, _, _, _ -> },
    onScreenShareChanged: (Boolean) -> Unit = {},
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit,
    onCloseScreen: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = call.callType == "video"
    val isCaller = call.callerId == currentUserId
    val isIncomingRinging = call.status == "ringing" &&
        (call.calleeId == currentUserId || (call.isGroupCall && !isCaller && currentUserId !in call.participantUids))
    val isOutgoingRinging = call.status == "ringing" && isCaller

    var isMuted by remember { mutableStateOf(false) }
    var isSpeakerOn by remember { mutableStateOf(isVideo) }
    var isCameraEnabled by remember { mutableStateOf(isVideo) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var offerPublished by remember(call.id) { mutableStateOf(false) }
    var answerPublished by remember(call.id) { mutableStateOf(false) }
    var remoteAnswerApplied by remember(call.id) { mutableStateOf(false) }
    var pendingScreenProjectionIntent by remember { mutableStateOf<Intent?>(null) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionsSettled by remember {
        mutableStateOf(
            hasMicPermission && (!isVideo || hasCameraPermission)
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
        hasCameraPermission = results[Manifest.permission.CAMERA] ?: hasCameraPermission
        permissionsSettled = true
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasMicPermission) needed.add(Manifest.permission.RECORD_AUDIO)
        if (isVideo && !hasCameraPermission) needed.add(Manifest.permission.CAMERA)
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray()) else permissionsSettled = true
    }

    LaunchedEffect(autoAccept, call.id, isIncomingRinging) {
        if (autoAccept && isIncomingRinging) onAccept()
    }

    LaunchedEffect(call.id, call.status) {
        if (call.status == "ringing" || call.status == "connected") {
            val peer = if (isCaller) call.calleeName else call.callerName
            com.example.service.CallForegroundService.startForActiveCall(
                context = context,
                callId = call.id,
                peerName = peer,
                callType = call.callType
            )
        }
    }

    // 1-on-1 WebRTC manager
    val webRtcManager = remember(call.id, call.isGroupCall) {
        if (!call.isGroupCall) {
            WebRtcCallManager(
                context = context.applicationContext,
                currentUserId = currentUserId,
                isVideoCall = isVideo,
                onLocalIceCandidate = { mid, idx, cand -> onSendIceCandidate(mid, idx, cand) }
            )
        } else null
    }

    // Multi-peer Group WebRTC Hub
    val groupHub = remember(call.id, call.isGroupCall) {
        if (call.isGroupCall) {
            GroupCallWebRtcHub(
                context = context.applicationContext,
                myUid = currentUserId,
                isVideoCall = isVideo,
                onSendSignal = { toUid, signalType, payload, mid, idx ->
                    onSendGroupSignal(toUid, signalType, payload, mid, idx)
                }
            )
        } else null
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onScreenShareChanged(true)
            pendingScreenProjectionIntent = data
        }
    }

    LaunchedEffect(pendingScreenProjectionIntent) {
        val intentData = pendingScreenProjectionIntent ?: return@LaunchedEffect
        delay(180)
        webRtcManager?.startScreenShare(intentData)
        pendingScreenProjectionIntent = null
    }

    val isScreenSharing by (webRtcManager?.isScreenSharing ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsStateWithLifecycle()

    val localVideoTrack by (webRtcManager?.localVideoTrack ?: groupHub!!.localVideoTrack).collectAsStateWithLifecycle()
    val remoteVideoTrack by (webRtcManager?.remoteVideoTrack ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsStateWithLifecycle()
    val groupRemoteTracks by (groupHub?.remoteVideoTracks ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyMap()) })
        .collectAsStateWithLifecycle()
    val iceState by (webRtcManager?.iceState ?: remember { kotlinx.coroutines.flow.MutableStateFlow("GROUP MESH") })
        .collectAsStateWithLifecycle()
    val isFrontCamera by (webRtcManager?.isFrontCamera ?: remember { kotlinx.coroutines.flow.MutableStateFlow(true) })
        .collectAsStateWithLifecycle()

    // 1-on-1 SDP signaling
    LaunchedEffect(call.id, call.isGroupCall, isCaller, permissionsSettled, hasMicPermission, hasCameraPermission, call.status) {
        if (call.isGroupCall || webRtcManager == null) return@LaunchedEffect
        if (call.status == "ended" || call.status == "declined" || call.status == "missed") return@LaunchedEffect
        if (isCaller && permissionsSettled && hasMicPermission) {
            webRtcManager.ensureStarted(hasMicPermission, hasCameraPermission)
            if (!offerPublished && call.offerSdp.isNullOrBlank()) {
                val offer = webRtcManager.createAndSetOffer()
                if (!offer.isNullOrBlank()) {
                    offerPublished = true
                    onPublishOffer(offer)
                }
            }
        }
    }

    LaunchedEffect(call.id, call.isGroupCall, isCaller, call.status, call.offerSdp, permissionsSettled, hasMicPermission, hasCameraPermission) {
        if (call.isGroupCall || webRtcManager == null) return@LaunchedEffect
        if (!isCaller && call.status == "connected" && !call.offerSdp.isNullOrBlank() && permissionsSettled && hasMicPermission) {
            webRtcManager.ensureStarted(hasMicPermission, hasCameraPermission)
            if (!answerPublished) {
                val answer = webRtcManager.acceptOfferAndCreateAnswer(call.offerSdp)
                if (!answer.isNullOrBlank()) {
                    answerPublished = true
                    onPublishAnswer(answer)
                }
            }
        }
    }

    LaunchedEffect(call.id, call.isGroupCall, isCaller, call.answerSdp) {
        if (!call.isGroupCall && webRtcManager != null && isCaller && !remoteAnswerApplied && !call.answerSdp.isNullOrBlank()) {
            if (webRtcManager.setRemoteAnswer(call.answerSdp)) remoteAnswerApplied = true
        }
    }

    LaunchedEffect(iceCandidates, call.isGroupCall) {
        if (!call.isGroupCall) webRtcManager?.addRemoteIceCandidates(iceCandidates)
    }

    // Group Call WebRTC lifecycle
    LaunchedEffect(call.id, call.isGroupCall, call.status, permissionsSettled, hasMicPermission, hasCameraPermission, call.participantUids) {
        if (!call.isGroupCall || groupHub == null) return@LaunchedEffect
        if (call.status == "connected" && permissionsSettled && hasMicPermission) {
            onJoinGroupCall()
            groupHub.ensureStarted(hasMicPermission, hasCameraPermission)
            call.participantUids.filter { it != currentUserId }.forEach { peerUid ->
                groupHub.connectToPeerIfInitiator(peerUid)
            }
        }
    }

    LaunchedEffect(groupSignals, call.isGroupCall) {
        if (!call.isGroupCall || groupHub == null) return@LaunchedEffect
        for (sig in groupSignals) {
            groupHub.handleIncomingSignal(sig)
        }
    }

    LaunchedEffect(isMuted) {
        webRtcManager?.setMuted(isMuted)
        groupHub?.setMuted(isMuted)
    }
    LaunchedEffect(isCameraEnabled) {
        webRtcManager?.setCameraEnabled(isCameraEnabled)
        groupHub?.setCameraEnabled(isCameraEnabled)
    }

    LaunchedEffect(call.id, call.status, isIncomingRinging, isOutgoingRinging) {
        when {
            isIncomingRinging -> CallRingtoneHelper.startIncomingRingtone(context, call.id)
            isOutgoingRinging -> CallRingtoneHelper.startOutgoingRingbackTone(call.id)
            else -> CallRingtoneHelper.stopAll()
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    LaunchedEffect(isMuted, isSpeakerOn, call.status) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = isMuted
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (isSpeakerOn) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) audioManager.setCommunicationDevice(device)
                else @Suppress("DEPRECATION") audioManager.isSpeakerphoneOn = isSpeakerOn
            } else {
                @Suppress("DEPRECATION") audioManager.isSpeakerphoneOn = isSpeakerOn
            }
        }
    }

    DisposableEffect(call.id) {
        onDispose {
            CallRingtoneHelper.stopAll()
            webRtcManager?.dispose()
            groupHub?.dispose()
            runCatching {
                audioManager.isMicrophoneMute = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioManager.clearCommunicationDevice()
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    LaunchedEffect(call.status) {
        if (call.status == "ended" || call.status == "declined" || call.status == "missed") {
            CallRingtoneHelper.stopAll()
            delay(800)
            onCloseScreen()
        }
    }

    LaunchedEffect(call.status) {
        while (call.status == "connected") {
            delay(1000)
            elapsedSeconds++
        }
    }

    val peerName = if (call.isGroupCall) call.calleeName else if (isCaller) call.calleeName else call.callerName
    val eglCtx = webRtcManager?.eglBase?.eglBaseContext ?: groupHub!!.eglBase.eglBaseContext

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Emerald10, Color(0xFF030706), Color.Black)))
            .systemBarsPadding()
    ) {
        if (call.isGroupCall && groupRemoteTracks.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (groupRemoteTracks.size <= 1) 1 else 2),
                modifier = Modifier.fillMaxSize().padding(top = 64.dp, bottom = 110.dp, start = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(groupRemoteTracks.entries.toList(), key = { it.key }) { (_, track) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, Emerald50.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    ) {
                        WebRtcVideoSurface(
                            track = track,
                            eglContext = eglCtx,
                            mirror = false,
                            zOrderMediaOverlay = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else if (!call.isGroupCall && isVideo && remoteVideoTrack != null) {
            WebRtcVideoSurface(
                track = remoteVideoTrack,
                eglContext = eglCtx,
                mirror = false,
                zOrderMediaOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
        } else if (isVideo && isCameraEnabled && localVideoTrack != null && call.status == "ringing") {
            WebRtcVideoSurface(
                track = localVideoTrack,
                eglContext = eglCtx,
                mirror = isFrontCamera && !isScreenSharing,
                zOrderMediaOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(color = Color.Black.copy(alpha = 0.56f), shape = RoundedCornerShape(50)) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = Emerald50, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "E2EE ${if (call.isGroupCall) "Group " else ""}${if (isVideo) "Video" else "Voice"} • $iceState",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                    if (call.isScreenSharing || isScreenSharing) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(color = Emerald50, shape = RoundedCornerShape(50)) {
                            Text(
                                text = "Screen Sharing Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (isVideo && (isCameraEnabled || isScreenSharing) && localVideoTrack != null && call.status == "connected") {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 46.dp)
                            .size(width = 96.dp, height = 136.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, Emerald50, RoundedCornerShape(16.dp))
                    ) {
                        WebRtcVideoSurface(
                            track = localVideoTrack,
                            eglContext = eglCtx,
                            mirror = isFrontCamera && !isScreenSharing,
                            zOrderMediaOverlay = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if ((!isVideo || (remoteVideoTrack == null && groupRemoteTracks.isEmpty()))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!isVideo || localVideoTrack == null || call.status == "connected") {
                        AvatarView(name = peerName, avatarData = call.callerAvatar, size = 112.dp, isGroup = call.isGroupCall)
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                    Text(peerName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    val statusText = when {
                        isIncomingRinging -> strings.incomingCall
                        call.status == "ringing" -> strings.calling
                        call.status == "connected" -> "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
                        else -> call.status.replaceFirstChar { it.uppercase() }
                    }
                    Text(statusText, style = MaterialTheme.typography.titleMedium, color = Emerald50)
                }
            } else {
                Surface(color = Color.Black.copy(alpha = 0.45f), shape = RoundedCornerShape(50)) {
                    Text(
                        text = "$peerName • %02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            if (isIncomingRinging) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(color = ErrorRed, shape = CircleShape, modifier = Modifier.size(68.dp)) {
                            IconButton(onClick = onDecline, modifier = Modifier.testTag("decline_call_button")) {
                                Icon(Icons.Filled.CallEnd, contentDescription = strings.decline, tint = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(strings.decline, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(color = Emerald50, shape = CircleShape, modifier = Modifier.size(68.dp)) {
                            IconButton(onClick = onAccept, modifier = Modifier.testTag("accept_call_button")) {
                                Icon(Icons.Filled.Call, contentDescription = strings.accept, tint = Color.Black)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(strings.accept, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallToggleBtn(
                            icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            active = isMuted,
                            desc = "Mute",
                            onClick = { isMuted = !isMuted }
                        )
                        CallToggleBtn(
                            icon = Icons.Filled.VolumeUp,
                            active = isSpeakerOn,
                            desc = "Speaker",
                            onClick = { isSpeakerOn = !isSpeakerOn }
                        )
                        if (isVideo) {
                            CallToggleBtn(
                                icon = if (isCameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                active = !isCameraEnabled,
                                desc = "Toggle Camera",
                                onClick = { isCameraEnabled = !isCameraEnabled }
                            )
                            if (webRtcManager != null) {
                                CallToggleBtn(
                                    icon = Icons.Filled.Cameraswitch,
                                    active = false,
                                    desc = "Flip Camera",
                                    onClick = { webRtcManager.switchCamera() }
                                )
                                CallToggleBtn(
                                    icon = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                                    active = isScreenSharing,
                                    desc = strings.screenShare,
                                    testTag = "screen_share_button",
                                    onClick = {
                                        if (isScreenSharing) {
                                            webRtcManager.stopScreenShare()
                                            onScreenShareChanged(false)
                                        } else {
                                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                            screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                                        }
                                    }
                                )
                            }
                        }
                        Surface(
                            color = ErrorRed,
                            shape = CircleShape,
                            modifier = Modifier.size(54.dp).clip(CircleShape)
                        ) {
                            IconButton(onClick = onEndCall, modifier = Modifier.testTag("end_call_button")) {
                                Icon(Icons.Filled.CallEnd, contentDescription = strings.endCall, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack?,
    eglContext: EglBase.Context,
    mirror: Boolean,
    zOrderMediaOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(track, renderer) {
        val currentTrack = track
        val currentRenderer = renderer
        if (currentTrack != null && currentRenderer != null) {
            runCatching { currentTrack.addSink(currentRenderer) }
        }
        onDispose {
            if (currentTrack != null && currentRenderer != null) {
                runCatching { currentTrack.removeSink(currentRenderer) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { renderer?.release() }
            renderer = null
        }
    }

    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setZOrderMediaOverlay(zOrderMediaOverlay)
                setMirror(mirror)
                renderer = this
            }
        },
        update = { view -> view.setMirror(mirror) },
        modifier = modifier
    )
}

@Composable
private fun CallToggleBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    desc: String,
    testTag: String = "",
    onClick: () -> Unit
) {
    Surface(
        color = if (active) Color.White else Color.White.copy(alpha = 0.16f),
        shape = CircleShape,
        modifier = Modifier.size(46.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier
        ) {
            Icon(imageVector = icon, contentDescription = desc, tint = if (active) Color.Black else Color.White)
        }
    }
}
