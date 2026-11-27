package com.example.sensor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class EmfWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        EmfWidgetUpdateWorker.schedulePeriodicUpdates(context)
        EmfWidgetUpdateWorker.enqueueImmediateUpdate(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        EmfWidgetUpdateWorker.schedulePeriodicUpdates(context)
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_SCAN -> {
                val prefs = context.getSharedPreferences(EmfWidgetUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
                val isScanning = prefs.getBoolean("is_widget_scanning", false)

                val serviceIntent = Intent(context, EmfScanningService::class.java)
                if (isScanning) {
                    context.stopService(serviceIntent)
                    prefs.edit().putBoolean("is_widget_scanning", false).apply()
                } else {
                    try {
                        ContextCompat.startForegroundService(context, serviceIntent)
                        prefs.edit().putBoolean("is_widget_scanning", true).apply()
                    } catch (e: Exception) {
                        e.printStackTrace()
                        prefs.edit().putBoolean("is_widget_scanning", false).apply()
                    }
                }

                refreshAllWidgets(context)
            }
            ACTION_REFRESH_WIDGET -> {
                refreshAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_SCAN = "com.example.sensor.ACTION_TOGGLE_SCAN"
        const val ACTION_REFRESH_WIDGET = "com.example.sensor.ACTION_REFRESH_WIDGET"
        const val ACTION_QUICK_SCAN = "com.example.sensor.ACTION_QUICK_SCAN"
        const val EXTRA_QUICK_SCAN = "extra_launch_quick_scan"

        /**
         * Persists the latest captured EMF reading and triggers an immediate widget update.
         */
        fun recordCapturedEmfReading(
            context: Context,
            lastEmfUt: Float,
            peakEmfUt: Float = lastEmfUt,
            timestampMs: Long = System.currentTimeMillis()
        ) {
            val prefs = context.getSharedPreferences(EmfWidgetUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
            val existingPeak = prefs.getFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, 0f)
            val resolvedPeak = maxOf(existingPeak, peakEmfUt, lastEmfUt)
            prefs.edit()
                .putFloat(EmfWidgetUpdateWorker.KEY_LAST_EMF, lastEmfUt)
                .putFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, resolvedPeak)
                .putLong(EmfWidgetUpdateWorker.KEY_LAST_TIMESTAMP, timestampMs)
                .apply()
            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, EmfWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(component)
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val prefs = context.getSharedPreferences(EmfWidgetUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
            val isScanning = prefs.getBoolean("is_widget_scanning", false)
            val peakValue = prefs.getFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, 0f)
            val lastCaptured = prefs.getFloat(EmfWidgetUpdateWorker.KEY_LAST_EMF, peakValue)
            val displayEmf = if (lastCaptured > 0f) lastCaptured else peakValue
            val displayPeak = maxOf(peakValue, displayEmf)

            val views = RemoteViews(context.packageName, R.layout.emf_widget_layout)

            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_title))
            views.setTextViewText(R.id.widget_peak_label, context.getString(R.string.widget_last_reading))
            views.setTextViewText(R.id.widget_peak_value, context.getString(R.string.widget_peak_fmt, displayEmf))
            views.setTextViewText(R.id.widget_quick_scan_button, context.getString(R.string.widget_quick_scan))

            val (severityLabel, severityColor) = when {
                displayEmf >= 80f -> context.getString(R.string.status_strong) to Color.parseColor("#EF4444")
                displayEmf >= 35f -> context.getString(R.string.status_elevated) to Color.parseColor("#F59E0B")
                else -> context.getString(R.string.status_ambient) to Color.parseColor("#10B981")
            }

            views.setTextViewText(
                R.id.widget_last_meta,
                context.getString(R.string.widget_updated_fmt, displayPeak, severityLabel)
            )
            views.setTextColor(R.id.widget_last_meta, severityColor)

            if (isScanning) {
                views.setTextViewText(R.id.widget_status, context.getString(R.string.widget_scan_active))
                views.setTextColor(R.id.widget_status, Color.parseColor("#10B981"))
                views.setTextViewText(R.id.widget_toggle_button, context.getString(R.string.widget_btn_stop))
            } else {
                views.setTextViewText(R.id.widget_status, context.getString(R.string.widget_scan_inactive))
                views.setTextColor(R.id.widget_status, Color.parseColor("#94A3B8"))
                views.setTextViewText(R.id.widget_toggle_button, context.getString(R.string.widget_btn_start))
            }

            val toggleIntent = Intent(context, EmfWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_SCAN
            }
            val togglePendingIntent = PendingIntent.getBroadcast(
                context,
                1001,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_button, togglePendingIntent)

            val quickScanIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_QUICK_SCAN
                putExtra(EXTRA_QUICK_SCAN, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val quickScanPendingIntent = PendingIntent.getActivity(
                context,
                1002,
                quickScanIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_quick_scan_button, quickScanPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_root_container, quickScanPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_title, quickScanPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_peak_value, quickScanPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
