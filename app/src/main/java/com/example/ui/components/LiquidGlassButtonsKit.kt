package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.PostItem
import com.example.domain.ProfileDetails
import com.example.R
import java.util.Locale

private val HeartGlowRed = Color(0xFFFF385C)
private val CommentGlowBlue = Color(0xFF60A5FA)
private val SaveGlowAmber = Color(0xFFF59E0B)

/**
 * Tactile 3D Clear Liquid Glass Pill Button inspired by `online_viewer_net (1).html`.
 * Supports icon-only circular pills or icon + crisp single-line label/count capsules.
 */
@Composable
fun LiquidGlassSocialPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    isActive: Boolean = false,
    activeBright: Boolean = false,
    activeAccent: Color = Color.White,
    height: Dp = 42.dp,
    enabled: Boolean = true,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val iconTint by animateColorAsState(
        targetValue = when {
            activeBright && !isLight -> Color(0xFF09080F)
            activeBright && isLight -> Color(0xFFFFFFFF)
            isActive -> activeAccent
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "social_pill_tint",
    )

    val activePopScale by animateFloatAsState(
        targetValue = if (isActive) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = 0.48f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "social_pill_icon_pop",
    )

    val tintOverlay = if (isActive && !activeBright) {
        activeAccent.copy(alpha = if (isLight) 0.16f else 0.18f)
    } else {
        Color.Transparent
    }

    val isIconOnly = label.isNullOrBlank()

    MonogramGlassPill(
        elevated = isActive || activeBright,
        activeBright = activeBright,
        accentTint = tintOverlay,
        enabled = enabled,
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = if (isIconOnly) 0.dp else 13.dp,
            vertical = 0.dp,
        ),
        modifier = modifier
            .height(height)
            .then(if (isIconOnly) Modifier.size(height) else Modifier),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = activePopScale
                    scaleY = activePopScale
                },
        )
        if (!isIconOnly) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = label.orEmpty(),
                color = iconTint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Sleek, cleanly aligned 3D Liquid Glass Post Engagement Bar (`online_viewer_net (1).html` + `(2).html`).
 * Replaces raw icon rows across Home Feed cards, Post Detail, and Discover Spotlight.
 */
@Composable
fun LiquidGlassPostActionBar(
    likeCount: Int,
    commentCount: Int,
    isLiked: Boolean,
    isSaved: Boolean,
    onLikeClick: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: (() -> Unit)? = null,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
    likeTag: String = "post_like_btn",
    commentTag: String = "post_comment_btn",
    shareTag: String = "post_share_btn",
    saveTag: String = "post_save_btn",
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidGlassSocialPill(
                icon = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isLiked) {
                    stringResource(R.string.feed_unlike_cd)
                } else {
                    stringResource(R.string.feed_like_cd)
                },
                label = formatCompactMetric(likeCount),
                isActive = isLiked,
                activeAccent = HeartGlowRed,
                onClick = onLikeClick,
                modifier = Modifier.testTag(likeTag),
            )

            LiquidGlassSocialPill(
                icon = Icons.Outlined.ChatBubbleOutline,
                contentDescription = stringResource(R.string.feed_comment_cd),
                label = formatCompactMetric(commentCount),
                isActive = false,
                activeAccent = CommentGlowBlue,
                onClick = onCommentClick,
                modifier = Modifier.testTag(commentTag),
            )

            if (onShareClick != null) {
                LiquidGlassSocialPill(
                    icon = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(R.string.feed_share_cd),
                    onClick = onShareClick,
                    modifier = Modifier.testTag(shareTag),
                )
            }
        }

        LiquidGlassSocialPill(
            icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = if (isSaved) {
                stringResource(R.string.feed_unsave_cd)
            } else {
                stringResource(R.string.feed_save_cd)
            },
            isActive = isSaved,
            activeAccent = SaveGlowAmber,
            onClick = onSaveClick,
            modifier = Modifier.testTag(saveTag),
        )
    }
}

/**
 * Compact 3D Liquid Glass Follow / Requested / Following Pill for Discover cards & user lists.
 */
