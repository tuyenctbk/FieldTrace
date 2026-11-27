package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiModelConfig
import com.example.ai.DiagnosticTier
import com.example.ai.DiagnosticUiState
import com.example.ai.EmfDiagnosticReport
import com.example.ai.EmfRiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import com.example.data.QuotaSyncSource
import com.example.data.ScanHistoryEntity
import com.example.data.UsageFeature
import com.example.data.UsageQuotaSnapshot
import com.example.data.formatTimeUntilMidnightReset
import com.example.ui.FieldTraceViewModel
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiDiagnosticianPanel(
    viewModel: FieldTraceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val quota by viewModel.quotaSnapshot.collectAsStateWithLifecycle()
    val diagnosticState by viewModel.diagnosticState.collectAsStateWithLifecycle()
    val byokKey by viewModel.byokApiKey.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val activeUnit by viewModel.emfUnit.collectAsStateWithLifecycle()

    var attachedPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var showByokDialog by remember { mutableStateOf(false) }
    var showScanHistoryModal by remember { mutableStateOf(false) }
    var selectedScanDetail by remember { mutableStateOf<ScanHistoryEntity?>(null) }
    var graceNotice by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val maxEdge = AiModelConfig.MAX_IMAGE_EDGE_PX
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val source = ImageDecoder.createSource(context.contentResolver, uri)
                            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                                // Software allocator required so JPEG compression & AI vision encoding never crash on HARDWARE bitmaps
                                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                decoder.isMutableRequired = false
                                val maxDim = max(info.size.width, info.size.height)
                                if (maxDim > maxEdge) {
                                    val scale = maxEdge.toFloat() / maxDim.toFloat()
                                    decoder.setTargetSize(
                                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                                        (info.size.height * scale).roundToInt().coerceAtLeast(1)
                                    )
                                }
                            }
                        } else {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, bounds)
                            }
                            var sampleSize = 1
                            val maxDim = max(bounds.outWidth, bounds.outHeight)
                            while (maxDim / sampleSize > maxEdge * 2) {
                                sampleSize *= 2
                            }
                            val opts = BitmapFactory.Options().apply {
                                inSampleSize = sampleSize
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                            }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                        }
                    }.getOrNull()
                }
                if (decoded != null) {
                    attachedPhoto = decoded
                }
            }
        }
    }

    val hasByok = byokKey.isNotBlank()
    val resetCountdown = remember(quota.aiAnalysisUsed, quota.dateIso) {
        formatTimeUntilMidnightReset()
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_diagnostician_panel"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1222)),
        border = BorderStroke(
            width = 0.75.dp,
            color = when {
                hasByok -> GlowEmerald.copy(alpha = 0.6f)
                quota.isAiExhausted -> GlowAmber.copy(alpha = 0.6f)
                else -> GlowCyan.copy(alpha = 0.4f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Title + Tier Status + BYOK Settings Trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlowCyan.copy(alpha = 0.16f))
                            .border(0.75.dp, GlowCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = stringResource(R.string.ai_diag_title),
                            tint = GlowCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ai_diag_title),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                hasByok -> stringResource(R.string.ai_byok_title)
                                quota.ecoLiteMode -> stringResource(R.string.ai_eco_lite)
                                else -> stringResource(R.string.ai_diag_sub)
                            },
                            fontSize = 9.sp,
                            color = if (hasByok) GlowEmerald else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B))
                            .border(0.5.dp, GlowCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable { showScanHistoryModal = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("open_scan_history_modal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = stringResource(R.string.history_header_scans),
                            tint = GlowCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${scanHistory.size}/10",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = GlowCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    IconButton(
                        onClick = { showByokDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_byok_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = stringResource(R.string.ai_byok_title),
                            tint = if (hasByok) GlowEmerald else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Live Hybrid Quota Strip
            QuotaStatusStrip(
                quota = quota,
                hasByok = hasByok,
                onToggleEcoLite = { viewModel.toggleEcoLiteMode(!quota.ecoLiteMode) }
            )

            // Stage 1: 80% Usage Soft Nudge Banner
            AnimatedVisibility(
                visible = !hasByok && quota.isAiNearSoftLimit && !quota.ecoLiteMode
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlowAmber.copy(alpha = 0.12f))
                        .border(0.75.dp, GlowAmber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("quota_soft_nudge_banner")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = GlowAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${(quota.aiUsageFraction * 100).toInt()}% (${quota.aiRemaining} • $resetCountdown)",
                                fontSize = 10.sp,
                                color = Color.White,
                                lineHeight = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.toggleEcoLiteMode(true) },
                            border = BorderStroke(1.dp, GlowAmber),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("nudge_eco_lite_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = GlowAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ai_eco_lite),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = GlowAmber
                            )
                        }
                    }
                }
            }

            // Optional Evidence Photo Preview
            attachedPhoto?.let { bmp ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .border(0.5.dp, GlowCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.ai_photo_attached),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_photo_attached),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = GlowCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "≤768px",
                                fontSize = 9.sp,
                                color = TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = { attachedPhoto = null },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_attached_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.btn_close),
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            graceNotice?.let { notice ->
                Text(
                    text = notice,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlowEmerald
                )
            }

            // Action Buttons Row
            val isAnalyzing = diagnosticState is DiagnosticUiState.Analyzing
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        graceNotice = null
                        viewModel.runAiDiagnostic(photoEvidence = attachedPhoto)
                    },
                    enabled = !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GlowCyan,
                        disabledContainerColor = Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("run_ai_diagnostic_button")
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_analyzing_fmt, "AI"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ai_analyze_btn),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Attach Photo via Android Photo Picker
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B))
                        .border(
                            0.75.dp,
                            if (attachedPhoto != null) GlowCyan else Color(0xFF334155),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("attach_diagnostic_photo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.ai_attach_photo),
                        tint = if (attachedPhoto != null) GlowCyan else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Instant Zero-Quota Local Engine Button
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B))
                        .border(0.75.dp, GlowEmerald.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isAnalyzing) {
                            graceNotice = null
                            viewModel.runAiDiagnostic(
                                photoEvidence = attachedPhoto,
                                forceLocalEngine = true
                            )
                        }
                        .testTag("run_local_diagnostic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = stringResource(R.string.ai_local_only),
                        tint = GlowEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Active State Area
            when (val state = diagnosticState) {
                is DiagnosticUiState.Idle -> {
                    Text(
                        text = stringResource(R.string.ai_diag_sub),
                        fontSize = 10.sp,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                }

                is DiagnosticUiState.Analyzing -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0F172A))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GlowCyan,
                            strokeWidth = 2.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_analyzing_fmt, state.tierLabel),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = GlowCyan
                            )
                        }
                    }
                }

                is DiagnosticUiState.Success -> {
                    DiagnosticReportCard(
                        report = state.report,
                        onDismiss = { viewModel.resetDiagnosticState() }
                    )
                }

                is DiagnosticUiState.QuotaExhausted -> {
                    SmartQuotaRecoveryCard(
                        state = state,
                        quota = quota,
                        onClaimGrace = {
                            viewModel.claimDailyGraceCredits { ok, msg ->
                                graceNotice = msg
                                if (ok) {
                                    viewModel.runAiDiagnostic(
                                        photoEvidence = attachedPhoto,
                                        forceEcoLite = true
                                    )
                                }
                            }
                        },
                        onEnableEcoLite = {
                            viewModel.toggleEcoLiteMode(true)
                        },
                        onRunLocalEngine = {
                            viewModel.runAiDiagnostic(
                                photoEvidence = attachedPhoto,
                                forceLocalEngine = true
                            )
                        },
                        onOpenByok = { showByokDialog = true }
                    )
                }

                is DiagnosticUiState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = state.message,
                            fontSize = 10.sp,
                            color = GlowAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                        state.fallbackReport?.let { fallback ->
                            DiagnosticReportCard(
                                report = fallback,
                                onDismiss = { viewModel.resetDiagnosticState() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showByokDialog) {
        ByokSettingsDialog(
            currentKey = byokKey,
            onSave = { newKey ->
                viewModel.saveByokApiKey(newKey)
                showByokDialog = false
            },
            onClear = {
                viewModel.clearByokApiKey()
                showByokDialog = false
            },
            onDismiss = { showByokDialog = false }
        )
    }

    if (showScanHistoryModal) {
        Dialog(
            onDismissRequest = { showScanHistoryModal = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            BackHandler { showScanHistoryModal = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.history_header_scans),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = GlowCyan,
                            letterSpacing = 1.sp,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { showScanHistoryModal = false },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_scan_history_modal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.btn_close),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    ScanHistorySection(
                        scans = scanHistory,
                        emfUnit = activeUnit,
                        onCaptureSnapshot = { viewModel.captureQuickScanSnapshot() },
                        onSelectScan = { selectedScanDetail = it },
                        onDeleteScan = { viewModel.deleteScanHistoryItem(it.id) },
                        onClearAll = { viewModel.clearScanHistory() }
                    )
                }
            }
        }
    }

    selectedScanDetail?.let { scan ->
        ScanHistoryDetailDialog(
            scan = scan,
            emfUnit = activeUnit,
            onDelete = {
                viewModel.deleteScanHistoryItem(scan.id)
                selectedScanDetail = null
            },
            onDismiss = { selectedScanDetail = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuotaStatusStrip(
    quota: UsageQuotaSnapshot,
    hasByok: Boolean,
    onToggleEcoLite: () -> Unit
) {
    val syncColor = when (quota.source) {
        QuotaSyncSource.FIRESTORE_SYNCED -> GlowCyan
        QuotaSyncSource.LOCAL_MIRROR -> GlowAmber
        QuotaSyncSource.OFFLINE_MIRROR -> TextMuted
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF060B16))
            .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
            .padding(10.dp),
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
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (quota.isCloudSynced) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = syncColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (quota.isCloudSynced) stringResource(R.string.cloud_vault_title) else stringResource(R.string.quota_local_mirror),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    color = syncColor,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (quota.ecoLiteMode) GlowEmerald.copy(alpha = 0.2f) else Color(0xFF1E293B))
                    .border(
                        0.5.dp,
                        if (quota.ecoLiteMode) GlowEmerald else Color(0xFF334155),
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleEcoLite)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("eco_lite_mode_toggle")
            ) {
                Text(
                    text = stringResource(R.string.ai_eco_lite),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    color = if (quota.ecoLiteMode) GlowEmerald else TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuotaMetricChip(
                label = "AI",
                value = if (hasByok) "${stringResource(R.string.ai_byok_btn)} ∞" else "${quota.aiRemaining}/${quota.aiEffectiveLimit}",
                accent = if (hasByok) GlowEmerald else if (quota.isAiExhausted) GlowRed else GlowCyan
            )
            QuotaMetricChip(
                label = stringResource(R.string.tab_live),
                value = "${quota.emfScansUsed}/${UsageFeature.EMF_SCAN.dailyBaseLimit}",
                accent = GlowCyan
            )
            QuotaMetricChip(
                label = stringResource(R.string.tab_map),
                value = "${quota.mappingUsed}/${UsageFeature.MAPPING.dailyBaseLimit}",
                accent = GlowAmber
            )
            if (quota.bonusGraceCredits > 0) {
                QuotaMetricChip(
                    label = stringResource(R.string.ai_quota_label),
                    value = "+${quota.bonusGraceCredits}",
                    accent = GlowEmerald
                )
            }
        }
    }
}

