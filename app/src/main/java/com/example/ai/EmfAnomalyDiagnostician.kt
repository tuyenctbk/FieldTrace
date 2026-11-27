package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.QuotaExceededException
import com.example.data.UsageFeature
import com.example.data.UsageQuotaManager
import com.example.data.formatTimeUntilMidnightReset
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 3-Tier AI EMF Anomaly Diagnostician implementing:
 *  - Tier 1: Primary Firebase AI Logic (gemini-3.8-flash) with structured JSON schema
 *  - Tier 2: Economy Lite Firebase AI Logic (gemini-3.5-flash-lite) on >=80% quota, Eco Mode, or 429
 *  - Tier 3: Zero-Cost On-Device LocalEmfDiagnosticEngine on quota exhaustion or offline failure
 *  - Optional BYOK (Bring Your Own Key) direct pass-through when configured by power users
 *  - 45s fingerprint deduplication cache, <=768px bitmap downscaling, atomic deduct-with-refund
 */
class EmfAnomalyDiagnostician(
    private val usageQuotaManager: UsageQuotaManager,
    private val byokSettingsStore: ByokSettingsStore
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .build()

    // 45-second fingerprint deduplication cache to save free-tier tokens on double-taps
    private var lastCacheKey: String? = null
    private var lastCacheTimestamp: Long = 0L
    private var lastCachedReport: EmfDiagnosticReport? = null

    private val diagnosticSchema = Schema.obj(
        mapOf(
            "probableSource" to Schema.string("Concise probable physical source of the EMF anomaly"),
            "confidencePercent" to Schema.integer("Confidence percentage from 0 to 100"),
            "riskLevel" to Schema.enumeration(listOf("LOW", "MODERATE", "ELEVATED", "HIGH")),
            "summary" to Schema.string("2-3 sentence technical diagnostic summary grounded in the telemetry"),
            "recommendations" to Schema.array(Schema.string("Actionable field verification step")),
            "spaceWeatherCorrelation" to Schema.string("Brief correlation with NOAA SWPC Kp-index"),
            "rfInfrastructureCorrelation" to Schema.string("Brief correlation with OpenCelliD nearby RF towers")
        )
    )

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_REASONING_MODEL,
            generationConfig = generationConfig {
                temperature = 0.25f
                responseMimeType = "application/json"
                responseSchema = diagnosticSchema
            }
        )
    }

    private val economyLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECONOMY_LITE_MODEL,
            generationConfig = generationConfig {
                temperature = 0.25f
                responseMimeType = "application/json"
                responseSchema = diagnosticSchema
            }
        )
    }

    suspend fun diagnose(
        input: EmfDiagnosticInput,
        forceEcoLite: Boolean = false,
        forceLocalEngine: Boolean = false
    ): DiagnosticUiState {
        // Explicit Tier 3 zero-cost local path
        if (forceLocalEngine) {
            return DiagnosticUiState.Success(LocalEmfDiagnosticEngine.diagnose(input))
        }

        // Token Hygiene #1: 45s fingerprint deduplication cache (0 tokens consumed)
        val fingerprint = computeFingerprint(input, forceEcoLite)
        val now = System.currentTimeMillis()
        val cached = lastCachedReport
        if (cached != null &&
            lastCacheKey == fingerprint &&
            (now - lastCacheTimestamp) <= AiModelConfig.DEDUP_CACHE_TTL_MS
        ) {
            return DiagnosticUiState.Success(cached.copy(fromCache = true))
        }

        // Optional BYOK Direct Pass-Through (bypasses app cloud quota)
        val byokKey = byokSettingsStore.getApiKey()
        if (byokKey.isNotBlank()) {
            return runByokDirect(input, byokKey, fingerprint)
        }

        // Check hybrid quota ledger before calling Firebase AI Logic
        val quotaSnap = usageQuotaManager.quotaState.value.rolledOverIfNeeded()
        if (quotaSnap.isAiExhausted) {
            return DiagnosticUiState.QuotaExhausted(
                message = "Today's free cloud AI diagnostic allowance (${quotaSnap.aiEffectiveLimit}/${quotaSnap.aiEffectiveLimit}) is reached.",
                canClaimGrace = quotaSnap.canClaimGraceCredits,
                resetCountdown = formatTimeUntilMidnightReset(),
                localPreviewReport = LocalEmfDiagnosticEngine.diagnose(input)
            )
        }

        // Atomic deduct before invoking cloud AI (refunded if cloud call fails)
        val consumeResult = usageQuotaManager.consumeQuota(
            feature = UsageFeature.AI_ANALYSIS,
            enforceLimit = true
        )
        if (consumeResult.isFailure) {
            val err = consumeResult.exceptionOrNull()
            if (err is QuotaExceededException) {
                val latest = usageQuotaManager.quotaState.value.rolledOverIfNeeded()
                return DiagnosticUiState.QuotaExhausted(
                    message = err.message ?: "Daily AI diagnostic quota reached.",
                    canClaimGrace = latest.canClaimGraceCredits,
                    resetCountdown = formatTimeUntilMidnightReset(),
                    localPreviewReport = LocalEmfDiagnosticEngine.diagnose(input)
                )
            }
        }

        val useLiteFirst = forceEcoLite || usageQuotaManager.shouldPreferEcoLite()
        val scaledPhoto = input.photoEvidence?.let { bmp ->
            withContext(Dispatchers.Default) {
                downscaleBitmap(bmp, AiModelConfig.MAX_IMAGE_EDGE_PX)
            }
        }
        val promptText = buildDiagnosticPrompt(input)

        return try {
            val report = if (useLiteFirst) {
                runFirebaseAiModel(
                    tier = DiagnosticTier.TIER_2_ECO_LITE,
                    modelName = AiModelConfig.ECONOMY_LITE_MODEL,
                    promptText = promptText,
                    photo = scaledPhoto
                )
            } else {
                try {
                    runFirebaseAiModel(
                        tier = DiagnosticTier.TIER_1_PRIMARY,
                        modelName = AiModelConfig.PRIMARY_REASONING_MODEL,
                        promptText = promptText,
                        photo = scaledPhoto
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    // Auto-cascade Tier 1 -> Tier 2 Economy Lite on 429 / resource exhausted / transient error
                    Log.w(TAG, "Tier 1 failed (${primaryErr.message}); cascading to Tier 2 Eco Lite.")
                    usageQuotaManager.recordFallbackCascade()
                    runFirebaseAiModel(
                        tier = DiagnosticTier.TIER_2_ECO_LITE,
                        modelName = AiModelConfig.ECONOMY_LITE_MODEL,
                        promptText = promptText,
                        photo = scaledPhoto
                    )
                }
            }

            cacheReport(fingerprint, report)
            DiagnosticUiState.Success(report)
        } catch (e: CancellationException) {
            // Refund credit under NonCancellable so coroutine cancellation does not abort the refund
            withContext(NonCancellable) {
                usageQuotaManager.refundQuota(UsageFeature.AI_ANALYSIS)
            }
            throw e
        } catch (cloudErr: Exception) {
            Log.e(TAG, "Cloud AI diagnostic failed; refunding credit & activating Tier 3 Local Engine.", cloudErr)
            // Atomic refund so users never lose credits to network/API issues
            usageQuotaManager.refundQuota(UsageFeature.AI_ANALYSIS)
            usageQuotaManager.recordFallbackCascade()
            val localReport = LocalEmfDiagnosticEngine.diagnose(input)
            DiagnosticUiState.Success(localReport)
        }
    }

    private suspend fun runFirebaseAiModel(
        tier: DiagnosticTier,
        modelName: String,
        promptText: String,
        photo: Bitmap?
    ): EmfDiagnosticReport {
        val model = if (tier == DiagnosticTier.TIER_1_PRIMARY) primaryModel else economyLiteModel
        val response = withTimeout(AiModelConfig.AI_TIMEOUT_MS) {
            if (photo != null) {
                model.generateContent(
                    content {
                        image(photo)
                        text(promptText)
                    }
                )
            } else {
                model.generateContent(promptText)
            }
        }

        val rawJson = response.text?.trim()
            ?: throw IllegalStateException("Empty response from Firebase AI Logic")
        return parseReportJson(rawJson, tier, modelName)
    }

    private suspend fun runByokDirect(
        input: EmfDiagnosticInput,
        apiKey: String,
        fingerprint: String
    ): DiagnosticUiState = withContext(Dispatchers.IO) {
        val modelName = AiModelConfig.ECONOMY_LITE_MODEL
        val promptText = buildDiagnosticPrompt(input) +
            "\nReturn strictly valid JSON with keys: probableSource (string), confidencePercent (int 0-100), riskLevel (LOW|MODERATE|ELEVATED|HIGH), summary (string), recommendations (string array), spaceWeatherCorrelation (string), rfInfrastructureCorrelation (string)."

        try {
            val partsArray = JSONArray().apply {
                put(JSONObject().put("text", promptText))
                input.photoEvidence?.let { bmp ->
                    val scaled = downscaleBitmap(bmp, AiModelConfig.MAX_IMAGE_EDGE_PX)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                    val base64Img = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", base64Img)
                        )
                    )
                }
            }

            val requestJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", partsArray)))
                put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.25)
                        .put("responseMimeType", "application/json")
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .post(requestJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val responseBody = withTimeout(AiModelConfig.AI_TIMEOUT_MS) {
                val call = httpClient.newCall(request)
                suspendCancellableCoroutine<String> { cont ->
                    cont.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use { resp ->
                                if (!resp.isSuccessful) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(
                                            IllegalStateException("BYOK HTTP ${resp.code}: ${resp.message}")
                                        )
                                    }
                                    return
                                }
                                val bodyText = resp.body?.string()
                                if (bodyText == null) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(IllegalStateException("Empty BYOK body"))
                                    }
                                } else if (cont.isActive) {
                                    cont.resume(bodyText)
                                }
                            }
                        }
                    })
                }
            }

            val root = JSONObject(responseBody)
            val text = root
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            val report = parseReportJson(text, DiagnosticTier.BYOK_DIRECT, "BYOK ($modelName)")
            cacheReport(fingerprint, report)
            DiagnosticUiState.Success(report)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "BYOK request failed, falling back to Local Rule Engine: ${e.message}")
            DiagnosticUiState.Error(
                message = "BYOK key call failed (${e.localizedMessage ?: "network/key error"}). Showing offline Local Engine analysis.",
                fallbackReport = LocalEmfDiagnosticEngine.diagnose(input)
            )
        }
    }

    private fun buildDiagnosticPrompt(input: EmfDiagnosticInput): String {
        val kpText = input.spaceWeather?.let {
            val windText = it.solarWindSpeedKmS?.let { w -> ", SolarWind=$w km/s" } ?: ""
            String.format(Locale.US, "Kp=%.1f (%s)%s", it.kpIndex, it.stormCategory, windText)
        } ?: "Unavailable"

        val rfText = input.rfSummary?.let {
            val distText = it.nearestTowerDistanceM?.let { d -> "~${d}m" } ?: "N/A"
            "${it.nearbyTowers.size} nearby towers, nearest $distText (${it.rfDensityStatus})"
        } ?: "Unavailable"

        return buildString {
            appendLine("You are an electromagnetic field (EMF) field-survey diagnostician for FieldTrace.")
            appendLine("Analyze this live smartphone magnetometer telemetry and provide an accurate, grounded diagnosis.")
            appendLine("Telemetry:")
            appendLine(String.format(Locale.US, "- Live Flux Magnitude: %.2f µT (Alert Threshold: %.0f µT)", input.emfMagnitudeUt, input.warningThresholdUt))
            appendLine(String.format(Locale.US, "- 3-Axis Vector (µT): X=%+.2f, Y=%+.2f, Z=%+.2f", input.emfX, input.emfY, input.emfZ))
            appendLine(String.format(Locale.US, "- Recent Peak: %.2f µT | Average: %.2f µT | Variance: %.2f µT", input.peakEmfUt, input.avgEmfUt, input.varianceUt))
            appendLine("- Sensor Accuracy Level (0-3): ${input.sensorAccuracy}")
            appendLine("- NOAA SWPC Space Weather: $kpText")
            appendLine("- OpenCelliD Nearby RF Infrastructure: $rfText")
            if (input.userNote.isNotBlank()) {
                appendLine("- Operator Note: ${input.userNote.take(180)}")
            }
            if (input.photoEvidence != null) {
                appendLine("- Evidence Photo Attached: inspect visible electrical panels, wiring, appliances, magnets, or RF equipment.")
            }
            appendLine("Keep recommendations practical, calm, scientifically accurate (note Earth ambient baseline is 25-65 µT), and concise (2-4 bullet items).")
        }
    }

    private fun parseReportJson(
        rawText: String,
        tier: DiagnosticTier,
        modelLabel: String
    ): EmfDiagnosticReport {
        val cleaned = rawText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleaned)

        val riskRaw = json.optString("riskLevel", "MODERATE").uppercase(Locale.US)
        val risk = EmfRiskLevel.entries.firstOrNull { it.name == riskRaw } ?: EmfRiskLevel.MODERATE

        val recsJson = json.optJSONArray("recommendations")
        val recommendations = buildList {
            if (recsJson != null) {
                for (i in 0 until recsJson.length()) {
                    val item = recsJson.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.ifEmpty { listOf("Move 30 cm away to verify inverse-square falloff from the suspected source.") }

        return EmfDiagnosticReport(
            probableSource = json.optString("probableSource", "Localized Electromagnetic Source").take(140),
            confidencePercent = json.optInt("confidencePercent", 80).coerceIn(0, 100),
            riskLevel = risk,
            summary = json.optString("summary", "Magnetic flux anomaly evaluated against local baseline."),
            recommendations = recommendations.take(5),
            spaceWeatherCorrelation = json.optString("spaceWeatherCorrelation", "Quiet planetary geomagnetic baseline."),
            rfInfrastructureCorrelation = json.optString("rfInfrastructureCorrelation", "No direct low-frequency magnetic coupling from distant towers."),
            tierUsed = tier,
            modelLabel = modelLabel,
            fromCache = false
        )
    }

    private fun downscaleBitmap(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val maxDim = max(bitmap.width, bitmap.height)
        if (maxDim <= maxEdgePx) return bitmap
        val scale = maxEdgePx.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun computeFingerprint(input: EmfDiagnosticInput, forceEcoLite: Boolean): String {
        val magBucket = (input.emfMagnitudeUt / 3f).roundToInt()
        val xBucket = (input.emfX / 5f).roundToInt()
        val yBucket = (input.emfY / 5f).roundToInt()
        val zBucket = (input.emfZ / 5f).roundToInt()
        val kpBucket = ((input.spaceWeather?.kpIndex ?: 0.0f) * 2f).roundToInt()
        val towers = input.rfSummary?.nearbyTowers?.size ?: 0
        val photoSig = input.photoEvidence?.let { "${System.identityHashCode(it)}:${it.width}x${it.height}" } ?: "none"
        return "$magBucket|$xBucket|$yBucket|$zBucket|$kpBucket|$towers|$photoSig|${input.userNote.trim()}|$forceEcoLite"
    }

    private fun cacheReport(key: String, report: EmfDiagnosticReport) {
        lastCacheKey = key
        lastCacheTimestamp = System.currentTimeMillis()
        lastCachedReport = report
    }

    companion object {
        private const val TAG = "EmfAnomalyDiagnostician"
    }
}
