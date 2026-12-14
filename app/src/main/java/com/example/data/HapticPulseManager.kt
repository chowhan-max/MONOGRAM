package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.example.domain.HapticPrimitiveKind
import com.example.domain.HapticPulsePreset
import com.example.domain.OrbEmotionState
import com.example.domain.VoicePitchAnalyzer
import com.example.domain.VoicePitchFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HapticOrbTelemetry(
    val voiceFrame: VoicePitchFrame = VoicePitchFrame(),
    val isVoiceListening: Boolean = false,
    val micStatusMessage: String? = null,
    val hasVibrator: Boolean = false,
    val supportsRichComposition: Boolean = false,
    val shockwaveEpoch: Long = 0L,
    val lastPulsePreset: HapticPulsePreset = HapticPulsePreset.HEARTBEAT,
    val lastPulseIntensity: Float = 0.85f,
    val lastPulseSenderLabel: String? = null,
)

/**
 * Hardware engine powering Feature 10:
 * - Android `VibrationEffect.Composition` (API 30+/31+ custom tactile primitives)
 *   with automatic `createWaveform` (API 26–29) and legacy fallback.
 * - Real-time `AudioRecord` voice pitch (F0) & energy analysis driving the
 *   3D emotion-reactive plasma/liquid-glass energy orb.
 */
class HapticPulseManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    val hasVibrator: Boolean = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)

    val supportsRichComposition: Boolean = runCatching {
        if (!hasVibrator || Build.VERSION.SDK_INT < Build.VERSION_CODES.R || vibrator == null) {
            false
        } else {
            vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
            )
        }
    }.getOrDefault(false)

    private val _telemetry = MutableStateFlow(
        HapticOrbTelemetry(
            hasVibrator = hasVibrator,
            supportsRichComposition = supportsRichComposition,
        ),
    )
    val telemetry: StateFlow<HapticOrbTelemetry> = _telemetry.asStateFlow()

    private var voiceJob: Job? = null

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Plays a physical tactile shockwave or heartbeat rhythm in the user's hand
     * using `VibrationEffect.Composition` on API 30+/31+ when primitives are supported,
     * gracefully degrading to amplitude waveforms or visual-only shockwaves otherwise.
     */
    fun playPulse(
        preset: HapticPulsePreset,
        intensity: Float = 0.88f,
        senderLabel: String? = null,
    ) {
        val clamped = intensity.coerceIn(0.15f, 1.0f)
        _telemetry.update { cur ->
            cur.copy(
                shockwaveEpoch = cur.shockwaveEpoch + 1L,
                lastPulsePreset = preset,
                lastPulseIntensity = clamped,
                lastPulseSenderLabel = senderLabel,
            )
        }

        val vib = vibrator ?: return
        if (!hasVibrator) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val compositionEffect = buildCompositionEffectOrNull(vib, preset, clamped)
                if (compositionEffect != null) {
                    vibrateCompat(vib, compositionEffect)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val scaledAmps = VoicePitchAnalyzer.scaleWaveformAmplitudes(
                    base = preset.waveformAmplitudes,
                    intensity = clamped,
                )
                val waveEffect = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(preset.waveformTimingsMs, scaledAmps, -1)
                } else {
                    VibrationEffect.createWaveform(preset.waveformTimingsMs, -1)
                }
                vibrateCompat(vib, waveEffect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(preset.waveformTimingsMs, -1)
            }
        }
    }

    /**
     * Plays a crisp progressive tactile tick while the user presses and holds
     * the 3D Energy Orb to charge a shockwave.
     */
    fun playChargeTick(chargeProgress: Float) {
        val vib = vibrator ?: return
        if (!hasVibrator) return
        val strength = (0.22f + chargeProgress.coerceIn(0f, 1f) * 0.72f).coerceIn(0.2f, 0.96f)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitive = resolveSupportedPrimitive(
                    vib = vib,
                    preferred = if (chargeProgress > 0.65f) {
                        HapticPrimitiveKind.QUICK_RISE
                    } else {
                        HapticPrimitiveKind.LOW_TICK
                    },
                )
                if (primitive != null) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(primitive, strength)
                        .compose()
                    vibrateCompat(vib, effect)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = (strength * 240f).toInt().coerceIn(30, 255)
                val dur = (14L + (chargeProgress * 18f).toLong()).coerceIn(14L, 34L)
                val effect = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createOneShot(dur, amp)
                } else {
                    VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrateCompat(vib, effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(18L)
            }
        }
    }

    /**
     * Starts real-time microphone voice pitch & amplitude analysis.
     * Safe to call during active calls — if the platform denies exclusive mic capture
     * while WebRTC holds audio, degrades gracefully to touch-reactive mode.
     */
    @SuppressLint("MissingPermission")
    fun startVoiceReactive() {
        if (voiceJob?.isActive == true) return
        if (!hasRecordAudioPermission()) {
            _telemetry.update {
                it.copy(
                    isVoiceListening = false,
                    micStatusMessage = "Grant microphone access for voice-reactive orb.",
                )
            }
            return
        }

        voiceJob = scope.launch(Dispatchers.IO) {
            val sampleRate = VoicePitchAnalyzer.DEFAULT_SAMPLE_RATE_HZ
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                _telemetry.update {
                    it.copy(
                        isVoiceListening = false,
                        micStatusMessage = "Touch-reactive mode (mic hardware unavailable).",
                    )
                }
                return@launch
            }

            val frameSize = 1024 // ~64ms window at 16 kHz -> captures down to ~75 Hz cleanly
            val bufferBytes = maxOf(minBuf * 2, frameSize * 2 * 2)
            val recorder = createAudioRecordWithFallback(sampleRate, bufferBytes)
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                _telemetry.update {
                    it.copy(
                        isVoiceListening = false,
                        micStatusMessage = "Touch-reactive mode (mic busy with active audio).",
                    )
                }
                return@launch
            }

            val pcmBuffer = ShortArray(frameSize)
            var smoothRms = 0f
            var smoothPitch = 0f
            var smoothTurb = 0f

            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _telemetry.update {
                        it.copy(
                            isVoiceListening = false,
                            micStatusMessage = "Touch-reactive mode (call audio holds mic).",
                        )
                    }
                    return@launch
                }

                _telemetry.update {
                    it.copy(
                        isVoiceListening = true,
                        micStatusMessage = null,
                    )
                }

                while (currentCoroutineContext().isActive) {
                    val read = recorder.read(pcmBuffer, 0, frameSize)
                    if (read < 256) {
                        if (read < 0) break
                        continue
                    }
                    val slice = if (read == frameSize) pcmBuffer else pcmBuffer.copyOf(read)
                    val raw = VoicePitchAnalyzer.analyzePcm16(
                        samples = slice,
                        sampleRateHz = sampleRate,
                        previousRms = smoothRms,
                        timestampMs = System.currentTimeMillis(),
                    )
                    // Smooth EMA filtering for fluid 60fps liquid-glass morphing.
                    smoothRms = smoothRms * 0.52f + raw.rmsLevel * 0.48f
                    smoothPitch = if (raw.pitchHz > 0f) {
                        if (smoothPitch <= 0f) raw.pitchHz else smoothPitch * 0.55f + raw.pitchHz * 0.45f
                    } else {
                        smoothPitch * 0.85f
                    }
                    smoothTurb = smoothTurb * 0.55f + raw.turbulence * 0.45f
                    val activeVoice = raw.isVoiceDetected || smoothRms > 0.12f
                    val emotion = VoicePitchAnalyzer.classifyEmotion(
                        rmsLevel = smoothRms,
                        pitchHz = smoothPitch,
                        turbulence = smoothTurb,
                        isVoiceDetected = activeVoice,
                    )
                    _telemetry.update { cur ->
                        cur.copy(
                            voiceFrame = VoicePitchFrame(
                                rmsLevel = smoothRms,
                                pitchHz = if (smoothPitch < 40f) 0f else smoothPitch,
                                turbulence = smoothTurb,
                                emotion = emotion,
                                isVoiceDetected = activeVoice,
                                timestampMs = raw.timestampMs,
                            ),
                        )
                    }
                }
            } catch (_: Throwable) {
                _telemetry.update {
                    it.copy(
                        isVoiceListening = false,
                        micStatusMessage = "Touch-reactive mode active.",
                    )
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                _telemetry.update { cur ->
                    cur.copy(
                        isVoiceListening = false,
                        voiceFrame = VoicePitchFrame(emotion = OrbEmotionState.CALM_AURA),
                    )
                }
            }
        }
    }

    fun stopVoiceReactive() {
        voiceJob?.cancel()
        voiceJob = null
        _telemetry.update { cur ->
            cur.copy(
                isVoiceListening = false,
                voiceFrame = VoicePitchFrame(emotion = OrbEmotionState.CALM_AURA),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecordWithFallback(sampleRate: Int, bufferBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        for (source in sources) {
            val rec = runCatching {
                AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            runCatching { rec?.release() }
        }
        return null
    }

    private fun buildCompositionEffectOrNull(
        vib: Vibrator,
        preset: HapticPulsePreset,
        intensity: Float,
    ): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val composition = VibrationEffect.startComposition()
        var addedAny = false
        for (step in preset.compositionSteps) {
            val primitiveId = resolveSupportedPrimitive(vib, step.kind) ?: continue
            val scaled = (step.scale * intensity).coerceIn(0.15f, 1.0f)
            composition.addPrimitive(primitiveId, scaled, step.delayMs.coerceAtLeast(0))
            addedAny = true
        }
        return if (addedAny) composition.compose() else null
    }

    private fun resolveSupportedPrimitive(vib: Vibrator, preferred: HapticPrimitiveKind): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val candidates = when (preferred) {
            HapticPrimitiveKind.THUD -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(VibrationEffect.Composition.PRIMITIVE_THUD)
                }
                add(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL)
                add(VibrationEffect.Composition.PRIMITIVE_CLICK)
            }
            HapticPrimitiveKind.SPIN -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(VibrationEffect.Composition.PRIMITIVE_SPIN)
                }
                add(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE)
                add(VibrationEffect.Composition.PRIMITIVE_CLICK)
            }
            HapticPrimitiveKind.LOW_TICK -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                }
                add(VibrationEffect.Composition.PRIMITIVE_TICK)
                add(VibrationEffect.Composition.PRIMITIVE_CLICK)
            }
            HapticPrimitiveKind.QUICK_RISE -> listOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
            )
            HapticPrimitiveKind.QUICK_FALL -> listOf(
                VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
            )
            HapticPrimitiveKind.SLOW_RISE -> listOf(
                VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_CLICK,
            )
            HapticPrimitiveKind.CLICK -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK,
            )
        }
        for (candidate in candidates) {
            if (vib.areAllPrimitivesSupported(candidate)) {
                return candidate
            }
        }
        return null
    }

    private fun vibrateCompat(vib: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_COMMUNICATION_REQUEST)
                .build()
            vib.vibrate(effect, attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vib.vibrate(effect, audioAttrs)
        }
    }
}