@Composable
private fun QuotaMetricChip(
    label: String,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.1f))
            .border(0.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = TextMuted,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun DiagnosticReportCard(
    report: EmfDiagnosticReport,
    onDismiss: () -> Unit
) {
    val riskColor = when (report.riskLevel) {
        EmfRiskLevel.HIGH -> GlowRed
        EmfRiskLevel.ELEVATED -> GlowAmber
        EmfRiskLevel.MODERATE -> GlowCyan
        EmfRiskLevel.LOW -> GlowEmerald
    }
    val localizedRisk = when (report.riskLevel) {
        EmfRiskLevel.HIGH -> stringResource(R.string.risk_high)
        EmfRiskLevel.ELEVATED -> stringResource(R.string.risk_elevated)
        EmfRiskLevel.MODERATE -> stringResource(R.string.risk_moderate)
        EmfRiskLevel.LOW -> stringResource(R.string.risk_low)
    }

    val tierColor = when (report.tierUsed) {
        DiagnosticTier.TIER_1_PRIMARY -> GlowCyan
        DiagnosticTier.TIER_2_ECO_LITE -> GlowAmber
        DiagnosticTier.TIER_3_LOCAL_RULE_ENGINE -> GlowEmerald
        DiagnosticTier.BYOK_DIRECT -> GlowEmerald
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0F172A))
            .border(0.75.dp, riskColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("ai_diagnostic_report_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(tierColor.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = report.tierUsed.badgeLabel,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = tierColor,
                        maxLines = 1
                    )
                }
                if (report.fromCache) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(GlowEmerald.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.quota_local_mirror),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlowEmerald,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.btn_close),
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = report.probableSource,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(riskColor.copy(alpha = 0.18f))
                    .border(0.5.dp, riskColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$localizedRisk • ${report.confidencePercent}%",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = riskColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Text(
            text = report.summary,
            fontSize = 11.sp,
            color = Color(0xFFE2E8F0),
            lineHeight = 16.sp
        )

        HorizontalDivider(color = Color(0xFF1E293B))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.scan_recommendations),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = GlowCyan,
                letterSpacing = 0.8.sp
            )
            report.recommendations.forEach { rec ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GlowCyan,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(12.dp)
                    )
                    Text(
                        text = rec,
                        fontSize = 10.sp,
                        color = Color(0xFFCBD5E1),
                        lineHeight = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        HorizontalDivider(color = Color(0xFF1E293B))

        Text(
            text = "${stringResource(R.string.scan_space_weather)}: ${report.spaceWeatherCorrelation}",
            fontSize = 9.sp,
            color = TextMuted,
            lineHeight = 13.sp
        )
        Text(
            text = "${stringResource(R.string.scan_rf_context)}: ${report.rfInfrastructureCorrelation}",
            fontSize = 9.sp,
            color = TextMuted,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun SmartQuotaRecoveryCard(
    state: DiagnosticUiState.QuotaExhausted,
    quota: UsageQuotaSnapshot,
    onClaimGrace: () -> Unit,
    onEnableEcoLite: () -> Unit,
    onRunLocalEngine: () -> Unit,
    onOpenByok: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A1408))
            .border(1.dp, GlowAmber.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("smart_quota_recovery_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = GlowAmber,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ai_quota_label),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = GlowAmber,
                    letterSpacing = 0.8.sp
                )
            }
        }

        Text(
            text = state.message,
            fontSize = 10.sp,
            color = Color.White,
            lineHeight = 14.sp
        )

        if (state.canClaimGrace) {
            Button(
                onClick = onClaimGrace,
                colors = ButtonDefaults.buttonColors(containerColor = GlowAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("claim_grace_credits_button")
            ) {
                Text(
                    text = stringResource(R.string.ai_grace_btn),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Black
                )
            }
        }

        if (!quota.ecoLiteMode) {
            OutlinedButton(
                onClick = onEnableEcoLite,
                border = BorderStroke(1.dp, GlowCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("recovery_eco_lite_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = GlowCyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.ai_eco_lite),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlowCyan
                )
            }
        }

        OutlinedButton(
            onClick = onRunLocalEngine,
            border = BorderStroke(1.dp, GlowEmerald),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("recovery_local_engine_button")
        ) {
            Icon(
                imageVector = Icons.Default.Memory,
                contentDescription = null,
                tint = GlowEmerald,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.ai_local_only),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = GlowEmerald
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = state.resetCountdown,
                    fontSize = 9.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TextButton(onClick = onOpenByok) {
                Text(
                    text = stringResource(R.string.ai_byok_btn),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlowCyan
                )
            }
        }
    }
}

@Composable
private fun ByokSettingsDialog(
    currentKey: String,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var inputKey by remember(currentKey) { mutableStateOf(currentKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("byok_settings_dialog"),
        containerColor = Color(0xFF0F172A),
        title = {
            Text(
                text = stringResource(R.string.ai_byok_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 0.8.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.ai_byok_desc),
                    fontSize = 11.sp,
                    color = TextMuted,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = inputKey,
                    onValueChange = { inputKey = it },
                    label = { Text(stringResource(R.string.ai_byok_hint), fontSize = 11.sp) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = GlowCyan,
                        unfocusedBorderColor = Color(0xFF334155)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byok_api_key_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(inputKey) },
                colors = ButtonDefaults.buttonColors(containerColor = GlowCyan),
                modifier = Modifier.testTag("byok_save_button")
            ) {
                Text(
                    text = stringResource(R.string.ai_save),
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentKey.isNotBlank()) {
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("byok_clear_button")
                    ) {
                        Text(
                            text = stringResource(R.string.ai_clear),
                            color = GlowRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.btn_cancel),
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    )
}
