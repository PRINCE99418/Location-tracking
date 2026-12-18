package net.tracenet.app.service

import android.content.Context
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.tracenet.app.domain.VpnCaptureBus
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import javax.inject.Inject
import javax.inject.Singleton

enum class CallSessionStatus {
    IDLE, SIGNALING, CONNECTING, ACTIVE, ENDED, ERROR
}

data class CallRuntimeState(
    val status: CallSessionStatus = CallSessionStatus.IDLE,
    val peerTarget: String = "",
    val elapsedSeconds: Int = 0,
    val muted: Boolean = false,
    val speakerOn: Boolean = false,
    val signalingConnected: Boolean = false,
    val discoveredPeerIp: String = "",
    val logLines: List<String> = emptyList()
)

@Singleton
class WebRtcCallManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(CallRuntimeState())
    val state: StateFlow<CallRuntimeState> = _state.asStateFlow()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var webSocket: WebSocket? = null
    private var timerJob: Job? = null

    fun startCall(target: String, signalingWsUrl: String) {
        hangUp()
        appendLog("> initializing webrtc audio session -> $target")
        _state.value = CallRuntimeState(
            status = CallSessionStatus.SIGNALING,
            peerTarget = target,
            logLines = listOf("> initializing webrtc audio session -> $target")
        )

        runCatching {
            initFactoryIfNeeded()
            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }

            peerConnection = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    appendLog("> ice state: ${newState?.name}")
                    if (newState == PeerConnection.IceConnectionState.CONNECTED) {
                        _state.value = _state.value.copy(status = CallSessionStatus.ACTIVE)
                        startTimer()
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {
                    appendLog("> ice gathering: ${newState?.name}")
                }
                override fun onIceCandidate(candidate: IceCandidate?) {
                    candidate ?: return
                    extractIpFromCandidate(candidate.sdp)?.let { ip ->
                        _state.value = _state.value.copy(discoveredPeerIp = ip)
                        VpnCaptureBus.emitIp(ip, "ICE/UDP", 3478)
                        appendLog("> ice candidate ip: $ip")
                    }
                    val payload = JSONObject()
                        .put("type", "candidate")
                        .put("sdpMid", candidate.sdpMid)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp)
                    webSocket?.send(payload.toString())
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(dc: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
            })

            val constraints = MediaConstraints()
            audioSource = factory?.createAudioSource(constraints)
            localAudioTrack = factory?.createAudioTrack("tracenet_audio_0", audioSource)
            localAudioTrack?.setEnabled(true)
            localAudioTrack?.let { peerConnection?.addTrack(it, listOf("tracenet_stream")) }

            connectSignaling(signalingWsUrl)
            createOffer()
        }.onFailure { err ->
            appendLog("> ERR: ${err.message ?: "WebRTC init failed"}")
            _state.value = _state.value.copy(status = CallSessionStatus.ERROR)
        }
    }

    private fun initFactoryIfNeeded() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    private fun connectSignaling(url: String) {
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
            appendLog("> WARN: invalid signaling ws url, local ICE active")
            return
        }
        val req = Request.Builder().url(url).build()
        webSocket = okHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.value = _state.value.copy(
                    signalingConnected = true,
                    status = CallSessionStatus.CONNECTING
                )
                appendLog("> signaling ws connected ($url)")
                startTimer()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val obj = JSONObject(text)
                    when (obj.optString("type")) {
                        "answer" -> {
                            val sdp = obj.optString("sdp")
                            if (sdp.isNotBlank()) {
                                peerConnection?.setRemoteDescription(
                                    SimpleSdpObserver(),
                                    SessionDescription(SessionDescription.Type.ANSWER, sdp)
                                )
                            }
                        }
                        "candidate" -> {
                            val cand = obj.optString("candidate")
                            extractIpFromCandidate(cand)?.let { ip ->
                                _state.value = _state.value.copy(discoveredPeerIp = ip)
                                VpnCaptureBus.emitIp(ip, "REMOTE_ICE", 3478)
                            }
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                appendLog("> signaling ws notice: ${t.message ?: "offline"}")
            }
        })
    }

    private fun createOffer() {
        peerConnection?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                sdp ?: return
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                val payload = JSONObject()
                    .put("type", "offer")
                    .put("target", _state.value.peerTarget)
                    .put("sdp", sdp.description)
                webSocket?.send(payload.toString())
                appendLog("> sdp offer dispatched")
            }
        }, MediaConstraints())
    }

    fun toggleMute() {
        val next = !_state.value.muted
        localAudioTrack?.setEnabled(!next)
        _state.value = _state.value.copy(muted = next)
        appendLog(if (next) "> mic muted" else "> mic unmuted")
    }

    fun toggleSpeaker() {
        val next = !_state.value.speakerOn
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = next
        }
        _state.value = _state.value.copy(speakerOn = next)
        appendLog(if (next) "> speakerphone enabled" else "> earpiece enabled")
    }

    fun hangUp() {
        timerJob?.cancel()
        timerJob = null
        runCatching { webSocket?.close(1000, "hangup") }
        webSocket = null
        runCatching { peerConnection?.close() }
        peerConnection = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        localAudioTrack = null
        if (_state.value.status != CallSessionStatus.IDLE) {
            _state.value = _state.value.copy(
                status = CallSessionStatus.ENDED,
                signalingConnected = false
            )
            appendLog("> call terminated")
        }
    }

    private fun startTimer() {
        if (timerJob != null) return
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _state.value = _state.value.copy(
                    elapsedSeconds = _state.value.elapsedSeconds + 1,
                    status = CallSessionStatus.ACTIVE
                )
            }
        }
    }

    private fun appendLog(line: String) {
        _state.value = _state.value.copy(
            logLines = (_state.value.logLines + line).takeLast(40)
        )
    }

    private fun extractIpFromCandidate(sdp: String): String? {
        val tokens = sdp.split(" ")
        if (tokens.size >= 5) {
            val candidateIp = tokens[4].trim()
            if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(candidateIp)) {
                return candidateIp
            }
        }
        return null
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
