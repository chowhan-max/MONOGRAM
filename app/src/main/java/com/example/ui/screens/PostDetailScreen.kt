package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.TimeFormatters
import com.example.ui.components.AutoDmBadgePill
import com.example.ui.components.AutoDmRuleEditorSheet
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EditPostDialog
import com.example.ui.components.FullScreenPhotoViewerDialog
import com.example.ui.components.LiquidGlassPostActionBar
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassIconPill
import com.example.ui.components.MonogramGlassTopBar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.components.TimeCapsuleBadgePill
import com.example.ui.components.TimeCapsuleSealedOverlay
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.viewmodel.FeedViewModel
import com.example.ui.viewmodel.ProfileViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    postId: String,
    currentUserId: String,
    profileViewModel: ProfileViewModel,
    feedViewModel: FeedViewModel,
    onBack: () -> Unit,
    onAuthorClick: (String) -> Unit,
    onSharePost: (PostItem) -> Unit,
    onPostDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    isDeveloper: Boolean = false,
    onOpenAutoDmChat: (creatorId: String, creatorUsername: String) -> Unit = { _, _ -> },
    onAutoDmDelivered: () -> Unit = {},
) {
    val detailState by profileViewModel.postDetailState.collectAsStateWithLifecycle()
    val commentsState by feedViewModel.commentsState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(commentsState.autoDmOutcome) {
        if (commentsState.autoDmOutcome is AutoDmTriggerOutcome.Delivered) {
            onAutoDmDelivered()
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showAutoDmEditor by remember { mutableStateOf(false) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var fullScreenPhotoSlideIndex by remember { mutableStateOf<Int?>(null) }

    val burstScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "detailHeartScale",
    )

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

    LaunchedEffect(postId) {
        profileViewModel.loadPostDetail(postId)
    }

    val post = detailState.post
    val isOwnPost = post?.userId == currentUserId
    val capsule = post?.timeCapsule
    var capsuleNowMs by remember(post?.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(post?.id, capsule?.enabled, capsule?.unlockAtMs, capsule?.unlockedEarly) {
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

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        MonogramGlassTopBar(
            title = {
                Text(
                    text = stringResource(R.string.detail_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            navigationIcon = {
                MonogramGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            actions = {
                if (post != null) {
                    Box {
                        MonogramGlassIconPill(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("detail_more_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.feed_more_cd),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            if (isOwnPost) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_edit_post)) },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        showEditDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        val existingRule = post.autoDmRule
                                        Text(
                                            when {
                                                existingRule == null -> stringResource(R.string.auto_dm_card_title)
                                                existingRule.enabled -> "${stringResource(R.string.auto_dm_badge_active)} (Active)"
                                                else -> stringResource(R.string.auto_dm_badge_paused)
                                            },
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Bolt, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        showAutoDmEditor = true
                                    },
                                    modifier = Modifier.testTag("detail_menu_auto_dm"),
                                )
                                if (isCapsuleSealed) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.time_capsule_unlock_early_cta)) },
                                        leadingIcon = { Icon(Icons.Filled.LockOpen, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            profileViewModel.unlockDetailTimeCapsuleEarly(post.id)
                                        },
                                        modifier = Modifier.testTag("detail_menu_unlock_capsule"),
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (post.isArchived) R.string.action_unarchive_post else R.string.action_archive_post,
                                            ),
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        val archiving = !post.isArchived
                                        profileViewModel.archivePost(post.id, archived = archiving) {
                                            onPostDeleted()
                                            if (archiving) onBack()
                                        }
                                    },
                                )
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
                                        showDeleteDialog = true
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
                                            showDeleteDialog = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_report_post)) },
                                    leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        showReportDialog = true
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
                                        showBlockDialog = true
                                    },
                                )
                            }
                        }
                    }
                }
            },
        )

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                detailState.isLoading -> {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(top = 64.dp)
                            .size(30.dp),
                    )
                }

                post == null -> {
                    OfflineErrorBanner(
                        message = detailState.errorMessage ?: "Post not found.",
                        onRetry = { profileViewModel.loadPostDetail(postId) },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }

                else -> {
                    MonogramGlassCard(
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 44.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAuthorClick(post.userId) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            MonogramAvatar(
                                username = post.authorUsername,
                                avatarUrl = post.authorAvatarUrl,
                                size = 38.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "@${post.authorUsername}",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    val postAutoDmRule = post.autoDmRule
                                    if (isOwnPost && postAutoDmRule != null) {
                                        AutoDmBadgePill(
                                            rule = postAutoDmRule,
                                            onClick = { showAutoDmEditor = true },
                                            modifier = Modifier.testTag("detail_auto_dm_badge"),
                                        )
                                    }
                                    if (capsule != null && capsule.enabled) {
                                        TimeCapsuleBadgePill(
                                            capsule = capsule,
                                            remainingMs = capsuleRemainingMs,
                                            modifier = Modifier.testTag("detail_time_capsule_badge"),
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
                                )
                            }
                        }

                        val slides = post.effectiveMediaItems
                        val detailPagerState = rememberPagerState(pageCount = { slides.size })
                        val currentSlideIdx = detailPagerState.currentPage.coerceIn(0, (slides.size - 1).coerceAtLeast(0))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .aspectRatio(post.aspectRatio.coerceIn(0.68f, 1.5f))
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .pointerInput(post.id, currentSlideIdx, isCapsuleSealed) {
                                    detectTapGestures(
                                        onTap = {
                                            if (!isCapsuleSealed && slides[currentSlideIdx].mediaType == MediaType.IMAGE) {
                                                fullScreenPhotoSlideIndex = currentSlideIdx
                                            }
                                        },
                                        onDoubleTap = {
                                            if (!isCapsuleSealed) {
                                                showHeartBurst = true
                                                profileViewModel.toggleDetailLike(
                                                    onlyLikeIfUnliked = true,
                                                    onSynced = { liked, count ->
                                                        feedViewModel.syncPostLike(post.id, liked, count)
                                                    },
                                                )
                                            }
                                        },
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (isCapsuleSealed) Modifier.blur(26.dp) else Modifier),
                            ) {
                                HorizontalPager(
                                    state = detailPagerState,
                                    key = { idx -> "${post.id}_detail_$idx" },
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    val slide = slides[page]
                                    if (slide.mediaType == MediaType.VIDEO) {
                                        StandaloneVideoPlayer(
                                            mediaUri = Uri.parse(slide.mediaUrl),
                                            showControls = !isCapsuleSealed,
                                            initiallyMuted = isCapsuleSealed,
                                            thumbnailUrl = slide.thumbnailUrl ?: post.thumbnailUrl,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        MonogramMediaImage(
                                            url = slide.mediaUrl,
                                            contentDescription = post.caption.ifBlank { "Photo by @${post.authorUsername}" },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }

                                if (slides.size > 1) {
                                    Surface(
                                        color = extendedColors.badgeBg,
                                        contentColor = extendedColors.badgeFg,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(12.dp),
                                    ) {
                                        Text(
                                            text = "${currentSlideIdx + 1} / ${slides.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                                    onUnlockEarly = {
                                        profileViewModel.unlockDetailTimeCapsuleEarly(post.id)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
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

                        if (slides.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 2.dp),
                            ) {
                                val dotCount = slides.size.coerceAtMost(10)
                                val activeDot = currentSlideIdx.coerceAtMost(dotCount - 1)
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

                        LiquidGlassPostActionBar(
                            likeCount = post.likeCount,
                            commentCount = post.commentCount,
                            isLiked = post.isLikedByMe,
                            isSaved = post.isSavedByMe,
                            onLikeClick = {
                                profileViewModel.toggleDetailLike(
                                    onSynced = { liked, count ->
                                        feedViewModel.syncPostLike(post.id, liked, count)
                                    },
                                )
                            },
                            onCommentClick = { feedViewModel.openComments(post.id) },
                            onShareClick = { onSharePost(post) },
                            onSaveClick = {
                                profileViewModel.toggleDetailSave { saved ->
                                    feedViewModel.syncPostSaved(post.id, saved)
                                }
                            },
                            likeTag = "detail_like_button",
                            commentTag = "detail_comment_button",
                            shareTag = "detail_share_button",
                            saveTag = "detail_save_button",
                        )

                        if (isCapsuleSealed) {
                            Text(
                                text = stringResource(R.string.time_capsule_sealed_caption_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        } else if (post.caption.isNotBlank()) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    ) {
                                        append("@${post.authorUsername}  ")
                                    }
                                    append(post.caption)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    CommentsBottomSheet(
        state = commentsState,
        currentUserId = currentUserId,
        onDismiss = feedViewModel::dismissComments,
        onDraftChange = feedViewModel::onCommentDraftChanged,
        onSubmit = {
            feedViewModel.submitComment { delta ->
                profileViewModel.incrementDetailCommentCount(postId, delta)
            }
        },
        onDeleteComment = feedViewModel::deleteComment,
        onAuthorClick = { authorId ->
            feedViewModel.dismissComments()
            onAuthorClick(authorId)
        },
        isDeveloper = isDeveloper,
        onFollowAndUnlockAutoDm = {
            feedViewModel.completeAutoDmFollowAndUnlock { delta ->
                profileViewModel.incrementDetailCommentCount(postId, delta)
            }
        },
        onOpenAutoDmChat = { creatorId, creatorUsername ->
            feedViewModel.dismissComments()
            onAutoDmDelivered()
            onOpenAutoDmChat(creatorId, creatorUsername)
        },
        onDismissAutoDmBanner = feedViewModel::dismissAutoDmCommentBanner,
    )

    if (showAutoDmEditor && post != null) {
        AutoDmRuleEditorSheet(
            initialRule = post.autoDmRule ?: AutoDmRule(postId = post.id, enabled = true),
            postId = post.id,
            creatorHandle = post.authorUsername,
            onDismiss = { showAutoDmEditor = false },
            onSave = { updatedRule ->
                profileViewModel.saveDetailPostAutoDmRule(post.id, updatedRule) {
                    feedViewModel.savePostAutoDmRule(post.id, it)
                }
                showAutoDmEditor = false
            },
        )
    }

    if (showEditDialog && post != null) {
        EditPostDialog(
            initialCaption = post.caption,
            initialLocation = post.location,
            onDismiss = { showEditDialog = false },
            onSave = { caption, location ->
                profileViewModel.editDetailPost(post.id, caption, location) {
                    feedViewModel.loadFeed(initial = false)
                }
                showEditDialog = false
            },
        )
    }

    if (showDeleteDialog && post != null) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_delete_title),
            body = stringResource(R.string.dialog_delete_body),
            confirmLabel = stringResource(R.string.action_delete_post),
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                profileViewModel.deleteDetailPost(post.id) {
                    onPostDeleted()
                    onBack()
                }
            },
        )
    }

    if (showReportDialog && post != null) {
        ReportContentDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { reason ->
                feedViewModel.reportPost(post.id, post.userId, reason)
                showReportDialog = false
            },
        )
    }

    if (showBlockDialog && post != null) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_block_title, post.authorUsername),
            body = stringResource(R.string.dialog_block_body),
            confirmLabel = stringResource(R.string.action_block_user),
            onDismiss = { showBlockDialog = false },
            onConfirm = {
                showBlockDialog = false
                feedViewModel.blockUser(post.userId, post.authorUsername)
                onBack()
            },
        )
    }

    if (fullScreenPhotoSlideIndex != null && post != null) {
        FullScreenPhotoViewerDialog(
            post = post,
            initialPage = fullScreenPhotoSlideIndex ?: 0,
            onDismiss = { fullScreenPhotoSlideIndex = null },
        )
    }
}
