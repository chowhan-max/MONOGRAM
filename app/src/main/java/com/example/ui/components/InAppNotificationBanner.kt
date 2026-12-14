package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.ActivityNotification
import com.example.domain.NotificationType
import com.example.ui.theme.LocalMonogramColors
import kotlinx.coroutines.delay

@Composable
fun InAppNotificationBanner(
    notification: ActivityNotification?,
    onOpen: (ActivityNotification) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current

    LaunchedEffect(notification?.id) {
        if (notification != null) {
            delay(4_500L)
            onDismiss()
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        AnimatedVisibility(
            visible = notification != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        ) {
            notification?.let { item ->
                val icon = when (item.type) {
                    NotificationType.LIKE -> Icons.Filled.Favorite
                    NotificationType.COMMENT -> Icons.Filled.ChatBubble
                    NotificationType.FOLLOW -> Icons.Filled.PersonAdd
                    NotificationType.FOLLOW_REQUEST -> Icons.Filled.Lock
                }
                val iconTint = when (item.type) {
                    NotificationType.LIKE -> extendedColors.likeCrimson
                    NotificationType.COMMENT -> MaterialTheme.colorScheme.onSurface
                    NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> MaterialTheme.colorScheme.primary
                }
                val title = when (item.type) {
                    NotificationType.LIKE -> stringResource(R.string.notif_title_like)
                    NotificationType.COMMENT -> stringResource(R.string.notif_title_comment)
                    NotificationType.FOLLOW -> stringResource(R.string.notif_title_follow)
                    NotificationType.FOLLOW_REQUEST -> stringResource(R.string.notif_title_follow_request)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, extendedColors.hairline),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpen(item) }
                        .testTag("in_app_notification_banner"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        Box {
                            MonogramAvatar(
                                username = item.actorUsername,
                                avatarUrl = item.actorAvatarUrl,
                                size = 40.dp,
                            )
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = iconTint,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(15.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = "@${item.actorUsername} ${item.message}".trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("in_app_notification_dismiss"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.notif_dismiss_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
