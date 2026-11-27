package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.RfInfrastructureSummary
import com.example.data.SpaceWeatherData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.byokPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fieldtrace_byok_settings"
)

/**
 * Centralized, model-agnostic capability tier registry.
 * Never hardcode model names inside UI screens or ViewModels.
 */
object AiModelConfig {
    // Tier 1: Primary Standard Reasoning & Multimodal Vision
    const val PRIMARY_REASONING_MODEL = "gemini-3.8-flash"

    // Tier 2: High-Efficiency Economy Lite (auto-activated at >=80% quota, 429, or Eco Lite Mode)
    const val ECONOMY_LITE_MODEL = "gemini-3.5-flash-lite"

    // Tier 3: Zero-Cost On-Device Deterministic Rule Engine
    const val LOCAL_RULE_ENGINE_ID = "fieldtrace-local-rules-v1"

    // Token & Request Hygiene Constants
    const val DEDUP_CACHE_TTL_MS = 45_000L
    const val MAX_IMAGE_EDGE_PX = 768
    const val AI_TIMEOUT_MS = 60_000L
}

enum class DiagnosticTier(val badgeLabel: String) {
    TIER_1_PRIMARY("GEMINI FLASH"),
    TIER_2_ECO_LITE("ECO LITE AI"),
    TIER_3_LOCAL_RULE_ENGINE("LOCAL ENGINE • 0 CREDITS"),
    BYOK_DIRECT("BYOK DIRECT")
}

enum class EmfRiskLevel {
    LOW,
    MODERATE,
    ELEVATED,
    HIGH
}

data class EmfDiagnosticInput(
    val emfMagnitudeUt: Float,
    val emfX: Float,
    val emfY: Float,
    val emfZ: Float,
    val peakEmfUt: Float,
    val avgEmfUt: Float,
    val varianceUt: Float,
    val warningThresholdUt: Float,
    val sensorAccuracy: Int,
    val spaceWeather: SpaceWeatherData?,
    val rfSummary: RfInfrastructureSummary?,
    val photoEvidence: Bitmap? = null,
    val userNote: String = ""
)

data class EmfDiagnosticReport(
    val probableSource: String,
    val confidencePercent: Int,
    val riskLevel: EmfRiskLevel,
    val summary: String,
    val recommendations: List<String>,
    val spaceWeatherCorrelation: String,
    val rfInfrastructureCorrelation: String,
    val tierUsed: DiagnosticTier,
    val modelLabel: String,
    val fromCache: Boolean = false,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

sealed class DiagnosticUiState {
    data object Idle : DiagnosticUiState()
    data class Analyzing(val tierLabel: String) : DiagnosticUiState()
    data class Success(val report: EmfDiagnosticReport) : DiagnosticUiState()
    data class QuotaExhausted(
        val message: String,
        val canClaimGrace: Boolean,
        val resetCountdown: String,
        val localPreviewReport: EmfDiagnosticReport
    ) : DiagnosticUiState()
    data class Error(
        val message: String,
        val fallbackReport: EmfDiagnosticReport? = null
    ) : DiagnosticUiState()
}

/**
 * Optional local BYOK (Bring Your Own Key) preference store.
 * Default path uses Firebase AI Logic + App Check with zero user key required.
 */
class ByokSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.byokPrefsDataStore

    val apiKeyFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_USER_API_KEY] ?: ""
    }

    suspend fun getApiKey(): String = apiKeyFlow.first().trim()

    suspend fun saveApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(KEY_USER_API_KEY)
            } else {
                prefs[KEY_USER_API_KEY] = cleaned
            }
        }
    }

    suspend fun clearApiKey() {
        dataStore.edit { prefs -> prefs.remove(KEY_USER_API_KEY) }
    }

    companion object {
        private val KEY_USER_API_KEY = stringPreferencesKey("byok_user_gemini_key")
    }
}