@Composable
fun LiquidGlassFollowPill(
    isFollowing: Boolean,
    isRequested: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
) {
    val label = when {
        isFollowing -> stringResource(R.string.profile_following_btn)
        isRequested -> stringResource(R.string.profile_requested_btn)
        else -> stringResource(R.string.profile_follow)
    }
    val icon = when {
        isFollowing -> Icons.Filled.Check
        isRequested -> Icons.Filled.Schedule
        else -> Icons.Filled.PersonAdd
    }
    val isPrimaryFollow = !isFollowing && !isRequested

    LiquidGlassSocialPill(
        icon = icon,
        contentDescription = label,
        label = label,
        activeBright = isPrimaryFollow,
        isActive = isFollowing,
        activeAccent = MaterialTheme.colorScheme.onSurface,
        height = height,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * Cleanly proportioned 3D Liquid Glass Profile Header Actions (`online_viewer_net (2).html` + `(1).html`).
 * Uses balanced 2-button rows so labels NEVER wrap or cramp on compact phones.
 */
@Composable
fun LiquidGlassProfileHeaderActions(
    isOwnProfile: Boolean,
    isFollowing: Boolean,
    isRequested: Boolean,
    onEditProfile: () -> Unit,
    onChangePhoto: () -> Unit,
    onAddStory: () -> Unit,
    onOpenInsights: () -> Unit,
    onFollowClick: () -> Unit,
    onMessageClick: () -> Unit,
    onShareProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (isOwnProfile) {
            // Row 1: Edit Profile + Change Photo (2 balanced equal pills)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidGlassSocialPill(
                    icon = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.profile_edit_bio),
                    label = stringResource(R.string.profile_edit_bio),
                    height = 44.dp,
                    onClick = onEditProfile,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_edit_bio_button"),
                )
                LiquidGlassSocialPill(
                    icon = Icons.Filled.PhotoCamera,
                    contentDescription = stringResource(R.string.profile_change_photo),
                    label = stringResource(R.string.profile_change_photo),
                    height = 44.dp,
                    onClick = onChangePhoto,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_change_photo_button"),
                )
            }

            // Row 2: Add Story + Insights + circular Share button
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidGlassSocialPill(
                    icon = Icons.Filled.AddCircleOutline,
                    contentDescription = stringResource(R.string.profile_add_story),
                    label = stringResource(R.string.profile_add_story),
                    activeBright = true,
                    height = 44.dp,
                    onClick = onAddStory,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_add_story_button"),
                )
                LiquidGlassSocialPill(
                    icon = Icons.Filled.BarChart,
                    contentDescription = stringResource(R.string.profile_insights),
                    label = stringResource(R.string.profile_insights),
                    height = 44.dp,
                    onClick = onOpenInsights,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_insights_button"),
                )
                LiquidGlassSocialPill(
                    icon = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.profile_share_cd),
                    height = 44.dp,
                    onClick = onShareProfile,
                    modifier = Modifier.testTag("profile_share_button"),
                )
            }
        } else {
            // Other User Profile: Follow (Crystal Bright when not following) + Message + circular Share
            val followLabel = when {
                isFollowing -> stringResource(R.string.profile_following_btn)
                isRequested -> stringResource(R.string.profile_requested_btn)
                else -> stringResource(R.string.profile_follow)
            }
            val followIcon = when {
                isFollowing -> Icons.Filled.Check
                isRequested -> Icons.Filled.Schedule
                else -> Icons.Filled.PersonAdd
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidGlassSocialPill(
                    icon = followIcon,
                    contentDescription = followLabel,
                    label = followLabel,
                    activeBright = !isFollowing && !isRequested,
                    isActive = isFollowing,
                    activeAccent = MaterialTheme.colorScheme.onSurface,
                    height = 44.dp,
                    onClick = onFollowClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_follow_button"),
                )
                LiquidGlassSocialPill(
                    icon = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(R.string.profile_message_btn),
                    label = stringResource(R.string.profile_message_btn),
                    height = 44.dp,
                    onClick = onMessageClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_message_button"),
                )
                LiquidGlassSocialPill(
                    icon = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.profile_share_cd),
                    height = 44.dp,
                    onClick = onShareProfile,
                    modifier = Modifier.testTag("profile_share_button"),
                )
            }
        }
    }
}

