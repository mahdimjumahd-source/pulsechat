package com.example.audio

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID

enum class WebRtcCallState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
}

/**
 * Native Android WebRTC bidirectional voice audio engine backed by
 * io.getstream:stream-webrtc-android. Interoperates seamlessly with the
 * PulseChat Web companion app over Firestore signaling.
 */
class WebRtcCallEngine(
    context: Context,
    private val isCaller: Boolean,
    private val onLocalOfferSdp: (String) -> Unit,
    private val onLocalAnswerSdp: (String) -> Unit,
    private val onLocalIceCandidate: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private val _connectionState = MutableStateFlow(WebRtcCallState.IDLE)
    val connectionState: StateFlow<WebRtcCallState> = _connectionState.asStateFlow()

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val processedCandidateKeys = mutableSetOf<String>()
    private val lock = Any()

    @Volatile
    private var disposed = false

    @Volatile
    private var isMuted = false

    @Volatile
    private var remoteDescriptionSet = false

    @Volatile
    private var sentOffer = false

    @Volatile
    private var lastAppliedOffer = ""

    @Volatile
    private var lastAppliedAnswer = ""

    @Volatile
    private var localCandidatesSent = 0

    fun start() {
        synchronized(lock) {
            if (disposed || peerConnection != null) return
            _connectionState.value = WebRtcCallState.CONNECTING
        }

        try {
            ensureWebRtcInitialized(appContext)

            val adm = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
                .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
            peerConnectionFactory = factory

            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            }

            val source = factory.createAudioSource(audioConstraints)
            audioSource = source

            val track = factory.createAudioTrack("pulsechat_audio_${UUID.randomUUID()}", source)
            track.setEnabled(!isMuted)
            localAudioTrack = track

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                iceCandidatePoolSize = 4
            }

            val pc = factory.createPeerConnection(rtcConfig, peerObserver)
            if (pc == null) {
                Log.e(TAG, "createPeerConnection returned null")
                _connectionState.value = WebRtcCallState.FAILED
                return
            }
            peerConnection = pc

            // Add real bidirectional microphone audio track
            pc.addTrack(track, listOf("pulsechat_local_stream"))

            if (isCaller && !sentOffer) {
                sentOffer = true
                createAndSendOffer(pc)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebRtcCallEngine", e)
            _connectionState.value = WebRtcCallState.FAILED
        }
    }

    private fun isRealSdp(sdp: String): Boolean {
        val trimmed = sdp.trim()
        return trimmed.length > 80 &&
            trimmed.contains("v=0") &&
            trimmed.contains("m=audio") &&
            !trimmed.contains("127.0.0.1")
    }

    private fun createAndSendOffer(pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (disposed || desc == null) return
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                    override fun onSetSuccess() {
                        if (!disposed) {
                            onLocalOfferSdp(desc.description)
                        }
                    }
                }, desc)
            }
        }, constraints)
    }

    fun onRemoteOfferReceived(offerSdp: String) {
        if (disposed || isCaller) return
        if (!isRealSdp(offerSdp)) return
        val pc = peerConnection ?: return
        synchronized(lock) {
            if (offerSdp == lastAppliedOffer) return
            lastAppliedOffer = offerSdp
        }
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteOffer") {
            override fun onSetSuccess() {
                if (disposed) return
                synchronized(lock) {
                    remoteDescriptionSet = true
                }
                flushPendingRemoteCandidates(pc)

                val answerConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (disposed || desc == null) return
                        pc.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                            override fun onSetSuccess() {
                                if (!disposed) {
                                    onLocalAnswerSdp(desc.description)
                                }
                            }
                        }, desc)
                    }
                }, answerConstraints)
            }
        }, remoteOffer)
    }

    fun onRemoteAnswerReceived(answerSdp: String) {
        if (disposed || !isCaller) return
        if (!isRealSdp(answerSdp)) return
        val pc = peerConnection ?: return
        synchronized(lock) {
            if (answerSdp == lastAppliedAnswer) return
            lastAppliedAnswer = answerSdp
        }
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswer") {
            override fun onSetSuccess() {
                if (disposed) return
                synchronized(lock) {
                    remoteDescriptionSet = true
                }
                flushPendingRemoteCandidates(pc)
            }
        }, remoteAnswer)
    }

    fun onRemoteIceCandidatesReceived(candidates: List<String>) {
        if (disposed) return
        val pc = peerConnection ?: return
        candidates.forEach { raw ->
            val shouldProcess = synchronized(lock) { processedCandidateKeys.add(raw) }
            if (!shouldProcess) return@forEach
            val parsed = parseIceCandidate(raw) ?: return@forEach
            val ready = synchronized(lock) {
                if (remoteDescriptionSet) {
                    true
                } else {
                    pendingRemoteCandidates.add(parsed)
                    false
                }
            }
            if (ready) {
                try {
                    pc.addIceCandidate(parsed)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed adding remote ICE candidate", e)
                }
            }
        }
    }

    private fun flushPendingRemoteCandidates(pc: PeerConnection) {
        val toFlush = synchronized(lock) {
            val copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            copy
        }
        toFlush.forEach { candidate ->
            try {
                pc.addIceCandidate(candidate)
            } catch (e: Exception) {
                Log.w(TAG, "Failed flushing ICE candidate", e)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        try {
            localAudioTrack?.setEnabled(!muted)
        } catch (_: Exception) {
        }
    }

    fun dispose() {
        synchronized(lock) {
            if (disposed) return
            disposed = true
            pendingRemoteCandidates.clear()
            processedCandidateKeys.clear()
        }
        try {
            localAudioTrack?.setEnabled(false)
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null

        try {
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        audioSource = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null

        try {
            peerConnectionFactory?.dispose()
        } catch (_: Exception) {
        }
        peerConnectionFactory = null

        try {
            audioDeviceModule?.release()
        } catch (_: Exception) {
        }
        audioDeviceModule = null
        _connectionState.value = WebRtcCallState.IDLE
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            if (disposed) return
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED,
                -> _connectionState.value = WebRtcCallState.CONNECTED
                PeerConnection.IceConnectionState.DISCONNECTED ->
                    _connectionState.value = WebRtcCallState.RECONNECTING
                PeerConnection.IceConnectionState.FAILED ->
                    _connectionState.value = WebRtcCallState.FAILED
                PeerConnection.IceConnectionState.CHECKING,
                PeerConnection.IceConnectionState.NEW,
                -> _connectionState.value = WebRtcCallState.CONNECTING
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (disposed || candidate == null) return
            if (localCandidatesSent >= MAX_LOCAL_CANDIDATES) return
            localCandidatesSent++
            try {
                val json = JSONObject().apply {
                    put("candidate", candidate.sdp)
                    put("sdpMid", candidate.sdpMid ?: "0")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                }.toString()
                onLocalIceCandidate(json)
            } catch (e: Exception) {
                Log.w(TAG, "Failed serializing ICE candidate", e)
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(dc: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            if (!disposed && receiver?.track()?.kind() == "audio") {
                try {
                    receiver.track()?.setEnabled(true)
                } catch (_: Exception) {
                }
            }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            if (!disposed && transceiver?.receiver?.track()?.kind() == "audio") {
                try {
                    transceiver.receiver.track()?.setEnabled(true)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun parseIceCandidate(raw: String): IceCandidate? {
        return try {
            val obj = JSONObject(raw)
            val sdp = obj.optString("candidate")
            if (sdp.isBlank()) return null
            val sdpMid = obj.optString("sdpMid", "0")
            val sdpMLineIndex = obj.optInt("sdpMLineIndex", 0)
            IceCandidate(sdpMid, sdpMLineIndex, sdp)
        } catch (_: Exception) {
            null
        }
    }

    private open class SimpleSdpObserver(private val label: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$label create failure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$label set failure: $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcCallEngine"
        private const val MAX_LOCAL_CANDIDATES = 45

        @Volatile
        private var initialized = false

        @Synchronized
        private fun ensureWebRtcInitialized(context: Context) {
            if (initialized) return
            val options = PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(options)
            initialized = true
        }
    }
}
