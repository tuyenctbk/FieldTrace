package com.example.sensor

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import kotlinx.coroutines.flow.firstOrNull
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker that synchronizes the latest captured EMF reading
 * from local Room storage (ScanHistory / TraceSession) and live preferences
 * into the Home Screen widget and triggers an AppWidgetManager update.
 */
class EmfWidgetUpdateWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val database = AppDatabase.getDatabase(applicationContext)

            val latestScan = database.scanHistoryDao().getRecentScans().firstOrNull()?.firstOrNull()
            val latestSession = database.traceDao().getAllSessions().firstOrNull()?.firstOrNull()

            val storedTimestamp = prefs.getLong(KEY_LAST_TIMESTAMP, 0L)
            val storedLastEmf = prefs.getFloat(KEY_LAST_EMF, 0f)
            val storedPeakEmf = prefs.getFloat(KEY_PEAK_EMF, 0f)

            var bestEmf = storedLastEmf
            var bestPeak = maxOf(storedPeakEmf, storedLastEmf)
            var bestTimestamp = storedTimestamp

            if (latestScan != null && (latestScan.timestamp >= bestTimestamp || bestEmf <= 0f)) {
                bestEmf = latestScan.emfMagnitudeUt
                bestPeak = maxOf(bestPeak, latestScan.peakEmfUt, latestScan.emfMagnitudeUt)
                bestTimestamp = maxOf(bestTimestamp, latestScan.timestamp)
            }

            if (latestSession != null && (latestSession.timestamp > bestTimestamp || bestEmf <= 0f)) {
                val sessionReading = if (latestSession.avgEmf > 0f) latestSession.avgEmf else latestSession.maxEmf
                if (sessionReading > 0f) {
                    bestEmf = sessionReading
                    bestPeak = maxOf(bestPeak, latestSession.maxEmf, sessionReading)
                    bestTimestamp = maxOf(bestTimestamp, latestSession.timestamp)
                }
            }

            prefs.edit()
                .putFloat(KEY_LAST_EMF, bestEmf)
                .putFloat(KEY_PEAK_EMF, bestPeak)
                .putLong(KEY_LAST_TIMESTAMP, if (bestTimestamp > 0L) bestTimestamp else System.currentTimeMillis())
                .apply()

            EmfWidgetProvider.refreshAllWidgets(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update EMF widget via WorkManager: ${e.message}", e)
            EmfWidgetProvider.refreshAllWidgets(applicationContext)
            Result.success()
        }
    }

    companion object {
        private const val TAG = "EmfWidgetUpdateWorker"
        const val UNIQUE_PERIODIC_WORK_NAME = "FieldTraceEmfWidgetPeriodicUpdateWork"
        const val PREFS_NAME = "fieldtrace_prefs"
        const val KEY_LAST_EMF = "widget_last_emf"
        const val KEY_PEAK_EMF = "widget_peak_emf"
        const val KEY_LAST_TIMESTAMP = "widget_last_timestamp"

        /**
         * Enqueues a 15-minute PeriodicWorkRequest to keep the Home Screen widget
         * up to date via WorkManager.
         */
        fun schedulePeriodicUpdates(context: Context) {
            try {
                val periodicRequest = PeriodicWorkRequestBuilder<EmfWidgetUpdateWorker>(
                    15,
                    TimeUnit.MINUTES
                ).addTag(UNIQUE_PERIODIC_WORK_NAME)
                    .build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicRequest
                )
            } catch (e: Exception) {
                Log.w(TAG, "WorkManager not initialized or unavailable: ${e.message}")
            }
        }

        /**
         * Enqueues an immediate one-time WorkManager refresh alongside periodic updates.
         */
        fun enqueueImmediateUpdate(context: Context) {
            try {
                val immediateRequest = OneTimeWorkRequestBuilder<EmfWidgetUpdateWorker>()
                    .build()
                WorkManager.getInstance(context).enqueue(immediateRequest)
            } catch (e: Exception) {
                Log.w(TAG, "WorkManager immediate update skipped: ${e.message}")
                EmfWidgetProvider.refreshAllWidgets(context)
            }
        }
    }
}
