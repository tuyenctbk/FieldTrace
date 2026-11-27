package com.example.data

data class CellTowerInfo(
    val id: String,
    val radioType: String,
    val carrierName: String,
    val frequencyBand: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int,
    val signalStrengthDbm: Int,
    val rfPowerDensityMwM2: Float,
    val estimatedEmfContributionuT: Float
)

data class RfInfrastructureSummary(
    val nearbyTowers: List<CellTowerInfo>,
    val nearestTowerDistanceM: Int?,
    val totalRfPowerDensityMwM2: Float,
    val rfDensityStatus: String, // "HIGH", "MODERATE", "LOW", "UNAVAILABLE", "GPS_REQUIRED"
    val isLiveOpenCellData: Boolean
)
