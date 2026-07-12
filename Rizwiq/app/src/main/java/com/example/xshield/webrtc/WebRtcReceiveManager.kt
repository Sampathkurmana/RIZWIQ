package com.example.xshield.webrtc

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.firebase.database.*
import com.example.xshield.FirebaseConfigManager
import kotlinx.coroutines.flow.MutableStateFlow
import org.webrtc.*
import org.json.JSONObject
import java.nio.ByteBuffer

object WebRtcReceiveManager {
    val remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val eglBaseContext = MutableStateFlow<EglBase.Context?>(null)
    var eglBase: EglBase? = null
        private set

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null
    @Volatile private var pcfInitialized = false

    private var database: FirebaseDatabase? = null
    private var deviceId: String = ""

    private var offerListener: ValueEventListener? = null
    private var childIceListener: ValueEventListener? = null

    private val queuedIceCandidates = mutableListOf<IceCandidate>()
    private val processedIceCandidates = mutableSetOf<String>()
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()

    // Caching state for reconnection
    private var appContext: Context? = null
    private var isExplicitlyStopped = false
    private var reconnectAttemptCount = 0
    private const val MAX_RECONNECT_ATTEMPTS = 50  // resets to 0 on each successful connect, so this is
                                                   // really "consecutive failures" — high enough to ride
                                                   // out network switches / long blips during a session.
    private val mainHandler = Handler(Looper.getMainLooper())

    private val reconnectRunnable = Runnable {
        if (isExplicitlyStopped) return@Runnable
        if (reconnectAttemptCount >= MAX_RECONNECT_ATTEMPTS) {
            android.util.Log.e("WebRtcReceiveManager", "Max reconnect attempts reached on parent side.")
            return@Runnable
        }
        reconnectAttemptCount++
        android.util.Log.d("WebRtcReceiveManager", "Triggering WebRTC reconnect... Attempt $reconnectAttemptCount of $MAX_RECONNECT_ATTEMPTS")
        
        val ctx = appContext
        val dId = deviceId
        if (ctx != null && dId.isNotEmpty()) {
            executor.execute {
                performCleanup()
                mainHandler.postDelayed({
                    if (!isExplicitlyStopped) {
                        startSession(ctx, dId, isReconnect = true)
                    }
                }, 1500)
            }
        }
    }

    private fun scheduleReconnect() {
        if (isExplicitlyStopped) return
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.postDelayed(reconnectRunnable, 3000)
    }

    private fun cancelReconnect() {
        mainHandler.removeCallbacks(reconnectRunnable)
    }

