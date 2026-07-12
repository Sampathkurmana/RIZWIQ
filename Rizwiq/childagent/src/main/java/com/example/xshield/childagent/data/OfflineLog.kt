package com.example.xshield.childagent.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "offline_logs")
data class OfflineLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val logType: String, // "sms", "call", "browser_history", "keylog"
    val payloadJson: String, // JSON payload string
    val timestamp: Long,
    val isSynced: Boolean = false
)
