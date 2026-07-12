package com.example.xshield.childagent

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.auth.FirebaseAuth
import android.os.Build

/**
 * XShieldNotificationListener — silently captures incoming notifications from
 * popular messaging apps and pushes them to Firestore under
 * devices/{deviceId}/notifications/{id}.
 *
 * Notification Access CANNOT be requested programmatically; the user must
 * manually enable it via Settings → Special app access → Notification access.
 * The SetupActivity guides the user there via a deeplink.
 */
class XShieldNotificationListener : NotificationListenerService() {

    companion object {
        /** Messaging/social app package names to monitor */
        private val MONITORED_PACKAGES = setOf(
            // WhatsApp variants
            "com.whatsapp",
            "com.whatsapp.w4b",
            // Telegram variants
            "org.telegram.messenger",
            "org.telegram.plus",
            "org.telegram.messenger.web",
            // Instagram
            "com.instagram.android",
            // Facebook Messenger
            "com.facebook.orca",
            "com.facebook.mlite",
            // Discord
            "com.discord",
            // Snapchat
            "com.snapchat.android",
            // LinkedIn
            "com.linkedin.android",
            // Signal
            "org.thoughtcrime.securesms",
            // Viber
            "com.viber.voip",
            // LINE
            "jp.naver.line.android",
            // WeChat
            "com.tencent.mm",
            // Google Messages / Samsung Messages
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            // Skype
            "com.skype.raider",
            // Teams
            "com.microsoft.teams",
            // IMO
            "com.imo.android.imoim",
            // Kik
            "kik.android",
            // Mail clients
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "com.yahoo.mobile.client.android.mail",
            // Browser notifications
            "com.android.chrome",
            "com.android.chrome.beta",
            "com.android.chrome.dev",
            "org.mozilla.firefox",
            "com.sec.android.app.sbrowser",
            "com.microsoft.emmx"
        )
        
        /** Max notifications stored per device in Firestore */
        private const val MAX_NOTIFICATIONS = 200
    }

    private var deviceId: String = ""

