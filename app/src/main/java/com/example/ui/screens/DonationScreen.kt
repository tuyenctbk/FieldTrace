package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.billingclient.api.ProductDetails
import com.example.R
import com.example.donation.BillingUiStatus
import com.example.donation.DonationConfig
import com.example.donation.DonationTier
import com.example.donation.GooglePlayBillingManager
import com.example.donation.QrCodeGenerator
import com.example.donation.copyToClipboard
import com.example.donation.openExternalUrlOrCopy
import com.example.donation.shareDonationLink
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.GlowRed
import com.example.ui.theme.TextMuted

@Composable
fun DonationScreen(
    hostActivity: Activity?,
    billingManager: GooglePlayBillingManager,
    isActiveSupporter: Boolean,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Google Play, 1 = PayPal QR, 2 = Ko-fi
    val billingStatus by billingManager.billingStatus.collectAsState()
    val productDetailsMap by billingManager.productDetailsMap.collectAsState()
    val isStoreConnected by billingManager.isStoreConnected.collectAsState()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("donation_screen_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1222)),
        border = BorderStroke(
            width = 1.dp,
            color = if (isActiveSupporter) GlowEmerald.copy(alpha = 0.65f) else GlowAmber.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isActiveSupporter) GlowEmerald.copy(alpha = 0.18f)
                                else GlowAmber.copy(alpha = 0.18f)
                            )
                            .border(
                                0.75.dp,
                                if (isActiveSupporter) GlowEmerald else GlowAmber,
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isActiveSupporter) Icons.Default.Verified else Icons.Default.Favorite,
                            contentDescription = stringResource(R.string.support_title),
                            tint = if (isActiveSupporter) GlowEmerald else GlowAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isActiveSupporter) stringResource(R.string.support_active_badge) else stringResource(R.string.support_title),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isActiveSupporter) GlowEmerald else Color.White,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isActiveSupporter) {
                                stringResource(R.string.support_active_desc)
                            } else {
                                stringResource(R.string.support_sub)
                            },
                            fontSize = 10.sp,
                            color = if (isActiveSupporter) GlowEmerald.copy(alpha = 0.9f) else TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onClose != null) {
                    IconButton(
                        onClick = {
                            billingManager.resetStatus()
                            onClose()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("donation_dialog_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.btn_close),
                            tint = TextMuted
                        )
                    }
                }
            }

            // 3-Channel Method Selector Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF060B16))
                    .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DonationChannelTab(
                    label = stringResource(R.string.support_tab_play),
                    icon = Icons.Default.Shop,
                    selected = selectedTab == 0,
                    accent = GlowCyan,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("donation_tab_google_play")
                )
                DonationChannelTab(
                    label = stringResource(R.string.support_tab_paypal),
                    icon = Icons.Default.QrCode2,
                    selected = selectedTab == 1,
                    accent = GlowAmber,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("donation_tab_paypal")
                )
                DonationChannelTab(
                    label = stringResource(R.string.support_tab_kofi),
                    icon = Icons.Default.LocalCafe,
                    selected = selectedTab == 2,
                    accent = GlowEmerald,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("donation_tab_kofi")
                )
            }

            when (selectedTab) {
                0 -> GooglePlayPurchaseSection(
                    hostActivity = hostActivity,
                    billingManager = billingManager,
                    billingStatus = billingStatus,
                    productDetailsMap = productDetailsMap,
                    isStoreConnected = isStoreConnected
                )
                1 -> PayPalQrSection()
                else -> KofiSupportSection()
            }
        }
    }
}

@Composable
private fun DonationChannelTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else Color.Transparent)
            .border(0.75.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accent else TextMuted,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) accent else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GooglePlayPurchaseSection(
    hostActivity: Activity?,
    billingManager: GooglePlayBillingManager,
    billingStatus: BillingUiStatus,
    productDetailsMap: Map<String, ProductDetails>,
    isStoreConnected: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.support_play_note),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = TextMuted,
                lineHeight = 14.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            if (!isStoreConnected) {
                TextButton(
                    onClick = { billingManager.refreshStore() },
                    modifier = Modifier.testTag("play_billing_reconnect_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.retry),
                        tint = GlowCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.retry),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlowCyan
                    )
                }
            }
        }

        val tiers = DonationTier.entries
        val isBusy = billingStatus is BillingUiStatus.Processing

        for (rowIdx in 0 until 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (colIdx in 0 until 2) {
                    val tier = tiers[rowIdx * 2 + colIdx]
                    val livePrice = productDetailsMap[tier.productId]
                        ?.oneTimePurchaseOfferDetails
                        ?.formattedPrice
                        ?: tier.fallbackPrice
                    val isPopular = tier == DonationTier.TIER_2

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 84.dp)
                            .clickable(enabled = !isBusy) {
                                billingManager.launchDonationFlow(hostActivity, tier)
                            }
                            .testTag("play_tier_${tier.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isPopular) GlowCyan.copy(alpha = 0.14f) else Color(0xFF0F172A)
                        ),
                        border = BorderStroke(
                            width = if (isPopular) 1.dp else 0.75.dp,
                            color = if (isPopular) GlowCyan else Color(0xFF1E293B)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = livePrice,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = if (isPopular) GlowCyan else Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = stringResource(tier.titleResId).uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(tier.subtitleResId),
                                fontSize = 9.sp,
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        when (billingStatus) {
            is BillingUiStatus.Processing -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = GlowCyan,
                        strokeWidth = 2.dp
                    )
                    Text(text = billingStatus.message, fontSize = 10.sp, color = GlowCyan)
                }
            }
            is BillingUiStatus.Success -> {
                Text(
                    text = billingStatus.message,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlowEmerald,
                    lineHeight = 14.sp
                )
            }
            is BillingUiStatus.Info -> {
                Text(
                    text = billingStatus.message,
                    fontSize = 10.sp,
                    color = GlowAmber,
                    lineHeight = 14.sp
                )
            }
            is BillingUiStatus.Error -> {
                Text(
                    text = billingStatus.message,
                    fontSize = 10.sp,
                    color = GlowRed,
                    lineHeight = 14.sp
                )
            }
            is BillingUiStatus.Idle -> Unit
        }
    }
}

