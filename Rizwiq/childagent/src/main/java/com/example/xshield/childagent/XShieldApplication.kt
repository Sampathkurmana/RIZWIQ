package com.example.xshield.childagent

import android.app.Application
import android.content.Context

class XShieldApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        try {
            FirebaseConfigManager.initialize(this)
            FirebaseConfigManager.signInAnonymouslyAll()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Catch any uncaught crash so the agent (a) records the stacktrace to a file for diagnosis and
     * (b) schedules itself to restart a couple of seconds later — so a crash doesn't permanently kill
     * monitoring. The saved crash is uploaded to Firebase on the next start (see MonitoringService).
     */
    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val safeCtx = androidx.core.content.ContextCompat.createDeviceProtectedStorageContext(this) ?: this
                java.io.File(safeCtx.filesDir, "child_crash.txt").writeText(
                    "thread=${thread.name}\n\n" + throwable.stackTraceToString()
                )
            } catch (e: Throwable) {}
            try { scheduleRestart() } catch (e: Throwable) {}
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun scheduleRestart() {
        val intent = android.content.Intent(this, BootReceiver::class.java).apply {
            action = "com.example.xshield.childagent.RESTART_SERVICE"
        }
        val pi = android.app.PendingIntent.getBroadcast(
            this, 1001, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val am = getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val triggerAt = System.currentTimeMillis() + 2000L
        try {
            // setAndAllowWhileIdle fires in Doze and needs NO exact-alarm permission (unlike
            // setExactAndAllowWhileIdle, which throws on Android 12+ without SCHEDULE_EXACT_ALARM).
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: Exception) {}
    }
}
