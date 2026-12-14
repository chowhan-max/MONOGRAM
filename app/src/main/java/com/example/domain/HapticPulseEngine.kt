package com.example.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Abstract tactile primitives mapped at runtime to Android's
 * `VibrationEffect.Composition.PRIMITIVE_*` (API 30+/31+) with automatic
 * waveform fallback on older or unsupported vibration motors.
 */
enum class HapticPrimitiveKind {
    LOW_TICK,
    CLICK,
    THUD,
    QUICK_RISE,
    QUICK_FALL,
    SLOW_RISE,
    SPIN,
}

data class HapticPrimitiveStep(
    val kind: HapticPrimitiveKind,
    val scale: Float,
    val delayMs: Int = 0,
)

/**
 * Live emotional energy state driving the 3D plasma/liquid-glass orb's
 * chromatic palette, turbulence, harmonic distortion, and glow radius.
 */
enum class OrbEmotionState(
    val label: String,
    val tagline: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val glowHex: Long,
) {
    CALM_AURA(
        label = "Calm Aura",
        tagline = "Serene liquid resonance",
        primaryHex = 0xFF38BDF8,
        secondaryHex = 0xFF2DD4BF,
        glowHex = 0xFF7DD3FC,
    ),
    WARM_HEARTBEAT(
        label = "Warm Pulse",
        tagline = "Steady human presence",
        primaryHex = 0xFFFB7185,
        secondaryHex = 0xFFF43F5E,
        glowHex = 0xFFFDA4AF,
    ),
    ELECTRIC_HYPE(
        label = "Electric Hype",
        tagline = "High-energy vocal surge",
        primaryHex = 0xFFF59E0B,
        secondaryHex = 0xFFFB7185,
        glowHex = 0xFFFDE68A,
    ),
    DEEP_SHOCKWAVE(
        label = "Deep Shockwave",
        tagline = "Sub-bass tactile resonance",
        primaryHex = 0xFF6366F1,
        secondaryHex = 0xFF22D3EE,
        glowHex = 0xFFA5B4FC,
    ),
    EUPHORIC_SPARK(
        label = "Euphoric Spark",
        tagline = "Radiant peak excitement",
        primaryHex = 0xFFD946EF,
        secondaryHex = 0xFF38BDF8,
        glowHex = 0xFFF0ABFC,
    ),
}

/**
 * Curated tactile pulse presets playable via Android `VibrationEffect.Composition`
 * and transferable over DMs and live calls.
 */