@Composable
private fun PayPalQrSection() {
    val context = LocalContext.current
    var selectedPreset by remember { mutableStateOf("5") }
    var customAmount by remember { mutableStateOf("") }

    val activeAmount = if (selectedPreset == "CUSTOM") customAmount else selectedPreset
    val paypalUrl = remember(activeAmount) { DonationConfig.buildPayPalUrl(activeAmount) }
    val qrBitmap = remember(paypalUrl) { QrCodeGenerator.generateQrBitmap(paypalUrl, 480) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DonationConfig.PAYPAL_PRESETS.forEach { preset ->
                val isSelected = selectedPreset == preset
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) GlowAmber.copy(alpha = 0.22f) else Color(0xFF0F172A))
                        .border(0.75.dp, if (isSelected) GlowAmber else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                        .clickable { selectedPreset = preset }
                        .padding(horizontal = 4.dp)
                        .testTag("paypal_preset_$preset"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$$preset",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = if (isSelected) GlowAmber else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            val isCustom = selectedPreset == "CUSTOM"
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCustom) GlowAmber.copy(alpha = 0.22f) else Color(0xFF0F172A))
                    .border(0.75.dp, if (isCustom) GlowAmber else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .clickable { selectedPreset = "CUSTOM" }
                    .padding(horizontal = 4.dp)
                    .testTag("paypal_preset_any"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.support_paypal_custom),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isCustom) GlowAmber else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (selectedPreset == "CUSTOM") {
            OutlinedTextField(
                value = customAmount,
                onValueChange = { next ->
                    customAmount = next.filter { it.isDigit() || it == '.' }.take(8)
                },
                label = { Text(stringResource(R.string.support_paypal_custom), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                prefix = { Text("$", color = GlowAmber, fontWeight = FontWeight.Bold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = GlowAmber,
                    unfocusedBorderColor = Color(0xFF334155)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paypal_custom_amount_input")
            )
        }

        if (qrBitmap != null) {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(2.dp, GlowAmber.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(10.dp)
                    .testTag("paypal_live_qr_image"),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = paypalUrl,
                    modifier = Modifier.size(160.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF060B16))
                .border(0.5.dp, Color(0xFF1E293B), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = paypalUrl,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = GlowCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            )
            IconButton(
                onClick = { copyToClipboard(context, "PayPal", paypalUrl) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("paypal_copy_link_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.support_paypal_copy),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { openExternalUrlOrCopy(context, paypalUrl, "PayPal") },
                colors = ButtonDefaults.buttonColors(containerColor = GlowAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("paypal_open_link_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.support_paypal_open),
                    color = Color.Black,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = { shareDonationLink(context, "FieldTrace PayPal", paypalUrl) },
                border = BorderStroke(1.dp, GlowCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("paypal_share_link_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.support_paypal_share),
                    tint = GlowCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun KofiSupportSection() {
    val context = LocalContext.current
    val kofiUrl = DonationConfig.KOFI_URL

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0F172A))
                .border(0.75.dp, GlowEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalCafe,
                        contentDescription = null,
                        tint = GlowEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.support_tab_kofi).uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = GlowEmerald,
                        letterSpacing = 0.8.sp
                    )
                }
                Text(
                    text = stringResource(R.string.support_kofi_desc),
                    fontSize = 10.sp,
                    color = Color(0xFFCBD5E1),
                    lineHeight = 15.sp
                )
                HorizontalDivider(color = Color(0xFF1E293B))
                Text(
                    text = kofiUrl,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = GlowCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Button(
            onClick = { openExternalUrlOrCopy(context, kofiUrl, "Ko-fi") },
            colors = ButtonDefaults.buttonColors(containerColor = GlowEmerald),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("kofi_open_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.support_kofi_open),
                color = Color.Black,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        OutlinedButton(
            onClick = { copyToClipboard(context, "Ko-fi", kofiUrl) },
            border = BorderStroke(1.dp, Color(0xFF334155)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("kofi_copy_button")
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.support_paypal_copy),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
