package com.example.ui.screens

import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.EmfUnit
import com.example.sensor.WaveformType
import com.example.ui.FieldTraceViewModel
import com.example.ui.components.AiDiagnosticianPanel
import com.example.ui.components.CellTowerRadarOverlay
import com.example.ui.components.HeaderSupportAction
import com.example.ui.components.HomeSupportCompactBanner
import com.example.ui.components.PostOperationSupportCard
import com.example.ui.components.RealtimeEmfHeatmapOverlay
import com.example.ui.components.RealtimeLineChart
import com.example.ui.components.SettingsSupportDevelopmentSection
import com.example.ui.components.SpaceWeatherGauge
import com.example.ui.components.VibrationCustomizerDialog
import com.example.ui.components.WiringDetectionOverlay
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ScannerScreen(
    viewModel: FieldTraceViewModel,
    modifier: Modifier = Modifier
) {
    val emfX by viewModel.emfX.collectAsState()
    val emfY by viewModel.emfY.collectAsState()
    val emfZ by viewModel.emfZ.collectAsState()
    val emfMag by viewModel.emfMagnitude.collectAsState()
    val accuracy by viewModel.sensorAccuracy.collectAsState()
    val history by viewModel.history.collectAsState()
    val historyX by viewModel.historyX.collectAsState()
    val historyY by viewModel.historyY.collectAsState()
    val historyZ by viewModel.historyZ.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isSonificationActive by viewModel.isSonificationActive.collectAsState()
    val audioFreq by viewModel.currentAudioFrequency.collectAsState()
    val threshold by viewModel.warningThreshold.collectAsState()
    val isVibeEnabled by viewModel.isVibrationEnabled.collectAsState()
    val liveHeatmapPoints by viewModel.liveHeatmapPoints.collectAsState()
    val currentSensorGridPos by viewModel.currentSensorGridPos.collectAsState()
    val isHeatmapPaused by viewModel.isHeatmapPaused.collectAsState()

    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showVibrationCustomizer by remember { mutableStateOf(false) }
    var selectedVisualizerMode by remember { mutableStateOf(0) }

    val accentColor = when {
        emfMag > threshold -> GlowRed
        emfMag > threshold * 0.6f -> GlowAmber
        else -> GlowCyan
    }

    val isUpdateAvailable by viewModel.isUpdateAvailable.collectAsState()
    val latestVersionName by viewModel.latestVersionName.collectAsState()
    val emfUnit by viewModel.emfUnit.collectAsState()
    val donationState by viewModel.donationState.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // In-App Update Notice Banner
            AnimatedVisibility(visible = isUpdateAvailable) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_notice_banner"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    border = BorderStroke(1.dp, GlowCyan)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(GlowCyan.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = GlowCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.update_available, latestVersionName),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.update_available_desc),
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF1E293B))
                                .clickable { viewModel.dismissUpdateNotice() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_dismiss),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Smart Calibration Recommendation Banner
            val needsCalibration by viewModel.needsCalibration.collectAsState()
            val isCalibrating by viewModel.isCalibrating.collectAsState()

            AnimatedVisibility(visible = needsCalibration && !isCalibrating) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showCalibrationDialog = true }
                        .testTag("calibration_reminder_banner"),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF261A05)),
                    border = BorderStroke(0.75.dp, GlowAmber)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(GlowAmber)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.calibration_recommended),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlowAmber,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.calibration_reason_default),
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlowAmber.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_calibrate),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = GlowAmber,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Smart Home Support Banner
            HomeSupportCompactBanner(
                visible = donationState.shouldShowHomeCompactBanner,
                onSupportClick = { viewModel.openDonationDialog() },
                onDismiss = { viewModel.dismissHomeDonationBanner() }
            )

            var showGuideDialog by remember { mutableStateOf(false) }

            // App Title/Brand Header Block (weight(1f) on left Column prevents narrow text wrapping)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.live_emf_scanner),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        letterSpacing = 1.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.scanner_sub),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeaderSupportAction(
                        isActiveSupporter = donationState.isActiveSupporter,
                        onClick = { viewModel.openDonationDialog() }
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B))
                            .clickable { showGuideDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("top_bar_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = stringResource(R.string.pill_guide),
                            tint = GlowCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.pill_guide),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlowCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    val activeBars = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 3
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 2
                        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> 1
                        else -> 0
                    }
                    val barTint = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> GlowCyan
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> GlowAmber
                        else -> GlowRed
                    }
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B))
                            .clickable { showCalibrationDialog = true }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("top_bar_calibrate_button")
                    ) {
                        Box(modifier = Modifier.size(width = 3.5.dp, height = 7.dp).background(if (activeBars >= 1) barTint else Color(0xFF334155)))
                        Box(modifier = Modifier.size(width = 3.5.dp, height = 10.dp).background(if (activeBars >= 2) barTint else Color(0xFF334155)))
                        Box(modifier = Modifier.size(width = 3.5.dp, height = 13.dp).background(if (activeBars >= 3) barTint else Color(0xFF334155)))
                    }
                }
            }

            // Visualizer Mode Selector Pill Row (equal weight(1f), Material icons, no emojis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F172A))
                    .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedVisualizerMode == 0) GlowCyan.copy(alpha = 0.22f) else Color.Transparent)
                        .border(0.75.dp, if (selectedVisualizerMode == 0) GlowCyan else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { selectedVisualizerMode = 0 }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("visualizer_mode_radar"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.TrackChanges,
                        contentDescription = null,
                        tint = if (selectedVisualizerMode == 0) GlowCyan else TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.radar_sweep),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedVisualizerMode == 0) GlowCyan else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedVisualizerMode == 1) GlowAmber.copy(alpha = 0.22f) else Color.Transparent)
                        .border(0.75.dp, if (selectedVisualizerMode == 1) GlowAmber else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { selectedVisualizerMode = 1 }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("visualizer_mode_heatmap"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (selectedVisualizerMode == 1) GlowAmber else TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.heatmap_canvas),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedVisualizerMode == 1) GlowAmber else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Central visualizer & metrics
            val visualizerHeight = if (selectedVisualizerMode == 1) 316.dp else 280.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(visualizerHeight)
                    .then(
                        if (selectedVisualizerMode == 1) {
                            Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF060D1A))
                                .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        } else {
                            Modifier
                        }
                    )
                    .testTag("radar_visualizer"),
                contentAlignment = Alignment.Center
            ) {
                if (emfMag > threshold) {
                    val infiniteTransition = rememberInfiniteTransition(label = "threshold_flash_transition")
                    val flashAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.05f,
                        targetValue = 0.35f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(350, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "threshold_flash_alpha"
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(if (selectedVisualizerMode == 1) RoundedCornerShape(16.dp) else CircleShape)
                            .background(GlowRed.copy(alpha = flashAlpha))
                    )
                }

                if (selectedVisualizerMode == 1) {
                    RealtimeEmfHeatmapOverlay(
                        emfMag = emfMag,
                        threshold = threshold,
                        samples = liveHeatmapPoints,
                        currentGridPos = currentSensorGridPos,
                        emfUnit = emfUnit,
                        isPaused = isHeatmapPaused,
                        onTogglePause = { viewModel.toggleHeatmapPause() },
                        onClearGrid = { viewModel.clearLiveHeatmap() },
                        onStampPoint = { gx, gy -> viewModel.stampLiveHeatmapSample(gx, gy) },
                        modifier = Modifier.fillMaxSize(),
                        showControlsHeader = true,
                        alphaMultiplier = 0.92f
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 46.dp, end = 12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF060D1A).copy(alpha = 0.85f))
                            .border(0.5.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = emfUnit.format(emfMag),
                            fontSize = 14.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black,
                            color = accentColor
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(276.dp)
                            .border(0.7.dp, GlowCyan.copy(alpha = 0.12f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(208.dp)
                            .border(0.7.dp, GlowCyan.copy(alpha = 0.25f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .border(0.7.dp, GlowCyan.copy(alpha = 0.45f), CircleShape)
                    )

                    RadarSweepCanvas(emfMag = emfMag, maxThreshold = threshold, accentColor = accentColor)

                    val convertedEmf = emfUnit.convert(emfMag).coerceAtLeast(0f)
                    val formattedParts = String.format(Locale.US, "%.1f", convertedEmf).split(".")
                    val wholePart = formattedParts.firstOrNull() ?: "0"
                    val decimalPart = formattedParts.getOrNull(1) ?: "0"
                    val dynamicFontSize = when {
                        wholePart.length >= 4 -> 66.sp
                        wholePart.length == 3 -> 84.sp
                        else -> 106.sp
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = wholePart,
                                fontSize = dynamicFontSize,
                                fontWeight = FontWeight.ExtraLight,
                                color = MaterialTheme.colorScheme.onBackground,
                                letterSpacing = (-3).sp,
                                lineHeight = dynamicFontSize,
                                maxLines = 1
                            )
                            Text(
                                text = ".$decimalPart",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GlowCyan,
                                modifier = Modifier.padding(top = 14.dp)
                            )
                        }
                        Text(
                            text = if (emfUnit == EmfUnit.MICROTESLA) {
                                stringResource(R.string.unit_microtesla)
                            } else {
                                stringResource(R.string.unit_milligauss)
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted,
                            letterSpacing = 2.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                WiringDetectionOverlay(
                    emfMag = emfMag,
                    threshold = threshold,
                    history = history
                )
            }

            // Axis Detail Grid (3 equal columns)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawBehind {
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(0f, 0f),
                                end = Offset(0f, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.axis_x),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale.US, "%+.2f", emfUnit.convert(emfX)),
                        fontSize = 13.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawBehind {
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(0f, 0f),
                                end = Offset(0f, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.axis_y),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale.US, "%+.2f", emfUnit.convert(emfY)),
                        fontSize = 13.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = GlowAmber,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawBehind {
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(0f, 0f),
                                end = Offset(0f, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(size.width, 0f),
                                end = Offset(size.width, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.axis_z),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale.US, "%+.2f", emfUnit.convert(emfZ)),
                        fontSize = 13.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = GlowRed,
                        maxLines = 1
                    )
                }
            }

            // Live status indicator & Trace summary (solid dark container + weight(1f))
            val isRecording by viewModel.isRecording.collectAsState()
            val pointsCount by viewModel.recordedPointsCount.collectAsState()

            val statusLabel = when {
                isRecording -> "${stringResource(R.string.mapping_active)} ($pointsCount)"
                emfMag > threshold -> stringResource(R.string.status_strong)
                emfMag > threshold * 0.6f -> stringResource(R.string.status_elevated)
                else -> stringResource(R.string.status_ambient)
            }
            val statusDescription = when {
                isRecording -> stringResource(R.string.scan_description)
                emfMag > threshold -> stringResource(R.string.status_strong_desc)
                emfMag > threshold * 0.6f -> stringResource(R.string.status_elevated_desc)
                else -> stringResource(R.string.status_ambient_desc)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0B1324))
                    .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) GlowRed else accentColor)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusDescription,
                            fontSize = 10.sp,
                            color = TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = if (isRecording) stringResource(R.string.bg_service_running) else stringResource(R.string.live_field),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = if (isRecording) GlowRed else accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Control buttons (Hold/Press to Map, Mute, Vibration, Unit)
            val activeUnit by viewModel.emfUnit.collectAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (isRecording) {
                            viewModel.stopRecording()
                        } else {
                            viewModel.startRecording("Quick Scan", "")
                        }
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("start_record_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) GlowRed else GlowCyan
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isRecording) {
                            stringResource(R.string.stop_active_map)
                        } else {
                            stringResource(R.string.start_record_button)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        color = if (isRecording) Color.White else Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                        .clickable { viewModel.setMute(!isMuted) }
                        .testTag("audio_mute_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.sonic_title),
                        tint = if (isMuted) TextMuted else GlowCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                        .clickable { viewModel.setVibrationEnabled(!isVibeEnabled) }
                        .testTag("vibe_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVibeEnabled) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                        contentDescription = stringResource(R.string.vibe_feedback_title),
                        tint = if (isVibeEnabled) GlowRed else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.75.dp, GlowCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { viewModel.toggleEmfUnit() }
                        .testTag("unit_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeUnit.symbol,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = GlowCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Post-Operation Value Realization Card
            PostOperationSupportCard(
                operationMessage = donationState.postOpSuccessMessage,
                onSupportClick = { viewModel.openDonationDialog() },
                onDismiss = { viewModel.dismissPostOpSupportCard() }
            )

            // AI EMF Anomaly Diagnostician
            AiDiagnosticianPanel(
                viewModel = viewModel,
                modifier = Modifier.fillMaxWidth()
            )

            // Real-Time Audio Sonification Card (Fixed: SONIC MODE stacked Column so chips never squish text!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isSonificationActive && !isMuted) Color(0xFF0D1D30) else Color(0xFF0B1324)
                    )
                    .border(
                        0.75.dp,
                        if (isSonificationActive && !isMuted) GlowCyan.copy(alpha = 0.5f) else Color(0xFF1E293B),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp)
                    .testTag("sonification_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isSonificationActive && !isMuted) GlowCyan.copy(alpha = 0.2f) else Color(0xFF1E293B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isSonificationActive && !isMuted) GlowCyan else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.sonic_title),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSonificationActive && !isMuted) {
                                        stringResource(R.string.sonic_active)
                                    } else {
                                        stringResource(R.string.sonic_muted)
                                    },
                                    fontSize = 10.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Switch(
                            checked = isSonificationActive && !isMuted,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    if (isMuted) viewModel.setMute(false)
                                    viewModel.setSonificationEnabled(true)
                                } else {
                                    viewModel.setSonificationEnabled(false)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = GlowCyan,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = Color(0xFF1E293B)
                            ),
                            modifier = Modifier.testTag("sonification_toggle")
                        )
                    }

                    if (isSonificationActive && !isMuted) {
                        val currentWaveform by viewModel.waveformType.collectAsState()

                        // Stacked Column prevents SONIC MODE label from being crushed by 6 waveform chips
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF08111D))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sonic_mode),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WaveformType.entries.forEach { type ->
                                    val isSelected = currentWaveform == type
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 32.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) GlowCyan.copy(alpha = 0.25f) else Color(0xFF0F172A))
                                            .border(0.75.dp, if (isSelected) GlowCyan else Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                            .clickable { viewModel.setWaveform(type) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(type.labelResId),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) GlowCyan else TextMuted,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF08111D))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.sonic_tone_freq),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f Hz", audioFreq),
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Black,
                                color = GlowCyan,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Background Service Sonification Toggle Row
                        val isBgServiceRunning by viewModel.isBackgroundServiceRunning.collectAsState()
                        val context = LocalContext.current

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isBgServiceRunning) GlowCyan.copy(alpha = 0.15f) else Color(0xFF08111D))
                                .border(0.75.dp, if (isBgServiceRunning) GlowCyan else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { viewModel.toggleBackgroundAudioService(context) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("toggle_background_audio_service"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isBgServiceRunning) GlowCyan else TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.bg_service_hear_emf),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBgServiceRunning) GlowCyan else TextWhite,
                                    letterSpacing = 0.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (isBgServiceRunning) {
                                    stringResource(R.string.bg_service_running)
                                } else {
                                    stringResource(R.string.bg_service_start)
                                },
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = if (isBgServiceRunning) GlowCyan else TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Real-time Line Chart Component
            RealtimeLineChart(
                history = history,
                historyX = historyX,
                historyY = historyY,
                historyZ = historyZ,
                warningThreshold = threshold,
                emfUnit = emfUnit,
                accentColor = accentColor,
                chartHeight = 170.dp
            )

            // Space Weather (NOAA SWPC Planetary Kp-Index) Card — always rendered with offline retry support
            val spaceData by viewModel.spaceWeatherData.collectAsState()
            val isSpaceWeatherLoading by viewModel.isSpaceWeatherLoading.collectAsState()
            SpaceWeatherGauge(
                spaceData = spaceData,
                isLoading = isSpaceWeatherLoading,
                onRetry = { viewModel.refreshSpaceWeather() }
            )

            // OpenCelliD RF Infrastructure & Cell Tower Radar Overlay
            val rfSummary by viewModel.rfSummary.collectAsState()
            rfSummary?.let { summary ->
                CellTowerRadarOverlay(rfSummary = summary)
            }

            // Settings & Precision matrix
            val isNightMode by viewModel.isNightMode.collectAsState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0B1324))
                    .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.alert_threshold),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Text(
                            text = emfUnit.format(threshold, decimals = 0),
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = GlowCyan,
                            maxLines = 1
                        )
                    }

                    Slider(
                        value = threshold,
                        onValueChange = { viewModel.setWarningThreshold(it) },
                        valueRange = 30f..300f,
                        colors = SliderDefaults.colors(
                            thumbColor = GlowCyan,
                            activeTrackColor = GlowCyan,
                            inactiveTrackColor = Color.DarkGray
                        ),
                        modifier = Modifier.testTag("threshold_slider")
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color(0xFF1E293B))
                    )

                    // Vibration Feedback Toggle Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { viewModel.setVibrationEnabled(!isVibeEnabled) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isVibeEnabled) Icons.Default.Vibration else Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = if (isVibeEnabled) GlowCyan else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.vibe_feedback_title),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.vibe_feedback_sub),
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = isVibeEnabled,
                            onCheckedChange = { viewModel.setVibrationEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = GlowCyan,
                                checkedTrackColor = GlowCyan.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.testTag("vibration_settings_switch")
                        )
                    }

                    if (isVibeEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 40.dp)
                                .clickable { showVibrationCustomizer = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "${stringResource(R.string.vibe_dialog_title)} →",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlowCyan,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("customize_vibration_patterns_trigger")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color(0xFF1E293B))
                    )

                    // Global Theme Toggle Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { viewModel.setNightMode(!isNightMode) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isNightMode) Icons.Default.DarkMode else Icons.Default.LightMode,
                                contentDescription = null,
                                tint = if (isNightMode) GlowCyan else GlowAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isNightMode) {
                                        stringResource(R.string.theme_night_title)
                                    } else {
                                        stringResource(R.string.theme_daylight_title)
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.theme_sub),
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = isNightMode,
                            onCheckedChange = { viewModel.setNightMode(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = GlowCyan,
                                checkedTrackColor = GlowCyan.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.testTag("theme_settings_switch")
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color(0xFF1E293B))
                    )

                    // Calibration Helper Row (Added Modifier.weight(1f) to left Row!)
                    val accuracyText = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> stringResource(R.string.acc_high)
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> stringResource(R.string.acc_medium)
                        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> stringResource(R.string.acc_low)
                        else -> stringResource(R.string.acc_unreliable)
                    }
                    val accuracyColor = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> GlowCyan
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> GlowAmber
                        else -> GlowRed
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showCalibrationDialog = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = GlowCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.helper_cal_title),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.helper_cal_sub),
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accuracyColor.copy(alpha = 0.15f))
                                .border(0.5.dp, accuracyColor, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = accuracyText,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = accuracyColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color(0xFF1E293B))
                    )

                    SettingsSupportDevelopmentSection(
                        isActiveSupporter = donationState.isActiveSupporter,
                        onOpenDonationDialog = { viewModel.openDonationDialog() }
                    )
                }
            }

            if (showGuideDialog) {
                Dialog(
                    onDismissRequest = { showGuideDialog = false },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    OnboardingScreen(
                        onCompleteOnboarding = { showGuideDialog = false },
                        onClose = { showGuideDialog = false }
                    )
                }
            }

            if (showCalibrationDialog) {
                Dialog(
                    onDismissRequest = { showCalibrationDialog = false },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    CalibrationScreen(
                        viewModel = viewModel,
                        onDismiss = { showCalibrationDialog = false }
                    )
                }
            }

            if (showVibrationCustomizer) {
                VibrationCustomizerDialog(
                    viewModel = viewModel,
                    onDismiss = { showVibrationCustomizer = false }
                )
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@Composable
fun AxisDisplay(label: String, value: Float, color: Color, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = TextMuted,
            letterSpacing = 1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = String.format(Locale.US, "%+.1f", value),
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = color
        )
        Text(
            text = "µT",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = TextMuted
        )
    }
}

