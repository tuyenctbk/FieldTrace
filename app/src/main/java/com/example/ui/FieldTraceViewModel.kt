package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.location.Location
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ByokSettingsStore
import com.example.ai.DiagnosticUiState
import com.example.ai.EmfAnomalyDiagnostician
import com.example.ai.EmfDiagnosticInput
import com.example.ai.EmfDiagnosticReport
import com.example.ai.LocalEmfDiagnosticEngine
import com.example.data.AppDatabase
import com.example.data.CellTowerRepository
import com.example.data.EmfUnit
import com.example.data.LiveSpatialEmfSample
import com.example.data.RfInfrastructureSummary
import com.example.data.ScanHistoryEntity
import com.example.data.ScanHistoryRepository
import com.example.data.SpaceWeatherData
import com.example.data.SpaceWeatherRepository
import com.example.data.TracePoint
import com.example.data.TraceRepository
import com.example.data.TraceSession
import com.example.data.UsageFeature
import com.example.data.UsageQuotaManager
import com.example.data.UsageQuotaSnapshot
import com.example.donation.DonationEngagementManager
import com.example.donation.DonationEngagementState
import com.example.donation.GooglePlayBillingManager
import com.example.sensor.EmfAudioPlayer
import com.example.sensor.EmfScanningService
import com.example.sensor.EmfVibrationManager
import com.example.sensor.EmfWidgetProvider
import com.example.sensor.EmfWidgetUpdateWorker
import com.example.sensor.LocationTracker
import com.example.sensor.MagnetometerSample
import com.example.sensor.MagnetometerSensorManager
import com.example.sensor.VibrationPattern
import com.example.sensor.WaveformType
import com.example.util.FirebaseManager
import com.example.util.PhotoEvidenceManager
import com.example.util.ReviewPromptManager
import com.example.util.UpdateCheckerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

class FieldTraceViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    val repository = TraceRepository(db.traceDao())
    val scanHistoryRepository = ScanHistoryRepository(db.scanHistoryDao())

    private val locationTracker = LocationTracker(application)
    private val audioPlayer = EmfAudioPlayer()
    val sensorService = MagnetometerSensorManager(application)

    // Calibration Flow Exposures
    val isCalibrating: StateFlow<Boolean> = sensorService.isCalibrating
    val calibrationProgress: StateFlow<Float> = sensorService.calibrationProgress
    val isCalibrated: StateFlow<Boolean> = sensorService.isCalibrated
    val needsCalibration: StateFlow<Boolean> = sensorService.needsCalibration
    val calibrationReason: StateFlow<String?> = sensorService.calibrationReason
    val xCoverage: StateFlow<Float> = sensorService.xCoverage
    val yCoverage: StateFlow<Float> = sensorService.yCoverage
    val zCoverage: StateFlow<Float> = sensorService.zCoverage
    val pitch: StateFlow<Float> = sensorService.pitch
    val roll: StateFlow<Float> = sensorService.roll
    val rawMagnitude: StateFlow<Float> = sensorService.rawMagnitude
    val biasX: StateFlow<Float> = sensorService.biasX
    val biasY: StateFlow<Float> = sensorService.biasY
    val biasZ: StateFlow<Float> = sensorService.biasZ

    // Real-time sensor state (single-source-of-truth from sensorService)
    val emfX: StateFlow<Float> = sensorService.normX
    val emfY: StateFlow<Float> = sensorService.normY
    val emfZ: StateFlow<Float> = sensorService.normZ
    val emfMagnitude: StateFlow<Float> = sensorService.normMagnitude
    val sensorAccuracy: StateFlow<Int> = sensorService.accuracy

    // Oscilloscope history
    private val _history = MutableStateFlow<List<Float>>(emptyList())
    val history: StateFlow<List<Float>> = _history.asStateFlow()

    private val _historyX = MutableStateFlow<List<Float>>(emptyList())
    val historyX: StateFlow<List<Float>> = _historyX.asStateFlow()

    private val _historyY = MutableStateFlow<List<Float>>(emptyList())
    val historyY: StateFlow<List<Float>> = _historyY.asStateFlow()

    private val _historyZ = MutableStateFlow<List<Float>>(emptyList())
    val historyZ: StateFlow<List<Float>> = _historyZ.asStateFlow()

    private val maxHistorySize = 60

    // Real-Time Spatial Heatmap Visualization Layer state
    private val _liveHeatmapPoints = MutableStateFlow<List<LiveSpatialEmfSample>>(emptyList())
    val liveHeatmapPoints: StateFlow<List<LiveSpatialEmfSample>> = _liveHeatmapPoints.asStateFlow()

    private val _currentSensorGridPos = MutableStateFlow(0.5f to 0.5f)
    val currentSensorGridPos: StateFlow<Pair<Float, Float>> = _currentSensorGridPos.asStateFlow()

    private val _isHeatmapPaused = MutableStateFlow(false)
    val isHeatmapPaused: StateFlow<Boolean> = _isHeatmapPaused.asStateFlow()

    private val maxLiveHeatmapPoints = 200
    private var lastHeatmapSampleTime = 0L
    private var lastWidgetLiveSyncTime = 0L
    private var sessionLivePeakEmf = 0f
    private var lastHeatmapX = 0.5f
    private var lastHeatmapY = 0.5f
    private var lastHeatmapMag = 0f
    private var heatmapAnchorLat: Double? = null
    private var heatmapAnchorLon: Double? = null

    // Sonification configuration
    val isSonificationActive: StateFlow<Boolean> = audioPlayer.isSonificationActive
    val currentAudioFrequency: StateFlow<Float> = audioPlayer.currentFrequency
    val waveformType: StateFlow<WaveformType> = audioPlayer.waveformType

    fun setWaveform(type: WaveformType) {
        audioPlayer.setWaveform(type)
    }

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val prefs = application.getSharedPreferences("fieldtrace_prefs", Context.MODE_PRIVATE)

    // Measurement Unit Configuration (Microtesla µT vs Milligauss mG)
    private val _emfUnit = MutableStateFlow(
        EmfUnit.entries.firstOrNull { it.name == prefs.getString("emf_unit", null) } ?: EmfUnit.MICROTESLA
    )
    val emfUnit: StateFlow<EmfUnit> = _emfUnit.asStateFlow()

    fun setEmfUnit(unit: EmfUnit) {
        _emfUnit.value = unit
        prefs.edit().putString("emf_unit", unit.name).apply()
    }

    fun toggleEmfUnit() {
        val next = if (_emfUnit.value == EmfUnit.MICROTESLA) {
            EmfUnit.MILLIGAUSS
        } else {
            EmfUnit.MICROTESLA
        }
        setEmfUnit(next)
    }

    // Warning configuration
    private val _warningThreshold = MutableStateFlow(
        prefs.getFloat("warning_threshold", 80f).coerceIn(30f, 300f)
    ) // uT
    val warningThreshold: StateFlow<Float> = _warningThreshold.asStateFlow()

    private val _isNightMode = MutableStateFlow(prefs.getBoolean("is_night_mode", true))
    val isNightMode: StateFlow<Boolean> = _isNightMode.asStateFlow()

    fun setNightMode(night: Boolean) {
        _isNightMode.value = night
        prefs.edit().putBoolean("is_night_mode", night).apply()
    }

    private val vibrationManager = EmfVibrationManager(application)
    val isVibrationEnabled: StateFlow<Boolean> = vibrationManager.isVibrationEnabled
    val patternLow: StateFlow<VibrationPattern> = vibrationManager.patternLow
    val patternMedium: StateFlow<VibrationPattern> = vibrationManager.patternMedium
    val patternHigh: StateFlow<VibrationPattern> = vibrationManager.patternHigh

    // GPS tracking status
    val currentLocation: StateFlow<Location?> = locationTracker.locationFlow

    // Recording states
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _currentSessionId = MutableStateFlow<Int?>(null)
    val currentSessionId: StateFlow<Int?> = _currentSessionId.asStateFlow()

    private val _recordedPointsCount = MutableStateFlow(0)
    val recordedPointsCount: StateFlow<Int> = _recordedPointsCount.asStateFlow()

    // Rating, Share & Update Prompt states
    private val _showRatingDialog = MutableStateFlow(false)
    val showRatingDialog: StateFlow<Boolean> = _showRatingDialog.asStateFlow()

    private val _showShareDialog = MutableStateFlow(false)
    val showShareDialog: StateFlow<Boolean> = _showShareDialog.asStateFlow()

    val isUpdateAvailable: StateFlow<Boolean> = UpdateCheckerManager.isUpdateAvailable
    val latestVersionName: StateFlow<String> = UpdateCheckerManager.latestVersionName

    // Session states in DB
    val savedSessions: StateFlow<List<TraceSession>> = repository.allSessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Last 10 EMF scan results & anomaly reports stored locally in Room
    val scanHistory: StateFlow<List<ScanHistoryEntity>> = scanHistoryRepository.recentScans
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var lastRecordPointTime = 0L
    private val recordIntervalMs = 1500L

    // Session calculations during recording
    private val statsLock = Any()
    private var sumEmfDuringSession = 0f
    private var maxEmfDuringSession = 0f
    private var pointsCollectedInSession = 0

    // NOAA Space Weather & OpenCelliD Infrastructure Repositories
    private val spaceWeatherRepo = SpaceWeatherRepository()
    private val cellTowerRepo = CellTowerRepository()

    private val _spaceWeatherData = MutableStateFlow<SpaceWeatherData?>(null)
    val spaceWeatherData: StateFlow<SpaceWeatherData?> = _spaceWeatherData.asStateFlow()

    private val _isSpaceWeatherLoading = MutableStateFlow(false)
    val isSpaceWeatherLoading: StateFlow<Boolean> = _isSpaceWeatherLoading.asStateFlow()

    private val _rfSummary = MutableStateFlow<RfInfrastructureSummary?>(null)
    val rfSummary: StateFlow<RfInfrastructureSummary?> = _rfSummary.asStateFlow()

    // Hybrid Usage Quota Ledger (Firestore source of truth + DataStore local mirror)
    val usageQuotaManager = UsageQuotaManager(application, viewModelScope)
    val quotaSnapshot: StateFlow<UsageQuotaSnapshot> = usageQuotaManager.quotaState

    // BYOK Settings & 3-Tier AI EMF Anomaly Diagnostician
    private val byokSettingsStore = ByokSettingsStore(application)
    val byokApiKey: StateFlow<String> = byokSettingsStore.apiKeyFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ""
    )
    private val aiDiagnostician = EmfAnomalyDiagnostician(usageQuotaManager, byokSettingsStore)

    private val _diagnosticState = MutableStateFlow<DiagnosticUiState>(DiagnosticUiState.Idle)
    val diagnosticState: StateFlow<DiagnosticUiState> = _diagnosticState.asStateFlow()

    // Multi-Channel Donation Engagement & Google Play Billing
    val donationEngagementManager = DonationEngagementManager(application, viewModelScope)
    val donationState: StateFlow<DonationEngagementState> = donationEngagementManager.state
    val playBillingManager = GooglePlayBillingManager(
        context = application,
        onVerifiedSupporterPurchase = { donationEngagementManager.markAsActiveSupporter() },
        scope = viewModelScope
    )

    private val _showDonationDialog = MutableStateFlow(false)
    val showDonationDialog: StateFlow<Boolean> = _showDonationDialog.asStateFlow()

    init {
        FirebaseManager.init(application)

        sensorService.onCalibrationCompleted = { completedAccuracy ->
            ReviewPromptManager.incrementCalibrationCount(getApplication())
            FirebaseManager.logCalibrationCompleted(completedAccuracy)
            viewModelScope.launch {
                usageQuotaManager.consumeQuota(UsageFeature.EMF_SCAN, enforceLimit = false)
            }
            donationEngagementManager.recordSuccessfulOperation("Sensor calibrated successfully!")
            checkRatingAndSharePrompts()
        }

        // Single registration of hardware magnetometer + accelerometer
        sensorService.register()
        audioPlayer.start()
        UpdateCheckerManager.checkForUpdates(application)
        EmfWidgetUpdateWorker.schedulePeriodicUpdates(application)
        EmfWidgetUpdateWorker.enqueueImmediateUpdate(application)

        // Yield foreground audio playback while background EmfScanningService owns audio
        viewModelScope.launch {
            EmfScanningService.isRunning.collect { running ->
                val effectiveMuted = _isMuted.value || running
                audioPlayer.updateSound(emfMagnitude.value, effectiveMuted, _warningThreshold.value)
            }
        }

        // Collect unified magnetometer sample stream
        viewModelScope.launch {
            sensorService.latestSample.collect { sample ->
                if (sample.timestamp > 0L) {
                    processMagnetometerSample(sample)
                }
            }
        }

        // Fetch NOAA Planetary Space Weather
        refreshSpaceWeather()

        // Observe GPS Location for OpenCelliD / RF Infrastructure
        viewModelScope.launch {
            locationTracker.locationFlow.collect { loc ->
                if (loc == null) {
                    _rfSummary.value = RfInfrastructureSummary(
                        nearbyTowers = emptyList(),
                        nearestTowerDistanceM = null,
                        totalRfPowerDensityMwM2 = 0f,
                        rfDensityStatus = "GPS_REQUIRED",
                        isLiveOpenCellData = false
                    )
                } else {
                    if (heatmapAnchorLat == null) {
                        heatmapAnchorLat = loc.latitude
                        heatmapAnchorLon = loc.longitude
                    }
                    try {
                        _rfSummary.value = cellTowerRepo.getNearbyRfInfrastructure(loc.latitude, loc.longitude)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun refreshSpaceWeather() {
        viewModelScope.launch {
            _isSpaceWeatherLoading.value = true
            try {
                _spaceWeatherData.value = spaceWeatherRepo.fetchLatestSpaceWeather()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isSpaceWeatherLoading.value = false
            }
        }
    }

    fun startLocationTracking() {
        locationTracker.startTracking()
    }

    fun clearLiveHeatmap() {
        _liveHeatmapPoints.value = emptyList()
        val loc = locationTracker.locationFlow.value
        heatmapAnchorLat = loc?.latitude
        heatmapAnchorLon = loc?.longitude
        lastHeatmapSampleTime = 0L
    }

    fun toggleHeatmapPause() {
        _isHeatmapPaused.update { !it }
    }

    fun stampLiveHeatmapSample(gridX: Float, gridY: Float) {
        val clampedX = gridX.coerceIn(0.04f, 0.96f)
        val clampedY = gridY.coerceIn(0.04f, 0.96f)
        val newSample = LiveSpatialEmfSample(
            gridX = clampedX,
            gridY = clampedY,
            emfMagnitude = emfMagnitude.value,
            emfX = emfX.value,
            emfY = emfY.value,
            emfZ = emfZ.value,
            timestamp = System.currentTimeMillis()
        )
        _currentSensorGridPos.value = clampedX to clampedY
        _liveHeatmapPoints.update { current ->
            val updated = current.toMutableList()
            updated.add(newSample)
            if (updated.size > maxLiveHeatmapPoints) {
                updated.removeAt(0)
            }
            updated
        }
        viewModelScope.launch {
            usageQuotaManager.consumeQuota(UsageFeature.EMF_SCAN, enforceLimit = false)
        }
    }

    private fun processMagnetometerSample(sample: MagnetometerSample) {
        val x = sample.x
        val y = sample.y
        val z = sample.z
        val magnitude = sample.magnitude
        val now = sample.timestamp

        // Update oscilloscope history
        _history.update { prev ->
            if (prev.size >= maxHistorySize) prev.drop(1) + magnitude else prev + magnitude
        }
        _historyX.update { prev ->
            if (prev.size >= maxHistorySize) prev.drop(1) + x else prev + x
        }
        _historyY.update { prev ->
            if (prev.size >= maxHistorySize) prev.drop(1) + y else prev + y
        }
        _historyZ.update { prev ->
            if (prev.size >= maxHistorySize) prev.drop(1) + z else prev + z
        }

        if (magnitude > sessionLivePeakEmf) {
            sessionLivePeakEmf = magnitude
        }
        if (magnitude > 0f && now - lastWidgetLiveSyncTime >= 2500L) {
            lastWidgetLiveSyncTime = now
            EmfWidgetProvider.recordCapturedEmfReading(
                context = getApplication(),
                lastEmfUt = magnitude,
                peakEmfUt = sessionLivePeakEmf,
                timestampMs = now
            )
        }

        // Project real sensor orientation + GPS displacement onto 2D spatial heatmap grid [0.06, 0.94]
        val rollDeg = sensorService.roll.value
        val pitchDeg = sensorService.pitch.value
        var targetGridX = 0.5f + (rollDeg / 55f) * 0.42f
        var targetGridY = 0.5f - (pitchDeg / 55f) * 0.42f

        val loc = locationTracker.locationFlow.value
        val anchorLat = heatmapAnchorLat
        val anchorLon = heatmapAnchorLon
        if (loc != null && anchorLat != null && anchorLon != null) {
            val dNorthMeters = (loc.latitude - anchorLat) * 111_320.0
            val dEastMeters = (loc.longitude - anchorLon) * 111_320.0 * cos(Math.toRadians(anchorLat))
            if (hypot(dEastMeters, dNorthMeters) >= 0.4) {
                // Blend physical walking displacement (±10m grid span) with orientation sweep
                targetGridX = (0.5f + (dEastMeters.toFloat() / 20f) + (rollDeg / 180f) * 0.15f)
                targetGridY = (0.5f - (dNorthMeters.toFloat() / 20f) - (pitchDeg / 180f) * 0.15f)
            }
        }

        val smoothX = (_currentSensorGridPos.value.first * 0.65f + targetGridX.coerceIn(0.06f, 0.94f) * 0.35f)
        val smoothY = (_currentSensorGridPos.value.second * 0.65f + targetGridY.coerceIn(0.06f, 0.94f) * 0.35f)
        _currentSensorGridPos.value = smoothX to smoothY

        // Record real-time spatial heatmap point when not paused
        if (!_isHeatmapPaused.value) {
            val spatialShift = hypot(smoothX - lastHeatmapX, smoothY - lastHeatmapY)
            val emfDelta = abs(magnitude - lastHeatmapMag)
            val timeElapsed = now - lastHeatmapSampleTime

            if (timeElapsed >= 180L && (spatialShift >= 0.018f || emfDelta >= 2.0f || timeElapsed >= 650L)) {
                lastHeatmapSampleTime = now
                lastHeatmapX = smoothX
                lastHeatmapY = smoothY
                lastHeatmapMag = magnitude

                val spatialSample = LiveSpatialEmfSample(
                    gridX = smoothX,
                    gridY = smoothY,
                    emfMagnitude = magnitude,
                    emfX = x,
                    emfY = y,
                    emfZ = z,
                    timestamp = now
                )
                _liveHeatmapPoints.update { current ->
                    if (current.size >= maxLiveHeatmapPoints) current.drop(1) + spatialSample else current + spatialSample
                }
            }
        }

        // Update dynamic sonification sound with threshold alert support (yield to foreground service if active)
        val effectiveMuted = _isMuted.value || EmfScanningService.isRunning.value
        audioPlayer.updateSound(magnitude, effectiveMuted, _warningThreshold.value)

        // Trigger dynamic scaled vibration tactile feedback
        vibrationManager.updateVibration(magnitude, _warningThreshold.value)

        // Process recording of GPS trace points
        if (_isRecording.value) {
            val sessionId = _currentSessionId.value
            if (sessionId != null && now - lastRecordPointTime >= recordIntervalMs) {
                lastRecordPointTime = now
                synchronized(statsLock) {
                    sumEmfDuringSession += magnitude
                    if (magnitude > maxEmfDuringSession) {
                        maxEmfDuringSession = magnitude
                    }
                    pointsCollectedInSession++
                }

                val lat = loc?.latitude ?: 0.0
                val lon = loc?.longitude ?: 0.0

                viewModelScope.launch(Dispatchers.IO) {
                    val pt = TracePoint(
                        sessionId = sessionId,
                        latitude = lat,
                        longitude = lon,
                        emfMagnitude = magnitude,
                        emfX = x,
                        emfY = y,
                        emfZ = z,
                        timestamp = now
                    )
                    repository.insertPoint(pt)
                    _recordedPointsCount.update { it + 1 }
                }
            }
        }
    }

    fun startCalibration() {
        sensorService.startCalibration()
    }

    fun stopCalibration() {
        sensorService.stopCalibration()
    }

    fun resetCalibration() {
        sensorService.resetCalibration()
    }

    val isBackgroundServiceRunning: StateFlow<Boolean> = EmfScanningService.isRunning

    fun toggleBackgroundAudioService(context: Context) {
        val intent = android.content.Intent(context, EmfScanningService::class.java).apply {
            putExtra(EmfScanningService.EXTRA_ENABLE_AUDIO, true)
        }
        if (EmfScanningService.isRunning.value) {
            context.stopService(intent)
        } else {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun setSonificationEnabled(enabled: Boolean) {
        audioPlayer.setSonificationEnabled(enabled)
        audioPlayer.updateSound(emfMagnitude.value, _isMuted.value || EmfScanningService.isRunning.value, _warningThreshold.value)
    }

    fun toggleSonification() {
        setSonificationEnabled(!isSonificationActive.value)
    }

    fun setMute(mute: Boolean) {
        _isMuted.value = mute
        audioPlayer.updateSound(emfMagnitude.value, mute || EmfScanningService.isRunning.value, _warningThreshold.value)
    }

    fun setWarningThreshold(threshold: Float) {
        val clamped = threshold.coerceIn(30f, 300f)
        _warningThreshold.value = clamped
        prefs.edit().putFloat("warning_threshold", clamped).apply()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        vibrationManager.setVibrationEnabled(enabled)
    }

    fun setVibrationPatternForTier(tier: String, pattern: VibrationPattern) {
        vibrationManager.setPatternForTier(tier, pattern)
    }

    fun testVibrationPattern(pattern: VibrationPattern) {
        vibrationManager.testPattern(pattern)
    }

    fun triggerManualVibrationTest(emfMagnitude: Float) {
        vibrationManager.updateVibration(emfMagnitude, _warningThreshold.value, forceImmediate = true)
    }

    // Recording commands
    fun startRecording(sessionName: String, notes: String) {
        if (_isRecording.value) return

        synchronized(statsLock) {
            sumEmfDuringSession = 0f
            maxEmfDuringSession = 0f
            pointsCollectedInSession = 0
        }
        _recordedPointsCount.value = 0

        val formattedName = sessionName.ifBlank { "Trace Session" }
        FirebaseManager.logTraceStarted(formattedName)

        viewModelScope.launch(Dispatchers.IO) {
            val session = TraceSession(
                name = formattedName,
                notes = notes,
                timestamp = System.currentTimeMillis()
            )
            val newId = repository.insertSession(session).toInt()
            _currentSessionId.value = newId
            _isRecording.value = true
            usageQuotaManager.consumeQuota(UsageFeature.MAPPING, enforceLimit = false)

            launch(Dispatchers.Main) {
                locationTracker.startTracking()
            }
        }
    }

    fun stopRecording() {
        if (!_isRecording.value) return
        _isRecording.value = false

        val sessionId = _currentSessionId.value ?: return
        val (avgEmf, maxEmf, collectedCount) = synchronized(statsLock) {
            val avg = if (pointsCollectedInSession > 0) sumEmfDuringSession / pointsCollectedInSession else emfMagnitude.value
            val mx = if (maxEmfDuringSession > 0f) maxEmfDuringSession else emfMagnitude.value
            Triple(avg, mx, pointsCollectedInSession)
        }

        FirebaseManager.logTraceStopped(collectedCount, maxEmf, avgEmf)
        EmfWidgetProvider.recordCapturedEmfReading(
            context = getApplication(),
            lastEmfUt = avgEmf,
            peakEmfUt = maxEmf
        )

        viewModelScope.launch(Dispatchers.IO) {
            repository.getSessionById(sessionId).take(1).collect { existingSession ->
                if (existingSession != null) {
                    val updatedSession = existingSession.copy(
                        maxEmf = maxEmf,
                        avgEmf = avgEmf
                    )
                    repository.updateSession(updatedSession)
                }
            }
            _currentSessionId.value = null
        }

        if (collectedCount >= 2) {
            ReviewPromptManager.incrementScanCount(getApplication())
            donationEngagementManager.recordSuccessfulOperation("Field trace saved ($collectedCount points)!")
            checkRatingAndSharePrompts()
        }
    }

    fun onExportCompleted(format: String, pointsCount: Int) {
        ReviewPromptManager.incrementExportCount(getApplication())
        FirebaseManager.logDataExported(format, pointsCount)
        donationEngagementManager.recordSuccessfulOperation("Exported $format ($pointsCount points)!")
        checkRatingAndSharePrompts()
    }

    fun onPhotoCaptured(emfMagnitude: Float) {
        ReviewPromptManager.incrementPhotoCount(getApplication())
        FirebaseManager.logPhotoCaptured(emfMagnitude)
        viewModelScope.launch {
            usageQuotaManager.consumeQuota(UsageFeature.EMF_SCAN, enforceLimit = false)
        }
        checkRatingAndSharePrompts()
    }

    // =========================================================================
    // AI EMF Anomaly Diagnostician & Smart Quota Recovery Actions
    // =========================================================================

    private fun buildDiagnosticInput(
        photoEvidence: Bitmap? = null,
        userNote: String = ""
    ): EmfDiagnosticInput {
        val currentHistory = _history.value
        val peak = currentHistory.maxOrNull() ?: emfMagnitude.value
        val avg = if (currentHistory.isNotEmpty()) currentHistory.average().toFloat() else emfMagnitude.value
        val variance = if (currentHistory.size >= 4) {
            val mean = avg
            val sqDiff = currentHistory.map { (it - mean) * (it - mean) }.average()
            kotlin.math.sqrt(sqDiff).toFloat()
        } else {
            0f
        }

        return EmfDiagnosticInput(
            emfMagnitudeUt = emfMagnitude.value,
            emfX = emfX.value,
            emfY = emfY.value,
            emfZ = emfZ.value,
            peakEmfUt = peak,
            avgEmfUt = avg,
            varianceUt = variance,
            warningThresholdUt = _warningThreshold.value,
            sensorAccuracy = sensorAccuracy.value,
            spaceWeather = _spaceWeatherData.value,
            rfSummary = _rfSummary.value,
            photoEvidence = photoEvidence,
            userNote = userNote
        )
    }

    private suspend fun persistScanHistory(
        input: EmfDiagnosticInput,
        report: EmfDiagnosticReport,
        scanModeLabel: String
    ) {
        val entity = ScanHistoryEntity(
            timestamp = System.currentTimeMillis(),
            emfMagnitudeUt = input.emfMagnitudeUt,
            emfX = input.emfX,
            emfY = input.emfY,
            emfZ = input.emfZ,
            peakEmfUt = input.peakEmfUt,
            avgEmfUt = input.avgEmfUt,
            varianceUt = input.varianceUt,
            warningThresholdUt = input.warningThresholdUt,
            sensorAccuracy = input.sensorAccuracy,
            kpIndex = input.spaceWeather?.kpIndex,
            stormCategory = input.spaceWeather?.stormCategory,
            nearbyTowersCount = input.rfSummary?.nearbyTowers?.size ?: 0,
            nearestTowerDistanceM = input.rfSummary?.nearestTowerDistanceM,
            probableSource = report.probableSource,
            confidencePercent = report.confidencePercent,
            riskLevel = report.riskLevel.name,
            summary = report.summary,
            recommendationsJoined = report.recommendations.joinToString("\n"),
            spaceWeatherCorrelation = report.spaceWeatherCorrelation,
            rfInfrastructureCorrelation = report.rfInfrastructureCorrelation,
            tierBadge = report.tierUsed.badgeLabel,
            modelLabel = report.modelLabel,
            scanModeLabel = scanModeLabel,
            userNote = input.userNote
        )
        scanHistoryRepository.saveScanResult(entity)
        EmfWidgetProvider.recordCapturedEmfReading(
            context = getApplication(),
            lastEmfUt = input.emfMagnitudeUt,
            peakEmfUt = input.peakEmfUt,
            timestampMs = entity.timestamp
        )
    }

    fun runAiDiagnostic(
        photoEvidence: Bitmap? = null,
        userNote: String = "",
        forceEcoLite: Boolean = false,
        forceLocalEngine: Boolean = false
    ) {
        val input = buildDiagnosticInput(photoEvidence = photoEvidence, userNote = userNote)

        val tierLabel = when {
            forceLocalEngine -> "LOCAL RULE ENGINE"
            byokApiKey.value.isNotBlank() -> "BYOK DIRECT AI"
            forceEcoLite || usageQuotaManager.shouldPreferEcoLite() -> "ECO LITE AI"
            else -> "GEMINI FLASH"
        }

        _diagnosticState.value = DiagnosticUiState.Analyzing(tierLabel)
        viewModelScope.launch {
            val resultState = aiDiagnostician.diagnose(
                input = input,
                forceEcoLite = forceEcoLite,
                forceLocalEngine = forceLocalEngine
            )
            _diagnosticState.value = resultState
            when (resultState) {
                is DiagnosticUiState.Success -> {
                    if (!resultState.report.fromCache) {
                        persistScanHistory(input, resultState.report, tierLabel)
                    }
                    donationEngagementManager.recordSuccessfulOperation(null)
                }
                is DiagnosticUiState.Error -> {
                    resultState.fallbackReport?.let { fallback ->
                        persistScanHistory(input, fallback, "LOCAL FALLBACK")
                    }
                }
                else -> Unit
            }
        }
    }

    fun captureQuickScanSnapshot(
        userNote: String = "",
        onSaved: (() -> Unit)? = null
    ) {
        val input = buildDiagnosticInput(userNote = userNote)
        val localReport = LocalEmfDiagnosticEngine.diagnose(input)
        viewModelScope.launch(Dispatchers.IO) {
            persistScanHistory(input, localReport, "QUICK SCAN SNAPSHOT")
            usageQuotaManager.consumeQuota(UsageFeature.EMF_SCAN, enforceLimit = false)
            launch(Dispatchers.Main) {
                onSaved?.invoke()
            }
        }
    }

    fun deleteScanHistoryItem(scanId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            scanHistoryRepository.deleteScanById(scanId)
        }
    }

    fun clearScanHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            scanHistoryRepository.clearAllScans()
        }
    }

    fun openDonationDialog() {
        donationEngagementManager.consumeAutoPrompt()
        donationEngagementManager.dismissMilestone()
        donationEngagementManager.dismissPostOpSuccessCard()
        _showDonationDialog.value = true
    }

    fun closeDonationDialog() {
        _showDonationDialog.value = false
    }

    fun dismissHomeDonationBanner() {
        donationEngagementManager.dismissHomeBanner()
    }

    fun dismissMilestoneDialog() {
        donationEngagementManager.dismissMilestone()
    }

    fun dismissPostOpSupportCard() {
        donationEngagementManager.dismissPostOpSuccessCard()
    }

    fun resetDiagnosticState() {
        _diagnosticState.value = DiagnosticUiState.Idle
    }

    fun toggleEcoLiteMode(enabled: Boolean) {
        viewModelScope.launch {
            usageQuotaManager.setEcoLiteMode(enabled)
        }
    }

    fun claimDailyGraceCredits(onResult: ((Boolean, String) -> Unit)? = null) {
        viewModelScope.launch {
            val res = usageQuotaManager.claimGraceCredits()
            if (res.isSuccess) {
                onResult?.invoke(true, "+3 Free Grace Credits added for today!")
            } else {
                onResult?.invoke(false, res.exceptionOrNull()?.localizedMessage ?: "Grace credits already claimed today.")
            }
        }
    }

    fun saveByokApiKey(apiKey: String) {
        viewModelScope.launch {
            byokSettingsStore.saveApiKey(apiKey)
        }
    }

    fun clearByokApiKey() {
        viewModelScope.launch {
            byokSettingsStore.clearApiKey()
        }
    }

    private fun checkRatingAndSharePrompts() {
        val app = getApplication<Application>()
        if (ReviewPromptManager.shouldShowRatePrompt(app)) {
            _showRatingDialog.value = true
        } else if (ReviewPromptManager.shouldShowSharePrompt(app)) {
            _showShareDialog.value = true
        }
    }

    fun dismissRatingDialog() {
        _showRatingDialog.value = false
    }

    fun dismissShareDialog() {
        _showShareDialog.value = false
    }

    fun dismissUpdateNotice() {
        UpdateCheckerManager.dismissUpdateNotice()
    }

    fun deleteSession(sessionId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val points = repository.getPointsForSession(sessionId).first()
                points.forEach { pt ->
                    PhotoEvidenceManager.deletePhotoFile(pt.photoPath)
                }
            }
            repository.deleteSessionById(sessionId)
        }
    }

    fun recordPoint(point: TracePoint) {
        synchronized(statsLock) {
            sumEmfDuringSession += point.emfMagnitude
            if (point.emfMagnitude > maxEmfDuringSession) {
                maxEmfDuringSession = point.emfMagnitude
            }
            pointsCollectedInSession++
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertPoint(point)
            _recordedPointsCount.update { it + 1 }
        }
    }

    fun getPointsForSession(sessionId: Int): Flow<List<TracePoint>> {
        return repository.getPointsForSession(sessionId)
    }

    override fun onCleared() {
        super.onCleared()
        usageQuotaManager.dispose()
        playBillingManager.endConnection()
        sensorService.unregister()
        locationTracker.stopTracking()
        audioPlayer.stop()
        vibrationManager.cancel()
    }
}
