package com.example.xshield.childagent.webrtc

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import com.example.xshield.childagent.XShieldAccessibilityService
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.example.xshield.childagent.FirebaseConfigManager
import org.webrtc.*
import java.nio.ByteBuffer
import org.json.JSONObject

object WebRtcStreamManager {
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var eglBase: EglBase? = null
    private var dataChannel: DataChannel? = null
    @Volatile private var pcfInitialized = false

    private var database: FirebaseDatabase? = null
    private var deviceId: String = ""

    private var answerListener: ValueEventListener? = null
    private var parentIceListener: ValueEventListener? = null

    private val queuedIceCandidates = mutableListOf<IceCandidate>()
    private val processedIceCandidates = mutableSetOf<String>()
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()

    // Caching state for reconnection
    private var lastContext: Context? = null
    private var lastStreamType: String = ""
    private var lastResultCode: Int = 0
    private var lastData: Intent? = null

    private var isExplicitlyStopped = false
    private var reconnectAttemptCount = 0
    private const val MAX_RECONNECT_ATTEMPTS = 50  // resets to 0 on each successful connect, so this is
                                                   // really "consecutive failures" — high enough to ride
                                                   // out network switches / long blips during a session.
    private val mainHandler = Handler(Looper.getMainLooper())

    private val reconnectRunnable = Runnable {
        if (isExplicitlyStopped) return@Runnable
        if (reconnectAttemptCount >= MAX_RECONNECT_ATTEMPTS) {
            android.util.Log.e("WebRtcStreamManager", "Max reconnect attempts reached on child side.")
            return@Runnable
        }
        reconnectAttemptCount++
        android.util.Log.d("WebRtcStreamManager", "Triggering WebRTC stream restart... Attempt $reconnectAttemptCount of $MAX_RECONNECT_ATTEMPTS")

        val ctx = lastContext
        val dId = deviceId
        val sType = lastStreamType
        val rCode = lastResultCode
        val dataIntent = lastData
        
        if (ctx != null && dId.isNotEmpty()) {
            executor.execute {
                performCleanup()
                mainHandler.postDelayed({
                    if (!isExplicitlyStopped) {
                        startStream(ctx, dId, sType, rCode, dataIntent, isReconnect = true)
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

    fun startStream(
        context: Context,
        devId: String,
        streamType: String,
        resultCode: Int = 0,
        data: Intent? = null,
        isReconnect: Boolean = false
    ) {
        executor.execute {
            if (peerConnection != null) return@execute
            
            if (!isReconnect) {
                isExplicitlyStopped = false
                reconnectAttemptCount = 0
            }
            
            lastContext = context.applicationContext
            deviceId = devId
            lastStreamType = streamType
            lastResultCode = resultCode
            lastData = data

            FirebaseConfigManager.initialize(context)
            database = FirebaseConfigManager.getWebRtcDb()

            // Clear previous signaling data to avoid stale connection attempts
            val signalingRef = database!!.getReference("webrtc_signaling/$deviceId")
            signalingRef.removeValue()

            eglBase = EglBase.create(null, EglBase.ConfigBuilder().setHasAlphaChannel(false).createConfigAttributes())
            val eglContext = eglBase!!.eglBaseContext

            // Initialize PeerConnectionFactory — once per process; re-initializing is unstable.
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

            // Create PeerConnection. YOUR custom TURN servers (from Firebase config/iceServers) are
            // tried first — essential for cross-network streaming — with the public ones as fallback.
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
                // TURN creds (metered.ca / Twilio / self-hosted coturn). MUST match the parent side.
                // , PeerConnection.IceServer.builder("turn:YOUR_TURN_HOST:3478")
                //       .setUsername("YOUR_USERNAME").setPassword("YOUR_PASSWORD").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }

            peerConnection = peerConnectionFactory!!.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    executor.execute {
                        if (candidate != null) {
                            val map = mapOf(
                                "sdp" to candidate.sdp,
                                "sdpMid" to candidate.sdpMid,
                                "sdpMLineIndex" to candidate.sdpMLineIndex
                            )
                            signalingRef.child("candidates/child").push().setValue(map)
                        }
                    }
                }

                override fun onDataChannel(channel: DataChannel?) {}
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    android.util.Log.d("WebRtcStreamManager", "ICE connection state changed: $state")
                    if (state == PeerConnection.IceConnectionState.FAILED ||
                        state == PeerConnection.IceConnectionState.DISCONNECTED) {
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
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
                override fun onRemoveTrack(receiver: RtpReceiver?) {}
                override fun onTrack(transceiver: RtpTransceiver?) {}
                override fun onRenegotiationNeeded() {}
            })

            // Setup Screen or Camera Capturer
            if (streamType == "screen") {
                if (data == null) {
                    android.util.Log.e("WebRtcStreamManager", "Screen share data intent is null!")
                    return@execute
                }
                videoCapturer = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopStream()
                    }
                })
            } else {
                val isFront = streamType == "camera_front"
                val enumerator = Camera2Enumerator(context)
                val deviceNames = enumerator.deviceNames
                var chosenDevice: String? = null
                for (name in deviceNames) {
                    if (isFront && enumerator.isFrontFacing(name)) {
                        chosenDevice = name
                        break
                    } else if (!isFront && enumerator.isBackFacing(name)) {
                        chosenDevice = name
                        break
                    }
                }
                if (chosenDevice == null) {
                    chosenDevice = deviceNames.firstOrNull()
                }
                if (chosenDevice != null) {
                    videoCapturer = enumerator.createCapturer(chosenDevice, object : CameraVideoCapturer.CameraEventsHandler {
                        override fun onCameraError(error: String?) {}
                        override fun onCameraDisconnected() {}
                        override fun onCameraFreezed(error: String?) {}
                        override fun onCameraOpening(cameraName: String?) {}
                        override fun onFirstFrameAvailable() {}
                        override fun onCameraClosed() {}
                    })
                } else {
                    android.util.Log.e("WebRtcStreamManager", "No camera device found!")
                    return@execute
                }
            }

            surfaceTextureHelper = SurfaceTextureHelper.create("WebRtcVideoThread", eglContext)
            videoSource = peerConnectionFactory!!.createVideoSource(videoCapturer!!.isScreencast)
            videoCapturer!!.initialize(surfaceTextureHelper, context, videoSource!!.capturerObserver)
            
            if (streamType == "screen") {
                val metrics = context.resources.displayMetrics
                var screenWidth = metrics.widthPixels
                var screenHeight = metrics.heightPixels
                
                // Cap maximum dimension at 1280px to prevent hardware video encoder buffer failures (black screen)
                val maxDim = 1280
                if (screenWidth > maxDim || screenHeight > maxDim) {
                    if (screenWidth > screenHeight) {
                        screenHeight = (screenHeight * maxDim) / screenWidth
                        screenWidth = maxDim
                    } else {
                        screenWidth = (screenWidth * maxDim) / screenHeight
                        screenHeight = maxDim
                    }
                }
                
                val finalWidth = maxOf((screenWidth / 16) * 16, 16)
                val finalHeight = maxOf((screenHeight / 16) * 16, 16)

                videoCapturer!!.startCapture(finalWidth, finalHeight, 20)

                // Move the helper activity to back instead of finishing, to retain MediaProjection token on Android 14
                Handler(Looper.getMainLooper()).post {
                    com.example.xshield.childagent.ScreenShareHelperActivity.activeInstance?.moveTaskToBack(true)
                }
            } else {
                // Camera Stream: 1280x720 at 30 fps
                videoCapturer!!.startCapture(1280, 720, 30)
            }

            videoTrack = peerConnectionFactory!!.createVideoTrack("VIDEO_TRACK_ID", videoSource)
            peerConnection!!.addTrack(videoTrack, listOf("STREAM_ID"))

            // Create Offerer Data Channel
            val dcInit = DataChannel.Init()
            dataChannel = peerConnection!!.createDataChannel("gesture_channel", dcInit)
            dataChannel!!.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {
                    android.util.Log.d("WebRtcStreamManager", "DataChannel state: ${dataChannel?.state()}")
                }
                override fun onMessage(buffer: DataChannel.Buffer?) {
                    if (buffer != null && !buffer.binary) {
                        val dataBytes = ByteArray(buffer.data.remaining())
                        buffer.data.get(dataBytes)
                        val message = String(dataBytes)
                        handleDataChannelMessage(message)
                    }
                }
            })

            // Create Offer
            peerConnection!!.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    android.util.Log.d("WebRtcStreamManager", "SDP Offer created successfully")
                    executor.execute {
                        if (desc != null) {
                            val modifiedSdp = modifySdpBitrate(desc.description, 1200) // 1.2 Mbps for scaled screen share
                            val modifiedDesc = SessionDescription(desc.type, modifiedSdp)
                            
                            peerConnection?.setLocalDescription(object : SdpObserver {
                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onSetSuccess() {
                                    android.util.Log.d("WebRtcStreamManager", "Local SDP Offer set successfully")
                                    configureVideoSenderBitrate()
                                    executor.execute {
                                        val offerMap = mapOf(
                                            "type" to "offer",
                                            "sdp" to modifiedDesc.description
                                        )
                                        signalingRef.child("offer").setValue(offerMap)
                                    }
                                }
                                override fun onCreateFailure(p0: String?) {
                                    android.util.Log.e("WebRtcStreamManager", "Failed to set local SDP Offer: $p0")
                                }
                                override fun onSetFailure(p0: String?) {
                                    android.util.Log.e("WebRtcStreamManager", "Failed to set local SDP Offer: $p0")
                                }
                            }, modifiedDesc)
                        }
                    }
                }
                override fun onSetSuccess() {}
                override fun onCreateFailure(p0: String?) {
                    android.util.Log.e("WebRtcStreamManager", "Failed to create SDP Offer: $p0")
                }
                override fun onSetFailure(p0: String?) {
                    android.util.Log.e("WebRtcStreamManager", "Failed to create SDP Offer: $p0")
                }
            }, MediaConstraints())

            // Listen for Answer
            answerListener = signalingRef.child("answer").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    executor.execute {
                        if (snapshot.exists()) {
                            val sdp = snapshot.child("sdp").value?.toString()
                            android.util.Log.d("WebRtcStreamManager", "Received remote SDP Answer from Firebase")
                            if (sdp != null) {
                                val desc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
                                peerConnection?.setRemoteDescription(object : SdpObserver {
                                    override fun onCreateSuccess(p0: SessionDescription?) {}
                                    override fun onSetSuccess() {
                                        android.util.Log.d("WebRtcStreamManager", "Remote SDP Answer set successfully, flushing queued ICE candidates")
                                        configureVideoSenderBitrate()
                                        executor.execute {
                                            synchronized(queuedIceCandidates) {
                                                for (candidate in queuedIceCandidates) {
                                                    peerConnection?.addIceCandidate(candidate)
                                                }
                                                queuedIceCandidates.clear()
                                            }
                                        }
                                    }
                                    override fun onCreateFailure(p0: String?) {
                                        android.util.Log.e("WebRtcStreamManager", "Failed to set remote SDP Answer: $p0")
                                    }
                                    override fun onSetFailure(p0: String?) {
                                        android.util.Log.e("WebRtcStreamManager", "Failed to set remote SDP Answer: $p0")
                                    }
                                }, desc)
                            }
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    android.util.Log.e("WebRtcStreamManager", "Answer listener cancelled: ${error.message}")
                }
            })

            // Listen for Parent ICE Candidates
            parentIceListener = signalingRef.child("candidates/parent").addValueEventListener(object : ValueEventListener {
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

    private fun handleDataChannelMessage(message: String) {
        try {
            val json = JSONObject(message)
            val action = json.optString("action")
            if (action == "tap") {
                val x = json.optDouble("x").toFloat()
                val y = json.optDouble("y").toFloat()
                
                Handler(Looper.getMainLooper()).post {
                    XShieldAccessibilityService.instance?.injectTap(x, y)
                }
            } else if (action == "swipe") {
                val startX = json.optDouble("startX").toFloat()
                val startY = json.optDouble("startY").toFloat()
                val endX = json.optDouble("endX").toFloat()
                val endY = json.optDouble("endY").toFloat()
                val duration = json.optLong("duration", 300L)
                
                Handler(Looper.getMainLooper()).post {
                    XShieldAccessibilityService.instance?.injectSwipe(startX, startY, endX, endY, duration)
                }
            } else if (action == "system_action") {
                val type = json.optString("type")
                Handler(Looper.getMainLooper()).post {
                    XShieldAccessibilityService.instance?.performSystemAction(type)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun performCleanup() {
        mainHandler.removeCallbacks(reconnectRunnable)

        try {
            dataChannel?.dispose()
        } catch (e: Exception) {
            android.util.Log.e("WebRtcStreamManager", "Error disposing dataChannel", e)
        }
        dataChannel = null

        // Stop AND dispose the capturer. For screen share this releases the MediaProjection —
        // leaking it (the previous behaviour: stop without dispose) blocks the next screen-share
        // session from starting, which looks like "screen share not working" after the first try.
        try {
            videoCapturer?.stopCapture()
        } catch (e: Exception) {}
        try {
            videoCapturer?.dispose()
        } catch (e: Exception) {}
        videoCapturer = null

        try {
            videoTrack?.dispose()
        } catch (e: Exception) {}
        videoTrack = null

        try {
            videoSource?.dispose()
        } catch (e: Exception) {}
        videoSource = null

        // Dispose the SurfaceTextureHelper only AFTER the source/capturer that used it are gone.
        try {
            surfaceTextureHelper?.dispose()
        } catch (e: Exception) {}
        surfaceTextureHelper = null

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

    fun stopStream() {
        isExplicitlyStopped = true
        Handler(Looper.getMainLooper()).post {
            com.example.xshield.childagent.ScreenShareHelperActivity.activeInstance?.finish()
        }
        executor.execute {
            if (database != null && deviceId.isNotEmpty()) {
                answerListener?.let {
                    database!!.getReference("webrtc_signaling/$deviceId/answer").removeEventListener(it)
                }
                parentIceListener?.let {
                    database!!.getReference("webrtc_signaling/$deviceId/candidates/parent").removeEventListener(it)
                }
                // Wipe signaling data and command parameters from database
                try {
                    database!!.getReference("webrtc_signaling/$deviceId").removeValue()
                    database!!.getReference("commands/$deviceId/gestures").removeValue()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            synchronized(queuedIceCandidates) {
                queuedIceCandidates.clear()
            }
            synchronized(processedIceCandidates) {
                processedIceCandidates.clear()
            }

            performCleanup()

            answerListener = null
            parentIceListener = null
        }
    }

    private fun modifySdpBitrate(sdpDescription: String, bitrateKbps: Int): String {
        val lines = sdpDescription.split("\r\n").toMutableList()
        var videoLineIndex = -1
        for (i in lines.indices) {
            if (lines[i].startsWith("m=video")) {
                videoLineIndex = i
                break
            }
        }
        if (videoLineIndex == -1) {
            return sdpDescription
        }

        var insertIndex = videoLineIndex + 1
        val it = lines.listIterator(insertIndex)
        while (it.hasNext()) {
            val line = it.next()
            if (line.startsWith("m=") || line.startsWith("t=") || line.startsWith("s=") || line.startsWith("o=")) {
                break
            }
            if (line.startsWith("b=AS:") || line.startsWith("b=TIAS:")) {
                it.remove()
            }
        }

        lines.add(videoLineIndex + 1, "b=AS:$bitrateKbps")
        lines.add(videoLineIndex + 2, "b=TIAS:${bitrateKbps * 1000}")
        
        return lines.joinToString("\r\n")
    }

    private fun configureVideoSenderBitrate() {
        executor.execute {
            try {
                val senders = peerConnection?.senders ?: return@execute
                for (sender in senders) {
                    val track = sender.track()
                    if (track != null && track.kind() == "video") {
                        val parameters = sender.parameters
                        var updated = false
                        for (encoding in parameters.encodings) {
                            encoding.maxBitrateBps = 1200 * 1024 // 1.2 Mbps max
                            encoding.minBitrateBps = 150 * 1024  // 150 Kbps min
                            encoding.scaleResolutionDownBy = 2.0 // Scale resolution down by 2x in WebRTC
                            updated = true
                        }
                        if (updated) {
                            sender.parameters = parameters
                            android.util.Log.d("WebRtcStreamManager", "Successfully configured video sender bitrate to 1.2 Mbps.")
                        }
                    }
                }
            } catch (e: java.lang.Exception) {
                android.util.Log.e("WebRtcStreamManager", "Error configuring video sender parameters", e)
            }
        }
    }
}
