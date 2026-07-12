package com.example.xshield

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList

// Data Classes
data class CallData(
    val id: String,
    val type: String, // "Incoming", "Outgoing", "Missed"
    val name: String,
    val number: String,
    val duration: String, // in seconds, e.g. "135" (02:15)
    val date: String,
    val address: String,
    val timestamp: Long = 0L,
    val hostingerFileId: Int? = null
)

data class BlockedNumber(
    val id: String,
    val number: String,
    val type: String, // "Incoming", "Outgoing", "Both"
    val date: String,
    val blocked: Boolean
)

data class SmsData(
    val id: String,
    val type: String, // "Incoming" or "Outgoing"
    val name: String,
    val message: String,
    val number: String,
    val date: String,
    val address: String,
    val timestamp: Long = 0L
)

data class MmsData(
    val id: String,
    val type: String,
    val contents: String, // "Image", "Audio", "Document"
    val name: String,
    val message: String,
    val number: String,
    val subject: String,
    val date: String,
    val address: String
)

data class PictureData(
    val id: String,
    val date: String,
    val info: String, // e.g. "1080x2400, 2.4 MB"
    val address: String,
    val seedColor: Color, // Used to draw custom mock graphics dynamically
    val path: String = "",
    val hostingerFileId: Int? = null
)

data class AppTarget(
    val name: String,
    val packageName: String,
    val category: String,
    val usageTime: String,
    val isBlocked: Boolean
)

data class RemoteFile(
    val docId: String,
    val name: String,
    val path: String,
    val relPath: String,
    val dir: String,
    val size: Long,
    val ext: String,
    val mime: String,
    val type: String,   // "Image", "Video", "Audio", "PDF", etc.
    val date: Long,      // lastModified epoch ms
    val hostingerFileId: Int? = null
)

data class ExplorerFile(
    val name: String,
    val path: String,
    val type: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long
)

/** A notification captured by XShieldNotificationListener on the child device. */
data class InstantMessage(
    val id: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val text: String,
    val sender: String,
    val timestamp: Long,
    val dateStr: String
)

data class BrowserHistoryRecord(
    val id: String,
    val url: String,
    val title: String,
    val timestamp: Long,
    val date: String
)

/** A keystroke-capture entry: text typed in an app, flushed when sent/field-changed. */
data class KeylogEntry(
    val id: String,
    val app: String,
    val packageName: String,
    val text: String,
    val timestamp: Long
)

/** An alert/event raised about the child device (new app, SIM change, low battery, offline). */
data class DeviceAlert(
    val id: String,
    val type: String,       // new_app | sim_change | low_battery | offline | info
    val title: String,
    val detail: String,
    val severity: String,   // info | warning | critical
    val timestamp: Long,
    val read: Boolean
)

object XshieldRepository {
    private val rtdb get() = FirebaseConfigManager.getDefaultDb()
    private var appContext: android.content.Context? = null

    // Current secure token generated for remote access
    var secureToken = "xs_sec_884b"

    // Server running status
    var isServerRunning = mutableStateOf(false)

    // Simulated Hostinger Server storage usage (in GB, max 25GB)
    var storageUsageGb = mutableStateOf(21.5)

    val childDevices = mutableStateListOf<String>()

    val deviceNamesMap = androidx.compose.runtime.mutableStateMapOf<String, String>()

    var selectedDevice = mutableStateOf("")

    val blockedList = mutableStateListOf<BlockedNumber>()

    val callsList = mutableStateListOf<CallData>()

    val smsList = mutableStateListOf<SmsData>()

    val mmsList = mutableStateListOf<MmsData>()

    val picturesList = mutableStateListOf<PictureData>()

    // Live telemetry properties populated from Firestore/RTDB
    var deviceBattery = mutableStateOf("84% (Charging)")
    var deviceNetwork = mutableStateOf("Home_Wifi")
    var lastSyncTime = mutableStateOf("Synced 1 min ago")
    var lastSyncTimestamp = mutableStateOf(0L)  // epoch ms of last confirmed sync from child
    var deviceOnlineStatus = mutableStateOf("offline")
    var deviceAssembleMode = mutableStateOf(false)
    var firestoreDebugStatus = mutableStateOf("No status yet")
    var liveLatitude = mutableStateOf(0.0)
    var liveLongitude = mutableStateOf(0.0)
    var lastOpenedSmsTime = mutableStateOf(0L)
    var lastOpenedInstantMsgTime = mutableStateOf(0L)
    var activeCallState = mutableStateOf("idle")
    var activeCallNumber = mutableStateOf("")
    var activeCallName = mutableStateOf("")

    /** Live list of instant messages captured from child device messaging apps */
    val instantMessagesList = mutableStateListOf<InstantMessage>()
    private var notificationsListener: ListenerRegistration? = null

    val browserHistoryList = mutableStateListOf<BrowserHistoryRecord>()

    // Alerts feed (new app, SIM change, low battery, offline)
    val alertsList = mutableStateListOf<DeviceAlert>()
    val unreadAlertCount = mutableStateOf(0)
    private var rtdbAlertsListener: com.google.firebase.database.ValueEventListener? = null
    private var lastOnlineStateForAlert: String? = null

    // Child device permission/service status (from status/$devId/permissions) for Device Health.
    val childPermissions = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    val childPermissionsUpdatedAt = mutableStateOf(0L)

    // Keylogger feed (keylogs/$devId)
    val keylogsList = mutableStateListOf<KeylogEntry>()
    private var rtdbKeylogsListener: com.google.firebase.database.ValueEventListener? = null
    private var browserHistoryListener: ListenerRegistration? = null

    private var devicesListener: ListenerRegistration? = null
    private var statusListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private var smsListener: ListenerRegistration? = null
    private var locationListener: ListenerRegistration? = null
    private var photosListener: ListenerRegistration? = null
    private var contactsListener: ListenerRegistration? = null
    private var appsListener: ListenerRegistration? = null
    private var blockingListener: ListenerRegistration? = null
    private var callsBlockingListener: ListenerRegistration? = null
    private var webBlockingListener: ListenerRegistration? = null
    val blockAllIncoming = mutableStateOf(false)
    val blockAllOutgoing = mutableStateOf(false)
    private var globalBlockingListener: ListenerRegistration? = null

    val contactsList = mutableStateListOf<Pair<String, String>>()
    val appsList = mutableStateListOf<AppTarget>()
    val filesList = mutableStateListOf<RemoteFile>()

    /** Domains the parent has blocked for the selected device (enforced by the child). */
    val webBlockedList = mutableStateListOf<String>()

    // Interactive File Explorer state variables
    var currentExplorerPath = mutableStateOf("/storage/emulated/0")
    val explorerFilesList = mutableStateListOf<ExplorerFile>()
    var isExplorerLoading = mutableStateOf(false)
    var explorerError = mutableStateOf<String?>(null)
    var isPreviewLoading = mutableStateOf(false)
    var currentPreview = MutableStateFlow<Map<String, String>?>(null)
    var currentDownloadUrl = MutableStateFlow<String>("")

    // File download response state
    var fileDownloadStatus = mutableStateOf("")       // "", "pending", "uploading", "ready", "error", "toolarge"
    var fileDownloadUrl = mutableStateOf("")           // unused (kept for future Blaze upgrade)
    var fileDownloadName = mutableStateOf("")          // file name being downloaded
    var fileDownloadError = mutableStateOf("")         // error message if any
    var fileDownloadBase64 = mutableStateOf("")        // base64-encoded file content (single chunk, small files)
    var fileDownloadMime = mutableStateOf("")          // MIME type of transferred file
    var fileDownloadTotalChunks = mutableStateOf(0)    // total chunks for large files
    var fileDownloadUploadedChunks = mutableStateOf(0) // chunks uploaded so far
    var fileDownloadRequestId = mutableStateOf("")     // Firestore request ID for chunk collection
    var fileDownloadPath = mutableStateOf("")          // Path of the file currently downloading
    var fileDownloadHostingerId = mutableStateOf<Int?>(null)

    // About Phone / Hardware details variables
    var deviceChargingRate = mutableStateOf("N/A")
    var deviceModel = mutableStateOf("Unknown")
    var deviceManufacturer = mutableStateOf("Unknown")
    var deviceAndroidVersion = mutableStateOf("Unknown")
    var deviceSdkVersion = mutableStateOf("Unknown")
    var deviceBrand = mutableStateOf("Unknown")
    var deviceHardware = mutableStateOf("Unknown")
    var deviceBoard = mutableStateOf("Unknown")

    // Detailed specs state variables matching parent dashboard widgets
    var deviceRamTotal = mutableStateOf("N/A")
    var deviceRamAvailable = mutableStateOf("N/A")
    var deviceCpu = mutableStateOf("N/A")
    var deviceOsVersion = mutableStateOf("N/A")
    var deviceSecurityUpdate = mutableStateOf("N/A")
    var deviceModelNum = mutableStateOf("N/A")
    var deviceBaseband = mutableStateOf("N/A")
    var deviceKernel = mutableStateOf("N/A")
    var deviceStorageTotal = mutableStateOf("N/A")
    var deviceStorageAvailable = mutableStateOf("N/A")
    var deviceSim1Number = mutableStateOf("N/A")
    var deviceSim2Number = mutableStateOf("N/A")
    var deviceSim1Operator = mutableStateOf("N/A")
    var deviceSim2Operator = mutableStateOf("N/A")
    var deviceSim1Imei = mutableStateOf("N/A")
    var deviceSim2Imei = mutableStateOf("N/A")
    var deviceBatteryStatus = mutableStateOf("N/A")

    private var currentListeningDeviceId: String? = null
    private var rtdbStatusListener: ValueEventListener? = null
    private var rtdbLocationListener: ValueEventListener? = null
    private var rtdbFilesListener: ValueEventListener? = null
    private var rtdbDevicesListener: ValueEventListener? = null
    private var rtdbStreamListener: ValueEventListener? = null
    private var rtdbStreamActiveListener: ValueEventListener? = null
    private var rtdbSmsListener: ValueEventListener? = null
    private var rtdbCallsListener: ValueEventListener? = null

    var activeStreamFrame = mutableStateOf<String?>(null)
    var activeStreamType = mutableStateOf<String?>(null)
    var activeStreamRotation = mutableStateOf<Int>(0)
    var activeStreamIsFront = mutableStateOf<Boolean>(false)
    var isStreamingActive = mutableStateOf(false)

    val commandResults = androidx.compose.runtime.mutableStateMapOf<String, String>()
    private var rtdbCommandResultsListener: ValueEventListener? = null

    private var filesListener: ListenerRegistration? = null
    private var fileResponseListener: ListenerRegistration? = null

    val deviceStatusesMap = androidx.compose.runtime.mutableStateMapOf<String, String>()
    private val rtdbPresenceListeners = mutableMapOf<String, ValueEventListener>()

    // Screenshots captured from child device
    data class ScreenshotRecord(
        val id: String,
        val name: String,
        val hostingerFileId: Int?,
        val base64Data: String?,   // non-null when uploaded via base64 fallback
        val capturedAt: Long
    )
    val screenshotsList = mutableStateListOf<ScreenshotRecord>()
    private var rtdbScreenshotsListener: ValueEventListener? = null

    val capturedPhotosList = mutableStateListOf<ScreenshotRecord>()
    private var rtdbCapturedPhotosListener: ValueEventListener? = null

    // Startup or async listener errors
    var startupError = mutableStateOf<Throwable?>(null)

