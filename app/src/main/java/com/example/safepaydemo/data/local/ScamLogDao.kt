package com.example.safepaydemo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScamLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScamLog(log: ScamLogEntity): Long

    @Query("SELECT * FROM scam_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<ScamLogEntity>>

    @Query("SELECT * FROM scam_logs WHERE maxRiskLevel IN ('WARNING', 'ALERT') ORDER BY timestamp DESC")
    fun getScamVaultLogs(): Flow<List<ScamLogEntity>>

    @Query("DELETE FROM scam_logs WHERE id = :id")
    suspend fun deleteLogById(id: Long)

    @Query("DELETE FROM scam_logs")
    suspend fun clearAllLogs()
}
