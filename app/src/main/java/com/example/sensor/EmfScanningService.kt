package com.example.sensor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

class EmfScanningService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var magnetometer: Sensor? = null
    private var maxEmf = 0f
    private val audioPlayer = EmfAudioPlayer()
    private var isAudioEnabled = true

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = createNotification()
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            e.printStackTrace()
            _isRunning.value = false
            saveScanState(false, maxEmf)
            updateAllWidgets()
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        maxEmf = 0f
        isAudioEnabled = intent?.getBooleanExtra(EXTRA_ENABLE_AUDIO, true) ?: true
        saveScanState(true, 0f)

        if (isAudioEnabled) {
            audioPlayer.setSonificationEnabled(true)
            audioPlayer.start()
        } else {
            audioPlayer.setSonificationEnabled(false)
        }

        sensorManager.unregisterListener(this)
        magnetometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }

        updateAllWidgets()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        _isRunning.value = false
        sensorManager.unregisterListener(this)
        audioPlayer.stop()
        saveScanState(false, maxEmf)
        updateAllWidgets()
        super.onDestroy()
    }

    private var lastWidgetPushTimeMs = 0L

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_MAGNETIC_FIELD) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()

        val isNewPeak = magnitude > maxEmf
        if (isNewPeak) {
            maxEmf = magnitude
        }

        if (isNewPeak || now - lastWidgetPushTimeMs >= 2000L) {
            lastWidgetPushTimeMs = now
            saveScanState(true, maxEmf, magnitude)
            updateAllWidgets()
        }

        if (isAudioEnabled) {
            audioPlayer.updateSound(magnitude, isMuted = false, warningThreshold = 80f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun saveScanState(active: Boolean, peakValue: Float, lastEmfValue: Float = peakValue) {
        val prefs = getSharedPreferences(EmfWidgetUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putBoolean("is_widget_scanning", active)
            if (lastEmfValue > 0f) {
                putFloat(EmfWidgetUpdateWorker.KEY_LAST_EMF, lastEmfValue)
                putLong(EmfWidgetUpdateWorker.KEY_LAST_TIMESTAMP, System.currentTimeMillis())
            }
            if (peakValue > 0f) {
                val existingPeak = prefs.getFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, 0f)
                putFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, maxOf(existingPeak, peakValue))
            }
            apply()
        }
    }

    private fun updateAllWidgets() {
        EmfWidgetProvider.refreshAllWidgets(applicationContext)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.service_channel_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.service_notif_title))
            .setContentText(getString(R.string.service_notif_text))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val EXTRA_ENABLE_AUDIO = "extra_enable_audio"
        private const val CHANNEL_ID = "emf_background_scanning_channel"
        private const val NOTIFICATION_ID = 2026

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
