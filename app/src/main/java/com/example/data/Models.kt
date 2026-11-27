package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trace_sessions")
data class TraceSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = "",
    val maxEmf: Float = 0f,
    val avgEmf: Float = 0f
)

@Entity(tableName = "trace_points")
data class TracePoint(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val latitude: Double,
    val longitude: Double,
    val emfMagnitude: Float,
    val emfX: Float,
    val emfY: Float,
    val emfZ: Float,
    val timestamp: Long = System.currentTimeMillis(),
    val photoPath: String? = null
)

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val emfMagnitudeUt: Float,
    val emfX: Float,
    val emfY: Float,
    val emfZ: Float,
    val peakEmfUt: Float,
    val avgEmfUt: Float,
    val varianceUt: Float,
    val warningThresholdUt: Float,
    val sensorAccuracy: Int,
    val kpIndex: Float? = null,
    val stormCategory: String? = null,
    val nearbyTowersCount: Int = 0,
    val nearestTowerDistanceM: Int? = null,
    val probableSource: String,
    val confidencePercent: Int,
    val riskLevel: String,
    val summary: String,
    val recommendationsJoined: String,
    val spaceWeatherCorrelation: String,
    val rfInfrastructureCorrelation: String,
    val tierBadge: String,
    val modelLabel: String,
    val scanModeLabel: String,
    val userNote: String = ""
) {
    fun recommendationsList(): List<String> =
        recommendationsJoined.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

