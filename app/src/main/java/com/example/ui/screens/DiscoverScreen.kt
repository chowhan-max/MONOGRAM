package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CuratedExploreVibes
import com.example.domain.ExploreDiscoveryMode
import com.example.domain.ExploreFilter
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.PublicProfile
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.components.LiquidGlassFollowPill
import com.example.ui.components.LiquidGlassIconBadge
import com.example.ui.components.LiquidGlassPostActionBar
import com.example.ui.components.LiquidThemeModePill
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassPill
import com.example.ui.components.MonogramGlassTopBar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.DiscoverViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onPostClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onFollowChanged: () -> Unit,
    modifier: Modifier = Modifier,
    currentUserId: String = "",
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val rankedPosts = state.rankedPosts
    val posts = state.filteredPosts
    val isLight = themeMode == ThemeMode.LIGHT

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        MonogramGlassTopBar(
            navigationIcon = if (onBack != null) {
                {
                    LiquidGlassIconBadge(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        size = 38.dp,
                        iconSize = 19.dp,
                        shape = CircleShape,
                        onClick = onBack,
                        modifier = Modifier.testTag("discover_back_button"),
                    )
                }
            } else null,
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.discover_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = stringResource(R.string.discover_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                if (onOpenSearch != null) {
                    LiquidGlassIconBadge(
                        icon = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.feed_search_cd),
                        size = 40.dp,
                        iconSize = 19.dp,
                        shape = CircleShape,
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("discover_search_button"),
                    )
                }
                if (onToggleTheme != null) {
                    LiquidThemeModePill(
                        isLight = isLight,
                        onClick = onToggleTheme,
                        showIcon = false,
                        modifier = Modifier.testTag("discover_theme_toggle_button"),
                    )
                }
                LiquidGlassIconBadge(
                    icon = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.discover_refresh_cd),
                    size = 40.dp,
                    iconSize = 19.dp,
                    shape = CircleShape,
                    onClick = { if (!state.isLoading) viewModel.loadDiscover(silent = false) },
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .testTag("discover_refresh_button"),
                )
            },
        )

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            ) {
                // Inline Liquid Glass Search Pill
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, extendedColors.glassSpecularTop.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.explore_inline_search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = state.query,
                                onValueChange = viewModel::onQueryChanged,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_inline_search_input"),
                            )
                        }
                        if (state.query.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            MonogramGlassPill(
                                onClick = { viewModel.onQueryChanged("") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("discover_clear_search_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.explore_clear_cta),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Discovery Mode pills (For You personalized vs Trending vs Following)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("discover_mode_row"),
                ) {
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_mode_for_you),
                        selected = state.discoveryMode == ExploreDiscoveryMode.FOR_YOU,
                        onClick = { viewModel.setDiscoveryMode(ExploreDiscoveryMode.FOR_YOU) },
                        tag = "discover_mode_for_you",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_mode_trending),
                        selected = state.discoveryMode == ExploreDiscoveryMode.TRENDING,
                        onClick = { viewModel.setDiscoveryMode(ExploreDiscoveryMode.TRENDING) },
                        tag = "discover_mode_trending",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_mode_following),
                        selected = state.discoveryMode == ExploreDiscoveryMode.FOLLOWING,
                        onClick = { viewModel.setDiscoveryMode(ExploreDiscoveryMode.FOLLOWING) },
                        tag = "discover_mode_following",
                    )
                }

                // Media Filter pills row (All / Photos / Videos / 3D Depth / Accounts)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                ) {
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_filter_all),
                        selected = state.filter == ExploreFilter.ALL && !state.depthOnly && !state.showAccountsOnly,
                        onClick = { viewModel.setFilter(ExploreFilter.ALL) },
                        tag = "discover_chip_all",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_filter_photos),
                        selected = state.filter == ExploreFilter.PHOTOS && !state.depthOnly && !state.showAccountsOnly,
                        onClick = { viewModel.setFilter(ExploreFilter.PHOTOS) },
                        tag = "discover_chip_photos",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_filter_videos),
                        selected = state.filter == ExploreFilter.VIDEOS && !state.depthOnly && !state.showAccountsOnly,
                        onClick = { viewModel.setFilter(ExploreFilter.VIDEOS) },
                        tag = "discover_chip_videos",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_chip_3d_depth),
                        selected = state.depthOnly && !state.showAccountsOnly,
                        onClick = { viewModel.setDepthOnly(!state.depthOnly) },
                        tag = "discover_chip_3d_depth",
                    )
                    DiscoverFilterChip(
                        label = stringResource(R.string.explore_chip_accounts),
                        selected = state.showAccountsOnly,
                        onClick = { viewModel.setShowAccountsOnly(!state.showAccountsOnly) },
                        tag = "discover_chip_accounts",
                    )
                }

                // AI-Powered Curated Vibes strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("discover_ai_vibes_row"),
                ) {
                    items(CuratedExploreVibes, key = { it.id }) { vibe ->
                        val selected = state.activeVibe?.id == vibe.id
                        MonogramGlassPill(
                            selected = selected,
                            onClick = { viewModel.selectVibe(vibe) },
                            modifier = Modifier.testTag("discover_vibe_${vibe.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = vibe.label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                if ((state.isLoading && posts.isNotEmpty()) || state.isExpandingAi || state.isSearchingUsers) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    OfflineErrorBanner(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.loadDiscover(silent = false) },
                    )
                }

                PullToRefreshBox(
                    isRefreshing = state.isLoading && posts.isNotEmpty(),
                    onRefresh = { viewModel.loadDiscover(silent = false) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val accountMatches = state.matchingUsers.filter { it.id != currentUserId }
                    when {
                        state.showAccountsOnly -> {
                            if (state.isSearchingUsers && accountMatches.isEmpty()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                                }
                            } else if (accountMatches.isEmpty()) {
                                DiscoverEmptyState(
                                    isFollowingMode = false,
                                    onBrowseForYou = { viewModel.setShowAccountsOnly(false) },
                                    onRefresh = { viewModel.onQueryChanged(state.query) },
                                )
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("discover_accounts_list"),
                                ) {
                                    items(accountMatches, key = { it.id }) { profile ->
                                        DiscoverAccountRowCard(
                                            profile = profile,
                                            isFollowing = profile.id in state.followedUserIds,
                                            isRequested = profile.id in state.requestedUserIds,
                                            isBusy = profile.id in state.followingInProgressIds,
                                            onProfileClick = { onUserClick(profile.id) },
                                            onFollowClick = {
                                                viewModel.toggleFollowCreator(
                                                    userId = profile.id,
                                                    username = profile.username,
                                                    onFollowChanged = onFollowChanged,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        state.isLoading && posts.isEmpty() -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
                            }
                        }

                        posts.isEmpty() -> {
                            DiscoverEmptyState(
                                isFollowingMode = state.discoveryMode == ExploreDiscoveryMode.FOLLOWING,
                                onBrowseForYou = { viewModel.setDiscoveryMode(ExploreDiscoveryMode.FOR_YOU) },
                                onRefresh = { viewModel.loadDiscover(silent = false) },
                            )
                        }

                        else -> {
                            val topRanked = rankedPosts.first()
                            val topPost = topRanked.post
                            val remainingRanked = rankedPosts.drop(1)

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 32.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("discover_grid"),
                            ) {
                                if (state.query.isNotBlank() && accountMatches.isNotEmpty()) {
                                    item(
                                        span = { GridItemSpan(maxLineSpan) },
                                        key = "discover_inline_accounts",
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 4.dp),
                                        ) {
                                            accountMatches.take(3).forEach { profile ->
                                                DiscoverAccountRowCard(
                                                    profile = profile,
                                                    isFollowing = profile.id in state.followedUserIds,
                                                    isRequested = profile.id in state.requestedUserIds,
                                                    isBusy = profile.id in state.followingInProgressIds,
                                                    onProfileClick = { onUserClick(profile.id) },
                                                    onFollowClick = {
                                                        viewModel.toggleFollowCreator(
                                                            userId = profile.id,
                                                            username = profile.username,
                                                            onFollowChanged = onFollowChanged,
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                                item(
                                    span = { GridItemSpan(maxLineSpan) },
                                    key = "discover_spotlight_${topPost.id}",
                                ) {
                                    DiscoverSpotlightCard(
                                        post = topPost,
                                        matchReason = topRanked.matchReason,
                                        trendingScore = topRanked.trendingScore,
                                        isOwnPost = currentUserId.isNotBlank() && topPost.userId == currentUserId,
                                        isFollowing = topPost.userId in state.followedUserIds,
                                        isRequested = topPost.userId in state.requestedUserIds,
                                        isFollowBusy = topPost.userId in state.followingInProgressIds,
                                        onPostClick = { onPostClick(topPost.id) },
                                        onAuthorClick = { onUserClick(topPost.userId) },
                                        onLikeClick = { viewModel.toggleLike(topPost.id) },
                                        onSaveClick = { viewModel.toggleSave(topPost.id) },
                                        onFollowClick = {
                                            viewModel.toggleFollowCreator(
                                                userId = topPost.userId,
                                                username = topPost.authorUsername,
                                                onFollowChanged = onFollowChanged,
                                            )
                                        },
                                    )
                                }

                                itemsIndexed(
                                    items = remainingRanked,
                                    key = { _, item -> "discover_card_${item.post.id}" },
                                ) { index, rankedItem ->
                                    val post = rankedItem.post
                                    DiscoverGridCard(
                                        rank = index + 2,
                                        post = post,
                                        matchReason = rankedItem.matchReason,
                                        trendingScore = rankedItem.trendingScore,
                                        isOwnPost = currentUserId.isNotBlank() && post.userId == currentUserId,
                                        isFollowing = post.userId in state.followedUserIds,
                                        isRequested = post.userId in state.requestedUserIds,
                                        isFollowBusy = post.userId in state.followingInProgressIds,
                                        onPostClick = { onPostClick(post.id) },
                                        onAuthorClick = { onUserClick(post.userId) },
                                        onLikeClick = { viewModel.toggleLike(post.id) },
                                        onFollowClick = {
                                            viewModel.toggleFollowCreator(
                                                userId = post.userId,
                                                username = post.authorUsername,
                                                onFollowChanged = onFollowChanged,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSpotlightCard(
    post: PostItem,
    matchReason: String?,
    trendingScore: Int?,
    isOwnPost: Boolean,
    isFollowing: Boolean,
    isRequested: Boolean,
    isFollowBusy: Boolean,
    onPostClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onLikeClick: () -> Unit,
    onSaveClick: () -> Unit,
    onFollowClick: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(30.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discover_spotlight_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Author Header + Follow button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAuthorClick)
                        .padding(vertical = 2.dp),
                ) {
                    MonogramAvatar(
                        username = post.authorUsername,
                        avatarUrl = post.authorAvatarUrl,
                        size = 36.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "@${post.authorUsername}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = TimeFormatters.formatRelativeTime(post.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!isOwnPost) {
                    Spacer(Modifier.width(8.dp))

                    FollowPillButton(
                        isFollowing = isFollowing,
                        isRequested = isRequested,
                        isBusy = isFollowBusy,
                        testTag = "discover_follow_${post.userId}",
                        onClick = onFollowClick,
                    )
                }
            }

            // Full-bleed Media Preview with #1 badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onPostClick)
                    .testTag("discover_post_${post.id}"),
            ) {
                MonogramMediaImage(
                    url = if (post.mediaType == MediaType.VIDEO) {
                        post.thumbnailUrl ?: post.mediaUrl
                    } else {
                        post.mediaUrl
                    },
                    contentDescription = post.caption.ifBlank { "Top discover post by @${post.authorUsername}" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Top-left #1 Trending or AI Match Pill
                MonogramGlassPill(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    if (!matchReason.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    val spotlightBadgeText = when {
                        !matchReason.isNullOrBlank() -> matchReason
                        trendingScore != null -> stringResource(R.string.explore_spotlight_score, trendingScore)
                        else -> stringResource(R.string.discover_spotlight_badge)
                    }
                    Text(
                        text = spotlightBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (post.mediaType == MediaType.VIDEO) {
                    VideoDurationBadge(
                        durationMs = post.durationMs,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                    )
                }
            }

            // 3D Liquid Glass Engagement Row
            LiquidGlassPostActionBar(
                likeCount = post.likeCount,
                commentCount = post.commentCount,
                isLiked = post.isLikedByMe,
                isSaved = post.isSavedByMe,
                onLikeClick = onLikeClick,
                onCommentClick = onPostClick,
                onShareClick = null,
                onSaveClick = onSaveClick,
                likeTag = "discover_like_${post.id}",
                commentTag = "discover_comment_${post.id}",
                saveTag = "discover_save_${post.id}",
            )

            if (post.caption.isNotBlank()) {
                Text(
                    text = post.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun DiscoverGridCard(
    rank: Int,
    post: PostItem,
    matchReason: String?,
    trendingScore: Int?,
    isOwnPost: Boolean,
    isFollowing: Boolean,
    isRequested: Boolean,
    isFollowBusy: Boolean,
    onPostClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onLikeClick: () -> Unit,
    onFollowClick: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    MonogramGlassCard(
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discover_post_${post.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onPostClick),
            ) {
                MonogramMediaImage(
                    url = if (post.mediaType == MediaType.VIDEO) {
                        post.thumbnailUrl ?: post.mediaUrl
                    } else {
                        post.mediaUrl
                    },
                    contentDescription = post.caption.ifBlank { "Discover post by @${post.authorUsername}" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Rank or AI Match clear crystal glass pill
                Surface(
                    color = Color(0x4705070C),
                    contentColor = extendedColors.badgeFg,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, extendedColors.glassSpecularTop.copy(alpha = 0.68f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    val badgeLabel = when {
                        !matchReason.isNullOrBlank() -> matchReason
                        trendingScore != null -> stringResource(R.string.explore_rank_score, rank, trendingScore)
                        else -> "#$rank"
                    }
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (post.mediaType == MediaType.VIDEO) {
                    VideoDurationBadge(
                        durationMs = post.durationMs,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                } else {
                    Surface(
                        color = Color(0x5205070C),
                        contentColor = Color(0xFF7DD3FC),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.75.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "3D",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }

                // Bottom gradient scrim with engagement counts
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, extendedColors.scrimOverlay),
                            ),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = if (post.isLikedByMe) extendedColors.likeCrimson else extendedColors.badgeFg,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = post.likeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.badgeFg,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = null,
                                tint = extendedColors.badgeFg,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = post.commentCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.badgeFg,
                            )
                        }
                    }
                }
            }

            // Compact footer: Author + Like + Follow
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onAuthorClick)
                            .padding(vertical = 2.dp),
                    ) {
                        MonogramAvatar(
                            username = post.authorUsername,
                            avatarUrl = post.authorAvatarUrl,
                            size = 22.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "@${post.authorUsername}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onLikeClick,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("discover_like_${post.id}"),
                    ) {
                        Icon(
                            imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(
                                if (post.isLikedByMe) R.string.feed_unlike_cd else R.string.feed_like_cd,
                            ),
                            tint = if (post.isLikedByMe) extendedColors.likeCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (!isOwnPost) {
                    FollowPillButton(
                        isFollowing = isFollowing,
                        isRequested = isRequested,
                        isBusy = isFollowBusy,
                        testTag = "discover_follow_${post.userId}",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onFollowClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverAccountRowCard(
    profile: PublicProfile,
    isFollowing: Boolean,
    isRequested: Boolean,
    isBusy: Boolean,
    onProfileClick: () -> Unit,
    onFollowClick: () -> Unit,
) {
    MonogramGlassCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onProfileClick)
            .testTag("discover_account_row_${profile.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            MonogramAvatar(
                username = profile.username,
                avatarUrl = profile.avatarUrl,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (profile.bio.isNotBlank()) {
                    Text(
                        text = profile.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            FollowPillButton(
                isFollowing = isFollowing,
                isRequested = isRequested,
                isBusy = isBusy,
                testTag = "discover_account_follow_${profile.id}",
                onClick = onFollowClick,
            )
        }
    }
}

@Composable
private fun FollowPillButton(
    isFollowing: Boolean,
    isRequested: Boolean,
    isBusy: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    LiquidGlassFollowPill(
        isFollowing = isFollowing,
        isRequested = isRequested,
        onClick = { if (!isBusy) onClick() },
        height = 36.dp,
        modifier = modifier.testTag(testTag),
    )
}

@Composable
private fun VideoDurationBadge(
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = extendedColors.badgeBg,
        contentColor = extendedColors.badgeFg,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Reel",
                modifier = Modifier.size(12.dp),
            )
            if (durationMs > 0L) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = TimeFormatters.formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun DiscoverFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    MonogramGlassPill(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun DiscoverEmptyState(
    isFollowingMode: Boolean,
    onBrowseForYou: () -> Unit,
    onRefresh: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Explore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Text(
                text = stringResource(
                    if (isFollowingMode) R.string.explore_empty_following_title
                    else R.string.discover_empty_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(
                    if (isFollowingMode) R.string.explore_empty_following_subtitle
                    else R.string.discover_empty_subtitle,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            MonogramGlassPill(
                activeBright = true,
                onClick = if (isFollowingMode) onBrowseForYou else onRefresh,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier = Modifier.testTag("discover_empty_refresh_button"),
            ) {
                Text(
                    text = stringResource(
                        if (isFollowingMode) R.string.explore_switch_for_you_cta
                        else R.string.discover_empty_cta,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
