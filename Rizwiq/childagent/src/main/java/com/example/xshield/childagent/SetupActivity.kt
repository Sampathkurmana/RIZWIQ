package com.example.xshield.childagent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.content.ComponentName
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.example.xshield.childagent.databinding.ActivitySetupBinding
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import java.util.UUID

class SetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySetupBinding
    private val PERM_REQUEST_CODE = 101
    private val BACKGROUND_PERM_REQUEST_CODE = 102
    private val SCREENING_ROLE_REQUEST_CODE = 103
    private val ALL_FILES_PERM_REQUEST_CODE = 104
    private val OVERLAY_PERM_REQUEST_CODE = 105

    // Permissions to request in the first batch
    private val standardPermissions: Array<String> by lazy {
        buildList {
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.ANSWER_PHONE_CALLS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep screen on during setup
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivitySetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val prefs = getSafeSharedPreferences()
        val isAlreadyActive = prefs.getBoolean("activated", false)

        if (isAlreadyActive) {
            val code = prefs.getString("pairing_code", "------") ?: "------"
            showActiveState(code)
            checkPermissionsAndRolesIfActive()
            startMonitoringService()
        } else {
            binding.divider.visibility = View.GONE
            binding.pairingSection.visibility = View.GONE
            binding.activeBadge.visibility = View.GONE
            binding.syncButton.visibility = View.GONE
        }

        binding.activateButton.setOnClickListener {
            binding.statusText.text = "Requesting permissions…"
            binding.progressBar.visibility = View.VISIBLE
            showPermissionExplanationDialog {
                ActivityCompat.requestPermissions(this, standardPermissions, PERM_REQUEST_CODE)
            }
        }

        // Auto-request missing standard permissions on startup so user doesn't have to click activate manually
        val missingStandard = standardPermissions.filter {
            ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingStandard.isNotEmpty()) {
            showPermissionExplanationDialog {
                ActivityCompat.requestPermissions(this, missingStandard.toTypedArray(), PERM_REQUEST_CODE)
            }
        }
    }

    private fun checkPermissionsAndRolesIfActive() {
        val prefs = getSafeSharedPreferences()
        if (!prefs.getBoolean("activated", false)) return

        val missing = standardPermissions.filter {
            ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        val hasBgLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasCallScreening = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(android.app.role.RoleManager::class.java)
            roleManager != null && roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } else {
            true
        }

        val hasOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.provider.Settings.canDrawOverlays(this)
        } else {
            true
        }

        if (missing.isNotEmpty() || !hasBgLocation || !hasCallScreening || !hasOverlay) {
            // Some permissions or roles are missing
            binding.activateButton.text = "⚠️ FIX PERMISSION ISSUES"
            binding.activateButton.isEnabled = true
            binding.activateButton.backgroundTintList =
                android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#E65100") // Amber/Orange
                )

            val statusBuilder = StringBuilder("Some features are disabled because of missing permissions:\n")
            if (missing.isNotEmpty()) {
                statusBuilder.append("- Standard permissions (e.g. Call Log, SMS, Location, Contacts)\n")
            } else if (!hasBgLocation) {
                statusBuilder.append("- Background location permission (required for background tracking)\n")
            }
            if (!hasCallScreening) {
                statusBuilder.append("- Call Screening role (required to block incoming/outgoing calls)\n")
            }
            if (!hasOverlay) {
                statusBuilder.append("- Display over other apps (required for lock overlay)\n")
            }
            statusBuilder.append("\nTap 'FIX PERMISSION ISSUES' to grant them.")
            binding.statusText.text = statusBuilder.toString()

            binding.activateButton.setOnClickListener {
                if (missing.isNotEmpty()) {
                    ActivityCompat.requestPermissions(this, missing.toTypedArray(), PERM_REQUEST_CODE)
                } else if (!hasBgLocation) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), BACKGROUND_PERM_REQUEST_CODE)
                    }
                } else if (!hasCallScreening) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val roleManager = getSystemService(android.app.role.RoleManager::class.java)
                        if (roleManager != null) {
                            val intent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                            try {
                                startActivityForResult(intent, SCREENING_ROLE_REQUEST_CODE)
                            } catch (e: Exception) {}
                        }
                    }
                } else if (!hasOverlay) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            val overlayIntent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                data = android.net.Uri.parse("package:${packageName}")
                            }
                            startActivityForResult(overlayIntent, OVERLAY_PERM_REQUEST_CODE)
                        } catch (e: Exception) {
                            try {
                                val overlayIntent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                                startActivityForResult(overlayIntent, OVERLAY_PERM_REQUEST_CODE)
                            } catch (ex: Exception) {}
                        }
                    }
                }
            }
        } else {
            // Everything is granted!
            binding.activateButton.text = "✓  PROTECTION IS ACTIVE"
            binding.activateButton.isEnabled = false
            binding.activateButton.backgroundTintList =
                android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#2E7D32") // Green
                )

            val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.os.Environment.isExternalStorageManager()
            } else {
                ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }

            if (!hasAllFilesAccess) {
                binding.statusText.text = "All Files Access is required to sync files. Please click Sync to grant."
            } else {
                binding.statusText.text = "Family Shield is running silently in the background."
            }

            // One-time prompts: battery exemption first, then Device Admin (sequenced so we don't
            // stack two system dialogs at once — the second fires on the next resume).
            if (!maybePromptBatteryExemption()) {
                maybePromptDeviceAdmin()
            }
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun maybePromptBatteryExemption(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) return false
        val prefs = getSafeSharedPreferences()
        if (prefs.getBoolean("battery_prompt_shown", false)) return false
        prefs.edit().putBoolean("battery_prompt_shown", true).apply()
        return try {
            val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = android.net.Uri.parse("package:$packageName")
            }
            startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); true
            } catch (ex: Exception) { false }
        }
    }

    /** Prompts to activate Device Admin so remote screen-lock works reliably via lockNow(). */
    private fun maybePromptDeviceAdmin(): Boolean {
        return try {
            val dpm = getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val admin = android.content.ComponentName(this, AdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) return false
            val prefs = getSafeSharedPreferences()
            if (prefs.getBoolean("admin_prompt_shown", false)) return false
            prefs.edit().putBoolean("admin_prompt_shown", true).apply()
            val intent = Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                putExtra(
                    android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Enable Family Shield device admin to allow remote screen lock."
                )
            }
            startActivity(intent)
            true
        } catch (e: Exception) { false }
    }

    override fun onResume() {
        super.onResume()
        checkPermissionsAndRolesIfActive()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        val prefs = getSafeSharedPreferences()
        val isAlreadyActive = prefs.getBoolean("activated", false)

        if (requestCode == PERM_REQUEST_CODE) {
            val denied = permissions
                .filterIndexed { i, _ -> grantResults[i] != PackageManager.PERMISSION_GRANTED }

            if (denied.isEmpty()) {
                if (isAlreadyActive) {
                    checkPermissionsAndRolesIfActive()
                    startMonitoringService()
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val hasBackground = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (!hasBackground) {
                            Handler(Looper.getMainLooper()).postDelayed({
                                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), BACKGROUND_PERM_REQUEST_CODE)
                            }, 200)
                        } else {
                            requestAllFilesAccessOrCallScreening()
                        }
                    } else {
                        requestAllFilesAccessOrCallScreening()
                    }
                }
            } else {
                binding.progressBar.visibility = View.GONE
                if (!isAlreadyActive) {
                    binding.activateButton.isEnabled = true
                    binding.statusText.text = "Permissions denied. Tap 'ACTIVATE' to retry, or follow the guide."
                }
                showRestrictedSettingsGuideDialog(denied)
            }
        } else if (requestCode == BACKGROUND_PERM_REQUEST_CODE) {
            if (isAlreadyActive) {
                checkPermissionsAndRolesIfActive()
                startMonitoringService()
            } else {
                requestAllFilesAccessOrCallScreening()
            }
        }
    }

    private fun requestAllFilesAccessOrCallScreening() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!android.os.Environment.isExternalStorageManager()) {
                binding.statusText.text = "Please allow 'All Files Access' in settings for full file explorer synchronization."
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = android.net.Uri.parse("package:${packageName}")
                        }
                        startActivityForResult(intent, ALL_FILES_PERM_REQUEST_CODE)
                    } catch (e: Exception) {
                        try {
                            val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                            startActivityForResult(intent, ALL_FILES_PERM_REQUEST_CODE)
                        } catch (ex: Exception) {
                            requestCallScreeningRoleOrActivate()
                        }
                    }
                }, 200)
                return
            }
        }
        requestCallScreeningRoleOrActivate()
    }

    private fun requestCallScreeningRoleOrActivate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(android.app.role.RoleManager::class.java)
            if (roleManager != null && !roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                binding.statusText.text = "Please set Family Shield as Call Screening app to block unwanted calls."
                val intent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                try {
                    startActivityForResult(intent, SCREENING_ROLE_REQUEST_CODE)
                } catch (e: Exception) {
                    requestOverlayPermissionOrActivate()
                }
                return
            }
        }
        requestOverlayPermissionOrActivate()
    }

    private fun requestOverlayPermissionOrActivate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                binding.statusText.text = "Please allow 'Display over other apps' to enable instant screen locking."
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                            data = android.net.Uri.parse("package:${packageName}")
                        }
                        startActivityForResult(intent, OVERLAY_PERM_REQUEST_CODE)
                    } catch (e: Exception) {
                        try {
                            val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            startActivityForResult(intent, OVERLAY_PERM_REQUEST_CODE)
                        } catch (ex: Exception) {
                            activateProtection()
                        }
                    }
                }, 200)
                return
            }
        }
        activateProtection()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val prefs = getSafeSharedPreferences()
        val isAlreadyActive = prefs.getBoolean("activated", false)

        if (isAlreadyActive) {
            checkPermissionsAndRolesIfActive()
            startMonitoringService()
            return
        }

        if (requestCode == SCREENING_ROLE_REQUEST_CODE) {
            requestOverlayPermissionOrActivate()
        } else if (requestCode == ALL_FILES_PERM_REQUEST_CODE) {
            requestCallScreeningRoleOrActivate()
        } else if (requestCode == OVERLAY_PERM_REQUEST_CODE) {
            activateProtection()
        }
    }

    private fun activateProtection() {
        binding.activateButton.isEnabled = false
        binding.progressBar.visibility = View.VISIBLE
        binding.statusText.text = "Connecting to Family Shield network…"

        val prefs = getSafeSharedPreferences()

        val deviceId = prefs.getString("device_id", null) ?: run {
            val hardwareId = android.provider.Settings.Secure.getString(
                contentResolver,
                android.provider.Settings.Secure.ANDROID_ID
            )
            val cleanHardwareId = if (!hardwareId.isNullOrBlank() && hardwareId != "9774d56d682e549c") {
                hardwareId
            } else {
                UUID.randomUUID().toString().replace("-", "").take(16)
            }
            val rawId = "${Build.MANUFACTURER}_${Build.MODEL}_${Build.VERSION.RELEASE}_$cleanHardwareId"
            val id = rawId.replace(Regex("[.\\s$#\\[\\]/]"), "_").trim()
            prefs.edit().putString("device_id", id).apply()
            id
        }

        val pairingCode = prefs.getString("pairing_code", null) ?: run {
            val code = (100000..999999).random().toString()
            prefs.edit().putString("pairing_code", code).apply()
            code
        }

        val timeoutHandler = Handler(Looper.getMainLooper())
        val timeoutRunnable = Runnable {
            if (!isDestroyed && !isFinishing) {
                binding.progressBar.visibility = View.GONE
                binding.activateButton.isEnabled = true
                binding.statusText.text = "Setup timed out!\n" +
                        "1. Verify that Realtime Database is enabled in your Firebase Console.\n" +
                        "2. Make sure your Database Security Rules allow reads/writes.\n" +
                        "3. Check your device internet connection."
            }
        }
        timeoutHandler.postDelayed(timeoutRunnable, 15000L)

        FirebaseConfigManager.initialize(this)
        FirebaseConfigManager.signInAnonymouslyAll {
            runOnUiThread {
                try {
                    val rtdb = FirebaseConfigManager.getDefaultDb()

                    binding.statusText.text = "Registering pairing code…"

                    rtdb.getReference("pairing").child(pairingCode)
                        .setValue(mapOf(
                            "deviceId" to deviceId,
                            "linkedAt" to ServerValue.TIMESTAMP
                        ))
                        .addOnSuccessListener {
                            try {
                                binding.statusText.text = "Registering device details…"

                                rtdb.getReference("devices").child(deviceId)
                                    .setValue(mapOf(
                                        "deviceId" to deviceId,
                                        "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}",
                                        "androidVersion" to "Android ${Build.VERSION.RELEASE}",
                                        "lastSync" to ServerValue.TIMESTAMP
                                    ))
                                    .addOnSuccessListener {
                                        try {
                                            binding.statusText.text = "Activating protection state…"

                                            rtdb.getReference("status").child(deviceId)
                                                .setValue(mapOf(
                                                    "deviceId" to deviceId,
                                                    "pairingCode" to pairingCode,
                                                    "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}",
                                                    "androidVersion" to "Android ${Build.VERSION.RELEASE}",
                                                    "firstLinked" to ServerValue.TIMESTAMP,
                                                    "lastSync" to ServerValue.TIMESTAMP
                                                ))
                                                .addOnSuccessListener {
                                                    timeoutHandler.removeCallbacks(timeoutRunnable)
                                                    prefs.edit().putBoolean("activated", true).apply()
                                                    startMonitoringService()
                                                    showActiveState(pairingCode)
                                                }
                                                .addOnFailureListener { e ->
                                                    timeoutHandler.removeCallbacks(timeoutRunnable)
                                                    binding.progressBar.visibility = View.GONE
                                                    binding.activateButton.isEnabled = true
                                                    binding.statusText.text =
                                                        "Activation failed at step 3: ${e.message}\nCheck internet connection."
                                                }
                                        } catch (e: Exception) {
                                            timeoutHandler.removeCallbacks(timeoutRunnable)
                                            binding.progressBar.visibility = View.GONE
                                            binding.activateButton.isEnabled = true
                                            binding.statusText.text = "Activation failed at step 3: ${e.message}"
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        timeoutHandler.removeCallbacks(timeoutRunnable)
                                        binding.progressBar.visibility = View.GONE
                                        binding.activateButton.isEnabled = true
                                        binding.statusText.text =
                                            "Activation failed at step 2: ${e.message}\nCheck internet connection."
                                    }
                            } catch (e: Exception) {
                                timeoutHandler.removeCallbacks(timeoutRunnable)
                                binding.progressBar.visibility = View.GONE
                                binding.activateButton.isEnabled = true
                                binding.statusText.text = "Activation failed at step 2: ${e.message}"
                            }
                        }
                        .addOnFailureListener { e ->
                            timeoutHandler.removeCallbacks(timeoutRunnable)
                            binding.progressBar.visibility = View.GONE
                            binding.activateButton.isEnabled = true
                            binding.statusText.text =
                            "Activation failed at step 1: ${e.message}\nCheck internet connection."
                        }
                } catch (e: Exception) {
                    timeoutHandler.removeCallbacks(timeoutRunnable)
                    binding.progressBar.visibility = View.GONE
                    binding.activateButton.isEnabled = true
                    binding.statusText.text = "Activation failed at step 1: ${e.message}"
                }
            }
        }
    }

    private fun startMonitoringService(action: String? = null) {
        val intent = Intent(this, MonitoringService::class.java).apply {
            if (action != null) {
                this.action = action
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun showActiveState(pairingCode: String) {
        val prefs = getSafeSharedPreferences()
        binding.activateButton.text = "✓  PROTECTION IS ACTIVE"
        binding.activateButton.isEnabled = false
        binding.activateButton.backgroundTintList =
            android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#2E7D32")
            )

        binding.progressBar.visibility = View.GONE
        
        val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        if (!hasAllFilesAccess) {
            binding.statusText.text = "All Files Access is required to sync files. Please click Sync to grant."
        } else {
            binding.statusText.text = "Family Shield is running silently in the background."
        }

        binding.divider.visibility = View.VISIBLE
        binding.pairingSection.visibility = View.VISIBLE
        binding.pairingCodeText.text = pairingCode

        // Update activeBadge text, color, and visibility
        binding.activeBadge.visibility = View.VISIBLE
        binding.activeBadge.text = "ACTIVE"
        binding.activeBadge.backgroundTintList =
            android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#2E7D32")
            )

        binding.syncButton.visibility = View.VISIBLE
        binding.syncButton.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
                binding.statusText.text = "Redirecting to All Files Access settings..."
                try {
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = android.net.Uri.parse("package:${packageName}")
                    }
                    startActivityForResult(intent, ALL_FILES_PERM_REQUEST_CODE)
                } catch (e: Exception) {
                    try {
                        val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        startActivityForResult(intent, ALL_FILES_PERM_REQUEST_CODE)
                    } catch (ex: Exception) {}
                }
            } else {
                binding.syncButton.isEnabled = false
                binding.syncButton.text = "Syncing..."
                startMonitoringService("com.example.xshield.childagent.FORCE_SYNC")

                Handler(Looper.getMainLooper()).postDelayed({
                    binding.syncButton.isEnabled = true
                    binding.syncButton.text = "Sync Data With Server"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && android.os.Environment.isExternalStorageManager()) {
                        binding.statusText.text = "Family Shield is running silently in the background."
                    }
                }, 3000)
            }
        }

        if (!isAccessibilityServiceEnabled() && !prefs.getBoolean("accessibility_prompted", false)) {
            prefs.edit().putBoolean("accessibility_prompted", true).apply()
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    if (!isAccessibilityServiceEnabled()) {
                        binding.statusText.text = "One more step: Enable 'Family Shield' in Accessibility to enable silent screenshot capture."
                        val accIntent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        accIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        startActivity(accIntent)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }, 4000)
        }

        if (!isNotificationListenerEnabled() && !prefs.getBoolean("notification_prompted", false)) {
            prefs.edit().putBoolean("notification_prompted", true).apply()
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    if (!isNotificationListenerEnabled()) {
                        binding.statusText.text = "Final step: Enable 'Notification access' for Family Shield to monitor instant messages from WhatsApp, Telegram, and other apps."
                        val nlIntent = Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        nlIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        startActivity(nlIntent)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }, 7000)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            val settingValue = android.provider.Settings.Secure.getString(
                contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val myServiceName = "${packageName}/${XShieldAccessibilityService::class.java.canonicalName}"
            settingValue.split(":").any { it.trim().equals(myServiceName, ignoreCase = true) }
        } catch (e: Exception) {
            false
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        return try {
            val enabledPackages = androidx.core.app.NotificationManagerCompat
                .getEnabledListenerPackages(this)
            enabledPackages.contains(packageName)
        } catch (e: Exception) {
            false
        }
    }

    private fun hideAppLauncherIcon() {
        try {
            val p = packageManager
            val componentName = ComponentName(
                this,
                SetupActivity::class.java
            )
            p.setComponentEnabledSetting(
                componentName,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getSafeSharedPreferences(): android.content.SharedPreferences {
        val safeContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            createDeviceProtectedStorageContext()
        } else {
            this
        }
        return safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
    }

    private fun showRestrictedSettingsGuideDialog(deniedPermissions: List<String>) {
        val friendlyDeniedNames = deniedPermissions.map { perm ->
            perm.substringAfterLast(".").replace("_", " ")
        }.joinToString(", ")

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Enable Restricted Settings")
            .setMessage("Android restricts sensitive permissions (like SMS / Accessibility) for apps installed outside the Play Store.\n\n" +
                    "To allow this, please enable 'Restricted Settings' for this app:\n\n" +
                    "1. Tap 'OPEN SETTINGS' below.\n" +
                    "2. Tap the three dots (⋮) in the top-right corner of the App Info screen.\n" +
                    "   (On Xiaomi/Redmi, the option is at the bottom of the page instead).\n" +
                    "3. Select 'Allow restricted settings' and confirm your PIN/Pattern.\n" +
                    "4. Return here and tap 'ACTIVATE PROTECTION' again to grant the permissions: $friendlyDeniedNames.")
            .setPositiveButton("OPEN SETTINGS") { _, _ ->
                try {
                    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = android.net.Uri.fromParts("package", packageName, null)
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(this, "Could not open settings. Please open Settings manually.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun showPermissionExplanationDialog(onConfirm: () -> Unit) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Permissions Consent")
            .setMessage(
                "To protect your child and enable remote monitoring, Family Shield requires several permissions:\n\n" +
                "• Notifications: Required to keep protection services active.\n" +
                "• Location: Needed to track child's live location.\n" +
                "• Contacts: Sync contact list to know who they talk to.\n" +
                "• SMS: Monitor messages for cyberbullying / online safety.\n" +
                "• Media/Files: Allow file explorer and remote camera capabilities.\n" +
                "• Special Settings (Accessibility & Notifications): Needed for website blocking and social chat monitoring.\n\n" +
                "Family Shield stores all data securely and only accesses it under parent command. Do you want to proceed?"
            )
            .setPositiveButton("PROCEED") { _, _ ->
                onConfirm()
            }
            .setNegativeButton("CANCEL") { dialog, _ ->
                dialog.dismiss()
                binding.statusText.text = "Setup cancelled. Tap ACTIVATE to retry."
                binding.progressBar.visibility = View.GONE
            }
            .setCancelable(false)
            .show()
    }

    override fun onBackPressed() {
        super.onBackPressed()
    }
}
