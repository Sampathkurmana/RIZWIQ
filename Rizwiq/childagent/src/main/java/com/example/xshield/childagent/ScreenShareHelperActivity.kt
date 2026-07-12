package com.example.xshield.childagent

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.core.content.ContextCompat

class ScreenShareHelperActivity : Activity() {

    private val REQUEST_CODE = 2001

    companion object {
        var activeInstance: ScreenShareHelperActivity? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeInstance = this
        
        // Make the window transparent
        try {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            window.setBackgroundDrawableResource(android.R.color.transparent)
        } catch (e: Exception) {}

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        try {
            val intent = projectionManager.createScreenCaptureIntent()
            startActivityForResult(intent, REQUEST_CODE)
        } catch (e: Exception) {
            e.printStackTrace()
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance == this) {
            activeInstance = null
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                val serviceIntent = Intent(this, MonitoringService::class.java).apply {
                    action = "ACTION_START_SCREEN_SHARE"
                    putExtra("resultCode", resultCode)
                    putExtra("data", data)
                }
                try {
                    ContextCompat.startForegroundService(this, serviceIntent)
                } catch (e: Exception) {
                    e.printStackTrace()
                    finish()
                }
            } else {
                // User denied or canceled permission. Set active to false on RTDB.
                val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                val prefs = safeContext.getSharedPreferences("xshield_prefs", MODE_PRIVATE)
                val devId = prefs.getString("device_id", "") ?: ""
                if (devId.isNotEmpty()) {
                    try {
                        FirebaseConfigManager.initialize(applicationContext)
                        val rtdb = FirebaseConfigManager.getWebRtcDb()
                        rtdb.getReference("commands/$devId/stream/active").setValue(false)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                finish()
            }
        }
    }
}
