package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EmfUnit
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun RealtimeLineChart(
    history: List<Float>,
    historyX: List<Float> = emptyList(),
    historyY: List<Float> = emptyList(),
    historyZ: List<Float> = emptyList(),
    warningThreshold: Float = 80f,
    emfUnit: EmfUnit = EmfUnit.MICROTESLA,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 160.dp,
    accentColor: Color = GlowCyan,
    showGrid: Boolean = true,
    showLabels: Boolean = true,
    showPulse: Boolean = true,
    showInspector: Boolean = true
) {
    var touchX by remember { mutableStateOf<Float?>(null) }
    var canvasWidthPx by remember { mutableFloatStateOf(0f) }
    var show3AxisBreakdown by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "LivePulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseRadiusAnimation"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseAlphaAnimation"
    )

    val density = LocalDensity.current
    val yAxisPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = with(density) { 8.5.sp.toPx() }
            textAlign = android.graphics.Paint.Align.RIGHT
            isAntiAlias = true
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }
    val xAxisPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = with(density) { 8.sp.toPx() }
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }
    val limitPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#FF1744")
            textSize = with(density) { 8.sp.toPx() }
            textAlign = android.graphics.Paint.Align.RIGHT
            isAntiAlias = true
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }

    val maxPoints = 60
    val displayedPoints = remember(history) { history.takeLast(maxPoints) }
    val currentVal = displayedPoints.lastOrNull() ?: 0f
    val actualPeakVal = displayedPoints.maxOrNull() ?: currentVal
    val maxValInHistory = actualPeakVal.coerceAtLeast(warningThreshold * 1.1f)
    val minValInHistory = (displayedPoints.minOrNull() ?: currentVal).coerceAtMost(0f)
    val avgVal = if (displayedPoints.isNotEmpty()) displayedPoints.average().toFloat() else 0f

    val leftPaddingDp = when {
        !showLabels -> 8.dp
        emfUnit == EmfUnit.MILLIGAUSS -> 48.dp
        else -> 42.dp
    }
    val leftPaddingPx = with(density) { leftPaddingDp.toPx() }
    val rightPaddingPx = with(density) { 12.dp.toPx() }

    val selectedIndex = remember(touchX, canvasWidthPx, displayedPoints.size, leftPaddingPx, rightPaddingPx, show3AxisBreakdown) {
        val tx = touchX
        val drawW = canvasWidthPx - leftPaddingPx - rightPaddingPx
        if (tx != null && !show3AxisBreakdown && drawW > 0f && displayedPoints.size >= 2) {
            val stepX = drawW / (maxPoints - 1).coerceAtLeast(1)
            val clampedX = tx.coerceIn(leftPaddingPx, canvasWidthPx - rightPaddingPx)
            kotlin.math.round((clampedX - leftPaddingPx) / stepX)
                .toInt()
                .coerceIn(0, displayedPoints.size - 1)
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B1120))
            .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: Title + 3-Axis Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (currentVal > warningThreshold) GlowRed else accentColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.realtime_fluctuation_graph),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val baseWaveTitle = stringResource(R.string.magnetic_intensity_wave)
                    val formattedWaveTitle = remember(baseWaveTitle, emfUnit) {
                        when {
                            baseWaveTitle.contains("µT") -> baseWaveTitle.replace("µT", emfUnit.symbol)
                            baseWaveTitle.contains("uT") -> baseWaveTitle.replace("uT", emfUnit.symbol)
                            else -> "$baseWaveTitle (${emfUnit.symbol})"
                        }
                    }
                    Text(
                        text = if (show3AxisBreakdown) {
                            stringResource(R.string.axis_vector_wave)
                        } else {
                            formattedWaveTitle
                        },
                        fontSize = 9.sp,
                        color = TextMuted,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (historyX.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (show3AxisBreakdown) GlowCyan.copy(alpha = 0.25f) else Color(0xFF1E293B))
                        .border(0.5.dp, if (show3AxisBreakdown) GlowCyan else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { show3AxisBreakdown = !show3AxisBreakdown }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("chart_3axis_toggle_button")
                ) {
                    Text(
                        text = if (show3AxisBreakdown) stringResource(R.string.axis_3_on) else stringResource(R.string.axis_3_off),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (show3AxisBreakdown) GlowCyan else TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Row 2: 3 Equal Stat Pills (PEAK / AVG / LIVE)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChartStatPill(
                label = stringResource(R.string.peak_field),
                value = emfUnit.formatValueOnly(actualPeakVal),
                accent = GlowRed,
                modifier = Modifier.weight(1f)
            )
            ChartStatPill(
                label = stringResource(R.string.avg_field),
                value = emfUnit.formatValueOnly(avgVal),
                accent = GlowAmber,
                modifier = Modifier.weight(1f)
            )
            ChartStatPill(
                label = stringResource(R.string.live_field),
                value = emfUnit.formatValueOnly(currentVal),
                accent = accentColor,
                modifier = Modifier.weight(1f)
            )
        }

        // 3-Axis Legend Row when 3-Axis Breakdown is active
        if (show3AxisBreakdown) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AxisLegendDot("X", GlowCyan, emfUnit.formatValueOnly(historyX.lastOrNull() ?: 0f), Modifier.weight(1f))
                AxisLegendDot("Y", GlowAmber, emfUnit.formatValueOnly(historyY.lastOrNull() ?: 0f), Modifier.weight(1f))
                AxisLegendDot("Z", GlowEmerald, emfUnit.formatValueOnly(historyZ.lastOrNull() ?: 0f), Modifier.weight(1f))
            }
        }

        // Selected Inspector Banner (When touched)
        if (showInspector && selectedIndex != null && selectedIndex in displayedPoints.indices) {
            val idx = selectedIndex
            val inspectedVal = displayedPoints[idx]
            val timeOffsetSec = (displayedPoints.size - 1 - idx) * 0.1f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E293B).copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "T -%.1fs", timeOffsetSec),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = GlowCyan
                )
                Text(
                    text = emfUnit.format(inspectedVal),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (inspectedVal > warningThreshold) GlowRed else Color.White
                )
            }
        }

        // Canvas Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF030712))
                .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
                .testTag("realtime_line_chart")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasWidthPx = it.width.toFloat() }
                    .pointerInput(showInspector) {
                        if (!showInspector) return@pointerInput
                        detectTapGestures(
                            onTap = { offset -> touchX = offset.x },
                            onPress = { offset ->
                                touchX = offset.x
                                tryAwaitRelease()
                                touchX = null
                            }
                        )
                    }
                    .pointerInput(showInspector) {
                        if (!showInspector) return@pointerInput
                        detectDragGestures(
                            onDragStart = { offset -> touchX = offset.x },
                            onDragEnd = { touchX = null },
                            onDragCancel = { touchX = null },
                            onDrag = { change, _ ->
                                change.consume()
                                touchX = change.position.x
                            }
                        )
                    }
            ) {
                val width = size.width
                val height = size.height

                val leftPadding = leftPaddingPx
                val rightPadding = rightPaddingPx
                val topPadding = 16.dp.toPx()
                val bottomPadding = if (showLabels) 24.dp.toPx() else 8.dp.toPx()

                val drawWidth = width - leftPadding - rightPadding
                val drawHeight = height - topPadding - bottomPadding
                if (drawWidth <= 0f || drawHeight <= 0f) return@Canvas

                val maxVal: Float
                val minVal: Float
                if (show3AxisBreakdown && historyX.isNotEmpty()) {
                    val peakAxis = max(
                        max(historyX.maxOfOrNull { abs(it) } ?: 50f, historyY.maxOfOrNull { abs(it) } ?: 50f),
                        max(historyZ.maxOfOrNull { abs(it) } ?: 50f, 50f)
                    ) * 1.15f
                    maxVal = peakAxis
                    minVal = -peakAxis
                } else {
                    maxVal = max(warningThreshold * 1.25f, maxValInHistory + 10f)
                    minVal = min(0f, minValInHistory)
                }
                val range = max(10f, maxVal - minVal)

                if (showGrid) {
                    val gridSteps = 4
                    val stepVal = range / gridSteps
                    val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    for (i in 0..gridSteps) {
                        val v = minVal + i * stepVal
                        val normY = 1f - ((v - minVal) / range)
                        val y = topPadding + normY * drawHeight

                        drawLine(
                            color = Color(0xFF1E293B).copy(alpha = 0.6f),
                            start = Offset(leftPadding, y),
                            end = Offset(width - rightPadding, y),
                            strokeWidth = 1f,
                            pathEffect = dashPathEffect
                        )

                        if (showLabels && (i == 0 || i == gridSteps / 2 || i == gridSteps)) {
                            val labelText = emfUnit.formatValueOnly(v)
                            drawContext.canvas.nativeCanvas.drawText(
                                labelText,
                                leftPadding - 6.dp.toPx(),
                                y + 3.dp.toPx(),
                                yAxisPaint
                            )
                        }
                    }

                    val timeSteps = 4
                    for (i in 0..timeSteps) {
                        val x = leftPadding + (i / timeSteps.toFloat()) * drawWidth
                        drawLine(
                            color = Color(0xFF1E293B).copy(alpha = 0.4f),
                            start = Offset(x, topPadding),
                            end = Offset(x, height - bottomPadding),
                            strokeWidth = 1f
                        )
                        if (showLabels && i % 2 == 0) {
                            val timeLabel = when (i) {
                                0 -> "-6s"
                                2 -> "-3s"
                                4 -> "0s"
                                else -> ""
                            }
                            if (timeLabel.isNotEmpty()) {
                                drawContext.canvas.nativeCanvas.drawText(
                                    timeLabel,
                                    x,
                                    height - 6.dp.toPx(),
                                    xAxisPaint
                                )
                            }
                        }
                    }
                }

                if (!show3AxisBreakdown) {
                    val thresholdNormY = 1f - ((warningThreshold - minVal) / range)
                    val thresholdY = topPadding + thresholdNormY * drawHeight
                    if (thresholdY in topPadding..(height - bottomPadding)) {
                        drawLine(
                            color = GlowRed.copy(alpha = 0.7f),
                            start = Offset(leftPadding, thresholdY),
                            end = Offset(width - rightPadding, thresholdY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            emfUnit.format(warningThreshold),
                            width - rightPadding - 4.dp.toPx(),
                            thresholdY - 4.dp.toPx(),
                            limitPaint
                        )
                    }
                } else {
                    val zeroY = topPadding + (1f - ((0f - minVal) / range)) * drawHeight
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(leftPadding, zeroY),
                        end = Offset(width - rightPadding, zeroY),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (show3AxisBreakdown && historyX.size >= 2) {
                    fun drawAxisWave(series: List<Float>, color: Color) {
                        val pts = series.takeLast(maxPoints)
                        if (pts.size < 2) return
                        val stepX = drawWidth / (maxPoints - 1).coerceAtLeast(1)
                        val p = Path()
                        pts.forEachIndexed { i, v ->
                            val px = leftPadding + i * stepX
                            val py = topPadding + (1f - ((v - minVal) / range)) * drawHeight
                            if (i == 0) p.moveTo(px, py) else {
                                val prevX = leftPadding + (i - 1) * stepX
                                val prevY = topPadding + (1f - ((pts[i - 1] - minVal) / range)) * drawHeight
                                val cx = prevX + (px - prevX) / 2f
                                p.cubicTo(cx, prevY, cx, py, px, py)
                            }
                        }
                        drawPath(
                            path = p,
                            color = color,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    drawAxisWave(historyX, GlowCyan)
                    drawAxisWave(historyY, GlowAmber)
                    drawAxisWave(historyZ, GlowEmerald)
                } else if (displayedPoints.size >= 2) {
                    val points = displayedPoints
                    val stepX = drawWidth / (maxPoints - 1).coerceAtLeast(1)

                    val linePath = Path()
                    val areaPath = Path()

                    val firstX = leftPadding
                    val firstY = topPadding + (1f - ((points.first() - minVal) / range)) * drawHeight

                    linePath.moveTo(firstX, firstY)
                    areaPath.moveTo(firstX, height - bottomPadding)
                    areaPath.lineTo(firstX, firstY)

                    for (i in 0 until points.size - 1) {
                        val x0 = leftPadding + i * stepX
                        val y0 = topPadding + (1f - ((points[i] - minVal) / range)) * drawHeight
                        val x1 = leftPadding + (i + 1) * stepX
                        val y1 = topPadding + (1f - ((points[i + 1] - minVal) / range)) * drawHeight

                        val controlX = x0 + (x1 - x0) / 2f
                        linePath.cubicTo(controlX, y0, controlX, y1, x1, y1)
                        areaPath.cubicTo(controlX, y0, controlX, y1, x1, y1)
                    }

                    val lastX = leftPadding + (points.size - 1) * stepX
                    val lastY = topPadding + (1f - ((points.last() - minVal) / range)) * drawHeight

                    areaPath.lineTo(lastX, height - bottomPadding)
                    areaPath.close()

                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.35f),
                                accentColor.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            startY = topPadding,
                            endY = height - bottomPadding
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = accentColor.copy(alpha = 0.35f),
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    if (showPulse) {
                        drawCircle(accentColor.copy(alpha = pulseAlpha), pulseRadius.dp.toPx(), Offset(lastX, lastY))
                        drawCircle(Color.White, 4.dp.toPx(), Offset(lastX, lastY))
                        drawCircle(accentColor, 2.5.dp.toPx(), Offset(lastX, lastY))
                    }

                    val selIdx = selectedIndex
                    if (showInspector && selIdx != null && selIdx in points.indices) {
                        val inspectX = leftPadding + selIdx * stepX
                        val inspectY = topPadding + (1f - ((points[selIdx] - minVal) / range)) * drawHeight

                        drawLine(
                            color = GlowCyan.copy(alpha = 0.8f),
                            start = Offset(inspectX, topPadding),
                            end = Offset(inspectX, height - bottomPadding),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        )
                        drawCircle(GlowCyan, 6.dp.toPx(), Offset(inspectX, inspectY), style = Stroke(1.5.dp.toPx()))
                        drawCircle(Color.White, 3.dp.toPx(), Offset(inspectX, inspectY))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF060B16))
            .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp)
        )
        Text(
            text = value,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun AxisLegendDot(label: String, color: Color, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label: $value",
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
