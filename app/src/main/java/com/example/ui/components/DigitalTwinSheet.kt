package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DigitalTwinManager
import com.example.domain.TwinGroupMessageSample
import com.example.domain.TwinInferenceBackend
import com.example.domain.TwinToneStyle
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class DigitalTwinLaunchTab {
    AVATAR_QA,
    GROUP_BRIEFING,
    NEGOTIATE_BRAIN,
}

data class DigitalTwinLaunchContext(
    val initialTab: DigitalTwinLaunchTab = DigitalTwinLaunchTab.AVATAR_QA,
    val ownerUserId: String,
    val ownerHandle: String,
    val ownerBio: String = "",
    val isOwnTwin: Boolean = true,
    val targetHandle: String = ownerHandle,
    val targetBio: String = ownerBio,
    val recentCaptions: List<String> = emptyList(),
    val groupName: String? = null,
    val groupMessages: List<TwinGroupMessageSample> = emptyList(),
)

/**
 * Feature 8 of 17: On-Device Neural "Digital Twin" (Autonomous AI Proxy).
 *
 * Clear Liquid Glass sheet featuring:
 * - Interactive 3D Liquid Glass Neural Avatar Orb (touch-draggable with orbiting neural rings).
 * - 10-Second Spoken Group Briefing (offline TF-IDF + optional MediaPipe Local LLM + Android TTS).
 * - Autonomous Twin-to-Twin Hangout Schedule Negotiation.
 * - Profile 3D Avatar Q&A & zero-permission SAF `.task`/`.bin` local quantized model loader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DigitalTwinSheet(
    launchContext: DigitalTwinLaunchContext,
    twinManager: DigitalTwinManager,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val state by twinManager.state.collectAsStateWithLifecycle()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember(launchContext.initialTab) { mutableStateOf(launchContext.initialTab) }
    var questionInput by remember { mutableStateOf("") }
    var speakAvatarReplies by remember { mutableStateOf(false) }
    var friendHandleInput by remember(launchContext.targetHandle, launchContext.isOwnTwin) {
        mutableStateOf(if (!launchContext.isOwnTwin) launchContext.targetHandle else "maya")
    }
    var activityInput by remember { mutableStateOf("coffee / hangout") }
    var friendPresetIndex by remember { mutableIntStateOf(0) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            twinManager.importLocalQuantizedModel(uri)
        }
    }

    LaunchedEffect(launchContext.ownerUserId, launchContext.ownerHandle, launchContext.targetHandle) {
        twinManager.loadPersonaForUser(
            userId = launchContext.ownerUserId,
            handle = launchContext.ownerHandle,
            bio = launchContext.ownerBio,
        )
        twinManager.resetAvatarConversation()
        if (launchContext.initialTab == DigitalTwinLaunchTab.GROUP_BRIEFING && !launchContext.groupName.isNullOrBlank()) {
            twinManager.generateGroupBriefing(
                groupName = launchContext.groupName,
                messages = launchContext.groupMessages,
                autoSpeak = false,
            )
        }
    }

    DisposableEffect(twinManager) {
        onDispose {
            twinManager.stopSpeaking()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            twinManager.stopSpeaking()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF070910),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("digital_twin_sheet"),
        ) {
            // Header + On-Device Engine Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (launchContext.isOwnTwin) {
                                stringResource(R.string.twin_title)
                            } else {
                                "@${launchContext.targetHandle}'s Twin"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.twin_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM) {
                        Color(0xFF10B981).copy(alpha = 0.16f)
                    } else {
                        Color(0xFF38BDF8).copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        0.8.dp,
                        if (state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM) {
                            Color(0xFF10B981).copy(alpha = 0.45f)
                        } else {
                            Color(0xFF38BDF8).copy(alpha = 0.40f)
                        },
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = if (state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM) {
                                Color(0xFF10B981)
                            } else {
                                Color(0xFF38BDF8)
                            },
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM) {
                                "LOCAL LLM"
                            } else {
                                "OFFLINE AI"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM) {
                                Color(0xFF10B981)
                            } else {
                                Color(0xFF38BDF8)
                            },
                        )
                    }
                }
            }

            // Interactive 3D Liquid Glass Neural Avatar Orb
            ProfileGlassCard(
                cornerRadius = 28.dp,
                thickMul = 1.0f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Interactive3DNeuralAvatarOrb(
                        isThinking = state.isGenerating || state.isLoadingModel,
                        isSpeaking = state.isSpeaking,
                        isLight = isLight,
                    )
                    Text(
                        text = "@${launchContext.targetHandle} • ${state.persona.toneStyle.label}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8),
                    )
                    Text(
                        text = state.statusNote ?: stringResource(R.string.twin_orb_drag_hint),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Segmented Tabs
            ProfileGlassCard(
                cornerRadius = 999.dp,
                thickMul = 0.85f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                ) {
                    ProfileGlassPill(
                        activeBright = selectedTab == DigitalTwinLaunchTab.AVATAR_QA,
                        onClick = { selectedTab = DigitalTwinLaunchTab.AVATAR_QA },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("twin_tab_avatar"),
                    ) {
                        Text(
                            text = stringResource(R.string.twin_tab_avatar),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    ProfileGlassPill(
                        activeBright = selectedTab == DigitalTwinLaunchTab.GROUP_BRIEFING,
                        onClick = { selectedTab = DigitalTwinLaunchTab.GROUP_BRIEFING },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("twin_tab_briefing"),
                    ) {
                        Text(
                            text = stringResource(R.string.twin_tab_briefing),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    ProfileGlassPill(
                        activeBright = selectedTab == DigitalTwinLaunchTab.NEGOTIATE_BRAIN,
                        onClick = { selectedTab = DigitalTwinLaunchTab.NEGOTIATE_BRAIN },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("twin_tab_negotiate"),
                    ) {
                        Text(
                            text = stringResource(R.string.twin_tab_negotiate),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (state.errorMessage != null) {
                Surface(
                    color = Color(0xFFEF4444).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.8.dp, Color(0xFFEF4444).copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when (selectedTab) {
                DigitalTwinLaunchTab.AVATAR_QA -> {
                    // Quick visitor questions
                    val quickPrompts = listOf(
                        "When are you free to hang out?",
                        "What have you been working on lately?",
                        "Open for a collab?",
                        "Tell me about @${launchContext.targetHandle}",
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        quickPrompts.forEach { prompt ->
                            ProfileGlassPill(
                                onClick = {
                                    twinManager.askProfileAvatar(
                                        targetHandle = launchContext.targetHandle,
                                        bio = launchContext.targetBio,
                                        recentCaptions = launchContext.recentCaptions,
                                        question = prompt,
                                        speakReply = speakAvatarReplies,
                                    )
                                },
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(prompt, fontSize = 11.5.sp, maxLines = 1)
                            }
                        }
                    }

                    // Conversation bubbles
                    if (state.avatarTurns.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            state.avatarTurns.takeLast(6).forEach { turn ->
                                Row(
                                    horizontalArrangement = if (turn.isFromVisitor) Arrangement.End else Arrangement.Start,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Surface(
                                        color = if (turn.isFromVisitor) {
                                            Color(0xFF0EA5E9).copy(alpha = if (isLight) 0.16f else 0.24f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (turn.isFromVisitor) {
                                                Color(0xFF38BDF8).copy(alpha = 0.45f)
                                            } else {
                                                Color.White.copy(alpha = 0.14f)
                                            },
                                        ),
                                        modifier = Modifier.fillMaxWidth(0.88f),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(12.dp),
                                        ) {
                                            Text(
                                                text = turn.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            if (!turn.isFromVisitor) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text(
                                                        text = turn.backend.badgeLabel,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 9.sp,
                                                        color = Color(0xFF38BDF8),
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            if (state.isSpeaking) {
                                                                twinManager.stopSpeaking()
                                                            } else {
                                                                twinManager.speakText(turn.text)
                                                            }
                                                        },
                                                        modifier = Modifier.size(30.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = if (state.isSpeaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                                                            contentDescription = stringResource(R.string.twin_speak_cd),
                                                            tint = Color(0xFF38BDF8),
                                                            modifier = Modifier.size(16.dp),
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

                    // Voice reply toggle + question input
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.twin_voice_reply_toggle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Switch(
                            checked = speakAvatarReplies,
                            onCheckedChange = { speakAvatarReplies = it },
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = { Text(stringResource(R.string.twin_ask_placeholder, launchContext.targetHandle)) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("twin_avatar_question_input"),
                        )
                        IconButton(
                            onClick = {
                                val q = questionInput.trim()
                                if (q.isNotBlank()) {
                                    questionInput = ""
                                    twinManager.askProfileAvatar(
                                        targetHandle = launchContext.targetHandle,
                                        bio = launchContext.targetBio,
                                        recentCaptions = launchContext.recentCaptions,
                                        question = q,
                                        speakReply = speakAvatarReplies,
                                    )
                                }
                            },
                            enabled = !state.isGenerating && questionInput.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0EA5E9))
                                .testTag("twin_avatar_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.action_send_cd),
                                tint = Color.White,
                            )
                        }
                    }
                }

                DigitalTwinLaunchTab.GROUP_BRIEFING -> {
                    val activeGroup = launchContext.groupName ?: "Active Group Thread"
                    val briefing = state.latestBriefing

                    if (briefing != null) {
                        ProfileGlassCard(
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = briefing.headline,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF38BDF8),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "~${briefing.estimatedSpeechSeconds}s",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color(0xFF10B981),
                                    )
                                }

                                Text(
                                    text = briefing.spokenScript,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )

                                Button(
                                    onClick = {
                                        if (state.isSpeaking) {
                                            twinManager.stopSpeaking()
                                        } else {
                                            twinManager.speakText(briefing.spokenScript)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (state.isSpeaking) Color(0xFFEF4444) else Color(0xFF10B981),
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("twin_play_briefing_button"),
                                ) {
                                    Icon(
                                        imageVector = if (state.isSpeaking) Icons.Filled.Stop else Icons.Filled.RecordVoiceOver,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (state.isSpeaking) {
                                            stringResource(R.string.twin_stop_briefing_cta)
                                        } else {
                                            stringResource(R.string.twin_play_briefing_cta, briefing.estimatedSpeechSeconds)
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                if (briefing.keyBullets.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.twin_key_highlights_label),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    briefing.keyBullets.forEach { bullet ->
                                        Text(
                                            text = "• $bullet",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }

                                if (briefing.actionItems.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.twin_action_items_label),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color(0xFFF59E0B),
                                    )
                                    briefing.actionItems.forEach { item ->
                                        Text(
                                            text = "→ $item",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            twinManager.generateGroupBriefing(
                                groupName = activeGroup,
                                messages = launchContext.groupMessages,
                                autoSpeak = true,
                            )
                        },
                        enabled = !state.isGenerating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0EA5E9),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("twin_generate_briefing_button"),
                    ) {
                        if (state.isGenerating) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.twin_generate_briefing_cta),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                DigitalTwinLaunchTab.NEGOTIATE_BRAIN -> {
                    // 1. Twin-to-Twin Autonomous Hangout Negotiation
                    ProfileGlassCard(
                        cornerRadius = 22.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = stringResource(R.string.twin_negotiate_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = friendHandleInput,
                                    onValueChange = { friendHandleInput = it },
                                    label = { Text("Friend @") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = activityInput,
                                    onValueChange = { activityInput = it },
                                    label = { Text("Plan") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1.2f),
                                )
                            }

                            // Toggle your own free schedule slots
                            Text(
                                text = stringResource(R.string.twin_your_free_windows_label),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                state.persona.scheduleSlots.forEach { slot ->
                                    ProfileGlassPill(
                                        activeBright = slot.isFree,
                                        onClick = { twinManager.toggleScheduleSlotFree(slot.id) },
                                        modifier = Modifier.height(34.dp),
                                    ) {
                                        Text(
                                            text = slot.formattedWindow(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    twinManager.runHangoutNegotiation(
                                        friendHandle = friendHandleInput,
                                        activityHint = activityInput,
                                        friendOpenWindowPreset = friendPresetIndex % 3,
                                    )
                                    friendPresetIndex++
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0EA5E9),
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("twin_run_negotiate_button"),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.twin_run_negotiate_cta),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            AnimatedVisibility(
                                visible = state.latestNegotiation != null,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                state.latestNegotiation?.let { prop ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Surface(
                                            color = Color(0xFF10B981).copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(0.8.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.padding(12.dp),
                                            ) {
                                                Text(
                                                    text = "${prop.agreedSummary} • ${prop.confidencePercent}% match",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF10B981),
                                                )
                                                prop.transcript.forEach { turn ->
                                                    Text(
                                                        text = "${turn.speakerLabel}: ${turn.text}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                }
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                            cm?.setPrimaryClip(ClipData.newPlainText("Twin Proposal", prop.readyToSendMessage))
                                                            Toast.makeText(context, "Copied invite draft!", Toast.LENGTH_SHORT).show()
                                                        },
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.padding(10.dp),
                                                    ) {
                                                        Text(
                                                            text = prop.readyToSendMessage,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Filled.ContentCopy,
                                                            contentDescription = "Copy invite draft",
                                                            tint = Color(0xFF38BDF8),
                                                            modifier = Modifier.size(16.dp),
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

                    // 2. Tone Profile + Local Quantized MediaPipe Model Import
                    ProfileGlassCard(
                        cornerRadius = 22.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.twin_tone_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                TwinToneStyle.entries.forEach { style ->
                                    ProfileGlassPill(
                                        activeBright = state.persona.toneStyle == style,
                                        onClick = { twinManager.updateToneStyle(style) },
                                        modifier = Modifier.height(34.dp),
                                    ) {
                                        Text(style.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            ProfileGlassPill(
                                activeBright = state.activeBackend == TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM,
                                enabled = !state.isLoadingModel,
                                onClick = {
                                    modelPickerLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("twin_import_model_button"),
                            ) {
                                if (state.isLoadingModel) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Loading MediaPipe LLM…", fontSize = 12.5.sp)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.UploadFile,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = state.loadedModelFilename?.let { "Local LLM Loaded: $it" }
                                            ?: stringResource(R.string.twin_import_local_llm_cta),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun Interactive3DNeuralAvatarOrb(
    isThinking: Boolean,
    isSpeaking: Boolean,
    isLight: Boolean,
) {
    var yawOffset by remember { mutableFloatStateOf(0f) }
    var pitchOffset by remember { mutableFloatStateOf(0f) }

    val transition = rememberInfiniteTransition(label = "twin_3d_orb")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking || isSpeaking) 2400 else 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 450 else 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voice_pulse",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(144.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    yawOffset = (yawOffset + dragAmount.x * 0.015f).coerceIn(-1.2f, 1.2f)
                    pitchOffset = (pitchOffset + dragAmount.y * 0.015f).coerceIn(-1.2f, 1.2f)
                }
            }
            .testTag("twin_3d_avatar_orb"),
    ) {
        Canvas(modifier = Modifier.size(144.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.36f * if (isSpeaking) pulse else 1f
            val highlightCenter = Offset(
                x = center.x - radius * (0.28f - yawOffset * 0.35f),
                y = center.y - radius * (0.30f - pitchOffset * 0.35f),
            )

            // Outer ambient voice/thinking halo
            if (isSpeaking || isThinking) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF38BDF8).copy(alpha = 0.34f),
                            Color(0xFFA78BFA).copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension * 0.52f * pulse,
                    ),
                    radius = size.minDimension * 0.52f * pulse,
                    center = center,
                )
            }

            // 3D Liquid Glass Sphere Body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isLight) 0.92f else 0.45f),
                        Color(0xFF38BDF8).copy(alpha = 0.52f),
                        Color(0xFF818CF8).copy(alpha = 0.36f),
                        Color(0xFF0F172A).copy(alpha = if (isLight) 0.14f else 0.72f),
                    ),
                    center = highlightCenter,
                    radius = radius * 1.65f,
                ),
                radius = radius,
                center = center,
            )

            // Orbiting 3D Neural Latitude Filaments
            for (ring in 0 until 3) {
                val tilt = 0.36f + ring * 0.24f + pitchOffset * 0.25f
                val phase = orbitAngle + ring * 1.15f + yawOffset
                val path = Path()
                val steps = 36
                for (i in 0..steps) {
                    val theta = (i.toFloat() / steps.toFloat()) * (2.0 * PI).toFloat()
                    val x = center.x + cos(theta + phase) * radius * 1.18f
                    val y = center.y + sin(theta + phase) * radius * tilt
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF38BDF8).copy(alpha = 0.72f),
                            Color(0xFFC084FC).copy(alpha = 0.52f),
                            Color.White.copy(alpha = 0.65f),
                        ),
                    ),
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }

            // Specular Liquid Glass Rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        Color(0xFF38BDF8).copy(alpha = 0.35f),
                        Color(0xFFC084FC).copy(alpha = 0.50f),
                    ),
                ),
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
    }
}
