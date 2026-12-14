package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AlgorithmPreferences
import com.example.domain.AlgorithmPreset
import com.example.domain.AlgorithmTelemetry
import com.example.domain.MediaTypePreference
import com.example.ui.theme.LocalMonogramColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlgorithmDeciderSheet(
    preferences: AlgorithmPreferences,
    telemetry: AlgorithmTelemetry,
    onUpdatePreferences: (AlgorithmPreferences) -> Unit,
    onApplyPreset: (AlgorithmPreset) -> Unit,
    onResetData: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = LocalMonogramColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("algorithm_decider_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.algorithm_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.algorithm_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("algorithm_sheet_close_button"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                }
            }

            Spacer(Modifier.height(16.dp))

            // Presets Horizontal Row
            Text(
                text = stringResource(R.string.algorithm_presets_label).uppercase(),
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
                AlgorithmPresetChip(
                    label = stringResource(R.string.algorithm_preset_balanced),
                    isSelected = preferences.preset == AlgorithmPreset.BALANCED,
                    onClick = { onApplyPreset(AlgorithmPreset.BALANCED) },
                    testTag = "preset_balanced",
                )
                AlgorithmPresetChip(
                    label = stringResource(R.string.algorithm_preset_chrono),
                    isSelected = preferences.preset == AlgorithmPreset.CHRONOLOGICAL,
                    onClick = { onApplyPreset(AlgorithmPreset.CHRONOLOGICAL) },
                    testTag = "preset_chrono",
                )
                AlgorithmPresetChip(
                    label = stringResource(R.string.algorithm_preset_close_friends),
                    isSelected = preferences.preset == AlgorithmPreset.CLOSE_FRIENDS_FIRST,
                    onClick = { onApplyPreset(AlgorithmPreset.CLOSE_FRIENDS_FIRST) },
                    testTag = "preset_close_friends",
                )
                AlgorithmPresetChip(
                    label = stringResource(R.string.algorithm_preset_viral),
                    isSelected = preferences.preset == AlgorithmPreset.VIRAL_TRENDING,
                    onClick = { onApplyPreset(AlgorithmPreset.VIRAL_TRENDING) },
                    testTag = "preset_viral",
                )
                AlgorithmPresetChip(
                    label = stringResource(R.string.algorithm_preset_photos),
                    isSelected = preferences.preset == AlgorithmPreset.PHOTO_JOURNAL,
                    onClick = { onApplyPreset(AlgorithmPreset.PHOTO_JOURNAL) },
                    testTag = "preset_photos",
                )
            }

            Spacer(Modifier.height(20.dp))

            // Ranking Sliders Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.algorithm_section_ranking),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    Spacer(Modifier.height(14.dp))

                    // 1. Recency Decay Slider
                    RankingSliderRow(
                        title = stringResource(R.string.algorithm_recency_label),
                        subtitle = stringResource(R.string.algorithm_recency_desc),
                        valueText = "${(preferences.recencyWeight * 100).toInt()}%",
                        value = preferences.recencyWeight,
                        valueRange = 0.0f..1.0f,
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Filled.AccessTime,
                        onValueChange = { newVal ->
                            onUpdatePreferences(
                                preferences.copy(
                                    recencyWeight = newVal,
                                    preset = AlgorithmPreset.BALANCED,
                                ),
                            )
                        },
                        testTag = "slider_recency",
                    )

                    Spacer(Modifier.height(14.dp))

                    // 2. Close Friends Boost Slider
                    RankingSliderRow(
                        title = stringResource(R.string.algorithm_close_friends_label),
                        subtitle = stringResource(R.string.algorithm_close_friends_desc),
                        valueText = String.format(Locale.US, "%.1fx", preferences.closeFriendsWeight),
                        value = preferences.closeFriendsWeight,
                        valueRange = 0.0f..2.0f,
                        accentColor = extendedColors.closeFriendsGreen,
                        icon = Icons.Filled.Star,
                        onValueChange = { newVal ->
                            onUpdatePreferences(
                                preferences.copy(
                                    closeFriendsWeight = newVal,
                                    preset = AlgorithmPreset.BALANCED,
                                ),
                            )
                        },
                        testTag = "slider_close_friends",
                    )

                    Spacer(Modifier.height(14.dp))

                    // 3. Likes & Engagement Slider
                    RankingSliderRow(
                        title = stringResource(R.string.algorithm_popularity_label),
                        subtitle = stringResource(R.string.algorithm_popularity_desc),
                        valueText = "${(preferences.popularityWeight * 100).toInt()}%",
                        value = preferences.popularityWeight,
                        valueRange = 0.0f..1.0f,
                        accentColor = extendedColors.likeCrimson,
                        icon = Icons.Filled.Favorite,
                        onValueChange = { newVal ->
                            onUpdatePreferences(
                                preferences.copy(
                                    popularityWeight = newVal,
                                    preset = AlgorithmPreset.BALANCED,
                                ),
                            )
                        },
                        testTag = "slider_popularity",
                    )

                    Spacer(Modifier.height(14.dp))

                    // 4. Local & Campus Buzz Slider
                    RankingSliderRow(
                        title = stringResource(R.string.algorithm_local_buzz_label),
                        subtitle = stringResource(R.string.algorithm_local_buzz_desc),
                        valueText = "${(preferences.localBuzzWeight * 100).toInt()}%",
                        value = preferences.localBuzzWeight,
                        valueRange = 0.0f..1.0f,
                        accentColor = Color(0xFF38BDF8),
                        icon = Icons.Filled.LocationOn,
                        onValueChange = { newVal ->
                            onUpdatePreferences(
                                preferences.copy(
                                    localBuzzWeight = newVal,
                                    preset = AlgorithmPreset.BALANCED,
                                ),
                            )
                        },
                        testTag = "slider_local_buzz",
                    )

                    Spacer(Modifier.height(14.dp))

                    // 5. Fresh Creators Slider
                    RankingSliderRow(
                        title = stringResource(R.string.algorithm_fresh_creators_label),
                        subtitle = stringResource(R.string.algorithm_fresh_creators_desc),
                        valueText = "${(preferences.freshCreatorsWeight * 100).toInt()}%",
                        value = preferences.freshCreatorsWeight,
                        valueRange = 0.0f..1.0f,
                        accentColor = Color(0xFFC084FC),
                        icon = Icons.Filled.Explore,
                        onValueChange = { newVal ->
                            onUpdatePreferences(
                                preferences.copy(
                                    freshCreatorsWeight = newVal,
                                    preset = AlgorithmPreset.BALANCED,
                                ),
                            )
                        },
                        testTag = "slider_fresh_creators",
                    )

                    Spacer(Modifier.height(16.dp))

                    // 4. Media Format Bias Selector
                    Text(
                        text = stringResource(R.string.algorithm_media_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.algorithm_media_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MediaBiasPill(
                            label = stringResource(R.string.algorithm_media_auto),
                            isSelected = preferences.mediaTypePreference == MediaTypePreference.AUTO,
                            onClick = {
                                onUpdatePreferences(
                                    preferences.copy(
                                        mediaTypePreference = MediaTypePreference.AUTO,
                                        preset = AlgorithmPreset.BALANCED,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "media_pref_auto",
                        )
                        MediaBiasPill(
                            label = stringResource(R.string.algorithm_media_photos),
                            isSelected = preferences.mediaTypePreference == MediaTypePreference.PHOTOS_ONLY,
                            onClick = {
                                onUpdatePreferences(
                                    preferences.copy(
                                        mediaTypePreference = MediaTypePreference.PHOTOS_ONLY,
                                        mediaTypeRatio = 0.0f,
                                        preset = AlgorithmPreset.PHOTO_JOURNAL,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "media_pref_photos",
                        )
                        MediaBiasPill(
                            label = stringResource(R.string.algorithm_media_reels),
                            isSelected = preferences.mediaTypePreference == MediaTypePreference.REELS_ONLY,
                            onClick = {
                                onUpdatePreferences(
                                    preferences.copy(
                                        mediaTypePreference = MediaTypePreference.REELS_ONLY,
                                        mediaTypeRatio = 1.0f,
                                        preset = AlgorithmPreset.BALANCED,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "media_pref_reels",
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Adaptive View & Swipe Learning Toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.algorithm_adaptive_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.algorithm_adaptive_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = preferences.adaptiveLearningEnabled,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences(preferences.copy(adaptiveLearningEnabled = enabled))
                        },
                        modifier = Modifier.testTag("switch_adaptive_learning"),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // "Your Feed Affinity" Telemetry Insights Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.algorithm_affinity_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Ratio Bar
                    val photoPct = telemetry.photoAffinityPercent
                    val videoPct = telemetry.videoAffinityPercent
                    Text(
                        text = stringResource(R.string.algorithm_affinity_ratio, photoPct, videoPct),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        if (photoPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(photoPct.toFloat().coerceAtLeast(1f))
                                    .height(8.dp)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        if (videoPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(videoPct.toFloat().coerceAtLeast(1f))
                                    .height(8.dp)
                                    .background(extendedColors.likeCrimson),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(
                            R.string.algorithm_affinity_dwell,
                            telemetry.photoDwellSeconds,
                            telemetry.videoDwellSeconds,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            R.string.algorithm_affinity_stats,
                            telemetry.likesCount,
                            telemetry.skipsCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Top Engaged Authors
                    AnimatedVisibility(visible = telemetry.topEngagedAuthors.isNotEmpty()) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Top Engaged Creators".uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                telemetry.topEngagedAuthors.take(5).forEach { author ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Text(
                                            text = "@$author",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Reset Button
                    OutlinedButton(
                        onClick = onResetData,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("algorithm_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.algorithm_reset_button))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AlgorithmPresetChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun RankingSliderRow(
    title: String,
    subtitle: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = accentColor,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
    }
}

@Composable
private fun MediaBiasPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(38.dp)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}
