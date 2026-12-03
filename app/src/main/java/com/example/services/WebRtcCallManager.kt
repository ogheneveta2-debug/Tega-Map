package com.example.services

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class WebRtcConnectionStage(val label: String) {
    IDLE("Idle"),
    INITIALIZING("Initializing media…"),
    OFFERING("Calling…"),
    CONNECTING("Connecting media…"),
    CONNECTED("Connected"),
    FAILED("Connection issue"),
    ENDED("Call ended")
}

class WebRtcCallManager(
    private val context: Context
) {
    companion object {
        private const val TAG = "WebRtcCallManager"
        private var factoryInitialized = false
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    val eglBase: EglBase = EglBase.create()
    private val factory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var remoteVideoTrack: VideoTrack? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private val _stage = MutableStateFlow(WebRtcConnectionStage.IDLE)
    val stage: StateFlow<WebRtcConnectionStage> = _stage.asStateFlow()

    private var onIceCandidateGenerated: ((IceCandidate) -> Unit)? = null
    private var remoteDescriptionSet = false
    private val pendingRemoteIce = mutableListOf<IceCandidate>()

    init {
        synchronized(WebRtcCallManager::class.java) {
            if (!factoryInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    fun startSession(
        isVideo: Boolean,
        hasCameraPermission: Boolean,
        hasAudioPermission: Boolean,
        onIceCandidate: (IceCandidate) -> Unit
    ) {
        onIceCandidateGenerated = onIceCandidate
        _stage.value = WebRtcConnectionStage.INITIALIZING
        remoteDescriptionSet = false
        pendingRemoteIce.clear()

        audioManager?.apply {
            mode = AudioManager.MODE_IN_COMMUNICATION
            isSpeakerphoneOn = isVideo
        }

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                onIceCandidateGenerated?.invoke(candidate)
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                Log.d(TAG, "ICE state -> $newState")
                when (newState) {
                    PeerConnection.IceConnectionState.CHECKING -> _stage.value = WebRtcConnectionStage.CONNECTING
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> _stage.value = WebRtcConnectionStage.CONNECTED
                    PeerConnection.IceConnectionState.FAILED -> _stage.value = WebRtcConnectionStage.FAILED
                    PeerConnection.IceConnectionState.DISCONNECTED,
                    PeerConnection.IceConnectionState.CLOSED -> {
                        if (_stage.value != WebRtcConnectionStage.ENDED) {
                            _stage.value = WebRtcConnectionStage.ENDED
                        }
                    }
                    else -> Unit
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        runCatching { track.addSink(renderer) }
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
            override fun onAddStream(p0: MediaStream?) = Unit
            override fun onRemoveStream(p0: MediaStream?) = Unit
            override fun onDataChannel(p0: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        })

        if (hasAudioPermission) {
            val audioConstraints = MediaConstraints()
            audioSource = factory.createAudioSource(audioConstraints)
            localAudioTrack = factory.createAudioTrack("tegas_audio_0", audioSource)?.apply {
                setEnabled(true)
                peerConnection?.addTrack(this, listOf("tegas_stream"))
            }
        }

        if (isVideo && hasCameraPermission) {
            startCameraTrack()
        }
    }

    private fun startCameraTrack() {
        runCatching {
            val enumerator = Camera2Enumerator(appContext)
            val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: return

            val capturer = enumerator.createCapturer(deviceName, null) ?: return
            videoCapturer = capturer
            surfaceTextureHelper = SurfaceTextureHelper.create("TegasCaptureThread", eglBase.eglBaseContext)
            videoSource = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
            capturer.startCapture(640, 480, 24)
            localVideoTrack = factory.createVideoTrack("tegas_video_0", videoSource)?.apply {
                setEnabled(true)
                localRenderer?.let { addSink(it) }
                peerConnection?.addTrack(this, listOf("tegas_stream"))
            }
        }.onFailure { e ->
            Log.w(TAG, "Camera initialization skipped or failed: ${e.message}")
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        localRenderer = renderer
        localVideoTrack?.let { runCatching { it.addSink(renderer) } }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        remoteRenderer = renderer
        remoteVideoTrack?.let { runCatching { it.addSink(renderer) } }
    }

    fun createOffer(onOfferReady: (String) -> Unit, onFailure: (String) -> Unit) {
        val pc = peerConnection ?: return onFailure("PeerConnection not initialized")
        _stage.value = WebRtcConnectionStage.OFFERING
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val offer = desc ?: return onFailure("Empty offer SDP")
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        onOfferReady(offer.description)
                    }

                    override fun onSetFailure(err: String?) {
                        onFailure(err ?: "Failed to set local offer SDP")
                    }
                }, offer)
            }

            override fun onCreateFailure(err: String?) {
                onFailure(err ?: "Failed to create offer")
            }
        }, constraints)
    }

    fun acceptOfferAndCreateAnswer(
        offerSdp: String,
        onAnswerReady: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val pc = peerConnection ?: return onFailure("PeerConnection not initialized")
        _stage.value = WebRtcConnectionStage.CONNECTING
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingRemoteIce()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val answer = desc ?: return onFailure("Empty answer SDP")
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                onAnswerReady(answer.description)
                            }

                            override fun onSetFailure(err: String?) {
                                onFailure(err ?: "Failed to set local answer SDP")
                            }
                        }, answer)
                    }

                    override fun onCreateFailure(err: String?) {
                        onFailure(err ?: "Failed to create answer")
                    }
                }, constraints)
            }

            override fun onSetFailure(err: String?) {
                onFailure(err ?: "Failed to set remote offer SDP")
            }
        }, remoteOffer)
    }

    fun applyRemoteAnswer(answerSdp: String) {
        val pc = peerConnection ?: return
        if (remoteDescriptionSet) return
        _stage.value = WebRtcConnectionStage.CONNECTING
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingRemoteIce()
            }
        }, remoteAnswer)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        if (!remoteDescriptionSet || peerConnection == null) {
            pendingRemoteIce.add(ice)
        } else {
            peerConnection?.addIceCandidate(ice)
        }
    }

    private fun flushPendingRemoteIce() {
        val pc = peerConnection ?: return
        pendingRemoteIce.forEach { pc.addIceCandidate(it) }
        pendingRemoteIce.clear()
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun setSpeakerphone(enabled: Boolean) {
        audioManager?.isSpeakerphoneOn = enabled
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(null)
    }

    fun endSession() {
        _stage.value = WebRtcConnectionStage.ENDED
        remoteDescriptionSet = false
        pendingRemoteIce.clear()
        onIceCandidateGenerated = null

        runCatching { localRenderer?.let { localVideoTrack?.removeSink(it) } }
        runCatching { remoteRenderer?.let { remoteVideoTrack?.removeSink(it) } }
        localRenderer = null
        remoteRenderer = null
        remoteVideoTrack = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        audioManager?.apply {
            isSpeakerphoneOn = false
            mode = AudioManager.MODE_NORMAL
        }
    }

    fun release() {
        endSession()
        runCatching { factory.dispose() }
        runCatching { eglBase.release() }
    }
}

private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(p0: String?) = Unit
    override fun onSetFailure(p0: String?) = Unit
}
