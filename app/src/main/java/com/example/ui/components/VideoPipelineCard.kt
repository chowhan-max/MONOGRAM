package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.VideoExportProfile
import com.example.data.VideoProcessingPipeline
import com.example.domain.TimeFormatters
import com.example.domain.UploadProgress
import com.example.domain.UploadStage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.SelectedMediaSlide

@Composable
fun VideoOptimizationPanel(
    videoSlide: SelectedMediaSlide,
    selectedProfile: VideoExportProfile,
    isUpdatingCover: Boolean,
    enabled: Boolean,
    onSelectProfile: (VideoExportProfile) -> Unit,
    onCoverTimestampChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val targetDims = remember(videoSlide.sourceWidth, videoSlide.sourceHeight, selectedProfile) {
        if (videoSlide.sourceWidth > 0 && videoSlide.sourceHeight > 0) {
            VideoProcessingPipeline.computeTargetResolution(
                sourceWidth = videoSlide.sourceWidth,
                sourceHeight = videoSlide.sourceHeight,
                maxShortSide = selectedProfile.shortSidePx,
            )
        } else {
            null
        }
    }

    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("create_video_pipeline_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Extracted Cover Thumbnail Preview
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 66.dp, height = 88.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, extendedColors.hairline, RoundedCornerShape(12.dp))
                        .testTag("video_cover_preview_box"),
                ) {
                    if (videoSlide.thumbnailPreviewFile != null) {
                        AsyncImage(
                            model = videoSlide.thumbnailPreviewFile,
                            contentDescription = stringResource(R.string.video_pipeline_cover_label),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    if (isUpdatingCover) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        color = extendedColors.badgeBg,
                        contentColor = extendedColors.badgeFg,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.video_pipeline_cover_badge),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MovieFilter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.video_pipeline_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val sourceLine = buildString {
                        if (videoSlide.sourceWidth > 0 && videoSlide.sourceHeight > 0) {
                            append("${videoSlide.sourceWidth}×${videoSlide.sourceHeight}")
                        }
                        if (videoSlide.sourceSizeBytes > 0L) {
                            if (isNotEmpty()) append(" • ")
                            append(VideoProcessingPipeline.formatFileSize(videoSlide.sourceSizeBytes))
                        }
                        if (targetDims != null) {
                            if (isNotEmpty()) append(" → ")
                            append("${targetDims.width}×${targetDims.height}")
                        }
                    }
                    if (sourceLine.isNotBlank()) {
                        Text(
                            text = sourceLine,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.video_pipeline_web_badge),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (videoSlide.durationMs > 1_000L) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.video_pipeline_cover_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = videoSlide.thumbnailTimestampMs?.let {
                            TimeFormatters.formatDuration(it)
                        } ?: stringResource(R.string.video_pipeline_cover_auto),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val maxMs = videoSlide.durationMs.coerceAtLeast(1_000L).toFloat()
                val sliderVal = (videoSlide.thumbnailTimestampMs ?: (videoSlide.durationMs * 0.12f).toLong())
                    .toFloat()
                    .coerceIn(0f, maxMs)
                Slider(
                    value = sliderVal,
                    onValueChange = { pos -> onCoverTimestampChange(pos.toLong()) },
                    valueRange = 0f..maxMs,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_cover_frame_slider"),
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.HighQuality,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.video_pipeline_quality_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                VideoExportProfile.entries.forEach { profile ->
                    val isSelected = profile == selectedProfile
                    MonogramGlassPill(
                        activeBright = isSelected,
                        enabled = enabled,
                        onClick = { onSelectProfile(profile) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("video_quality_${profile.resolutionTag}"),
                    ) {
                        Text(
                            text = profile.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPipelineProgressCard(
    progress: UploadProgress,
    isVideoPipeline: Boolean,
    modifier: Modifier = Modifier,
) {
    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("create_upload_progress_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.statusMessage.ifBlank { "Uploading…" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!progress.detailSubtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = progress.detailSubtitle,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${progress.percent}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )

            if (isVideoPipeline) {
                Spacer(Modifier.height(10.dp))
                val activeStepIndex = when (progress.stage) {
                    UploadStage.EXTRACTING_THUMBNAIL -> 0
                    UploadStage.COMPRESSING -> 1
                    UploadStage.OPTIMIZING_WEB_FORMAT -> 2
                    UploadStage.UPLOADING_PRIMARY,
                    UploadStage.UPLOADING_FALLBACK,
                    UploadStage.PUBLISHING,
                    UploadStage.DONE -> 3
                    UploadStage.IDLE -> -1
                }
                val steps = listOf(
                    stringResource(R.string.video_pipeline_stage_thumb),
                    stringResource(R.string.video_pipeline_stage_compress),
                    stringResource(R.string.video_pipeline_stage_faststart),
                    stringResource(R.string.video_pipeline_stage_upload),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    steps.forEachIndexed { idx, label ->
                        val isDone = idx < activeStepIndex || progress.stage == UploadStage.DONE
                        val isActive = idx == activeStepIndex && progress.stage != UploadStage.DONE
                        val pillBg = when {
                            isDone -> Color(0xFF10B981).copy(alpha = 0.22f)
                            isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        }
                        val pillFg = when {
                            isDone -> Color(0xFF34D399)
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            color = pillBg,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                            ) {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = pillFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                } else if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(pillFg),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (isActive || isDone) FontWeight.Bold else FontWeight.Normal,
                                    color = pillFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
