package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LiveCallCaptionLine
import com.example.domain.VoiceLanguage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite

/**
 * Floating 3D Clear Liquid Glass HUD displaying Real-Time Multilingual Call Captions.
 * Lets callers pick their preferred subtitle language (English, Kannada, Hindi, Tamil, Telugu, etc.)
 * with instant ML Kit translation of both local and peer spoken audio.
 */
@Composable
fun CallCaptionsHud(
    visible: Boolean,
    lines: List<LiveCallCaptionLine>,
    spokenLanguage: VoiceLanguage,
    targetSubtitleLanguage: VoiceLanguage?,
    isMuted: Boolean,
    errorText: String?,
    onSelectSpokenLanguage: (VoiceLanguage) -> Unit,
    onSelectTargetSubtitleLanguage: (VoiceLanguage?) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        ProfileGlassCard(
            cornerRadius = 22.dp,
            thickMul = 1.05f,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("call_captions_hud"),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                // Header row: LIVE CAPTIONS badge + Spoken input language selector
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isMuted) Color(0xFFF59E0B) else Color(0xFF10B981)),
                        )
                        Icon(
                            imageVector = Icons.Filled.ClosedCaption,
                            contentDescription = null,
                            tint = Color(0xFF7DD3FC),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.call_captions_title),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                    }

                    // 1-Tap Spoken Speech Input Language Cycle Pill
                    val nextSpoken = rememberNextLanguage(spokenLanguage, VoiceLanguage.QuickVoicePills)
                    Surface(
                        onClick = { onSelectSpokenLanguage(nextSpoken) },
                        shape = RoundedCornerShape(999.dp),
                        color = PureWhite.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.24f)),
                        modifier = Modifier.testTag("call_captions_spoken_lang_pill"),
                    ) {
                        Text(
                            text = "Mic: ${spokenLanguage.shortCode}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }

                // Target Translation Language Strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = null,
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(13.dp),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        contentPadding = PaddingValues(end = 4.dp),
                    ) {
                        item(key = "orig") {
                            CaptionLangChip(
                                label = stringResource(R.string.voice_original_label),
                                selected = targetSubtitleLanguage == null,
                                onClick = { onSelectTargetSubtitleLanguage(null) },
                            )
                        }
                        items(VoiceLanguage.entries, key = { it.code }) { lang ->
                            CaptionLangChip(
                                label = "${lang.shortCode} • ${lang.nativeLabel}",
                                selected = targetSubtitleLanguage == lang,
                                onClick = { onSelectTargetSubtitleLanguage(lang) },
                            )
                        }
                    }
                }

                // Rolling Live Subtitles Area
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        fontSize = 12.sp,
                        color = PureWhite.copy(alpha = 0.72f),
                    )
                } else if (lines.isEmpty()) {
                    Text(
                        text = if (isMuted) {
                            stringResource(R.string.call_captions_muted)
                        } else {
                            stringResource(R.string.call_captions_listening)
                        },
                        fontSize = 12.sp,
                        color = PureWhite.copy(alpha = 0.70f),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lines.takeLast(3).forEach { line ->
                            val shownPrimary = line.translatedText?.takeIf { it.isNotBlank() }
                                ?: line.originalText
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PureWhite.copy(alpha = if (line.isMine) 0.10f else 0.15f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        append("@${line.speakerUsername}")
                                        append(" • ")
                                        append(line.sourceLangCode.uppercase())
                                        if (!line.translatedText.isNullOrBlank() &&
                                            line.targetLangCode != line.sourceLangCode
                                        ) {
                                            append(" → ")
                                            append(line.targetLangCode.uppercase())
                                        }
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (line.isMine) Color(0xFF7DD3FC) else Color(0xFF34D399),
                                )
                                Text(
                                    text = shownPrimary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PureWhite,
                                )
                                if (!line.translatedText.isNullOrBlank() &&
                                    line.translatedText != line.originalText
                                ) {
                                    Text(
                                        text = line.originalText,
                                        fontSize = 11.sp,
                                        color = PureWhite.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
private fun CaptionLangChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Color(0xFF38BDF8).copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.08f),
        border = BorderStroke(
            width = 1.dp,
            brush = if (selected) {
                Brush.linearGradient(
                    listOf(Color(0xFF38BDF8), Color(0xFFC084FC)),
                )
            } else {
                Brush.linearGradient(
                    listOf(PureWhite.copy(alpha = 0.22f), PureWhite.copy(alpha = 0.12f)),
                )
            },
        ),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = PureWhite,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun rememberNextLanguage(
    current: VoiceLanguage,
    cycle: List<VoiceLanguage>,
): VoiceLanguage {
    val idx = cycle.indexOf(current)
    return if (idx < 0 || idx + 1 >= cycle.size) cycle.first() else cycle[idx + 1]
}
