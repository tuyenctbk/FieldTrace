package com.example.util

import com.example.data.TracePoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object TraceAnalyticsCalculator {

    fun calculateDistanceMeters(points: List<TracePoint>): Double {
        if (points.size < 2) return 0.0

        var totalDistance = 0.0
        for (i in 0 until points.size - 1) {
            val p1 = points[i]
            val p2 = points[i + 1]
            if ((p1.latitude == 0.0 && p1.longitude == 0.0) ||
                (p2.latitude == 0.0 && p2.longitude == 0.0)
            ) {
                continue
            }
            totalDistance += haversineDistance(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
        }
        return totalDistance
    }

    fun calculateDurationMs(points: List<TracePoint>): Long {
        if (points.size < 2) return 0L
        val start = points.minOf { it.timestamp }
        val end = points.maxOf { it.timestamp }
        return (end - start).coerceAtLeast(0L)
    }

    fun calculateAnomalyPercentage(points: List<TracePoint>, threshold: Float): Float {
        if (points.isEmpty()) return 0f
        val anomalousCount = points.count { it.emfMagnitude >= threshold }
        return (anomalousCount.toFloat() / points.size.toFloat()) * 100f
    }

    fun getPeakPoint(points: List<TracePoint>): TracePoint? {
        return points.maxByOrNull { it.emfMagnitude }
    }

    fun getRiskRating(maxEmf: Float, anomalyPct: Float): String {
        return when {
            maxEmf >= 100f || anomalyPct >= 35f -> "CRITICAL"
            maxEmf >= 60f || anomalyPct >= 15f -> "ELEVATED"
            else -> "SAFE"
        }
    }

    private fun haversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusMeters = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return earthRadiusMeters * c
    }
}
