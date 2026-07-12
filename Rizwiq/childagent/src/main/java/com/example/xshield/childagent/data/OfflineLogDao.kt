package com.example.xshield.childagent.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface OfflineLogDao {
    @Insert
    fun insert(log: OfflineLog): Long

    @Query("SELECT * FROM offline_logs WHERE isSynced = 0 ORDER BY timestamp ASC")
    fun getUnsyncedLogs(): List<OfflineLog>

    @Query("UPDATE offline_logs SET isSynced = 1 WHERE id IN (:ids)")
    fun markSynced(ids: List<Long>)

    @Query("DELETE FROM offline_logs WHERE isSynced = 1 OR timestamp < :expireTime")
    fun pruneOldLogs(expireTime: Long)

    @Query("DELETE FROM offline_logs WHERE id IN (:ids)")
    fun deleteLogs(ids: List<Long>)
}
