package com.example.xshield.childagent

import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Child-side FCM receiver. Registers the child's token (for future parent->child command delivery)
 * and can execute commands pushed over FCM — e.g. a "sync" data message triggers an immediate sync,
 * which avoids needing an always-on RTDB command listener.
 */
class XShieldMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        try {
            FirebaseConfigManager.initialize(applicationContext)
            val safeCtx = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
            val devId = safeCtx.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                .getString("device_id", "") ?: ""
            if (devId.isNotEmpty()) {
                Routes.ref("fcm_tokens/$devId/child").setValue(token)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        if (message.data["command"] == "sync") {
            val intent = android.content.Intent(this, MonitoringService::class.java).apply {
                action = "com.example.xshield.childagent.FORCE_SYNC"
            }
            try { ContextCompat.startForegroundService(this, intent) } catch (e: Exception) {}
        }
    }
}
