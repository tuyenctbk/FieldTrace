package com.example.ui.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.donation.GooglePlayBillingManager
import com.example.ui.screens.DonationScreen
import com.example.ui.theme.GlowAmber
import com.example.ui.theme.GlowEmerald
import com.example.ui.theme.TextMuted

@Composable
fun HeaderSupportAction(
    isActiveSupporter: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isActiveSupporter) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(GlowEmerald.copy(alpha = 0.18f))
                .border(0.75.dp, GlowEmerald, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .testTag("active_supporter_badge")
        ) {
            Icon(
                imageVector = Icons.Default.Verified,
                contentDescription = stringResource(R.string.support_active_badge),
                tint = GlowEmerald,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.support_active_badge),
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                color = GlowEmerald,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1E293B))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .testTag("header_support_button")
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = stringResource(R.string.support_banner_cta),
                tint = GlowAmber,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = stringResource(R.string.support_banner_cta),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = GlowAmber,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun HomeSupportCompactBanner(
    visible: Boolean,
    onSupportClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = visible, modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_donation_compact_banner"),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161C2C)),
            border = BorderStroke(0.75.dp, GlowAmber.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(GlowAmber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalCafe,
                        contentDescription = null,
                        tint = GlowAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.support_banner_title),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = GlowAmber,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.support_banner_sub),
                        fontSize = 9.sp,
                        color = Color(0xFFCBD5E1),
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GlowAmber)
                        .clickable(onClick = onSupportClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("home_banner_support_cta")
                ) {
                    Text(
                        text = stringResource(R.string.support_banner_cta),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_banner_dismiss_button")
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
    }
}

@Composable
fun PostOperationSupportCard(
    operationMessage: String?,
    onSupportClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = operationMessage != null, modifier = modifier) {
        if (operationMessage != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_op_support_card"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1E1C)),
                border = BorderStroke(0.75.dp, GlowEmerald.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GlowEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = operationMessage,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlowEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.support_postop_sub),
                            fontSize = 9.sp,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onSupportClick) {
                        Text(
                            text = stringResource(R.string.support_banner_cta),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = GlowAmber,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.btn_close),
                            tint = TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSupportDevelopmentSection(
    isActiveSupporter: Boolean,
    onOpenDonationDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActiveSupporter) GlowEmerald.copy(alpha = 0.08f) else Color(0xFF10192D)
            )
            .border(
                0.75.dp,
                if (isActiveSupporter) GlowEmerald.copy(alpha = 0.5f) else GlowAmber.copy(alpha = 0.45f),
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
            .testTag("settings_support_development_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isActiveSupporter) Icons.Default.Verified else Icons.Default.LocalCafe,
                    contentDescription = stringResource(R.string.settings_support_banner),
                    tint = if (isActiveSupporter) GlowEmerald else GlowAmber,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isActiveSupporter) stringResource(R.string.support_active_badge) else stringResource(R.string.settings_support_banner),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isActiveSupporter) GlowEmerald else GlowAmber,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isActiveSupporter) {
                            stringResource(R.string.support_active_desc)
                        } else {
                            stringResource(R.string.settings_support_sub)
                        },
                        fontSize = 9.sp,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onOpenDonationDialog,
            border = BorderStroke(1.dp, if (isActiveSupporter) GlowEmerald else GlowAmber),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_open_donation_button")
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = if (isActiveSupporter) GlowEmerald else GlowAmber,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.settings_open_support),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = if (isActiveSupporter) GlowEmerald else GlowAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MilestoneCelebrationDialog(
    milestoneCount: Int,
    onSupportClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F172A),
        modifier = Modifier.testTag("milestone_celebration_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.LocalCafe,
                contentDescription = null,
                tint = GlowAmber,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.support_milestone_title, milestoneCount),
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Text(
                text = stringResource(R.string.support_milestone_desc),
                fontSize = 12.sp,
                color = Color(0xFFCBD5E1),
                textAlign = TextAlign.Center,
                lineHeight = 17.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onSupportClick,
                colors = ButtonDefaults.buttonColors(containerColor = GlowAmber),
                modifier = Modifier.testTag("milestone_support_button")
            ) {
                Text(
                    text = stringResource(R.string.support_banner_cta),
                    color = Color.Black,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.share_later_btn),
                    color = TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    )
}

@Composable
fun MultiChannelDonationDialog(
    hostActivity: Activity?,
    billingManager: GooglePlayBillingManager,
    isActiveSupporter: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = {
            billingManager.resetStatus()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            billingManager.resetStatus()
            onDismiss()
        }
        DonationScreen(
            hostActivity = hostActivity,
            billingManager = billingManager,
            isActiveSupporter = isActiveSupporter,
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState())
                .testTag("multi_channel_donation_dialog")
        )
    }
}
