package com.example.xshield.childagent.workers

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.xshield.childagent.MonitoringService
import com.example.xshield.childagent.data.AppDatabase
import java.util.concurrent.TimeUnit

class OfflineSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        android.util.Log.d("XShield", "OfflineSyncWorker: Starting scheduled background maintenance task.")
        val context = applicationContext
        
        try {
            val db = AppDatabase.getDatabase(context)
            val dao = db.offlineLogDao()
            
            // Data retention policy: Prune all logs older than 7 days
            val sevenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
            dao.pruneOldLogs(sevenDaysAgo)
            android.util.Log.d("XShield", "OfflineSyncWorker: Pruned local SQLite logs older than 7 days.")
            
            // Check if MonitoringService is running, and notify it to sync remaining logs
            val syncIntent = Intent(context, MonitoringService::class.java).apply {
                action = "com.example.xshield.childagent.FORCE_SYNC"
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(syncIntent)
                } else {
                    context.startService(syncIntent)
                }
            } catch (ex: Exception) {
                // If starting FGS fails (e.g. background restriction), it's fine.
            }
            
        } catch (e: Exception) {
            android.util.Log.e("XShield", "OfflineSyncWorker failed", e)
            return Result.retry()
        }
        
        return Result.success()
    }
}
