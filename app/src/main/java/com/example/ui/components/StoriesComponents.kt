package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.MediaType
import com.example.domain.StoryGroup
import com.example.domain.TimeFormatters
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.delay

@Composable
fun StoriesTray(
    currentUserId: String,
    currentUsername: String,
    currentAvatarUrl: String?,
    storyGroups: List<StoryGroup>,
    onAddStoryClick: () -> Unit,
    onOpenStoryGroup: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val myStoryIndex = storyGroups.indexOfFirst { it.userId == currentUserId }
    val prismaticRingBrush = Brush.sweepGradient(
        colors = listOf(
            Color(0xFFFFFFFF),
            Color(0xFF38BDF8),
            Color(0xFFC084FC),
            Color(0xFFF472B6),
            Color(0xFFFFFFFF),
        ),
    )
    val crystallineIdleRingBrush = Brush.linearGradient(
        colors = listOf(
            PureWhite.copy(alpha = 0.55f),
            Color(0xFF38BDF8).copy(alpha = 0.30f),
            PureWhite.copy(alpha = 0.16f),
            PureWhite.copy(alpha = 0.45f),
        ),
    )

    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stories_tray"),
    ) {
        // Your Story bubble
        item(key = "your_story_slot") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable {
                        if (myStoryIndex >= 0) onOpenStoryGroup(myStoryIndex) else onAddStoryClick()
                    }
                    .testTag("your_story_bubble"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val hasMyStory = myStoryIndex >= 0
                    val myStoryIsCloseFriends = storyGroups.getOrNull(myStoryIndex)?.hasCloseFriendsStory == true
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .then(
                                when {
                                    hasMyStory && myStoryIsCloseFriends ->
                                        Modifier.border(2.2.dp, extendedColors.closeFriendsGreen, CircleShape)
                                    hasMyStory ->
                                        Modifier.border(2.2.dp, prismaticRingBrush, CircleShape)
                                    else ->
                                        Modifier.border(1.5.dp, crystallineIdleRingBrush, CircleShape)
                                },
                            )
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(2.dp),
                    ) {
                        MonogramAvatar(
                            username = currentUsername,
                            avatarUrl = currentAvatarUrl,
                            size = 54.dp,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(21.dp)
                            .clip(CircleShape)
                            .background(PureWhite)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .clickable(onClick = onAddStoryClick)
                            .testTag("add_story_plus_badge"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.stories_add_cd),
                            tint = Color.Black,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.stories_your_story),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Other users' active 24h stories
        itemsIndexed(storyGroups, key = { _, g -> g.userId }) { index, group ->
            if (group.userId == currentUserId) return@itemsIndexed
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onOpenStoryGroup(index) }
                    .testTag("story_bubble_${group.username}"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                group.hasUnviewed && group.hasCloseFriendsStory ->
                                    Modifier.border(2.2.dp, extendedColors.closeFriendsGreen, CircleShape)
                                group.hasUnviewed ->
                                    Modifier.border(2.2.dp, prismaticRingBrush, CircleShape)
                                else ->
                                    Modifier.border(1.2.dp, extendedColors.hairline, CircleShape)
                            },
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(2.dp),
                ) {
                    MonogramAvatar(
                        username = group.username,
                        avatarUrl = group.avatarUrl,
                        size = 54.dp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = group.username,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = if (group.hasUnviewed) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StoryViewerDialog(
    storyGroups: List<StoryGroup>,
    initialGroupIndex: Int,
    currentUserId: String,
    onDismiss: () -> Unit,
    onMarkViewed: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onReplyStory: (recipientId: String, username: String, text: String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    isDeveloper: Boolean = false,
) {
    if (storyGroups.isEmpty() || initialGroupIndex !in storyGroups.indices) return

    var groupIndex by remember(initialGroupIndex) { mutableIntStateOf(initialGroupIndex) }
    var slideIndex by remember(groupIndex) { mutableIntStateOf(0) }
    var progress by remember(groupIndex, slideIndex) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyDraft by remember { mutableStateOf("") }
    var xrayStoryUrl by remember { mutableStateOf<String?>(null) }
    val steganographyManager = LocalSteganographyManager.current

    val activeGroup = storyGroups.getOrNull(groupIndex) ?: return
    val activeStory = activeGroup.stories.getOrNull(slideIndex) ?: return
    val isOwnStory = activeStory.userId == currentUserId

    fun advanceNext() {
        if (slideIndex + 1 < activeGroup.stories.size) {
            slideIndex += 1
        } else if (groupIndex + 1 < storyGroups.size) {
            groupIndex += 1
            slideIndex = 0
        } else {
            onDismiss()
        }
    }

    fun stepPrev() {
        if (slideIndex > 0) {
            slideIndex -= 1
        } else if (groupIndex > 0) {
            groupIndex -= 1
            slideIndex = 0
        } else {
            progress = 0f
        }
    }

    LaunchedEffect(activeStory.id, isDeveloper) {
        if (!isDeveloper) {
            onMarkViewed(activeStory.id)
        }
    }

    LaunchedEffect(activeStory.id, isPaused, xrayStoryUrl) {
        val duration = activeStory.durationMs.coerceIn(4_500L, 15_000L)
        val stepMs = 50L
        while (progress < 1f) {
            if (!isPaused && xrayStoryUrl == null) {
                progress = (progress + stepMs.toFloat() / duration.toFloat()).coerceAtMost(1f)
            }
            delay(stepMs)
        }
        advanceNext()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .detectTwoFingerHold(key = activeStory.id) {
                    if (activeStory.mediaType == MediaType.IMAGE && steganographyManager != null) {
                        xrayStoryUrl = activeStory.mediaUrl
                    }
                }
                .pointerInput(activeStory.id) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.33f) stepPrev() else advanceNext()
                        },
                    )
                },
        ) {
            // Fullscreen Story Media
            if (activeStory.mediaType == MediaType.VIDEO && activeStory.isDirectStreamable) {
                StandaloneVideoPlayer(
                    mediaUri = Uri.parse(activeStory.mediaUrl),
                    showControls = false,
                    initiallyMuted = false,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                MonogramMediaImage(
                    url = if (activeStory.mediaType == MediaType.VIDEO) {
                        activeStory.thumbnailUrl ?: activeStory.mediaUrl
                    } else {
                        activeStory.mediaUrl
                    },
                    contentDescription = activeStory.caption.ifBlank { "Story by @${activeStory.username}" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Top gradient scrim + Progress segments + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xCC000000), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    activeGroup.stories.forEachIndexed { idx, _ ->
                        val segProgress = when {
                            idx < slideIndex -> 1f
                            idx == slideIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segProgress },
                            color = PureWhite,
                            trackColor = PureWhite.copy(alpha = 0.28f),
                            modifier = Modifier
                                .weight(1f)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                onDismiss()
                                onOpenAuthor(activeStory.userId)
                            },
                    ) {
                        MonogramAvatar(
                            username = activeStory.username,
                            avatarUrl = activeStory.avatarUrl,
                            size = 34.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "@${activeStory.username}",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = TimeFormatters.formatRelativeTime(activeStory.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.72f),
                        )
                        if (activeStory.isPrivate) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = Color(0xAA000000),
                                contentColor = PureWhite,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("story_private_badge"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = stringResource(R.string.private_badge_label),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        } else if (activeStory.isCloseFriends) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = LocalMonogramColors.current.closeFriendsGreen,
                                contentColor = PureWhite,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("story_close_friends_badge"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = stringResource(R.string.story_audience_close_friends),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }

                    if (activeStory.mediaType == MediaType.IMAGE && steganographyManager != null) {
                        IconButton(
                            onClick = { xrayStoryUrl = activeStory.mediaUrl },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                                .testTag("story_xray_scan_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.stego_xray_pill),
                                tint = Color(0xFF7DD3FC),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }

                    if (isOwnStory || isDeveloper) {
                        IconButton(
                            onClick = { onDeleteStory(activeStory.id) },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, PureWhite.copy(alpha = 0.22f), CircleShape)
                                .testTag("story_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete story",
                                tint = PureWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, PureWhite.copy(alpha = 0.22f), CircleShape)
                            .testTag("story_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close story",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Bottom Caption + Views / Quick Reply Bar matching #modal-story
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xC4000000)),
                        ),
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                if (activeStory.caption.isNotBlank()) {
                    Text(
                        text = activeStory.caption,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = PureWhite.copy(alpha = 0.95f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                    )
                }

                if (isOwnStory || isDeveloper) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.50f),
                        contentColor = PureWhite,
                        shape = RoundedCornerShape(999.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, PureWhite.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.stories_views_label, activeStory.viewCount),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else {
                    var storyLiked by remember(activeStory.id) { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.50f))
                                .border(1.dp, PureWhite.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 16.dp),
                        ) {
                            if (replyDraft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.stories_reply_hint),
                                    fontSize = 13.5.sp,
                                    color = PureWhite.copy(alpha = 0.65f),
                                )
                            }
                            BasicTextField(
                                value = replyDraft,
                                onValueChange = {
                                    replyDraft = it.take(300)
                                    isPaused = it.isNotEmpty()
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = PureWhite,
                                    fontSize = 13.5.sp,
                                ),
                                cursorBrush = SolidColor(PureWhite),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("story_reply_input"),
                            )
                        }

                        IconButton(
                            onClick = {
                                storyLiked = !storyLiked
                                if (storyLiked) {
                                    onReplyStory(activeStory.userId, activeStory.username, "❤️")
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.50f))
                                .border(1.dp, PureWhite.copy(alpha = 0.25f), CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FavoriteBorder,
                                contentDescription = "Like story",
                                tint = if (storyLiked) CrimsonAccent else PureWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = {
                                if (replyDraft.isNotBlank()) {
                                    onReplyStory(activeStory.userId, activeStory.username, replyDraft)
                                    replyDraft = ""
                                    isPaused = false
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(PureWhite)
                                .testTag("story_reply_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send story reply",
                                tint = Color.Black,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }

        val activeXRayStoryUrl = xrayStoryUrl
        if (activeXRayStoryUrl != null && steganographyManager != null) {
            StegoXRayScannerDialog(
                postKey = activeStory.id,
                coverImageUrl = activeXRayStoryUrl,
                steganographyManager = steganographyManager,
                onDismiss = { xrayStoryUrl = null },
            )
        }
    }
}
