package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.UltrasonicBeamManager
import com.example.data.UltrasonicBeamMode
import com.example.domain.UltrasonicBand
import com.example.domain.UltrasonicBeamCodec
import com.example.domain.UltrasonicBeamPayload
import com.example.domain.UltrasonicBeamType
import com.example.domain.UltrasonicDecodeResult
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.sin

data class UltrasonicBeamLaunchContext(
    val targetId: String,
    val displayLabel: String,
    val initialType: UltrasonicBeamType = UltrasonicBeamType.PROFILE,
    val publicKeyB64: String? = null,
    val safetyFingerprint: String? = null,
)

/**
 * Liquid Glass Ultrasonic "Silent Beam" Sheet (Feature 7 of 17).
 * Encodes & decodes profile IDs, encrypted chat keys, secret room invites, or
 * instant silent drops across 18–20 kHz near-ultrasonic sound waves with zero
 * QR codes, Bluetooth pairing, or internet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UltrasonicBeamSheet(
    launchContext: UltrasonicBeamLaunchContext,
    beamManager: UltrasonicBeamManager,
    onPayloadAccepted: (UltrasonicBeamPayload) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val state by beamManager.state.collectAsStateWithLifecycle()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Beam (Transmit), 1 = Listen (Receive)
    var beamType by remember(launchContext.initialType) { mutableStateOf(launchContext.initialType) }
    var silentNoteText by remember { mutableStateOf("") }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            beamManager.startListening()
        }
    }

    DisposableEffect(beamManager) {
        onDispose {
            beamManager.stopAll()
        }
    }

    val activePayload = remember(launchContext, beamType, silentNoteText) {
        when (beamType) {
            UltrasonicBeamType.SILENT_DROP -> UltrasonicBeamPayload(
                type = UltrasonicBeamType.SILENT_DROP,
                targetId = launchContext.displayLabel.take(24),
                label = launchContext.displayLabel.take(20),
                keyHint = silentNoteText.trim().ifBlank { "Monogram Silent Drop" }.take(32),
            )
            UltrasonicBeamType.ROOM_INVITE -> UltrasonicBeamPayload(
                type = UltrasonicBeamType.ROOM_INVITE,
                targetId = launchContext.targetId,
                label = launchContext.displayLabel.take(24),
                keyHint = "",
            )
            UltrasonicBeamType.CHAT_KEY -> UltrasonicBeamPayload(
                type = UltrasonicBeamType.CHAT_KEY,
                targetId = launchContext.targetId,
                label = launchContext.displayLabel.take(24),
                keyHint = launchContext.safetyFingerprint?.take(24)
                    ?: launchContext.publicKeyB64?.take(24)
                    ?: "",
            )
            UltrasonicBeamType.PROFILE -> UltrasonicBeamPayload(
                type = UltrasonicBeamType.PROFILE,
                targetId = launchContext.targetId,
                label = launchContext.displayLabel.take(24),
                keyHint = launchContext.safetyFingerprint?.take(16).orEmpty(),
            )
        }
    }

    val estimatedSeconds = remember(activePayload) {
        runCatching { UltrasonicBeamCodec.estimateTransmissionSeconds(activePayload) }.getOrDefault(2.1f)
    }

    ModalBottomSheet(
        onDismissRequest = {
            beamManager.stopAll()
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
                .testTag("ultrasonic_beam_sheet"),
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
                            imageVector = Icons.Filled.Waves,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.ultrasonic_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.ultrasonic_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Frequency band switcher pill (18-20 kHz Silent vs 16-18 kHz Compat)
                ProfileGlassPill(
                    activeBright = state.band == UltrasonicBand.ULTRASONIC_18_20KHZ,
                    onClick = {
                        val nextBand = if (state.band == UltrasonicBand.ULTRASONIC_18_20KHZ) {
                            UltrasonicBand.COMPAT_16_18KHZ
                        } else {
                            UltrasonicBand.ULTRASONIC_18_20KHZ
                        }
                        beamManager.stopAll()
                        beamManager.setBand(nextBand)
                    },
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("ultrasonic_band_toggle"),
                ) {
                    Text(
                        text = if (state.band == UltrasonicBand.ULTRASONIC_18_20KHZ) {
                            "18–20 kHz"
                        } else {
                            "16–18 kHz"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Segmented Tabs: Beam | Listen
            ProfileGlassCard(
                cornerRadius = 999.dp,
                thickMul = 0.85f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                ) {
                    ProfileGlassPill(
                        activeBright = selectedTab == 0,
                        onClick = {
                            if (selectedTab != 0) {
                                beamManager.stopAll()
                                selectedTab = 0
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("ultrasonic_tab_beam"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ultrasonic_tab_beam),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    ProfileGlassPill(
                        activeBright = selectedTab == 1,
                        onClick = {
                            if (selectedTab != 1) {
                                beamManager.stopAll()
                                selectedTab = 1
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("ultrasonic_tab_listen"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Hearing,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ultrasonic_tab_listen),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Liquid Glass Acoustic Ripple Orb + Live 18–20 kHz Spectrum
            ProfileGlassCard(
                cornerRadius = 28.dp,
                thickMul = 1.0f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                ) {
                    UltrasonicLiquidRippleOrb(
                        mode = state.mode,
                        carrierEnergy = state.carrierEnergy,
                        isLight = isLight,
                    )

                    // Live Goertzel Frequency Spectrum Strip
                    UltrasonicSpectrumStrip(
                        levels = state.spectrumLevels,
                        mode = state.mode,
                        band = state.band,
                        isLight = isLight,
                    )

                    Text(
                        text = state.statusMessage ?: when (selectedTab) {
                            0 -> stringResource(
                                R.string.ultrasonic_ready_beam_hint,
                                state.band.rangeLabel,
                                "%.1f".format(estimatedSeconds),
                            )
                            else -> stringResource(R.string.ultrasonic_ready_listen_hint, state.band.rangeLabel)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (state.mode == UltrasonicBeamMode.RECEIVED) {
                            Color(0xFF10B981)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp),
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            if (selectedTab == 0) {
                // Transmit Payload Type Selector
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val options = buildList {
                        if (launchContext.initialType == UltrasonicBeamType.ROOM_INVITE) {
                            add(UltrasonicBeamType.ROOM_INVITE to stringResource(R.string.ultrasonic_type_room))
                        } else {
                            add(UltrasonicBeamType.PROFILE to stringResource(R.string.ultrasonic_type_profile))
                            add(UltrasonicBeamType.CHAT_KEY to stringResource(R.string.ultrasonic_type_chat_key))
                        }
                        add(UltrasonicBeamType.SILENT_DROP to stringResource(R.string.ultrasonic_type_drop))
                    }
                    options.forEach { (type, label) ->
                        ProfileGlassPill(
                            activeBright = beamType == type,
                            onClick = {
                                if (state.mode == UltrasonicBeamMode.TRANSMITTING) {
                                    beamManager.stopAll()
                                }
                                beamType = type
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("ultrasonic_type_${type.name.lowercase()}"),
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (beamType == UltrasonicBeamType.SILENT_DROP) {
                    OutlinedTextField(
                        value = silentNoteText,
                        onValueChange = { if (it.length <= 32) silentNoteText = it },
                        label = { Text(stringResource(R.string.ultrasonic_drop_input_label)) },
                        placeholder = { Text(stringResource(R.string.ultrasonic_drop_input_placeholder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ultrasonic_drop_input"),
                    )
                }

                // Primary Transmit Button
                val isBeaming = state.mode == UltrasonicBeamMode.TRANSMITTING
                Button(
                    onClick = {
                        if (isBeaming) {
                            beamManager.stopAll()
                        } else {
                            beamManager.startBeaming(activePayload)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isBeaming) Color(0xFFEF4444) else Color(0xFF0EA5E9),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("ultrasonic_beam_action_button"),
                ) {
                    Icon(
                        imageVector = if (isBeaming) Icons.Filled.Stop else Icons.Filled.Waves,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isBeaming) {
                            stringResource(R.string.ultrasonic_stop_beam_cta)
                        } else {
                            stringResource(R.string.ultrasonic_start_beam_cta)
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                    )
                }
            } else {
                // Decoded Payload Card (Liquid Glass Lock Reveal)
                AnimatedVisibility(
                    visible = state.lastDecoded != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    state.lastDecoded?.let { decoded ->
                        UltrasonicDecodedCard(
                            result = decoded,
                            isLight = isLight,
                            onConnect = {
                                if (decoded.payload.type == UltrasonicBeamType.SILENT_DROP) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Silent Drop", decoded.payload.keyHint))
                                    Toast.makeText(context, "Silent Drop copied to clipboard", Toast.LENGTH_SHORT).show()
                                }
                                beamManager.stopAll()
                                onPayloadAccepted(decoded.payload)
                            },
                            onScanAgain = {
                                beamManager.clearDecoded()
                                if (hasMicPermission) {
                                    beamManager.startListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        )
                    }
                }

                // Listen Action Button
                val isListening = state.mode == UltrasonicBeamMode.LISTENING
                Button(
                    onClick = {
                        if (isListening) {
                            beamManager.stopAll()
                        } else if (!hasMicPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            beamManager.startListening()
                        }
                    },
                    enabled = state.hasMicrophoneHardware,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) Color(0xFFEF4444) else Color(0xFF10B981),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("ultrasonic_listen_action_button"),
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            !state.hasMicrophoneHardware -> stringResource(R.string.ultrasonic_no_mic_hardware)
                            isListening -> stringResource(R.string.ultrasonic_stop_listen_cta)
                            !hasMicPermission -> stringResource(R.string.ultrasonic_grant_mic_cta)
                            else -> stringResource(R.string.ultrasonic_start_listen_cta)
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                    )
                }

                Text(
                    text = if (state.isUnprocessedMicSupported) {
                        stringResource(R.string.ultrasonic_mic_unprocessed_badge)
                    } else {
                        stringResource(R.string.ultrasonic_mic_standard_badge)
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun UltrasonicLiquidRippleOrb(
    mode: UltrasonicBeamMode,
    carrierEnergy: Float,
    isLight: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "ultrasonic_ripple")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple_phase",
    )

    val primaryAccent = when (mode) {
        UltrasonicBeamMode.TRANSMITTING -> Color(0xFF38BDF8)
        UltrasonicBeamMode.LISTENING -> Color(0xFF34D399)
        UltrasonicBeamMode.RECEIVED -> Color(0xFF10B981)
        UltrasonicBeamMode.IDLE -> if (isLight) Color(0xFF0284C7) else Color(0xFF7DD3FC)
    }
    val secondaryAccent = when (mode) {
        UltrasonicBeamMode.TRANSMITTING -> Color(0xFFA78BFA)
        UltrasonicBeamMode.LISTENING -> Color(0xFF38BDF8)
        UltrasonicBeamMode.RECEIVED -> Color(0xFF6EE7B7)
        UltrasonicBeamMode.IDLE -> Color(0xFF818CF8)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(164.dp)
            .testTag("ultrasonic_ripple_orb"),
    ) {
        Canvas(modifier = Modifier.size(164.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            val active = mode == UltrasonicBeamMode.TRANSMITTING || mode == UltrasonicBeamMode.LISTENING
            val energyBoost = 0.65f + (carrierEnergy.coerceIn(0f, 1f) * 0.55f)

            // Concentric refractive liquid-glass ripples
            val ringCount = 4
            for (i in 0 until ringCount) {
                val rawT = (phase + i.toFloat() / ringCount.toFloat()) % 1f
                // Outward wave for Beam, inward sonar pull for Listen
                val t = if (mode == UltrasonicBeamMode.LISTENING) 1f - rawT else rawT
                val radius = maxRadius * (0.30f + t * 0.68f)
                val alpha = if (active) {
                    (sin(t * PI).toFloat() * 0.58f * energyBoost).coerceIn(0.05f, 0.78f)
                } else if (mode == UltrasonicBeamMode.RECEIVED) {
                    0.35f * (1f - i * 0.18f)
                } else {
                    0.12f * (1f - i * 0.2f)
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primaryAccent.copy(alpha = alpha),
                            secondaryAccent.copy(alpha = alpha * 0.85f),
                            Color.White.copy(alpha = alpha * 0.65f),
                            primaryAccent.copy(alpha = alpha),
                        ),
                        center = center,
                    ),
                    radius = radius,
                    center = center,
                    style = Stroke(width = (1.6f + (1f - t) * 2.2f).dp.toPx()),
                )
            }

            // Inner glowing clear glass orb core
            val coreRadius = maxRadius * (0.34f + if (active) carrierEnergy * 0.06f else 0f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isLight) 0.85f else 0.34f),
                        primaryAccent.copy(alpha = if (active) 0.55f else 0.28f),
                        secondaryAccent.copy(alpha = 0.14f),
                    ),
                    center = Offset(center.x - coreRadius * 0.25f, center.y - coreRadius * 0.25f),
                    radius = coreRadius * 1.35f,
                ),
                radius = coreRadius,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = if (isLight) 0.65f else 0.38f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(primaryAccent.copy(alpha = 0.18f)),
        ) {
            Icon(
                imageVector = when (mode) {
                    UltrasonicBeamMode.TRANSMITTING -> Icons.Filled.Waves
                    UltrasonicBeamMode.LISTENING -> Icons.Filled.Hearing
                    UltrasonicBeamMode.RECEIVED -> Icons.Filled.CheckCircle
                    UltrasonicBeamMode.IDLE -> Icons.Filled.GraphicEq
                },
                contentDescription = null,
                tint = primaryAccent,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun UltrasonicSpectrumStrip(
    levels: List<Float>,
    mode: UltrasonicBeamMode,
    band: UltrasonicBand,
    isLight: Boolean,
) {
    val activeColor = when (mode) {
        UltrasonicBeamMode.TRANSMITTING -> Color(0xFF38BDF8)
        UltrasonicBeamMode.LISTENING -> Color(0xFF34D399)
        UltrasonicBeamMode.RECEIVED -> Color(0xFF10B981)
        UltrasonicBeamMode.IDLE -> if (isLight) Color(0xFF64748B) else Color(0xFF94A3B8)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag("ultrasonic_spectrum_strip"),
        ) {
            val count = levels.size.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3.dp.toPx())
            for (i in 0 until count) {
                val h = (size.height * levels[i].coerceIn(0.06f, 1f)).coerceAtLeast(3.dp.toPx())
                val x = i * (barWidth + gap)
                val y = (size.height - h) / 2f
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.35f + levels[i] * 0.65f),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val startKhz = "%.1f kHz".format(band.syncStartHz / 1000.0)
            val midKhz = "%.1f kHz".format((band.syncStartHz + band.syncLockHz) / 2000.0)
            val endKhz = "%.1f kHz".format(band.syncLockHz / 1000.0)
            Text(startKhz, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(midKhz, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(endKhz, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun UltrasonicDecodedCard(
    result: UltrasonicDecodeResult,
    isLight: Boolean,
    onConnect: () -> Unit,
    onScanAgain: () -> Unit,
) {
    val payload = result.payload
    Surface(
        color = Color(0xFF10B981).copy(alpha = if (isLight) 0.12f else 0.15f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ultrasonic_decoded_card"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = when (payload.type) {
                            UltrasonicBeamType.PROFILE -> stringResource(R.string.ultrasonic_received_profile)
                            UltrasonicBeamType.CHAT_KEY -> stringResource(R.string.ultrasonic_received_chat_key)
                            UltrasonicBeamType.ROOM_INVITE -> stringResource(R.string.ultrasonic_received_room)
                            UltrasonicBeamType.SILENT_DROP -> stringResource(R.string.ultrasonic_received_drop)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLight) Color(0xFF047857) else Color(0xFF6EE7B7),
                    )
                }
                Text(
                    text = "${result.frameByteCount}B • ${"%.1f".format(result.snrDb)} dB",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = when (payload.type) {
                    UltrasonicBeamType.ROOM_INVITE -> payload.label
                    UltrasonicBeamType.SILENT_DROP -> payload.keyHint.ifBlank { payload.label }
                    else -> "@${payload.label.ifBlank { payload.targetId.take(10) }}"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            if (payload.type == UltrasonicBeamType.CHAT_KEY && payload.keyHint.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "E2EE Key • ${payload.keyHint}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onConnect,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ultrasonic_accept_payload_button"),
                ) {
                    if (payload.type == UltrasonicBeamType.SILENT_DROP) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = when (payload.type) {
                            UltrasonicBeamType.PROFILE -> stringResource(R.string.ultrasonic_open_profile_cta)
                            UltrasonicBeamType.CHAT_KEY -> stringResource(R.string.ultrasonic_open_chat_cta)
                            UltrasonicBeamType.ROOM_INVITE -> stringResource(R.string.ultrasonic_join_room_cta)
                            UltrasonicBeamType.SILENT_DROP -> stringResource(R.string.ultrasonic_copy_drop_cta)
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(onClick = onScanAgain) {
                    Text(stringResource(R.string.ultrasonic_listen_again_cta))
                }
            }
        }
    }
}