    /**
     * Reads custom ICE/TURN servers from Firebase (webrtc db -> config/iceServers). Set this once in
     * the Firebase console with real TURN credentials and BOTH apps pick it up — no rebuild needed.
     * Each child node: { "urls": "turn:host:3478", "username": "...", "credential": "..." }.
     */
    private fun customIceServers(): List<PeerConnection.IceServer> {
        return try {
            val snap = com.google.android.gms.tasks.Tasks.await(
                FirebaseConfigManager.getWebRtcDb().getReference("config/iceServers").get(),
                6, java.util.concurrent.TimeUnit.SECONDS
            )
            val list = mutableListOf<PeerConnection.IceServer>()
            for (child in snap.children) {
                val urls = child.child("urls").getValue(String::class.java)
                    ?: child.child("url").getValue(String::class.java) ?: continue
                val username = child.child("username").getValue(String::class.java)
                val credential = child.child("credential").getValue(String::class.java)
                val b = PeerConnection.IceServer.builder(urls)
                if (!username.isNullOrEmpty()) b.setUsername(username)
                if (!credential.isNullOrEmpty()) b.setPassword(credential)
                list.add(b.createIceServer())
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun startSession(context: Context, devId: String, isReconnect: Boolean = false) {
        executor.execute {
            if (peerConnection != null) return@execute
            
            if (!isReconnect) {
                isExplicitlyStopped = false
                reconnectAttemptCount = 0
            }
            
            appContext = context.applicationContext
            deviceId = devId
            database = FirebaseConfigManager.getWebRtcDb()

            val signalingRef = database!!.getReference("webrtc_signaling/$deviceId")

            eglBase = EglBase.create(null, EglBase.ConfigBuilder().setHasAlphaChannel(false).createConfigAttributes())
            val eglContext = eglBase!!.eglBaseContext
            eglBaseContext.value = eglContext

            // Must run once per process; re-initializing the native factory each session is unstable.
            if (!pcfInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .createInitializationOptions()
                )
                pcfInitialized = true
            }

            val options = PeerConnectionFactory.Options()
            val videoEncoderFactory = DefaultVideoEncoderFactory(eglContext, true, true)
            val videoDecoderFactory = DefaultVideoDecoderFactory(eglContext)

            peerConnectionFactory = PeerConnectionFactory.builder()
                .setOptions(options)
                .setVideoEncoderFactory(videoEncoderFactory)
                .setVideoDecoderFactory(videoDecoderFactory)
                .createPeerConnectionFactory()

            // YOUR custom TURN servers (Firebase config/iceServers) first — needed for cross-network —
            // with the public ones as fallback. Must match the child side.
            val iceServers = customIceServers() + listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:openrelay.metered.ca:80").createIceServer(),
                PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80")
                    .setUsername("openrelayproject")
                    .setPassword("openrelayproject")
                    .createIceServer(),
                PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443")
                    .setUsername("openrelayproject")
                    .setPassword("openrelayproject")
                    .createIceServer(),
                PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443?transport=tcp")
                    .setUsername("openrelayproject")
                    .setPassword("openrelayproject")
                    .createIceServer()
                // ── ADD YOUR OWN TURN SERVER HERE for reliable streaming off Wi-Fi ──
                // The free openrelay relay above is unreliable on mobile networks. Replace with your
                // TURN creds (metered.ca / Twilio / self-hosted coturn). MUST match the child side.
                // , PeerConnection.IceServer.builder("turn:YOUR_TURN_HOST:3478")
                //       .setUsername("YOUR_USERNAME").setPassword("YOUR_PASSWORD").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }

            peerConnection = peerConnectionFactory!!.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null) {
                        val map = mapOf(
                            "sdp" to candidate.sdp,
                            "sdpMid" to candidate.sdpMid,
                            "sdpMLineIndex" to candidate.sdpMLineIndex
                        )
                        signalingRef.child("candidates/parent").push().setValue(map)
                    }
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack.value = track
                    }
                }

                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack.value = track
                    }
                }

                override fun onDataChannel(channel: DataChannel?) {
                    dataChannel = channel
                    channel?.registerObserver(object : DataChannel.Observer {
                        override fun onBufferedAmountChange(previousAmount: Long) {}
                        override fun onStateChange() {
                            android.util.Log.d("WebRtcReceiveManager", "DataChannel state changed: ${channel.state()}")
                        }
                        override fun onMessage(buffer: DataChannel.Buffer?) {}
                    })
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    android.util.Log.d("WebRtcReceiveManager", "ICE Connection State changed: $state")
                    if (state == PeerConnection.IceConnectionState.DISCONNECTED ||
                        state == PeerConnection.IceConnectionState.FAILED) {
                        scheduleReconnect()
                    } else if (state == PeerConnection.IceConnectionState.CONNECTED ||
                               state == PeerConnection.IceConnectionState.COMPLETED) {
                        cancelReconnect()
                        reconnectAttemptCount = 0  // reset budget so future blips can still reconnect
                    }
                }
                
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {
                    if (stream != null && stream.videoTracks.isNotEmpty()) {
                        remoteVideoTrack.value = stream.videoTracks[0]
                    }
                }
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onRemoveTrack(receiver: RtpReceiver?) {}
                override fun onRenegotiationNeeded() {}
            })

            // Listen for Offer
            offerListener = signalingRef.child("offer").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    executor.execute {
                        if (snapshot.exists()) {
                            val sdp = snapshot.child("sdp").value?.toString()
                            android.util.Log.d("WebRtcReceiveManager", "Received remote SDP Offer from Firebase")
                            if (sdp != null) {
                                val desc = SessionDescription(SessionDescription.Type.OFFER, sdp)
                                peerConnection?.setRemoteDescription(object : SdpObserver {
                                    override fun onCreateSuccess(p0: SessionDescription?) {}
                                    override fun onSetSuccess() {
                                        android.util.Log.d("WebRtcReceiveManager", "Remote SDP Offer set successfully, creating SDP Answer")
                                        executor.execute {
                                            synchronized(queuedIceCandidates) {
                                                for (candidate in queuedIceCandidates) {
                                                    peerConnection?.addIceCandidate(candidate)
                                                }
                                                queuedIceCandidates.clear()
                                            }
                                            // Create Answer
                                            peerConnection?.createAnswer(object : SdpObserver {
                                                override fun onCreateSuccess(answerDesc: SessionDescription?) {
                                                    android.util.Log.d("WebRtcReceiveManager", "SDP Answer created successfully")
                                                    executor.execute {
                                                        if (answerDesc != null) {
                                                            peerConnection?.setLocalDescription(object : SdpObserver {
                                                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                                                override fun onSetSuccess() {
                                                                    android.util.Log.d("WebRtcReceiveManager", "Local SDP Answer set successfully")
                                                                    val answerMap = mapOf(
                                                                        "type" to "answer",
                                                                        "sdp" to answerDesc.description
                                                                    )
                                                                    signalingRef.child("answer").setValue(answerMap)
                                                                }
                                                                override fun onCreateFailure(p0: String?) {
                                                                    android.util.Log.e("WebRtcReceiveManager", "Failed to set local SDP Answer: $p0")
                                                                }
                                                                override fun onSetFailure(p0: String?) {
                                                                    android.util.Log.e("WebRtcReceiveManager", "Failed to set local SDP Answer: $p0")
                                                                }
                                                             }, answerDesc)
                                                        }
                                                    }
                                                }
                                                override fun onSetSuccess() {}
                                                override fun onCreateFailure(p0: String?) {
                                                    android.util.Log.e("WebRtcReceiveManager", "Failed to create SDP Answer: $p0")
                                                }
                                                override fun onSetFailure(p0: String?) {
                                                    android.util.Log.e("WebRtcReceiveManager", "Failed to create SDP Answer: $p0")
                                                }
                                            }, MediaConstraints())
                                        }
                                    }
                                    override fun onCreateFailure(p0: String?) {
                                        android.util.Log.e("WebRtcReceiveManager", "Failed to set remote SDP Offer: $p0")
                                    }
                                    override fun onSetFailure(p0: String?) {
                                        android.util.Log.e("WebRtcReceiveManager", "Failed to set remote SDP Offer: $p0")
                                    }
                                }, desc)
                            }
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    android.util.Log.e("WebRtcReceiveManager", "Offer listener cancelled: ${error.message}")
                }
            })

            // Listen for Child ICE Candidates
            childIceListener = signalingRef.child("candidates/child").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    executor.execute {
                        if (snapshot.exists()) {
                            for (child in snapshot.children) {
                                val sdp = child.child("sdp").value?.toString()
                                val sdpMid = child.child("sdpMid").value?.toString()
                                val sdpMLineIndexVal = child.child("sdpMLineIndex").value
                                val sdpMLineIndex = when (sdpMLineIndexVal) {
                                    is Number -> sdpMLineIndexVal.toInt()
                                    else -> null
                                }
                                if (sdp != null && sdpMid != null && sdpMLineIndex != null) {
                                    val candidate = IceCandidate(sdpMid, sdpMLineIndex, sdp)
                                    val candidateId = "${sdpMid}_${sdpMLineIndex}_$sdp"
                                    synchronized(processedIceCandidates) {
                                        if (!processedIceCandidates.contains(candidateId)) {
                                            processedIceCandidates.add(candidateId)
                                            if (peerConnection?.remoteDescription != null) {
                                                peerConnection?.addIceCandidate(candidate)
                                            } else {
                                                synchronized(queuedIceCandidates) {
                                                    queuedIceCandidates.add(candidate)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) {}
            })
        }
    }

    fun sendTap(x: Float, y: Float) {
        executor.execute {
            val dc = dataChannel
            if (dc != null && dc.state() == DataChannel.State.OPEN) {
                val json = JSONObject().apply {
                    put("action", "tap")
                    put("x", x)
                    put("y", y)
                }
                val buffer = ByteBuffer.wrap(json.toString().toByteArray())
                dc.send(DataChannel.Buffer(buffer, false))
            } else {
                writeGestureToFirebase(mapOf(
                    "action" to "tap",
                    "x" to x,
                    "y" to y,
                    "timestamp" to ServerValue.TIMESTAMP
                ))
            }
        }
    }

    fun sendSwipe(startX: Float, startY: Float, endX: Float, endY: Float, duration: Long) {
        executor.execute {
            val dc = dataChannel
            if (dc != null && dc.state() == DataChannel.State.OPEN) {
                val json = JSONObject().apply {
                    put("action", "swipe")
                    put("startX", startX)
                    put("startY", startY)
                    put("endX", endX)
                    put("endY", endY)
                    put("duration", duration)
                }
                val buffer = ByteBuffer.wrap(json.toString().toByteArray())
                dc.send(DataChannel.Buffer(buffer, false))
            } else {
                writeGestureToFirebase(mapOf(
                    "action" to "swipe",
                    "startX" to startX,
                    "startY" to startY,
                    "endX" to endX,
                    "endY" to endY,
                    "duration" to duration,
                    "timestamp" to ServerValue.TIMESTAMP
                ))
            }
        }
    }

    private fun writeGestureToFirebase(gestureMap: Map<String, Any>) {
        if (database != null && deviceId.isNotEmpty()) {
            database!!.getReference("commands/$deviceId/gestures").push().setValue(gestureMap)
        }
    }

    fun sendSystemAction(action: String) {
        executor.execute {
            val dc = dataChannel
            if (dc != null && dc.state() == DataChannel.State.OPEN) {
                val json = JSONObject().apply {
                    put("action", "system_action")
                    put("type", action)
                }
                val buffer = ByteBuffer.wrap(json.toString().toByteArray())
                dc.send(DataChannel.Buffer(buffer, false))
            } else {
                writeGestureToFirebase(mapOf(
                    "action" to "system_action",
                    "type" to action,
                    "timestamp" to ServerValue.TIMESTAMP
                ))
            }
        }
    }

    private fun performCleanup() {
        mainHandler.removeCallbacks(reconnectRunnable)

        // Detach the UI from the track/egl FIRST so the Compose VideoRenderer removes its sink and
        // releases its SurfaceViewRenderer before we dispose the native objects below. Disposing the
        // video track / EglBase while the renderer still holds them crashes the app natively.
        remoteVideoTrack.value = null
        eglBaseContext.value = null

        try {
            dataChannel?.dispose()
        } catch (e: Exception) {}
        dataChannel = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (e: Exception) {}
        peerConnection = null

        try {
            peerConnectionFactory?.dispose()
        } catch (e: Exception) {}
        peerConnectionFactory = null

        try {
            eglBase?.release()
        } catch (e: Exception) {}
        eglBase = null
    }

    fun stopSession() {
        isExplicitlyStopped = true
        executor.execute {
            if (database != null && deviceId.isNotEmpty()) {
                offerListener?.let {
                    database!!.getReference("webrtc_signaling/$deviceId/offer").removeEventListener(it)
                }
                childIceListener?.let {
                    database!!.getReference("webrtc_signaling/$deviceId/candidates/child").removeEventListener(it)
                }
                database!!.getReference("webrtc_signaling/$deviceId").removeValue()
            }

            synchronized(queuedIceCandidates) {
                queuedIceCandidates.clear()
            }
            synchronized(processedIceCandidates) {
                processedIceCandidates.clear()
            }

            performCleanup()

            offerListener = null
            childIceListener = null
        }
    }
}
