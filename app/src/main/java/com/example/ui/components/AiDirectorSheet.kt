package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AiDirectorStage
import com.example.domain.AiDirectorUiState
import com.example.domain.DetectedBeatGrid
import com.example.domain.DirectorAudioPreset
import com.example.domain.DirectorCutPlan
import com.example.domain.DirectorVibe
import com.example.domain.MediaType
import com.example.domain.TimeFormatters
import com.example.ui.theme.LocalMonogramColors
import java.io.File
import java.util.Locale

@Composable
fun AiDirectorOverlay(
    state: AiDirectorUiState,
    onAddClips: (List<Uri>) -> Unit,
    onRemoveClip: (Int) -> Unit,
    onMoveClip: (Int, Int) -> Unit,
    onSelectVibe: (DirectorVibe) -> Unit,
    onSelectAudioPreset: (DirectorAudioPreset) -> Unit,
    onSelectCustomAudio: (Uri, String) -> Unit,
    onClearCustomAudio: () -> Unit,
    onRunDirector: () -> Unit,
    onUseRenderedReel: (Uri) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extended = LocalMonogramColors.current
    val accentColor = Color(state.selectedVibe.accentHex)

    val clipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) onAddClips(uris)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val label = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) c.getString(idx) else null
                    } else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Custom Track"
            onSelectCustomAudio(uri, label)
        }
    }

    LiquidRibbonStudioBackdrop(
        backdropConfig = LocalBackdropConfig.current,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MonogramGlassTopBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MovieCreation,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_director_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !state.isWorking,
                        modifier = Modifier.testTag("ai_director_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close AI Director",
                        )
                    }
                },
                actions = {
                    Surface(
                        color = accentColor.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.padding(end = 10.dp),
                    ) {
                        Text(
                            text = "${state.clips.size}/6 Clips",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                },
            )

            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Section 1: Raw Clips Drop Deck (3-6 recommended)
                    MonogramGlassCard(
                        elevated = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ai_director_subtitle),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                MonogramGlassPill(
                                    activeBright = state.clips.isEmpty(),
                                    enabled = !state.isWorking && state.clips.size < 6,
                                    onClick = {
                                        clipPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    modifier = Modifier.testTag("ai_director_pick_clips_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VideoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (state.clips.isEmpty()) {
                                            stringResource(R.string.ai_director_pick_clips)
                                        } else {
                                            stringResource(R.string.ai_director_add_clips)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            if (state.clips.isEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(16.dp),
                                    onClick = {
                                        clipPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_director_empty_dropzone"),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 26.dp, horizontal = 18.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(30.dp),
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(R.string.ai_director_empty_clips),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_director_clips_row"),
                                ) {
                                    itemsIndexed(state.clips) { index, clip ->
                                        Box(
                                            modifier = Modifier
                                                .width(96.dp)
                                                .height(136.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .border(
                                                    width = 1.dp,
                                                    color = accentColor.copy(alpha = 0.45f),
                                                    shape = RoundedCornerShape(14.dp),
                                                ),
                                        ) {
                                            val thumbModel: Any = clip.thumbnailPath
                                                ?.takeIf { it.startsWith("/") }
                                                ?.let { File(it) }
                                                ?: clip.uri
                                            AsyncImage(
                                                model = thumbModel,
                                                contentDescription = "Clip ${index + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                Color.Black.copy(alpha = 0.45f),
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.72f),
                                                            ),
                                                        ),
                                                    ),
                                            )

                                            // Clip index + dead air trimmed pill
                                            Surface(
                                                color = extended.badgeBg,
                                                contentColor = extended.badgeFg,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(5.dp),
                                            ) {
                                                Text(
                                                    text = "#${index + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                )
                                            }

                                            if (!state.isWorking) {
                                                Surface(
                                                    color = extended.badgeBg,
                                                    contentColor = extended.badgeFg,
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .size(22.dp)
                                                        .clickable { onRemoveClip(index) }
                                                        .testTag("ai_director_remove_clip_$index"),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Close,
                                                            contentDescription = "Remove clip ${index + 1}",
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(6.dp),
                                            ) {
                                                Text(
                                                    text = if (clip.mediaType == MediaType.IMAGE) {
                                                        "PHOTO"
                                                    } else {
                                                        TimeFormatters.formatDuration(clip.durationMs)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                if (clip.deadAirTrimmedMs >= 250L) {
                                                    Text(
                                                        text = String.format(
                                                            Locale.US,
                                                            "-%.1fs trim",
                                                            clip.deadAirTrimmedMs / 1000f,
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = accentColor,
                                                    )
                                                }
                                                if (!state.isWorking && state.clips.size > 1) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        if (index > 0) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                                contentDescription = "Move clip left",
                                                                tint = Color.White,
                                                                modifier = Modifier
                                                                    .size(16.dp)
                                                                    .clickable { onMoveClip(index, index - 1) },
                                                            )
                                                        }
                                                        if (index < state.clips.lastIndex) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                                contentDescription = "Move clip right",
                                                                tint = Color.White,
                                                                modifier = Modifier
                                                                    .size(16.dp)
                                                                    .clickable { onMoveClip(index, index + 1) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (state.clips.size < 6 && !state.isWorking) {
                                        item(key = "director_add_more_tile") {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, extended.hairline),
                                                onClick = {
                                                    clipPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                                    )
                                                },
                                                modifier = Modifier
                                                    .width(72.dp)
                                                    .height(136.dp)
                                                    .testTag("ai_director_add_more_tile"),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Add,
                                                        contentDescription = "Add more clips",
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 2: Vibe & Color Grade Selector
                    MonogramGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ai_director_vibe_label),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(DirectorVibe.entries) { _, vibe ->
                                    val selected = state.selectedVibe == vibe
                                    val vibeAccent = Color(vibe.accentHex)
                                    MonogramGlassPill(
                                        activeBright = selected,
                                        accentTint = if (selected) vibeAccent.copy(alpha = 0.25f) else Color.Transparent,
                                        enabled = !state.isWorking,
                                        onClick = { onSelectVibe(vibe) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("ai_director_vibe_${vibe.name.lowercase()}"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(vibeAccent),
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = vibe.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = state.selectedVibe.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Section 3: Audio Track & Beat Grid
                    MonogramGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.ai_director_audio_label),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                MonogramGlassPill(
                                    enabled = !state.isWorking,
                                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    modifier = Modifier.testTag("ai_director_pick_audio_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ai_director_pick_audio),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            if (state.customAudioUri != null) {
                                Surface(
                                    color = accentColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.GraphicEq,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = state.customAudioLabel ?: "Custom Audio",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = onClearCustomAudio,
                                            enabled = !state.isWorking,
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Clear custom audio",
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(DirectorAudioPreset.entries) { _, preset ->
                                        val selected = state.selectedAudioPreset == preset
                                        MonogramGlassPill(
                                            activeBright = selected,
                                            enabled = !state.isWorking,
                                            onClick = { onSelectAudioPreset(preset) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("ai_director_audio_${preset.name.lowercase()}"),
                                        ) {
                                            Column {
                                                Text(
                                                    text = preset.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    text = preset.moodTag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Live Beat & Cut Timeline Visualization once analyzed
                            AnimatedVisibility(visible = state.beatGrid != null) {
                                state.beatGrid?.let { grid ->
                                    DirectorBeatWaveformTimeline(
                                        beatGrid = grid,
                                        cutPlan = state.cutPlan,
                                        accentColor = accentColor,
                                    )
                                }
                            }
                        }
                    }

                    // Working progress banner
                    if (state.isWorking) {
                        MonogramGlassCard(
                            elevated = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = state.statusDetail.ifBlank { "Working…" },
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    Text(
                                        text = "${state.progressPercent}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentColor,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                    color = accentColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                )
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    // Preview rendered Reel + Use in Reel CTA
                    val renderedUri = state.renderedReelUri
                    if (renderedUri != null && state.stage == AiDirectorStage.READY) {
                        MonogramGlassCard(
                            elevated = true,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = state.statusDetail,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accentColor,
                                    )
                                    val savedDeadAir = state.cutPlan?.totalDeadAirTrimmedMs ?: 0L
                                    if (savedDeadAir >= 300L) {
                                        Text(
                                            text = stringResource(
                                                R.string.ai_director_dead_air_saved,
                                                String.format(Locale.US, "%.1fs", savedDeadAir / 1000f),
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(9f / 16f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.Black),
                                ) {
                                    StandaloneVideoPlayer(
                                        mediaUri = renderedUri,
                                        showControls = true,
                                        initiallyMuted = false,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                MonogramGlassButton(
                                    onClick = { onUseRenderedReel(renderedUri) },
                                    activeBright = true,
                                    cornerRadius = 18.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("ai_director_apply_reel_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.ai_director_apply_cta),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }

                    // Primary 1-Tap Direct & Render Button
                    MonogramGlassButton(
                        onClick = onRunDirector,
                        enabled = state.canDirect,
                        activeBright = state.renderedReelUri == null,
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("ai_director_run_button"),
                    ) {
                        if (state.isWorking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = if (state.renderedReelUri != null && !state.isWorking) {
                                "Re-Cut with ${state.selectedVibe.displayName}"
                            } else {
                                stringResource(R.string.ai_director_run_cta)
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun DirectorBeatWaveformTimeline(
    beatGrid: DetectedBeatGrid,
    cutPlan: DirectorCutPlan?,
    accentColor: Color,
) {
    val cutCount = cutPlan?.segments?.size ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = beatGrid.sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.ai_director_beats_badge, beatGrid.bpm, cutCount),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            val peaks = beatGrid.waveformPeaks
            if (peaks.isEmpty()) return@Canvas
            val barSlot = size.width / peaks.size.toFloat()
            val barWidth = (barSlot * 0.56f).coerceAtLeast(2f)

            peaks.forEachIndexed { idx, amp ->
                val barH = (size.height * amp.coerceIn(0.1f, 1f)).coerceAtLeast(3f)
                val x = idx * barSlot + (barSlot - barWidth) * 0.5f
                val y = (size.height - barH) * 0.5f
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.42f + 0.55f * amp),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(2f, 2f),
                )
            }

            // Draw beat-synced cut lines across waveform
            val totalDur = (cutPlan?.totalDurationMs ?: beatGrid.audioDurationMs).coerceAtLeast(1L).toFloat()
            cutPlan?.segments?.forEachIndexed { i, seg ->
                if (i > 0) {
                    val normX = (seg.cutStartInOutputMs.toFloat() / totalDur).coerceIn(0f, 1f)
                    val cutX = normX * size.width
                    drawLine(
                        color = Color.White,
                        start = Offset(cutX, 0f),
                        end = Offset(cutX, size.height),
                        strokeWidth = 2.2f,
                    )
                }
            }
        }
    }
}
