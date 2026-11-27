package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.EmfUnit
import com.example.data.LiveSpatialEmfSample
import com.example.data.TracePoint
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

enum class HeatmapMapMode {
    GRID,
    THERMAL,
    HYBRID
}

@Composable
fun SpatialHeatmapGrid(
    points: List<TracePoint>,
    threshold: Float = 80f,
    emfUnit: EmfUnit = EmfUnit.MICROTESLA,
    liveSamples: List<LiveSpatialEmfSample> = emptyList(),
    currentGridPos: Pair<Float, Float> = 0.5f to 0.5f,
    modifier: Modifier = Modifier
) {
    var heatRadiusDp by remember { mutableFloatStateOf(30f) }
    var minCutoffEmf by remember { mutableFloatStateOf(15f) }
    var showControls by remember { mutableStateOf(false) }
    var mapMode by remember { mutableStateOf(HeatmapMapMode.HYBRID) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var selectedPointIndex by remember { mutableStateOf<Int?>(null) }

    val peakPoint = remember(points) { points.maxByOrNull { it.emfMagnitude } }
    val peakPointIndex = remember(points, peakPoint) {
        if (peakPoint != null) points.indexOf(peakPoint) else null
    }

    val selectedPoint = selectedPointIndex?.let { idx ->
        if (idx in points.indices) points[idx] else null
    }

    val infiniteTransition = rememberInfiniteTransition(label = "SpatialPeakPulse")
    val peakPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PeakReticlePulse"
    )

    val density = LocalDensity.current
    val xTextPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = with(density) { 9.dp.toPx() }
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }
    }
    val yTextPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = with(density) { 9.dp.toPx() }
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = android.graphics.Paint.Align.RIGHT
            isAntiAlias = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("spatial_heatmap_grid_container"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Control Bar Header & Mode Selector (2-Row Layout so mode pills never squash title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0F172A))
                .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GridOn,
                        contentDescription = null,
                        tint = GlowCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.spatial_heatmap),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showControls = !showControls },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showControls) GlowAmber.copy(alpha = 0.2f) else Color(0xFF1E293B))
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.heatmap_controls),
                        tint = if (showControls) GlowAmber else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Full-Width Mode Selector Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeatmapMapMode.entries.forEach { mode ->
                    val isSelected = mapMode == mode
                    val modeLabel = when (mode) {
                        HeatmapMapMode.GRID -> stringResource(R.string.heatmap_grid)
                        HeatmapMapMode.THERMAL -> stringResource(R.string.heatmap_thermal)
                        HeatmapMapMode.HYBRID -> stringResource(R.string.heatmap_hybrid)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) GlowCyan.copy(alpha = 0.25f) else Color(0xFF060B16))
                            .border(0.5.dp, if (isSelected) GlowCyan else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable { mapMode = mode }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = modeLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) GlowCyan else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Expanded Tuning Sliders
        AnimatedVisibility(visible = showControls) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1120)),
                border = BorderStroke(0.5.dp, Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.heat_blur_radius),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(Locale.US, "%.0f dp", heatRadiusDp),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = GlowCyan
                        )
                    }
                    Slider(
                        value = heatRadiusDp,
                        onValueChange = { heatRadiusDp = it },
                        valueRange = 14f..54f,
                        colors = SliderDefaults.colors(thumbColor = GlowCyan, activeTrackColor = GlowCyan)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.noise_floor_cutoff),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = emfUnit.format(minCutoffEmf),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = GlowAmber
                        )
                    }
                    Slider(
                        value = minCutoffEmf,
                        onValueChange = { minCutoffEmf = it },
                        valueRange = 0f..60f,
                        colors = SliderDefaults.colors(thumbColor = GlowAmber, activeTrackColor = GlowAmber)
                    )
                }
            }
        }

        // Coordinate-Based Spatial Canvas Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF070C15))
                .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("spatial_heatmap_canvas")
                    .pointerInput(points, zoomScale) {
                        detectTapGestures { tapOffset ->
                            if (points.isEmpty()) return@detectTapGestures

                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val pad = 36.dp.toPx()

                            val latitudes = points.map { it.latitude }
                            val longitudes = points.map { it.longitude }
                            val minLat = latitudes.minOrNull() ?: 0.0
                            val maxLat = latitudes.maxOrNull() ?: 0.0
                            val minLon = longitudes.minOrNull() ?: 0.0
                            val maxLon = longitudes.maxOrNull() ?: 0.0
                            val rawLatRange = maxLat - minLat
                            val rawLonRange = maxLon - minLon

                            var closestIdx: Int? = null
                            var minDistance = Float.MAX_VALUE

                            points.forEachIndexed { index, pt ->
                                val normX = if (rawLonRange < 1e-6) 0.5 else (pt.longitude - minLon) / rawLonRange
                                val normY = if (rawLatRange < 1e-6) 0.5 else 1.0 - ((pt.latitude - minLat) / rawLatRange)
                                val baseCx = pad + normX.toFloat() * (w - 2 * pad)
                                val baseCy = pad + normY.toFloat() * (h - 2 * pad)

                                val cx = w / 2 + (baseCx - w / 2) * zoomScale
                                val cy = h / 2 + (baseCy - h / 2) * zoomScale

                                val dist = sqrt((tapOffset.x - cx).pow(2) + (tapOffset.y - cy).pow(2))
                                if (dist < minDistance && dist < 44.dp.toPx()) {
                                    minDistance = dist
                                    closestIdx = index
                                }
                            }
                            selectedPointIndex = closestIdx
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val pad = 36.dp.toPx()
                if (w <= 2 * pad || h <= 2 * pad) return@Canvas

                if (mapMode == HeatmapMapMode.GRID || mapMode == HeatmapMapMode.HYBRID) {
                    val numGridLines = 5
                    val stepX = (w - 2 * pad) / numGridLines
                    val stepY = (h - 2 * pad) / numGridLines
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)

                    for (i in 0..numGridLines) {
                        val gx = pad + i * stepX
                        drawLine(
                            color = Color(0xFF1E293B).copy(alpha = 0.65f),
                            start = Offset(gx, pad),
                            end = Offset(gx, h - pad),
                            strokeWidth = 1f,
                            pathEffect = dashEffect
                        )
                        val valX = ((i.toFloat() / numGridLines) * 20f - 10f).toInt()
                        val labelX = if (valX > 0) "+${valX}m" else "${valX}m"
                        drawContext.canvas.nativeCanvas.drawText(labelX, gx, h - 10.dp.toPx(), xTextPaint)
                    }

                    for (j in 0..numGridLines) {
                        val gy = pad + j * stepY
                        drawLine(
                            color = Color(0xFF1E293B).copy(alpha = 0.65f),
                            start = Offset(pad, gy),
                            end = Offset(w - pad, gy),
                            strokeWidth = 1f,
                            pathEffect = dashEffect
                        )
                        val valY = (10f - (j.toFloat() / numGridLines) * 20f).toInt()
                        val labelY = if (valY > 0) "+${valY}m" else "${valY}m"
                        drawContext.canvas.nativeCanvas.drawText(labelY, pad - 6.dp.toPx(), gy + 3.dp.toPx(), yTextPaint)
                    }

                    drawLine(GlowCyan.copy(alpha = 0.28f), Offset(w / 2, pad / 2), Offset(w / 2, h - pad / 2), 1.5f)
                    drawLine(GlowCyan.copy(alpha = 0.28f), Offset(pad / 2, h / 2), Offset(w - pad / 2, h / 2), 1.5f)
                }

                if (points.isEmpty()) {
                    if (liveSamples.isNotEmpty()) {
                        val radiusPx = heatRadiusDp.dp.toPx() * zoomScale
                        val maxEmf = (liveSamples.maxOfOrNull { it.emfMagnitude } ?: 100f).coerceAtLeast(threshold * 1.15f)
                        val rangeSpan = (maxEmf - minCutoffEmf).coerceAtLeast(1f)

                        val liveOffsets = liveSamples.map { pt ->
                            val baseCx = pad + pt.gridX * (w - 2 * pad)
                            val baseCy = pad + pt.gridY * (h - 2 * pad)
                            Offset(
                                w / 2 + (baseCx - w / 2) * zoomScale,
                                h / 2 + (baseCy - h / 2) * zoomScale
                            )
                        }

                        if (mapMode == HeatmapMapMode.THERMAL || mapMode == HeatmapMapMode.HYBRID) {
                            val modeRadiusBoost = if (mapMode == HeatmapMapMode.THERMAL) 1.35f else 1.0f
                            liveSamples.forEachIndexed { idx, pt ->
                                if (pt.emfMagnitude >= minCutoffEmf) {
                                    val c = liveOffsets[idx]
                                    val frac = ((pt.emfMagnitude - minCutoffEmf) / rangeSpan).coerceIn(0f, 1f)
                                    val col = heatColorForValue(pt.emfMagnitude, threshold)
                                    val r = radiusPx * modeRadiusBoost * (0.7f + frac * 0.65f)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(col.copy(alpha = 0.55f), col.copy(alpha = 0.18f), Color.Transparent),
                                            center = c,
                                            radius = r
                                        ),
                                        radius = r,
                                        center = c
                                    )
                                }
                            }
                        }

                        if (mapMode == HeatmapMapMode.GRID || mapMode == HeatmapMapMode.HYBRID) {
                            for (i in 0 until liveOffsets.size - 1) {
                                drawLine(Color.White.copy(alpha = 0.22f), liveOffsets[i], liveOffsets[i + 1], 1.dp.toPx())
                            }
                            liveSamples.forEachIndexed { idx, pt ->
                                drawCircle(
                                    color = heatColorForValue(pt.emfMagnitude, threshold),
                                    radius = if (mapMode == HeatmapMapMode.GRID) 4.dp.toPx() else 2.5.dp.toPx(),
                                    center = liveOffsets[idx]
                                )
                            }
                        }
                    }

                    val curBaseX = pad + currentGridPos.first * (w - 2 * pad)
                    val curBaseY = pad + currentGridPos.second * (h - 2 * pad)
                    val curOffset = Offset(
                        w / 2 + (curBaseX - w / 2) * zoomScale,
                        h / 2 + (curBaseY - h / 2) * zoomScale
                    )
                    drawCircle(
                        color = GlowCyan.copy(alpha = 0.35f),
                        radius = 14.dp.toPx() * peakPulse,
                        center = curOffset,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(Color.White, radius = 4.dp.toPx(), center = curOffset)
                    return@Canvas
                }

                val latitudes = points.map { it.latitude }
                val longitudes = points.map { it.longitude }
                val minLat = latitudes.minOrNull() ?: 0.0
                val maxLat = latitudes.maxOrNull() ?: 0.0
                val minLon = longitudes.minOrNull() ?: 0.0
                val maxLon = longitudes.maxOrNull() ?: 0.0
                val rawLatRange = maxLat - minLat
                val rawLonRange = maxLon - minLon

                val canvasOffsets = points.map { pt ->
                    val normX = if (rawLonRange < 1e-6) 0.5 else (pt.longitude - minLon) / rawLonRange
                    val normY = if (rawLatRange < 1e-6) 0.5 else 1.0 - ((pt.latitude - minLat) / rawLatRange)
                    val baseCx = pad + normX.toFloat() * (w - 2 * pad)
                    val baseCy = pad + normY.toFloat() * (h - 2 * pad)

                    Offset(
                        w / 2 + (baseCx - w / 2) * zoomScale,
                        h / 2 + (baseCy - h / 2) * zoomScale
                    )
                }

                val radiusPx = heatRadiusDp.dp.toPx() * zoomScale
                val maxEmfInSession = (points.maxOfOrNull { it.emfMagnitude } ?: 100f).coerceAtLeast(threshold * 1.25f)
                val rangeSpan = (maxEmfInSession - minCutoffEmf).coerceAtLeast(1f)

                if (mapMode == HeatmapMapMode.THERMAL || mapMode == HeatmapMapMode.HYBRID) {
                    val thermalBoost = if (mapMode == HeatmapMapMode.THERMAL) 1.35f else 1.0f
                    val alphaBoost = if (mapMode == HeatmapMapMode.THERMAL) 0.72f else 0.52f

                    points.forEachIndexed { idx, pt ->
                        if (pt.emfMagnitude >= minCutoffEmf) {
                            val center = canvasOffsets[idx]
                            val intensityFraction = ((pt.emfMagnitude - minCutoffEmf) / rangeSpan).coerceIn(0f, 1f)
                            val col = heatColorForValue(pt.emfMagnitude, threshold)
                            val blobR = radiusPx * thermalBoost * (0.75f + intensityFraction * 0.65f)

                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        col.copy(alpha = alphaBoost),
                                        col.copy(alpha = alphaBoost * 0.32f),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = blobR
                                ),
                                radius = blobR,
                                center = center
                            )

                            if (mapMode == HeatmapMapMode.THERMAL && pt.emfMagnitude >= threshold * 0.7f) {
                                drawCircle(
                                    color = col.copy(alpha = 0.4f),
                                    radius = blobR * 0.45f,
                                    center = center,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }
                    }
                }

                if (mapMode == HeatmapMapMode.GRID || mapMode == HeatmapMapMode.HYBRID) {
                    for (i in 0 until canvasOffsets.size - 1) {
                        drawLine(
                            color = Color.White.copy(alpha = if (mapMode == HeatmapMapMode.GRID) 0.42f else 0.25f),
                            start = canvasOffsets[i],
                            end = canvasOffsets[i + 1],
                            strokeWidth = if (mapMode == HeatmapMapMode.GRID) 1.6.dp.toPx() else 1.dp.toPx()
                        )
                    }
                }

                points.forEachIndexed { idx, pt ->
                    val center = canvasOffsets[idx]
                    val isSelected = selectedPointIndex == idx
                    val isPeak = peakPointIndex == idx && pt.emfMagnitude >= threshold * 0.65f
                    val nodeColor = heatColorForValue(pt.emfMagnitude, threshold)

                    if (isPeak) {
                        drawCircle(
                            color = GlowRed.copy(alpha = 0.42f),
                            radius = 15.dp.toPx() * peakPulse,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        drawCircle(
                            color = GlowRed,
                            radius = 9.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }

                    if (isSelected) {
                        drawCircle(
                            color = Color.White,
                            radius = 12.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    val nodeRadius = when {
                        isSelected -> 5.5.dp.toPx()
                        mapMode == HeatmapMapMode.GRID -> 4.5.dp.toPx()
                        mapMode == HeatmapMapMode.THERMAL -> 2.2.dp.toPx()
                        else -> 3.5.dp.toPx()
                    }
                    drawCircle(
                        color = if (isPeak) GlowRed else nodeColor,
                        radius = nodeRadius,
                        center = center
                    )
                }
            }

            // Accessible Zoom & Recenter Control Buttons Overlay (48dp touch target)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(2.5f) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.82f))
                            .border(0.5.dp, Color(0xFF1E293B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "+", tint = GlowCyan, modifier = Modifier.size(16.dp))
                    }
                }

                IconButton(
                    onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.75f) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.82f))
                            .border(0.5.dp, Color(0xFF1E293B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Default.Remove, contentDescription = "-", tint = GlowCyan, modifier = Modifier.size(16.dp))
                    }
                }

                IconButton(
                    onClick = { zoomScale = 1.0f; selectedPointIndex = null },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.82f))
                            .border(0.5.dp, Color(0xFF1E293B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Default.CenterFocusStrong, contentDescription = "Reset", tint = GlowAmber, modifier = Modifier.size(16.dp))
                    }
                }
            }

            val midLow = emfUnit.formatValueOnly(threshold * 0.5f)
            val highVal = emfUnit.formatValueOnly(threshold)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegendItem(label = "<$midLow", color = GlowCyan)
                    LegendItem(label = "$midLow-$highVal", color = GlowAmber)
                    LegendItem(label = ">$highVal ${emfUnit.symbol}", color = GlowRed)
                }
            }
        }

        // Inspector Tooltip Panel
        selectedPoint?.let { pt ->
            var showPhotoDialog by remember(pt.id) { mutableStateOf(false) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("heatmap_inspector_card"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(0.5.dp, GlowCyan)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.inspected_spatial_node),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlowCyan,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (pt.latitude == 0.0 && pt.longitude == 0.0) {
                                    stringResource(R.string.indoor_grid)
                                } else {
                                    stringResource(R.string.gps_coords_fmt, pt.latitude, pt.longitude)
                                },
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "X:%.1f Y:%.1f Z:%.1f %s",
                                    emfUnit.convert(pt.emfX),
                                    emfUnit.convert(pt.emfY),
                                    emfUnit.convert(pt.emfZ),
                                    emfUnit.symbol
                                ),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = emfUnit.format(pt.emfMagnitude),
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = heatColorForValue(pt.emfMagnitude, threshold),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(text = stringResource(R.string.live_field), fontSize = 8.sp, color = TextMuted)
                        }
                    }

                    if (!pt.photoPath.isNullOrBlank()) {
                        Button(
                            onClick = { showPhotoDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GlowAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_photo_attached),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                    }
                }

                if (showPhotoDialog && !pt.photoPath.isNullOrBlank()) {
                    Dialog(
                        onDismissRequest = { showPhotoDialog = false }
                    ) {
                        BackHandler { showPhotoDialog = false }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Black)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_photo_attached),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = GlowAmber
                                )
                                coil.compose.AsyncImage(
                                    model = pt.photoPath,
                                    contentDescription = stringResource(R.string.ai_photo_attached),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(280.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Button(
                                    onClick = { showPhotoDialog = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.btn_close),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun heatColorForValue(emf: Float, threshold: Float): Color {
    val ratio = emf / threshold.coerceAtLeast(1f)
    return when {
        ratio >= 1.0f -> GlowRed
        ratio >= 0.65f -> GlowAmber
        ratio >= 0.35f -> GlowEmerald
        else -> GlowCyan
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = Color.White)
    }
}
