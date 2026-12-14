package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.example.domain.UltrasonicBand
import com.example.domain.UltrasonicBeamCodec
import com.example.domain.UltrasonicBeamPayload
import com.example.domain.UltrasonicDecodeResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

enum class UltrasonicBeamMode {
    IDLE,
    TRANSMITTING,
    LISTENING,
    RECEIVED,
}

data class UltrasonicBeamUiState(
    val mode: UltrasonicBeamMode = UltrasonicBeamMode.IDLE,
    val band: UltrasonicBand = UltrasonicBand.ULTRASONIC_18_20KHZ,
    val isUnprocessedMicSupported: Boolean = false,
    val hasMicrophoneHardware: Boolean = true,
    val spectrumLevels: List<Float> = List(20) { 0.05f },
    val carrierEnergy: Float = 0f,
    val transmitPulseCount: Int = 0,
    val estimatedBurstSeconds: Float = 0f,
    val lastDecoded: UltrasonicDecodeResult? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * Hardware AudioTrack & AudioRecord manager for Feature 7: Ultrasonic "Silent Beam".
 *
 * - Transmits phase-tapered 18–20 kHz Dual-Bank 8-FSK waveforms via Android AudioTrack.
 * - Listens via AudioRecord using MediaRecorder.AudioSource.UNPROCESSED (when supported)
 *   to bypass Android voice low-pass filters and preserve near-ultrasonic frequencies.
 * - Streams real-time Goertzel spectrum telemetry into StateFlow for Liquid Glass visuals.
 */
class UltrasonicBeamManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val hasMicHardware: Boolean = runCatching {
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }.getOrDefault(true)

    private val supportsUnprocessedSource: Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        } else {
            false
        }
    }.getOrDefault(false)

    private val _state = MutableStateFlow(
        UltrasonicBeamUiState(
            isUnprocessedMicSupported = supportsUnprocessedSource,
            hasMicrophoneHardware = hasMicHardware,
        ),
    )
    val state: StateFlow<UltrasonicBeamUiState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun setBand(band: UltrasonicBand) {
        _state.update { it.copy(band = band, errorMessage = null) }
    }

    fun clearDecoded() {
        _state.update {
            it.copy(
                mode = UltrasonicBeamMode.IDLE,
                lastDecoded = null,
                statusMessage = null,
                errorMessage = null,
                carrierEnergy = 0f,
                spectrumLevels = List(20) { 0.05f },
            )
        }
    }

    fun stopAll() {
        activeJob?.cancel()
        activeJob = null
        _state.update {
            it.copy(
                mode = if (it.lastDecoded != null) UltrasonicBeamMode.RECEIVED else UltrasonicBeamMode.IDLE,
                carrierEnergy = 0f,
                spectrumLevels = List(20) { 0.05f },
            )
        }
    }

    /**
     * Repeatedly beams [payload] over inaudible sound waves using Android AudioTrack
     * until [stopAll] is called.
     */
    fun startBeaming(payload: UltrasonicBeamPayload) {
        activeJob?.cancel()
        val currentBand = _state.value.band
        val frame = runCatching { UltrasonicBeamCodec.encodePayloadToFrame(payload) }.getOrElse { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Unable to encode Silent Beam payload.") }
            return
        }
        val pcm = UltrasonicBeamCodec.modulateToPcm16(frame, band = currentBand)
        val durationSec = pcm.size.toFloat() / UltrasonicBeamCodec.SAMPLE_RATE_HZ.toFloat()

        _state.update {
            it.copy(
                mode = UltrasonicBeamMode.TRANSMITTING,
                lastDecoded = null,
                transmitPulseCount = 0,
                estimatedBurstSeconds = durationSec,
                statusMessage = "Beaming ${currentBand.rangeLabel} acoustic wave…",
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    UltrasonicBeamCodec.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                val byteBufSize = maxOf(minBuf, 8192)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(UltrasonicBeamCodec.SAMPLE_RATE_HZ)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(byteBufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    _state.update {
                        it.copy(
                            mode = UltrasonicBeamMode.IDLE,
                            errorMessage = "Audio speaker hardware is unavailable on this device.",
                        )
                    }
                    return@launch
                }

                track.play()
                val chunkSize = UltrasonicBeamCodec.SYMBOL_SAMPLES
                var pulseCount = 0

                while (isActive) {
                    pulseCount++
                    _state.update {
                        it.copy(
                            transmitPulseCount = pulseCount,
                            statusMessage = "Beaming pulse #$pulseCount (${currentBand.rangeLabel})",
                        )
                    }
                    var cursor = 0
                    while (isActive && cursor < pcm.size) {
                        val len = min(chunkSize, pcm.size - cursor)
                        val slice = pcm.copyOfRange(cursor, cursor + len)
                        val written = track.write(slice, 0, len, AudioTrack.WRITE_BLOCKING)
                        if (written < 0) break

                        val bars = UltrasonicBeamCodec.computeSpectrumBars(slice, currentBand, 20)
                        val energy = UltrasonicBeamCodec.measureUltrasonicActivity(slice, currentBand)
                        _state.update {
                            it.copy(
                                spectrumLevels = bars,
                                carrierEnergy = maxOf(energy, 0.35f),
                            )
                        }
                        cursor += len
                    }

                    // Brief silent guard between pulses so receiver ring buffer settles cleanly
                    _state.update {
                        it.copy(
                            carrierEnergy = 0.08f,
                            spectrumLevels = List(20) { 0.06f },
                        )
                    }
                    delay(480L)
                }
            } catch (t: Throwable) {
                if (isActive) {
                    _state.update {
                        it.copy(
                            mode = UltrasonicBeamMode.IDLE,
                            errorMessage = t.message ?: "Ultrasonic beam interrupted.",
                        )
                    }
                }
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }
    }

    /**
     * Listens for incoming near-ultrasonic pulses using Android AudioRecord and decodes
     * the first CRC-verified frame.
     */
    @SuppressLint("MissingPermission")
    fun startListening() {
        activeJob?.cancel()
        if (!hasMicHardware) {
            _state.update {
                it.copy(
                    mode = UltrasonicBeamMode.IDLE,
                    errorMessage = "No microphone hardware detected on this device.",
                )
            }
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            _state.update {
                it.copy(
                    mode = UltrasonicBeamMode.IDLE,
                    errorMessage = "Microphone permission is required to receive Silent Beams.",
                )
            }
            return
        }

        val currentBand = _state.value.band
        _state.update {
            it.copy(
                mode = UltrasonicBeamMode.LISTENING,
                lastDecoded = null,
                statusMessage = "Listening on ${currentBand.rangeLabel}… Hold phones within 1 meter.",
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            var recorder: AudioRecord? = null
            try {
                recorder = createBestUltrasonicRecorder()
                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _state.update {
                        it.copy(
                            mode = UltrasonicBeamMode.IDLE,
                            errorMessage = "Could not open 44.1 kHz ultrasonic microphone stream.",
                        )
                    }
                    return@launch
                }

                recorder.startRecording()
                val ringCapacity = UltrasonicBeamCodec.SAMPLE_RATE_HZ * 5 // 5-second rolling buffer
                val ringBuffer = ShortArray(ringCapacity)
                var ringWritePos = 0
                var totalCaptured = 0

                val readChunk = ShortArray(UltrasonicBeamCodec.SYMBOL_SAMPLES)
                var chunksSinceScan = 0

                while (isActive) {
                    val read = recorder.read(readChunk, 0, readChunk.size)
                    if (read <= 0) {
                        delay(16L)
                        continue
                    }

                    // Append to circular ring buffer
                    for (i in 0 until read) {
                        ringBuffer[ringWritePos] = readChunk[i]
                        ringWritePos = (ringWritePos + 1) % ringCapacity
                    }
                    totalCaptured = min(ringCapacity, totalCaptured + read)

                    val bars = UltrasonicBeamCodec.computeSpectrumBars(readChunk, currentBand, 20)
                    val activity = UltrasonicBeamCodec.measureUltrasonicActivity(readChunk, currentBand)
                    _state.update {
                        it.copy(
                            spectrumLevels = bars,
                            carrierEnergy = activity,
                        )
                    }

                    chunksSinceScan++
                    // Scan rolling buffer every ~280 ms once we have at least ~1.4 s of audio
                    if (chunksSinceScan >= 10 && totalCaptured >= UltrasonicBeamCodec.SAMPLE_RATE_HZ) {
                        chunksSinceScan = 0
                        val linear = linearizeRingBuffer(ringBuffer, ringWritePos, totalCaptured)
                        val decoded = UltrasonicBeamCodec.demodulateFromPcm16(linear, currentBand)
                        if (decoded != null) {
                            triggerLockHaptic()
                            _state.update {
                                it.copy(
                                    mode = UltrasonicBeamMode.RECEIVED,
                                    lastDecoded = decoded,
                                    carrierEnergy = 1f,
                                    statusMessage = "Silent Beam locked (${"%.1f".format(decoded.snrDb)} dB SNR)",
                                    errorMessage = null,
                                )
                            }
                            break
                        }
                    }
                }
            } catch (t: Throwable) {
                if (isActive) {
                    _state.update {
                        it.copy(
                            mode = UltrasonicBeamMode.IDLE,
                            errorMessage = t.message ?: "Ultrasonic listener stopped.",
                        )
                    }
                }
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createBestUltrasonicRecorder(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            UltrasonicBeamCodec.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)
        val bufBytes = maxOf(minBuf * 2, 16_384)

        val preferredSources = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && supportsUnprocessedSource) {
                add(MediaRecorder.AudioSource.UNPROCESSED)
            }
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            add(MediaRecorder.AudioSource.MIC)
        }

        for (source in preferredSources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    UltrasonicBeamCodec.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufBytes,
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    private fun linearizeRingBuffer(
        ring: ShortArray,
        writePos: Int,
        validCount: Int,
    ): ShortArray {
        val out = ShortArray(validCount)
        if (validCount < ring.size) {
            System.arraycopy(ring, 0, out, 0, validCount)
        } else {
            val tailLen = ring.size - writePos
            System.arraycopy(ring, writePos, out, 0, tailLen)
            System.arraycopy(ring, 0, out, tailLen, writePos)
        }
        return out
    }

    private fun triggerLockHaptic() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0L, 28L, 45L, 65L), intArrayOf(0, 140, 0, 230), -1),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(70L)
                }
            }
        }
    }
}
