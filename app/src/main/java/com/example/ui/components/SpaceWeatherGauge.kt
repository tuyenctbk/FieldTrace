package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SpaceWeatherData
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowGreen
import com.example.ui.theme.GlowRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceWeatherGauge(
    spaceData: SpaceWeatherData?,
    isLoading: Boolean = false,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val kpVal = spaceData?.kpIndex ?: 0f
    val animatedKp by animateFloatAsState(
        targetValue = kpVal,
        animationSpec = tween(durationMillis = 1200),
        label = "kp_gauge_anim"
    )

    val gaugeColor = when {
        spaceData == null -> GlowCyan
        spaceData.kpIndex >= 7.0f -> GlowRed
        spaceData.kpIndex >= 5.0f -> GlowAmber
        spaceData.kpIndex >= 3.0f -> Color(0xFFFFD54F)
        else -> GlowGreen
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF070E1A))
            .border(0.75.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("space_weather_gauge_card")
    ) {
        Column {
            // Header Row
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
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(gaugeColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = gaugeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.space_weather_title),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.noaa_swpc_sub),
                            fontSize = 9.sp,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (spaceData?.isLiveNoaaData == true) GlowGreen.copy(alpha = 0.2f) else Color(0xFF1E293B)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (spaceData != null) {
                            stringResource(R.string.kp_index_fmt, spaceData.kpIndex)
                        } else if (isLoading) {
                            "…"
                        } else {
                            stringResource(R.string.no_link)
                        },
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = if (spaceData?.isLiveNoaaData == true) GlowGreen else TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (spaceData == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isLoading) {
                            stringResource(R.string.noaa_loading)
                        } else {
                            stringResource(R.string.noaa_offline)
                        },
                        fontSize = 10.sp,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GlowCyan,
                            strokeWidth = 2.dp
                        )
                    } else if (onRetry != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1E293B))
                                .clickable { onRetry() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.retry),
                                tint = GlowCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.retry),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlowCyan,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                val impactLabel = when (spaceData.planetaryEmfImpact) {
                    "HIGH" -> stringResource(R.string.kp_high)
                    "MODERATE" -> stringResource(R.string.kp_moderate)
                    "UNSETTLED" -> stringResource(R.string.kp_unsettled)
                    "QUIET" -> stringResource(R.string.kp_quiet)
                    else -> spaceData.planetaryEmfImpact
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.size(80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(72.dp)) {
                            val stroke = 8.dp.toPx()
                            val diameter = size.minDimension - stroke
                            val topLeft = Offset(stroke / 2, stroke / 2)
                            val arcSize = Size(diameter, diameter)

                            drawArc(
                                color = Color(0xFF1E293B),
                                startAngle = 135f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )

                            val sweep = (animatedKp / 9.0f) * 270f
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    listOf(GlowGreen, Color(0xFFFFD54F), GlowAmber, GlowRed)
                                ),
                                startAngle = 135f,
                                sweepAngle = sweep.coerceIn(2f, 270f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(Locale.US, "%.1f", animatedKp),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = gaugeColor
                            )
                            Text(
                                text = "Kp",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${spaceData.stormCategory.uppercase()} • $impactLabel",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = gaugeColor,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = spaceData.lastUpdatedText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val windStr = spaceData.solarWindSpeedKmS?.let { "$it km/s" } ?: "—"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.WbSunny,
                                    contentDescription = null,
                                    tint = GlowAmber,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "${stringResource(R.string.solar_wind_label)}: $windStr",
                                    fontSize = 8.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            }

                            val bzStr = spaceData.bzTiltedNt?.let { String.format(Locale.US, "%.1f nT", it) } ?: "—"
                            Text(
                                text = "${stringResource(R.string.bz_label)}: $bzStr",
                                fontSize = 8.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
