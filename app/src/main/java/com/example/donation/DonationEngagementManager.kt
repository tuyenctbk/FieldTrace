package com.example.donation

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.donationEngagementDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fieldtrace_donation_engagement"
)

data class DonationEngagementState(
    val firstInstallAtMillis: Long = 0L,
    val appLaunchCount: Int = 0,
    val successfulOpsCount: Int = 0,
    val lastBannerDismissedAtMillis: Long = 0L,
    val lastAutoPromptAtMillis: Long = 0L,
    val lastMilestoneShown: Int = 0,
    val isActiveSupporter: Boolean = false,
    val shouldShowHomeCompactBanner: Boolean = false,
    val pendingAutoPrompt: Boolean = false,
    val pendingMilestoneCount: Int? = null,
    val postOpSuccessMessage: String? = null
)

/**
 * Smart non-intrusive engagement engine governing when and where donation prompts appear.
 *
 * Safeguards:
 *  - NEVER shows prompts on app launch for new or casual users.
 *  - Home compact banner requires >=3 successful ops, >=3 launches, >=2 days since install,
 *    and enforces a 14-day cooldown after dismissal via "X".
 *  - Smart auto-prompt triggers ONLY after a completed core operation once >=7 ops & >=2 days
 *    since install, with a strict 30-day cooldown.
 *  - Milestones (10, 25, 50 ops) show at most once each right after completing the task.
 *  - Active Supporters have ALL banners, auto-prompts, and nudges permanently disabled.
 */
