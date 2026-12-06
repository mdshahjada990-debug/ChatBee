package com.example.call

import android.content.Context
import android.util.Log
import com.example.data.model.GroupCallSignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class GroupCallWebRtcHub(
    context: Context,
    private val myUid: String,
    private val isVideoCall: Boolean,
    private val onSendSignal: (toUid: String, signalType: String, payload: String, sdpMid: String?, sdpMLineIndex: Int?) -> Unit
) {
    private val appContext = context.applicationContext
    val eglBase: EglBase = EglBase.create()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTracks = MutableStateFlow<Map<String, VideoTrack>>(emptyMap())
    val remoteVideoTracks: StateFlow<Map<String, VideoTrack>> = _remoteVideoTracks.asStateFlow()

    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private val processedSignalIds = ConcurrentHashMap.newKeySet<String>()

    private var factory: PeerConnectionFactory? = null
    private var adm: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var started = false
    private var disposed = false

    @Synchronized
    fun ensureStarted(hasMicPermission: Boolean, hasCameraPermission: Boolean) {
        if (disposed || started || !hasMicPermission) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext).createInitializationOptions()
        )
        val audioModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        adm = audioModule
        val pcFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = pcFactory

        val aSrc = pcFactory.createAudioSource(MediaConstraints())
        audioSource = aSrc
        localAudioTrack = pcFactory.createAudioTrack("GRP_AUDIO_$myUid", aSrc).apply { setEnabled(true) }

        if (isVideoCall && hasCameraPermission) {
            val enumerator = if (Camera2Enumerator.isSupported(appContext)) Camera2Enumerator(appContext) else Camera1Enumerator(false)
            val camName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: enumerator.deviceNames.firstOrNull()
            if (camName != null) {
                val cap = enumerator.createCapturer(camName, null)
                if (cap != null) {
                    videoCapturer = cap
                    val helper = SurfaceTextureHelper.create("GroupCamThread", eglBase.eglBaseContext)
                    surfaceHelper = helper
                    val vSrc = pcFactory.createVideoSource(false)
                    videoSource = vSrc
                    cap.initialize(helper, appContext, vSrc.capturerObserver)
                    runCatching { cap.startCapture(480, 360, 20) }
                    _localVideoTrack.value = pcFactory.createVideoTrack("GRP_VIDEO_$myUid", vSrc).apply { setEnabled(true) }
                }
            }
        }
        started = true
    }

    suspend fun connectToPeerIfInitiator(peerUid: String) {
        if (disposed || !started || peerUid == myUid || peerConnections.containsKey(peerUid)) return
        // Deterministic tie-breaker: lexicographically smaller UID initiates offer
        if (myUid >= peerUid) return
        val pc = getOrCreatePeerConnection(peerUid) ?: return
        val offer = pc.createOfferSuspend(MediaConstraints()) ?: return
        if (pc.setLocalDescriptionSuspend(offer)) {
            onSendSignal(peerUid, "offer", offer.description, null, null)
        }
    }

    suspend fun handleIncomingSignal(signal: GroupCallSignal) {
        if (disposed || !started) return
        if (signal.id.isBlank() || signal.toUid != myUid || signal.fromUid == myUid) return
        if (!processedSignalIds.add(signal.id)) return
        val peerUid = signal.fromUid
        val pc = getOrCreatePeerConnection(peerUid) ?: return

        when (signal.signalType) {
            "offer" -> {
                val remote = SessionDescription(SessionDescription.Type.OFFER, signal.payload)
                if (pc.setRemoteDescriptionSuspend(remote)) {
                    val answer = pc.createAnswerSuspend(MediaConstraints()) ?: return
                    if (pc.setLocalDescriptionSuspend(answer)) {
                        onSendSignal(peerUid, "answer", answer.description, null, null)
                    }
                }
            }
            "answer" -> {
                val remote = SessionDescription(SessionDescription.Type.ANSWER, signal.payload)
                pc.setRemoteDescriptionSuspend(remote)
            }
            "ice" -> {
                val cand = IceCandidate(signal.sdpMid ?: "0", signal.sdpMLineIndex ?: 0, signal.payload)
                runCatching { pc.addIceCandidate(cand) }
            }
        }
    }

    private fun getOrCreatePeerConnection(peerUid: String): PeerConnection? {
        peerConnections[peerUid]?.let { return it }
        val pcFactory = factory ?: return null
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = pcFactory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(cand: IceCandidate?) {
                if (cand != null && !disposed) {
                    onSendSignal(peerUid, "ice", cand.sdp, cand.sdpMid, cand.sdpMLineIndex)
                }
            }
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                val v = stream?.videoTracks?.firstOrNull()
                if (v != null) {
                    v.setEnabled(true)
                    _remoteVideoTracks.value = _remoteVideoTracks.value + (peerUid to v)
                }
            }
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val t = receiver?.track()
                if (t is VideoTrack) {
                    t.setEnabled(true)
                    _remoteVideoTracks.value = _remoteVideoTracks.value + (peerUid to t)
                } else if (t is AudioTrack) {
                    t.setEnabled(true)
                }
            }
            override fun onTrack(transceiver: RtpTransceiver?) {
                val t = transceiver?.receiver?.track()
                if (t is VideoTrack) {
                    t.setEnabled(true)
                    _remoteVideoTracks.value = _remoteVideoTracks.value + (peerUid to t)
                }
            }
        }) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("GRP_STREAM_$myUid")) }
        _localVideoTrack.value?.let { pc.addTrack(it, listOf("GRP_STREAM_$myUid")) }
        peerConnections[peerUid] = pc
        return pc
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        _localVideoTrack.value?.setEnabled(enabled)
    }

    @Synchronized
    fun dispose() {
        if (disposed) return
        disposed = true
        peerConnections.values.forEach { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        peerConnections.clear()
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        runCatching { _localVideoTrack.value?.dispose() }
        _localVideoTrack.value = null
        _remoteVideoTracks.value = emptyMap()
        runCatching { videoSource?.dispose() }
        runCatching { surfaceHelper?.dispose() }
        runCatching { localAudioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { factory?.dispose() }
        runCatching { adm?.release() }
        runCatching { eglBase.release() }
    }

    private suspend fun PeerConnection.createOfferSuspend(c: MediaConstraints): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            createOffer(object : SdpObserver {
                override fun onCreateSuccess(d: SessionDescription?) { if (cont.isActive) cont.resume(d) }
                override fun onCreateFailure(e: String?) { Log.w(TAG, "Group offer failed: $e"); if (cont.isActive) cont.resume(null) }
                override fun onSetSuccess() {}
                override fun onSetFailure(p0: String?) {}
            }, c)
        }

    private suspend fun PeerConnection.createAnswerSuspend(c: MediaConstraints): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            createAnswer(object : SdpObserver {
                override fun onCreateSuccess(d: SessionDescription?) { if (cont.isActive) cont.resume(d) }
                override fun onCreateFailure(e: String?) { Log.w(TAG, "Group answer failed: $e"); if (cont.isActive) cont.resume(null) }
                override fun onSetSuccess() {}
                override fun onSetFailure(p0: String?) {}
            }, c)
        }

    private suspend fun PeerConnection.setLocalDescriptionSuspend(d: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            setLocalDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetSuccess() { if (cont.isActive) cont.resume(true) }
                override fun onSetFailure(p0: String?) { if (cont.isActive) cont.resume(false) }
            }, d)
        }

    private suspend fun PeerConnection.setRemoteDescriptionSuspend(d: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            setRemoteDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetSuccess() { if (cont.isActive) cont.resume(true) }
                override fun onSetFailure(p0: String?) { if (cont.isActive) cont.resume(false) }
            }, d)
        }

    private companion object {
        const val TAG = "ChatBeeGroupRTC"
    }
}
