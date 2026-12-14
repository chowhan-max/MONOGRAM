package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CuratedExploreVibes
import com.example.data.RankedExplorePost
import com.example.domain.ExploreFilter
import com.example.domain.MediaType
import com.example.domain.PublicProfile
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.components.LiquidGlassIconBadge
import com.example.ui.components.LiquidThemeModePill
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassPill
import com.example.ui.components.MonogramGlassTopBar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.SearchViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    currentUserId: String,
    viewModel: SearchViewModel,
    onUserClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val otherUsers = state.userResults.filterNot { it.id == currentUserId }
    val rankedPosts = state.rankedExplorePosts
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
                        modifier = Modifier.testTag("search_back_button"),
                    )
                }
            } else null,
            title = {
                Text(
                    text = stringResource(R.string.search_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
            },
            actions = {
                if (onToggleTheme != null) {
                    LiquidThemeModePill(
                        isLight = isLight,
                        onClick = onToggleTheme,
                        showIcon = false,
                        modifier = Modifier.testTag("search_theme_toggle_button"),
                    )
                }
                MonogramGlassPill(
                    selected = state.isAiVibeMode,
                    onClick = viewModel::toggleAiVibeMode,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .testTag("explore_ai_vibe_toggle"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.explore_ai_vibe_toggle),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            },
        )

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                MonogramGlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = if (state.isAiVibeMode) Icons.Filled.AutoAwesome else Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (state.query.isEmpty()) {
                                Text(
                                    text = if (state.isAiVibeMode) {
                                        stringResource(R.string.explore_ai_placeholder)
                                    } else {
                                        stringResource(R.string.search_placeholder)
                                    },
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
                                    .testTag("search_username_input"),
                            )
                        }
                        if (state.query.isNotEmpty() || state.activeVibe != null) {
                            IconButton(
                                onClick = {
                                    viewModel.selectVibe(null)
                                    viewModel.onQueryChanged("")
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Liquid Glass Media Type Filter Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    ExploreFilterChip(
                        label = stringResource(R.string.explore_filter_all),
                        selected = state.exploreFilter == ExploreFilter.ALL,
                        onClick = { viewModel.setExploreFilter(ExploreFilter.ALL) },
                        tag = "explore_chip_all",
                    )
                    ExploreFilterChip(
                        label = stringResource(R.string.explore_filter_photos),
                        selected = state.exploreFilter == ExploreFilter.PHOTOS,
                        onClick = { viewModel.setExploreFilter(ExploreFilter.PHOTOS) },
                        tag = "explore_chip_photos",
                    )
                    ExploreFilterChip(
                        label = stringResource(R.string.explore_filter_videos),
                        selected = state.exploreFilter == ExploreFilter.VIDEOS,
                        onClick = { viewModel.setExploreFilter(ExploreFilter.VIDEOS) },
                        tag = "explore_chip_videos",
                    )
                }

                // AI Curated Vibes Strip
                if (state.isAiVibeMode) {
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explore_ai_vibes_row"),
                    ) {
                        items(CuratedExploreVibes, key = { it.id }) { vibe ->
                            val selected = state.activeVibe?.id == vibe.id
                            MonogramGlassPill(
                                selected = selected,
                                onClick = { viewModel.selectVibe(vibe) },
                                modifier = Modifier.testTag("explore_vibe_${vibe.id}"),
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
                }

                if (state.isLoading || state.isExpandingAi) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(2.dp),
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                // Active AI Semantic Summary Card
                val assist = state.aiAssist
                if (state.isAiVibeMode && assist != null && assist.summary.isNotBlank()) {
                    MonogramGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("explore_ai_summary_card"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            LiquidGlassIconBadge(
                                icon = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                size = 34.dp,
                                iconSize = 16.dp,
                                selected = true,
                                shape = RoundedCornerShape(12.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = assist.summary,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (assist.suggestedVibes.isNotEmpty()) {
                                    Text(
                                        text = assist.suggestedVibes.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    OfflineErrorBanner(
                        message = state.errorMessage.orEmpty(),
                        onRetry = viewModel::refresh,
                    )
                }

                PullToRefreshBox(
                    isRefreshing = state.isLoading,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("explore_grid"),
                    ) {
                        // When searching by text (not pure vibe preset), show matching accounts at top
                        if (state.query.isNotBlank() && state.activeVibe == null) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "accounts_header") {
                                Text(
                                    text = "ACCOUNTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            if (state.userResults.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "no_accounts") {
                                    Text(
                                        text = stringResource(R.string.search_no_results),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    )
                                }
                            } else {
                                items(
                                    items = state.userResults,
                                    key = { "acct_${it.id}" },
                                    span = { GridItemSpan(maxLineSpan) },
                                ) { profile ->
                                    AccountResultRow(
                                        profile = profile,
                                        isCurrentUser = profile.id == currentUserId,
                                        onClick = { onUserClick(profile.id) },
                                    )
                                }
                            }
                            if (rankedPosts.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "matching_posts_header") {
                                    Text(
                                        text = if (state.isAiVibeMode) "AI RANKED POSTS" else "MATCHING POSTS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                                    )
                                }
                            }
                        } else if (otherUsers.isNotEmpty()) {
                            // Suggested Creators horizontal ribbon when browsing Explore
                            item(span = { GridItemSpan(maxLineSpan) }, key = "suggested_creators_strip") {
                                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                                    Text(
                                        text = "CREATORS ON MONOGRAM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(otherUsers.take(15), key = { it.id }) { creator ->
                                            MonogramGlassPill(
                                                onClick = { onUserClick(creator.id) },
                                                modifier = Modifier.testTag("suggested_creator_${creator.username}"),
                                            ) {
                                                MonogramAvatar(
                                                    username = creator.username,
                                                    avatarUrl = creator.avatarUrl,
                                                    size = 28.dp,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "@${creator.username}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3-Column AI-Ranked Explore Grid
                        if (rankedPosts.isEmpty() && !state.isLoading) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "empty_explore") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = 24.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_empty_prompt),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            items(rankedPosts, key = { "explore_${it.post.id}" }) { ranked ->
                                ExploreGridTile(
                                    ranked = ranked,
                                    onClick = { onPostClick(ranked.post.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreFilterChip(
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
private fun AccountResultRow(
    profile: PublicProfile,
    isCurrentUser: Boolean,
    onClick: () -> Unit,
) {
    MonogramGlassCard(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 10.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("search_user_${profile.username}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            MonogramAvatar(
                username = profile.username,
                avatarUrl = profile.avatarUrl,
                size = 42.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCurrentUser) "@${profile.username} (You)" else "@${profile.username}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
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
        }
    }
}

@Composable
private fun ExploreGridTile(
    ranked: RankedExplorePost,
    onClick: () -> Unit,
) {
    val post = ranked.post
    val extendedColors = LocalMonogramColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .testTag("explore_tile_${post.id}"),
    ) {
        MonogramMediaImage(
            url = if (post.mediaType == MediaType.VIDEO) {
                post.thumbnailUrl ?: post.mediaUrl
            } else {
                post.mediaUrl
            },
            contentDescription = post.caption.ifBlank { "Explore post by @${post.authorUsername}" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (post.mediaType == MediaType.VIDEO) {
            Surface(
                color = extendedColors.badgeBg,
                contentColor = extendedColors.badgeFg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reel",
                        modifier = Modifier.size(12.dp),
                    )
                    if (post.durationMs > 0L) {
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = TimeFormatters.formatDuration(post.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
        if (!ranked.matchReason.isNullOrBlank()) {
            Surface(
                color = Color(0x4705070C),
                contentColor = extendedColors.badgeFg,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, extendedColors.glassSpecularTop.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp),
            ) {
                Text(
                    text = ranked.matchReason,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}
