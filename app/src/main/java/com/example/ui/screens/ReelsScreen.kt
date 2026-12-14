package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import com.example.R
import com.example.data.BrandedMediaExporter
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.PostItem
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.components.AutoDmBadgePill
import com.example.ui.components.AutoDmRuleEditorSheet
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EditPostDialog
import com.example.ui.components.InlineFeedVideoSurface
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramGlassPill
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.MonogramVideoCache
import com.example.ui.components.ReelOptionsMenuSheet
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.TimeCapsuleBadgePill
import com.example.ui.components.TimeCapsuleSealedOverlay
import com.example.ui.components.rememberFeedVideoPlayerController
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.FeedViewModel
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReelsScreen(
    currentUserId: String,
    viewModel: FeedViewModel,
    onAuthorClick: (String) -> Unit,
    onCreateReelClick: () -> Unit,
    onSharePost: (PostItem) -> Unit,
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    isDeveloper: Boolean = false,
    isCoWatching: Boolean = false,
    coWatchReelPostId: String? = null,
    coWatchSyncedBy: String? = null,
    onCoWatchReelChanged: (postId: String, isPlaying: Boolean) -> Unit = { _, _ -> },
    onOpenAutoDmChat: (creatorId: String, creatorUsername: String) -> Unit = { _, _ -> },
    onAutoDmDelivered: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val commentsState by viewModel.commentsState.collectAsStateWithLifecycle()
    val pendingReelPostId by viewModel.pendingReelPostId.collectAsStateWithLifecycle()
    val reels = remember(state.posts) {
        state.posts.filter { it.hasVideo }
    }
    val videoController = rememberFeedVideoPlayerController(isMuted = state.isMuted)
    val coroutineScope = rememberCoroutineScope()
    val isLight = themeMode == ThemeMode.LIGHT

    var editingPost by remember { mutableStateOf<PostItem?>(null) }
    var deletingPost by remember { mutableStateOf<PostItem?>(null) }
    var reportingPost by remember { mutableStateOf<PostItem?>(null) }
    var blockingPost by remember { mutableStateOf<PostItem?>(null) }
    var editingAutoDmPost by remember { mutableStateOf<PostItem?>(null) }

    LaunchedEffect(commentsState.autoDmOutcome) {
        if (commentsState.autoDmOutcome is AutoDmTriggerOutcome.Delivered) {
            onAutoDmDelivered()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
    ) {
        if (reels.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Videocam,
                    contentDescription = null,
                    tint = PureWhite.copy(alpha = 0.65f),
                    modifier = Modifier.size(54.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.reels_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.reels_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                MonogramGlassPill(
                    activeBright = true,
                    onClick = onCreateReelClick,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("reels_empty_create_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reels_create_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else {
            val context = LocalContext.current
            val pagerState = rememberPagerState(pageCount = { reels.size })

            LaunchedEffect(pendingReelPostId, reels) {
                val targetId = pendingReelPostId ?: return@LaunchedEffect
                val targetIndex = reels.indexOfFirst { it.id == targetId }
                if (targetIndex >= 0) {
                    pagerState.scrollToPage(targetIndex)
                    viewModel.consumePendingReelPostId()
                }
            }

            LaunchedEffect(coWatchReelPostId, reels, isCoWatching) {
                if (!isCoWatching) return@LaunchedEffect
                val targetId = coWatchReelPostId ?: return@LaunchedEffect
                val targetIndex = reels.indexOfFirst { it.id == targetId }
                if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
                    pagerState.animateScrollToPage(targetIndex)
                }
            }

            LaunchedEffect(pagerState.currentPage, isCoWatching, reels) {
                if (isCoWatching) {
                    val activeId = reels.getOrNull(pagerState.currentPage)?.id
                    if (!activeId.isNullOrBlank() && activeId != coWatchReelPostId) {
                        onCoWatchReelChanged(activeId, true)
                    }
                }
            }

            LaunchedEffect(pagerState.currentPage) {
                videoController.resetRotation()
            }

            LaunchedEffect(pagerState.currentPage, reels, state.isMuted) {
                val idx = pagerState.currentPage
                val active = reels.getOrNull(idx)
                val activeSlide = active?.primaryVideoSlide
                val upcoming = reels.drop(idx + 1).take(2).mapNotNull { it.primaryVideoSlide?.mediaUrl ?: it.mediaUrl }
                if (upcoming.isNotEmpty()) {
                    MonogramVideoCache.prefetch(context, upcoming)
                }
                if (active != null && activeSlide != null && activeSlide.isDirectStreamable && active.timeCapsule?.isCurrentlySealed() != true) {
                    videoController.playItem(active.id, activeSlide.mediaUrl, state.isMuted)
                } else {
                    videoController.pause()
                }
            }

            VerticalPager(
                state = pagerState,
                key = { idx -> reels[idx].id },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reels_vertical_pager"),
            ) { page ->
                val post = reels[page]
                val isOwnPost = post.userId == currentUserId
                val isCurrentPage = pagerState.currentPage == page
                val isPlayingActive = isCurrentPage && videoController.isPlaying
                val isPausedOverlayVisible = isCurrentPage &&
                    !videoController.isPlaying &&
                    !videoController.isLoadingStream &&
                    !videoController.hasPlaybackError &&
                    (videoController.isFirstFrameReady || videoController.hasEnded)

                var showHeartBurst by remember { mutableStateOf(false) }
                var showOptionsSheet by remember { mutableStateOf(false) }
                var isFullScreen by remember { mutableStateOf(false) }
                var isGazeModeOn by remember { mutableStateOf(false) }

                val burstScale by animateFloatAsState(
                    targetValue = if (showHeartBurst) 1.15f else 0.4f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "reelHeartScale",
                )

                LaunchedEffect(showHeartBurst) {
                    if (showHeartBurst) {
                        delay(650L)
                        showHeartBurst = false
                    }
                }

                val capsule = post.timeCapsule
                var capsuleNowMs by remember(post.id) { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(post.id, capsule?.enabled, capsule?.unlockAtMs, capsule?.unlockedEarly) {
                    if (capsule != null && capsule.enabled && !capsule.unlockedEarly) {
                        capsuleNowMs = System.currentTimeMillis()
                        while (capsule.isCurrentlySealed(capsuleNowMs)) {
                            delay(1_000L)
                            capsuleNowMs = System.currentTimeMillis()
                        }
                    }
                }
                val isCapsuleSealed = capsule?.isCurrentlySealed(capsuleNowMs) == true
                val capsuleRemainingMs = capsule?.remainingMs(capsuleNowMs) ?: 0L
                val capsuleProgress = capsule?.progressFraction(capsuleNowMs) ?: 0f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianCanvas)
                        .pointerInput(post.id, isCapsuleSealed) {
                            detectTapGestures(
                                onTap = {
                                    if (!isCapsuleSealed) {
                                        if (isFullScreen) {
                                            isFullScreen = false
                                        } else {
                                            videoController.togglePlayPause()
                                        }
                                    }
                                },
                                onDoubleTap = {
                                    if (!isCapsuleSealed) {
                                        showHeartBurst = true
                                        viewModel.onLikeToggle(post.id, onlyLikeIfUnliked = true)
                                    }
                                },
                            )
                        },
                ) {
                    val videoSlide = post.primaryVideoSlide
                    InlineFeedVideoSurface(
                        postId = post.id,
                        mediaUrl = videoSlide?.mediaUrl ?: post.mediaUrl,
                        thumbnailUrl = videoSlide?.thumbnailUrl ?: post.thumbnailUrl,
                        durationMs = videoSlide?.durationMs ?: post.durationMs,
                        isDirectStreamable = videoSlide?.isDirectStreamable ?: post.isDirectStreamable,
                        isActive = isCurrentPage && !isCapsuleSealed,
                        isMuted = state.isMuted,
                        controller = videoController,
                        onToggleMute = viewModel::toggleMute,
                        showMuteButton = false,
                        showDurationBadge = false,
                        enableTapToPause = false,
                        resizeModeFit = true,
                        onWatchMore = if (page < reels.lastIndex) {
                            {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(page + 1)
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isCapsuleSealed) Modifier.blur(26.dp) else Modifier),
                    )

                    if (isCapsuleSealed && capsule != null) {
                        TimeCapsuleSealedOverlay(
                            capsule = capsule,
                            remainingMs = capsuleRemainingMs,
                            progressFraction = capsuleProgress,
                            isOwnPost = isOwnPost,
                            onUnlockEarly = { viewModel.unlockTimeCapsuleEarly(post.id) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Subtle full-bleed top/bottom cinematic scrim over video
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.30f),
                                    0.28f to Color.Transparent,
                                    0.64f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.78f),
                                ),
                            ),
                    )

                    if (isFullScreen) {
                        Surface(
                            color = Color(0xAA000000),
                            contentColor = PureWhite,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(16.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { isFullScreen = false }
                                .testTag("reel_exit_fullscreen_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.reel_exit_fullscreen),
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    } else {
                        val totalMs = if (isCurrentPage && videoController.resolvedDurationMs > 0L) {
                            videoController.resolvedDurationMs
                        } else {
                            post.durationMs
                        }
                        val elapsedMs = if (isCurrentPage) {
                            videoController.currentPositionMs.coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        val timerLabel = when {
                            isCurrentPage && totalMs > 0L ->
                                "${TimeFormatters.formatDuration(elapsedMs)} / ${TimeFormatters.formatDuration(totalMs)}"
                            isCurrentPage && elapsedMs > 0L ->
                                TimeFormatters.formatDuration(elapsedMs)
                            totalMs > 0L ->
                                TimeFormatters.formatDuration(totalMs)
                            else -> null
                        }
                        val progressFraction = when {
                            isCurrentPage && totalMs > 0L -> (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0.02f, 1f)
                            else -> 0f
                        }
                        val animatedProgress by animateFloatAsState(
                            targetValue = progressFraction,
                            animationSpec = tween(durationMillis = 220, easing = LinearEasing),
                            label = "reelProgressScrubber",
                        )

                        // Floating Top Clear Liquid Glass Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.65f),
                                        0.55f to Color.Black.copy(alpha = 0.25f),
                                        1.0f to Color.Transparent,
                                    ),
                                )
                                .statusBarsPadding()
                                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 20.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.reels_title),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1,
                                )
                                if (timerLabel != null) {
                                    ReelGlassBox(
                                        shape = RoundedCornerShape(999.dp),
                                        cornerRadius = 999.dp,
                                        modifier = Modifier.testTag("reel_live_timer_${post.id}"),
                                    ) {
                                        Text(
                                            text = timerLabel,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PureWhite,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (onToggleTheme != null) {
                                    ReelThemeToggleGlassPill(
                                        isLight = isLight,
                                        onClick = onToggleTheme,
                                        modifier = Modifier.testTag("reels_theme_toggle_button"),
                                    )
                                }

                                ReelGlassBox(
                                    shape = RoundedCornerShape(999.dp),
                                    cornerRadius = 999.dp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { isGazeModeOn = !isGazeModeOn }
                                        .testTag("reels_gaze_toggle_button"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isGazeModeOn) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            tint = if (isGazeModeOn) Color(0xFF7DD3FC) else PureWhite,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(
                                                if (isGazeModeOn) R.string.reels_gaze_on else R.string.reels_gaze_off,
                                            ),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isGazeModeOn) Color(0xFF7DD3FC) else PureWhite,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                ReelGlassOrbButton(
                                    onClick = viewModel::toggleMute,
                                    size = 36.dp,
                                    modifier = Modifier.testTag("reels_top_mute_button"),
                                ) {
                                    Icon(
                                        imageVector = if (state.isMuted) {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        },
                                        contentDescription = stringResource(R.string.feed_mute_toggle_cd),
                                        tint = PureWhite,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                ReelGlassOrbButton(
                                    onClick = onCreateReelClick,
                                    size = 36.dp,
                                    modifier = Modifier.testTag("reels_top_create_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = stringResource(R.string.reels_create_cta),
                                        tint = PureWhite,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = isGazeModeOn,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(140)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 60.dp, start = 16.dp, end = 16.dp),
                        ) {
                            ReelGlassBox(
                                shape = RoundedCornerShape(18.dp),
                                cornerRadius = 18.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reels_gaze_hud_bar"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Visibility,
                                        contentDescription = null,
                                        tint = Color(0xFF34D399),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.reels_gaze_hud_status),
                                        fontSize = 11.sp,
                                        color = PureWhite.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = PureWhite.copy(alpha = 0.14f),
                                        border = BorderStroke(0.75.dp, PureWhite.copy(alpha = 0.28f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                if (!isCapsuleSealed) {
                                                    showHeartBurst = true
                                                    viewModel.onLikeToggle(post.id, onlyLikeIfUnliked = true)
                                                }
                                            }
                                            .testTag("reels_gaze_double_blink_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.reels_gaze_double_blink),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PureWhite,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFF38BDF8).copy(alpha = 0.22f),
                                        border = BorderStroke(0.75.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                if (page < reels.lastIndex) {
                                                    coroutineScope.launch {
                                                        pagerState.animateScrollToPage(page + 1)
                                                    }
                                                }
                                            }
                                            .testTag("reels_gaze_tilt_next_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.reels_gaze_tilt_next),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFE0F2FE),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Center Play/Pause Clear Liquid Glass Badge
                        AnimatedVisibility(
                            visible = isPausedOverlayVisible,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(150)),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            ReelGlassBox(
                                shape = CircleShape,
                                cornerRadius = 999.dp,
                                modifier = Modifier.size(64.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(30.dp),
                                )
                            }
                        }

                        // Bottom Overlay Container (Right 3D Liquid Glass Action Rail, Bottom-Left Info, Scrubber)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding(),
                        ) {
                            // Bottom-Left Creator, Follow, Caption & Animated Audio Pill
                            Column(
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 16.dp, end = 82.dp, bottom = 112.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onAuthorClick(post.userId) },
                                    ) {
                                        ReelGlassBox(
                                            shape = CircleShape,
                                            cornerRadius = 999.dp,
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            MonogramAvatar(
                                                username = post.authorUsername,
                                                avatarUrl = post.authorAvatarUrl,
                                                size = 36.dp,
                                                modifier = Modifier.align(Alignment.Center),
                                            )
                                        }
                                        Text(
                                            text = "@${post.authorUsername}",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PureWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    if (post.isPrivate || (isDeveloper && post.authorIsPrivateAccount)) {
                                        ReelGlassBox(
                                            shape = RoundedCornerShape(999.dp),
                                            cornerRadius = 999.dp,
                                            modifier = Modifier.testTag("reel_private_badge_${post.id}"),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = PureWhite,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = if (post.isPrivate) {
                                                        stringResource(R.string.private_badge_label)
                                                    } else {
                                                        "Private Acct"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = PureWhite,
                                                )
                                            }
                                        }
                                    } else if (!isOwnPost) {
                                        ReelGlassPillButton(
                                            onClick = {
                                                viewModel.followAuthorFromFeed(post.userId, post.authorUsername)
                                            },
                                            modifier = Modifier.testTag("reel_follow_${post.id}"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.profile_follow),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PureWhite,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                    val reelAutoDmRule = post.autoDmRule
                                    if (isOwnPost && reelAutoDmRule != null) {
                                        AutoDmBadgePill(
                                            rule = reelAutoDmRule,
                                            onClick = { editingAutoDmPost = post },
                                            modifier = Modifier.testTag("reel_auto_dm_badge_${post.id}"),
                                        )
                                    }
                                    if (capsule != null && capsule.enabled) {
                                        TimeCapsuleBadgePill(
                                            capsule = capsule,
                                            remainingMs = capsuleRemainingMs,
                                            modifier = Modifier.testTag("reel_time_capsule_badge_${post.id}"),
                                        )
                                    }
                                }

                                if (isCapsuleSealed) {
                                    Text(
                                        text = stringResource(R.string.time_capsule_sealed_caption_placeholder),
                                        fontSize = 13.sp,
                                        lineHeight = 17.5.sp,
                                        color = PureWhite.copy(alpha = 0.78f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else if (post.caption.isNotBlank()) {
                                    Text(
                                        text = post.caption,
                                        fontSize = 13.sp,
                                        lineHeight = 17.5.sp,
                                        color = PureWhite.copy(alpha = 0.95f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (post.location.isNotBlank()) {
                                    Text(
                                        text = post.location,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = PureWhite.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                // Animated Equalizer + Original Audio Clear Liquid Glass Pill
                                ReelGlassPillButton(
                                    onClick = viewModel::toggleMute,
                                    modifier = Modifier.testTag("reel_audio_pill_${post.id}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        ReelEqualizerBars(isPlaying = isPlayingActive && !state.isMuted)
                                        Text(
                                            text = "Original Audio • @${post.authorUsername}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = PureWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            // Right-Side Vertical 3D Clear Liquid Glass Action Rail
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 14.dp, bottom = 112.dp),
                            ) {
                                ReelGlassRailAction(
                                    icon = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    tint = if (post.isLikedByMe) CrimsonAccent else PureWhite,
                                    label = formatCompactCount(post.likeCount),
                                    contentDescription = stringResource(R.string.feed_like_cd),
                                    onClick = { viewModel.onLikeToggle(post.id) },
                                    tag = "reel_like_${post.id}",
                                )
                                ReelGlassRailAction(
                                    icon = Icons.Filled.ChatBubbleOutline,
                                    tint = PureWhite,
                                    label = formatCompactCount(post.commentCount),
                                    contentDescription = stringResource(R.string.feed_comment_cd),
                                    onClick = { viewModel.openComments(post.id) },
                                    tag = "reel_comment_${post.id}",
                                )
                                ReelGlassRailAction(
                                    icon = Icons.AutoMirrored.Filled.Send,
                                    tint = PureWhite,
                                    label = "Share",
                                    contentDescription = stringResource(R.string.feed_share_cd),
                                    onClick = { onSharePost(post) },
                                    tag = "reel_share_${post.id}",
                                )
                                ReelGlassRailAction(
                                    icon = if (post.isSavedByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    tint = PureWhite,
                                    label = null,
                                    contentDescription = stringResource(R.string.feed_save_cd),
                                    onClick = { viewModel.onSaveToggle(post.id) },
                                    tag = "reel_save_${post.id}",
                                )
                                ReelGlassOrbButton(
                                    onClick = { showOptionsSheet = true },
                                    size = 40.dp,
                                    modifier = Modifier.testTag("reel_options_${post.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreHoriz,
                                        contentDescription = stringResource(R.string.feed_more_cd),
                                        tint = PureWhite,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                ReelSpinningAudioDisc(
                                    avatarUrl = post.authorAvatarUrl,
                                    thumbnailUrl = videoSlide?.thumbnailUrl ?: post.thumbnailUrl,
                                    username = post.authorUsername,
                                    isSpinning = isPlayingActive,
                                    onClick = { onAuthorClick(post.userId) },
                                    modifier = Modifier.testTag("reel_audio_disc_${post.id}"),
                                )
                            }

                            // Playback Progress Scrubber Bar
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 98.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(PureWhite.copy(alpha = 0.25f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedProgress)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PureWhite),
                                )
                            }
                        }
                    }

                    // Double-tap heart animation
                    AnimatedVisibility(
                        visible = showHeartBurst,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(240)),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = CrimsonAccent,
                            modifier = Modifier
                                .size(96.dp)
                                .scale(burstScale),
                        )
                    }

                    if (showOptionsSheet) {
                        ReelOptionsMenuSheet(
                            currentSpeed = videoController.speed,
                            isLooping = videoController.isLooping,
                            isFullScreen = isFullScreen,
                            isOwnPost = isOwnPost,
                            authorUsername = post.authorUsername,
                            onSpeedSelected = { speedVal -> videoController.setPlaybackSpeed(speedVal) },
                            onRotate = { videoController.rotateVideo() },
                            onFullScreenToggle = {
                                isFullScreen = !isFullScreen
                                showOptionsSheet = false
                            },
                            onLoopToggle = { videoController.toggleLoop() },
                            onShareBrandedReel = {
                                showOptionsSheet = false
                                val streamUrl = post.primaryVideoSlide?.mediaUrl ?: post.mediaUrl
                                Toast.makeText(context, "Rendering Monogram Liquid Glass end-card…", Toast.LENGTH_SHORT).show()
                                coroutineScope.launch {
                                    BrandedMediaExporter.exportBrandedReel(
                                        context = context,
                                        videoSource = streamUrl,
                                        username = post.authorUsername,
                                        includeWatermark = true,
                                    ).onSuccess { file ->
                                        BrandedMediaExporter.shareFileExternally(
                                            context = context,
                                            file = file,
                                            mimeType = "video/mp4",
                                            caption = post.caption.ifBlank { "Shared from Monogram • @${post.authorUsername}" },
                                        )
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Could not export branded Reel.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            onInterested = {
                                showOptionsSheet = false
                                viewModel.onLikeToggle(post.id, onlyLikeIfUnliked = true)
                                viewModel.recordPostDwell(
                                    authorUsername = post.authorUsername,
                                    isVideo = true,
                                    dwellSeconds = 15L,
                                    wasLiked = true,
                                    wasSkipped = false,
                                )
                            },
                            onNotInterested = {
                                showOptionsSheet = false
                                viewModel.recordPostDwell(
                                    authorUsername = post.authorUsername,
                                    isVideo = true,
                                    dwellSeconds = 1L,
                                    wasLiked = false,
                                    wasSkipped = true,
                                )
                            },
                            onEditPost = {
                                showOptionsSheet = false
                                editingPost = post
                            },
                            onArchivePost = {
                                showOptionsSheet = false
                                viewModel.archivePost(post.id)
                            },
                            onDeletePost = {
                                showOptionsSheet = false
                                deletingPost = post
                            },
                            onReportPost = {
                                showOptionsSheet = false
                                reportingPost = post
                            },
                            onBlockUser = {
                                showOptionsSheet = false
                                blockingPost = post
                            },
                            onDismiss = { showOptionsSheet = false },
                            isDeveloper = isDeveloper,
                            autoDmRule = post.autoDmRule,
                            onToggleAutoDmPause = post.autoDmRule?.let { existingRule ->
                                {
                                    viewModel.togglePostAutoDmRule(post.id, !existingRule.enabled)
                                }
                            },
                            onManageAutoDm = {
                                showOptionsSheet = false
                                editingAutoDmPost = post
                            },
                        )
                    }
                }
            }
        }
    }

    CommentsBottomSheet(
        state = commentsState,
        currentUserId = currentUserId,
        onDismiss = viewModel::dismissComments,
        onDraftChange = viewModel::onCommentDraftChanged,
        onSubmit = { viewModel.submitComment() },
        onDeleteComment = viewModel::deleteComment,
        onAuthorClick = { authorId ->
            viewModel.dismissComments()
            onAuthorClick(authorId)
        },
        isDeveloper = isDeveloper,
        onFollowAndUnlockAutoDm = { viewModel.completeAutoDmFollowAndUnlock() },
        onOpenAutoDmChat = { creatorId, creatorUsername ->
            viewModel.dismissComments()
            onAutoDmDelivered()
            onOpenAutoDmChat(creatorId, creatorUsername)
        },
        onDismissAutoDmBanner = viewModel::dismissAutoDmCommentBanner,
    )

    editingAutoDmPost?.let { targetPost ->
        AutoDmRuleEditorSheet(
            initialRule = targetPost.autoDmRule ?: AutoDmRule(postId = targetPost.id, enabled = true),
            postId = targetPost.id,
            creatorHandle = targetPost.authorUsername,
            onDismiss = { editingAutoDmPost = null },
            onSave = { updatedRule ->
                viewModel.savePostAutoDmRule(targetPost.id, updatedRule)
                editingAutoDmPost = null
            },
        )
    }

    editingPost?.let { post ->
        EditPostDialog(
            initialCaption = post.caption,
            initialLocation = post.location,
            onDismiss = { editingPost = null },
            onSave = { caption, location ->
                viewModel.editPost(post.id, caption, location)
                editingPost = null
            },
        )
    }

    deletingPost?.let { post ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_delete_title),
            body = stringResource(R.string.dialog_delete_body),
            confirmLabel = stringResource(R.string.action_delete_post),
            onDismiss = { deletingPost = null },
            onConfirm = {
                viewModel.deletePost(post.id)
                deletingPost = null
            },
        )
    }

    reportingPost?.let { post ->
        ReportContentDialog(
            onDismiss = { reportingPost = null },
            onSubmit = { reason ->
                viewModel.reportPost(post.id, post.userId, reason)
                reportingPost = null
            },
        )
    }

    blockingPost?.let { post ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_block_title, post.authorUsername),
            body = stringResource(R.string.dialog_block_body),
            confirmLabel = stringResource(R.string.action_block_user),
            onDismiss = { blockingPost = null },
            onConfirm = {
                viewModel.blockUser(post.userId, post.authorUsername)
                blockingPost = null
            },
        )
    }
}

/**
 * Borderless 3D Clear Liquid Glass container matching `.reel-glass` over full-bleed video.
 */
@Composable
private fun ReelGlassBox(
    shape: Shape,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                shadowElevation = 10.dp.toPx()
                this.shape = shape
                this.clip = true
                ambientShadowColor = Color.Black.copy(alpha = 0.34f)
                spotShadowColor = Color.Black.copy(alpha = 0.34f)
            }
            .drawWithCache {
                val radiusPx = if (cornerRadius.value > 500f) {
                    minOf(size.width, size.height) * 0.5f
                } else {
                    minOf(cornerRadius.toPx(), minOf(size.width, size.height) * 0.5f)
                }
                val corner = CornerRadius(radiusPx, radiusPx)
                val fillRadius = maxOf(size.width, size.height) * 1.15f
                val fillCenter = Offset(size.width * 0.22f, size.height * 0.12f)
                val strokeWidthPx = 1.35.dp.toPx()

                val radialBrush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = 0.26f),
                    0.48f to Color.White.copy(alpha = 0.05f),
                    1.0f to Color.White.copy(alpha = 0.13f),
                    center = fillCenter,
                    radius = fillRadius.coerceAtLeast(1f),
                )
                val bevelBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.56f),
                        Color.White.copy(alpha = 0.08f),
                        Color(0xFFB4D7FF).copy(alpha = 0.28f),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )

                onDrawBehind {
                    drawRoundRect(
                        brush = radialBrush,
                        cornerRadius = corner,
                        size = size,
                    )
                    drawRoundRect(
                        brush = bevelBrush,
                        topLeft = Offset(strokeWidthPx * 0.5f, strokeWidthPx * 0.5f),
                        size = Size(
                            (size.width - strokeWidthPx).coerceAtLeast(0f),
                            (size.height - strokeWidthPx).coerceAtLeast(0f),
                        ),
                        cornerRadius = corner,
                        style = Stroke(width = strokeWidthPx),
                    )
                }
            },
        content = content,
    )
}

@Composable
private fun ReelGlassOrbButton(
    onClick: () -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "reelOrbScale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        ReelGlassBox(
            shape = CircleShape,
            cornerRadius = 999.dp,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = PureWhite.copy(alpha = 0.28f)),
                    role = Role.Button,
                    onClick = onClick,
                ),
            content = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                    content = content,
                )
            },
        )
    }
}

@Composable
private fun ReelGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "reelPillScale",
    )

    ReelGlassBox(
        shape = RoundedCornerShape(999.dp),
        cornerRadius = 999.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = PureWhite.copy(alpha = 0.28f)),
                role = Role.Button,
                onClick = onClick,
            ),
        content = content,
    )
}