enum class HapticPulsePreset(
    val wireId: String,
    val displayName: String,
    val subtitle: String,
    val emotion: OrbEmotionState,
    val waveformTimingsMs: LongArray,
    val waveformAmplitudes: IntArray,
    val compositionSteps: List<HapticPrimitiveStep>,
) {
    HEARTBEAT(
        wireId = "heartbeat",
        displayName = "Heartbeat",
        subtitle = "Warm double lub-dub",
        emotion = OrbEmotionState.WARM_HEARTBEAT,
        waveformTimingsMs = longArrayOf(0, 65, 85, 115, 290, 65, 85, 115),
        waveformAmplitudes = intArrayOf(0, 175, 0, 245, 0, 160, 0, 230),
        compositionSteps = listOf(
            HapticPrimitiveStep(HapticPrimitiveKind.THUD, 0.72f, 0),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_RISE, 0.96f, 95),
            HapticPrimitiveStep(HapticPrimitiveKind.THUD, 0.68f, 290),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_RISE, 0.92f, 95),
        ),
    ),
    SHOCKWAVE(
        wireId = "shockwave",
        displayName = "Shockwave",
        subtitle = "Seismic charge & drop",
        emotion = OrbEmotionState.DEEP_SHOCKWAVE,
        waveformTimingsMs = longArrayOf(0, 120, 45, 180, 60, 90),
        waveformAmplitudes = intArrayOf(0, 130, 0, 255, 0, 145),
        compositionSteps = listOf(
            HapticPrimitiveStep(HapticPrimitiveKind.SLOW_RISE, 0.78f, 0),
            HapticPrimitiveStep(HapticPrimitiveKind.THUD, 1.0f, 30),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_FALL, 0.85f, 45),
            HapticPrimitiveStep(HapticPrimitiveKind.LOW_TICK, 0.55f, 70),
        ),
    ),
    EXCITED_SPARK(
        wireId = "excited",
        displayName = "Excited Spark",
        subtitle = "Rapid electric triple burst",
        emotion = OrbEmotionState.ELECTRIC_HYPE,
        waveformTimingsMs = longArrayOf(0, 45, 45, 55, 45, 70, 50, 110),
        waveformAmplitudes = intArrayOf(0, 165, 0, 210, 0, 250, 0, 235),
        compositionSteps = listOf(
            HapticPrimitiveStep(HapticPrimitiveKind.CLICK, 0.72f, 0),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_RISE, 0.85f, 55),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_RISE, 0.96f, 55),
            HapticPrimitiveStep(HapticPrimitiveKind.SPIN, 1.0f, 40),
        ),
    ),
    CALM_BREATH(
        wireId = "calm",
        displayName = "Calm Breath",
        subtitle = "Gentle inhale & exhale swell",
        emotion = OrbEmotionState.CALM_AURA,
        waveformTimingsMs = longArrayOf(0, 140, 80, 160, 120, 120),
        waveformAmplitudes = intArrayOf(0, 90, 135, 150, 95, 55),
        compositionSteps = listOf(
            HapticPrimitiveStep(HapticPrimitiveKind.SLOW_RISE, 0.62f, 0),
            HapticPrimitiveStep(HapticPrimitiveKind.LOW_TICK, 0.45f, 110),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_FALL, 0.58f, 90),
        ),
    ),
    SUPER_NOVA(
        wireId = "supernova",
        displayName = "Supernova",
        subtitle = "Max plasma crescendo",
        emotion = OrbEmotionState.EUPHORIC_SPARK,
        waveformTimingsMs = longArrayOf(0, 110, 35, 90, 35, 150, 55, 140),
        waveformAmplitudes = intArrayOf(0, 145, 0, 215, 0, 255, 0, 245),
        compositionSteps = listOf(
            HapticPrimitiveStep(HapticPrimitiveKind.SLOW_RISE, 0.85f, 0),
            HapticPrimitiveStep(HapticPrimitiveKind.SPIN, 0.92f, 25),
            HapticPrimitiveStep(HapticPrimitiveKind.THUD, 1.0f, 35),
            HapticPrimitiveStep(HapticPrimitiveKind.THUD, 0.95f, 95),
            HapticPrimitiveStep(HapticPrimitiveKind.QUICK_FALL, 0.80f, 45),
        ),
    ),
    ;

    companion object {
        fun fromWireId(id: String): HapticPulsePreset? =
            entries.firstOrNull { it.wireId.equals(id.trim(), ignoreCase = true) }

        fun forEmotion(emotion: OrbEmotionState): HapticPulsePreset = when (emotion) {
            OrbEmotionState.WARM_HEARTBEAT -> HEARTBEAT
            OrbEmotionState.DEEP_SHOCKWAVE -> SHOCKWAVE
            OrbEmotionState.ELECTRIC_HYPE -> EXCITED_SPARK
            OrbEmotionState.CALM_AURA -> CALM_BREATH
            OrbEmotionState.EUPHORIC_SPARK -> SUPER_NOVA
        }
    }
}

/**
 * Snapshot of real-time microphone voice pitch & energy analysis.
 */
data class VoicePitchFrame(
    val rmsLevel: Float = 0f,
    val pitchHz: Float = 0f,
    val turbulence: Float = 0f,
    val emotion: OrbEmotionState = OrbEmotionState.CALM_AURA,
    val isVoiceDetected: Boolean = false,
    val timestampMs: Long = 0L,
)

/**
 * Structured payload for a Haptic Pulse transmitted in a DM or live call.
 */
data class HapticPulseMessage(
    val preset: HapticPulsePreset,
    val intensity: Float,
    val peakPitchHz: Int = 0,
    val holdDurationMs: Long = 600L,
    val note: String = "",
)

/**
 * Backward-compatible wire codec allowing Haptic Pulse messages to travel
 * inside standard encrypted DM text bodies and live call broadcast channels
 * with zero Supabase schema changes.
 *
 * Format: `[MONO_PULSE:v1|<wireId>|<intensityPct>|<peakPitchHz>|<holdMs>|<sanitizedNote>]`
 */
object HapticPulseCodec {
    private const val PREFIX = "[MONO_PULSE:v1|"
    private const val SUFFIX = "]"
    private const val MAX_NOTE_LEN = 64

