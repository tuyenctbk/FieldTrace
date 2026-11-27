package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.EmfUnit
import com.example.data.ScanHistoryEntity
import com.example.data.TracePoint
import com.example.data.TraceSession
import com.example.ui.FieldTraceViewModel
import com.example.ui.components.CloudProfileSyncCard
import com.example.ui.components.HistoricalTrendLineChart
import com.example.ui.components.PostOperationSupportCard
import com.example.ui.components.ScanHistoryDetailDialog
import com.example.ui.components.ScanHistorySection
import com.example.ui.components.SpatialHeatmapGrid
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import com.example.util.CsvJsonExporter
import com.example.util.GpxExporter
import com.example.util.TraceAnalyticsCalculator
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: FieldTraceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sessions by viewModel.savedSessions.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val warningThreshold by viewModel.warningThreshold.collectAsStateWithLifecycle()
    val donationState by viewModel.donationState.collectAsStateWithLifecycle()
    val activeUnit by viewModel.emfUnit.collectAsStateWithLifecycle()

    var selectedHistoryTab by remember { mutableIntStateOf(0) } // 0 = Scan History (Last 10), 1 = Trace Vault
    var selectedScanForDetail by remember { mutableStateOf<ScanHistoryEntity?>(null) }
    var scanToDelete by remember { mutableStateOf<ScanHistoryEntity?>(null) }
    var showClearScansConfirm by remember { mutableStateOf(false) }

    var selectedSessionForMapViewer by remember { mutableStateOf<TraceSession?>(null) }
    var selectedSessionForExport by remember { mutableStateOf<TraceSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<TraceSession?>(null) }
    var showComparisonScreen by remember { mutableStateOf(false) }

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
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Module Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = stringResource(R.string.vault_title),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.vault_subtitle),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.record_data),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (selectedHistoryTab == 0) "${scanHistory.size}/10" else "${sessions.size}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = GlowCyan
                    )
                }
            }

            // Segmented Switcher: Scan History (Last 10) vs GPS Trace Vault
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF060B16))
                    .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf(
                    0 to stringResource(R.string.tab_scans_fmt, scanHistory.size),
                    1 to stringResource(R.string.tab_traces_fmt, sessions.size)
                )
                tabs.forEach { (idx, label) ->
                    val isSelected = selectedHistoryTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isSelected) GlowCyan.copy(alpha = 0.2f) else Color.Transparent)
                            .border(0.75.dp, if (isSelected) GlowCyan else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable { selectedHistoryTab = idx }
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                            .testTag(if (idx == 0) "history_tab_scans" else "history_tab_traces"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isSelected) GlowCyan else TextMuted,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (selectedHistoryTab == 0) {
                ScanHistorySection(
                    scans = scanHistory,
                    emfUnit = activeUnit,
                    onCaptureSnapshot = { viewModel.captureQuickScanSnapshot() },
                    onSelectScan = { selectedScanForDetail = it },
                    onDeleteScan = { scanToDelete = it },
                    onClearAll = { showClearScansConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                // Cloud Profile & Firestore Sync Card
                val quotaSnapshot by viewModel.quotaSnapshot.collectAsStateWithLifecycle()
                CloudProfileSyncCard(
                    repository = viewModel.repository,
                    quotaSnapshot = quotaSnapshot,
                    modifier = Modifier.fillMaxWidth()
                )

                // Post-Export Value Realization Card (hidden for Active Supporters)
                PostOperationSupportCard(
                    operationMessage = donationState.postOpSuccessMessage,
                    onSupportClick = { viewModel.openDonationDialog() },
                    onDismiss = { viewModel.dismissPostOpSupportCard() }
                )

                if (sessions.size >= 2) {
                    Button(
                        onClick = { showComparisonScreen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("compare_sessions_trigger_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0B1324)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlowCyan)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = GlowCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.compare_title),
                            color = GlowCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (sessions.isEmpty()) {
                    EmptyHistoryPlaceholder()
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("sessions_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            SessionHistoryCard(
                                session = session,
                                emfUnit = activeUnit,
                                onShare = { selectedSessionForExport = session },
                                onDelete = { sessionToDelete = session },
                                onViewMapAndAnalytics = { selectedSessionForMapViewer = session }
                            )
                        }
                    }
                }
            }

            // Export Format Selector Dialog
            selectedSessionForExport?.let { session ->
                AlertDialog(
                    onDismissRequest = { selectedSessionForExport = null },
                    containerColor = Color(0xFF0F172A),
                    title = {
                        Text(
                            text = stringResource(R.string.export_title),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Text(
                            text = session.name,
                            color = TextMuted,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    confirmButton = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel.getPointsForSession(session.id).take(1).collect { points ->
                                            val gpx = GpxExporter.exportToGpx(session, points)
                                            shareTextData(context, session, gpx, "application/gpx+xml", "gpx")
                                            viewModel.onExportCompleted("GPX", points.size)
                                            selectedSessionForExport = null
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GlowCyan)
                            ) {
                                Text(stringResource(R.string.export_gpx), color = Color.Black, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel.getPointsForSession(session.id).take(1).collect { points ->
                                            val csv = CsvJsonExporter.exportToCsv(session, points)
                                            shareTextData(context, session, csv, "text/csv", "csv")
                                            viewModel.onExportCompleted("CSV", points.size)
                                            selectedSessionForExport = null
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.export_csv), color = GlowCyan, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel.getPointsForSession(session.id).take(1).collect { points ->
                                            val json = CsvJsonExporter.exportToJson(session, points)
                                            shareTextData(context, session, json, "application/json", "json")
                                            viewModel.onExportCompleted("JSON", points.size)
                                            selectedSessionForExport = null
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.export_json), color = GlowAmber, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                )
            }

            // Delete Session Confirmation Alert
            sessionToDelete?.let { session ->
                AlertDialog(
                    onDismissRequest = { sessionToDelete = null },
                    containerColor = Color(0xFF0F172A),
                    title = {
                        Text(
                            text = stringResource(R.string.purge_title),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.purge_confirm),
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.deleteSession(session.id)
                                sessionToDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GlowRed)
                        ) {
                            Text(stringResource(R.string.btn_purge), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { sessionToDelete = null }) {
                            Text(stringResource(R.string.btn_cancel), color = TextMuted, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }

            // Full-Screen Interactive Session Map & Analytics Modal
            selectedSessionForMapViewer?.let { session ->
                Dialog(
                    onDismissRequest = { selectedSessionForMapViewer = null },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    TraceSessionViewerModal(
                        session = session,
                        viewModel = viewModel,
                        warningThreshold = warningThreshold,
                        onDismiss = { selectedSessionForMapViewer = null }
                    )
                }
            }

            // Full-Screen Session Comparison Modal
            if (showComparisonScreen) {
                Dialog(
                    onDismissRequest = { showComparisonScreen = false },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    SessionCompareScreen(
                        viewModel = viewModel,
                        onDismiss = { showComparisonScreen = false }
                    )
                }
            }

            // Scan History Detail Review Dialog
            selectedScanForDetail?.let { scan ->
                ScanHistoryDetailDialog(
                    scan = scan,
                    emfUnit = activeUnit,
                    onDelete = {
                        viewModel.deleteScanHistoryItem(scan.id)
                        selectedScanForDetail = null
                    },
                    onDismiss = { selectedScanForDetail = null }
                )
            }

            // Single Scan Finding Delete Confirmation
            scanToDelete?.let { scan ->
                AlertDialog(
                    onDismissRequest = { scanToDelete = null },
                    containerColor = Color(0xFF0F172A),
                    title = {
                        Text(
                            text = stringResource(R.string.purge_title),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Text(
                            text = "${stringResource(R.string.purge_confirm)} (${scan.probableSource})",
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.deleteScanHistoryItem(scan.id)
                                scanToDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GlowRed)
                        ) {
                            Text(stringResource(R.string.btn_purge), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { scanToDelete = null }) {
                            Text(stringResource(R.string.btn_cancel), color = TextMuted, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }

            // Clear All Scan History Confirmation
            if (showClearScansConfirm) {
                AlertDialog(
                    onDismissRequest = { showClearScansConfirm = false },
                    containerColor = Color(0xFF0F172A),
                    title = {
                        Text(
                            text = stringResource(R.string.history_btn_clear),
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.purge_confirm),
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.clearScanHistory()
                                showClearScansConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GlowRed)
                        ) {
                            Text(stringResource(R.string.history_btn_clear), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearScansConfirm = false }) {
                            Text(stringResource(R.string.btn_cancel), color = TextMuted, maxLines = 1, softWrap = false)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@Composable
private fun TraceSessionViewerModal(
    session: TraceSession,
    viewModel: FieldTraceViewModel,
    warningThreshold: Float,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var points by remember(session.id) { mutableStateOf<List<TracePoint>>(emptyList()) }

    LaunchedEffect(session.id) {
        viewModel.getPointsForSession(session.id).take(1).collect { fetched ->
            points = fetched
        }
    }

    val distanceMeters = remember(points) { TraceAnalyticsCalculator.calculateDistanceMeters(points) }
    val durationMs = remember(points) { TraceAnalyticsCalculator.calculateDurationMs(points) }
    val anomalyPct = remember(points, warningThreshold) { TraceAnalyticsCalculator.calculateAnomalyPercentage(points, warningThreshold) }
    val peakPoint = remember(points) { TraceAnalyticsCalculator.getPeakPoint(points) }
    val riskRating = remember(session.maxEmf, anomalyPct) { TraceAnalyticsCalculator.getRiskRating(session.maxEmf, anomalyPct) }

    val formattedDuration = remember(durationMs) {
        val totalSeconds = durationMs / 1000
        val seconds = totalSeconds % 60
        val totalMinutes = totalSeconds / 60
        val minutes = totalMinutes % 60
        val hours = totalMinutes / 60
        if (hours > 0) {
            String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02dm %02ds", minutes, seconds)
        }
    }

    val formattedDate = remember(session.timestamp) {
        val sdf = SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault())
        sdf.format(Date(session.timestamp))
    }

    val riskColor = when (riskRating) {
        "CRITICAL" -> GlowRed
        "ELEVATED" -> GlowAmber
        else -> GlowCyan
    }
    val localizedRisk = when (riskRating) {
        "CRITICAL" -> stringResource(R.string.risk_critical)
        "ELEVATED" -> stringResource(R.string.risk_elevated)
        else -> stringResource(R.string.risk_safe)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Modal Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = stringResource(R.string.historical_spatial_map),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlowCyan,
                    letterSpacing = 1.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = session.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formattedDate,
                    fontSize = 10.sp,
                    color = TextMuted
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("close_session_viewer_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.btn_close),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        val activeUnit by viewModel.emfUnit.collectAsState()
        SpatialHeatmapGrid(
            points = points,
            threshold = warningThreshold,
            emfUnit = activeUnit
        )

        if (points.isNotEmpty()) {
            HistoricalTrendLineChart(
                points = points,
                warningThreshold = warningThreshold,
                emfUnit = activeUnit
            )
        }

        // Session Analytics Card Summary Matrix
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.session_analytics_insights),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        letterSpacing = 1.sp,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(riskColor.copy(alpha = 0.2f))
                            .border(0.5.dp, riskColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = localizedRisk,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = riskColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.path_distance), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (distanceMeters >= 1000) String.format(Locale.US, "%.2f km", distanceMeters / 1000.0) else String.format(Locale.US, "%.1f m", distanceMeters),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite,
                            maxLines = 1
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.duration), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = formattedDuration,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite,
                            maxLines = 1
                        )
                    }

                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(text = stringResource(R.string.anomaly_rate), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = String.format(Locale.US, "%.1f%%", anomalyPct),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (anomalyPct > 20f) GlowRed else GlowCyan,
                            maxLines = 1
                        )
                    }
                }

                HorizontalDivider(color = Color.DarkGray.copy(alpha = 0.5f))

                peakPoint?.let { pt ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = stringResource(R.string.peak_magnitude_node),
                                fontSize = 9.sp,
                                color = GlowAmber,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (pt.latitude == 0.0 && pt.longitude == 0.0) {
                                    stringResource(R.string.indoor_grid)
                                } else {
                                    stringResource(R.string.gps_coords_fmt, pt.latitude, pt.longitude)
                                },
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = activeUnit.format(pt.emfMagnitude),
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            color = GlowRed,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (session.notes.isNotBlank()) {
                    Text(
                        text = session.notes,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }
        }

        // Close Action Button
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(text = stringResource(R.string.btn_close), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
fun EmptyHistoryPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_vault_vector_illustration),
            contentDescription = stringResource(R.string.no_records_title),
            modifier = Modifier.size(120.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.no_records_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.no_records_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
        )
    }
}

@Composable
fun SessionHistoryCard(
    session: TraceSession,
    emfUnit: EmfUnit = EmfUnit.MICROTESLA,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onViewMapAndAnalytics: () -> Unit
) {
    val formattedDate = remember(session.timestamp) {
        val sdf = SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault())
        sdf.format(Date(session.timestamp))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("session_card_${session.id}")
            .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1324)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                val severityColor = when {
                    session.maxEmf > 100f -> GlowRed
                    session.maxEmf > 60f -> GlowAmber
                    else -> GlowCyan
                }
                val severityText = when {
                    session.maxEmf > 100f -> stringResource(R.string.risk_high)
                    session.maxEmf > 60f -> stringResource(R.string.risk_elevated)
                    else -> stringResource(R.string.risk_safe)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(severityColor.copy(alpha = 0.15f))
                        .border(0.5.dp, severityColor, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = severityText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = severityColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Stats summary row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.peak_field), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = emfUnit.format(session.maxEmf),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.avg_field), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = emfUnit.format(session.avgEmf),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(text = stringResource(R.string.record_data), fontSize = 9.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "GPX/CSV/JSON",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan,
                        maxLines = 1
                    )
                }
            }

            if (session.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = session.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = Color.DarkGray.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(6.dp))

            // Footer Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onViewMapAndAnalytics,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("view_session_map_button_${session.id}"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Map, contentDescription = null, tint = GlowCyan, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.session_analytics_insights),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlowCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("share_data_button_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.export_title),
                            tint = GlowCyan
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_session_button_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.btn_purge),
                            tint = GlowRed
                        )
                    }
                }
            }
        }
    }
}

fun shareTextData(context: Context, session: TraceSession, content: String, mimeType: String, fileExt: String) {
    try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, "FieldTrace [${fileExt.uppercase()}]: ${session.name}")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.export_title)))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
