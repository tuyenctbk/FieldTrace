package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EmfUnit
import com.example.data.LiveSpatialEmfSample
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.hypot

@Composable
fun RealtimeEmfHeatmapOverlay(
    emfMag: Float,
    threshold: Float = 80f,
    samples: List<LiveSpatialEmfSample> = emptyList(),
    currentGridPos: Pair<Float, Float> = 0.5f to 0.5f,
    emfUnit: EmfUnit = EmfUnit.MICROTESLA,
    isPaused: Boolean = false,
    onTogglePause: (() -> Unit)? = null,
    onClearGrid: (() -> Unit)? = null,
    onStampPoint: ((Float, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    showControlsHeader: Boolean = true,
    alphaMultiplier: Float = 0.92f
) {
    var inspectedSample by remember { mutableStateOf<LiveSpatialEmfSample?>(null) }

    val infiniteTransition = rememberInfiniteTransition(label = "RealtimeHeatmapPulse")
    val pulseFactor by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "CursorPulse"
    )
    val radarRipple by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "RadarRipple"
    )

    val density = LocalDensity.current
    val axisLabelPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = with(density) { 8.5.sp.toPx() }
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }
    }
    val peakBadgePaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.sp.toPx() }
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }
    }

    val peakSample = remember(samples) { samples.maxByOrNull { it.emfMagnitude } }

    val gridCols = 12
    val gridRows = 8
    val cellHeatGrid = remember(samples, threshold) {
        val maxGrid = FloatArray(gridCols * gridRows)
        samples.forEach { pt ->
            val col = (pt.gridX * gridCols).toInt().coerceIn(0, gridCols - 1)
            val row = (pt.gridY * gridRows).toInt().coerceIn(0, gridRows - 1)
            val idx = row * gridCols + col
            if (pt.emfMagnitude > maxGrid[idx]) {
                maxGrid[idx] = pt.emfMagnitude
            }
        }
        maxGrid
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("realtime_emf_heatmap_overlay")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("realtime_emf_heatmap_canvas")
                .pointerInput(samples, onStampPoint) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val padH = 22.dp.toPx()
                        val padTop = if (showControlsHeader) 42.dp.toPx() else 16.dp.toPx()
                        val padBottom = if (showControlsHeader) 36.dp.toPx() else 16.dp.toPx()
                        val drawW = (w - 2 * padH).coerceAtLeast(1f)
                        val drawH = (h - padTop - padBottom).coerceAtLeast(1f)

                        var nearest: LiveSpatialEmfSample? = null
                        var bestDist = 34.dp.toPx()
                        samples.forEach { pt ->
                            val px = padH + pt.gridX * drawW
                            val py = padTop + pt.gridY * drawH
                            val d = hypot(tap.x - px, tap.y - py)
                            if (d < bestDist) {
                                bestDist = d
                                nearest = pt
                            }
                        }

                        if (nearest != null) {
                            inspectedSample = nearest
                        } else {
                            inspectedSample = null
                            val normX = ((tap.x - padH) / drawW).coerceIn(0.04f, 0.96f)
                            val normY = ((tap.y - padTop) / drawH).coerceIn(0.04f, 0.96f)
                            onStampPoint?.invoke(normX, normY)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val padH = 22.dp.toPx()
            val padTop = if (showControlsHeader) 42.dp.toPx() else 16.dp.toPx()
            val padBottom = if (showControlsHeader) 36.dp.toPx() else 16.dp.toPx()
            val drawW = (w - 2 * padH).coerceAtLeast(1f)
            val drawH = (h - padTop - padBottom).coerceAtLeast(1f)

            val safeThreshold = threshold.coerceAtLeast(1f)
            val cellW = drawW / gridCols
            val cellH = drawH / gridRows
            for (r in 0 until gridRows) {
                for (c in 0 until gridCols) {
                    val cellEmf = cellHeatGrid[r * gridCols + c]
                    if (cellEmf > 1f) {
                        val norm = (cellEmf / (safeThreshold * 1.2f)).coerceIn(0.05f, 1f)
                        val cellColor = thermalColorForRatio(cellEmf / safeThreshold)
                        drawRoundRect(
                            color = cellColor.copy(alpha = (0.08f + norm * 0.24f) * alphaMultiplier),
                            topLeft = Offset(padH + c * cellW + 1f, padTop + r * cellH + 1f),
                            size = Size((cellW - 2f).coerceAtLeast(1f), (cellH - 2f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
            val majorCols = 6
            val majorRows = 4

            for (i in 0..majorCols) {
                val gx = padH + (i.toFloat() / majorCols) * drawW
                val isCenter = i == majorCols / 2
                drawLine(
                    color = if (isCenter) GlowCyan.copy(alpha = 0.28f) else Color(0xFF1E293B).copy(alpha = 0.65f),
                    start = Offset(gx, padTop),
                    end = Offset(gx, padTop + drawH),
                    strokeWidth = if (isCenter) 1.2.dp.toPx() else 0.8.dp.toPx(),
                    pathEffect = if (isCenter) null else dashEffect
                )
                if (showControlsHeader && i % 2 == 0) {
                    val meters = ((i.toFloat() / majorCols) * 10f - 5f).toInt()
                    val label = if (meters > 0) "+${meters}m" else "${meters}m"
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        gx,
                        padTop + drawH + 12.dp.toPx(),
                        axisLabelPaint
                    )
                }
            }

            for (j in 0..majorRows) {
                val gy = padTop + (j.toFloat() / majorRows) * drawH
                val isCenter = j == majorRows / 2
                drawLine(
                    color = if (isCenter) GlowCyan.copy(alpha = 0.28f) else Color(0xFF1E293B).copy(alpha = 0.65f),
                    start = Offset(padH, gy),
                    end = Offset(padH + drawW, gy),
                    strokeWidth = if (isCenter) 1.2.dp.toPx() else 0.8.dp.toPx(),
                    pathEffect = if (isCenter) null else dashEffect
                )
            }

            drawRoundRect(
                color = GlowCyan.copy(alpha = 0.2f),
                topLeft = Offset(padH, padTop),
                size = Size(drawW, drawH),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )

            val baseRadiusPx = (minOf(drawW, drawH) * 0.14f).coerceIn(20.dp.toPx(), 46.dp.toPx())
            val maxRecency = samples.size.coerceAtLeast(1)

            samples.forEachIndexed { idx, pt ->
                val cx = padH + pt.gridX * drawW
                val cy = padTop + pt.gridY * drawH
                val center = Offset(cx, cy)

                val ratio = (pt.emfMagnitude / threshold.coerceAtLeast(1f)).coerceIn(0f, 2f)
                val recencyFactor = 0.45f + 0.55f * ((idx + 1).toFloat() / maxRecency)
                val heatColor = thermalColorForRatio(ratio)
                val blobRadius = baseRadiusPx * (0.65f + (ratio.coerceAtMost(1.4f)) * 0.55f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            heatColor.copy(alpha = (0.48f * recencyFactor * alphaMultiplier).coerceAtMost(0.85f)),
                            heatColor.copy(alpha = (0.18f * recencyFactor * alphaMultiplier).coerceAtMost(0.45f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = blobRadius
                    ),
                    radius = blobRadius,
                    center = center
                )

                if (ratio >= 0.72f) {
                    drawCircle(
                        color = heatColor.copy(alpha = 0.42f * recencyFactor),
                        radius = blobRadius * 0.46f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                drawCircle(
                    color = heatColor.copy(alpha = 0.85f * recencyFactor),
                    radius = if (ratio >= 1f) 3.dp.toPx() else 2.dp.toPx(),
                    center = center
                )
            }

            val recentTrail = samples.takeLast(28)
            if (recentTrail.size >= 2) {
                val trailPath = Path()
                recentTrail.forEachIndexed { i, pt ->
                    val px = padH + pt.gridX * drawW
                    val py = padTop + pt.gridY * drawH
                    if (i == 0) trailPath.moveTo(px, py) else trailPath.lineTo(px, py)
                }
                drawPath(
                    path = trailPath,
                    color = Color.White.copy(alpha = 0.35f),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            if (peakSample != null && samples.size >= 2) {
                val px = padH + peakSample.gridX * drawW
                val py = padTop + peakSample.gridY * drawH
                val peakColor = thermalColorForRatio(peakSample.emfMagnitude / threshold.coerceAtLeast(1f))

                drawCircle(
                    color = peakColor.copy(alpha = 0.35f),
                    radius = 12.dp.toPx() * pulseFactor,
                    center = Offset(px, py),
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(
                    color = peakColor,
                    radius = 5.dp.toPx(),
                    center = Offset(px, py),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                val badgeText = "PK ${emfUnit.format(peakSample.emfMagnitude)}"
                drawContext.canvas.nativeCanvas.drawText(
                    badgeText,
                    px.coerceIn(padH + 34.dp.toPx(), padH + drawW - 34.dp.toPx()),
                    (py - 12.dp.toPx()).coerceAtLeast(padTop + 12.dp.toPx()),
                    peakBadgePaint
                )
            }

            val curX = padH + currentGridPos.first.coerceIn(0.04f, 0.96f) * drawW
            val curY = padTop + currentGridPos.second.coerceIn(0.04f, 0.96f) * drawH
            val curOffset = Offset(curX, curY)
            val liveColor = thermalColorForRatio(emfMag / threshold.coerceAtLeast(1f))

            val rippleRadius = (8.dp.toPx() + radarRipple * 26.dp.toPx())
            drawCircle(
                color = liveColor.copy(alpha = (1f - radarRipple) * 0.55f),
                radius = rippleRadius,
                center = curOffset,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        liveColor.copy(alpha = 0.65f * alphaMultiplier),
                        liveColor.copy(alpha = 0.15f * alphaMultiplier),
                        Color.Transparent
                    ),
                    center = curOffset,
                    radius = 24.dp.toPx() * pulseFactor
                ),
                radius = 24.dp.toPx() * pulseFactor,
                center = curOffset
            )
            val tickLen = 7.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.85f), Offset(curX - tickLen, curY), Offset(curX + tickLen, curY), 1.2.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.85f), Offset(curX, curY - tickLen), Offset(curX, curY + tickLen), 1.2.dp.toPx())
            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = curOffset)
            drawCircle(liveColor, radius = 2.dp.toPx(), center = curOffset)

            inspectedSample?.let { sel ->
                val sx = padH + sel.gridX * drawW
                val sy = padTop + sel.gridY * drawH
                drawCircle(
                    color = Color.White,
                    radius = 10.dp.toPx(),
                    center = Offset(sx, sy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Top HUD Header & Interactive Controls
        if (showControlsHeader) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF060D1A).copy(alpha = 0.88f))
                        .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = stringResource(R.string.canvas_heatmap_overlay),
                        tint = thermalColorForRatio(emfMag / threshold.coerceAtLeast(1f)),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.canvas_heatmap_overlay),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (isPaused) GlowAmber else GlowEmerald)
                    )
                    Text(
                        text = stringResource(R.string.heatmap_samples_fmt, samples.size),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (onTogglePause != null || onClearGrid != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onTogglePause != null) {
                            IconButton(
                                onClick = onTogglePause,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("heatmap_pause_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF060D1A).copy(alpha = 0.88f))
                                        .border(0.5.dp, Color(0xFF1E293B), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = if (isPaused) stringResource(R.string.waveform_live) else stringResource(R.string.waveform_pause),
                                        tint = if (isPaused) GlowEmerald else GlowAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (onClearGrid != null) {
                            IconButton(
                                onClick = {
                                    inspectedSample = null
                                    onClearGrid()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("heatmap_clear_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF060D1A).copy(alpha = 0.88f))
                                        .border(0.5.dp, Color(0xFF1E293B), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = stringResource(R.string.clear_heatmap),
                                        tint = GlowCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Thermal Scale Legend Bar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = emfUnit.formatValueOnly(0f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(GlowCyan, GlowEmerald, GlowAmber, GlowRed)
                            )
                        )
                )
                Text(
                    text = "${emfUnit.formatValueOnly(threshold)}+ ${emfUnit.symbol}",
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = GlowRed
                )
            }
        }

        // Floating Inspected Point Telemetry Pill
        AnimatedVisibility(
            visible = inspectedSample != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 26.dp)
        ) {
            inspectedSample?.let { pt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060D1A).copy(alpha = 0.94f))
                        .border(1.dp, thermalColorForRatio(pt.emfMagnitude / threshold.coerceAtLeast(1f)), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "(%.1fm, %.1fm) • X:%.0f Y:%.0f Z:%.0f %s",
                                (pt.gridX - 0.5f) * 10f,
                                (0.5f - pt.gridY) * 10f,
                                emfUnit.convert(pt.emfX),
                                emfUnit.convert(pt.emfY),
                                emfUnit.convert(pt.emfZ),
                                emfUnit.symbol
                            ),
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = emfUnit.format(pt.emfMagnitude),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            color = thermalColorForRatio(pt.emfMagnitude / threshold.coerceAtLeast(1f))
                        )
                    }
                    IconButton(
                        onClick = { inspectedSample = null },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.btn_close),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun thermalColorForRatio(ratio: Float): Color {
    return when {
        ratio >= 1.0f -> GlowRed
        ratio >= 0.65f -> GlowAmber
        ratio >= 0.35f -> GlowEmerald
        else -> GlowCyan
    }
}
