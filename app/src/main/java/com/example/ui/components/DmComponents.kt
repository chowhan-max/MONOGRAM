package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.domain.AutoDmMessageCodec
import com.example.domain.HapticPulseCodec
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.DmMessage
import com.example.domain.DmMessageType
import com.example.domain.TimeFormatters
import com.example.domain.UserNote
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite

val QuickReactionEmojis = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

@Composable
fun NotesTraySection(
    currentUserId: String,
    currentUsername: String,
    currentAvatarUrl: String?,
    notes: List<UserNote>,
    onEditOwnNote: (existingBody: String) -> Unit,
    onNoteClick: (UserNote) -> Unit,
    modifier: Modifier = Modifier,
) {
    val myNote = remember(notes, currentUserId) {
        notes.firstOrNull { it.userId == currentUserId }
    }
    val friendNotes = remember(notes, currentUserId) {
        notes.filterNot { it.userId == currentUserId }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_notes_tray"),
    ) {
        item(key = "my_note") {
            NoteTrayItem(
                username = currentUsername.ifBlank { "you" },
                label = stringResource(R.string.notes_your_note),
                avatarUrl = currentAvatarUrl,
                noteText = myNote?.body,
                isOwnEmpty = myNote == null,
                onClick = { onEditOwnNote(myNote?.body.orEmpty()) },
                modifier = Modifier.testTag("notes_your_note_item"),
            )
        }
        items(friendNotes, key = { it.userId }) { note ->
            NoteTrayItem(
                username = note.username,
                label = "@${note.username}",
                avatarUrl = note.avatarUrl,
                noteText = note.body,
                isOwnEmpty = false,
                onClick = { onNoteClick(note) },
                modifier = Modifier.testTag("notes_user_${note.username}"),
            )
        }
    }
}