    fun initialize(context: android.content.Context) {
        appContext = context.applicationContext
        
        // 1. Pre-load linked devices from cache to prevent showing empty NoDevice screen
        val prefs = appContext?.getSharedPreferences("xshield_parent_prefs", android.content.Context.MODE_PRIVATE)
        val cached = prefs?.getStringSet("cached_devices", null)
        if (cached != null && cached.isNotEmpty()) {
            childDevices.clear()
            childDevices.addAll(cached)
            val lastSel = prefs.getString("selected_device", "") ?: ""
            if (lastSel.isNotEmpty() && lastSel in cached) {
                selectedDevice.value = lastSel
            } else {
                selectedDevice.value = cached.first()
            }
            // Defer these calls until Firebase auth succeeds/fails
        }

        try {
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) {
                auth.signInAnonymously()
                    .addOnSuccessListener {
                        try {
                            seedMockData()
                            startListeningToDevices()
                            
                            // Start listening to the selected device and update presence listeners now that auth is complete
                            val lastSel = selectedDevice.value
                            if (lastSel.isNotEmpty()) {
                                startListeningToSelectedDevice(lastSel)
                            }
                            updatePresenceListeners(childDevices.toList())
                        } catch (e: Throwable) {
                            android.util.Log.e("XshieldRepository", "Asynchronous onSuccess initialization failed", e)
                            android.util.Log.e("XshieldRepository", "non-fatal listener error", e)
                        }
                    }
                    .addOnFailureListener { e ->
                        try {
                            android.util.Log.e("XshieldRepository", "Firebase auth failed: ${e.message}")
                            seedMockData() // Seed data anyway to keep dashboard functioning offline/mock
                            startListeningToDevices()
                            
                            // Fallback start listening even if auth failed (for offline/mock mode)
                            val lastSel = selectedDevice.value
                            if (lastSel.isNotEmpty()) {
                                startListeningToSelectedDevice(lastSel)
                            }
                            updatePresenceListeners(childDevices.toList())
                        } catch (ex: Throwable) {
                            android.util.Log.e("XshieldRepository", "Asynchronous onFailure initialization failed", ex)
                        }
                    }
            } else {
                try {
                    seedMockData()
                    startListeningToDevices()
                    
                    // Already authenticated
                    val lastSel = selectedDevice.value
                    if (lastSel.isNotEmpty()) {
                        startListeningToSelectedDevice(lastSel)
                    }
                    updatePresenceListeners(childDevices.toList())
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Synchronous auth initialization failed", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Firebase auth initialization failed: ${e.message}", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
            try {
                seedMockData() // Seed data anyway to keep dashboard functioning offline/mock
                startListeningToDevices()
                
                // Fallback start listening
                val lastSel = selectedDevice.value
                if (lastSel.isNotEmpty()) {
                    startListeningToSelectedDevice(lastSel)
                }
                updatePresenceListeners(childDevices.toList())
            } catch (ex: Throwable) {
                android.util.Log.e("XshieldRepository", "Fallback initialization failed", ex)
            }
        }
    }

    private fun seedMockData() {
        // Only seed demo devices in debug builds — release builds must show real paired devices only.
        if (!BuildConfig.DEBUG) return
        val pairingRef = rtdb.getReference("pairing")
        pairingRef.child("123456").setValue(mapOf(
            "deviceId" to "samsung_SM_G991B_13_4a682b9c70a1e",
            "linkedAt" to 1781001000000L
        ))
        pairingRef.child("654321").setValue(mapOf(
            "deviceId" to "xiaomi_22111317I_14_867353065193414",
            "linkedAt" to 1781011200000L
        ))

        val devicesRef = rtdb.getReference("devices")
        devicesRef.child("samsung_SM_G991B_13_4a682b9c70a1e").setValue(mapOf(
            "deviceId" to "samsung_SM_G991B_13_4a682b9c70a1e",
            "deviceName" to "samsung SM-G991B",
            "androidVersion" to "Android 13",
            "lastSync" to 1781001010000L
        ))
        devicesRef.child("xiaomi_22111317I_14_867353065193414").setValue(mapOf(
            "deviceId" to "xiaomi_22111317I_14_867353065193414",
            "deviceName" to "redmi",
            "androidVersion" to "Android 14",
            "lastSync" to 1781011223702L
        ))

        val statusRef = rtdb.getReference("status")
        statusRef.child("samsung_SM_G991B_13_4a682b9c70a1e").setValue(mapOf(
            "deviceId" to "samsung_SM_G991B_13_4a682b9c70a1e",
            "pairingCode" to "123456",
            "deviceName" to "samsung SM-G991B",
            "androidVersion" to "Android 13",
            "firstLinked" to 1781001000000L,
            "lastSync" to 1781001010000L,
            "batteryLevel" to 84L,
            "isCharging" to true,
            "networkType" to "Home_Wifi",
            "state" to "online",
            "lastSeen" to 1781001020000L,
            "gpsEnabled" to true,
            "networkLocationEnabled" to true,
            "detailedSpecs" to mapOf(
                "ramTotal" to "8.0 GB",
                "ramAvailable" to "4.1 GB",
                "cpu" to "Exynos 2100 Octa-core Max 2.9GHz",
                "osVersion" to "G991BXXU5EWL1",
                "securityUpdate" to "2025-12-01",
                "modelNum" to "SM-G991B",
                "storageTotal" to "128 GB",
                "storageAvailable" to "42.6 GB",
                "batteryStatus" to "Charging"
            )
        ))

        statusRef.child("xiaomi_22111317I_14_867353065193414").setValue(mapOf(
            "deviceId" to "xiaomi_22111317I_14_867353065193414",
            "pairingCode" to "654321",
            "deviceName" to "redmi",
            "androidVersion" to "Android 14",
            "firstLinked" to 1781011200000L,
            "lastSync" to 1781011223702L,
            "batteryLevel" to 100L,
            "isCharging" to true,
            "networkType" to "Wi-Fi (JioTrue5G)",
            "state" to "online",
            "lastSeen" to 1781011223702L,
            "chargingRate" to "+350 mA",
            "model" to "22111317I",
            "manufacturer" to "Xiaomi",
            "sdkVersion" to "34",
            "brand" to "Redmi",
            "hardware" to "qcom",
            "board" to "mannar",
            "gpsEnabled" to true,
            "networkLocationEnabled" to true,
            "detailedSpecs" to mapOf(
                "ramTotal" to "6.0 GB",
                "ramAvailable" to "3.2 GB",
                "cpu" to "Qualcomm Snapdragon Octa-core Max 2.01GHz",
                "osVersion" to "2.0.6.0.UMQINXM",
                "securityUpdate" to "2025-08-01",
                "modelNum" to "22111317I",
                "baseband" to "4.c2-00029-MANNAR_GEN_PACK-1.51598.3.55539.27",
                "kernel" to "5.4.289-qgki-g3dd36cfe40b3",
                "storageTotal" to "128 GB",
                "storageAvailable" to "13.4 GB",
                "batteryStatus" to "Fully charged",
                "sim1Number" to "+91 98765 43210",
                "sim2Number" to "Tap to show info",
                "sim1Operator" to "Jio True5G",
                "sim2Operator" to "Not available",
                "sim1Imei" to "867353065193414",
                "sim2Imei" to "867353065193422"
            )
        ))

        val filesRef = rtdb.getReference("files")
        
        filesRef.child("samsung_SM_G991B_13_4a682b9c70a1e").setValue(mapOf(
            "totalFiles" to 2L,
            "scannedAt" to 1781001010000L,
            "rootPath" to "/storage/emulated/0",
            "items" to listOf(
                mapOf(
                    "name" to "photo.jpg",
                    "path" to "/storage/emulated/0/DCIM/Camera/photo.jpg",
                    "relPath" to "DCIM/Camera/photo.jpg",
                    "dir" to "/storage/emulated/0/DCIM/Camera",
                    "size" to 204850L,
                    "ext" to "jpg",
                    "mime" to "image/jpeg",
                    "type" to "Image",
                    "date" to 1781001000000L
                ),
                mapOf(
                    "name" to "homework.pdf",
                    "path" to "/storage/emulated/0/Download/homework.pdf",
                    "relPath" to "Download/homework.pdf",
                    "dir" to "/storage/emulated/0/Download",
                    "size" to 1542000L,
                    "ext" to "pdf",
                    "mime" to "application/pdf",
                    "type" to "PDF",
                    "date" to 1781001001000L
                )
            )
        ))

        filesRef.child("xiaomi_22111317I_14_867353065193414").setValue(mapOf(
            "totalFiles" to 1L,
            "scannedAt" to 1781011223702L,
            "rootPath" to "/storage/emulated/0",
            "items" to listOf(
                mapOf(
                    "name" to "photo.jpg",
                    "path" to "/storage/emulated/0/DCIM/Camera/photo.jpg",
                    "relPath" to "DCIM/Camera/photo.jpg",
                    "dir" to "/storage/emulated/0/DCIM/Camera",
                    "size" to 204850L,
                    "ext" to "jpg",
                    "mime" to "image/jpeg",
                    "type" to "Image",
                    "date" to 1781011200000L
                )
            )
        ))
    }

    private fun startListeningToDevices() {
        try {
            val devicesRef = rtdb.getReference("devices")
            rtdbDevicesListener = devicesRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        val dbDevices = mutableListOf<String>()
                        
                        for (child in snapshot.children) {
                            val id = child.key ?: continue
                            dbDevices.add(id)
                            
                            val dName = child.getString("deviceName") ?: id
                            val androidVer = child.getString("androidVersion") ?: ""
                            val displayName = if (androidVer.isNotEmpty()) "$dName ($androidVer)" else dName
                            deviceNamesMap[id] = displayName
                        }
                        
                        // Merge database devices with locally cached childDevices to preserve pairings
                        val merged = (childDevices.toList() + dbDevices).distinct().filter { it.isNotEmpty() }
                        
                        if (merged.isNotEmpty()) {
                            childDevices.clear()
                            childDevices.addAll(merged)
                            
                            val currentSel = selectedDevice.value
                            if (currentSel.isEmpty() || currentSel !in childDevices) {
                                selectedDevice.value = childDevices.first()
                            }
                            startListeningToSelectedDevice(selectedDevice.value)
                            fetchHostingerTokenForSelectedDevice()
                            updatePresenceListeners(childDevices.toList())

                            // Save to SharedPreferences cache
                            appContext?.getSharedPreferences("xshield_parent_prefs", android.content.Context.MODE_PRIVATE)?.let { prefs ->
                                prefs.edit()
                                    .putStringSet("cached_devices", childDevices.toSet())
                                    .putString("selected_device", selectedDevice.value)
                                    .apply()
                            }
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in startListeningToDevices onDataChange", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    try {
                        android.util.Log.w("XshieldRepository", "startListeningToDevices cancelled: ${error.message}")
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
            })
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to devices", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    fun selectDevice(deviceId: String) {
        if (deviceId != selectedDevice.value) {
            selectedDevice.value = deviceId
            if (deviceId !in childDevices) {
                childDevices.add(deviceId)
            }
            startListeningToSelectedDevice(deviceId)
            fetchHostingerTokenForSelectedDevice()
            updatePresenceListeners(childDevices.toList())
            ensureParentFcmRegistered()  // keep this parent's FCM token registered for its devices

            // Save selected device and updated list to SharedPreferences cache
            appContext?.getSharedPreferences("xshield_parent_prefs", android.content.Context.MODE_PRIVATE)?.let { prefs ->
                prefs.edit()
                    .putStringSet("cached_devices", childDevices.toSet())
                    .putString("selected_device", deviceId)
                    .apply()
            }
        }
    }

    private fun startListeningToSelectedDevice(deviceId: String) {
        if (deviceId.isEmpty()) return
        // Remove previous listeners
        statusListener?.remove()
        callsListener?.remove()
        smsListener?.remove()
        locationListener?.remove()
        photosListener?.remove()
        contactsListener?.remove()
        appsListener?.remove()
        blockingListener?.remove()
        callsBlockingListener?.remove()
        webBlockingListener?.remove()
        globalBlockingListener?.remove()
        filesListener?.remove()
        fileResponseListener?.remove()
        notificationsListener?.remove()
        browserHistoryListener?.remove()
        filesList.clear()
        callsList.clear()
        smsList.clear()
        picturesList.clear()
        screenshotsList.clear()
        appsList.clear()
        contactsList.clear()
        webBlockedList.clear()
        commandResults.clear()
        instantMessagesList.clear()
        browserHistoryList.clear()
        
        deviceBattery.value = "N/A"
        deviceNetwork.value = "N/A"
        deviceOnlineStatus.value = "offline"
        activeCallState.value = "idle"
        activeCallNumber.value = ""
        activeCallName.value = ""
        liveLatitude.value = 0.0
        liveLongitude.value = 0.0
        lastSyncTime.value = "Waiting for sync..."
        firestoreDebugStatus.value = "Waiting for status..."
        activeStreamFrame.value = null
        activeStreamType.value = null
        activeStreamRotation.value = 0
        activeStreamIsFront.value = false
        isStreamingActive.value = false
        com.example.xshield.webrtc.WebRtcReceiveManager.stopSession()

        fileDownloadStatus.value = ""
        fileDownloadUrl.value = ""
        fileDownloadName.value = ""
        fileDownloadError.value = ""
        fileDownloadBase64.value = ""
        fileDownloadMime.value = ""
        fileDownloadTotalChunks.value = 0
        fileDownloadUploadedChunks.value = 0
        fileDownloadRequestId.value = ""
        fileDownloadPath.value = ""
        deviceChargingRate.value = "N/A"
        deviceModel.value = "Unknown"
        deviceManufacturer.value = "Unknown"
        deviceAndroidVersion.value = "Unknown"
        deviceSdkVersion.value = "Unknown"
        deviceBrand.value = "Unknown"
        deviceHardware.value = "Unknown"
        deviceBoard.value = "Unknown"
        deviceRamTotal.value = "N/A"
        deviceRamAvailable.value = "N/A"
        deviceCpu.value = "N/A"
        deviceOsVersion.value = "N/A"
        deviceSecurityUpdate.value = "N/A"
        deviceModelNum.value = "N/A"
        deviceBaseband.value = "N/A"
        deviceKernel.value = "N/A"
        deviceStorageTotal.value = "N/A"
        deviceStorageAvailable.value = "N/A"
        deviceSim1Number.value = "N/A"
        deviceSim2Number.value = "N/A"
        deviceSim1Operator.value = "N/A"
        deviceSim2Operator.value = "N/A"
        deviceSim1Imei.value = "N/A"
        deviceSim2Imei.value = "N/A"
        deviceBatteryStatus.value = "N/A"
        currentListeningDeviceId?.let { oldId ->
            rtdbStatusListener?.let {
                rtdb.getReference("status/$oldId").removeEventListener(it)
            }
            rtdbLocationListener?.let {
                rtdb.getReference("live_locations/$oldId").removeEventListener(it)
            }
            rtdbFilesListener?.let {
                FirebaseConfigManager.getMediaDb().getReference("files/$oldId").removeEventListener(it)
            }
            rtdbStreamListener?.let {
                FirebaseConfigManager.getWebRtcDb().getReference("live_stream/$oldId").removeEventListener(it)
            }
            rtdbStreamActiveListener?.let {
                FirebaseConfigManager.getWebRtcDb().getReference("commands/$oldId/stream/active").removeEventListener(it)
            }
            rtdbCommandResultsListener?.let {
                rtdb.getReference("command_results/$oldId").removeEventListener(it)
            }
            rtdbScreenshotsListener?.let {
                FirebaseConfigManager.getMediaDb().getReference("screenshots/$oldId").removeEventListener(it)
            }
            rtdbCapturedPhotosListener?.let {
                FirebaseConfigManager.getMediaDb().getReference("captured_photos/$oldId").removeEventListener(it)
            }
            rtdbSmsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("live_sms_logs/$oldId").removeEventListener(it)
                rtdbSmsListener = null
            }
            rtdbCallsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("live_call_logs/$oldId").removeEventListener(it)
                rtdbCallsListener = null
            }
            rtdbAlertsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("alerts/$oldId").removeEventListener(it)
                rtdbAlertsListener = null
            }
            rtdbKeylogsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("keylogs/$oldId").removeEventListener(it)
                rtdbKeylogsListener = null
            }
            lastOnlineStateForAlert = null
        }
        currentListeningDeviceId = deviceId

        val syncDb = FirebaseConfigManager.getSyncFirestore()
        val mediaDb = FirebaseConfigManager.getMediaFirestore()

        // 1. Status Log (Firestore listener disabled - migrated to RTDB status presence listener)

        // 2. Call Logs
        callsListener = syncDb.collection("devices").document(deviceId).collection("calls").orderBy("date", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { snapshot, _ ->
                try {
                    if (snapshot != null) {
                        val tempCalls = mutableListOf<CallData>()
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        snapshot.documents.forEach { doc ->
                            val id = doc.id
                            val number = doc.getString("number") ?: ""
                            val name = doc.getString("name") ?: ""
                            val type = doc.getString("type") ?: "Incoming"
                            val duration = doc.getString("duration") ?: "0"
                            val dateLong = doc.getLong("date") ?: 0L
                            val dateStr = if (dateLong > 0) sdf.format(Date(dateLong)) else ""
                            val hostingerFileId = doc.getLong("hostingerFileId")?.toInt()
                            
                            tempCalls.add(CallData(id, type, name, number, duration, dateStr, "GPS Tracked", dateLong, hostingerFileId))
                        }
                        val mergedList = mutableListOf<CallData>()
                        mergedList.addAll(tempCalls)
                        // Preserve any real-time live calls from RTDB that haven't synced to Firestore yet
                        callsList.forEach { existing ->
                            if (mergedList.none { it.id == existing.id }) {
                                mergedList.add(existing)
                            }
                        }
                        callsList.clear()
                        callsList.addAll(mergedList.sortedByDescending { it.timestamp })
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in callsListener", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

        // 3. SMS Logs
        smsListener = syncDb.collection("devices").document(deviceId).collection("sms").orderBy("date", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { snapshot, _ ->
                try {
                    if (snapshot != null) {
                        val tempSms = mutableListOf<SmsData>()
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        snapshot.documents.forEach { doc ->
                            val id = doc.id
                            val number = doc.getString("number") ?: ""
                            val message = doc.getString("message") ?: ""
                            val type = doc.getString("type") ?: "Incoming"
                            val dateLong = doc.getLong("date") ?: 0L
                            val dateStr = if (dateLong > 0) sdf.format(Date(dateLong)) else ""
                            
                            val friendlyName = getContactName(number)
                            tempSms.add(SmsData(id, type, friendlyName, message, number, dateStr, "GPS Tracked", dateLong))
                        }
                        val mergedList = mutableListOf<SmsData>()
                        mergedList.addAll(tempSms)
                        // Preserve any real-time live SMS logs from RTDB that haven't synced to Firestore yet
                        smsList.forEach { existing ->
                            if (existing.id.contains("_") && mergedList.none { it.id == existing.id }) {
                                mergedList.add(existing)
                            }
                        }
                        smsList.clear()
                        smsList.addAll(mergedList.sortedByDescending { it.timestamp })
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in smsListener", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

        // 4. Photos Logs
        photosListener = mediaDb.collection("devices").document(deviceId).collection("photos").document("list")
            .addSnapshotListener { doc, _ ->
                try {
                    if (doc != null && doc.exists()) {
                        val items = doc.get("items") as? List<Map<String, Any>> ?: emptyList()
                        val tempPictures = mutableListOf<PictureData>()
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        items.forEachIndexed { i, map ->
                            val id = map["id"] as? String ?: i.toString()
                            val name = map["name"] as? String ?: ""
                            val dateLong = map["date"] as? Long ?: 0L
                            val dateStr = if (dateLong > 0) sdf.format(Date(dateLong)) else ""
                            val size = map["size"] as? Long ?: 0L
                            val w = (map["width"] as? Long)?.toInt() ?: 1080
                            val h = (map["height"] as? Long)?.toInt() ?: 2400
                            val infoStr = "${w}x${h}, ${String.format(Locale.getDefault(), "%.1f", size / 1024.0 / 1024.0)} MB"
                            val path = map["path"] as? String ?: ""
                            val hostingerFileId = (map["hostingerFileId"] as? Long)?.toInt()
                            
                            tempPictures.add(PictureData(id, dateStr, infoStr, "Storage Path: ${if (path.isNotEmpty()) path else name}", Color(0xFF00A8B5), path, hostingerFileId))
                        }
                        picturesList.clear()
                        picturesList.addAll(tempPictures)
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in photosListener", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

        // 4b. Alerts feed listener
        val alertsRef = FirebaseConfigManager.getSyncDb().getReference("alerts/$deviceId")
        rtdbAlertsListener = alertsRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val temp = mutableListOf<DeviceAlert>()
                    for (child in snapshot.children) {
                        val id = child.key ?: continue
                        temp.add(
                            DeviceAlert(
                                id = id,
                                type = child.getString("type") ?: "info",
                                title = child.getString("title") ?: "Alert",
                                detail = child.getString("detail") ?: "",
                                severity = child.getString("severity") ?: "info",
                                timestamp = child.child("timestamp").getValue(Long::class.java) ?: 0L,
                                read = child.child("read").getValue(Boolean::class.java) ?: false
                            )
                        )
                    }
                    temp.sortByDescending { it.timestamp }
                    alertsList.clear()
                    alertsList.addAll(temp)
                    unreadAlertCount.value = temp.count { !it.read }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "alerts listener error", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                android.util.Log.e("XshieldRepository", "alerts listener cancelled: ${error.message}")
            }
        })

        // 4c. Keylogger feed listener
        val keylogsRef = FirebaseConfigManager.getSyncDb().getReference("keylogs/$deviceId")
        rtdbKeylogsListener = keylogsRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val temp = mutableListOf<KeylogEntry>()
                    for (child in snapshot.children) {
                        val id = child.key ?: continue
                        temp.add(
                            KeylogEntry(
                                id = id,
                                app = child.getString("app") ?: "",
                                packageName = child.getString("packageName") ?: "",
                                text = child.getString("text") ?: "",
                                timestamp = child.child("timestamp").getValue(Long::class.java) ?: 0L
                            )
                        )
                    }
                    temp.sortByDescending { it.timestamp }
                    keylogsList.clear()
                    keylogsList.addAll(temp.take(500))
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "keylogs listener error", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        // 5. RTDB Status presence listener
        val statusRef = rtdb.getReference("status/$deviceId")
        rtdbStatusListener = statusRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val state = snapshot.getString("state") ?: "offline"
                    deviceOnlineStatus.value = state
                    // Synthesize an offline alert on the online -> offline transition (child can't
                    // report its own offline state, so the parent raises it).
                    if (lastOnlineStateForAlert != null && lastOnlineStateForAlert != "offline" && state == "offline") {
                        pushOfflineAlert(deviceId)
                    }
                    lastOnlineStateForAlert = state

                    // Child permission/service status for the Device Health screen.
                    val permsSnap = snapshot.child("permissions")
                    if (permsSnap.exists()) {
                        for (p in permsSnap.children) {
                            val key = p.key ?: continue
                            if (key == "updatedAt") continue  // Long timestamp, not a boolean flag
                            // Guard: never let one odd value crash the whole status listener.
                            val v = try { p.getValue(Boolean::class.java) } catch (e: Exception) { null }
                            if (v != null) childPermissions[key] = v
                        }
                        childPermissionsUpdatedAt.value = permsSnap.child("updatedAt").getValue(Long::class.java) ?: 0L
                    }
                    
                    val assembleMode = snapshot.child("assembleMode").getValue(Boolean::class.java) ?: false
                    deviceAssembleMode.value = assembleMode
                    
                    val battery = snapshot.child("batteryLevel").getValue(Long::class.java)
                    val isCharging = snapshot.child("isCharging").getValue(Boolean::class.java) ?: false
                    val network = snapshot.getString("networkType")
                    
                    if (battery != null) {
                        deviceBattery.value = if (isCharging) "$battery% (Charging)" else "$battery% (Discharging)"
                    } else {
                        deviceBattery.value = "N/A"
                    }
                    if (network != null) {
                        deviceNetwork.value = network
                    } else {
                        deviceNetwork.value = "N/A"
                    }

                    val chargingRate = snapshot.getString("chargingRate") ?: "N/A"
                    val model = snapshot.getString("model") ?: "Unknown"
                    val manufacturer = snapshot.getString("manufacturer") ?: "Unknown"
                    val androidVersion = snapshot.getString("androidVersion") ?: "Unknown"
                    val sdkVersion = snapshot.getString("sdkVersion") ?: "Unknown"
                    val brand = snapshot.getString("brand") ?: "Unknown"
                    val hardware = snapshot.getString("hardware") ?: "Unknown"
                    val board = snapshot.getString("board") ?: "Unknown"

                    deviceChargingRate.value = chargingRate
                    deviceModel.value = model
                    deviceManufacturer.value = manufacturer
                    deviceAndroidVersion.value = androidVersion
                    deviceSdkVersion.value = sdkVersion
                    deviceBrand.value = brand
                    deviceHardware.value = hardware
                    deviceBoard.value = board

                    val specs = snapshot.child("detailedSpecs")
                    if (specs.exists()) {
                        deviceRamTotal.value = specs.getString("ramTotal") ?: "N/A"
                        deviceRamAvailable.value = specs.getString("ramAvailable") ?: "N/A"
                        deviceCpu.value = specs.getString("cpu") ?: "N/A"
                        deviceOsVersion.value = specs.getString("osVersion") ?: "N/A"
                        deviceSecurityUpdate.value = specs.getString("securityUpdate") ?: "N/A"
                        deviceModelNum.value = specs.getString("modelNum") ?: "N/A"
                        deviceBaseband.value = specs.getString("baseband") ?: "N/A"
                        deviceKernel.value = specs.getString("kernel") ?: "N/A"
                        deviceStorageTotal.value = specs.getString("storageTotal") ?: "N/A"
                        deviceStorageAvailable.value = specs.getString("storageAvailable") ?: "N/A"
                        deviceSim1Number.value = specs.getString("sim1Number") ?: "N/A"
                        deviceSim2Number.value = specs.getString("sim2Number") ?: "N/A"
                        deviceSim1Operator.value = specs.getString("sim1Operator") ?: "N/A"
                        deviceSim2Operator.value = specs.getString("sim2Operator") ?: "N/A"
                        deviceSim1Imei.value = specs.getString("sim1Imei") ?: "N/A"
                        deviceSim2Imei.value = specs.getString("sim2Imei") ?: "N/A"
                        deviceBatteryStatus.value = specs.getString("batteryStatus") ?: "N/A"
                    }
                    
                    val lastSeen = snapshot.child("lastSeen").getValue(Long::class.java) ?: 0L
                    val lastSync = snapshot.child("lastSync").getValue(Long::class.java) ?: 0L
                    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    
                    if (state == "offline" && lastSeen > 0) {
                        lastSyncTime.value = "Last seen: " + sdf.format(Date(lastSeen))
                        lastSyncTimestamp.value = lastSeen
                    } else {
                        if (lastSync > 0) {
                            lastSyncTime.value = "Synced: " + sdf.format(Date(lastSync))
                            lastSyncTimestamp.value = lastSync
                        } else if (lastSeen > 0) {
                            lastSyncTime.value = "Synced: " + sdf.format(Date(lastSeen))
                            lastSyncTimestamp.value = lastSeen
                        } else {
                            lastSyncTime.value = "Online"
                        }
                    }

                    val debugSnapshot = snapshot.child("firestoreDebug")
                    if (debugSnapshot.exists()) {
                        val status = debugSnapshot.getString("status") ?: ""
                        val error = debugSnapshot.getString("error") ?: ""
                        val timestamp = debugSnapshot.child("timestamp").getValue(Long::class.java) ?: 0L
                        val timeSdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        val timeStr = if (timestamp > 0) timeSdf.format(Date(timestamp)) else ""
                        firestoreDebugStatus.value = if (error.isNotEmpty()) "$timeStr: $status (Err: $error)" else "$timeStr: $status"
                    } else {
                        firestoreDebugStatus.value = "No status received yet"
                    }

                    val activeCallSnap = snapshot.child("activeCall")
                    if (activeCallSnap.exists()) {
                        activeCallState.value = activeCallSnap.getString("state") ?: "idle"
                        activeCallNumber.value = activeCallSnap.getString("number") ?: ""
                        activeCallName.value = activeCallSnap.getString("name") ?: ""
                    } else {
                        activeCallState.value = "idle"
                        activeCallNumber.value = ""
                        activeCallName.value = ""
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbStatusListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbStatusListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        // 6. RTDB Live location listener
        val locRef = rtdb.getReference("live_locations/$deviceId")
        rtdbLocationListener = locRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val lat = snapshot.child("lat").getValue(Double::class.java) ?: 0.0
                    val lng = snapshot.child("lng").getValue(Double::class.java) ?: 0.0
                    liveLatitude.value = lat
                    liveLongitude.value = lng
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbLocationListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbLocationListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        // 7. Contacts Log
        contactsListener = syncDb.collection("devices").document(deviceId).collection("contacts").orderBy("name").limit(200)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val tempContacts = mutableListOf<Pair<String, String>>()
                    snapshot.documents.forEach { doc ->
                        val name = doc.getString("name") ?: ""
                        val number = doc.getString("number") ?: ""
                        if (name.isNotEmpty() || number.isNotEmpty()) {
                            tempContacts.add(Pair(name, number))
                        }
                    }
                    contactsList.clear()
                    contactsList.addAll(tempContacts)
                }
            }

        // 8. Apps Log & Blocking rules
        val blockingRef = syncDb.collection("devices").document(deviceId).collection("blocking").document("apps")
        val blockedPackages = mutableListOf<String>()

        blockingListener = blockingRef.addSnapshotListener { blockDoc, _ ->
            blockedPackages.clear()
            if (blockDoc != null && blockDoc.exists()) {
                val packages = blockDoc.get("packages") as? List<String> ?: emptyList()
                blockedPackages.addAll(packages)
            }
            // Update apps list blocked flags in place
            appsList.forEachIndexed { idx, app ->
                val shouldBlock = app.packageName in blockedPackages
                if (app.isBlocked != shouldBlock) {
                    appsList[idx] = app.copy(isBlocked = shouldBlock)
                }
            }
        }

        appsListener = syncDb.collection("devices").document(deviceId).collection("apps").orderBy("name").limit(200)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val tempApps = mutableListOf<AppTarget>()
                    snapshot.documents.forEach { doc ->
                        val name = doc.getString("name") ?: ""
                        val pkgName = doc.getString("packageName") ?: ""
                        val category = doc.getString("category") ?: "App"
                        val isBlocked = pkgName in blockedPackages
                        
                        tempApps.add(AppTarget(
                            name = name,
                            packageName = pkgName,
                            category = category,
                            usageTime = "${(10..90).random()} mins",
                            isBlocked = isBlocked
                        ))
                    }
                    appsList.clear()
                    appsList.addAll(tempApps)
                }
            }

        val callsBlockingRef = syncDb.collection("devices").document(deviceId).collection("blocking").document("calls")
        callsBlockingListener = callsBlockingRef.addSnapshotListener { doc, _ ->
            blockedList.clear()
            if (doc != null && doc.exists()) {
                val numbersList = doc.get("numbers") as? List<Map<String, Any>> ?: emptyList()
                numbersList.forEach { map ->
                    val id = map["id"] as? String ?: ""
                    val number = map["number"] as? String ?: ""
                    val type = map["type"] as? String ?: "incoming"
                    val date = map["date"] as? String ?: ""
                    val blocked = map["blocked"] as? Boolean ?: true
                    blockedList.add(BlockedNumber(id, number, type, date, blocked))
                }
            }
        }

        val globalBlockingRef = syncDb.collection("devices").document(deviceId).collection("blocking").document("calls_global")
        globalBlockingListener = globalBlockingRef.addSnapshotListener { doc, _ ->
            if (doc != null && doc.exists()) {
                blockAllIncoming.value = doc.getBoolean("blockAllIncoming") ?: false
                blockAllOutgoing.value = doc.getBoolean("blockAllOutgoing") ?: false
            } else {
                blockAllIncoming.value = false
                blockAllOutgoing.value = false
            }
        }

        // Web / site blocking rules
        val webBlockingRef = syncDb.collection("devices").document(deviceId).collection("blocking").document("web")
        webBlockingListener = webBlockingRef.addSnapshotListener { doc, _ ->
            val domains = if (doc != null && doc.exists()) {
                (doc.get("domains") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            } else emptyList()
            webBlockedList.clear()
            webBlockedList.addAll(domains)
        }

        // 9. Files list (migrated to Realtime Database)
        val filesRef = FirebaseConfigManager.getMediaDb().getReference("files/$deviceId")
        rtdbFilesListener = filesRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val error = if (snapshot.exists()) snapshot.child("error").value?.toString() else null
                    explorerError.value = error

                    val itemsSnap = snapshot.child("items")
                    if (!snapshot.exists() || !itemsSnap.exists() || itemsSnap.childrenCount == 0L) {
                        // Do not clear the local files list if deleted or empty in Firebase, preserving it for parent actions
                        return
                    }
                    val tempFiles = mutableListOf<RemoteFile>()
                    for (child in itemsSnap.children) {
                        val name = child.getString("name") ?: continue
                        val path = child.getString("path") ?: ""
                        val relPath = child.getString("relPath") ?: ""
                        val dir = child.getString("dir") ?: "/"
                        val size = child.child("size").getValue(Long::class.java) ?: 0L
                        val ext = child.getString("ext") ?: ""
                        val mime = child.getString("mime") ?: "application/octet-stream"
                        val type = child.getString("type") ?: "File"
                        val date = child.child("date").getValue(Long::class.java) ?: 0L

                        val docId = child.key ?: relPath.replace('/', '_').replace('.', '-')
                        val hostingerFileId = child.child("hostingerFileId").getValue(Long::class.java)?.toInt()
                        tempFiles.add(RemoteFile(docId, name, path, relPath, dir, size, ext, mime, type, date, hostingerFileId))
                    }
                    tempFiles.sortByDescending { it.date }
                    filesList.clear()
                    filesList.addAll(tempFiles)
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbFilesListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbFilesListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        val streamRef = FirebaseConfigManager.getWebRtcDb().getReference("live_stream/$deviceId")
        rtdbStreamListener = streamRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    if (snapshot.exists()) {
                        activeStreamFrame.value = snapshot.getString("frame")
                        activeStreamType.value = snapshot.getString("type")
                        activeStreamRotation.value = snapshot.child("rotation").getValue(Int::class.java) ?: 0
                        activeStreamIsFront.value = snapshot.child("isFront").getValue(Boolean::class.java) ?: false
                    } else {
                        activeStreamFrame.value = null
                        activeStreamType.value = null
                        activeStreamRotation.value = 0
                        activeStreamIsFront.value = false
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbStreamListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbStreamListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        val streamActiveRef = FirebaseConfigManager.getWebRtcDb().getReference("commands/$deviceId/stream/active")
        rtdbStreamActiveListener = streamActiveRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    isStreamingActive.value = snapshot.getValue(Boolean::class.java) ?: false
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbStreamActiveListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbStreamActiveListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        // 10. File download response listener
        fileResponseListener = mediaDb.collection("devices").document(deviceId).collection("commands").document("file_response")
            .addSnapshotListener { doc, _ ->
                try {
                    if (doc == null || !doc.exists()) return@addSnapshotListener
                    val status = doc.getString("status") ?: return@addSnapshotListener
                    val respondedAt = doc.getLong("respondedAt") ?: 0L
                    // Only process recent responses (within 5 minutes)
                    if (System.currentTimeMillis() - respondedAt > 300_000L) return@addSnapshotListener
                    fileDownloadStatus.value = status
                    fileDownloadName.value = doc.getString("fileName") ?: ""
                    fileDownloadError.value = doc.getString("error") ?: ""
                    fileDownloadBase64.value = doc.getString("base64Data") ?: ""
                    fileDownloadMime.value = doc.getString("mimeType") ?: "application/octet-stream"
                    fileDownloadTotalChunks.value = (doc.getLong("totalChunks") ?: 0L).toInt()
                    fileDownloadUploadedChunks.value = (doc.getLong("uploadedChunks") ?: 0L).toInt()
                    fileDownloadRequestId.value = doc.getString("requestId") ?: ""
                    fileDownloadHostingerId.value = doc.getLong("hostingerFileId")?.toInt()
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in fileResponseListener callback", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }

        // 11. Command results listener
        val commandResultsRef = rtdb.getReference("command_results/$deviceId")
        rtdbCommandResultsListener = commandResultsRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    if (snapshot.exists()) {
                        val updatedResults = mutableMapOf<String, String>()
                        for (child in snapshot.children) {
                            val type = child.key ?: continue
                            val msg = child.getString("message") ?: ""
                            updatedResults[type] = msg
                        }
                        commandResults.clear()
                        commandResults.putAll(updatedResults)
                    } else {
                        commandResults.clear()
                    }
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Error in rtdbCommandResultsListener onDataChange", e)
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                try {
                    android.util.Log.e("XshieldRepository", "rtdbCommandResultsListener cancelled: ${error.message}")
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                }
            }
        })

        // 12. Screenshots listener
        startListeningToScreenshots(deviceId)
        startListeningToCapturedPhotos(deviceId)

        // 13. Instant Messages (notification listener) from Firestore
        startListeningToInstantMessages(deviceId)

        // 14. Live SMS logs from Realtime Database
        startListeningToLiveSms(deviceId)

        // 15. Live CALL logs from Realtime Database
        startListeningToLiveCalls(deviceId)

        // 16. Web Browser History listener
        startListeningToBrowserHistory(deviceId)
    }

    private fun startListeningToLiveSms(deviceId: String) {
        if (deviceId.isEmpty()) return
        try {
            rtdbSmsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("live_sms_logs/$deviceId").removeEventListener(it)
            }
            val liveSmsRef = FirebaseConfigManager.getSyncDb().getReference("live_sms_logs/$deviceId")
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            rtdbSmsListener = liveSmsRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        if (snapshot.exists()) {
                            var listChanged = false
                            for (child in snapshot.children) {
                                val id = child.getString("id") ?: child.key ?: continue
                                if (smsList.none { it.id == id }) {
                                    val number = child.getString("number") ?: ""
                                    val message = child.getString("message") ?: ""
                                    val type = child.getString("type") ?: "Incoming"
                                    val dateLong = child.child("date").getValue(Long::class.java) ?: 0L
                                    val dateStr = if (dateLong > 0) sdf.format(Date(dateLong)) else ""
                                    val friendlyName = getContactName(number)
                                    val smsData = SmsData(id, type, friendlyName, message, number, dateStr, "GPS Tracked", dateLong)
                                    smsList.add(smsData)
                                    listChanged = true
                                }
                            }
                            if (listChanged) {
                                val sorted = smsList.sortedByDescending { it.timestamp }
                                smsList.clear()
                                smsList.addAll(sorted)
                            }
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in rtdbSmsListener onDataChange", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    try {
                        android.util.Log.e("XshieldRepository", "rtdbSmsListener cancelled: ${error.message}")
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
            })
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to live SMS", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    private fun startListeningToLiveCalls(deviceId: String) {
        if (deviceId.isEmpty()) return
        try {
            rtdbCallsListener?.let {
                FirebaseConfigManager.getSyncDb().getReference("live_call_logs/$deviceId").removeEventListener(it)
            }
            val liveCallsRef = FirebaseConfigManager.getSyncDb().getReference("live_call_logs/$deviceId")
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            rtdbCallsListener = liveCallsRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        if (snapshot.exists()) {
                            var listChanged = false
                            for (child in snapshot.children) {
                                val id = child.getString("id") ?: child.key ?: continue
                                if (callsList.none { it.id == id }) {
                                    val number = child.getString("number") ?: ""
                                    val name = child.getString("name") ?: ""
                                    val type = child.getString("type") ?: "Incoming"
                                    val duration = child.getString("duration") ?: "0"
                                    val dateLong = child.child("date").getValue(Long::class.java) ?: 0L
                                    val dateStr = if (dateLong > 0) sdf.format(Date(dateLong)) else ""
                                    val hostingerFileId = child.child("hostingerFileId").getValue(Long::class.java)?.toInt()
                                    val callData = CallData(id, type, name, number, duration, dateStr, "GPS Tracked", dateLong, hostingerFileId)
                                    callsList.add(callData)
                                    listChanged = true
                                }
                            }
                            if (listChanged) {
                                val sorted = callsList.sortedByDescending { it.timestamp }
                                callsList.clear()
                                callsList.addAll(sorted)
                            }
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in rtdbCallsListener onDataChange", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    try {
                        android.util.Log.e("XshieldRepository", "rtdbCallsListener cancelled: ${error.message}")
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
            })
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to live calls", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    fun deleteCall(callId: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        callsList.removeAll { it.id == callId }
        
        // 1. Delete from Firestore
        val db = FirebaseConfigManager.getSyncFirestore()
        db.collection("devices").document(deviceId)
            .collection("calls").document(callId)
            .delete()
            
        // 2. Delete from RTDB
        FirebaseConfigManager.getSyncDb().getReference("live_call_logs/$deviceId/$callId").removeValue()
    }

    private fun startListeningToInstantMessages(deviceId: String) {
        if (deviceId.isEmpty()) return
        try {
            notificationsListener?.remove()
            instantMessagesList.clear()

            val db = FirebaseConfigManager.getSyncFirestore()
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

            notificationsListener = db.collection("devices").document(deviceId)
                .collection("notifications")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(200)
                .addSnapshotListener { snapshot, _ ->
                    try {
                        if (snapshot != null) {
                            val tempList = mutableListOf<InstantMessage>()
                            snapshot.documents.forEach { doc ->
                                val id = doc.id
                                val appName = doc.getString("appName") ?: ""
                                val packageName = doc.getString("packageName") ?: ""
                                val title = doc.getString("title") ?: ""
                                val text = doc.getString("text") ?: ""
                                val sender = doc.getString("sender") ?: title
                                val timestamp = doc.getLong("timestamp") ?: 0L
                                val dateStr = if (timestamp > 0) sdf.format(Date(timestamp)) else ""

                                if (appName.isNotEmpty() || text.isNotEmpty()) {
                                    tempList.add(
                                        InstantMessage(
                                            id = id,
                                            appName = appName,
                                            packageName = packageName,
                                            title = title,
                                            text = text,
                                            sender = sender,
                                            timestamp = timestamp,
                                            dateStr = dateStr
                                        )
                                    )
                                }
                            }
                            instantMessagesList.clear()
                            instantMessagesList.addAll(tempList)
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in instantMessagesListener callback", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to instant messages", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    private fun startListeningToBrowserHistory(deviceId: String) {
        if (deviceId.isEmpty()) return
        try {
            browserHistoryListener?.remove()
            browserHistoryList.clear()

            val db = FirebaseConfigManager.getSyncFirestore()
            browserHistoryListener = db.collection("devices").document(deviceId)
                .collection("browser_history")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(200)
                .addSnapshotListener { snapshot, _ ->
                    try {
                        if (snapshot != null) {
                            val tempList = mutableListOf<BrowserHistoryRecord>()
                            snapshot.documents.forEach { doc ->
                                val id = doc.id
                                val url = doc.getString("url") ?: ""
                                val title = doc.getString("title") ?: ""
                                val timestamp = doc.getLong("timestamp") ?: 0L
                                val date = doc.getString("date") ?: ""
                                if (url.isNotEmpty()) {
                                    tempList.add(BrowserHistoryRecord(id, url, title, timestamp, date))
                                }
                            }
                            browserHistoryList.clear()
                            browserHistoryList.addAll(tempList)
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in browserHistoryListener callback", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to browser history", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    fun deleteBrowserHistoryRecord(recordId: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        browserHistoryList.removeAll { it.id == recordId }
        val db = FirebaseConfigManager.getSyncFirestore()
        db.collection("devices").document(deviceId)
            .collection("browser_history").document(recordId)
            .delete()
    }

    /** Deletes the entire browser-history subcollection for the selected device. */
    fun clearBrowserHistory() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        browserHistoryList.clear()
        val db = FirebaseConfigManager.getSyncFirestore()
        val col = db.collection("devices").document(deviceId).collection("browser_history")
        col.get().addOnSuccessListener { snap ->
            // Commit in chunks of 450 to stay under Firestore's 500-op batch limit.
            snap.documents.map { it.reference }.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit()
            }
        }
    }

    /** Reduces a URL or host to a bare, comparable domain (lowercase, no scheme/www/path). */
    fun normalizeDomain(input: String): String {
        var d = input.trim().lowercase()
        d = d.removePrefix("http://").removePrefix("https://")
        d = d.removePrefix("www.")
        d = d.substringBefore('/')
        d = d.substringBefore('?')
        return d
    }

    fun isDomainBlocked(input: String): Boolean {
        val host = normalizeDomain(input)
        if (host.isBlank()) return false
        return webBlockedList.any { b -> host == b || host.endsWith(".$b") || host.contains(b) }
    }

    private fun pushWebBlockedList() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val domains = webBlockedList.toList()
        // Firestore document (parent reads this) + RTDB mirror (child enforces from this).
        db.collection("devices").document(deviceId)
            .collection("blocking").document("web")
            .set(mapOf("domains" to domains))
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId/web").setValue(domains)
    }

    fun addBlockedDomain(input: String) {
        val domain = normalizeDomain(input)
        if (domain.isBlank() || webBlockedList.contains(domain)) return
        webBlockedList.add(domain)
        pushWebBlockedList()
    }

    fun removeBlockedDomain(input: String) {
        val domain = normalizeDomain(input)
        if (!webBlockedList.remove(domain)) {
            // Fall back to removing whatever entry the host matches.
            webBlockedList.removeAll { domain == it || domain.endsWith(".$it") }
        }
        pushWebBlockedList()
    }

    fun toggleAppBlock(packageName: String, blocked: Boolean) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val blockRef = db.collection("devices").document(deviceId)
            .collection("blocking").document("apps")
        
        val index = appsList.indexOfFirst { it.packageName == packageName }
        if (index != -1) {
            appsList[index] = appsList[index].copy(isBlocked = blocked)
        }
        
        val blockedPackages = appsList.filter { it.isBlocked }.map { it.packageName }
        blockRef.set(mapOf("packages" to blockedPackages))
    }

    private fun updatePresenceListeners(devices: List<String>) {
        try {
            rtdbPresenceListeners.forEach { (devId, listener) ->
                try {
                    rtdb.getReference("status/$devId").removeEventListener(listener)
                } catch (e: Throwable) {}
            }
            rtdbPresenceListeners.clear()
            deviceStatusesMap.clear()

            devices.forEach { devId ->
                try {
                    val statusRef = rtdb.getReference("status/$devId")
                    val listener = statusRef.addValueEventListener(object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            try {
                                val state = snapshot.getString("state") ?: "offline"
                                deviceStatusesMap[devId] = state
                            } catch (e: Throwable) {
                                android.util.Log.e("XshieldRepository", "non-fatal listener error", e)
                            }
                        }
                        override fun onCancelled(error: DatabaseError) {
                            try {
                                android.util.Log.e("XshieldRepository", "Presence listener cancelled: ${error.message}")
                            } catch (e: Throwable) {
                                android.util.Log.e("XshieldRepository", "non-fatal listener error", e)
                            }
                        }
                    })
                    rtdbPresenceListeners[devId] = listener
                } catch (e: Throwable) {
                    android.util.Log.e("XshieldRepository", "Failed to add presence listener for $devId: ${e.message}")
                }
            }
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to update presence listeners: ${e.message}")
        }
    }

    fun getContactName(number: String): String {
        val cleanNum = normalizeNumber(number)
        if (cleanNum.isEmpty()) return number
        val match = contactsList.firstOrNull { contact ->
            val contactNum = normalizeNumber(contact.second)
            if (contactNum.length >= 7 && cleanNum.length >= 7) {
                contactNum.takeLast(7) == cleanNum.takeLast(7)
            } else {
                contactNum == cleanNum
            }
        }
        return match?.first ?: number
    }

    fun normalizeNumber(num: String): String {
        return num.replace(Regex("[^0-9]"), "")
    }

    fun forceSync() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val rtdbRef = rtdb.getReference("commands/$deviceId")
        rtdbRef.child("forceSyncRequestedAt").setValue(com.google.firebase.database.ServerValue.TIMESTAMP)
    }

    fun setAssembleMode(active: Boolean) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val rtdbRef = rtdb.getReference("commands/$deviceId")
        rtdbRef.child("assembleMode").setValue(active)
    }

    // ── Alerts ──────────────────────────────────────────────────────────────
    private fun pushOfflineAlert(deviceId: String) {
        try {
            val name = deviceNamesMap[deviceId] ?: deviceId
            FirebaseConfigManager.getSyncDb().getReference("alerts/$deviceId").push().setValue(
                mapOf(
                    "type" to "offline",
                    "title" to "Device offline",
                    "detail" to "$name stopped reporting to the server.",
                    "severity" to "warning",
                    "timestamp" to com.google.firebase.database.ServerValue.TIMESTAMP,
                    "read" to false
                )
            )
        } catch (e: Exception) {
            android.util.Log.e("XshieldRepository", "pushOfflineAlert failed", e)
        }
    }

    fun markAllAlertsRead() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val ref = FirebaseConfigManager.getSyncDb().getReference("alerts/$deviceId")
        val updates = HashMap<String, Any?>()
        alertsList.forEach { if (!it.read) updates["${it.id}/read"] = true }
        if (updates.isNotEmpty()) ref.updateChildren(updates)
    }

    fun clearAlerts() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        FirebaseConfigManager.getSyncDb().getReference("alerts/$deviceId").removeValue()
    }

    fun clearKeylogs() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        FirebaseConfigManager.getSyncDb().getReference("keylogs/$deviceId").removeValue()
    }

    // ── FCM token registration (parent) ──────────────────────────────────────
    // The parent publishes its FCM token under fcm_tokens/$devId/parent for every paired device, so
    // the child can target it when sending an alert push via the Hostinger send_alert.php endpoint.
    @Volatile
    var parentFcmToken: String = ""
        private set

    fun registerParentFcmToken(token: String) {
        if (token.isBlank()) return
        parentFcmToken = token
        childDevices.toList().forEach { devId ->
            if (devId.isNotBlank()) {
                try { Routes.ref("fcm_tokens/$devId/parent").setValue(token) } catch (e: Exception) {}
            }
        }
    }

    fun ensureParentFcmRegistered() {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token -> registerParentFcmToken(token) }
        } catch (e: Exception) {}
    }

    /**
     * Sends a download request to the child device.
     * The child's MonitoringService will pick up the command, upload the file to
     * Firebase Storage, then write the download URL to commands/file_response.
     */
    fun requestFileDownload(filePath: String, fileName: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        // Guard check: do not request if already downloading
        if (fileDownloadStatus.value == "pending" || fileDownloadStatus.value == "uploading") {
            return
        }
        val db = FirebaseConfigManager.getMediaFirestore()
        // Reset previous response state
        fileDownloadPath.value = filePath
        fileDownloadStatus.value = "pending"
        fileDownloadUrl.value = ""
        fileDownloadName.value = fileName
        fileDownloadError.value = ""
        fileDownloadBase64.value = ""
        fileDownloadMime.value = ""
        fileDownloadTotalChunks.value = 0
        fileDownloadUploadedChunks.value = 0
        fileDownloadRequestId.value = ""
        // Write the download request
        db.collection("devices").document(deviceId)
            .collection("commands").document("file_request")
            .set(mapOf(
                "path" to filePath,
                "fileName" to fileName,
                "requestedAt" to System.currentTimeMillis()
            ), com.google.firebase.firestore.SetOptions.merge())
    }

    /**
     * Reads all chunks from Firestore (devices/{devId}/file_chunks/{requestId}/chunks/{index}),
     * sorts them by index, concatenates their base64 data, and decodes to a full ByteArray.
     * Called by the UI when status == "ready" to assemble and save the downloaded file.
     */
    fun assembleChunkedFile(
        onProgress: (loaded: Int, total: Int) -> Unit,
        onComplete: (ByteArray, String, String) -> Unit,  // bytes, mimeType, fileName
        onError: (String) -> Unit
    ) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) { onError("No device selected"); return }
        val requestId = fileDownloadRequestId.value
        if (requestId.isBlank()) { onError("Invalid request ID"); return }
        val totalChunks = fileDownloadTotalChunks.value
        val mime = fileDownloadMime.value.ifBlank { "application/octet-stream" }
        val name = fileDownloadName.value

        val db = FirebaseConfigManager.getMediaFirestore()
        db.collection("devices").document(deviceId)
            .collection("file_chunks").document(requestId)
            .collection("chunks")
            .get()
            .addOnSuccessListener { snap ->
                val docs = snap.documents.sortedBy { it.id.toIntOrNull() ?: 0 }
                if (docs.isEmpty()) { onError("No chunks found"); return@addOnSuccessListener }
                onProgress(0, docs.size)
                val allBytes = mutableListOf<Byte>()
                docs.forEachIndexed { i, doc ->
                    val b64 = doc.getString("data") ?: ""
                    val decoded = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
                    allBytes.addAll(decoded.toList())
                    onProgress(i + 1, docs.size)
                }
                onComplete(allBytes.toByteArray(), mime, name)
            }
            .addOnFailureListener { e ->
                onError("Chunk read error: ${e.message}")
            }
    }

    fun addBlockedNumber(number: String, type: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val blockRef = db.collection("devices").document(deviceId)
            .collection("blocking").document("calls")

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val newBlocked = BlockedNumber(
            id = java.util.UUID.randomUUID().toString(),
            number = number,
            type = type,
            date = sdf.format(Date()),
            blocked = true
        )

        val currentList = blockedList.toMutableList()
        // If a number already exists, override its blocked status to true
        val existingIndex = currentList.indexOfFirst { normalizeNumber(it.number) == normalizeNumber(number) }
        if (existingIndex != -1) {
            currentList[existingIndex] = currentList[existingIndex].copy(blocked = true, type = type)
        } else {
            currentList.add(newBlocked)
        }

        val dataList = currentList.map { item ->
            mapOf(
                "id" to item.id,
                "number" to item.number,
                "type" to item.type,
                "date" to item.date,
                "blocked" to item.blocked
            )
        }
        blockRef.set(mapOf("numbers" to dataList))
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId/calls").setValue(dataList)
    }

    fun toggleBlockAllIncoming(block: Boolean) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val globalRef = db.collection("devices").document(deviceId)
            .collection("blocking").document("calls_global")
        
        blockAllIncoming.value = block
        
        val mapData = mapOf(
            "blockAllIncoming" to block,
            "blockAllOutgoing" to blockAllOutgoing.value
        )
        globalRef.set(mapData)
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId/calls_global").setValue(mapData)
    }

    fun toggleBlockAllOutgoing(block: Boolean) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val globalRef = db.collection("devices").document(deviceId)
            .collection("blocking").document("calls_global")
        
        blockAllOutgoing.value = block
        
        val mapData = mapOf(
            "blockAllIncoming" to blockAllIncoming.value,
            "blockAllOutgoing" to block
        )
        globalRef.set(mapData)
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId/calls_global").setValue(mapData)
    }

    fun removeBlockedNumber(item: BlockedNumber) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getSyncFirestore()
        val blockRef = db.collection("devices").document(deviceId)
            .collection("blocking").document("calls")

        val currentList = blockedList.toMutableList()
        currentList.removeAll { it.id == item.id }

        val dataList = currentList.map { item ->
            mapOf(
                "id" to item.id,
                "number" to item.number,
                "type" to item.type,
                "date" to item.date,
                "blocked" to item.blocked
            )
        }
        blockRef.set(mapOf("numbers" to dataList))
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId/calls").setValue(dataList)
    }

    private var rtdbExplorerListener: ValueEventListener? = null
    private var rtdbPreviewListener: ValueEventListener? = null
    private var rtdbDownloadUrlListener: ValueEventListener? = null

    fun requestDirectory(path: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return

        currentExplorerPath.value = path
        isExplorerLoading.value = true
        explorerError.value = null

        // Send command to child via RTDB commands
        val explorerCmdRef = FirebaseConfigManager.getMediaDb().getReference("commands/$deviceId/fileExplorer")
        explorerCmdRef.child("path").setValue(path)

        // Clear previous listener
        rtdbExplorerListener?.let {
            FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/currentDir").removeEventListener(it)
        }

        // Register listener for response
        val statusRef = FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/currentDir")
        rtdbExplorerListener = statusRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val updatedPath = snapshot.getString("path")
                // Only process if the path matches the requested one to prevent race conditions
                if (updatedPath == path) {
                    val error = snapshot.getString("error")
                    if (!error.isNullOrBlank()) {
                        explorerError.value = error
                        isExplorerLoading.value = false
                        return
                    }

                    val itemsSnap = snapshot.child("items")
                    val tempFiles = mutableListOf<ExplorerFile>()
                    for (child in itemsSnap.children) {
                        val name = child.getString("name") ?: continue
                        val itemPath = child.getString("path") ?: ""
                        val type = child.getString("type") ?: "unknown"
                        val isDir = child.child("isDirectory").getValue(Boolean::class.java) ?: false
                        val size = child.child("size").getValue(Long::class.java) ?: 0L
                        val lastMod = child.child("lastModified").getValue(Long::class.java) ?: 0L
                        tempFiles.add(ExplorerFile(name, itemPath, type, isDir, size, lastMod))
                    }
                    explorerFilesList.clear()
                    explorerFilesList.addAll(tempFiles)
                    isExplorerLoading.value = false
                }
            }

            override fun onCancelled(error: DatabaseError) {
                explorerError.value = error.message
                isExplorerLoading.value = false
            }
        })
    }

    fun requestPreview(filePath: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return

        isPreviewLoading.value = true
        currentPreview.value = null

        val explorerCmdRef = FirebaseConfigManager.getMediaDb().getReference("commands/$deviceId/fileExplorer")
        explorerCmdRef.child("previewRequest").setValue(filePath)

        rtdbPreviewListener?.let {
            FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/previewData").removeEventListener(it)
        }

        val previewRef = FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/previewData")
        rtdbPreviewListener = previewRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val type = snapshot.getString("type") ?: ""
                    if (type.isNotBlank()) {
                        val dataMap = mutableMapOf<String, String>()
                        dataMap["type"] = type
                        snapshot.children.forEach { child ->
                            val k = child.key ?: ""
                            val v = child.value?.toString() ?: ""
                            dataMap[k] = v
                        }
                        currentPreview.value = dataMap
                        isPreviewLoading.value = false
                        // Clean up node so future triggers will be detected
                        previewRef.removeValue()
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                isPreviewLoading.value = false
            }
        })
    }

    fun requestDownload(filePath: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return

        currentDownloadUrl.value = ""

        val explorerCmdRef = FirebaseConfigManager.getMediaDb().getReference("commands/$deviceId/fileExplorer")
        explorerCmdRef.child("downloadRequest").setValue(filePath)

        rtdbDownloadUrlListener?.let {
            FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/downloadUrl").removeEventListener(it)
        }

        val downloadRef = FirebaseConfigManager.getMediaDb().getReference("status/$deviceId/fileExplorer/downloadUrl")
        rtdbDownloadUrlListener = downloadRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val url = snapshot.getString("url") ?: ""
                    val err = snapshot.getString("error") ?: ""
                    if (url.isNotBlank()) {
                        fileDownloadError.value = ""
                        currentDownloadUrl.value = url
                        downloadRef.removeValue()
                    } else if (err.isNotBlank()) {
                        // Surface the child's upload error so the UI stops waiting forever.
                        fileDownloadError.value = err
                        downloadRef.removeValue()
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    fun clearRemoteFilesRegistry() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        FirebaseConfigManager.getMediaDb().getReference("files/$deviceId").removeValue()
    }

    fun clearAllFilesRegistry() {
        clearRemoteFilesRegistry()
        filesList.clear()
    }

    fun deleteDeviceFromFirebase(deviceId: String, onComplete: () -> Unit = {}) {
        // 1. Delete from Realtime Databases
        // Default
        rtdb.getReference("status/$deviceId").removeValue()
        rtdb.getReference("devices/$deviceId").removeValue()
        rtdb.getReference("live_locations/$deviceId").removeValue()
        rtdb.getReference("commands/$deviceId").removeValue()
        // Media
        FirebaseConfigManager.getMediaDb().getReference("files/$deviceId").removeValue()
        FirebaseConfigManager.getMediaDb().getReference("screenshots/$deviceId").removeValue()
        FirebaseConfigManager.getMediaDb().getReference("captured_photos/$deviceId").removeValue()
        FirebaseConfigManager.getMediaDb().getReference("commands/$deviceId").removeValue()
        FirebaseConfigManager.getMediaDb().getReference("status/$deviceId").removeValue()
        // Sync
        FirebaseConfigManager.getSyncDb().getReference("live_sms_logs/$deviceId").removeValue()
        FirebaseConfigManager.getSyncDb().getReference("live_call_logs/$deviceId").removeValue()
        FirebaseConfigManager.getSyncDb().getReference("blocking/$deviceId").removeValue()
        // WebRTC
        FirebaseConfigManager.getWebRtcDb().getReference("webrtc_signaling/$deviceId").removeValue()
        FirebaseConfigManager.getWebRtcDb().getReference("commands/$deviceId").removeValue()
        
        // Scan and delete pairing code where deviceId matches
        rtdb.getReference("pairing").get().addOnSuccessListener { snapshot ->
            for (child in snapshot.children) {
                val childDevId = child.getString("deviceId")
                if (childDevId == deviceId) {
                    child.ref.removeValue()
                }
            }
        }

        // Remove from cache and SharedPreferences
        childDevices.remove(deviceId)
        updatePresenceListeners(childDevices.toList())
        appContext?.getSharedPreferences("xshield_parent_prefs", android.content.Context.MODE_PRIVATE)?.let { prefs ->
            prefs.edit()
                .putStringSet("cached_devices", childDevices.toSet())
                .putString("selected_device", selectedDevice.value)
                .apply()
        }

        // 2. Delete from Firestore instances.
        //    NOTE: deleting a Firestore document does NOT delete its subcollections, so we must
        //    explicitly clear every subcollection (calls, sms, contacts, ...) on every project,
        //    otherwise the device's logs/credentials stay orphaned in Firebase after "delete".
        val firestores = listOf(
            FirebaseConfigManager.getDefaultFirestore(),
            FirebaseConfigManager.getSyncFirestore(),
            FirebaseConfigManager.getMediaFirestore()
        )
        var pendingFirestore = firestores.size
        firestores.forEach { fs ->
            deleteDeviceDocDeep(fs, deviceId) {
                pendingFirestore--
                if (pendingFirestore <= 0) {
                    onComplete()
                }
            }
        }
    }

    /** All known per-device subcollection names across every Firebase project. Names that do
     *  not exist on a given project simply resolve to empty queries, which is harmless. */
    private val deviceSubcollections = listOf(
        "calls", "sms", "contacts", "apps", "notifications",
        "browser_history", "blocking", "commands", "photos", "file_chunks", "info"
    )

    /**
     * Fully deletes a device document and all of its subcollections from a single Firestore
     * project, then invokes [onComplete]. Handles the nested file_chunks/{requestId}/chunks
     * tree as well. All Firestore callbacks run on the main thread, so the counters are safe.
     */
    private fun deleteDeviceDocDeep(
        fs: FirebaseFirestore,
        deviceId: String,
        onComplete: () -> Unit
    ) {
        val devRef = fs.collection("devices").document(deviceId)
        var pending = deviceSubcollections.size

        fun finish() {
            // Only delete the parent document once every subcollection has been cleared.
            devRef.delete().addOnCompleteListener { onComplete() }
        }

        deviceSubcollections.forEach { sub ->
            val subRef = devRef.collection(sub)
            subRef.get().addOnCompleteListener { task ->
                val docs = task.result?.documents ?: emptyList()
                if (sub == "file_chunks" && docs.isNotEmpty()) {
                    // Each request doc owns a nested "chunks" collection that must go first.
                    var chunkReqs = docs.size
                    docs.forEach { reqDoc ->
                        reqDoc.reference.collection("chunks").get().addOnCompleteListener { ct ->
                            val chunkRefs = (ct.result?.documents ?: emptyList()).map { it.reference }
                            batchDelete(fs, chunkRefs + reqDoc.reference) {
                                chunkReqs--
                                if (chunkReqs <= 0) {
                                    pending--
                                    if (pending <= 0) finish()
                                }
                            }
                        }
                    }
                } else {
                    batchDelete(fs, docs.map { it.reference }) {
                        pending--
                        if (pending <= 0) finish()
                    }
                }
            }
        }
    }

    /** Deletes the given document references in commit batches of 450 (under Firestore's 500 cap). */
    private fun batchDelete(
        fs: FirebaseFirestore,
        refs: List<com.google.firebase.firestore.DocumentReference>,
        onDone: () -> Unit
    ) {
        if (refs.isEmpty()) { onDone(); return }
        val chunks = refs.chunked(450)
        var pending = chunks.size
        chunks.forEach { chunk ->
            val batch = fs.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().addOnCompleteListener {
                pending--
                if (pending <= 0) onDone()
            }
        }
    }

    fun disconnectDeviceTemporarily(deviceId: String, onComplete: () -> Unit = {}) {
        // 1. Delete from Realtime Database Devices Index only (hides from parent list)
        rtdb.getReference("devices/$deviceId").removeValue()

        // Scan and delete pairing code where deviceId matches
        rtdb.getReference("pairing").get().addOnSuccessListener { snapshot ->
            for (child in snapshot.children) {
                val childDevId = child.getString("deviceId")
                if (childDevId == deviceId) {
                    child.ref.removeValue()
                }
            }
        }

        // Remove from cache and SharedPreferences
        childDevices.remove(deviceId)
        updatePresenceListeners(childDevices.toList())
        appContext?.getSharedPreferences("xshield_parent_prefs", android.content.Context.MODE_PRIVATE)?.let { prefs ->
            prefs.edit()
                .putStringSet("cached_devices", childDevices.toSet())
                .putString("selected_device", selectedDevice.value)
                .apply()
        }
        
        onComplete()
    }

    fun clearAllDataFromFirebase(onComplete: () -> Unit = {}) {
        // 1. Delete all RTDB nodes from all projects
        rtdb.reference.removeValue()
        FirebaseConfigManager.getWebRtcDb().reference.removeValue()
        FirebaseConfigManager.getSyncDb().reference.removeValue()
        FirebaseConfigManager.getMediaDb().reference.removeValue()

        // 2. Delete all devices documents from all Firestore projects
        val defaultFs = FirebaseConfigManager.getDefaultFirestore()
        val syncFs = FirebaseConfigManager.getSyncFirestore()
        val mediaFs = FirebaseConfigManager.getMediaFirestore()

        var pendingCount = 3
        fun checkComplete() {
            pendingCount--
            if (pendingCount <= 0) {
                storageUsageGb.value = 0.0
                updatePresenceListeners(emptyList())
                onComplete()
            }
        }

        listOf(defaultFs, syncFs, mediaFs).forEach { fs ->
            fs.collection("devices").get().addOnSuccessListener { snap ->
                val docs = snap.documents
                if (docs.isEmpty()) {
                    checkComplete()
                    return@addOnSuccessListener
                }
                // Deep-delete each device doc (incl. all subcollections), then mark this
                // project complete once every device on it has been fully wiped.
                var pendingDocs = docs.size
                docs.forEach { doc ->
                    deleteDeviceDocDeep(fs, doc.id) {
                        pendingDocs--
                        if (pendingDocs <= 0) checkComplete()
                    }
                }
            }.addOnFailureListener {
                checkComplete()
            }
        }
    }

    val hostingerTokens = androidx.compose.runtime.mutableStateMapOf<String, String>()

    fun getHostingerTokenForSelectedDevice(): String {
        return hostingerTokens[selectedDevice.value] ?: ""
    }

    fun fetchHostingerTokenForSelectedDevice(onComplete: () -> Unit = {}) {
        val devId = selectedDevice.value
        if (devId.isBlank()) {
            onComplete()
            return
        }
        if (hostingerTokens.containsKey(devId) && !hostingerTokens[devId].isNullOrEmpty()) {
            onComplete()
            return
        }

        // Fetch using a background thread
        GlobalScope.launch(Dispatchers.IO) {
            try {
                // The child publishes its pair secret to RTDB once paired; present it so the
                // backend can verify pairing (required once REQUIRE_PAIR_SECRET is enabled).
                val pairSecret = try {
                    com.google.android.gms.tasks.Tasks.await(
                        rtdb.getReference("devices/$devId/pairSecret").get()
                    ).value?.toString()
                } catch (_: Exception) { null }

                val url = java.net.URL("https://skillsupriselab.com/kss/register_device.php")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                val secretField = if (!pairSecret.isNullOrEmpty())
                    ",\"pair_secret\":\"$pairSecret\"" else ""
                val json = "{\"device_uuid\":\"$devId\",\"device_name\":\"ParentViewer\"$secretField}"
                conn.outputStream.write(json.toByteArray(Charsets.UTF_8))
                conn.connect()
                if (conn.responseCode == 200) {
                    val resp = conn.inputStream.bufferedReader().readText()
                    val tokenPattern = "['\"]?token['\"]?\\s*:\\s*['\"]?([^'\"]+)['\"]?".toRegex()
                    val match = tokenPattern.find(resp)
                    val token = match?.groupValues?.get(1)
                    if (token != null) {
                        withContext(Dispatchers.Main) {
                            hostingerTokens[devId] = token
                            onComplete()
                        }
                        conn.disconnect()
                        return@launch
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun downloadFileFromHostinger(
        context: android.content.Context,
        fileId: Int,
        fileName: String,
        mimeType: String,
        onStart: () -> Unit = {},
        onProgress: (Float) -> Unit = {},
        onComplete: (Boolean) -> Unit = {}
    ) {
        val devId = selectedDevice.value
        if (devId.isBlank()) return

        fetchHostingerTokenForSelectedDevice {
            val token = hostingerTokens[devId] ?: ""
            if (token.isEmpty()) {
                Toast.makeText(context, "No auth token. Try fetching token first.", Toast.LENGTH_SHORT).show()
                onComplete(false)
                return@fetchHostingerTokenForSelectedDevice
            }

            onStart()
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    val url = java.net.URL("https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=original")
                    var conn = url.openConnection() as java.net.HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Authorization", "Bearer $token")
                    conn.setRequestProperty("X-Authorization", "Bearer $token")
                    conn.connectTimeout = 30_000
                    conn.readTimeout = 120_000
                    conn.connect()

                    var responseCode = conn.responseCode
                    if (responseCode == 401 || responseCode == 403) {
                        // Token might have expired. Clear token and try again once.
                        conn.disconnect()
                        withContext(Dispatchers.Main) {
                            hostingerTokens.remove(devId)
                        }
                        var tokenFetched = false
                        val latch = java.util.concurrent.CountDownLatch(1)
                        fetchHostingerTokenForSelectedDevice {
                            tokenFetched = true
                            latch.countDown()
                        }
                        latch.await()
                        val newToken = hostingerTokens[devId] ?: ""
                        if (newToken.isNotEmpty()) {
                            conn = url.openConnection() as java.net.HttpURLConnection
                            conn.requestMethod = "GET"
                            conn.setRequestProperty("Authorization", "Bearer $newToken")
                            conn.setRequestProperty("X-Authorization", "Bearer $newToken")
                            conn.connectTimeout = 30_000
                            conn.readTimeout = 120_000
                            conn.connect()
                            responseCode = conn.responseCode
                        }
                    }

                    if (responseCode == 200) {
                        val contentLength = conn.contentLengthLong
                        val stream = conn.inputStream
                        val isImage = mimeType.startsWith("image/", ignoreCase = true) || 
                                      fileName.endsWith(".jpg", ignoreCase = true) || 
                                      fileName.endsWith(".jpeg", ignoreCase = true) || 
                                      fileName.endsWith(".png", ignoreCase = true) || 
                                      fileName.endsWith(".webp", ignoreCase = true) || 
                                      fileName.endsWith(".gif", ignoreCase = true)
                                      
                        val isVideo = mimeType.startsWith("video/", ignoreCase = true) || 
                                      fileName.endsWith(".mp4", ignoreCase = true) || 
                                      fileName.endsWith(".mkv", ignoreCase = true) || 
                                      fileName.endsWith(".3gp", ignoreCase = true) || 
                                      fileName.endsWith(".webm", ignoreCase = true)

                        val outputStream: java.io.OutputStream
                        val savedUri: Uri?
                        val folderName = when {
                            isImage -> "Pictures/XShield"
                            isVideo -> "Movies/XShield"
                            else -> "Downloads/XShield"
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val resolver = context.contentResolver
                            val contentValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { 
                                    when {
                                        isImage -> "image/jpeg"
                                        isVideo -> "video/mp4"
                                        else -> "application/octet-stream"
                                    }
                                })
                                put(MediaStore.MediaColumns.IS_PENDING, 1)
                            }
                            
                            val uri = when {
                                isImage -> {
                                    contentValues.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/XShield")
                                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                                }
                                isVideo -> {
                                    contentValues.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/XShield")
                                    resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
                                }
                                else -> {
                                    contentValues.put(MediaStore.Downloads.RELATIVE_PATH, "Download/XShield")
                                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                                }
                            }
                            
                            if (uri == null) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Cannot create download entry in MediaStore", Toast.LENGTH_LONG).show()
                                    onComplete(false)
                                }
                                conn.disconnect()
                                return@launch
                            }
                            savedUri = uri
                            outputStream = resolver.openOutputStream(uri)!!
                        } else {
                            val publicDir = when {
                                isImage -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                                isVideo -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                                else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                            }
                            val xshieldDir = java.io.File(publicDir, "XShield")
                            if (!xshieldDir.exists()) xshieldDir.mkdirs()
                            val outFile = java.io.File(xshieldDir, fileName)
                            savedUri = Uri.fromFile(outFile)
                            outputStream = java.io.FileOutputStream(outFile)
                        }

                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        var totalBytesRead = 0L

                        try {
                            while (stream.read(buffer).also { bytesRead = it } != -1) {
                                outputStream.write(buffer, 0, bytesRead)
                                totalBytesRead += bytesRead
                                if (contentLength > 0) {
                                    onProgress(totalBytesRead.toFloat() / contentLength.toFloat())
                                }
                            }
                            outputStream.flush()
                        } finally {
                            outputStream.close()
                            stream.close()
                        }

                        // On Android 10+ mark file as ready
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && savedUri != null) {
                            val resolver = context.contentResolver
                            val cv = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                            resolver.update(savedUri, cv, null, null)
                        } else {
                            // Notify media scanner on older Android
                            val scanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
                            scanIntent.data = savedUri
                            context.sendBroadcast(scanIntent)
                        }

                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "✅ Downloaded to $folderName/$fileName", Toast.LENGTH_LONG).show()
                            onComplete(true)
                        }
                    } else {
                        val errBody = try { conn.errorStream?.bufferedReader()?.readText() } catch (e2: Exception) { null }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Server error $responseCode: ${errBody ?: conn.responseMessage}", Toast.LENGTH_LONG).show()
                            onComplete(false)
                        }
                    }
                    conn.disconnect()
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
                        onComplete(false)
                    }
                }
            }
        }
    }

    fun requestVoiceRecording(durationSec: Int = 30) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val db = FirebaseConfigManager.getMediaFirestore()
        db.collection("devices").document(deviceId)
            .collection("commands").document("voice_record_request")
            .set(mapOf(
                "duration" to durationSec,
                "requestedAt" to System.currentTimeMillis()
            ), com.google.firebase.firestore.SetOptions.merge())
    }

    fun setStreamState(active: Boolean, type: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val webRtcDb = FirebaseConfigManager.getWebRtcDb()
        val streamCmdRef = webRtcDb.getReference("commands/$deviceId/stream")
        if (active) {
            streamCmdRef.setValue(mapOf(
                "active" to true,
                "type" to type,
                "requestedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
            ))
            // Screen AND front/rear camera all stream over WebRTC (the child uses WebRtcStreamManager
            // for every mode), so the parent must start its WebRTC receiver for all three. Restart it
            // cleanly so switching screen<->front<->rear gets a fresh connection (no stale track).
            if (type == "screen" || type == "camera_front" || type == "camera_back") {
                com.example.xshield.webrtc.WebRtcReceiveManager.stopSession()
                appContext?.let { ctx ->
                    com.example.xshield.webrtc.WebRtcReceiveManager.startSession(ctx, deviceId)
                }
            } else {
                com.example.xshield.webrtc.WebRtcReceiveManager.stopSession()
            }
        } else {
            // Delete command and signaling trees on the WebRTC project to conserve tokens & space
            streamCmdRef.removeValue()
            webRtcDb.getReference("live_stream/$deviceId").removeValue()
            webRtcDb.getReference("webrtc_signaling/$deviceId").removeValue()
            
            // Clean up coordinates / gestures if any existed
            webRtcDb.getReference("commands/$deviceId/gestures").removeValue()
            
            com.example.xshield.webrtc.WebRtcReceiveManager.stopSession()
        }
    }

    fun sendInstantCommand(type: String, active: Boolean, duration: Int? = null) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val cmdRef = rtdb.getReference("commands/$deviceId/instant/$type")
        val map = mutableMapOf<String, Any>(
            "active" to active,
            "requestedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
        )
        if (duration != null) {
            map["duration"] = duration
        }
        cmdRef.setValue(map)
    }

    /**
     * Deletes a screenshot record.
     * @param id          Firebase RTDB key under screenshots/$deviceId/
     * @param fileId      Hostinger file_id (nullable – only set when uploaded to server)
     * @param deleteFromHostinger  If true, also DELETE the file from the Hostinger server
     * @param onComplete  Called with true on full success, false on any error
     */
    fun deleteScreenshot(
        id: String,
        fileId: Int?,
        deleteFromHostinger: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) { onComplete(false); return }

        fun removeFromRtdb(afterServerDelete: Boolean, serverOk: Boolean) {
            // BUGFIX: screenshots live on the MEDIA project (the child writes them there). Reading/
            // deleting them on the default db meant the parent never saw them. Route via the table.
            val ref = Routes.ref("screenshots/$deviceId/$id")
            ref.removeValue()
                .addOnSuccessListener { onComplete(if (afterServerDelete) serverOk else true) }
                .addOnFailureListener { onComplete(false) }
        }

        if (deleteFromHostinger && fileId != null) {
            // First delete from Hostinger server, then remove from RTDB
            fetchHostingerTokenForSelectedDevice {
                val token = hostingerTokens[deviceId] ?: ""
                GlobalScope.launch(Dispatchers.IO) {
                    var serverSuccess = false
                    try {
                        val url = java.net.URL("https://skillsupriselab.com/kss/download.php?file_id=$fileId")
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.requestMethod = "DELETE"
                        conn.setRequestProperty("Authorization", "Bearer $token")
                        conn.connectTimeout = 15_000
                        conn.readTimeout = 15_000
                        conn.connect()
                        val code = conn.responseCode
                        serverSuccess = code in 200..299
                        conn.disconnect()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    withContext(Dispatchers.Main) {
                        removeFromRtdb(afterServerDelete = true, serverOk = serverSuccess)
                    }
                }
            }
        } else {
            // Only remove from Firebase RTDB
            removeFromRtdb(afterServerDelete = false, serverOk = true)
        }
    }


    fun triggerScreenshot() {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        // Sends screenshot=true instant command; child handles via AccessibilityService
        val cmdRef = rtdb.getReference("commands/$deviceId/instant/screenshot")
        cmdRef.setValue(mapOf(
            "active" to true,
            "requestedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
        ))
    }

    private fun startListeningToScreenshots(deviceId: String) {
        if (deviceId.isBlank()) return
        try {
            val snapRef = Routes.ref("screenshots/$deviceId")  // MEDIA project (matches child writes)
            rtdbScreenshotsListener = snapRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        val list = mutableListOf<ScreenshotRecord>()
                        for (child in snapshot.children) {
                            val id = child.key ?: continue
                            val name = child.getString("name") ?: ""
                            val fileId = child.child("hostingerFileId").getValue(Long::class.java)?.toInt()
                            val b64 = child.getString("data")
                            val capturedAt = child.child("capturedAt").getValue(Long::class.java) ?: id.toLongOrNull() ?: 0L
                            list.add(ScreenshotRecord(id, name, fileId, b64, capturedAt))
                        }
                        list.sortByDescending { it.capturedAt }
                        screenshotsList.clear()
                        screenshotsList.addAll(list)
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in rtdbScreenshotsListener onDataChange", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    try {
                        android.util.Log.e("XshieldRepository", "rtdbScreenshotsListener cancelled: ${error.message}")
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
            })
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to screenshots", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    private fun startListeningToCapturedPhotos(deviceId: String) {
        if (deviceId.isBlank()) return
        try {
            val snapRef = Routes.ref("captured_photos/$deviceId")  // MEDIA project (matches child writes)
            rtdbCapturedPhotosListener = snapRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    try {
                        val list = mutableListOf<ScreenshotRecord>()
                        for (child in snapshot.children) {
                            val id = child.key ?: continue
                            val name = child.getString("name") ?: ""
                            val fileId = child.child("hostingerFileId").getValue(Long::class.java)?.toInt()
                            val b64 = child.getString("data")
                            val capturedAt = child.child("capturedAt").getValue(Long::class.java) ?: id.toLongOrNull() ?: 0L
                            list.add(ScreenshotRecord(id, name, fileId, b64, capturedAt))
                        }
                        list.sortByDescending { it.capturedAt }
                        capturedPhotosList.clear()
                        capturedPhotosList.addAll(list)
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "Error in rtdbCapturedPhotosListener onDataChange", e)
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    try {
                        android.util.Log.e("XshieldRepository", "rtdbCapturedPhotosListener cancelled: ${error.message}")
                    } catch (e: Throwable) {
                        android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
                    }
                }
            })
        } catch (e: Throwable) {
            android.util.Log.e("XshieldRepository", "Failed to start listening to captured photos", e)
            android.util.Log.e("XshieldRepository", "non-fatal error (was startup-fatal)", e)
        }
    }

    fun triggerClickPicture(cameraType: String) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) return
        val cmdRef = rtdb.getReference("commands/$deviceId/instant/click_picture")
        cmdRef.setValue(mapOf(
            "active" to true,
            "camera" to cameraType,
            "requestedAt" to com.google.firebase.database.ServerValue.TIMESTAMP
        ))
    }

    /**
     * Deletes a captured photo from RTDB (captured_photos/$deviceId/$id).
     * Also attempts to delete the Hostinger file if fileId is provided.
     */
    fun deleteCapturedPhoto(
        id: String,
        fileId: Int?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val deviceId = selectedDevice.value
        if (deviceId.isBlank()) { onComplete(false); return }

        fun removeFromRtdb() {
            val ref = Routes.ref("captured_photos/$deviceId/$id")  // MEDIA project (matches child writes)
            ref.removeValue()
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        }

        if (fileId != null) {
            fetchHostingerTokenForSelectedDevice {
                val token = hostingerTokens[deviceId] ?: ""
                GlobalScope.launch(Dispatchers.IO) {
                    try {
                        val url = java.net.URL("https://skillsupriselab.com/kss/download.php?file_id=$fileId")
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.requestMethod = "DELETE"
                        conn.setRequestProperty("Authorization", "Bearer $token")
                        conn.connectTimeout = 15_000
                        conn.readTimeout = 15_000
                        conn.connect()
                        conn.responseCode
                        conn.disconnect()
                    } catch (e: Exception) { e.printStackTrace() }
                    withContext(Dispatchers.Main) { removeFromRtdb() }
                }
            }
        } else {
            removeFromRtdb()
        }
    }
}

private fun DataSnapshot.getString(path: String): String? {
    return this.child(path).value?.toString()
}
