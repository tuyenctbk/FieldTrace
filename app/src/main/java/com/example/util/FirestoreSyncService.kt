package com.example.util

import android.content.Context
import com.example.R
import com.example.data.TracePoint
import com.example.data.TraceRepository
import com.example.data.TraceSession
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Service responsible for synchronizing Room EMF trace sessions and points to the
 * provisioned named Firestore database with strict schema parity.
 */
object FirestoreSyncService {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncTime = MutableStateFlow(0L)
    val lastSyncTime: StateFlow<Long> = _lastSyncTime.asStateFlow()

    private val _syncedSessionsCount = MutableStateFlow(0)
    val syncedSessionsCount: StateFlow<Int> = _syncedSessionsCount.asStateFlow()

    private val _syncStatusText = MutableStateFlow("Sign in with Google to sync cloud archive")
    val syncStatusText: StateFlow<String> = _syncStatusText.asStateFlow()

    fun isCloudSyncEnabled(context: Context): Boolean {
        return context.getString(R.string.firestore_database_id).isNotBlank()
    }

    private fun getDatabase(context: Context): FirebaseFirestore? {
        val databaseId = context.getString(R.string.firestore_database_id).trim()
        if (databaseId.isBlank()) return null
        return try {
            FirebaseFirestore.getInstance(databaseId)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Uploads a single session and its recorded points to Firestore using rules-compliant
     * create vs update payloads (preserving immutable createdAt and userId).
     */
    suspend fun syncSessionToFirestore(
        context: Context,
        session: TraceSession,
        points: List<TracePoint>
    ): Result<Unit> {
        val db = getDatabase(context) ?: return Result.success(Unit)
        val userId = FirebaseAuthManager.userId.value
            ?: return Result.failure(IllegalStateException("User not signed in"))

        val sessionPath = "users/$userId/sessions/${session.id}"
        return try {
            val sessionRef = db.collection("users")
                .document(userId)
                .collection("sessions")
                .document(session.id.toString())

            val existingSession = sessionRef.get().await()
            val safeName = session.name.ifBlank { "Trace Session" }.take(200)
            val safeNotes = session.notes.take(1000)

            val safeMaxEmf = session.maxEmf.toDouble().takeIf { it.isFinite() }?.coerceIn(0.0, 100000.0) ?: 0.0
            val safeAvgEmf = session.avgEmf.toDouble().takeIf { it.isFinite() }?.coerceIn(0.0, 100000.0) ?: 0.0

            if (existingSession.exists()) {
                val updateData = mapOf(
                    "name" to safeName,
                    "timestamp" to session.timestamp.coerceAtLeast(0L),
                    "maxEmf" to safeMaxEmf,
                    "avgEmf" to safeAvgEmf,
                    "notes" to safeNotes,
                    "pointsCount" to points.size.coerceIn(0, 100000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                sessionRef.update(updateData).await()
            } else {
                val createData = mapOf(
                    "id" to session.id.coerceAtLeast(0),
                    "userId" to userId,
                    "name" to safeName,
                    "timestamp" to session.timestamp.coerceAtLeast(0L),
                    "maxEmf" to safeMaxEmf,
                    "avgEmf" to safeAvgEmf,
                    "notes" to safeNotes,
                    "pointsCount" to points.size.coerceIn(0, 100000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                sessionRef.set(createData).await()
            }

            if (points.isNotEmpty()) {
                val pointsCollection = sessionRef.collection("points")
                val existingPointIds = try {
                    pointsCollection.get().await().documents.map { it.id }.toSet()
                } catch (_: Exception) {
                    emptySet()
                }

                // Commit in chunks of 400 to stay safely within Firestore's 500-write batch limit
                points.take(500).chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { pt ->
                        val docId = pt.id.toString()
                        val ptRef = pointsCollection.document(docId)
                        val safePhotoPath = pt.photoPath?.take(500)
                        val safeMag = pt.emfMagnitude.toDouble().takeIf { it.isFinite() }?.coerceIn(0.0, 100000.0) ?: 0.0
                        val safeX = pt.emfX.toDouble().takeIf { it.isFinite() }?.coerceIn(-100000.0, 100000.0) ?: 0.0
                        val safeY = pt.emfY.toDouble().takeIf { it.isFinite() }?.coerceIn(-100000.0, 100000.0) ?: 0.0
                        val safeZ = pt.emfZ.toDouble().takeIf { it.isFinite() }?.coerceIn(-100000.0, 100000.0) ?: 0.0
                        val safeLat = pt.latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 0.0
                        val safeLon = pt.longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 0.0
                        if (existingPointIds.contains(docId)) {
                            val ptUpdate = mapOf<String, Any?>(
                                "timestamp" to pt.timestamp.coerceAtLeast(0L),
                                "emfMagnitude" to safeMag,
                                "emfX" to safeX,
                                "emfY" to safeY,
                                "emfZ" to safeZ,
                                "latitude" to safeLat,
                                "longitude" to safeLon,
                                "photoPath" to safePhotoPath,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            batch.update(ptRef, ptUpdate)
                        } else {
                            val ptCreate = mapOf<String, Any?>(
                                "id" to pt.id.coerceAtLeast(0),
                                "userId" to userId,
                                "sessionId" to pt.sessionId.coerceAtLeast(0),
                                "timestamp" to pt.timestamp.coerceAtLeast(0L),
                                "emfMagnitude" to safeMag,
                                "emfX" to safeX,
                                "emfY" to safeY,
                                "emfZ" to safeZ,
                                "latitude" to safeLat,
                                "longitude" to safeLon,
                                "photoPath" to safePhotoPath,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            batch.set(ptRef, ptCreate)
                        }
                    }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, sessionPath))
        }
    }

    /**
     * Performs a full sync between Room and Firestore for the authenticated Google user.
     */
    fun performFullSync(context: Context, repository: TraceRepository) {
        val appContext = context.applicationContext
        if (!isCloudSyncEnabled(appContext)) {
            _syncStatusText.value = "Offline-first mode: cloud sync disabled"
            return
        }
        val userId = FirebaseAuthManager.userId.value ?: run {
            _syncStatusText.value = "Sign in with Google first to sync to cloud"
            return
        }

        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncStatusText.value = "Synchronizing local vault with Firestore..."

        serviceScope.launch {
            try {
                val localSessions = repository.allSessions.first()
                var synced = 0
                var failed = 0
                for (session in localSessions) {
                    val points = repository.getPointsForSession(session.id).first()
                    val result = syncSessionToFirestore(appContext, session, points)
                    if (result.isSuccess) synced++ else failed++
                }

                _syncedSessionsCount.value = synced
                _lastSyncTime.value = System.currentTimeMillis()
                _syncStatusText.value = if (failed == 0) {
                    "Synced $synced scan sessions to cloud ($userId".take(42) + ")"
                } else {
                    "Synced $synced sessions ($failed failed)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$userId/sessions")
                _syncStatusText.value = "Sync Error: ${e.localizedMessage ?: "Permission or network error"}"
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
