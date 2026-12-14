package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AutoDmRule
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelOptionsMenuSheet(
    currentSpeed: Float,
    isLooping: Boolean,
    isFullScreen: Boolean,
    isOwnPost: Boolean,
    authorUsername: String,
    onSpeedSelected: (Float) -> Unit,
    onRotate: () -> Unit,
    onFullScreenToggle: () -> Unit,
    onLoopToggle: () -> Unit,
    onInterested: () -> Unit,
    onNotInterested: () -> Unit,
    onEditPost: () -> Unit,
    onArchivePost: () -> Unit,
    onDeletePost: () -> Unit,
    onReportPost: () -> Unit,
    onBlockUser: () -> Unit,
    onDismiss: () -> Unit,
    isDeveloper: Boolean = false,
    onShareBrandedReel: (() -> Unit)? = null,
    autoDmRule: AutoDmRule? = null,
    onToggleAutoDmPause: (() -> Unit)? = null,
    onManageAutoDm: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = LocalMonogramColors.current
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Reel Options",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Playback Speed Selector Row
            Text(
                text = stringResource(R.string.reel_playback_speed).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                speeds.forEach { speed ->
                    val isSelected = currentSpeed == speed
                    Surface(
                        onClick = { onSpeedSelected(speed) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.testTag("speed_chip_$speed"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Done,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = "${speed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Full Screen, Rotate & Loop Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onFullScreenToggle,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isFullScreen) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reel_fullscreen_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isFullScreen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.reel_full_screen),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isFullScreen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Surface(
                    onClick = onRotate,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reel_rotate_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.reel_rotate_video), style = MaterialTheme.typography.labelMedium)
                    }
                }

                Surface(
                    onClick = onLoopToggle,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reel_loop_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Loop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isLooping) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.reel_loop),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLooping) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Interested & Not Interested Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    onClick = onInterested,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reel_interested_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reel_interested), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Surface(
                    onClick = onNotInterested,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reel_not_interested_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.ThumbDown, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reel_not_interested), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)
            Spacer(Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.reel_post_actions_section).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))

            if (onShareBrandedReel != null) {
                ReelSheetActionRow(
                    icon = Icons.Filled.Share,
                    label = stringResource(R.string.share_branded_reel_cta),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onShareBrandedReel,
                    testTag = "reel_sheet_share_branded",
                )
            }

            if (isOwnPost) {
                if (autoDmRule != null) {
                    MonogramGlassCard(
                        elevated = autoDmRule.enabled,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("reel_sheet_auto_dm_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AutoDmBadgePill(rule = autoDmRule)
                                    Text(
                                        text = "${autoDmRule.sentCount} DMs sent",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (onToggleAutoDmPause != null) {
                                    MonogramGlassPill(
                                        onClick = onToggleAutoDmPause,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reel_sheet_auto_dm_pause"),
                                    ) {
                                        Text(
                                            text = if (autoDmRule.enabled) {
                                                stringResource(R.string.auto_dm_pause_cta)
                                            } else {
                                                stringResource(R.string.auto_dm_resume_cta)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                                if (onManageAutoDm != null) {
                                    MonogramGlassPill(
                                        activeBright = true,
                                        onClick = onManageAutoDm,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reel_sheet_auto_dm_edit"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.auto_dm_manage_title),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (onManageAutoDm != null) {
                    ReelSheetActionRow(
                        icon = Icons.Filled.Bolt,
                        label = stringResource(R.string.auto_dm_card_title),
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = onManageAutoDm,
                        testTag = "reel_sheet_setup_auto_dm",
                    )
                }

                ReelSheetActionRow(
                    icon = Icons.Filled.Edit,
                    label = stringResource(R.string.action_edit_post),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onEditPost,
                    testTag = "reel_sheet_edit_post",
                )
                ReelSheetActionRow(
                    icon = Icons.Filled.Archive,
                    label = stringResource(R.string.action_archive_post),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onArchivePost,
                    testTag = "reel_sheet_archive_post",
                )
                ReelSheetActionRow(
                    icon = Icons.Filled.DeleteOutline,
                    label = stringResource(R.string.action_delete_post),
                    tint = CrimsonAccent,
                    onClick = onDeletePost,
                    testTag = "reel_sheet_delete_post",
                )
            } else {
                if (isDeveloper) {
                    ReelSheetActionRow(
                        icon = Icons.Filled.DeleteOutline,
                        label = stringResource(R.string.action_delete_post),
                        tint = CrimsonAccent,
                        onClick = onDeletePost,
                        testTag = "reel_sheet_dev_delete_post",
                    )
                }
                ReelSheetActionRow(
                    icon = Icons.Filled.Flag,
                    label = stringResource(R.string.action_report_post),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onReportPost,
                    testTag = "reel_sheet_report_post",
                )
                ReelSheetActionRow(
                    icon = Icons.Filled.PersonOff,
                    label = "${stringResource(R.string.action_block_user)} @$authorUsername",
                    tint = CrimsonAccent,
                    onClick = onBlockUser,
                    testTag = "reel_sheet_block_user",
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReelSheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
        )
    }
}