    fun encode(message: HapticPulseMessage): String {
        val intensityPct = (message.intensity.coerceIn(0.15f, 1.0f) * 100f).roundToInt()
        val pitch = message.peakPitchHz.coerceIn(0, 650)
        val holdMs = message.holdDurationMs.coerceIn(100L, 12_000L)
        val safeNote = message.note
            .replace("|", " ")
            .replace("]", "")
            .replace("\n", " ")
            .trim()
            .take(MAX_NOTE_LEN)
        return "$PREFIX${message.preset.wireId}|$intensityPct|$pitch|$holdMs|$safeNote$SUFFIX"
    }

    fun decode(rawBody: String?): HapticPulseMessage? {
        val trimmed = rawBody?.trim() ?: return null
        if (!trimmed.startsWith(PREFIX) || !trimmed.endsWith(SUFFIX)) return null
        val payload = trimmed.removePrefix(PREFIX).removeSuffix(SUFFIX)
        val parts = payload.split("|", limit = 5)
        if (parts.size < 4) return null

        val preset = HapticPulsePreset.fromWireId(parts[0]) ?: return null
        val intensityPct = parts[1].toIntOrNull()?.coerceIn(15, 100) ?: return null
        val peakPitch = parts[2].toIntOrNull()?.coerceIn(0, 650) ?: 0
        val holdMs = parts[3].toLongOrNull()?.coerceIn(100L, 12_000L) ?: 600L
        val note = parts.getOrNull(4)?.trim().orEmpty()

        return HapticPulseMessage(
            preset = preset,
            intensity = intensityPct / 100f,
            peakPitchHz = peakPitch,
            holdDurationMs = holdMs,
            note = note,
        )
    }

    fun isHapticPulse(rawBody: String?): Boolean = decode(rawBody) != null

    fun formatPreviewOrOriginal(rawBody: String): String {
        val decoded = decode(rawBody) ?: return rawBody
        val pct = (decoded.intensity * 100f).roundToInt()
        return if (decoded.note.isNotBlank()) {
            "Pulse: ${decoded.preset.displayName} • ${decoded.note}"
        } else {
            "Pulse: ${decoded.preset.displayName} • $pct%"
        }
    }
}

/**
 * Pure-Kotlin real-time PCM16 voice pitch (fundamental frequency F0) and
 * emotional energy analyzer using normalized autocorrelation with parabolic
 * peak interpolation.
 */
object VoicePitchAnalyzer {
    const val DEFAULT_SAMPLE_RATE_HZ = 16_000
    private const val MIN_VOICE_HZ = 75f
    private const val MAX_VOICE_HZ = 550f
    private const val VOICE_RMS_GATE = 0.028f

