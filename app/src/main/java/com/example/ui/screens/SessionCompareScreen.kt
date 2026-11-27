package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TracePoint
import com.example.data.TraceSession
import com.example.ui.FieldTraceViewModel
import com.example.ui.components.ComparisonLineChart
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.TextMuted
import kotlinx.coroutines.flow.take
import java.util.Locale

@Composable
fun SessionCompareScreen(
    viewModel: FieldTraceViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    val sessions by viewModel.savedSessions.collectAsState()
    val activeUnit by viewModel.emfUnit.collectAsState()
    val warningThreshold by viewModel.warningThreshold.collectAsState()

    var sessionA by remember { mutableStateOf<TraceSession?>(null) }
    var sessionB by remember { mutableStateOf<TraceSession?>(null) }

    val pointsA = remember { mutableStateListOf<TracePoint>() }
    val pointsB = remember { mutableStateListOf<TracePoint>() }

    var expandedA by remember { mutableStateOf(false) }
    var expandedB by remember { mutableStateOf(false) }

    LaunchedEffect(sessionA) {
        sessionA?.let { sa ->
            viewModel.getPointsForSession(sa.id).take(1).collect { fetched ->
                pointsA.clear()
                pointsA.addAll(fetched)
            }
        } ?: pointsA.clear()
    }

    LaunchedEffect(sessionB) {
        sessionB?.let { sb ->
            viewModel.getPointsForSession(sb.id).take(1).collect { fetched ->
                pointsB.clear()
                pointsB.addAll(fetched)
            }
        } ?: pointsB.clear()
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Custom Nav Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("back_button_comparison")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.btn_close),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.compare_sub),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.compare_title),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Selection Dropdown Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dropdown A
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.5.dp, GlowCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable { expandedA = true }
                        .padding(12.dp)
                        .testTag("compare_dropdown_a")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = stringResource(R.string.compare_session_a),
                                fontSize = 8.sp,
                                color = GlowCyan,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = sessionA?.name ?: "—",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = GlowCyan)
                    }
                    DropdownMenu(
                        expanded = expandedA,
                        onDismissRequest = { expandedA = false },
                        modifier = Modifier.background(Color(0xFF0F172A))
                    ) {
                        sessions.forEach { session ->
                            if (session.id != sessionB?.id) {
                                DropdownMenuItem(
                                    text = { Text(session.name, color = Color.White) },
                                    onClick = {
                                        sessionA = session
                                        expandedA = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Dropdown B
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.5.dp, GlowAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable { expandedB = true }
                        .padding(12.dp)
                        .testTag("compare_dropdown_b")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = stringResource(R.string.compare_session_b),
                                fontSize = 8.sp,
                                color = GlowAmber,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = sessionB?.name ?: "—",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = GlowAmber)
                    }
                    DropdownMenu(
                        expanded = expandedB,
                        onDismissRequest = { expandedB = false },
                        modifier = Modifier.background(Color(0xFF0F172A))
                    ) {
                        sessions.forEach { session ->
                            if (session.id != sessionA?.id) {
                                DropdownMenuItem(
                                    text = { Text(session.name, color = Color.White) },
                                    onClick = {
                                        sessionB = session
                                        expandedB = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Content Area
            if (sessionA == null || sessionB == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0B1324))
                        .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = stringResource(R.string.compare_empty),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ComparisonLineChart(
                        session1 = sessionA!!,
                        points1 = pointsA,
                        session2 = sessionB!!,
                        points2 = pointsB,
                        warningThreshold = warningThreshold,
                        emfUnit = activeUnit,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Comparison matrix cards
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1324)),
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0xFF1E293B))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.compare_sub),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlowCyan,
                                letterSpacing = 1.sp
                            )

                            val peakDeltaConverted = activeUnit.convert(sessionA!!.maxEmf - sessionB!!.maxEmf)
                            MetricComparisonRow(
                                label = stringResource(R.string.compare_peak_delta),
                                valA = activeUnit.format(sessionA!!.maxEmf),
                                valB = activeUnit.format(sessionB!!.maxEmf),
                                compareResult = String.format(Locale.US, "%+.1f %s", peakDeltaConverted, activeUnit.symbol)
                            )

                            val avgDeltaConverted = activeUnit.convert(sessionA!!.avgEmf - sessionB!!.avgEmf)
                            MetricComparisonRow(
                                label = stringResource(R.string.compare_avg_delta),
                                valA = activeUnit.format(sessionA!!.avgEmf),
                                valB = activeUnit.format(sessionB!!.avgEmf),
                                compareResult = String.format(Locale.US, "%+.1f %s", avgDeltaConverted, activeUnit.symbol)
                            )

                            MetricComparisonRow(
                                label = stringResource(R.string.compare_nodes),
                                valA = "${pointsA.size}",
                                valB = "${pointsB.size}",
                                compareResult = String.format(Locale.US, "%+d", pointsA.size - pointsB.size)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetricComparisonRow(
    label: String,
    valA: String,
    valB: String,
    compareResult: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = TextMuted,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = compareResult,
                fontSize = 9.sp,
                color = GlowAmber,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1E293B).copy(alpha = 0.6f))
                    .padding(8.dp)
            ) {
                Text(
                    text = valA,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = GlowCyan,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1E293B).copy(alpha = 0.6f))
                    .padding(8.dp)
            ) {
                Text(
                    text = valB,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = GlowAmber,
                    maxLines = 1
                )
            }
        }
    }
}
