package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.HapticPulseManager
import com.example.domain.HapticPulseCodec
import com.example.domain.HapticPulseMessage
import com.example.domain.HapticPulsePreset
import com.example.domain.OrbEmotionState
import com.example.domain.VoicePitchFrame
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

val LocalHapticPulseManager = staticCompositionLocalOf<HapticPulseManager?> { null }

/**
 * Living 60fps 3D Plasma / Pure Clear Liquid Glass Energy Orb.
 * Morphs color, harmonic plasma turbulence, and volumetric glow in real time
 * from [voiceFrame] and press-and-hold tactile charging.
 */
@Composable
fun EmotionReactive3DEnergyOrb(
    emotion: OrbEmotionState,
    voiceFrame: VoicePitchFrame,
    shockwaveEpoch: Long,
    onChargeTick: (Float) -> Unit,
    onReleasePulse: (intensity: Float, holdMs: Long) -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 196.dp,
    interactive: Boolean = true,
) {
    val isDark = LocalMonogramColors.current.isDarkTheme
    var phase by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var holdStartMs by remember { mutableLongStateOf(0L) }
    var chargeProgress by remember { mutableFloatStateOf(0f) }

    val primaryColor by animateColorAsState(
        targetValue = Color(emotion.primaryHex),
        animationSpec = tween(durationMillis = 360),
        label = "orb_primary_color",
    )
    val secondaryColor by animateColorAsState(
        targetValue = Color(emotion.secondaryHex),
        animationSpec = tween(durationMillis = 360),
        label = "orb_secondary_color",
    )
    val glowColor by animateColorAsState(
        targetValue = Color(emotion.glowHex),
        animationSpec = tween(durationMillis = 360),
        label = "orb_glow_color",
    )

    val shockwaveProgress = remember { Animatable(1f) }
    LaunchedEffect(shockwaveEpoch) {
        if (shockwaveEpoch > 0L) {
            shockwaveProgress.snapTo(0f)
            shockwaveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            )
        }
    }

    // Smooth 60fps organic plasma phase advance driven by energy & hold charge.
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = 1.15f + voiceFrame.rmsLevel * 3.4f + voiceFrame.turbulence * 2.2f + chargeProgress * 4.2f
                    phase = (phase + dt * speed) % (PI.toFloat() * 200f)
                }
                lastNanos = now
            }
        }
    }

    // Progressive charge buildup + tactile tick loop while pressing and holding.
    LaunchedEffect(isHolding) {
        if (!isHolding) {
            chargeProgress = 0f
            return@LaunchedEffect
        }
        holdStartMs = System.currentTimeMillis()
        var lastTickMs = 0L
        while (isHolding) {
            val elapsed = (System.currentTimeMillis() - holdStartMs).coerceAtLeast(0L)
            val progress = (elapsed / 1_350f).coerceIn(0.08f, 1f)
            chargeProgress = progress
            val tickInterval = (135L - (progress * 70L).toLong()).coerceAtLeast(62L)
            if (elapsed - lastTickMs >= tickInterval) {
                lastTickMs = elapsed
                onChargeTick(progress)
            }
            delay(20L)
        }
    }

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    val startedAt = System.currentTimeMillis()
                    isHolding = true
                    val released = tryAwaitRelease()
                    val heldMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(180L)
                    val finalIntensity = (0.45f + (heldMs / 1_350f) * 0.55f).coerceIn(0.45f, 1.0f)
                    isHolding = false
                    chargeProgress = 0f
                    if (released || heldMs >= 260L) {
                        onReleasePulse(finalIntensity, heldMs)
                    }
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize)
            .then(gestureModifier)
            .testTag("emotion_3d_energy_orb"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val cx = size.width / 2f
            val cy = size.height / 2f
            val center = Offset(cx, cy)

            val voiceEnergy = voiceFrame.rmsLevel.coerceIn(0f, 1f)
            val turb = (voiceFrame.turbulence + chargeProgress * 0.85f).coerceIn(0.08f, 1.4f)
            val pitchRatio = if (voiceFrame.pitchHz > 0f) {
                ((voiceFrame.pitchHz - 75f) / 425f).coerceIn(0f, 1f)
            } else {
                0.35f
            }

            val baseRadius = minDim * (0.29f + voiceEnergy * 0.055f + chargeProgress * 0.065f)

            // 1. Expanding tactile shockwave rings on release / incoming pulse
            val waveP = shockwaveProgress.value
            if (waveP < 0.99f) {
                val ringAlpha = (1f - waveP).coerceIn(0f, 1f)
                val ringRadius1 = baseRadius * (1.0f + waveP * 1.15f)
                drawCircle(
                    color = glowColor.copy(alpha = ringAlpha * 0.65f),
                    radius = ringRadius1,
                    center = center,
                    style = Stroke(width = (5.5f * (1f - waveP * 0.6f)).dp.toPx()),
                )
                val ringRadius2 = baseRadius * (0.85f + waveP * 0.82f)
                drawCircle(
                    color = primaryColor.copy(alpha = ringAlpha * 0.45f),
                    radius = ringRadius2,
                    center = center,
                    style = Stroke(width = (2.5f * (1f - waveP * 0.5f)).dp.toPx()),
                )
            }

            // 2. Volumetric outer aura bloom
            val haloRadius = baseRadius * (1.58f + voiceEnergy * 0.25f + chargeProgress * 0.22f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (isDark) 0.42f else 0.30f),
                        primaryColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = center,
            )

            // 3. Charge progress halo arc when holding
            if (chargeProgress > 0.02f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primaryColor, glowColor, secondaryColor, primaryColor),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * chargeProgress,
                    useCenter = false,
                    topLeft = Offset(cx - baseRadius * 1.24f, cy - baseRadius * 1.24f),
                    size = androidx.compose.ui.geometry.Size(baseRadius * 2.48f, baseRadius * 2.48f),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // 4. Organic morphing 3D plasma core path (harmonic displacement from voice pitch & turbulence)
            val steps = 72
            val harmonicA = 3f + (pitchRatio * 3f).roundToInt().toFloat()
            val harmonicB = harmonicA + 2f
            val dispAmp = baseRadius * (0.045f + turb * 0.095f)
            val plasmaPath = Path()
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
                val wobble = sin(theta * harmonicA + phase * 1.6f) * 0.62f +
                    cos(theta * harmonicB - phase * 2.1f) * 0.38f
                val r = baseRadius + wobble * dispAmp
                val px = cx + cos(theta) * r
                val py = cy + sin(theta) * r
                if (i == 0) plasmaPath.moveTo(px, py) else plasmaPath.lineTo(px, py)
            }
            plasmaPath.close()

            val coreOffset = Offset(
                cx + cos(phase * 0.8f) * baseRadius * 0.22f,
                cy + sin(phase * 0.9f) * baseRadius * 0.22f,
            )
            drawPath(
                path = plasmaPath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        glowColor.copy(alpha = 0.88f),
                        primaryColor.copy(alpha = 0.84f),
                        secondaryColor.copy(alpha = 0.72f),
                    ),
                    center = coreOffset,
                    radius = baseRadius * 1.35f,
                ),
            )

            // 5. Swirling inner plasma energy filaments
            for (ribbon in 0 until 3) {
                val ribbonPath = Path()
                val phaseOffset = ribbon * 2.094f
                val ribbonRadius = baseRadius * (0.58f + ribbon * 0.11f)
                for (i in 0..48) {
                    val theta = (i.toFloat() / 48f) * (2f * PI.toFloat())
                    val rMod = ribbonRadius * (0.78f + 0.22f * sin(theta * 3f + phase * 2.2f + phaseOffset))
                    val px = cx + cos(theta + phase * 0.4f * (ribbon + 1)) * rMod
                    val py = cy + sin(theta * 1.0f - phase * 0.3f) * rMod * (0.65f + 0.25f * cos(phase + phaseOffset))
                    if (i == 0) ribbonPath.moveTo(px, py) else ribbonPath.lineTo(px, py)
                }
                drawPath(
                    path = ribbonPath,
                    color = Color.White.copy(alpha = 0.26f + voiceEnergy * 0.24f),
                    style = Stroke(width = (1.6f + voiceEnergy * 1.4f).dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // 6. Pure 3D Clear Liquid Glass outer shell + caustic Fresnel rim + top specular dome
            val glassRadius = baseRadius * 1.04f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDark) 0.28f else 0.42f),
                        glowColor.copy(alpha = 0.52f),
                    ),
                    center = center,
                    radius = glassRadius,
                ),
                radius = glassRadius,
                center = center,
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.72f else 0.90f),
                        glowColor.copy(alpha = 0.42f),
                        secondaryColor.copy(alpha = 0.55f),
                    ),
                    start = Offset(cx - glassRadius, cy - glassRadius),
                    end = Offset(cx + glassRadius, cy + glassRadius),
                ),
                radius = glassRadius,
                center = center,
                style = Stroke(width = 1.8.dp.toPx()),
            )

            // Crisp 3D liquid glass top-left specular highlight
            val specCenter = Offset(cx - glassRadius * 0.34f, cy - glassRadius * 0.36f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = specCenter,
                    radius = glassRadius * 0.42f,
                ),
                radius = glassRadius * 0.42f,
                center = specCenter,
            )
        }

        if (isHolding) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "${(chargeProgress * 100f).roundToInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Interactive Clear Liquid Glass Bottom Sheet launched from Direct Messages.
 * Lets users tune a tactile preset, toggle real-time voice-reactive pitch morphing,
 * and press-and-hold the living 3D orb to send a physical haptic shockwave to their friend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HapticPulseOrbSheet(
    partnerUsername: String,
    manager: HapticPulseManager,
    onSendPulseMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val telemetry by manager.telemetry.collectAsStateWithLifecycle()
    val isDark = LocalMonogramColors.current.isDarkTheme

    var selectedPreset by remember { mutableStateOf(HapticPulsePreset.HEARTBEAT) }
    var noteDraft by remember { mutableStateOf("") }
    var peakPitchSeen by remember { mutableStateOf(0) }
    var followVoiceEmotion by remember { mutableStateOf(true) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            manager.startVoiceReactive()
        }
    }

    LaunchedEffect(telemetry.voiceFrame.pitchHz) {
        val p = telemetry.voiceFrame.pitchHz.roundToInt()
        if (p > peakPitchSeen) peakPitchSeen = p
    }

    DisposableEffect(manager) {
        onDispose {
            manager.stopVoiceReactive()
        }
    }

    val activeEmotion = if (telemetry.isVoiceListening && followVoiceEmotion && telemetry.voiceFrame.isVoiceDetected) {
        telemetry.voiceFrame.emotion
    } else {
        selectedPreset.emotion
    }

    fun dispatchPulse(intensity: Float, holdMs: Long) {
        val effectivePreset = if (telemetry.isVoiceListening && followVoiceEmotion && telemetry.voiceFrame.isVoiceDetected) {
            HapticPulsePreset.forEmotion(telemetry.voiceFrame.emotion)
        } else {
            selectedPreset
        }
        manager.playPulse(effectivePreset, intensity = intensity)
        val payload = HapticPulseMessage(
            preset = effectivePreset,
            intensity = intensity,
            peakPitchHz = peakPitchSeen,
            holdDurationMs = holdMs,
            note = noteDraft.trim(),
        )
        onSendPulseMessage(HapticPulseCodec.encode(payload))
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = {
            manager.stopVoiceReactive()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = if (isDark) Color(0xFF0A0B10) else Color(0xFFF7F8FC),
        dragHandle = null,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("haptic_pulse_orb_sheet"),
        ) {
            // Header row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.haptic_orb_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            color = Color(activeEmotion.primaryHex).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = when {
                                    telemetry.supportsRichComposition -> "3D HAPTICS"
                                    telemetry.hasVibrator -> "WAVEFORM"
                                    else -> "VISUAL ORB"
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(activeEmotion.primaryHex),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.haptic_orb_subtitle, partnerUsername),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        manager.stopVoiceReactive()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("haptic_orb_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.haptic_orb_close_cd),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Interactive 3D Emotion-Reactive Energy Orb stage
            ProfileGlassCard(
                cornerRadius = 28.dp,
                thickMul = 1.05f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            color = Color(activeEmotion.primaryHex).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(activeEmotion.primaryHex)),
                                )
                                Text(
                                    text = activeEmotion.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }

                        // Voice-Reactive Mic toggle pill
                        ProfileGlassPill(
                            onClick = {
                                if (telemetry.isVoiceListening) {
                                    manager.stopVoiceReactive()
                                } else if (manager.hasRecordAudioPermission()) {
                                    manager.startVoiceReactive()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            activeBright = telemetry.isVoiceListening,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("haptic_orb_voice_toggle"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (telemetry.isVoiceListening) Icons.Filled.Mic else Icons.Filled.MicOff,
                                    contentDescription = stringResource(R.string.haptic_orb_voice_reactive_cd),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (telemetry.isVoiceListening) {
                                        val hz = telemetry.voiceFrame.pitchHz.roundToInt()
                                        if (hz > 0) "${hz} Hz" else stringResource(R.string.haptic_orb_voice_live)
                                    } else {
                                        stringResource(R.string.haptic_orb_voice_off)
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    EmotionReactive3DEnergyOrb(
                        emotion = activeEmotion,
                        voiceFrame = telemetry.voiceFrame,
                        shockwaveEpoch = telemetry.shockwaveEpoch,
                        onChargeTick = { p -> manager.playChargeTick(p) },
                        onReleasePulse = { intensity, holdMs -> dispatchPulse(intensity, holdMs) },
                        orbSize = 204.dp,
                    )

                    Text(
                        text = stringResource(R.string.haptic_orb_hold_instruction),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = telemetry.micStatusMessage ?: activeEmotion.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tactile Waveform Preset Selector
            Text(
                text = stringResource(R.string.haptic_orb_presets_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                HapticPulsePreset.entries.forEach { preset ->
                    val isSelected = selectedPreset == preset
                    val accent = Color(preset.emotion.primaryHex)
                    ProfileGlassPill(
                        onClick = {
                            selectedPreset = preset
                            followVoiceEmotion = false
                            manager.playPulse(preset, intensity = 0.62f)
                        },
                        activeBright = isSelected,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("haptic_preset_${preset.wireId}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = presetIcon(preset),
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.onBackground else accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Optional vibe note + instant send CTA
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProfileGlassCard(
                    cornerRadius = 999.dp,
                    thickMul = 0.85f,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                    ) {
                        if (noteDraft.isEmpty()) {
                            Text(
                                text = stringResource(R.string.haptic_orb_note_hint),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it.take(64) },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("haptic_orb_note_input"),
                        )
                    }
                }

                ProfileGlassPill(
                    onClick = { dispatchPulse(intensity = 0.88f, holdMs = 750L) },
                    activeBright = true,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("haptic_orb_send_now_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.haptic_orb_send_cta),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Rendered inside DM chat bubbles whenever a message is an encoded Haptic Pulse.
 * Tapping replays the exact `VibrationEffect.Composition` pattern in the user's hand.
 */
@Composable
fun HapticPulseMessageCard(
    pulse: HapticPulseMessage,
    contentColor: Color,
    onFeelPulse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var localShockEpoch by remember { mutableLongStateOf(0L) }
    val accent = Color(pulse.preset.emotion.primaryHex)
    val pct = (pulse.intensity * 100f).roundToInt()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                localShockEpoch += 1L
                onFeelPulse()
            }
            .padding(vertical = 2.dp)
            .testTag("dm_haptic_pulse_card_${pulse.preset.wireId}"),
    ) {
        EmotionReactive3DEnergyOrb(
            emotion = pulse.preset.emotion,
            voiceFrame = VoicePitchFrame(
                rmsLevel = (pulse.intensity * 0.55f).coerceIn(0.2f, 0.7f),
                pitchHz = pulse.peakPitchHz.toFloat(),
                turbulence = (pulse.intensity * 0.45f).coerceIn(0.15f, 0.65f),
                emotion = pulse.preset.emotion,
                isVoiceDetected = true,
            ),
            shockwaveEpoch = localShockEpoch,
            onChargeTick = {},
            onReleasePulse = { _, _ -> },
            orbSize = 54.dp,
            interactive = false,
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = presetIcon(pulse.preset),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = pulse.preset.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (pulse.note.isNotBlank()) {
                Text(
                    text = pulse.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = buildString {
                        append("$pct% pulse")
                        if (pulse.peakPitchHz > 0) append(" • ${pulse.peakPitchHz} Hz")
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = contentColor.copy(alpha = 0.72f),
                )
                Surface(
                    color = accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TouchApp,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = stringResource(R.string.haptic_orb_tap_to_feel),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating 3D Emotion-Reactive Energy Orb panel inside active voice/video calls.
 * Press & hold to beam a physical haptic shockwave directly to the call partner's hand!
 */
@Composable
fun CallFloatingEnergyOrbOverlay(
    manager: HapticPulseManager,
    incomingPulseBanner: String?,
    onSendCallPulse: (HapticPulseMessage) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telemetry by manager.telemetry.collectAsStateWithLifecycle()
    var selectedPreset by remember { mutableStateOf(HapticPulsePreset.SHOCKWAVE) }
    var followVoice by remember { mutableStateOf(true) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) manager.startVoiceReactive()
    }

    DisposableEffect(manager) {
        onDispose {
            manager.stopVoiceReactive()
        }
    }

    val activeEmotion = if (telemetry.isVoiceListening && followVoice && telemetry.voiceFrame.isVoiceDetected) {
        telemetry.voiceFrame.emotion
    } else {
        selectedPreset.emotion
    }

    ProfileGlassCard(
        cornerRadius = 26.dp,
        thickMul = 1.1f,
        modifier = modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .testTag("call_energy_orb_overlay"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Vibration,
                    contentDescription = null,
                    tint = Color(activeEmotion.primaryHex),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.haptic_orb_call_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = if (telemetry.isVoiceListening) {
                        Color(activeEmotion.primaryHex).copy(alpha = 0.28f)
                    } else {
                        Color.White.copy(alpha = 0.12f)
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            if (telemetry.isVoiceListening) {
                                manager.stopVoiceReactive()
                            } else if (manager.hasRecordAudioPermission()) {
                                manager.startVoiceReactive()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("call_orb_voice_toggle"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = stringResource(R.string.haptic_orb_voice_reactive_cd),
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (telemetry.isVoiceListening) {
                                val hz = telemetry.voiceFrame.pitchHz.roundToInt()
                                if (hz > 0) "${hz}Hz" else "VOICE"
                            } else {
                                "TOUCH"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        manager.stopVoiceReactive()
                        onClose()
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("call_orb_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.haptic_orb_close_cd),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (!incomingPulseBanner.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = Color(activeEmotion.primaryHex).copy(alpha = 0.24f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = incomingPulseBanner,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            EmotionReactive3DEnergyOrb(
                emotion = activeEmotion,
                voiceFrame = telemetry.voiceFrame,
                shockwaveEpoch = telemetry.shockwaveEpoch,
                onChargeTick = { p -> manager.playChargeTick(p) },
                onReleasePulse = { intensity, holdMs ->
                    val effectivePreset = if (telemetry.isVoiceListening && followVoice && telemetry.voiceFrame.isVoiceDetected) {
                        HapticPulsePreset.forEmotion(telemetry.voiceFrame.emotion)
                    } else {
                        selectedPreset
                    }
                    manager.playPulse(effectivePreset, intensity = intensity)
                    onSendCallPulse(
                        HapticPulseMessage(
                            preset = effectivePreset,
                            intensity = intensity,
                            peakPitchHz = telemetry.voiceFrame.pitchHz.roundToInt(),
                            holdDurationMs = holdMs,
                        ),
                    )
                },
                orbSize = 152.dp,
            )

            Text(
                text = telemetry.micStatusMessage ?: stringResource(R.string.haptic_orb_call_hint),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                HapticPulsePreset.entries.forEach { preset ->
                    val selected = selectedPreset == preset
                    val accent = Color(preset.emotion.primaryHex)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) accent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) accent else Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp),
                            )
                            .clickable {
                                selectedPreset = preset
                                followVoice = false
                                manager.playPulse(preset, intensity = 0.58f)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("call_orb_preset_${preset.wireId}"),
                    ) {
                        Text(
                            text = preset.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private fun presetIcon(preset: HapticPulsePreset) = when (preset) {
    HapticPulsePreset.HEARTBEAT -> Icons.Filled.Favorite
    HapticPulsePreset.SHOCKWAVE -> Icons.Filled.Waves
    HapticPulsePreset.EXCITED_SPARK -> Icons.Filled.Bolt
    HapticPulsePreset.CALM_BREATH -> Icons.Filled.GraphicEq
    HapticPulsePreset.SUPER_NOVA -> Icons.Filled.Vibration
}