    override fun onListenerConnected() {
        super.onListenerConnected()
        deviceId = fetchDeviceId()
        android.util.Log.d("XShield", "NotificationListener: connected, deviceId=$deviceId")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        android.util.Log.d("XShield", "NotificationListener: disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) {
            android.util.Log.d("XShield", "NotificationListener: received null sbn")
            return
        }

        val safeContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            createDeviceProtectedStorageContext() ?: this
        } else {
            this
        }
        val prefs = safeContext.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)
        val isMonitoringActive = prefs.getBoolean("is_monitoring_active", true)
        if (!isMonitoringActive) {
            android.util.Log.d("XShield", "NotificationListener: monitoring suspended by Assemble Mode.")
            return
        }

        val pkg = sbn.packageName ?: ""
        android.util.Log.d("XShield", "NotificationListener: received notification from package: $pkg")

        // Wildcard and whitelist matching for monitored messaging/social apps
        val isMonitored = MONITORED_PACKAGES.contains(pkg) ||
                pkg.contains("messaging", ignoreCase = true) ||
                pkg.contains("mms", ignoreCase = true) ||
                pkg.contains("sms", ignoreCase = true) ||
                pkg.contains("chat", ignoreCase = true) ||
                pkg.contains("mail", ignoreCase = true) ||
                pkg.contains("email", ignoreCase = true) ||
                pkg.endsWith(".mms") ||
                pkg.endsWith(".messaging")

        if (!isMonitored) {
            android.util.Log.d("XShield", "NotificationListener: skipped package: $pkg (not in monitored apps)")
            return
        }

        // Skip ongoing notifications (ongoing events, playback notifications, status indicators)
        val isOngoing = (sbn.notification?.flags?.and(Notification.FLAG_ONGOING_EVENT) ?: 0) != 0
        if (isOngoing) {
            android.util.Log.d("XShield", "NotificationListener: skipped ongoing notification from $pkg")
            return
        }

        if (deviceId.isBlank()) {
            deviceId = fetchDeviceId()
        }
        if (deviceId.isBlank()) {
            android.util.Log.e("XShield", "NotificationListener: deviceId is blank, cannot sync notification")
            return
        }

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        // Extract notification content
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim() ?: ""

        // Use bigText if available for full message content
        val messageText = if (bigText.isNotEmpty()) bigText else text

        // Skip truly empty notifications
        if (title.isEmpty() && messageText.isEmpty()) return

        // Skip system / app-level notifications (no real message body)
        if (messageText.isEmpty() && subText.isEmpty()) return

        val timestamp = sbn.postTime
        val appName = resolveAppName(pkg)

        // Try to extract sender from MessagingStyle or conversation extras
        val messagingPerson = extras.getParcelable<android.os.Parcelable>("android.messagingPerson")
        val sender = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && messagingPerson != null -> {
                try {
                    val getNameMethod = messagingPerson.javaClass.getMethod("getName")
                    val nameCharSequence = getNameMethod.invoke(messagingPerson) as? CharSequence
                    nameCharSequence?.toString() ?: title
                } catch (e: Exception) { title }
            }
            title.isNotEmpty() -> title
            else -> appName
        }

        // Extract EVERY message — MessagingStyle notifications bundle several at once, so relying on
        // EXTRA_TEXT/EXTRA_BIG_TEXT alone drops all but the latest. We push each message separately.
        val messages = extractMessages(extras, sender, messageText)
        for ((msgSender, msgText) in messages) {
            if (msgText.isBlank()) continue
            val id = "${pkg}_${timestamp}_${(msgSender + msgText).hashCode()}"
            val notifData = mapOf(
                "id" to id,
                "appName" to appName,
                "packageName" to pkg,
                "title" to title,
                "text" to msgText,
                "subText" to subText,
                "sender" to msgSender,
                "timestamp" to timestamp,
                "receivedAt" to System.currentTimeMillis()
            )
            pushToFirestore(notifData, id)
        }
    }

    /**
     * Returns every message in the notification. For MessagingStyle (WhatsApp, Telegram, Messenger,
     * etc.) that's the full EXTRA_MESSAGES array (sender + text each); otherwise the single body line.
     */
    private fun extractMessages(
        extras: android.os.Bundle,
        fallbackSender: String,
        fallbackText: String
    ): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        try {
            val msgs = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (msgs != null) {
                for (m in msgs) {
                    val b = m as? android.os.Bundle ?: continue
                    val text = b.getCharSequence("text")?.toString()?.trim() ?: continue
                    if (text.isEmpty()) continue
                    val msgSender = b.getCharSequence("sender")?.toString()?.trim()
                        ?: (b.getBundle("sender_person")?.getCharSequence("name")?.toString())
                        ?: fallbackSender
                    result.add(msgSender to text)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "extractMessages failed", e)
        }
        if (result.isEmpty() && fallbackText.isNotEmpty()) {
            result.add(fallbackSender to fallbackText)
        }
        return result
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // No action needed — we keep notifications in Firestore even after dismissal
    }

    // ─────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────

    private fun fetchDeviceId(): String {
        try {
            val safeContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                createDeviceProtectedStorageContext() ?: this
            } else {
                this
            }
            val prefs = safeContext.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)
            val id = prefs.getString("device_id", "") ?: ""
            if (id.isNotEmpty()) return id

            val prefs2 = this.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)
            val id2 = prefs2.getString("device_id", "") ?: ""
            if (id2.isNotEmpty()) return id2
        } catch (e: Exception) {
            android.util.Log.e("XShield", "NotificationListener: error fetching device id", e)
        }
        return ""
    }

    private fun resolveAppName(packageName: String): String {
        return try {
            val pm = applicationContext.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            // Fallback to a friendlier name based on known packages
            when (packageName) {
                "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
                "org.telegram.messenger", "org.telegram.plus", "org.telegram.messenger.web" -> "Telegram"
                "com.instagram.android" -> "Instagram"
                "com.facebook.orca", "com.facebook.mlite" -> "Messenger"
                "com.discord" -> "Discord"
                "com.snapchat.android" -> "Snapchat"
                "com.linkedin.android" -> "LinkedIn"
                "org.thoughtcrime.securesms" -> "Signal"
                "com.viber.voip" -> "Viber"
                "jp.naver.line.android" -> "LINE"
                "com.tencent.mm" -> "WeChat"
                "com.google.android.apps.messaging", "com.samsung.android.messaging" -> "Messages"
                "com.skype.raider" -> "Skype"
                "com.microsoft.teams" -> "Teams"
                "com.imo.android.imoim" -> "IMO"
                "kik.android" -> "Kik"
                "com.google.android.gm" -> "Gmail"
                "com.microsoft.office.outlook" -> "Outlook"
                "com.yahoo.mobile.client.android.mail" -> "Yahoo Mail"
                "com.android.chrome" -> "Chrome"
                "org.mozilla.firefox" -> "Firefox"
                "com.sec.android.app.sbrowser" -> "Samsung Internet"
                "com.microsoft.emmx" -> "Edge"
                else -> packageName.substringAfterLast(".")
            }
        }
    }

    private fun pushToFirestore(data: Map<String, Any>, id: String) {
        try {
            val appContext = applicationContext
            FirebaseConfigManager.initialize(appContext)

            val syncApp = FirebaseApp.getApps(appContext).find { it.name == "sync_app" } ?: FirebaseApp.getInstance()
            val auth = FirebaseAuth.getInstance(syncApp)

            fun performWrite() {
                val db = FirebaseConfigManager.getSyncFirestore()
                val docRef = db.collection("devices")
                    .document(deviceId)
                    .collection("notifications")
                    .document(id)

                docRef.set(data, SetOptions.merge())
                    .addOnSuccessListener {
                        android.util.Log.d("XShield", "NotificationListener: pushed $id")
                        // Prune old entries to stay within limit
                        pruneOldNotifications(db)
                    }
                    .addOnFailureListener { e ->
                        android.util.Log.e("XShield", "NotificationListener: push failed for $id", e)
                    }
            }

            if (auth.currentUser == null) {
                auth.signInAnonymously()
                    .addOnSuccessListener {
                        performWrite()
                    }
                    .addOnFailureListener { e ->
                        android.util.Log.e("XShield", "NotificationListener: anonymous auth failed, cannot push", e)
                    }
            } else {
                performWrite()
            }
        } catch (e: Exception) {
            android.util.Log.e("XShield", "NotificationListener: Firebase error", e)
        }
    }

    /**
     * Deletes oldest entries beyond MAX_NOTIFICATIONS to prevent unbounded growth.
     * Runs only when the collection exceeds the limit.
     */
    private fun pruneOldNotifications(db: FirebaseFirestore) {
        try {
            db.collection("devices").document(deviceId)
                .collection("notifications")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(MAX_NOTIFICATIONS.toLong() + 20) // fetch a batch slightly beyond limit
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.size() > MAX_NOTIFICATIONS) {
                        val toDelete = snap.documents.drop(MAX_NOTIFICATIONS)
                        val batch = db.batch()
                        toDelete.forEach { batch.delete(it.reference) }
                        batch.commit()
                    }
                }
        } catch (e: Exception) {
            // Non-critical — silent fail
        }
    }
}