class DonationEngagementManager(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val dataStore = context.applicationContext.donationEngagementDataStore

    private val _state = MutableStateFlow(DonationEngagementState())
    val state: StateFlow<DonationEngagementState> = _state.asStateFlow()

    init {
        scope.launch {
            recordAppLaunchInternal()
        }
    }

    private suspend fun recordAppLaunchInternal() {
        val now = System.currentTimeMillis()
        val prefs = dataStore.edit { p ->
            if (p[KEY_FIRST_INSTALL_AT] == null) {
                p[KEY_FIRST_INSTALL_AT] = now
            }
            p[KEY_LAUNCH_COUNT] = (p[KEY_LAUNCH_COUNT] ?: 0) + 1
        }
        publishState(prefs, now)
    }

    /**
     * Records a completed, high-value core operation (trace saved, file exported,
     * calibration completed, or AI diagnostic finished) and evaluates satisfaction triggers.
     */
    fun recordSuccessfulOperation(operationSummary: String? = null) {
        scope.launch {
            val now = System.currentTimeMillis()
            var triggerAutoPrompt = false
            var triggerMilestone: Int? = null
            var showPostOpCard = false

            val prefs = dataStore.edit { p ->
                val firstInstall = p[KEY_FIRST_INSTALL_AT] ?: now.also { p[KEY_FIRST_INSTALL_AT] = it }
                val newOps = (p[KEY_SUCCESSFUL_OPS] ?: 0) + 1
                p[KEY_SUCCESSFUL_OPS] = newOps

                val isSupporter = p[KEY_IS_ACTIVE_SUPPORTER] ?: false
                if (!isSupporter) {
                    val daysSinceInstall = (now - firstInstall) / MILLIS_PER_DAY
                    val lastAutoPrompt = p[KEY_LAST_AUTO_PROMPT_AT] ?: 0L
                    val lastMilestone = p[KEY_LAST_MILESTONE_SHOWN] ?: 0

                    // Milestone check (10, 25, 50 completed core operations)
                    val hitMilestone = MILESTONES.firstOrNull { it == newOps && it > lastMilestone }
                    if (hitMilestone != null) {
                        p[KEY_LAST_MILESTONE_SHOWN] = hitMilestone
                        triggerMilestone = hitMilestone
                    } else if (
                        newOps >= MIN_OPS_FOR_AUTO_PROMPT &&
                        daysSinceInstall >= MIN_DAYS_SINCE_INSTALL &&
                        (now - lastAutoPrompt) >= AUTO_PROMPT_COOLDOWN_MS
                    ) {
                        // Smart auto-prompt after >=7 successful ops + >=2 days + 30-day cooldown
                        p[KEY_LAST_AUTO_PROMPT_AT] = now
                        triggerAutoPrompt = true
                    } else if (operationSummary != null && newOps >= 2) {
                        // Subtle post-operation Value Realization Moment card
                        showPostOpCard = true
                    }
                }
            }

            publishState(
                prefs = prefs,
                now = now,
                pendingAutoPrompt = triggerAutoPrompt,
                pendingMilestoneCount = triggerMilestone,
                postOpMessage = if (showPostOpCard) operationSummary else null
            )
        }
    }

    /**
     * Dismisses the home compact banner and silences it for 14 days.
     */
    fun dismissHomeBanner() {
        scope.launch {
            val now = System.currentTimeMillis()
            val prefs = dataStore.edit { p ->
                p[KEY_LAST_BANNER_DISMISSED_AT] = now
            }
            publishState(prefs, now)
        }
    }

    fun consumeAutoPrompt() {
        _state.value = _state.value.copy(pendingAutoPrompt = false)
    }

    fun dismissMilestone() {
        _state.value = _state.value.copy(pendingMilestoneCount = null)
    }

    fun dismissPostOpSuccessCard() {
        _state.value = _state.value.copy(postOpSuccessMessage = null)
    }

    /**
     * Marks user permanently as an Active Supporter, immediately disabling all
     * donation banners, auto-prompts, and milestone nudges.
     */
    fun markAsActiveSupporter() {
        scope.launch {
            val now = System.currentTimeMillis()
            val prefs = dataStore.edit { p ->
                p[KEY_IS_ACTIVE_SUPPORTER] = true
            }
            publishState(
                prefs = prefs,
                now = now,
                pendingAutoPrompt = false,
                pendingMilestoneCount = null,
                postOpMessage = null
            )
        }
    }

    suspend fun isSupporterNow(): Boolean {
        return dataStore.data.first()[KEY_IS_ACTIVE_SUPPORTER] ?: false
    }

    private fun publishState(
        prefs: Preferences,
        now: Long,
        pendingAutoPrompt: Boolean = _state.value.pendingAutoPrompt,
        pendingMilestoneCount: Int? = _state.value.pendingMilestoneCount,
        postOpMessage: String? = _state.value.postOpSuccessMessage
    ) {
        val firstInstall = prefs[KEY_FIRST_INSTALL_AT] ?: now
        val launches = prefs[KEY_LAUNCH_COUNT] ?: 0
        val ops = prefs[KEY_SUCCESSFUL_OPS] ?: 0
        val lastBannerDismissed = prefs[KEY_LAST_BANNER_DISMISSED_AT] ?: 0L
        val lastAutoPrompt = prefs[KEY_LAST_AUTO_PROMPT_AT] ?: 0L
        val lastMilestone = prefs[KEY_LAST_MILESTONE_SHOWN] ?: 0
        val isSupporter = prefs[KEY_IS_ACTIVE_SUPPORTER] ?: false

        val daysSinceInstall = (now - firstInstall) / MILLIS_PER_DAY
        val bannerCooldownElapsed = (now - lastBannerDismissed) >= BANNER_COOLDOWN_MS

        val showBanner = !isSupporter &&
            ops >= MIN_OPS_FOR_BANNER &&
            launches >= MIN_LAUNCHES_FOR_BANNER &&
            daysSinceInstall >= MIN_DAYS_SINCE_INSTALL &&
            bannerCooldownElapsed

        _state.value = DonationEngagementState(
            firstInstallAtMillis = firstInstall,
            appLaunchCount = launches,
            successfulOpsCount = ops,
            lastBannerDismissedAtMillis = lastBannerDismissed,
            lastAutoPromptAtMillis = lastAutoPrompt,
            lastMilestoneShown = lastMilestone,
            isActiveSupporter = isSupporter,
            shouldShowHomeCompactBanner = showBanner,
            pendingAutoPrompt = if (isSupporter) false else pendingAutoPrompt,
            pendingMilestoneCount = if (isSupporter) null else pendingMilestoneCount,
            postOpSuccessMessage = if (isSupporter) null else postOpMessage
        )
    }

    companion object {
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private const val MIN_DAYS_SINCE_INSTALL = 2L
        private const val MIN_OPS_FOR_BANNER = 3
        private const val MIN_LAUNCHES_FOR_BANNER = 3
        private const val MIN_OPS_FOR_AUTO_PROMPT = 7
        private const val BANNER_COOLDOWN_MS = 14L * MILLIS_PER_DAY
        private const val AUTO_PROMPT_COOLDOWN_MS = 30L * MILLIS_PER_DAY
        private val MILESTONES = listOf(10, 25, 50)

        private val KEY_FIRST_INSTALL_AT = longPreferencesKey("donation_first_install_at")
        private val KEY_LAUNCH_COUNT = intPreferencesKey("donation_launch_count")
        private val KEY_SUCCESSFUL_OPS = intPreferencesKey("donation_successful_ops")
        private val KEY_LAST_BANNER_DISMISSED_AT = longPreferencesKey("donation_last_banner_dismissed")
        private val KEY_LAST_AUTO_PROMPT_AT = longPreferencesKey("donation_last_auto_prompt")
        private val KEY_LAST_MILESTONE_SHOWN = intPreferencesKey("donation_last_milestone_shown")
        private val KEY_IS_ACTIVE_SUPPORTER = booleanPreferencesKey("donation_is_active_supporter")
    }
}
