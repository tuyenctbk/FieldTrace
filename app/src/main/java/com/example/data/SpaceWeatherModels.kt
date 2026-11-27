package com.example.data

data class SpaceWeatherData(
    val kpIndex: Float,              // 0.0 to 9.0 (live NOAA SWPC reading)
    val stormCategory: String,       // e.g. "G0", "G1", "G2", "G3", "G4", "G5"
    val solarWindSpeedKmS: Int?,     // Live NOAA plasma speed in km/s if available
    val solarFlareClass: String?,    // Live GOES X-ray class if available
    val bzTiltedNt: Float?,          // Live IMF Bz in nT if available
    val planetaryEmfImpact: String,  // Machine impact tier: "QUIET", "UNSETTLED", "MODERATE", "HIGH"
    val lastUpdatedText: String,
    val isLiveNoaaData: Boolean
)
