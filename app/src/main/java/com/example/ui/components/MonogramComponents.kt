package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.GoFileStreamResolver
import com.example.data.ResolvedMediaStream
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.RemixStyleRecipe
import com.example.domain.TimeFormatters
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay

@Composable
fun MonogramAvatar(
    username: String,
    avatarUrl: String? = null,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    hasFounderRing: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val initial = username.trim().firstOrNull()?.uppercase() ?: "M"
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val bgBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.surfaceContainer,
        ),
    )

    val ringBrush = remember {
        Brush.sweepGradient(
            colors = listOf(
                androidx.compose.ui.graphics.Color(0xFF38BDF8),
                androidx.compose.ui.graphics.Color(0xFFC084FC),
                androidx.compose.ui.graphics.Color(0xFFF472B6),
                androidx.compose.ui.graphics.Color(0xFF34D399),
                androidx.compose.ui.graphics.Color(0xFF38BDF8),
            ),
        )
    }

    val ringModifier = if (hasFounderRing) {
        Modifier
            .border(width = 2.5.dp, brush = ringBrush, shape = CircleShape)
            .padding(3.dp)
    } else {
        Modifier.border(1.dp, borderColor, CircleShape)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(ringModifier)
            .clip(CircleShape)
            .background(bgBrush)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            MonogramMediaImage(
                url = avatarUrl,
                contentDescription = "@$username avatar",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initial,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp,
                lineHeight = (size.value * 0.42f).sp,
                textAlign = TextAlign.Center,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun MonogramMediaImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val resolved by produceState(
        initialValue = if (GoFileStreamResolver.isGoFilePageUrl(url)) null else ResolvedMediaStream(url),
        key1 = url,
    ) {
        value = GoFileStreamResolver.resolveIfNeeded(url)
    }

    val target = resolved ?: return
    val request = remember(target) {
        ImageRequest.Builder(context)
            .data(target.directUrl)
            .apply { target.headers.forEach { (k, v) -> addHeader(k, v) } }
            .crossfade(true)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}

@Composable
fun FeedPostCard(
    post: PostItem,
    isOwnPost: Boolean,
    isActiveVideo: Boolean,
    isMuted: Boolean,
    videoController: FeedVideoPlayerController,
    onAuthorClick: (String) -> Unit,
    onLikeToggle: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onSaveToggle: () -> Unit,
    onToggleMute: () -> Unit,
    onEditRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onReportRequest: () -> Unit,
    onBlockRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onArchiveRequest: (() -> Unit)? = null,
    isDeveloper: Boolean = false,
    onMediaTap: (slideIndex: Int) -> Unit = {},
    remixRecipe: RemixStyleRecipe? = null,
    onRemixLook: ((PostItem, RemixStyleRecipe) -> Unit)? = null,
    enable3DDepth: Boolean = true,
    onManageAutoDmRequest: (() -> Unit)? = null,
    onUnlockTimeCapsuleEarly: (() -> Unit)? = null,
    onActiveSlideChanged: (Int) -> Unit = {},
) {
    val extendedColors = LocalMonogramColors.current
    val steganographyManager = LocalSteganographyManager.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var xraySlideUrl by remember { mutableStateOf<String?>(null) }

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

    val burstScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "doubleTapHeartScale",
    )

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

    var opticalLensImageUrl by remember { mutableStateOf<String?>(null) }
    val slides = post.effectiveMediaItems
    val carouselPagerState = rememberPagerState(pageCount = { slides.size })
    val currentSlideIndex = carouselPagerState.currentPage.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val activePhotoSlideUrl = slides.getOrNull(currentSlideIndex)
        ?.takeIf { it.mediaType == MediaType.IMAGE && !isCapsuleSealed }
        ?.mediaUrl

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("post_card_${post.id}"),
    ) {
        // Post Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAuthorClick(post.userId) }
                    .padding(vertical = 4.dp)
                    .testTag("post_author_${post.id}"),
            ) {
                MonogramAvatar(
                    username = post.authorUsername,
                    avatarUrl = post.authorAvatarUrl,
                    size = 36.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "@${post.authorUsername}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (post.isPrivate || (isDeveloper && post.authorIsPrivateAccount)) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("post_private_badge_${post.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = if (post.isPrivate) {
                                            stringResource(R.string.private_badge_label)
                                        } else {
                                            "Private Acct"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        val postAutoDmRule = post.autoDmRule
                        if (isOwnPost && postAutoDmRule != null) {
                            AutoDmBadgePill(
                                rule = postAutoDmRule,
                                onClick = onManageAutoDmRequest,
                                modifier = Modifier.testTag("post_auto_dm_badge_${post.id}"),
                            )
                        }
                        if (capsule != null && capsule.enabled) {
                            TimeCapsuleBadgePill(
                                capsule = capsule,
                                remainingMs = capsuleRemainingMs,
                                modifier = Modifier.testTag("post_time_capsule_badge_${post.id}"),
                            )
                        }
                    }
                    val subtitle = buildString {
                        if (post.location.isNotBlank()) {
                            append(post.location)
                            append(" • ")
                        }
                        append(TimeFormatters.formatRelativeTime(post.createdAt))
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("post_menu_button_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = stringResource(R.string.feed_more_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (isOwnPost) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit_post)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Filled.Edit, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onEditRequest()
                            },
                        )
                        if (onManageAutoDmRequest != null) {
                            val existingRule = post.autoDmRule
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            existingRule == null -> stringResource(R.string.auto_dm_card_title)
                                            existingRule.enabled -> "${stringResource(R.string.auto_dm_badge_active)} (Active)"
                                            else -> stringResource(R.string.auto_dm_badge_paused)
                                        },
                                    )
                                },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Filled.Bolt, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onManageAutoDmRequest()
                                },
                                modifier = Modifier.testTag("post_menu_auto_dm_${post.id}"),
                            )
                        }
                        if (onArchiveRequest != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_archive_post)) },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Filled.Archive, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onArchiveRequest()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete_post),
                                    color = extendedColors.likeCrimson,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    tint = extendedColors.likeCrimson,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDeleteRequest()
                            },
                        )
                    } else {
                        if (isDeveloper) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_delete_post),
                                        color = extendedColors.likeCrimson,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = extendedColors.likeCrimson,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteRequest()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_report_post)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Filled.Flag, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onReportRequest()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${stringResource(R.string.action_block_user)} @${post.authorUsername}",
                                    color = extendedColors.likeCrimson,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.PersonOff,
                                    contentDescription = null,
                                    tint = extendedColors.likeCrimson,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onBlockRequest()
                            },
                        )
                    }
                    if (!activePhotoSlideUrl.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.post_menu_optical_lens)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Filled.LensBlur, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                opticalLensImageUrl = activePhotoSlideUrl
                            },
                            modifier = Modifier.testTag("post_menu_optical_lens_${post.id}"),
                        )
                        if (steganographyManager != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.post_menu_xray_stego)) },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Filled.QrCodeScanner, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    xraySlideUrl = activePhotoSlideUrl
                                },
                                modifier = Modifier.testTag("post_menu_xray_${post.id}"),
                            )
                        }
                    }
                }
            }
        }

        // Sculpted Glass Media Frame (Single or Multi-Slide Carousel) with Single-Tap Full View & Double-Tap Like
        LaunchedEffect(post.id, currentSlideIndex, slides.size) {
            if (slides.size > 1) {
                onActiveSlideChanged(currentSlideIndex)
            }
        }
        val frameAspect = post.aspectRatio.coerceIn(0.75f, 1.45f)
        val fluidPhysicsManager = LocalFluidPhysicsManager.current
        val fluidAmbient = LocalLiquidGlassAmbient.current
        val densityPx = LocalDensity.current.density
        val displayMetrics = LocalContext.current.resources.displayMetrics
        val screenW = displayMetrics.widthPixels.toFloat().coerceAtLeast(1f)
        val screenH = displayMetrics.heightPixels.toFloat().coerceAtLeast(1f)
        var mediaRootOrigin by remember { mutableStateOf(Offset.Zero) }
        var likeButtonNormCenter by remember { mutableStateOf(Offset(0.18f, 0.65f)) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .aspectRatio(frameAspect)
                .then(
                    if (fluidAmbient.sloshEnergy > 0.008f) {
                        Modifier.graphicsLayer {
                            translationX = fluidAmbient.sloshX * 6f * densityPx
                            translationY = fluidAmbient.sloshY * 3.5f * densityPx
                            rotationZ = fluidAmbient.sloshX * 1.25f
                        }
                    } else {
                        Modifier
                    },
                )
                .onGloballyPositioned { coords ->
                    mediaRootOrigin = coords.positionInRoot()
                }
                .clip(RoundedCornerShape(24.dp))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            androidx.compose.ui.graphics.Color.White.copy(alpha = 0.24f),
                            androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
                        ),
                    ),
                    shape = RoundedCornerShape(24.dp),
                )
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .pointerInput(post.id, currentSlideIndex, isCapsuleSealed) {
                    detectTapGestures(
                        onTap = {
                            if (!isCapsuleSealed) onMediaTap(currentSlideIndex)
                        },
                        onDoubleTap = { tapOffset ->
                            if (!isCapsuleSealed) {
                                showHeartBurst = true
                                val nx = ((mediaRootOrigin.x + tapOffset.x) / screenW).coerceIn(0.05f, 0.95f)
                                val ny = ((mediaRootOrigin.y + tapOffset.y) / screenH).coerceIn(0.05f, 0.95f)
                                fluidPhysicsManager?.triggerShockwave(
                                    originX = nx,
                                    originY = ny,
                                    strength = 1.15f,
                                    warmth = 1.0f,
                                )
                                onDoubleTapLike()
                            }
                        },
                    )
                }
                .detectTwoFingerHold(key = "${post.id}_${currentSlideIndex}_$isCapsuleSealed") {
                    val activeSlide = slides.getOrNull(currentSlideIndex)
                    if (!isCapsuleSealed && activeSlide != null && activeSlide.mediaType == MediaType.IMAGE && steganographyManager != null) {
                        xraySlideUrl = activeSlide.mediaUrl
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isCapsuleSealed) Modifier.blur(26.dp) else Modifier),
            ) {
                if (slides.size > 1) {
                    HorizontalPager(
                        state = carouselPagerState,
                        key = { idx -> "${post.id}_slide_$idx" },
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val slide = slides[page]
                        val slideIsActiveVideo = !isCapsuleSealed &&
                            isActiveVideo &&
                            page == currentSlideIndex &&
                            slide.mediaType == MediaType.VIDEO
                        if (slide.mediaType == MediaType.VIDEO) {
                            InlineFeedVideoSurface(
                                postId = "${post.id}_$page",
                                mediaUrl = slide.mediaUrl,
                                thumbnailUrl = slide.thumbnailUrl,
                                durationMs = slide.durationMs,
                                isDirectStreamable = slide.isDirectStreamable,
                                isActive = slideIsActiveVideo,
                                isMuted = isMuted,
                                controller = videoController,
                                onToggleMute = onToggleMute,
                                enableTapToPause = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Gyro3DDepthPhotoCard(
                                url = slide.mediaUrl,
                                contentDescription = post.caption.ifBlank { "Photo ${page + 1} by @${post.authorUsername}" },
                                postKey = "${post.id}_$page",
                                enable3DDepth = enable3DDepth && !isCapsuleSealed,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Top-right 1 / N carousel indicator pill
                    Surface(
                        color = extendedColors.badgeBg,
                        contentColor = extendedColors.badgeFg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .testTag("post_carousel_badge_${post.id}"),
                    ) {
                        Text(
                            text = "${currentSlideIndex + 1} / ${slides.size}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                } else {
                    val slide = slides.first()
                    if (slide.mediaType == MediaType.VIDEO) {
                        InlineFeedVideoSurface(
                            postId = post.id,
                            mediaUrl = slide.mediaUrl,
                            thumbnailUrl = slide.thumbnailUrl,
                            durationMs = slide.durationMs,
                            isDirectStreamable = slide.isDirectStreamable,
                            isActive = isActiveVideo && !isCapsuleSealed,
                            isMuted = isMuted,
                            controller = videoController,
                            onToggleMute = onToggleMute,
                            enableTapToPause = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Gyro3DDepthPhotoCard(
                            url = slide.mediaUrl,
                            contentDescription = post.caption.ifBlank { "Photo by @${post.authorUsername}" },
                            postKey = post.id,
                            enable3DDepth = enable3DDepth && !isCapsuleSealed,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (isCapsuleSealed && capsule != null) {
                TimeCapsuleSealedOverlay(
                    capsule = capsule,
                    remainingMs = capsuleRemainingMs,
                    progressFraction = capsuleProgress,
                    isOwnPost = isOwnPost,
                    onUnlockEarly = onUnlockTimeCapsuleEarly,
                    compact = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Floating Liquid Glass "3D" Optical Refraction Lens launcher pill on 3D photos
            val activeSlide = slides.getOrNull(currentSlideIndex)
            val activeSlideIsPhoto = activeSlide?.mediaType == MediaType.IMAGE
            if (!isCapsuleSealed && activeSlideIsPhoto && enable3DDepth && activeSlide != null) {
                Surface(
                    onClick = { opticalLensImageUrl = activeSlide.mediaUrl },
                    shape = RoundedCornerShape(999.dp),
                    color = androidx.compose.ui.graphics.Color(0x9E080A12),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                androidx.compose.ui.graphics.Color(0xFFFFFFFF).copy(alpha = 0.45f),
                                androidx.compose.ui.graphics.Color(0xFF38BDF8).copy(alpha = 0.55f),
                            ),
                        ),
                    ),
                    modifier = Modifier
                        .align(if (slides.size > 1) Alignment.BottomEnd else Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("post_optical_lens_${post.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LensBlur,
                            contentDescription = stringResource(R.string.optical_lens_pill_cd),
                            tint = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.optical_lens_pill),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Floating Liquid Glass "Remix Look" button on photo posts
            if (!isCapsuleSealed && activeSlideIsPhoto && remixRecipe != null && onRemixLook != null) {
                Surface(
                    onClick = { onRemixLook(post, remixRecipe) },
                    shape = RoundedCornerShape(999.dp),
                    color = androidx.compose.ui.graphics.Color(0xA60A0D18),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                androidx.compose.ui.graphics.Color(0xFF38BDF8).copy(alpha = 0.78f),
                                androidx.compose.ui.graphics.Color(0xFFC084FC).copy(alpha = 0.72f),
                            ),
                        ),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .testTag("post_remix_look_${post.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.remix_look_pill)} • ${remixRecipe.displayStyleLabel}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showHeartBurst,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = extendedColors.likeCrimson,
                    modifier = Modifier
                        .size(88.dp)
                        .scale(burstScale),
                )
            }
        }

        // Monochrome pager dots for multi-item carousel posts
        if (slides.size > 1) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 2.dp),
            ) {
                val dotCount = slides.size.coerceAtMost(10)
                val activeDot = currentSlideIndex.coerceAtMost(dotCount - 1)
                repeat(dotCount) { idx ->
                    val active = idx == activeDot
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (active) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            ),
                    )
                }
            }
        }

        // Clean Sleek Engagement Row matching Home HTML design
        val likeIconScale by animateFloatAsState(
            targetValue = if (post.isLikedByMe) 1.12f else 1f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium),
            label = "post_like_scale",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val cx = (pos.x + coords.size.width * 0.5f) / screenW
                            val cy = (pos.y + coords.size.height * 0.5f) / screenH
                            likeButtonNormCenter = Offset(cx.coerceIn(0.05f, 0.95f), cy.coerceIn(0.05f, 0.95f))
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            fluidPhysicsManager?.triggerShockwave(
                                originX = likeButtonNormCenter.x,
                                originY = likeButtonNormCenter.y,
                                strength = if (!post.isLikedByMe) 1.08f else 0.55f,
                                warmth = if (!post.isLikedByMe) 1.0f else 0.15f,
                            )
                            onLikeToggle()
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("like_button_${post.id}"),
                ) {
                    Icon(
                        imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (post.isLikedByMe) {
                            stringResource(R.string.feed_unlike_cd)
                        } else {
                            stringResource(R.string.feed_like_cd)
                        },
                        tint = if (post.isLikedByMe) extendedColors.likeCrimson else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .size(21.dp)
                            .scale(likeIconScale),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatCompactMetric(post.likeCount),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCommentClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("comment_button_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = stringResource(R.string.feed_comment_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatCompactMetric(post.commentCount),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier.testTag("share_button_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.feed_share_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            IconButton(
                onClick = onSaveToggle,
                modifier = Modifier.testTag("save_button_${post.id}"),
            ) {
                Icon(
                    imageVector = if (post.isSavedByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (post.isSavedByMe) {
                        stringResource(R.string.feed_unsave_cd)
                    } else {
                        stringResource(R.string.feed_save_cd)
                    },
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Caption
        if (isCapsuleSealed) {
            Text(
                text = stringResource(R.string.time_capsule_sealed_caption_placeholder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        } else if (post.caption.isNotBlank()) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        ),
                    ) {
                        append("@${post.authorUsername}  ")
                    }
                    append(post.caption)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (post.commentCount > 0) {
            Text(
                text = "View all ${post.commentCount} comments",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable(onClick = onCommentClick)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(
            thickness = 0.5.dp,
            color = extendedColors.hairline.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }

    val activeLensUrl = opticalLensImageUrl
    if (activeLensUrl != null) {
        OpticalRefractionLensDialog(
            imageUrl = activeLensUrl,
            authorUsername = post.authorUsername,
            aspectRatio = post.aspectRatio.coerceIn(0.75f, 1.45f),
            onDismiss = { opticalLensImageUrl = null },
        )
    }

    val activeXRayUrl = xraySlideUrl
    if (activeXRayUrl != null && steganographyManager != null) {
        StegoXRayScannerDialog(
            postKey = post.id,
            coverImageUrl = activeXRayUrl,
            steganographyManager = steganographyManager,
            onDismiss = { xraySlideUrl = null },
        )
    }
}

@Composable
fun EditPostDialog(
    initialCaption: String,
    initialLocation: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var caption by remember(initialCaption) { mutableStateOf(initialCaption) }
    var location by remember(initialLocation) { mutableStateOf(initialLocation) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_edit_post)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(1000) },
                    label = { Text(stringResource(R.string.create_caption_label)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_post_caption_input"),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it.take(80) },
                    label = { Text(stringResource(R.string.create_location_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_post_location_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(caption, location) },
                modifier = Modifier.testTag("confirm_edit_post_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun FeedSkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val shimmerX by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    val base = MaterialTheme.colorScheme.surfaceContainer
    val highlight = MaterialTheme.colorScheme.surfaceContainerHigh
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shimmerX - 300f, 0f),
        end = Offset(shimmerX, 300f),
    )

    ProfileGlassCard(
        cornerRadius = 26.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush),
                )
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(9.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(brush),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush),
            )
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush),
            )
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(0.75f)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(brush),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun OfflineErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.WifiOff,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.testTag("offline_retry_button"),
            ) {
                Text(
                    text = stringResource(R.string.feed_retry),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
fun ReportContentDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val reasons = listOf(
        "Spam or misleading content",
        "Harassment or hate speech",
        "Inappropriate or explicit media",
        "Impersonation or copyright violation",
    )
    var selected by remember { mutableStateOf(reasons.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                reasons.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selected = reason }
                            .padding(vertical = 6.dp),
                    ) {
                        RadioButton(
                            selected = selected == reason,
                            onClick = { selected = reason },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(text = reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selected) },
                modifier = Modifier.testTag("confirm_report_button"),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DestructiveConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extendedColors.likeCrimson,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ),
                modifier = Modifier.testTag("confirm_destructive_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
