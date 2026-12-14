package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.TimeCapsuleClock
import com.example.domain.TimeCapsuleConfig
import com.example.domain.TimeCapsulePreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeCapsuleConfigCard(
    config: TimeCapsuleConfig,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onPresetSelected: (TimeCapsulePreset) -> Unit,
    onCustomHoursChanged: (Int) -> Unit,
    onTeaserNoteChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val previewUnlockMs = remember(config.enabled, config.preset, config.customHours) {
        TimeCapsuleClock.computeUnlockTimestampMs(
            sealedAtMs = System.currentTimeMillis(),
            preset = config.preset,
            customHours = config.customHours,
        )
    }

    MonogramGlassCard(
        elevated = config.enabled,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("create_time_capsule_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onToggleEnabled(!config.enabled) },
            ) {
                LiquidGlassIconBadge(
                    icon = Icons.Filled.LockClock,
                    contentDescription = null,
                    size = 42.dp,
                    iconSize = 20.dp,
                    selected = config.enabled,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.time_capsule_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.time_capsule_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = enabled,
                    modifier = Modifier.testTag("create_time_capsule_toggle"),
                )
            }

            AnimatedVisibility(
                visible = config.enabled,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)
                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.time_capsule_delay_header),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TimeCapsulePreset.entries.forEach { preset ->
                            val selected = config.preset == preset
                            MonogramGlassPill(
                                activeBright = selected,
                                onClick = { if (enabled) onPresetSelected(preset) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("capsule_preset_${preset.wireValue}"),
                            ) {
                                Text(
                                    text = preset.label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (config.preset == TimeCapsulePreset.CUSTOM) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.time_capsule_custom_hours_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MonogramGlassIconPill(
                                    onClick = {
                                        if (enabled) onCustomHoursChanged(config.customHours - 1)
                                    },
                                    modifier = Modifier.testTag("capsule_custom_minus"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = stringResource(R.string.time_capsule_decrease_hours_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.time_capsule_custom_hours_value,
                                        config.customHours.coerceIn(
                                            TimeCapsuleClock.MIN_CUSTOM_HOURS,
                                            TimeCapsuleClock.MAX_CUSTOM_HOURS,
                                        ),
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.widthIn(min = 42.dp),
                                    textAlign = TextAlign.Center,
                                )
                                MonogramGlassIconPill(
                                    onClick = {
                                        if (enabled) onCustomHoursChanged(config.customHours + 1)
                                    },
                                    modifier = Modifier.testTag("capsule_custom_plus"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.time_capsule_increase_hours_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = config.teaserNote,
                        onValueChange = onTeaserNoteChanged,
                        label = { Text(stringResource(R.string.time_capsule_teaser_label)) },
                        placeholder = { Text(stringResource(R.string.time_capsule_teaser_hint)) },
                        enabled = enabled,
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capsule_teaser_input"),
                    )

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.time_capsule_preview_unlock,
                                    TimeCapsuleClock.formatUnlockSummary(previewUnlockMs),
                                    config.durationHours,
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimeCapsuleBadgePill(
    capsule: TimeCapsuleConfig,
    remainingMs: Long,
    modifier: Modifier = Modifier,
) {
    val isSealed = capsule.enabled && !capsule.unlockedEarly && remainingMs > 0L
    Surface(
        color = if (isSealed) Color(0xB8090B12) else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isSealed) PureWhite else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSealed) PureWhite.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = if (isSealed) Icons.Filled.LockClock else Icons.Filled.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = if (isSealed) {
                    TimeCapsuleClock.formatCountdown(remainingMs)
                } else {
                    stringResource(R.string.time_capsule_unlocked_badge)
                },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun TimeCapsuleSealedOverlay(
    capsule: TimeCapsuleConfig,
    remainingMs: Long,
    progressFraction: Float,
    isOwnPost: Boolean,
    onUnlockEarly: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xB3000000),
                        Color(0xCC05070E),
                        Color(0xB3000000),
                    ),
                ),
            )
            .padding(horizontal = if (compact) 16.dp else 24.dp),
    ) {
        Surface(
            color = Color(0xBD090C14),
            contentColor = PureWhite,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.22f)),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = if (compact) 16.dp else 20.dp),
            ) {
                Surface(
                    color = PureWhite.copy(alpha = 0.10f),
                    contentColor = PureWhite,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.22f)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockClock,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.time_capsule_sealed_header),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }

                Text(
                    text = TimeCapsuleClock.formatCountdown(remainingMs),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = if (compact) 22.sp else 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                    maxLines = 1,
                    softWrap = false,
                )

                // Frosted glass progress track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(PureWhite.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.coerceIn(0.03f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(PureWhite.copy(alpha = 0.90f)),
                    )
                }

                val unlockSummary = TimeCapsuleClock.formatUnlockSummary(capsule.unlockAtMs)
                if (unlockSummary.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.time_capsule_unlocks_at, unlockSummary),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = PureWhite.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (capsule.teaserNote.isNotBlank()) {
                    Text(
                        text = "\"${capsule.teaserNote.trim()}\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = PureWhite.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isOwnPost && onUnlockEarly != null) {
                    Spacer(Modifier.height(2.dp))
                    MonogramGlassPill(
                        activeBright = true,
                        onClick = onUnlockEarly,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("capsule_unlock_early_${capsule.postId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.time_capsule_unlock_early_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
