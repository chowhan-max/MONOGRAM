package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.data.TranscriptionOutcome
import com.example.data.VoiceSpeechTranslationEngine
import com.example.domain.VoiceLanguage
import com.example.domain.VoiceNoteSummarizer
import com.example.domain.VoiceNoteTranscript
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

val LocalVoiceSpeechEngine = compositionLocalOf<VoiceSpeechTranslationEngine?> { null }

@Stable
class VoiceNotePlayerController(private val player: ExoPlayer) {
    var activeMessageId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var currentPositionMs by mutableStateOf(0L)
        private set

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                isPlaying = false
                progress = 0f
                currentPositionMs = 0L
                activeMessageId = null
                player.seekTo(0L)
                player.pause()
            }
        }
    }

    init {
        player.addListener(listener)
    }

    fun toggle(messageId: String, audioUrl: String) {
        if (activeMessageId == messageId) {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        } else {
            activeMessageId = messageId
            progress = 0f
            currentPositionMs = 0L
            player.setMediaItem(MediaItem.fromUri(audioUrl))
            player.prepare()
            player.playWhenReady = true
        }
    }

    fun syncProgress() {
        if (activeMessageId == null) return
        val dur = player.duration
        val pos = player.currentPosition.coerceAtLeast(0L)
        currentPositionMs = pos
        if (dur > 0L) {
            progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun release() {
        player.removeListener(listener)
        player.release()
    }
}

@Composable
fun rememberVoiceNotePlayerController(): VoiceNotePlayerController {
    val context = LocalContext.current
    val controller = remember {
        VoiceNotePlayerController(ExoPlayer.Builder(context.applicationContext).build())
    }

    LaunchedEffect(controller.isPlaying, controller.activeMessageId) {
        while (controller.isPlaying && controller.activeMessageId != null) {
            controller.syncProgress()
            delay(80L)
        }
    }

    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    return controller
}

@Composable
fun VoiceNoteBubble(
    messageId: String,
    audioUrl: String,
    durationMs: Long,
    isMine: Boolean,
    controller: VoiceNotePlayerController,
    contentColor: Color,
    modifier: Modifier = Modifier,
    embeddedTranscriptBody: String? = null,
) {
    val speechEngine = LocalVoiceSpeechEngine.current
    val coroutineScope = rememberCoroutineScope()

    val isActive = controller.activeMessageId == messageId
    val isPlaying = isActive && controller.isPlaying
    val playProgress = if (isActive) controller.progress else 0f

    var transcript by remember(messageId, embeddedTranscriptBody) {
        val fromEmbedded = VoiceNoteSummarizer.extractTranscript(embeddedTranscriptBody)?.let { (txt, lang) ->
            speechEngine?.seedTranscript(messageId, txt, lang, durationMs)
                ?: VoiceNoteTranscript(
                    messageId = messageId,
                    originalText = txt,
                    detectedLanguageCode = lang ?: VoiceNoteSummarizer.detectScriptLanguageCode(txt),
                    summary = VoiceNoteSummarizer.summarize(txt, durationMs),
                )
        }
        mutableStateOf(fromEmbedded ?: speechEngine?.getCachedTranscript(messageId))
    }

    val isLongVoiceNote = durationMs >= 15_000L || (transcript?.summary?.isLongVoiceNote == true)
    var showTranscriptPanel by remember(messageId) { mutableStateOf(false) }
    var showSummaryPanel by remember(messageId) { mutableStateOf(false) }
    var isTranscribing by remember(messageId) { mutableStateOf(false) }
    var translatingTarget by remember(messageId) { mutableStateOf<VoiceLanguage?>(null) }
    var selectedTargetLang by remember(messageId) { mutableStateOf<VoiceLanguage?>(null) }
    var statusError by remember(messageId) { mutableStateOf<String?>(null) }

    fun ensureTranscribed(openSummaryAfter: Boolean = false) {
        val current = transcript
        if (current != null) {
            showTranscriptPanel = true
            if (openSummaryAfter) showSummaryPanel = true
            return
        }
        if (speechEngine == null) {
            showTranscriptPanel = true
            statusError = "Voice transcription unavailable right now."
            return
        }
        if (isTranscribing) return
        showTranscriptPanel = true
        statusError = null
        isTranscribing = true
        coroutineScope.launch {
            when (
                val outcome = speechEngine.transcribeAudioSource(
                    messageId = messageId,
                    audioUrlOrPath = audioUrl,
                    durationMs = durationMs,
                    embeddedTranscriptBody = embeddedTranscriptBody,
                )
            ) {
                is TranscriptionOutcome.Success -> {
                    transcript = outcome.transcript
                    if (openSummaryAfter) showSummaryPanel = true
                }
                is TranscriptionOutcome.Unavailable -> {
                    statusError = outcome.reason
                }
            }
            isTranscribing = false
        }
    }

    fun selectTranslationLanguage(lang: VoiceLanguage?) {
        selectedTargetLang = lang
        statusError = null
        if (lang == null) return
        val current = transcript
        if (current == null) {
            ensureTranscribed(openSummaryAfter = false)
            return
        }
        if (lang.code == current.detectedLanguageCode ||
            current.translationsByLang.containsKey(lang.code)
        ) {
            return
        }
        val engine = speechEngine ?: return
        translatingTarget = lang
        coroutineScope.launch {
            engine.translateVoiceNote(current, lang)
                .onSuccess { updated ->
                    transcript = updated
                }
                .onFailure { err ->
                    statusError = err.message ?: "Translation failed."
                }
            translatingTarget = null
        }
    }

    val bars = remember(messageId) {
        val seed = abs(messageId.hashCode())
        List(18) { idx ->
            val v = ((seed + idx * 31) % 10) / 10f
            0.28f + v * 0.72f
        }
    }

    Column(
        modifier = modifier.testTag("dm_voice_note_$messageId"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 2.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { controller.toggle(messageId, audioUrl) }
                    .testTag("dm_voice_play_$messageId"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.16f)),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.dm_pause_voice_cd)
                        } else {
                            stringResource(R.string.dm_play_voice_cd)
                        },
                        tint = contentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.width(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                modifier = Modifier.height(26.dp),
            ) {
                bars.forEachIndexed { index, amplitude ->
                    val barFraction = (index + 1).toFloat() / bars.size.toFloat()
                    val isFilled = isActive && barFraction <= playProgress
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((8f + amplitude * 18f).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (isFilled || (isActive && index == 0)) {
                                    contentColor
                                } else {
                                    contentColor.copy(alpha = if (isMine) 0.42f else 0.34f)
                                },
                            ),
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            val shownMs = if (isActive && controller.currentPositionMs > 0L) {
                controller.currentPositionMs
            } else {
                durationMs
            }
            Text(
                text = formatAudioDuration(shownMs),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
            )
        }

        // Compact Clear Liquid Glass Action Chips: CC Transcript • Translate • AI Summary
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
        ) {
            VoiceGlassMiniChip(
                label = if (showTranscriptPanel) {
                    stringResource(R.string.voice_hide_transcript_cta)
                } else {
                    stringResource(R.string.voice_transcript_cta)
                },
                icon = Icons.Filled.ClosedCaption,
                active = showTranscriptPanel,
                contentColor = contentColor,
                onClick = {
                    if (showTranscriptPanel) {
                        showTranscriptPanel = false
                    } else {
                        ensureTranscribed(openSummaryAfter = false)
                    }
                },
                modifier = Modifier.testTag("voice_transcript_toggle_$messageId"),
            )

            VoiceGlassMiniChip(
                label = selectedTargetLang?.shortCode ?: stringResource(R.string.voice_translate_cta),
                icon = Icons.Filled.Translate,
                active = selectedTargetLang != null,
                contentColor = contentColor,
                onClick = {
                    if (!showTranscriptPanel) {
                        ensureTranscribed(openSummaryAfter = false)
                    } else if (selectedTargetLang == null) {
                        // Quick-cycle default 1-tap English -> Kannada -> Hindi if already expanded
                        val next = if (transcript?.detectedLanguageCode == "en") {
                            VoiceLanguage.KANNADA
                        } else {
                            VoiceLanguage.ENGLISH
                        }
                        selectTranslationLanguage(next)
                    } else {
                        selectTranslationLanguage(null)
                    }
                },
                modifier = Modifier.testTag("voice_translate_quick_$messageId"),
            )

            if (isLongVoiceNote || transcript != null) {
                VoiceGlassMiniChip(
                    label = stringResource(R.string.voice_summary_cta),
                    icon = Icons.Filled.AutoAwesome,
                    active = showSummaryPanel,
                    contentColor = contentColor,
                    onClick = {
                        if (showSummaryPanel) {
                            showSummaryPanel = false
                        } else {
                            ensureTranscribed(openSummaryAfter = true)
                        }
                    },
                    modifier = Modifier.testTag("voice_summary_toggle_$messageId"),
                )
            }
        }

        AnimatedVisibility(
            visible = showTranscriptPanel,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                color = contentColor.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.18f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp),
                ) {
                    if (isTranscribing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = contentColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.voice_transcribing),
                                fontSize = 11.5.sp,
                                color = contentColor.copy(alpha = 0.85f),
                            )
                        }
                    }

                    val tx = transcript
                    if (tx != null) {
                        // 1-Tap Multilingual Language Strip (Original + Kannada, Hindi, Tamil, English, etc.)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            contentPadding = PaddingValues(end = 4.dp),
                        ) {
                            item(key = "orig") {
                                val srcLabel = VoiceLanguage.fromCode(tx.detectedLanguageCode)?.shortCode
                                    ?: tx.detectedLanguageCode.uppercase()
                                VoiceLangChoicePill(
                                    label = "${stringResource(R.string.voice_original_label)} ($srcLabel)",
                                    selected = selectedTargetLang == null,
                                    isLoading = false,
                                    contentColor = contentColor,
                                    onClick = { selectTranslationLanguage(null) },
                                )
                            }
                            items(VoiceLanguage.entries, key = { it.code }) { lang ->
                                VoiceLangChoicePill(
                                    label = "${lang.shortCode} • ${lang.nativeLabel}",
                                    selected = selectedTargetLang == lang,
                                    isLoading = translatingTarget == lang,
                                    contentColor = contentColor,
                                    onClick = { selectTranslationLanguage(lang) },
                                )
                            }
                        }

                        if (translatingTarget != null) {
                            Text(
                                text = stringResource(
                                    R.string.voice_translating,
                                    translatingTarget?.nativeLabel.orEmpty(),
                                ),
                                fontSize = 11.sp,
                                color = contentColor.copy(alpha = 0.72f),
                            )
                        }

                        // Transcript Body
                        val displayedText = tx.displayTextFor(selectedTargetLang)
                        Text(
                            text = displayedText,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = contentColor.copy(alpha = 0.94f),
                        )

                        // AI Voice Summary Panel (for long voice notes or requested on tap)
                        val displayedSummary = tx.displaySummaryFor(selectedTargetLang)
                        if (showSummaryPanel && displayedSummary != null && displayedSummary.tldr.isNotBlank()) {
                            Surface(
                                color = contentColor.copy(alpha = 0.11f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF7DD3FC).copy(alpha = 0.55f),
                                            Color(0xFFC084FC).copy(alpha = 0.45f),
                                        ),
                                    ),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(9.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color(0xFF7DD3FC),
                                                modifier = Modifier.size(12.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.voice_summary_badge),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = contentColor,
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.voice_saved_read_time, displayedSummary.wordCount),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            color = contentColor.copy(alpha = 0.7f),
                                        )
                                    }

                                    Text(
                                        text = displayedSummary.tldr,
                                        fontSize = 12.sp,
                                        lineHeight = 16.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = contentColor,
                                    )

                                    if (displayedSummary.keyPoints.isNotEmpty()) {
                                        Spacer(Modifier.height(2.dp))
                                        displayedSummary.keyPoints.forEach { pt ->
                                            Text(
                                                text = "• $pt",
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                color = contentColor.copy(alpha = 0.84f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!statusError.isNullOrBlank()) {
                        Text(
                            text = statusError!!,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = contentColor.copy(alpha = 0.76f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceGlassMiniChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (active) contentColor.copy(alpha = 0.22f) else contentColor.copy(alpha = 0.09f),
        border = BorderStroke(
            width = 0.8.dp,
            color = contentColor.copy(alpha = if (active) 0.45f else 0.18f),
        ),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.9f),
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = contentColor.copy(alpha = 0.92f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VoiceLangChoicePill(
    label: String,
    selected: Boolean,
    isLoading: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) contentColor.copy(alpha = 0.24f) else Color.Transparent,
        border = BorderStroke(
            width = 0.9.dp,
            color = contentColor.copy(alpha = if (selected) 0.55f else 0.22f),
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    strokeWidth = 1.5.dp,
                    color = contentColor,
                    modifier = Modifier.size(10.dp),
                )
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

fun formatAudioDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