@Composable
private fun ReelThemeToggleGlassPill(
    isLight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ReelGlassPillButton(
        onClick = onClick,
        modifier = modifier.height(34.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color(0xFF0A0912) else PureWhite),
            )
            Text(
                text = if (isLight) stringResource(R.string.theme_pill_white) else stringResource(R.string.theme_pill_amoled),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = PureWhite,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ReelGlassRailAction(
    icon: ImageVector,
    tint: Color,
    label: String?,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag(tag),
    ) {
        ReelGlassOrbButton(
            onClick = onClick,
            size = 48.dp,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        if (label != null) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PureWhite,
            )
        }
    }
}

@Composable
private fun ReelSpinningAudioDisc(
    avatarUrl: String?,
    thumbnailUrl: String?,
    username: String,
    isSpinning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isSpinning) {
        if (isSpinning) {
            while (true) {
                val start = rotation.value % 360f
                rotation.snapTo(start)
                rotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 5500, easing = LinearEasing),
                )
            }
        }
    }

    val coverUrl = thumbnailUrl?.takeIf { it.isNotBlank() } ?: avatarUrl
    ReelGlassOrbButton(
        onClick = onClick,
        size = 40.dp,
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .graphicsLayer {
                    rotationZ = rotation.value
                },
        ) {
            if (!coverUrl.isNullOrBlank()) {
                MonogramMediaImage(
                    url = coverUrl,
                    contentDescription = "Original audio by @$username",
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                MonogramAvatar(
                    username = username,
                    avatarUrl = null,
                    size = 32.dp,
                )
            }
        }
    }
}

@Composable
private fun ReelEqualizerBars(isPlaying: Boolean) {
    val barFactors = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "reelEqTransition")
        val f1 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(0),
            ),
            label = "eq1",
        )
        val f2 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(250),
            ),
            label = "eq2",
        )
        val f3 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(120),
            ),
            label = "eq3",
        )
        listOf(f1, f2, f3)
    } else {
        listOf(0.45f, 0.72f, 0.45f)
    }

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(10.dp),
    ) {
        barFactors.forEach { factor ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight(factor)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PureWhite),
            )
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> {
        val m = count / 1_000_000f
        if (m >= 10f) "${m.toInt()}M" else String.format(Locale.US, "%.1f", m).removeSuffix(".0") + "M"
    }
    count >= 1_000 -> {
        val k = count / 1_000f
        if (k >= 10f) "${k.toInt()}k" else String.format(Locale.US, "%.1f", k).removeSuffix(".0") + "k"
    }
    else -> count.toString()
}
