package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class SpaceWeatherRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLatestSpaceWeather(): SpaceWeatherData? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json")
                .header("User-Agent", "FieldTrace-EMF-Scanner/${com.example.BuildConfig.VERSION_NAME}")
                .build()

            var kpIndex: Float? = null
            var timeTag = ""
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string()
                    if (!bodyString.isNullOrEmpty()) {
                        val jsonArray = JSONArray(bodyString)
                        if (jsonArray.length() > 1) {
                            val latestRow = jsonArray.getJSONArray(jsonArray.length() - 1)
                            timeTag = latestRow.optString(0, "")
                            kpIndex = latestRow.optString(1, "").toFloatOrNull()
                        }
                    }
                }
            }

            val validKp = kpIndex ?: return@withContext null

            // Optionally fetch live RTSW solar wind & IMF Bz from NOAA SWPC
            var windSpeed: Int? = null
            var bzNt: Float? = null
            runCatching {
                val plasmaReq = Request.Builder()
                    .url("https://services.swpc.noaa.gov/products/summary/solar-wind-speed.json")
                    .header("User-Agent", "FieldTrace-EMF-Scanner/${com.example.BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(plasmaReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string()
                        if (!txt.isNullOrBlank()) {
                            windSpeed = org.json.JSONObject(txt).optString("WindSpeed", "").toIntOrNull()
                        }
                    }
                }
            }
            runCatching {
                val magReq = Request.Builder()
                    .url("https://services.swpc.noaa.gov/products/summary/solar-wind-mag-field.json")
                    .header("User-Agent", "FieldTrace-EMF-Scanner/${com.example.BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(magReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string()
                        if (!txt.isNullOrBlank()) {
                            bzNt = org.json.JSONObject(txt).optString("Bz", "").toFloatOrNull()
                        }
                    }
                }
            }

            val formattedTime = if (timeTag.isNotEmpty()) {
                try {
                    val utc = TimeZone.getTimeZone("UTC")
                    val inFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).apply {
                        timeZone = utc
                    }
                    val date = inFormat.parse(timeTag)
                    val outFormat = SimpleDateFormat("HH:mm 'UTC'", Locale.US).apply {
                        timeZone = utc
                    }
                    if (date != null) outFormat.format(date) else timeTag
                } catch (_: Exception) {
                    "NOAA SWPC"
                }
            } else {
                "NOAA SWPC"
            }

            SpaceWeatherData(
                kpIndex = validKp,
                stormCategory = getGeomagneticStormCategory(validKp),
                solarWindSpeedKmS = windSpeed,
                solarFlareClass = null,
                bzTiltedNt = bzNt,
                planetaryEmfImpact = getImpactCode(validKp),
                lastUpdatedText = formattedTime,
                isLiveNoaaData = true
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getGeomagneticStormCategory(kp: Float): String {
        return when {
            kp >= 9.0f -> "G5"
            kp >= 8.0f -> "G4"
            kp >= 7.0f -> "G3"
            kp >= 6.0f -> "G2"
            kp >= 5.0f -> "G1"
            else -> "G0"
        }
    }

    private fun getImpactCode(kp: Float): String {
        return when {
            kp >= 7.0f -> "HIGH"
            kp >= 5.0f -> "MODERATE"
            kp >= 3.0f -> "UNSETTLED"
            else -> "QUIET"
        }
    }
}