/**
 * Real computed creator analytics derived strictly from the user's actual published posts & profile counts.
 * Zero placeholder or fabricated metrics.
 */
@Immutable
data class CreatorInsightsSummary(
    val postCount: Int,
    val reelsCount: Int,
    val photosCount: Int,
    val followerCount: Int,
    val followingCount: Int,
    val savedCount: Int,
    val totalLikes: Int,
    val totalComments: Int,
    val avgLikesPerPost: Int,
    val engagementRateLabel: String,
    val topPost: PostItem?,
) {
    companion object {
        fun fromProfileDetails(details: ProfileDetails): CreatorInsightsSummary {
            val posts = details.posts
            val totalLikes = posts.sumOf { it.likeCount }
            val totalComments = posts.sumOf { it.commentCount }
            val reelsCount = posts.count { it.hasVideo }
            val photosCount = (posts.size - reelsCount).coerceAtLeast(0)
            val avgLikes = if (posts.isEmpty()) 0 else totalLikes / posts.size

            val rateLabel = if (posts.isNotEmpty() && details.followerCount > 0) {
                val pct = ((totalLikes + totalComments).toDouble() / (posts.size * details.followerCount).toDouble()) * 100.0
                String.format(Locale.US, "%.1f%%", pct)
            } else {
                "—"
            }

            val topPost = posts.maxByOrNull { it.likeCount + it.commentCount * 2 }

            return CreatorInsightsSummary(
                postCount = posts.size,
                reelsCount = reelsCount,
                photosCount = photosCount,
                followerCount = details.followerCount,
                followingCount = details.followingCount,
                savedCount = details.savedPosts.size,
                totalLikes = totalLikes,
                totalComments = totalComments,
                avgLikesPerPost = avgLikes,
                engagementRateLabel = rateLabel,
                topPost = topPost,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassCreatorInsightsSheet(
    username: String,
    summary: CreatorInsightsSummary,
    onOpenPost: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF3F5FA) else Color(0xFF0C0A14),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .navigationBarsPadding(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.creator_insights_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "@$username • ${stringResource(R.string.creator_insights_subtitle)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Primary 2x2 live metric tiles
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InsightMetricTile(
                    label = "Total Likes",
                    value = formatCompactMetric(summary.totalLikes),
                    sublabel = "Across ${summary.postCount} posts",
                    modifier = Modifier.weight(1f),
                )
                InsightMetricTile(
                    label = "Total Comments",
                    value = formatCompactMetric(summary.totalComments),
                    sublabel = "Avg ${summary.avgLikesPerPost} likes/post",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InsightMetricTile(
                    label = "Engagement Rate",
                    value = summary.engagementRateLabel,
                    sublabel = "${summary.followerCount} followers",
                    modifier = Modifier.weight(1f),
                )
                InsightMetricTile(
                    label = "Media Mix",
                    value = "${summary.photosCount}P · ${summary.reelsCount}R",
                    sublabel = "${summary.savedCount} saved items",
                    modifier = Modifier.weight(1f),
                )
            }

            // Top Performing Post (real data when posts exist)
            val best = summary.topPost
            if (best != null) {
                MonogramGlassCard(
                    elevated = true,
                    shape = RoundedCornerShape(22.dp),
                    onClick = {
                        onDismiss()
                        onOpenPost(best.id)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insights_top_post_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            AsyncImage(
                                model = best.thumbnailUrl ?: best.mediaUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                            if (best.hasVideo) {
                                Icon(
                                    imageVector = Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TOP PERFORMING POST",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = best.caption.ifBlank { "Untitled capture" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${best.likeCount} likes • ${best.commentCount} comments",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun InsightMetricTile(
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier,
) {
    MonogramGlassCard(
        elevated = true,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun formatCompactMetric(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
    count >= 10_000 -> String.format(Locale.US, "%.1fK", count / 1_000f)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000f)
    else -> count.toString()
}
