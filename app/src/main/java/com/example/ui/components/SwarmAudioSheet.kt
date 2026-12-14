package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SwarmAudioManager
import com.example.domain.SwarmBeatFrame
import com.example.domain.SwarmLightMode
import com.example.domain.SwarmPeerNode
import com.example.domain.SwarmRole
import com.example.domain.SwarmSpeakerChannel
import com.example.domain.SwarmTrackPreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class SwarmAudioLaunchContext(
    val groupId: String,
    val groupName: String,
    val localHandle: String,
)

/**
 * Feature 9 of 17: Multi-Phone "Swarm Audio" & Synced Lightshows.
 *
 * Clear Liquid Glass sheet + optional Full-Screen AMOLED Lightshow Stage synced
 * across 3–10 nearby phones via Nearby Connections & millisecond NTP clock lock.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwarmAudioSheet(
    launchContext: SwarmAudioLaunchContext,
    swarmManager: SwarmAudioManager,
    onDismiss: () -> Unit,
) {
    val state by swarmManager.state.collectAsStateWithLifecycle()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showFullScreenLightshow by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<String?>(null) }

    val nearbyPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results.values.all { it }
        if (granted) {
            when (pendingAction) {
                "host" -> swarmManager.startHostSwarm()
                "join" -> swarmManager.joinNearbySwarm()
            }
        }
        pendingAction = null
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            swarmManager.importCustomAudioTrack(uri, uri.lastPathSegment)
        }
    }

    LaunchedEffect(launchContext.groupName, launchContext.localHandle) {
        swarmManager.configureRoom(launchContext.groupName, launchContext.localHandle)
    }

    DisposableEffect(swarmManager) {
        onDispose {
            swarmManager.leaveSwarm()
        }
    }

    val accentColor = Color(state.selectedPreset.accentHex)

    ModalBottomSheet(
        onDismissRequest = {
            swarmManager.leaveSwarm()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF04050A),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("swarm_audio_sheet"),
        ) {
            // Header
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
                            imageVector = Icons.Filled.SpeakerGroup,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.swarm_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.swarm_subtitle, launchContext.groupName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Linked phones + clock telemetry pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = if (state.role == SwarmRole.PEER && state.averageRttMs > 0L) {
                            "${state.totalLinkedPhones}/10 • ±${state.averageRttMs}ms"
                        } else {
                            "${state.totalLinkedPhones}/10 PHONES"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Live AMOLED Beat-Synced Liquid Glass Stage + Spatial Room Map
            ProfileGlassCard(
                cornerRadius = 26.dp,
                thickMul = 1.0f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .background(Color(0xFF03040A)),
                ) {
                    SwarmSpatialStageCanvas(
                        beatFrame = state.beatFrame,
                        accentColor = accentColor,
                        localHandle = state.localHandle,
                        localChannel = state.localChannel,
                        peers = state.peers,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Top-left channel badge
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "${state.localChannel.shortCode} • ${state.localChannel.displayName}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    // Top-right Fullscreen AMOLED Strobe Stage button
                    IconButton(
                        onClick = { showFullScreenLightshow = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .testTag("swarm_fullscreen_lightshow_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = stringResource(R.string.swarm_fullscreen_cd),
                            tint = Color.White.copy(alpha = 0.90f),
                        )
                    }

                    // Bottom beat telemetry
                    Text(
                        text = state.statusMessage ?: if (state.beatFrame.isPlaying) {
                            "SYNCED • ${state.selectedPreset.bpm} BPM • BEAT ${state.beatFrame.barBeat + 1}/4"
                        } else {
                            stringResource(R.string.swarm_stage_idle_hint)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.80f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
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

            // Host Swarm / Join Nearby Swarm buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProfileGlassPill(
                    activeBright = state.role == SwarmRole.HOST,
                    onClick = {
                        if (swarmManager.hasAllPermissions()) {
                            swarmManager.startHostSwarm()
                        } else {
                            pendingAction = "host"
                            nearbyPermissionsLauncher.launch(swarmManager.requiredRuntimePermissions())
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("swarm_host_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.WifiTethering,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.swarm_host_cta),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                ProfileGlassPill(
                    activeBright = state.role == SwarmRole.PEER,
                    onClick = {
                        if (swarmManager.hasAllPermissions()) {
                            swarmManager.joinNearbySwarm()
                        } else {
                            pendingAction = "join"
                            nearbyPermissionsLauncher.launch(swarmManager.requiredRuntimePermissions())
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("swarm_join_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.swarm_join_cta),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Spatial Speaker Channel Position Picker (1–10 channels)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.swarm_channel_label),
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
                    SwarmSpeakerChannel.entries.forEach { ch ->
                        ProfileGlassPill(
                            activeBright = state.localChannel == ch,
                            onClick = { swarmManager.selectLocalChannel(ch) },
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = "${ch.shortCode} · ${ch.displayName}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Track Presets + Pick Custom Audio File
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.swarm_track_label),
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
                    SwarmTrackPreset.entries.forEach { preset ->
                        ProfileGlassPill(
                            activeBright = state.selectedPreset == preset && state.customTrackName == null,
                            onClick = { swarmManager.selectPreset(preset) },
                            modifier = Modifier.height(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = Color(preset.accentHex),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${preset.title} (${preset.bpm})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    ProfileGlassPill(
                        activeBright = state.customTrackName != null,
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("swarm_pick_audio_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AudioFile,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = state.customTrackName?.take(16) ?: stringResource(R.string.swarm_pick_audio_cta),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Lightshow Pattern + Camera LED Beat Pulse Toggle
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SwarmLightMode.entries.forEach { mode ->
                    ProfileGlassPill(
                        activeBright = state.lightMode == mode,
                        onClick = { swarmManager.setLightMode(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            ProfileGlassCard(
                cornerRadius = 18.dp,
                thickMul = 0.85f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FlashOn,
                            contentDescription = null,
                            tint = if (state.ledFlashEnabled && state.hasFlashHardware) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.swarm_led_toggle_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (state.hasFlashHardware) {
                                    stringResource(R.string.swarm_led_toggle_sub)
                                } else {
                                    stringResource(R.string.swarm_led_unavailable)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = state.ledFlashEnabled && state.hasFlashHardware,
                        enabled = state.hasFlashHardware,
                        onCheckedChange = swarmManager::setLedFlashEnabled,
                        modifier = Modifier.testTag("swarm_led_switch"),
                    )
                }
            }

            // Primary Synchronized Start / Stop Swarm Playback CTA
            val isPlaying = state.beatFrame.isPlaying
            Button(
                onClick = {
                    if (isPlaying) {
                        swarmManager.stopPlayback()
                    } else {
                        swarmManager.startSynchronizedPlayback()
                    }
                },
                enabled = state.role != SwarmRole.PEER,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPlaying) Color(0xFFEF4444) else accentColor,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("swarm_play_sync_button"),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        state.role == SwarmRole.PEER -> stringResource(R.string.swarm_waiting_host_play)
                        isPlaying -> stringResource(R.string.swarm_stop_sync_cta)
                        else -> stringResource(R.string.swarm_start_sync_cta)
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }

    if (showFullScreenLightshow) {
        Dialog(
            onDismissRequest = { showFullScreenLightshow = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { showFullScreenLightshow = false }
                    .testTag("swarm_fullscreen_stage"),
            ) {
                SwarmSpatialStageCanvas(
                    beatFrame = state.beatFrame,
                    accentColor = accentColor,
                    localHandle = state.localHandle,
                    localChannel = state.localChannel,
                    peers = state.peers,
                    fullScreenPulse = true,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = { showFullScreenLightshow = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 36.dp, end = 16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = Color.White,
                    )
                }
                Text(
                    text = "${state.localChannel.displayName.uppercase()} • ${state.selectedPreset.bpm} BPM • TAP ANYWHERE TO EXIT",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun SwarmSpatialStageCanvas(
    beatFrame: SwarmBeatFrame,
    accentColor: Color,
    localHandle: String,
    localChannel: SwarmSpeakerChannel,
    peers: List<SwarmPeerNode>,
    fullScreenPulse: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val secondaryColor = Color(0xFFC084FC)
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension * if (fullScreenPulse) 0.65f else 0.46f
        val energy = if (beatFrame.isPlaying) beatFrame.waveIntensity else 0.14f

        // Synchronized AMOLED Liquid-Glass Beat Flash Backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = energy * if (fullScreenPulse) 0.72f else 0.42f),
                    secondaryColor.copy(alpha = energy * if (fullScreenPulse) 0.36f else 0.18f),
                    Color.Black,
                ),
                center = center,
                radius = maxR * (1.25f + energy * 0.65f),
            ),
        )

        // Concentric refractive liquid-glass wave rings driven by synchronized beatPhase
        for (i in 0 until 4) {
            val t = ((beatFrame.beatPhase + i * 0.25f) % 1f)
            val r = maxR * (0.20f + t * 0.95f)
            val alpha = ((1f - t) * energy * 0.85f).coerceIn(0.06f, 0.88f)
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        accentColor.copy(alpha = alpha),
                        Color.White.copy(alpha = alpha * 0.75f),
                        secondaryColor.copy(alpha = alpha * 0.85f),
                        accentColor.copy(alpha = alpha),
                    ),
                    center = center,
                ),
                radius = r,
                center = center,
                style = Stroke(width = (1.5f + energy * 2.5f).dp.toPx()),
            )
        }

        // Spatial Room Speaker Nodes (Local phone + linked peers)
        val allNodes = buildList {
            add(SwarmPeerNode("self", localHandle, localChannel, isLocalSelf = true))
            addAll(peers)
        }
        allNodes.forEach { node ->
            val nx = center.x + node.channel.stageX * (size.width * 0.36f)
            val ny = center.y + node.channel.stageY * (size.height * 0.34f)
            val nodePos = Offset(nx, ny)
            val nodeR = (if (node.isLocalSelf) 12.dp else 9.dp).toPx() * (1f + energy * 0.22f)
            val nodeColor = if (node.isLocalSelf) Color.White else accentColor

            // Connection beam to stage center
            drawLine(
                color = nodeColor.copy(alpha = 0.28f + energy * 0.30f),
                start = center,
                end = nodePos,
                strokeWidth = 1.2.dp.toPx(),
            )
            // Node glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(nodeColor.copy(alpha = 0.85f), Color.Transparent),
                    center = nodePos,
                    radius = nodeR * 2.1f,
                ),
                radius = nodeR * 2.1f,
                center = nodePos,
            )
            drawCircle(
                color = nodeColor,
                radius = nodeR * 0.55f,
                center = nodePos,
            )
        }

        // Center clock core orb
        val coreR = (10.dp.toPx() * (1f + energy * 0.35f))
        val phaseAngle = beatFrame.beatPhase * (2.0 * PI).toFloat()
        val specOffset = Offset(center.x + cos(phaseAngle) * 3f, center.y + sin(phaseAngle) * 3f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, accentColor, Color.Transparent),
                center = specOffset,
                radius = coreR * 1.6f,
            ),
            radius = coreR,
            center = center,
        )
    }
}
