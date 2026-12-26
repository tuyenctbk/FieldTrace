package com.example.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.example.util.FirebaseAuthManager
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

private val Context.usageQuotaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fieldtrace_usage_quota_mirror"
)

/**
 * Hybrid Quota Ledger managing per-feature counters (EMF scans, AI analysis, mapping)
 * with Firestore (/users/{userId}/usageQuota/daily) as authoritative source of truth
 * and Jetpack Preferences DataStore as an instantaneous local mirror on UI cold start.
 */
class UsageQuotaManager(
    context: Context,
    private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.usageQuotaDataStore
    private val writeMutex = Mutex()

    private val _quotaState = MutableStateFlow(UsageQuotaSnapshot())
    val quotaState: StateFlow<UsageQuotaSnapshot> = _quotaState.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private var cloudListenerJob: Job? = null
    private var authObserverJob: Job? = null

    init {
        // 1. Hydrate local DataStore mirror FIRST, then attach Firestore listener so local state
        //    cannot overwrite fresher cloud data or seed an empty cloud doc with zeroes.
        authObserverJob = externalScope.launch {
            val local = readLocalMirror().rolledOverIfNeeded()
            _quotaState.value = local
            writeLocalMirror(local)

            FirebaseAuthManager.userId.collect { uid ->
                detachCloudListener()
                if (uid != null && getDatabase() != null) {
                    attachCloudListener(uid)
                } else {
                    _quotaState.value = _quotaState.value.copy(
                        source = QuotaSyncSource.LOCAL_MIRROR,
                        isCloudSynced = false
                    )
                }
            }
        }
    }

    private fun getDatabase(): FirebaseFirestore? {
        val databaseId = appContext.getString(R.string.firestore_database_id).trim()
        if (databaseId.isBlank()) return null
        return try {
            FirebaseFirestore.getInstance(databaseId)
        } catch (_: Exception) {
            null
        }
    }

    private fun quotaDocRef(userId: String) =
        getDatabase()
            ?.collection("users")
            ?.document(userId)
            ?.collection("usageQuota")
            ?.document(DAILY_DOC_ID)

    private fun quotaDocRef(db: FirebaseFirestore, userId: String) =
        db.collection("users")
            .document(userId)
            .collection("usageQuota")
            .document(DAILY_DOC_ID)

    private fun attachCloudListener(userId: String) {
        val docRef = quotaDocRef(userId) ?: run {
            _quotaState.value = _quotaState.value.copy(
                source = QuotaSyncSource.LOCAL_MIRROR,
                isCloudSynced = false
            )
            return
        }
        val docPath = "users/$userId/usageQuota/$DAILY_DOC_ID"
        cloudListenerJob = externalScope.launch {
            try {
                docRef
                    .snapshots()
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError != null) {
                            handleFirestoreError(firestoreError, OperationType.GET, docPath)
                            _lastSyncError.value = firestoreError.localizedMessage
                            _quotaState.value = _quotaState.value.copy(
                                source = QuotaSyncSource.OFFLINE_MIRROR,
                                isCloudSynced = false
                            )
                        } else if (error is CancellationException) {
                            throw error
                        } else {
                            Log.w(TAG, "Quota listener error: ${error.message}")
                        }
                    }
                    .collect { snapshot ->
                        val today = todayIsoDate()
                        if (snapshot.exists()) {
                            val parsed = snapshot.toUsageQuotaSnapshot().rolledOverIfNeeded(today)
                            _quotaState.value = parsed.copy(
                                source = QuotaSyncSource.FIRESTORE_SYNCED,
                                isCloudSynced = true
                            )
                            _lastSyncError.value = null
                            writeLocalMirror(_quotaState.value)

                            // If the remote doc is from a prior date, roll it over atomically
                            val remoteDate = snapshot.getString("dateIso")
                            if (remoteDate != null && remoteDate != today) {
                                syncRolloverReset(userId, today)
                            }
                        } else {
                            // Initialize cloud document from current local mirror so user progress is preserved
                            initializeCloudDocument(userId, _quotaState.value.rolledOverIfNeeded(today))
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed attaching cloud quota listener: ${e.message}")
            }
        }
    }

    private fun detachCloudListener() {
        cloudListenerJob?.cancel()
        cloudListenerJob = null
    }

    private suspend fun initializeCloudDocument(userId: String, seed: UsageQuotaSnapshot) {
        val docRef = quotaDocRef(userId) ?: return
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"
        try {
            val createPayload = mapOf(
                "userId" to userId,
                "dateIso" to seed.dateIso,
                "emfScansUsed" to seed.emfScansUsed.coerceIn(0, 100000),
                "aiAnalysisUsed" to seed.aiAnalysisUsed.coerceIn(0, 10000),
                "mappingUsed" to seed.mappingUsed.coerceIn(0, 10000),
                "bonusGraceCredits" to seed.bonusGraceCredits.coerceIn(0, 30),
                "graceClaimed" to seed.graceClaimed,
                "ecoLiteMode" to seed.ecoLiteMode,
                "fallbackCascadeCount" to seed.fallbackCascadeCount.coerceIn(0, 10000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(createPayload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    private suspend fun syncRolloverReset(userId: String, today: String) {
        val docRef = quotaDocRef(userId) ?: return
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"
        try {
            docRef.update(
                mapOf(
                    "dateIso" to today,
                    "emfScansUsed" to 0,
                    "aiAnalysisUsed" to 0,
                    "mappingUsed" to 0,
                    "bonusGraceCredits" to 0,
                    "graceClaimed" to false,
                    "fallbackCascadeCount" to 0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    /**
     * Atomically consumes 1 unit of quota for the requested feature.
     * Enforces soft/hard cap for AI_ANALYSIS; updates Firestore transactionally when signed in
     * and mirrors instantaneously to local DataStore.
     */
    suspend fun consumeQuota(
        feature: UsageFeature,
        enforceLimit: Boolean = (feature == UsageFeature.AI_ANALYSIS)
    ): Result<UsageQuotaSnapshot> = writeMutex.withLock {
        val today = todayIsoDate()
        val current = _quotaState.value.rolledOverIfNeeded(today)

        if (enforceLimit && current.remainingFor(feature) <= 0) {
            return@withLock Result.failure(QuotaExceededException(feature))
        }

        val updatedLocal = when (feature) {
            UsageFeature.EMF_SCAN -> current.copy(emfScansUsed = (current.emfScansUsed + 1).coerceAtMost(100000))
            UsageFeature.AI_ANALYSIS -> current.copy(aiAnalysisUsed = (current.aiAnalysisUsed + 1).coerceAtMost(10000))
            UsageFeature.MAPPING -> current.copy(mappingUsed = (current.mappingUsed + 1).coerceAtMost(10000))
        }

        // Optimistically persist local mirror immediately
        _quotaState.value = updatedLocal
        writeLocalMirror(updatedLocal)

        val userId = FirebaseAuthManager.userId.value ?: return@withLock Result.success(updatedLocal)
        val db = getDatabase() ?: return@withLock Result.success(updatedLocal)
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"

        return@withLock try {
            val docRef = quotaDocRef(db, userId)
            val syncedSnapshot = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val base = if (snap.exists()) {
                    snap.toUsageQuotaSnapshot().rolledOverIfNeeded(today)
                } else {
                    current
                }

                if (enforceLimit && base.remainingFor(feature) <= 0) {
                    throw QuotaExceededException(feature)
                }

                val next = when (feature) {
                    UsageFeature.EMF_SCAN -> base.copy(emfScansUsed = (base.emfScansUsed + 1).coerceAtMost(100000))
                    UsageFeature.AI_ANALYSIS -> base.copy(aiAnalysisUsed = (base.aiAnalysisUsed + 1).coerceAtMost(10000))
                    UsageFeature.MAPPING -> base.copy(mappingUsed = (base.mappingUsed + 1).coerceAtMost(10000))
                }

                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "dateIso" to next.dateIso,
                            "emfScansUsed" to next.emfScansUsed,
                            "aiAnalysisUsed" to next.aiAnalysisUsed,
                            "mappingUsed" to next.mappingUsed,
                            "bonusGraceCredits" to next.bonusGraceCredits,
                            "graceClaimed" to next.graceClaimed,
                            "ecoLiteMode" to next.ecoLiteMode,
                            "fallbackCascadeCount" to next.fallbackCascadeCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to userId,
                            "dateIso" to next.dateIso,
                            "emfScansUsed" to next.emfScansUsed,
                            "aiAnalysisUsed" to next.aiAnalysisUsed,
                            "mappingUsed" to next.mappingUsed,
                            "bonusGraceCredits" to next.bonusGraceCredits,
                            "graceClaimed" to next.graceClaimed,
                            "ecoLiteMode" to next.ecoLiteMode,
                            "fallbackCascadeCount" to next.fallbackCascadeCount,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                next.copy(source = QuotaSyncSource.FIRESTORE_SYNCED, isCloudSynced = true)
            }.await()

            _quotaState.value = syncedSnapshot
            writeLocalMirror(syncedSnapshot)
            Result.success(syncedSnapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val quotaErr = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<QuotaExceededException>()
                .firstOrNull()
            if (quotaErr != null) {
                _quotaState.value = current
                writeLocalMirror(current)
                return@withLock Result.failure(quotaErr)
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            // Keep local mirror updated offline so UX remains smooth
            val offline = updatedLocal.copy(source = QuotaSyncSource.OFFLINE_MIRROR, isCloudSynced = false)
            _quotaState.value = offline
            writeLocalMirror(offline)
            Result.success(offline)
        }
    }

    /**
     * Atomic refund so transient timeouts or API errors never waste user free-tier credits.
     */
    suspend fun refundQuota(feature: UsageFeature): Result<Unit> = writeMutex.withLock {
        val today = todayIsoDate()
        val current = _quotaState.value.rolledOverIfNeeded(today)
        val refunded = when (feature) {
            UsageFeature.EMF_SCAN -> current.copy(emfScansUsed = (current.emfScansUsed - 1).coerceAtLeast(0))
            UsageFeature.AI_ANALYSIS -> current.copy(aiAnalysisUsed = (current.aiAnalysisUsed - 1).coerceAtLeast(0))
            UsageFeature.MAPPING -> current.copy(mappingUsed = (current.mappingUsed - 1).coerceAtLeast(0))
        }

        _quotaState.value = refunded
        writeLocalMirror(refunded)

        val userId = FirebaseAuthManager.userId.value ?: return@withLock Result.success(Unit)
        val db = getDatabase() ?: return@withLock Result.success(Unit)
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"

        return@withLock try {
            val docRef = quotaDocRef(db, userId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val base = snap.toUsageQuotaSnapshot().rolledOverIfNeeded(today)
                    val next = when (feature) {
                        UsageFeature.EMF_SCAN -> base.copy(emfScansUsed = (base.emfScansUsed - 1).coerceAtLeast(0))
                        UsageFeature.AI_ANALYSIS -> base.copy(aiAnalysisUsed = (base.aiAnalysisUsed - 1).coerceAtLeast(0))
                        UsageFeature.MAPPING -> base.copy(mappingUsed = (base.mappingUsed - 1).coerceAtLeast(0))
                    }
                    tx.update(
                        docRef,
                        mapOf(
                            "dateIso" to next.dateIso,
                            "emfScansUsed" to next.emfScansUsed,
                            "aiAnalysisUsed" to next.aiAnalysisUsed,
                            "mappingUsed" to next.mappingUsed,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Grants one-time daily +3 Free Grace Credits so mid-task users are never trapped.
     */
    suspend fun claimGraceCredits(): Result<UsageQuotaSnapshot> = writeMutex.withLock {
        val today = todayIsoDate()
        val current = _quotaState.value.rolledOverIfNeeded(today)
        if (current.graceClaimed) {
            return@withLock Result.failure(IllegalStateException("Daily grace credits already claimed."))
        }

        val granted = current.copy(
            bonusGraceCredits = (current.bonusGraceCredits + DAILY_GRACE_GRANT).coerceAtMost(30),
            graceClaimed = true
        )
        _quotaState.value = granted
        writeLocalMirror(granted)

        val userId = FirebaseAuthManager.userId.value ?: return@withLock Result.success(granted)
        val db = getDatabase() ?: return@withLock Result.success(granted)
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"

        return@withLock try {
            val docRef = quotaDocRef(db, userId)
            val synced = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val base = if (snap.exists()) snap.toUsageQuotaSnapshot().rolledOverIfNeeded(today) else current
                if (base.graceClaimed) {
                    throw IllegalStateException("Daily grace credits already claimed.")
                }
                val next = base.copy(
                    bonusGraceCredits = (base.bonusGraceCredits + DAILY_GRACE_GRANT).coerceAtMost(30),
                    graceClaimed = true
                )
                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "dateIso" to next.dateIso,
                            "bonusGraceCredits" to next.bonusGraceCredits,
                            "graceClaimed" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to userId,
                            "dateIso" to next.dateIso,
                            "emfScansUsed" to next.emfScansUsed,
                            "aiAnalysisUsed" to next.aiAnalysisUsed,
                            "mappingUsed" to next.mappingUsed,
                            "bonusGraceCredits" to next.bonusGraceCredits,
                            "graceClaimed" to true,
                            "ecoLiteMode" to next.ecoLiteMode,
                            "fallbackCascadeCount" to next.fallbackCascadeCount,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                next.copy(source = QuotaSyncSource.FIRESTORE_SYNCED, isCloudSynced = true)
            }.await()
            _quotaState.value = synced
            writeLocalMirror(synced)
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val alreadyClaimedErr = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<IllegalStateException>()
                .firstOrNull { it.message?.contains("already claimed", ignoreCase = true) == true }
            if (alreadyClaimedErr != null) {
                _quotaState.value = current.copy(graceClaimed = true)
                writeLocalMirror(_quotaState.value)
                return@withLock Result.failure(alreadyClaimedErr)
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.success(granted)
        }
    }

    /**
     * Toggles Eco Lite Mode (preserved across daily rollover resets).
     */
    suspend fun setEcoLiteMode(enabled: Boolean): Result<Unit> = writeMutex.withLock {
        val today = todayIsoDate()
        val updated = _quotaState.value.rolledOverIfNeeded(today).copy(ecoLiteMode = enabled)
        _quotaState.value = updated
        writeLocalMirror(updated)

        val userId = FirebaseAuthManager.userId.value ?: return@withLock Result.success(Unit)
        val docRef = quotaDocRef(userId) ?: return@withLock Result.success(Unit)
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"

        return@withLock try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "ecoLiteMode" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                initializeCloudDocument(userId, updated)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Records an automatic fallback cascade event (Tier 1 -> Tier 2 or Tier 3).
     */
    suspend fun recordFallbackCascade(): Result<Unit> = writeMutex.withLock {
        val today = todayIsoDate()
        val current = _quotaState.value.rolledOverIfNeeded(today)
        val updated = current.copy(fallbackCascadeCount = (current.fallbackCascadeCount + 1).coerceAtMost(10000))
        _quotaState.value = updated
        writeLocalMirror(updated)

        val userId = FirebaseAuthManager.userId.value ?: return@withLock Result.success(Unit)
        val docRef = quotaDocRef(userId) ?: return@withLock Result.success(Unit)
        val path = "users/$userId/usageQuota/$DAILY_DOC_ID"

        return@withLock try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "fallbackCascadeCount" to updated.fallbackCascadeCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                initializeCloudDocument(userId, updated)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun shouldPreferEcoLite(): Boolean {
        val snap = _quotaState.value.rolledOverIfNeeded()
        return snap.ecoLiteMode || snap.aiUsageFraction >= 0.8f
    }

    fun dispose() {
        detachCloudListener()
        authObserverJob?.cancel()
    }

    private suspend fun readLocalMirror(): UsageQuotaSnapshot {
        val prefs = dataStore.data.first()
        return UsageQuotaSnapshot(
            dateIso = prefs[KEY_DATE_ISO] ?: todayIsoDate(),
            emfScansUsed = prefs[KEY_EMF_SCANS_USED] ?: 0,
            aiAnalysisUsed = prefs[KEY_AI_ANALYSIS_USED] ?: 0,
            mappingUsed = prefs[KEY_MAPPING_USED] ?: 0,
            bonusGraceCredits = prefs[KEY_BONUS_GRACE_CREDITS] ?: 0,
            graceClaimed = prefs[KEY_GRACE_CLAIMED] ?: false,
            ecoLiteMode = prefs[KEY_ECO_LITE_MODE] ?: false,
            fallbackCascadeCount = prefs[KEY_FALLBACK_CASCADE_COUNT] ?: 0,
            source = QuotaSyncSource.LOCAL_MIRROR,
            isCloudSynced = false
        )
    }

    private suspend fun writeLocalMirror(snapshot: UsageQuotaSnapshot) {
        dataStore.edit { prefs ->
            prefs[KEY_DATE_ISO] = snapshot.dateIso
            prefs[KEY_EMF_SCANS_USED] = snapshot.emfScansUsed
            prefs[KEY_AI_ANALYSIS_USED] = snapshot.aiAnalysisUsed
            prefs[KEY_MAPPING_USED] = snapshot.mappingUsed
            prefs[KEY_BONUS_GRACE_CREDITS] = snapshot.bonusGraceCredits
            prefs[KEY_GRACE_CLAIMED] = snapshot.graceClaimed
            prefs[KEY_ECO_LITE_MODE] = snapshot.ecoLiteMode
            prefs[KEY_FALLBACK_CASCADE_COUNT] = snapshot.fallbackCascadeCount
        }
    }

    private fun DocumentSnapshot.toUsageQuotaSnapshot(): UsageQuotaSnapshot {
        val doc = toObject(
            UsageQuotaDocument::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        return if (doc != null) {
            UsageQuotaSnapshot(
                dateIso = doc.dateIso.ifBlank { todayIsoDate() },
                emfScansUsed = doc.emfScansUsed.coerceAtLeast(0),
                aiAnalysisUsed = doc.aiAnalysisUsed.coerceAtLeast(0),
                mappingUsed = doc.mappingUsed.coerceAtLeast(0),
                bonusGraceCredits = doc.bonusGraceCredits.coerceAtLeast(0),
                graceClaimed = doc.graceClaimed,
                ecoLiteMode = doc.ecoLiteMode,
                fallbackCascadeCount = doc.fallbackCascadeCount.coerceAtLeast(0),
                source = QuotaSyncSource.FIRESTORE_SYNCED,
                isCloudSynced = true
            )
        } else {
            UsageQuotaSnapshot()
        }
    }

    companion object {
        private const val TAG = "UsageQuotaManager"
        const val DAILY_DOC_ID = "daily"
        const val DAILY_GRACE_GRANT = 3

        private val KEY_DATE_ISO = stringPreferencesKey("quota_date_iso")
        private val KEY_EMF_SCANS_USED = intPreferencesKey("quota_emf_scans_used")
        private val KEY_AI_ANALYSIS_USED = intPreferencesKey("quota_ai_analysis_used")
        private val KEY_MAPPING_USED = intPreferencesKey("quota_mapping_used")
        private val KEY_BONUS_GRACE_CREDITS = intPreferencesKey("quota_bonus_grace_credits")
        private val KEY_GRACE_CLAIMED = booleanPreferencesKey("quota_grace_claimed")
        private val KEY_ECO_LITE_MODE = booleanPreferencesKey("quota_eco_lite_mode")
        private val KEY_FALLBACK_CASCADE_COUNT = intPreferencesKey("quota_fallback_cascade_count")
    }
}
