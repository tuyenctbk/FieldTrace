package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Tracked app features governed by UsageQuotaManager.
 */
enum class UsageFeature(
    val displayName: String,
    val dailyBaseLimit: Int
) {
    EMF_SCAN("EMF Scans", 50),
    AI_ANALYSIS("AI Diagnostics", 10),
    MAPPING("Field Mapping", 20)
}

enum class QuotaSyncSource {
    LOCAL_MIRROR,
    FIRESTORE_SYNCED,
    OFFLINE_MIRROR
}

/**
 * Firestore document schema for /users/{userId}/usageQuota/daily.
 * Mirrors firestore.rules 1:1 (no is-prefixed Booleans, nullable @ServerTimestamp).
 */
@Keep
@IgnoreExtraProperties
data class UsageQuotaDocument(
    val userId: String = "",
    val dateIso: String = todayIsoDate(),
    val emfScansUsed: Int = 0,
    val aiAnalysisUsed: Int = 0,
    val mappingUsed: Int = 0,
    val bonusGraceCredits: Int = 0,
    val graceClaimed: Boolean = false,
    val ecoLiteMode: Boolean = false,
    val fallbackCascadeCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Instantaneous UI snapshot emitted by UsageQuotaManager (hydrated immediately
 * from local DataStore mirror on startup and kept in sync with Firestore).
 */
data class UsageQuotaSnapshot(
    val dateIso: String = todayIsoDate(),
    val emfScansUsed: Int = 0,
    val aiAnalysisUsed: Int = 0,
    val mappingUsed: Int = 0,
    val bonusGraceCredits: Int = 0,
    val graceClaimed: Boolean = false,
    val ecoLiteMode: Boolean = false,
    val fallbackCascadeCount: Int = 0,
    val source: QuotaSyncSource = QuotaSyncSource.LOCAL_MIRROR,
    val isCloudSynced: Boolean = false
) {
    val aiEffectiveLimit: Int
        get() = UsageFeature.AI_ANALYSIS.dailyBaseLimit + bonusGraceCredits

    val aiRemaining: Int
        get() = (aiEffectiveLimit - aiAnalysisUsed).coerceAtLeast(0)

    val aiUsageFraction: Float
        get() = if (aiEffectiveLimit > 0) {
            (aiAnalysisUsed.toFloat() / aiEffectiveLimit.toFloat()).coerceIn(0f, 1.5f)
        } else {
            1f
        }

    val isAiNearSoftLimit: Boolean
        get() = aiUsageFraction >= 0.8f && aiRemaining > 0

    val isAiExhausted: Boolean
        get() = aiRemaining <= 0

    val canClaimGraceCredits: Boolean
        get() = !graceClaimed

    val totalInteractionsToday: Int
        get() = emfScansUsed + aiAnalysisUsed + mappingUsed

    fun usedFor(feature: UsageFeature): Int = when (feature) {
        UsageFeature.EMF_SCAN -> emfScansUsed
        UsageFeature.AI_ANALYSIS -> aiAnalysisUsed
        UsageFeature.MAPPING -> mappingUsed
    }

    fun limitFor(feature: UsageFeature): Int = when (feature) {
        UsageFeature.EMF_SCAN -> UsageFeature.EMF_SCAN.dailyBaseLimit
        UsageFeature.AI_ANALYSIS -> aiEffectiveLimit
        UsageFeature.MAPPING -> UsageFeature.MAPPING.dailyBaseLimit
    }

    fun remainingFor(feature: UsageFeature): Int =
        (limitFor(feature) - usedFor(feature)).coerceAtLeast(0)

    fun rolledOverIfNeeded(currentDateIso: String = todayIsoDate()): UsageQuotaSnapshot {
        return if (dateIso != currentDateIso) {
            copy(
                dateIso = currentDateIso,
                emfScansUsed = 0,
                aiAnalysisUsed = 0,
                mappingUsed = 0,
                bonusGraceCredits = 0,
                graceClaimed = false,
                fallbackCascadeCount = 0
                // Preserve ecoLiteMode user preference across daily resets
            )
        } else {
            this
        }
    }
}

class QuotaExceededException(
    val feature: UsageFeature,
    message: String = "Daily ${feature.displayName} allowance reached."
) : Exception(message)

fun todayIsoDate(nowMillis: Long = System.currentTimeMillis()): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return formatter.format(Date(nowMillis))
}

fun formatTimeUntilMidnightReset(nowMillis: Long = System.currentTimeMillis()): String {
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val midnightCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val remainingMs = (midnightCal.timeInMillis - nowCal.timeInMillis).coerceAtLeast(60_000L)
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return "${hours}h ${minutes}m"
}
