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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DeveloperCommentItem
import com.example.domain.DeveloperReportItem
import com.example.domain.DeveloperUserAccount
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.StoryGroup
import com.example.domain.StoryItem
import com.example.domain.TimeFormatters
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.StoryViewerDialog
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.DeveloperMonitorTab
import com.example.ui.viewmodel.DeveloperMonitorViewModel
import com.example.ui.viewmodel.DeveloperPostFilter

private sealed interface PendingModerationConfirm {
    data class DeletePost(val post: PostItem) : PendingModerationConfirm
    data class DeleteStory(val story: StoryItem) : PendingModerationConfirm
    data class DeleteComment(val comment: DeveloperCommentItem) : PendingModerationConfirm
    data class SuspendUser(val user: DeveloperUserAccount, val suspend: Boolean) : PendingModerationConfirm
    data class DeleteUser(val user: DeveloperUserAccount) : PendingModerationConfirm
}

@Composable
fun DeveloperMonitorScreen(
    currentUserId: String,
    viewModel: DeveloperMonitorViewModel,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onLockNow: () -> Unit,
    onGlobalMutated: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    var pendingConfirm by remember { mutableStateOf<PendingModerationConfirm?>(null) }

    val query = state.searchQuery.trim().lowercase()

    val filteredPosts = remember(state.posts, state.postFilter, query) {
        state.posts.filter { post ->
            val matchesFilter = when (state.postFilter) {
                DeveloperPostFilter.ALL -> true
                DeveloperPostFilter.PRIVATE_ONLY -> post.isPrivate || post.authorIsPrivateAccount
                DeveloperPostFilter.PHOTOS -> post.mediaType == MediaType.IMAGE
                DeveloperPostFilter.VIDEOS -> post.mediaType == MediaType.VIDEO
            }
            val matchesQuery = query.isEmpty() ||
                post.authorUsername.lowercase().contains(query) ||
                post.caption.lowercase().contains(query)
            matchesFilter && matchesQuery
        }
    }

    val filteredReels = remember(state.posts, query) {
        state.allReels.filter { post ->
            query.isEmpty() ||
                post.authorUsername.lowercase().contains(query) ||
                post.caption.lowercase().contains(query)
        }
    }

    val filteredStories = remember(state.storyGroups, query) {
        state.allStories.filter { story ->
            query.isEmpty() ||
                story.username.lowercase().contains(query) ||
                story.caption.lowercase().contains(query)
        }
    }

    val filteredUsers = remember(state.users, query) {
        state.users.filter { user ->
            query.isEmpty() ||
                user.username.lowercase().contains(query) ||
                user.bio.lowercase().contains(query)
        }
    }

    val filteredComments = remember(state.comments, query) {
        state.comments.filter { c ->
            query.isEmpty() ||
                c.username.lowercase().contains(query) ||
                c.body.lowercase().contains(query) ||
                c.postAuthorUsername.lowercase().contains(query)
        }
    }

    val filteredReports = remember(state.reports, query) {
        state.reports.filter { r ->
            query.isEmpty() ||
                r.reporterUsername.lowercase().contains(query) ||
                r.targetUsername.lowercase().contains(query) ||
                r.reason.lowercase().contains(query)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dev_monitor_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${state.posts.size} posts · ${state.allStories.size} stories · ${state.users.size} accounts (${state.privateAccountCount} private)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { viewModel.refresh(initial = false) },
                modifier = Modifier.testTag("dev_monitor_refresh_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Refresh monitor",
                )
            }
            IconButton(
                onClick = onLockNow,
                modifier = Modifier.testTag("dev_monitor_lock_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock developer access",
                )
            }
        }

        // Search input
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchQueryChanged,
            placeholder = { Text("Filter by @username, caption, or reason…") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("dev_monitor_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        // Section Tabs
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            DeveloperMonitorTab.entries.forEach { tab ->
                val countSuffix = when (tab) {
                    DeveloperMonitorTab.POSTS -> " (${state.posts.size})"
                    DeveloperMonitorTab.REELS -> " (${state.allReels.size})"
                    DeveloperMonitorTab.STORIES -> " (${state.allStories.size})"
                    DeveloperMonitorTab.ACCOUNTS -> " (${state.users.size})"
                    DeveloperMonitorTab.MODERATION -> " (${state.reports.size + state.comments.size})"
                }
                val selected = state.activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectTab(tab) },
                    label = { Text("${tab.label}$countSuffix", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("dev_monitor_tab_${tab.name.lowercase()}"),
                )
            }
        }

        if (state.activeTab == DeveloperMonitorTab.POSTS) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                DeveloperPostFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.postFilter == filter,
                        onClick = { viewModel.selectPostFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)

        if (state.isLoading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!state.errorMessage.isNullOrBlank()) {
                    item(key = "error_banner") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                when (state.activeTab) {
                    DeveloperMonitorTab.POSTS -> {
                        if (filteredPosts.isEmpty()) {
                            item { EmptyMonitorCard("No matching posts found.") }
                        } else {
                            items(filteredPosts, key = { it.id }) { post ->
                                MonitorPostRow(
                                    post = post,
                                    isBusy = post.id in state.busyIds,
                                    onOpenPost = { onOpenPost(post.id) },
                                    onOpenAuthor = { onOpenProfile(post.userId) },
                                    onDelete = { pendingConfirm = PendingModerationConfirm.DeletePost(post) },
                                )
                            }
                        }
                    }

                    DeveloperMonitorTab.REELS -> {
                        if (filteredReels.isEmpty()) {
                            item { EmptyMonitorCard("No reels found.") }
                        } else {
                            items(filteredReels, key = { it.id }) { reel ->
                                MonitorPostRow(
                                    post = reel,
                                    isBusy = reel.id in state.busyIds,
                                    onOpenPost = { onOpenPost(reel.id) },
                                    onOpenAuthor = { onOpenProfile(reel.userId) },
                                    onDelete = { pendingConfirm = PendingModerationConfirm.DeletePost(reel) },
                                )
                            }
                        }
                    }

                    DeveloperMonitorTab.STORIES -> {
                        if (filteredStories.isEmpty()) {
                            item { EmptyMonitorCard("No active stories in the last 24 hours.") }
                        } else {
                            items(filteredStories, key = { it.id }) { story ->
                                val parentGroup = state.storyGroups.firstOrNull { it.userId == story.userId }
                                MonitorStoryRow(
                                    story = story,
                                    isBusy = story.id in state.busyIds,
                                    onViewStealth = {
                                        viewModel.openStoryGroup(
                                            parentGroup ?: StoryGroup(
                                                userId = story.userId,
                                                username = story.username,
                                                avatarUrl = story.avatarUrl,
                                                stories = listOf(story),
                                            ),
                                        )
                                    },
                                    onOpenAuthor = { onOpenProfile(story.userId) },
                                    onDelete = { pendingConfirm = PendingModerationConfirm.DeleteStory(story) },
                                )
                            }
                        }
                    }

                    DeveloperMonitorTab.ACCOUNTS -> {
                        if (filteredUsers.isEmpty()) {
                            item { EmptyMonitorCard("No user accounts found.") }
                        } else {
                            items(filteredUsers, key = { it.id }) { user ->
                                MonitorUserRow(
                                    user = user,
                                    isBusy = user.id in state.busyIds,
                                    onOpenProfile = { onOpenProfile(user.id) },
                                    onToggleSuspend = {
                                        pendingConfirm = PendingModerationConfirm.SuspendUser(
                                            user = user,
                                            suspend = !user.isSuspended,
                                        )
                                    },
                                    onDeleteAccount = {
                                        pendingConfirm = PendingModerationConfirm.DeleteUser(user)
                                    },
                                )
                            }
                        }
                    }

                    DeveloperMonitorTab.MODERATION -> {
                        if (filteredReports.isNotEmpty()) {
                            item(key = "reports_header") {
                                Text(
                                    text = "User Reports (${filteredReports.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            items(filteredReports, key = { "rep_${it.id}" }) { report ->
                                MonitorReportRow(
                                    report = report,
                                    onOpenPost = { report.targetPostId?.let(onOpenPost) },
                                    onOpenUser = { report.targetUserId?.let(onOpenProfile) },
                                )
                            }
                        }
                        item(key = "comments_header") {
                            Text(
                                text = "Recent Comments (${filteredComments.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        if (filteredComments.isEmpty()) {
                            item { EmptyMonitorCard("No comments to moderate.") }
                        } else {
                            items(filteredComments, key = { "cmt_${it.id}" }) { comment ->
                                MonitorCommentRow(
                                    comment = comment,
                                    isBusy = comment.id in state.busyIds,
                                    onOpenPost = { onOpenPost(comment.postId) },
                                    onDelete = {
                                        pendingConfirm = PendingModerationConfirm.DeleteComment(comment)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Stealth Story Viewer Dialog (zero viewer trace on server + inline delete)
    state.activeStoryViewerGroup?.let { group ->
        StoryViewerDialog(
            storyGroups = listOf(group),
            initialGroupIndex = 0,
            currentUserId = currentUserId,
            isDeveloper = true,
            onDismiss = viewModel::closeStoryViewer,
            onMarkViewed = { /* Stealth: never records developer view */ },
            onDeleteStory = { storyId ->
                viewModel.deleteStory(storyId, onMutated = onGlobalMutated)
            },
            onReplyStory = { _, _, _ -> },
            onOpenAuthor = { uid ->
                viewModel.closeStoryViewer()
                onOpenProfile(uid)
            },
        )
    }

    // Destructive Moderation Confirmation Dialog
    when (val confirm = pendingConfirm) {
        is PendingModerationConfirm.DeletePost -> {
            ModerationConfirmDialog(
                title = "Remove ${if (confirm.post.mediaType == MediaType.VIDEO) "Reel" else "Post"}?",
                body = "Permanently delete @${confirm.post.authorUsername}'s content from Monogram?",
                confirmLabel = "Delete",
                onDismiss = { pendingConfirm = null },
                onConfirm = {
                    pendingConfirm = null
                    viewModel.deletePost(confirm.post.id, onMutated = onGlobalMutated)
                },
            )
        }
        is PendingModerationConfirm.DeleteStory -> {
            ModerationConfirmDialog(
                title = "Remove Story?",
                body = "Permanently delete @${confirm.story.username}'s active story?",
                confirmLabel = "Delete",
                onDismiss = { pendingConfirm = null },
                onConfirm = {
                    pendingConfirm = null
                    viewModel.deleteStory(confirm.story.id, onMutated = onGlobalMutated)
                },
            )
        }
        is PendingModerationConfirm.DeleteComment -> {
            ModerationConfirmDialog(
                title = "Delete Comment?",
                body = "Remove @${confirm.comment.username}'s comment?",
                confirmLabel = "Delete",
                onDismiss = { pendingConfirm = null },
                onConfirm = {
                    pendingConfirm = null
                    viewModel.deleteComment(confirm.comment.id, onMutated = onGlobalMutated)
                },
            )
        }
        is PendingModerationConfirm.SuspendUser -> {
            ModerationConfirmDialog(
                title = if (confirm.suspend) "Suspend @${confirm.user.username}?" else "Restore @${confirm.user.username}?",
                body = if (confirm.suspend) {
                    "Immediately signs out all active sessions and blocks @${confirm.user.username} from signing in."
                } else {
                    "Re-enables sign-in and visibility for @${confirm.user.username}."
                },
                confirmLabel = if (confirm.suspend) "Suspend" else "Restore",
                onDismiss = { pendingConfirm = null },
                onConfirm = {
                    pendingConfirm = null
                    viewModel.setUserSuspended(confirm.user.id, confirm.suspend, onMutated = onGlobalMutated)
                },
            )
        }
        is PendingModerationConfirm.DeleteUser -> {
            ModerationConfirmDialog(
                title = "Delete @${confirm.user.username}?",
                body = "Permanently delete @${confirm.user.username} and all their posts, reels, stories, comments, and sessions. This cannot be undone.",
                confirmLabel = "Delete Account",
                onDismiss = { pendingConfirm = null },
                onConfirm = {
                    pendingConfirm = null
                    viewModel.deleteUserAccount(confirm.user.id, onMutated = onGlobalMutated)
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun MonitorPostRow(
    post: PostItem,
    isBusy: Boolean,
    onOpenPost: () -> Unit,
    onOpenAuthor: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPost),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                MonogramMediaImage(
                    url = post.thumbnailUrl ?: post.mediaUrl,
                    contentDescription = "Post preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (post.mediaType == MediaType.VIDEO) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .background(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                RoundedCornerShape(50),
                            ),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "@${post.authorUsername}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenAuthor),
                    )
                    if (post.isPrivate) {
                        StatusBadgePill("PRIVATE")
                    } else if (post.authorIsPrivateAccount) {
                        StatusBadgePill("PRIVATE ACCT")
                    }
                }
                if (post.caption.isNotBlank()) {
                    Text(
                        text = post.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${if (post.mediaType == MediaType.VIDEO) "Reel" else "Post"} · ${post.likeCount} likes · ${post.commentCount} comments · ${TimeFormatters.formatRelativeTime(post.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !isBusy,
                modifier = Modifier.testTag("dev_delete_post_${post.id}"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete post",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitorStoryRow(
    story: StoryItem,
    isBusy: Boolean,
    onViewStealth: () -> Unit,
    onOpenAuthor: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val badge = when {
        story.isPrivate -> "PRIVATE"
        story.isCloseFriends -> "CLOSE FRIENDS"
        else -> "PUBLIC"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onViewStealth),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                MonogramMediaImage(
                    url = story.thumbnailUrl ?: story.mediaUrl,
                    contentDescription = "Story preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "@${story.username}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onOpenAuthor),
                    )
                    StatusBadgePill(badge)
                }
                Text(
                    text = story.caption.ifBlank { "Tap to stealth-view (zero view trace)" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${story.viewCount} views · ${TimeFormatters.formatRelativeTime(story.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !isBusy,
                modifier = Modifier.testTag("dev_delete_story_${story.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete story",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MonitorUserRow(
    user: DeveloperUserAccount,
    isBusy: Boolean,
    onOpenProfile: () -> Unit,
    onToggleSuspend: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProfile),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            MonogramAvatar(
                username = user.username,
                avatarUrl = user.avatarUrl,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (user.isPrivate) StatusBadgePill("PRIVATE")
                    if (user.isSuspended) StatusBadgePill("SUSPENDED", isError = true)
                }
                Text(
                    text = "${user.postCount} posts · ${user.followerCount} followers",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onToggleSuspend,
                enabled = !isBusy,
                modifier = Modifier.testTag("dev_suspend_user_${user.id}"),
            ) {
                Icon(
                    imageVector = if (user.isSuspended) Icons.Filled.CheckCircle else Icons.Filled.Block,
                    contentDescription = if (user.isSuspended) "Restore account" else "Suspend account",
                    tint = if (user.isSuspended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            IconButton(
                onClick = onDeleteAccount,
                enabled = !isBusy,
                modifier = Modifier.testTag("dev_delete_user_${user.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete account",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MonitorCommentRow(
    comment: DeveloperCommentItem,
    isBusy: Boolean,
    onOpenPost: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPost),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@${comment.username} on @${comment.postAuthorUsername}'s post",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = comment.body,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = TimeFormatters.formatRelativeTime(comment.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !isBusy,
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete comment",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MonitorReportRow(
    report: DeveloperReportItem,
    onOpenPost: () -> Unit,
    onOpenUser: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (!report.targetPostId.isNullOrBlank()) onOpenPost() else onOpenUser()
            },
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusBadgePill("REPORT", isError = true)
                Text(
                    text = "@${report.reporterUsername} → @${report.targetUsername.ifBlank { "content" }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = report.reason,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = TimeFormatters.formatRelativeTime(report.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusBadgePill(
    label: String,
    isError: Boolean = false,
) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, LocalMonogramColors.current.hairline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyMonitorCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, LocalMonogramColors.current.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
        )
    }
}

@Composable
private fun ModerationConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(body, style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
