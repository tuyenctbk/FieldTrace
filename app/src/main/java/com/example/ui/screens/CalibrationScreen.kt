package com.example.ui.screens

import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.FieldTraceViewModel
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CalibrationScreen(
    viewModel: FieldTraceViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCalibrating by viewModel.isCalibrating.collectAsState()
    val progress by viewModel.calibrationProgress.collectAsState()
    val isCalibrated by viewModel.isCalibrated.collectAsState()
    val accuracy by viewModel.sensorAccuracy.collectAsState()

    val xCoverage by viewModel.xCoverage.collectAsState()
    val yCoverage by viewModel.yCoverage.collectAsState()
    val zCoverage by viewModel.zCoverage.collectAsState()

    val pitch by viewModel.pitch.collectAsState()
    val roll by viewModel.roll.collectAsState()

    val rawMag by viewModel.rawMagnitude.collectAsState()
    val normMag by viewModel.emfMagnitude.collectAsState()
    val biasX by viewModel.biasX.collectAsState()
    val biasY by viewModel.biasY.collectAsState()
    val biasZ by viewModel.biasZ.collectAsState()

    val handleDismiss = {
        if (isCalibrating) {
            viewModel.stopCalibration()
        }
        onDismiss()
    }

    BackHandler { handleDismiss() }

    LaunchedEffect(Unit) {
        if (!isCalibrating && !isCalibrated) {
            viewModel.startCalibration()
        }
    }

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
            // Top Bar Navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    IconButton(
                        onClick = handleDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("calibration_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onboard_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cal_sub),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlowCyan,
                            letterSpacing = 1.4.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.cal_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onBackground,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accuracyColor.copy(alpha = 0.15f))
                        .border(0.75.dp, accuracyColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = accuracyText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accuracyColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Animated Figure-Eight Canvas Visualizer
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .testTag("figure_eight_canvas_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1120)),
                border = BorderStroke(0.75.dp, Color(0xFF1E293B))
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    FigureEightMotionCanvas(
                        pitch = pitch,
                        roll = roll,
                        progress = progress,
                        isCalibrating = isCalibrating
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.cal_overlay_hint),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (progress >= 1f) GlowCyan else Color.White,
                            letterSpacing = 1.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Overall Progress Bar & Metric
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1324)),
                border = BorderStroke(0.75.dp, Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = GlowCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.cal_coverage_title),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%.0f%%", progress * 100f),
                            fontSize = 18.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black,
                            color = if (progress >= 1f) GlowCyan else GlowAmber
                        )
                    }

                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("calibration_progress_bar"),
                        color = if (progress >= 1f) GlowCyan else GlowAmber,
                        trackColor = Color(0xFF1E293B)
                    )

                    // Responsive 3-Axis Sweep Completion Badges (weight(1f) each instead of fixed 95.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AxisSweepMeter(
                            axisLabel = stringResource(R.string.cal_axis_x),
                            coverage = xCoverage,
                            color = GlowCyan,
                            modifier = Modifier.weight(1f)
                        )
                        AxisSweepMeter(
                            axisLabel = stringResource(R.string.cal_axis_y),
                            coverage = yCoverage,
                            color = GlowAmber,
                            modifier = Modifier.weight(1f)
                        )
                        AxisSweepMeter(
                            axisLabel = stringResource(R.string.cal_axis_z),
                            coverage = zCoverage,
                            color = GlowRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Raw vs Normalized Magnetometer Values Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1324)),
                border = BorderStroke(0.75.dp, Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val activeUnit by viewModel.emfUnit.collectAsState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.field_magnitude),
                                fontSize = 9.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeUnit.format(rawMag),
                                fontSize = 15.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = stringResource(R.string.cal_title),
                                fontSize = 9.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeUnit.format(normMag),
                                fontSize = 15.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = GlowCyan,
                                maxLines = 1
                            )
                        }
                    }

                    Text(
                        text = String.format(
                            Locale.US,
                            "ΔX: %.1f | ΔY: %.1f | ΔZ: %.1f %s",
                            activeUnit.convert(biasX),
                            activeUnit.convert(biasY),
                            activeUnit.convert(biasZ),
                            activeUnit.symbol
                        ),
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isCalibrating) {
                                viewModel.stopCalibration()
                            } else {
                                viewModel.startCalibration()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("toggle_calibration_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCalibrating) GlowAmber else GlowCyan
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCalibrating) {
                                stringResource(R.string.cal_stop_btn)
                            } else {
                                stringResource(R.string.cal_start_btn)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = Color.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.resetCalibration() },
                        modifier = Modifier.heightIn(min = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cal_reset_btn),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Button(
                    onClick = handleDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("finish_calibration_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GlowCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.onboard_start),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun AxisSweepMeter(
    axisLabel: String,
    coverage: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = axisLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            )
            Text(
                text = String.format(Locale.US, "%.0f%%", coverage * 100f),
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
        LinearProgressIndicator(
            progress = { coverage.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = color,
            trackColor = Color(0xFF1E293B)
        )
    }
}

@Composable
fun FigureEightMotionCanvas(
    pitch: Float,
    roll: Float,
    progress: Float,
    isCalibrating: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "FigureEightAnimation")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "LoopPhase"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val centerX = width / 2f
        val centerY = height / 2f

        val scaleX = width * 0.35f
        val scaleY = height * 0.22f

        val figureEightPath = Path()
        val numPoints = 100
        for (i in 0..numPoints) {
            val t = (i.toFloat() / numPoints) * 2 * PI.toFloat()
            val x = centerX + scaleX * sin(t)
            val y = centerY + scaleY * sin(t) * cos(t)
            if (i == 0) {
                figureEightPath.moveTo(x, y)
            } else {
                figureEightPath.lineTo(x, y)
            }
        }
        figureEightPath.close()

        drawPath(
            path = figureEightPath,
            color = Color(0xFF1E293B),
            style = Stroke(
                width = 4.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
            )
        )

        val activeColor = if (progress >= 1f) GlowCyan else GlowAmber
        drawPath(
            path = figureEightPath,
            color = activeColor.copy(alpha = 0.4f + progress * 0.4f),
            style = Stroke(
                width = (3 + progress * 3).dp.toPx(),
                cap = StrokeCap.Round
            )
        )

        val tBeam = animPhase
        val beamX = centerX + scaleX * sin(tBeam)
        val beamY = centerY + scaleY * sin(tBeam) * cos(tBeam)

        drawCircle(
            color = activeColor.copy(alpha = 0.3f),
            radius = 16.dp.toPx(),
            center = Offset(beamX, beamY)
        )
        drawCircle(
            color = Color.White,
            radius = 6.dp.toPx(),
            center = Offset(beamX, beamY)
        )
        drawCircle(
            color = activeColor,
            radius = 4.dp.toPx(),
            center = Offset(beamX, beamY)
        )

        val clampedRoll = roll.coerceIn(-45f, 45f) / 45f
        val clampedPitch = pitch.coerceIn(-45f, 45f) / 45f

        val deviceX = centerX + clampedRoll * scaleX
        val deviceY = centerY - clampedPitch * scaleY

        drawCircle(
            color = GlowCyan.copy(alpha = 0.2f),
            radius = 20.dp.toPx(),
            center = Offset(deviceX, deviceY)
        )
        drawCircle(
            color = GlowCyan,
            radius = 8.dp.toPx(),
            center = Offset(deviceX, deviceY),
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = Color.White,
            radius = 3.dp.toPx(),
            center = Offset(deviceX, deviceY)
        )
    }
}
