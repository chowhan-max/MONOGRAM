package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.FounderInviteCode
import com.example.domain.FounderInviteStatus
import com.example.domain.FounderPassState
import com.example.domain.UserSession
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FounderPassesSheet(
    username: String,
    passState: FounderPassState,
    onMarkCodeSent: (String) -> Unit,
    onRedeemCode: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var redeemInput by remember { mutableStateOf("") }
    var redeemFeedback by remember { mutableStateOf<String?>(null) }
    var showFounderPassPreview by remember { mutableStateOf(false) }

    val availableCount = remember(passState.codes) {
        passState.codes.count { it.status == FounderInviteStatus.AVAILABLE }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF0A0B12),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("founder_passes_sheet"),
        ) {
            // Header Banner
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF38BDF8),
                                    Color(0xFFC084FC),
                                    Color(0xFFF472B6),
                                    Color(0xFF34D399),
                                    Color(0xFF38BDF8),
                                ),
                            ),
                        )
                        .padding(2.5.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(41.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color(0xFFF6F8FC) else Color(0xFF0E1019)),
                    ) {
                        Icon(
                            imageVector = if (passState.hasFounderRing) Icons.Filled.Verified else Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.founder_passes_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(
                            R.string.founder_passes_remaining,
                            availableCount,
                            passState.codes.size.coerceAtLeast(5),
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (passState.hasFounderRing) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.50f)),
                    ) {
                        Text(
                            text = stringResource(R.string.founder_ring_unlocked),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isLight) Color(0xFF0369A1) else Color(0xFF7DD3FC),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.founder_passes_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ProfileGlassPill(
                activeBright = false,
                onClick = { showFounderPassPreview = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("founder_passes_preview_3d_card_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Inspect 3D Tiltable Founder Glass Pass",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Queue status banner if user joined the rare-handle queue without a code
            if (!passState.queuedHandle.isNullOrBlank() && !passState.hasFounderRing) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFC084FC).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.founder_queue_position,
                                passState.queuePosition.coerceAtLeast(1),
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isLight) Color(0xFF7E22CE) else Color(0xFFD8B4FE),
                        )
                        Text(
                            text = "Share invites or redeem a Founder Code below to unlock your prismatic Founder Ring immediately for @${passState.queuedHandle}.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 5 Founder Invite Codes
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                passState.codes.forEach { entry ->
                    FounderInviteCodeRow(
                        entry = entry,
                        isLight = isLight,
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Founder Invite Code", entry.code))
                            Toast.makeText(context, "Copied ${entry.code}", Toast.LENGTH_SHORT).show()
                        },
                        onShare = {
                            onMarkCodeSent(entry.code)
                            val shareText = "Claim a rare 3–4 letter handle and unlock the prismatic Founder Ring on Monogram with @$username's invite pass: ${entry.code}"
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Founder Pass"))
                            }
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))

            // Redeem a Founder Code section
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.founder_redeem_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = redeemInput,
                        onValueChange = {
                            redeemInput = it.uppercase().take(16)
                            redeemFeedback = null
                        },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.founder_code_hint),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("founder_redeem_input"),
                    )
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = {
                            onRedeemCode(redeemInput) { success ->
                                if (success) {
                                    redeemInput = ""
                                    redeemFeedback = "Prismatic Founder Ring unlocked!"
                                } else {
                                    redeemFeedback = "Use format MONO-XXXX-XX"
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("founder_redeem_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.founder_redeem_cta),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                if (!redeemFeedback.isNullOrBlank()) {
                    Text(
                        text = redeemFeedback!!,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (redeemFeedback!!.contains("unlocked", ignoreCase = true)) {
                            Color(0xFF10B981)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }

    if (showFounderPassPreview) {
        Dialog(
            onDismissRequest = { showFounderPassPreview = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            FounderGenesisPassOverlay(
                session = UserSession(
                    userId = "mono_founder",
                    username = username,
                    bio = "",
                    sessionToken = "",
                ),
                onContinue = { showFounderPassPreview = false },
            )
        }
    }
}

@Composable
private fun FounderInviteCodeRow(
    entry: FounderInviteCode,
    isLight: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val statusColor = when (entry.status) {
        FounderInviteStatus.AVAILABLE -> Color(0xFF10B981)
        FounderInviteStatus.SENT -> Color(0xFF38BDF8)
        FounderInviteStatus.CLAIMED -> Color(0xFFC084FC)
    }
    val statusText = when (entry.status) {
        FounderInviteStatus.AVAILABLE -> "Ready"
        FounderInviteStatus.SENT -> "Shared"
        FounderInviteStatus.CLAIMED -> "Claimed"
    }
    val rowShape = RoundedCornerShape(16.dp)
    val bg = if (isLight) Color.Black.copy(alpha = 0.035f) else Color.White.copy(alpha = 0.055f)
    val border = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(bg)
            .border(1.dp, border, rowShape)
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            .testTag("founder_code_${entry.code}"),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = statusText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = statusColor,
                )
            }
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = stringResource(R.string.founder_copy_code),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(2.dp))
        ProfileGlassPill(
            activeBright = entry.status == FounderInviteStatus.AVAILABLE,
            onClick = onShare,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(36.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.founder_share_invite),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