@Composable
fun RadarSweepCanvas(emfMag: Float, maxThreshold: Float, accentColor: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "RadarSweep")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearEasing)
        ),
        label = "RadarSweepRotation"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val center = Offset(width / 2f, height / 2f)
        val radius = minOf(width, height) / 2f

        drawCircle(
            color = accentColor.copy(alpha = 0.1f),
            radius = radius * 0.33f,
            center = center,
            style = Stroke(width = 1f)
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.1f),
            radius = radius * 0.66f,
            center = center,
            style = Stroke(width = 1f)
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.2f),
            radius = radius * 0.95f,
            center = center,
            style = Stroke(width = 1.5f)
        )

        drawLine(
            color = accentColor.copy(alpha = 0.15f),
            start = Offset(0f, height / 2),
            end = Offset(width, height / 2),
            strokeWidth = 1f
        )
        drawLine(
            color = accentColor.copy(alpha = 0.15f),
            start = Offset(width / 2, 0f),
            end = Offset(width / 2, height),
            strokeWidth = 1f
        )

        val rotationRadians = Math.toRadians(rotation.toDouble())
        val sweepX = center.x + radius * 0.95f * cos(rotationRadians).toFloat()
        val sweepY = center.y + radius * 0.95f * sin(rotationRadians).toFloat()

        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.25f)),
                center = center
            ),
            startAngle = rotation - 45f,
            sweepAngle = 45f,
            useCenter = true
        )

        drawLine(
            color = accentColor.copy(alpha = 0.5f),
            start = center,
            end = Offset(sweepX, sweepY),
            strokeWidth = 1.5f
        )

        val maxMagFactor = (emfMag / maxThreshold).coerceIn(0.05f, 1f)
        drawCircle(
            color = accentColor.copy(alpha = 0.15f),
            radius = radius * 0.9f * maxMagFactor,
            center = center
        )
    }
}

@Composable
fun OscilloscopeCanvas(history: List<Float>, accentColor: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .background(Color.Black)
            .border(0.5.dp, Color.DarkGray, RoundedCornerShape(4.dp))
    ) {
        if (history.size < 2) return@Canvas

        val path = Path()
        val width = size.width
        val height = size.height
        val dx = width / 60f

        val maxVal = (history.maxOrNull() ?: 100f).coerceAtLeast(60f)
        val minVal = (history.minOrNull() ?: 0f).coerceAtMost(maxVal - 10f)
        val range = (maxVal - minVal).coerceAtLeast(10f)

        history.forEachIndexed { idx, value ->
            val normalizedY = 1f - ((value - minVal) / range)
            val y = 10.dp.toPx() + normalizedY * (height - 20.dp.toPx())
            val x = idx * dx
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = accentColor,
            style = Stroke(width = 3f)
        )

        val areaPath = Path().apply {
            addPath(path)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.2f), Color.Transparent),
                startY = 0f,
                endY = height
            )
        )
    }
}
