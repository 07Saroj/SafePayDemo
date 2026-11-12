package com.example.safepaydemo.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scam_logs")
data class ScamLogEntity(
    @field:PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val phoneNumber: String,
    val callerName: String,
    val isSavedContact: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val maxRiskProbability: Float,
    val maxRiskLevel: String,
    val matchedKeywords: String,
    val fullTranscript: String,
)
