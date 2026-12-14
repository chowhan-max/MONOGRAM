package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.AutoDmTriggerOutcome
import com.example.domain.TimeFormatters
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.CommentsSheetState

@Composable
fun CommentsBottomSheet(
    state: CommentsSheetState,
    currentUserId: String,
    onDismiss: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDeleteComment: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    isDeveloper: Boolean = false,
    onFollowAndUnlockAutoDm: () -> Unit = {},
    onOpenAutoDmChat: (creatorId: String, creatorUsername: String) -> Unit = { _, _ -> },
    onDismissAutoDmBanner: () -> Unit = {},
) {
    if (state.postId == null) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)
        LiquidRibbonStudioBackdrop(backdropConfig = LocalBackdropConfig.current) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    ProfileGlassHeader(
                        leading = {
                            ProfileGlassIconPill(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("comments_back_button"),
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
                                text = stringResource(R.string.comments_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        },
                    )

                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when {
                            state.isLoading -> {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .align(Alignment.Center),
                                )
                            }

                            state.comments.isEmpty() -> {
                                ProfileGlassCard(
                                    cornerRadius = 26.dp,
                                    modifier = Modifier
                                        .widthIn(max = 600.dp)
                                        .padding(horizontal = 16.dp, vertical = 24.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.comments_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                    )
                                }
                            }

                            else -> {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 600.dp),
                                ) {
                                    items(state.comments, key = { it.id }) { comment ->
                                        ProfileGlassCard(
                                            cornerRadius = 22.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.Top,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                            ) {
                                                MonogramAvatar(
                                                    username = comment.authorUsername,
                                                    size = 32.dp,
                                                    onClick = { onAuthorClick(comment.userId) },
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    ) {
                                                        Text(
                                                            text = "@${comment.authorUsername}",
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onBackground,
                                                            modifier = Modifier.clickable {
                                                                onAuthorClick(comment.userId)
                                                            },
                                                        )
                                                        Text(
                                                            text = TimeFormatters.formatRelativeTime(comment.createdAt),
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = comment.body,
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 19.sp,
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                    )
                                                }
                                                if (comment.userId == currentUserId || isDeveloper) {
                                                    Spacer(Modifier.width(4.dp))
                                                    IconButton(
                                                        onClick = { onDeleteComment(comment.id) },
                                                        modifier = Modifier.size(34.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.DeleteOutline,
                                                            contentDescription = "Delete comment",
                                                            tint = if (isDeveloper && comment.userId != currentUserId) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            modifier = Modifier.size(17.dp),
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

                    AnimatedVisibility(
                        visible = state.autoDmOutcome !is AutoDmTriggerOutcome.None,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            when (val outcome = state.autoDmOutcome) {
                                is AutoDmTriggerOutcome.FollowRequired -> {
                                    AutoDmCommentBanner(
                                        creatorUsername = outcome.creatorUsername,
                                        isFollowGate = true,
                                        isAlreadySent = false,
                                        isProcessingFollow = state.isCompletingAutoDmFollow,
                                        onFollowAndUnlock = onFollowAndUnlockAutoDm,
                                        onOpenDm = {},
                                        onDismiss = onDismissAutoDmBanner,
                                    )
                                }
                                is AutoDmTriggerOutcome.Delivered -> {
                                    AutoDmCommentBanner(
                                        creatorUsername = outcome.creatorUsername,
                                        isFollowGate = false,
                                        isAlreadySent = false,
                                        isProcessingFollow = false,
                                        onFollowAndUnlock = {},
                                        onOpenDm = { onOpenAutoDmChat(outcome.creatorId, outcome.creatorUsername) },
                                        onDismiss = onDismissAutoDmBanner,
                                    )
                                }
                                is AutoDmTriggerOutcome.AlreadySent -> {
                                    AutoDmCommentBanner(
                                        creatorUsername = outcome.creatorUsername,
                                        isFollowGate = false,
                                        isAlreadySent = true,
                                        isProcessingFollow = false,
                                        onFollowAndUnlock = {},
                                        onOpenDm = { onOpenAutoDmChat("", outcome.creatorUsername) },
                                        onDismiss = onDismissAutoDmBanner,
                                    )
                                }
                                AutoDmTriggerOutcome.None -> Unit
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        ProfileGlassCard(
                            cornerRadius = 999.dp,
                            thickMul = 0.9f,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                            ) {
                                if (state.draftText.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.comments_input_hint),
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                BasicTextField(
                                    value = state.draftText,
                                    onValueChange = onDraftChange,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("comment_input_field"),
                                )
                            }
                        }

                        ProfileGlassPill(
                            onClick = onSubmit,
                            activeBright = true,
                            enabled = state.draftText.isNotBlank() && !state.isPosting,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("comment_send_button"),
                        ) {
                            if (state.isPosting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.comments_post_cta),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