@Composable
private fun NoteTrayItem(
    username: String,
    label: String,
    avatarUrl: String?,
    noteText: String?,
    isOwnEmpty: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .width(84.dp)
                .height(86.dp),
        ) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                MonogramAvatar(
                    username = username,
                    avatarUrl = avatarUrl,
                    size = 58.dp,
                )
                if (isOwnEmpty) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onBackground),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.background,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            ProfileGlassCard(
                cornerRadius = 999.dp,
                thickMul = 0.85f,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(min = 58.dp, max = 84.dp),
            ) {
                Text(
                    text = noteText?.takeIf { it.isNotBlank() } ?: stringResource(R.string.notes_leave_placeholder),
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    color = if (noteText.isNullOrBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onBackground
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteComposerSheet(
    initialNote: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(initialNote) { mutableStateOf(initialNote) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.notes_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.notes_sheet_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(60) },
                placeholder = { Text(stringResource(R.string.notes_leave_placeholder)) },
                singleLine = true,
                supportingText = {
                    Text("${draft.length}/60")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_composer_input"),
            )
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (initialNote.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onSave("") },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("note_clear_button"),
                    ) {
                        Text(stringResource(R.string.notes_clear_button))
                    }
                }
                Button(
                    onClick = { onSave(draft) },
                    enabled = draft.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("note_share_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(stringResource(R.string.notes_share_button))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ChatDateDivider(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        ProfileGlassCard(
            cornerRadius = 999.dp,
            thickMul = 0.85f,
            modifier = Modifier
                .widthIn(min = 64.dp, max = 220.dp)
                .testTag("dm_date_divider_$label"),
        ) {
            Text(
                text = label.uppercase(),
                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * Native Jetpack Compose recreation of the Uiverse (pradip_1434) glowing rotating orb loader
 * paired with wave-animated "T y p i n g" letters inside a 3D Clear Liquid Glass bubble.
 */
@Composable
fun TypingOrbLoader(
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "typingOrbLoader")
    val orbAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbRotation",
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "letterWavePhase",
    )

    val cyanGlow = Color(0xFF38BDF8)
    val violetGlow = Color(0xFF818CF8)
    val specularHighlight = Color(0xFFE0F2FE)
    val letters = remember { listOf('T', 'y', 'p', 'i', 'n', 'g') }
    val extendedColors = LocalMonogramColors.current

    Row(
        horizontalArrangement = Arrangement.Start,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("dm_typing_loader"),
    ) {
        ProfileGlassCard(
            cornerRadius = 20.dp,
            thickMul = 0.95f,
            modifier = Modifier.widthIn(max = 180.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Canvas(
                    modifier = Modifier.size(26.dp),
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 3.dp.toPx()

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cyanGlow.copy(alpha = 0.28f),
                                violetGlow.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = size.minDimension / 2f,
                        ),
                        radius = size.minDimension / 2f,
                        center = center,
                    )

                    drawCircle(
                        color = extendedColors.glassSpecularMid.copy(alpha = 0.24f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.2.dp.toPx()),
                    )

                    rotate(degrees = orbAngle, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                0.0f to Color.Transparent,
                                0.35f to violetGlow.copy(alpha = 0.65f),
                                0.72f to cyanGlow,
                                0.94f to specularHighlight,
                                1.0f to Color.Transparent,
                                center = center,
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    drawCircle(
                        color = if (extendedColors.isDarkTheme) Color(0xCC090D16) else Color(0xB8FFFFFF),
                        radius = radius - 3.dp.toPx(),
                        center = center,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    val baseLetterColor = MaterialTheme.colorScheme.onBackground
                    letters.forEachIndexed { index, ch ->
                        val phaseOffset = index * 0.62f
                        val wave = kotlin.math.sin((wavePhase - phaseOffset).toDouble()).toFloat()
                        val normalized = (wave + 1f) * 0.5f
                        val yShiftDp = (-3.2f * normalized + 1.0f).dp
                        val letterAlpha = 0.48f + 0.52f * normalized
                        val letterColor = lerp(
                            baseLetterColor.copy(alpha = letterAlpha),
                            cyanGlow,
                            normalized * 0.55f,
                        )
                        Text(
                            text = ch.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = letterColor,
                            modifier = Modifier.offset(y = yShiftDp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatMessageBubble(
    message: DmMessage,
    isMine: Boolean,
    voicePlayer: VoiceNotePlayerController,
    onOpenSharedPost: (String) -> Unit,
    onOpenPhotoPreview: (String) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    showReadLabel: Boolean = false,
) {
    val extendedColors = LocalMonogramColors.current
    val hapticPulseManager = LocalHapticPulseManager.current
    val uriHandler = LocalUriHandler.current
    val decodedPulse = remember(message.body, message.messageType) {
        if (message.messageType == DmMessageType.TEXT) HapticPulseCodec.decode(message.body) else null
    }
    val decodedAutoDm = remember(message.body, message.messageType) {
        if (message.messageType == DmMessageType.POST || message.messageType == DmMessageType.TEXT) {
            AutoDmMessageCodec.decode(message.body)
        } else {
            null
        }
    }
    val isLight = !extendedColors.isDarkTheme
    val isImageOnly = message.messageType == DmMessageType.IMAGE && message.body.isBlank()

    val bubbleContentColor = when {
        isMine && isLight -> Color.White
        isMine && !isLight -> Color(0xFF09080F)
        else -> MaterialTheme.colorScheme.onBackground
    }
    val bubbleShape = if (isImageOnly || !message.sharedPostId.isNullOrBlank()) {
        RoundedCornerShape(22.dp)
    } else {
        RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (isMine) 20.dp else 6.dp,
            bottomEnd = if (isMine) 6.dp else 20.dp,
        )
    }

    val bubbleInnerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(
                horizontal = if (isImageOnly) 6.dp else 14.dp,
                vertical = if (isImageOnly) 6.dp else 10.dp,
            ),
        ) {
            if (!message.replyPreview.isNullOrBlank()) {
                Surface(
                    color = bubbleContentColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        if (!message.replySenderUsername.isNullOrBlank()) {
                            Text(
                                text = "@${message.replySenderUsername}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleContentColor.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = AutoDmMessageCodec.formatInboxPreview(
                                HapticPulseCodec.formatPreviewOrOriginal(message.replyPreview),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = bubbleContentColor.copy(alpha = 0.78f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            when (message.messageType) {
                DmMessageType.IMAGE -> {
                    if (!message.mediaUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = message.mediaUrl,
                            contentDescription = stringResource(R.string.dm_photo_label),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    if (message.body.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = message.body,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = bubbleContentColor,
                        )
                    }
                }

                DmMessageType.AUDIO -> {
                    if (!message.mediaUrl.isNullOrBlank()) {
                        VoiceNoteBubble(
                            messageId = message.id,
                            audioUrl = message.mediaUrl,
                            durationMs = message.audioDurationMs,
                            isMine = isMine,
                            controller = voicePlayer,
                            contentColor = bubbleContentColor,
                            embeddedTranscriptBody = message.body,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.dm_voice_note_label),
                            fontSize = 13.5.sp,
                            color = bubbleContentColor,
                        )
                    }
                }

                DmMessageType.POST, DmMessageType.TEXT -> {
                    if (!message.sharedPostId.isNullOrBlank()) {
                        Surface(
                            color = bubbleContentColor.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, bubbleContentColor.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Photo,
                                        contentDescription = null,
                                        tint = bubbleContentColor,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.messages_shared_post),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = bubbleContentColor,
                                        )
                                        Text(
                                            text = stringResource(R.string.dm_shared_post_tap_open),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = bubbleContentColor.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = bubbleContentColor.copy(alpha = 0.85f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    if (decodedPulse != null) {
                        HapticPulseMessageCard(
                            pulse = decodedPulse,
                            contentColor = bubbleContentColor,
                            onFeelPulse = {
                                hapticPulseManager?.playPulse(
                                    preset = decodedPulse.preset,
                                    intensity = decodedPulse.intensity,
                                )
                            },
                        )
                    } else if (decodedAutoDm != null) {
                        Column(
                            modifier = Modifier.testTag("dm_auto_dm_card_${message.id}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = bubbleContentColor.copy(alpha = 0.8f),
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (decodedAutoDm.creatorUsername.isNotBlank()) {
                                        "AUTO DM • @${decodedAutoDm.creatorUsername}"
                                    } else {
                                        "AUTO DM"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = bubbleContentColor.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (decodedAutoDm.message.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = decodedAutoDm.message,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = bubbleContentColor,
                                )
                            }
                            if (decodedAutoDm.ctaUrl.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                MonogramGlassPill(
                                    activeBright = true,
                                    onClick = {
                                        runCatching { uriHandler.openUri(decodedAutoDm.ctaUrl) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    modifier = Modifier.testTag("dm_auto_dm_cta_${message.id}"),
                                ) {
                                    Text(
                                        text = decodedAutoDm.ctaLabel.ifBlank {
                                            stringResource(R.string.auto_dm_cta_label_hint)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    } else if (message.body.isNotBlank()) {
                        Text(
                            text = message.body,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = bubbleContentColor,
                        )
                    }
                }
            }
        }
    }

    val bubbleModifier = Modifier
        .widthIn(max = 290.dp)
        .clip(bubbleShape)
        .combinedClickable(
            onClick = {
                when {
                    decodedPulse != null ->
                        hapticPulseManager?.playPulse(
                            preset = decodedPulse.preset,
                            intensity = decodedPulse.intensity,
                        )
                    message.messageType == DmMessageType.IMAGE && !message.mediaUrl.isNullOrBlank() ->
                        onOpenPhotoPreview(message.mediaUrl)
                    !message.sharedPostId.isNullOrBlank() ->
                        onOpenSharedPost(message.sharedPostId)
                }
            },
            onLongClick = onLongPress,
        )

    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = modifier
            .fillMaxWidth()
            .testTag("dm_bubble_${message.id}"),
    ) {
        Box {
            if (isMine) {
                Box(
                    modifier = bubbleModifier.background(
                        brush = Brush.linearGradient(
                            colors = if (isLight) {
                                listOf(Color(0xFF161822), Color(0xFF090A0F))
                            } else {
                                listOf(Color(0xFFFFFFFF), Color(0xFFEEF0F8))
                            },
                            start = Offset.Zero,
                            end = Offset(220f, 220f),
                        ),
                    ),
                ) {
                    bubbleInnerContent()
                }
            } else {
                ProfileGlassCard(
                    cornerRadius = 20.dp,
                    thickMul = 0.95f,
                    modifier = bubbleModifier,
                ) {
                    bubbleInnerContent()
                }
            }

            if (!message.reaction.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, extendedColors.hairline),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(if (isMine) Alignment.BottomStart else Alignment.BottomEnd)
                        .offset(y = 12.dp)
                        .testTag("dm_reaction_pill_${message.id}"),
                ) {
                    Text(
                        text = message.reaction,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(if (!message.reaction.isNullOrBlank()) 14.dp else 4.dp))
        val formattedTime = TimeFormatters.formatClockTime(message.createdAt)
            .ifBlank { TimeFormatters.formatRelativeTime(message.createdAt) }
        val readAccent = Color(0xFF38BDF8)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = formattedTime,
                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isMine) {
                Icon(
                    imageVector = if (message.isRead) Icons.Filled.DoneAll else Icons.Filled.Done,
                    contentDescription = stringResource(
                        if (message.isRead) R.string.dm_status_seen else R.string.dm_status_sent,
                    ),
                    tint = if (message.isRead) readAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(13.dp)
                        .testTag("dm_read_indicator_${message.id}"),
                )
                if (showReadLabel) {
                    Text(
                        text = stringResource(
                            if (message.isRead) R.string.dm_status_seen else R.string.dm_status_sent,
                        ),
                        fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = if (message.isRead) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (message.isRead) readAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: DmMessage,
    isMine: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onUnsend: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                QuickReactionEmojis.forEach { emoji ->
                    val selected = message.reaction == emoji
                    Surface(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                onReact(emoji)
                                onDismiss()
                            }
                            .testTag("dm_react_$emoji"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = extendedColors.hairline)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable {
                        onReply()
                        onDismiss()
                    }
                    .testTag("dm_action_reply"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = null,
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.dm_reply),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (isMine) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable {
                            onUnsend()
                            onDismiss()
                        }
                        .testTag("dm_action_unsend"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = extendedColors.likeCrimson,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = stringResource(R.string.dm_unsend),
                        style = MaterialTheme.typography.titleMedium,
                        color = extendedColors.likeCrimson,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun FullScreenPhotoPreviewDialog(
    imageUrl: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas),
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = stringResource(R.string.dm_photo_label),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ObsidianCanvas.copy(alpha = 0.65f))
                    .testTag("dm_photo_preview_close"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_back_cd),
                    tint = PureWhite,
                )
            }
        }
    }
}
