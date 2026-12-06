package com.example.call

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.util.Log
import com.example.data.model.IceCandidateRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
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
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume

class WebRtcCallManager(
    context: Context,
    private val currentUserId: String,
    private val isVideoCall: Boolean,
    private val onLocalIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit
) {
    private val appContext = context.applicationContext

    val eglBase: EglBase = EglBase.create()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _iceState = MutableStateFlow("CONNECTING")
    val iceState: StateFlow<String> = _iceState.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _isScreenSharing = MutableStateFlow(false)
    val isScreenSharing: StateFlow<Boolean> = _isScreenSharing.asStateFlow()

    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var videoSender: RtpSender? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenHelper: SurfaceTextureHelper? = null
    private var screenSource: VideoSource? = null
    private var screenVideoTrack: VideoTrack? = null

    private var isInitialized = false
    private var isDisposed = false
    private var remoteDescriptionSet = false
    private val processedCandidateIds = mutableSetOf<String>()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()

    @Synchronized
    fun ensureStarted(hasMicPermission: Boolean, hasCameraPermission: Boolean) {
        if (isDisposed || isInitialized || !hasMicPermission) return
        ensureFactoryInitialized(appContext)

        val adm = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord init error: $errorMessage")
                }
                override fun onWebRtcAudioRecordStartError(
                    errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioRecord start error: $errorCode $errorMessage")
                }
                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord error: $errorMessage")
                }
            })
            .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack init error: $errorMessage")
                }
                override fun onWebRtcAudioTrackStartError(
                    errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioTrack start error: $errorCode $errorMessage")
                }
                override fun onWebRtcAudioTrackError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack error: $errorMessage")
                }
            })
            .createAudioDeviceModule()
        audioDeviceModule = adm

        val pcFactory = PeerConnectionFactory.builder()
            .setOptions(PeerConnectionFactory.Options())
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = pcFactory

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                _iceState.value = state?.name ?: "UNKNOWN"
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null && !isDisposed) {
                    onLocalIceCandidate(
                        candidate.sdpMid ?: "0",
                        candidate.sdpMLineIndex,
                        candidate.sdp
                    )
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null && _remoteVideoTrack.value == null) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                }
                stream?.audioTracks?.forEach { it.setEnabled(true) }
            }

            override fun onRemoveStream(stream: MediaStream?) {}

            override fun onDataChannel(channel: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                }
            }
        })
        peerConnection = pc

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val aSource = pcFactory.createAudioSource(audioConstraints)
        audioSource = aSource
        val aTrack = pcFactory.createAudioTrack("BARTA_AUDIO", aSource).apply { setEnabled(true) }
        localAudioTrack = aTrack
        pc?.addTrack(aTrack, listOf("BARTA_STREAM"))

        if (isVideoCall && hasCameraPermission) {
            startLocalVideoCapture(pcFactory, pc)
        }

        isInitialized = true
    }

    private fun startLocalVideoCapture(pcFactory: PeerConnectionFactory, pc: PeerConnection?) {
        val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(false)
        }
        val devices = enumerator.deviceNames
        val frontName = devices.firstOrNull { enumerator.isFrontFacing(it) } ?: devices.firstOrNull()
        if (frontName != null) {
            val capturer = enumerator.createCapturer(frontName, null)
            if (capturer != null) {
                videoCapturer = capturer
                val helper = SurfaceTextureHelper.create("BartaCaptureThread", eglBase.eglBaseContext)
                surfaceTextureHelper = helper
                val vSource = pcFactory.createVideoSource(capturer.isScreencast)
                videoSource = vSource
                capturer.initialize(helper, appContext, vSource.capturerObserver)
                runCatching { capturer.startCapture(640, 480, 24) }
                    .onFailure { Log.w(TAG, "Failed to start capture", it) }
                val vTrack = pcFactory.createVideoTrack("BARTA_VIDEO", vSource).apply { setEnabled(true) }
                _localVideoTrack.value = vTrack
                videoSender = pc?.addTrack(vTrack, listOf("BARTA_STREAM"))
            }
        }
    }

    suspend fun createAndSetOffer(): String? {
        val pc = peerConnection ?: return null
        if (isDisposed) return null
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(
                MediaConstraints.KeyValuePair(
                    "OfferToReceiveVideo",
                    if (isVideoCall) "true" else "false"
                )
            )
        }
        val offer = pc.createOfferSuspend(constraints) ?: return null
        if (!pc.setLocalDescriptionSuspend(offer)) return null
        return offer.description
    }

    suspend fun acceptOfferAndCreateAnswer(offerSdp: String): String? {
        val pc = peerConnection ?: return null
        if (isDisposed) return null
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        if (!pc.setRemoteDescriptionSuspend(remoteOffer)) return null
        markRemoteDescriptionReadyAndFlush(pc)

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(
                MediaConstraints.KeyValuePair(
                    "OfferToReceiveVideo",
                    if (isVideoCall) "true" else "false"
                )
            )
        }
        val answer = pc.createAnswerSuspend(constraints) ?: return null
        if (!pc.setLocalDescriptionSuspend(answer)) return null
        return answer.description
    }

    suspend fun setRemoteAnswer(answerSdp: String): Boolean {
        val pc = peerConnection ?: return false
        if (isDisposed || remoteDescriptionSet) return false
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        val ok = pc.setRemoteDescriptionSuspend(remoteAnswer)
        if (ok) {
            markRemoteDescriptionReadyAndFlush(pc)
        }
        return ok
    }

    @Synchronized
    private fun markRemoteDescriptionReadyAndFlush(pc: PeerConnection) {
        remoteDescriptionSet = true
        for (cand in pendingRemoteCandidates) {
            runCatching { pc.addIceCandidate(cand) }
        }
        pendingRemoteCandidates.clear()
    }

    @Synchronized
    fun addRemoteIceCandidates(records: List<IceCandidateRecord>) {
        if (isDisposed) return
        val pc = peerConnection
        for (record in records) {
            if (record.id.isBlank() || record.senderId == currentUserId) continue
            if (!processedCandidateIds.add(record.id)) continue
            val ice = IceCandidate(record.sdpMid, record.sdpMLineIndex, record.candidate)
            if (pc != null && remoteDescriptionSet) {
                runCatching { pc.addIceCandidate(ice) }
            } else {
                pendingRemoteCandidates.add(ice)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack.value?.setEnabled(enabled)
    }

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(object :
            CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                _isFrontCamera.value = isFrontCamera
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    @Synchronized
    fun startScreenShare(mediaProjectionData: Intent): Boolean {
        if (isDisposed) return false
        val pcFactory = factory ?: return false
        val pc = peerConnection ?: return false
        return runCatching {
            stopScreenShareInternal()
            val capturer = ScreenCapturerAndroid(
                mediaProjectionData,
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopScreenShare()
                    }
                }
            )
            val helper = SurfaceTextureHelper.create("ChatBeeScreenThread", eglBase.eglBaseContext)
            val source = pcFactory.createVideoSource(true)
            capturer.initialize(helper, appContext, source.capturerObserver)
            capturer.startCapture(720, 1280, 15)
            val track = pcFactory.createVideoTrack("CHATBEE_SCREEN", source).apply { setEnabled(true) }
            screenCapturer = capturer
            screenHelper = helper
            screenSource = source
            screenVideoTrack = track

            val sender = videoSender ?: pc.senders.firstOrNull { it.track()?.kind() == "video" }
            if (sender != null) {
                sender.setTrack(track, false)
                videoSender = sender
            } else {
                videoSender = pc.addTrack(track, listOf("BARTA_STREAM"))
            }
            _localVideoTrack.value = track
            _isScreenSharing.value = true
            true
        }.getOrElse { err ->
            Log.e(TAG, "Failed to start screen share", err)
            stopScreenShareInternal()
            false
        }
    }

    @Synchronized
    fun stopScreenShare() {
        stopScreenShareInternal()
        val camTrack = localVideoTrackOrNull()
        if (camTrack != null) {
            videoSender?.setTrack(camTrack, false)
            _localVideoTrack.value = camTrack
        }
    }

    private fun localVideoTrackOrNull(): VideoTrack? {
        val vSrc = videoSource ?: return null
        val pcFactory = factory ?: return null
        return pcFactory.createVideoTrack("BARTA_VIDEO_RESTORED", vSrc).apply { setEnabled(true) }
    }

    private fun stopScreenShareInternal() {
        _isScreenSharing.value = false
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        screenCapturer = null
        runCatching { screenVideoTrack?.dispose() }
        screenVideoTrack = null
        runCatching { screenSource?.dispose() }
        screenSource = null
        runCatching { screenHelper?.dispose() }
        screenHelper = null
    }

    @Synchronized
    fun dispose() {
        if (isDisposed) return
        isDisposed = true
        stopScreenShareInternal()
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { _localVideoTrack.value?.setEnabled(false) }
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        runCatching { factory?.dispose() }
        factory = null
        runCatching { audioDeviceModule?.release() }
        audioDeviceModule = null
        runCatching { eglBase.release() }
    }

    private suspend fun PeerConnection.createOfferSuspend(constraints: MediaConstraints): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (cont.isActive) cont.resume(desc)
                }
                override fun onCreateFailure(err: String?) {
                    Log.w(TAG, "createOffer failed: $err")
                    if (cont.isActive) cont.resume(null)
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }

    private suspend fun PeerConnection.createAnswerSuspend(constraints: MediaConstraints): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            createAnswer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (cont.isActive) cont.resume(desc)
                }
                override fun onCreateFailure(err: String?) {
                    Log.w(TAG, "createAnswer failed: $err")
                    if (cont.isActive) cont.resume(null)
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }

    private suspend fun PeerConnection.setLocalDescriptionSuspend(desc: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            setLocalDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    Log.w(TAG, "setLocalDescription failed: $err")
                    if (cont.isActive) cont.resume(false)
                }
            }, desc)
        }

    private suspend fun PeerConnection.setRemoteDescriptionSuspend(desc: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            setRemoteDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    Log.w(TAG, "setRemoteDescription failed: $err")
                    if (cont.isActive) cont.resume(false)
                }
            }, desc)
        }

    private companion object {
        const val TAG = "BartaWebRTC"

        @Volatile
        private var factoryGloballyInitialized = false

        @Synchronized
        fun ensureFactoryInitialized(context: Context) {
            if (!factoryGloballyInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryGloballyInitialized = true
            }
        }
    }
}
