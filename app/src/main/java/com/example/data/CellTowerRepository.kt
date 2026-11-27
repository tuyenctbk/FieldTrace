package com.example.data

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class CellTowerRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    @Volatile private var lastQueryLat: Double? = null
    @Volatile private var lastQueryLon: Double? = null
    @Volatile private var lastQueryTimeMs: Long = 0L
    @Volatile private var lastSummary: RfInfrastructureSummary? = null

    suspend fun getNearbyRfInfrastructure(userLat: Double, userLon: Double): RfInfrastructureSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prevSummary = lastSummary
        val prevLat = lastQueryLat
        val prevLon = lastQueryLon
        if (prevSummary != null && prevLat != null && prevLon != null) {
            val movedMeters = calculateDistanceMeters(prevLat, prevLon, userLat, userLon)
            if (movedMeters < MIN_REFRESH_DISTANCE_M && (now - lastQueryTimeMs) < CACHE_TTL_MS) {
                return@withContext prevSummary
            }
        }

        val apiKey = try {
            val keyField = BuildConfig::class.java.getField("OPENCELLID_API_KEY")
            keyField.get(null) as? String ?: ""
        } catch (_: Exception) {
            ""
        }

        if (apiKey.isNotBlank() && apiKey != "null") {
            try {
                val url = "https://opencellid.org/cell/getBbox?key=$apiKey&bbox=${userLat - 0.02},${userLon - 0.02},${userLat + 0.02},${userLon + 0.02}&format=json"
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string()
                        if (!body.isNullOrEmpty()) {
                            val json = JSONObject(body)
                            val cellsArray = json.optJSONArray("cells")
                            if (cellsArray != null && cellsArray.length() > 0) {
                                val towerList = mutableListOf<CellTowerInfo>()
                                for (i in 0 until minOf(cellsArray.length(), 6)) {
                                    val cellObj = cellsArray.getJSONObject(i)
                                    val lat = cellObj.optDouble("lat", userLat)
                                    val lon = cellObj.optDouble("lon", userLon)
                                    val radio = cellObj.optString("radio", "LTE").uppercase()
                                    val cellId = cellObj.optString("cell", "$i")
                                    val mcc = cellObj.optInt("mcc", 0)
                                    val mnc = cellObj.optInt("mnc", 0)

                                    val distMeters = calculateDistanceMeters(userLat, userLon, lat, lon).toInt()
                                    val dbm = (-50 - (distMeters / 15)).coerceAtLeast(-115)
                                    val rfPowerMw = (10.0.pow((dbm - 30) / 10.0) * 1000.0).toFloat()
                                    val emfContrib = (0.05f + (100f / maxOf(distMeters, 10)))

                                    val bandLabel = when {
                                        radio.contains("NR") || radio.contains("5G") -> "n78 • 3.5 GHz"
                                        radio.contains("LTE") -> "LTE • 1800 MHz"
                                        radio.contains("UMTS") -> "UMTS • 2100 MHz"
                                        else -> "GSM • 900 MHz"
                                    }
                                    val operatorLabel = if (mcc > 0 && mnc > 0) {
                                        "MCC $mcc / MNC $mnc"
                                    } else {
                                        "Cell #$cellId"
                                    }

                                    towerList.add(
                                        CellTowerInfo(
                                            id = "CELL-$cellId",
                                            radioType = radio,
                                            carrierName = operatorLabel,
                                            frequencyBand = bandLabel,
                                            latitude = lat,
                                            longitude = lon,
                                            distanceMeters = distMeters,
                                            signalStrengthDbm = dbm,
                                            rfPowerDensityMwM2 = rfPowerMw,
                                            estimatedEmfContributionuT = emfContrib
                                        )
                                    )
                                }

                                if (towerList.isNotEmpty()) {
                                    val sorted = towerList.sortedBy { it.distanceMeters }
                                    val totalPower = sorted.sumOf { it.rfPowerDensityMwM2.toDouble() }.toFloat()
                                    val status = getRfStatus(sorted.first().distanceMeters, totalPower)

                                    val liveSummary = RfInfrastructureSummary(
                                        nearbyTowers = sorted,
                                        nearestTowerDistanceM = sorted.first().distanceMeters,
                                        totalRfPowerDensityMwM2 = totalPower,
                                        rfDensityStatus = status,
                                        isLiveOpenCellData = true
                                    )
                                    lastQueryLat = userLat
                                    lastQueryLon = userLon
                                    lastQueryTimeMs = now
                                    lastSummary = liveSummary
                                    return@withContext liveSummary
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // No OpenCelliD key configured or offline — never return fabricated cell towers
        val fallbackSummary = RfInfrastructureSummary(
            nearbyTowers = emptyList(),
            nearestTowerDistanceM = null,
            totalRfPowerDensityMwM2 = 0f,
            rfDensityStatus = "UNAVAILABLE",
            isLiveOpenCellData = false
        )
        lastQueryLat = userLat
        lastQueryLon = userLon
        lastQueryTimeMs = now
        lastSummary = fallbackSummary
        return@withContext fallbackSummary
    }

    private fun getRfStatus(nearestDistanceM: Int, totalPowerMwM2: Float): String {
        return when {
            nearestDistanceM < 150 -> "HIGH"
            nearestDistanceM < 350 || totalPowerMwM2 > 4.0f -> "MODERATE"
            else -> "LOW"
        }
    }

    private fun calculateDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return r * c
    }

    companion object {
        private const val MIN_REFRESH_DISTANCE_M = 200.0
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }
}
