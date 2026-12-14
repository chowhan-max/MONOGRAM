package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.ActivityNotification
import com.example.domain.NotificationType
import com.example.domain.PublicProfile
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.components.LiquidThemeModePill
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassHeader
import com.example.ui.components.ProfileGlassIconPill
import com.example.ui.components.ProfileGlassPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.viewmodel.SocialHubViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    viewModel: SocialHubViewModel,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    showNotificationPermissionPrompt: Boolean = false,
    onRequestNotificationPermission: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.activityState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val isLight = themeMode == ThemeMode.LIGHT

    LaunchedEffect(Unit) {
        viewModel.loadActivity(markRead = true, silent = false)
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = {
                ProfileGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("activity_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.activity_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            },
            trailing = {
                if (onToggleTheme != null) {
                    LiquidThemeModePill(
                        isLight = isLight,
                        onClick = onToggleTheme,
                        showIcon = false,
                        modifier = Modifier.testTag("activity_theme_toggle"),
                    )
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = { viewModel.loadActivity(markRead = true, silent = false) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                ) {
                    if (showNotificationPermissionPrompt) {
                        ProfileGlassCard(
                            cornerRadius = 26.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("activity_notification_permission_card"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3B82F6).copy(alpha = 0.16f))
                                        .border(
                                            1.dp,
                                            Color(0xFF3B82F6).copy(alpha = 0.32f),
                                            CircleShape,
                                        ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        tint = Color(0xFF3B82F6),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.notif_permission_banner_title),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = stringResource(R.string.notif_permission_banner_body),
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                ProfileGlassPill(
                                    onClick = onRequestNotificationPermission,
                                    activeBright = true,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("activity_enable_notifications_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.notif_permission_enable_cta),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        OfflineErrorBanner(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.loadActivity(markRead = true, silent = false) },
                        )
                    }

                    if (state.notifications.isEmpty() && state.followRequests.isEmpty() && !state.isLoading) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                        ) {
                            ProfileGlassCard(cornerRadius = 26.dp) {
                                Text(
                                    text = stringResource(R.string.activity_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("activity_list"),
                        ) {
                            if (state.followRequests.isNotEmpty()) {
                                item(key = "follow_requests_header") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.follow_requests_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = state.followRequests.size.toString(),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = extendedColors.likeCrimson,
                                        )
                                    }
                                }
                                items(state.followRequests, key = { "req_${it.id}" }) { requester ->
                                    FollowRequestRow(
                                        requester = requester,
                                        isBusy = state.respondingRequestUserId == requester.id,
                                        onProfileClick = { onOpenProfile(requester.id) },
                                        onConfirm = {
                                            viewModel.respondFollowRequest(requester.id, requester.username, approve = true)
                                        },
                                        onDelete = {
                                            viewModel.respondFollowRequest(requester.id, requester.username, approve = false)
                                        },
                                    )
                                }
                                if (state.notifications.isNotEmpty()) {
                                    item(key = "follow_requests_divider") {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = extendedColors.hairline,
                                            modifier = Modifier.padding(vertical = 4.dp),
                                        )
                                    }
                                }
                            }

                            items(state.notifications, key = { it.id }) { item ->
                                ActivityNotificationRow(
                                    notification = item,
                                    onClick = {
                                        if (!item.postId.isNullOrBlank()) {
                                            onOpenPost(item.postId)
                                        } else {
                                            onOpenProfile(item.actorId)
                                        }
                                    },
                                    onAvatarClick = { onOpenProfile(item.actorId) },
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
private fun FollowRequestRow(
    requester: PublicProfile,
    isBusy: Boolean,
    onProfileClick: () -> Unit,
    onConfirm: () -> Unit,
    onDelete: () -> Unit,
) {
    ProfileGlassCard(
        cornerRadius = 24.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("follow_request_row_${requester.username}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onProfileClick),
            ) {
                MonogramAvatar(
                    username = requester.username,
                    avatarUrl = requester.avatarUrl,
                    size = 42.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${requester.username}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.follow_requests_subtitle),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProfileGlassPill(
                    onClick = onConfirm,
                    activeBright = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("follow_request_confirm_${requester.username}"),
                ) {
                    Text(
                        text = stringResource(R.string.follow_request_confirm),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                ProfileGlassPill(
                    onClick = onDelete,
                    activeBright = false,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("follow_request_delete_${requester.username}"),
                ) {
                    Text(
                        text = stringResource(R.string.follow_request_delete),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityNotificationRow(
    notification: ActivityNotification,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val badgeIcon = when (notification.type) {
        NotificationType.LIKE -> Icons.Filled.Favorite
        NotificationType.COMMENT -> Icons.Filled.ChatBubble
        NotificationType.FOLLOW -> Icons.Filled.PersonAdd
        NotificationType.FOLLOW_REQUEST -> Icons.Filled.Lock
    }
    val badgeBg = when (notification.type) {
        NotificationType.LIKE -> Color(0xFFFF3B5C)
        NotificationType.COMMENT -> Color(0xFF3B82F6)
        NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST ->
            if (isLight) Color(0xFF0A0810) else Color.White
    }
    val badgeIconTint = when (notification.type) {
        NotificationType.LIKE, NotificationType.COMMENT -> Color.White
        NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST ->
            if (isLight) Color.White else Color(0xFF0A0810)
    }

    ProfileGlassCard(
        cornerRadius = 24.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_row_${notification.id}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                MonogramAvatar(
                    username = notification.actorUsername,
                    avatarUrl = notification.actorAvatarUrl,
                    size = 42.dp,
                    onClick = onAvatarClick,
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = badgeIconTint,
                        modifier = Modifier.size(9.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        ) {
                            append("@${notification.actorUsername} ")
                        }
                        append(notification.message)
                    },
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = TimeFormatters.formatRelativeTime(notification.createdAt),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!notification.postPreviewUrl.isNullOrBlank()) {
                Spacer(Modifier.width(10.dp))
                MonogramMediaImage(
                    url = notification.postPreviewUrl,
                    contentDescription = "Post preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            1.dp,
                            if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(12.dp),
                        ),
                )
            }
        }
    }
}