    fun analyzePcm16(
        samples: ShortArray,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        previousRms: Float = 0f,
        timestampMs: Long = 0L,
    ): VoicePitchFrame {
        if (samples.size < 256 || sampleRateHz <= 0) {
            return VoicePitchFrame(timestampMs = timestampMs)
        }

        // 1. Compute DC-removed normalized signal, RMS energy, and zero-crossing rate.
        val n = samples.size
        var mean = 0.0
        for (i in 0 until n) {
            mean += samples[i] / 32768.0
        }
        mean /= n

        val norm = FloatArray(n)
        var sumSq = 0.0
        var zeroCrossings = 0
        var prev = 0f
        for (i in 0 until n) {
            val v = (samples[i] / 32768.0 - mean).toFloat()
            norm[i] = v
            sumSq += (v * v).toDouble()
            if (i > 0 && ((prev >= 0f && v < 0f) || (prev < 0f && v >= 0f))) {
                zeroCrossings++
            }
            prev = v
        }

        val rawRms = sqrt(sumSq / n).toFloat()
        // Boost typical handheld speech RMS (~0.02..0.35) cleanly into 0..1 UI range.
        val rmsLevel = (rawRms * 3.2f).coerceIn(0f, 1f)
        val zcr = (zeroCrossings.toFloat() / n.toFloat()).coerceIn(0f, 1f)
        val energyDelta = abs(rmsLevel - previousRms)

        if (rawRms < VOICE_RMS_GATE) {
            return VoicePitchFrame(
                rmsLevel = rmsLevel,
                pitchHz = 0f,
                turbulence = (energyDelta * 0.5f).coerceIn(0f, 0.2f),
                emotion = OrbEmotionState.CALM_AURA,
                isVoiceDetected = false,
                timestampMs = timestampMs,
            )
        }

        // 2. Normalized autocorrelation over human vocal F0 lag window [75 Hz .. 550 Hz].
        val minLag = (sampleRateHz / MAX_VOICE_HZ).toInt().coerceAtLeast(16)
        val maxLag = (sampleRateHz / MIN_VOICE_HZ).toInt().coerceAtMost(n / 2 - 2)
        if (maxLag <= minLag) {
            return VoicePitchFrame(
                rmsLevel = rmsLevel,
                pitchHz = 0f,
                turbulence = (zcr * 1.4f + energyDelta).coerceIn(0f, 1f),
                emotion = classifyEmotion(rmsLevel, 0f, zcr, true),
                isVoiceDetected = true,
                timestampMs = timestampMs,
            )
        }

        val corr = FloatArray(maxLag + 1)
        var bestLag = -1
        var bestCorr = 0f

        for (lag in minLag..maxLag) {
            var dot = 0.0
            var e1 = 0.0
            var e2 = 0.0
            val limit = n - lag
            var i = 0
            while (i < limit) {
                val a = norm[i].toDouble()
                val b = norm[i + lag].toDouble()
                dot += a * b
                e1 += a * a
                e2 += b * b
                i++
            }
            val denom = sqrt(e1 * e2)
            val r = if (denom > 1e-9) (dot / denom).toFloat() else 0f
            corr[lag] = r
            if (r > bestCorr) {
                bestCorr = r
                bestLag = lag
            }
        }

        // Require periodicity correlation >= 0.42 so unvoiced breath/noise doesn't report bogus pitch.
        val pitchHz = if (bestLag in (minLag + 1) until maxLag && bestCorr >= 0.42f) {
            // Parabolic interpolation around bestLag for sub-sample frequency precision.
            val y0 = corr[bestLag - 1]
            val y1 = corr[bestLag]
            val y2 = corr[bestLag + 1]
            val denom = (y0 - 2f * y1 + y2)
            val delta = if (abs(denom) > 1e-6f) {
                (0.5f * (y0 - y2) / denom).coerceIn(-0.5f, 0.5f)
            } else {
                0f
            }
            val refinedLag = (bestLag + delta).coerceAtLeast(minLag.toFloat())
            (sampleRateHz / refinedLag).coerceIn(MIN_VOICE_HZ, MAX_VOICE_HZ)
        } else if (bestLag >= minLag && bestCorr >= 0.42f) {
            (sampleRateHz.toFloat() / bestLag.toFloat()).coerceIn(MIN_VOICE_HZ, MAX_VOICE_HZ)
        } else {
            0f
        }

        val turbulence = (zcr * 1.8f + energyDelta * 1.15f + rmsLevel * 0.35f).coerceIn(0f, 1f)
        val emotion = classifyEmotion(
            rmsLevel = rmsLevel,
            pitchHz = pitchHz,
            turbulence = turbulence,
            isVoiceDetected = true,
        )

        return VoicePitchFrame(
            rmsLevel = rmsLevel,
            pitchHz = pitchHz,
            turbulence = turbulence,
            emotion = emotion,
            isVoiceDetected = true,
            timestampMs = timestampMs,
        )
    }

    fun classifyEmotion(
        rmsLevel: Float,
        pitchHz: Float,
        turbulence: Float,
        isVoiceDetected: Boolean,
    ): OrbEmotionState {
        if (!isVoiceDetected || rmsLevel < 0.08f) return OrbEmotionState.CALM_AURA
        return when {
            pitchHz >= 275f && rmsLevel >= 0.32f -> OrbEmotionState.EUPHORIC_SPARK
            pitchHz in MIN_VOICE_HZ..165f && rmsLevel >= 0.30f -> OrbEmotionState.DEEP_SHOCKWAVE
            (pitchHz >= 210f && rmsLevel >= 0.22f) || turbulence >= 0.58f -> OrbEmotionState.ELECTRIC_HYPE
            rmsLevel >= 0.14f -> OrbEmotionState.WARM_HEARTBEAT
            else -> OrbEmotionState.CALM_AURA
        }
    }

    /**
     * Scales waveform amplitudes by [intensity] (0.15..1.0) while strictly preserving
     * zero-amplitude rest intervals and valid Android API 26+ amplitude bounds (1..255).
     */
    fun scaleWaveformAmplitudes(base: IntArray, intensity: Float): IntArray {
        val factor = intensity.coerceIn(0.15f, 1.0f)
        return IntArray(base.size) { idx ->
            val raw = base[idx]
            if (raw <= 0) 0 else (raw * factor).roundToInt().coerceIn(1, 255)
        }
    }
}
