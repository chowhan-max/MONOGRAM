package com.example.domain

import android.net.Uri
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class DirectorVibe(
    val displayName: String,
    val subtitle: String,
    val beatsPerCut: Int,
    val minClipMs: Long,
    val maxClipMs: Long,
    val contrast: Float,
    val saturationAdjust: Float, // Media3 HslAdjustment (-100f..100f)
    val hueAdjust: Float,        // Media3 HslAdjustment (-180f..180f)
    val redGain: Float,
    val greenGain: Float,
    val blueGain: Float,
    val pulseZoomAmount: Float,
    val accentHex: Long,
) {
    NEON_PULSE(
        displayName = "Neon Pulse",
        subtitle = "Crisp contrast • Cool cyan & kinetic beat cuts",
        beatsPerCut = 2,
        minClipMs = 900L,
        maxClipMs = 2600L,
        contrast = 0.22f,
        saturationAdjust = 22f,
        hueAdjust = -4f,
        redGain = 0.96f,
        greenGain = 1.03f,
        blueGain = 1.12f,
        pulseZoomAmount = 0.09f,
        accentHex = 0xFF38BDF8L,
    ),
    GOLDEN_FILM(
        displayName = "Golden Film",
        subtitle = "Warm 35mm highlights • Sunlit nostalgic pacing",
        beatsPerCut = 4,
        minClipMs = 1300L,
        maxClipMs = 3400L,
        contrast = 0.14f,
        saturationAdjust = 14f,
        hueAdjust = 4f,
        redGain = 1.12f,
        greenGain = 1.04f,
        blueGain = 0.88f,
        pulseZoomAmount = 0.05f,
        accentHex = 0xFFF59E0BL,
    ),
    CYBER_DRIFT(
        displayName = "Cyber Drift",
        subtitle = "Rapid 1-beat drops • High-energy punchy zoom",
        beatsPerCut = 1,
        minClipMs = 650L,
        maxClipMs = 1900L,
        contrast = 0.28f,
        saturationAdjust = 28f,
        hueAdjust = -8f,
        redGain = 1.06f,
        greenGain = 0.95f,
        blueGain = 1.16f,
        pulseZoomAmount = 0.12f,
        accentHex = 0xFFA855F7L,
    ),
    CLEAN_EDITORIAL(
        displayName = "Clean Studio",
        subtitle = "Balanced skin tones • Pure crystal clarity",
        beatsPerCut = 4,
        minClipMs = 1200L,
        maxClipMs = 3200L,
        contrast = 0.10f,
        saturationAdjust = 8f,
        hueAdjust = 0f,
        redGain = 1.02f,
        greenGain = 1.02f,
        blueGain = 1.02f,
        pulseZoomAmount = 0.04f,
        accentHex = 0xFF34D399L,
    ),
    VELVET_MONO(
        displayName = "Velvet Mono",
        subtitle = "Silver gelatin B&W • Deep AMOLED blacks",
        beatsPerCut = 2,
        minClipMs = 1000L,
        maxClipMs = 2800L,
        contrast = 0.34f,
        saturationAdjust = -100f,
        hueAdjust = 0f,
        redGain = 1.0f,
        greenGain = 1.0f,
        blueGain = 1.0f,
        pulseZoomAmount = 0.06f,
        accentHex = 0xFFE2E8F0L,
    ),
}

enum class DirectorAudioPreset(
    val title: String,
    val bpm: Int,
    val moodTag: String,
) {
    MIDNIGHT_BASS("Midnight Sub", 124, "124 BPM • Deep House"),
    SOLAR_CHORD("Solar Rhodes", 104, "104 BPM • Chill Groove"),
    HYPER_SNAP("Hyper Kinetic", 136, "136 BPM • Trap / Bass"),
    STUDIO_LOFI("Analog Tape", 92, "92 BPM • Crisp Lo-Fi"),
}

data class DirectorClipInput(
    val uriString: String,
    val mediaType: MediaType,
    val durationMs: Long,
    val width: Int = 720,
    val height: Int = 1280,
    val activeStartMs: Long = 0L,
    val activeEndMs: Long = durationMs,
    val thumbnailPath: String? = null,
) {
    val uri: Uri get() = Uri.parse(uriString)
    val deadAirTrimmedMs: Long
        get() = (durationMs - (activeEndMs - activeStartMs).coerceAtLeast(0L)).coerceAtLeast(0L)
}

data class DetectedBeatGrid(
    val bpm: Int,
    val beatTimestampsMs: List<Long>,
    val waveformPeaks: List<Float>,
    val audioDurationMs: Long,
    val sourceLabel: String,
)

data class TrimmedClipWindow(
    val sourceIndex: Int,
    val uriString: String,
    val mediaType: MediaType,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val cutStartInOutputMs: Long,
    val cutEndInOutputMs: Long,
    val deadAirRemovedMs: Long,
) {
    val uri: Uri get() = Uri.parse(uriString)
    val clipDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(350L)
}

data class DirectorCutPlan(
    val vibe: DirectorVibe,
    val beatGrid: DetectedBeatGrid,
    val segments: List<TrimmedClipWindow>,
    val totalDurationMs: Long,
    val totalDeadAirTrimmedMs: Long,
)

enum class AiDirectorStage {
    IDLE,
    ANALYZING_BEATS,
    TRIMMING_DEAD_AIR,
    SYNCING_TIMELINE,
    RENDERING_REEL,
    READY,
    ERROR,
}

data class AiDirectorUiState(
    val clips: List<DirectorClipInput> = emptyList(),
    val selectedVibe: DirectorVibe = DirectorVibe.NEON_PULSE,
    val selectedAudioPreset: DirectorAudioPreset = DirectorAudioPreset.MIDNIGHT_BASS,
    val customAudioUri: Uri? = null,
    val customAudioLabel: String? = null,
    val stage: AiDirectorStage = AiDirectorStage.IDLE,
    val progressPercent: Int = 0,
    val statusDetail: String = "",
    val beatGrid: DetectedBeatGrid? = null,
    val cutPlan: DirectorCutPlan? = null,
    val renderedReelUri: Uri? = null,
    val errorMessage: String? = null,
) {
    val isWorking: Boolean
        get() = stage == AiDirectorStage.ANALYZING_BEATS ||
            stage == AiDirectorStage.TRIMMING_DEAD_AIR ||
            stage == AiDirectorStage.SYNCING_TIMELINE ||
            stage == AiDirectorStage.RENDERING_REEL

    val canDirect: Boolean
        get() = clips.isNotEmpty() && !isWorking
}

/**
 * Pure-Kotlin signal processing and timeline math for AI Director.
 * Deterministic and JVM unit-testable with zero Android framework dependencies.
 */
object AiDirectorBeatMath {

    /**
     * Detects transient energy beats from mono 16-bit PCM samples using sliding RMS windows
     * + adaptive positive spectral/energy flux peak picking.
     */
    fun detectBeatsFromPcm(
        samples: ShortArray,
        sampleRateHz: Int,
        fallbackBpm: Int = 120,
        sourceLabel: String = "Audio Track",
    ): DetectedBeatGrid {
        if (samples.isEmpty() || sampleRateHz <= 0) {
            return synthesizeFallbackBeatGrid(
                bpm = fallbackBpm,
                durationMs = 15_000L,
                sourceLabel = sourceLabel,
            )
        }

        val totalMs = ((samples.size.toLong() * 1000L) / sampleRateHz.toLong()).coerceAtLeast(1000L)
        val hopSamples = ((sampleRateHz * 20) / 1000).coerceAtLeast(160) // 20ms hop
        val numFrames = samples.size / hopSamples
        if (numFrames < 8) {
            return synthesizeFallbackBeatGrid(
                bpm = fallbackBpm,
                durationMs = totalMs,
                sourceLabel = sourceLabel,
            )
        }

        val energies = FloatArray(numFrames)
        var maxEnergy = 1e-6f
        for (f in 0 until numFrames) {
            val start = f * hopSamples
            val end = min(samples.size, start + hopSamples)
            var sumSq = 0.0
            for (i in start until end) {
                val norm = samples[i] / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
            energies[f] = rms
            if (rms > maxEnergy) maxEnergy = rms
        }

        // Compute normalized waveform preview (~48 bars)
        val barCount = 48
        val waveform = MutableList(barCount) { idx ->
            val from = (idx * numFrames) / barCount
            val to = max(from + 1, ((idx + 1) * numFrames) / barCount).coerceAtMost(numFrames)
            var peak = 0f
            for (j in from until to) {
                if (energies[j] > peak) peak = energies[j]
            }
            (peak / maxEnergy).coerceIn(0.08f, 1f)
        }

        // Positive energy flux (onset strength)
        val flux = FloatArray(numFrames)
        for (f in 1 until numFrames) {
            flux[f] = (energies[f] - energies[f - 1]).coerceAtLeast(0f)
        }

        // Adaptive threshold over +/- 12 frames (480ms window)
        val halfWin = 12
        val minBeatSpacingFrames = 14 // >= 280ms (~214 BPM max)
        val detectedBeats = mutableListOf<Long>()
        var lastPeakFrame = -minBeatSpacingFrames

        for (f in 1 until numFrames - 1) {
            val winStart = max(0, f - halfWin)
            val winEnd = min(numFrames - 1, f + halfWin)
            var sum = 0f
            for (k in winStart..winEnd) sum += flux[k]
            val localMean = sum / (winEnd - winStart + 1)
            val threshold = localMean * 1.45f + maxEnergy * 0.035f

            val isLocalMax = flux[f] > flux[f - 1] && flux[f] >= flux[f + 1]
            if (isLocalMax && flux[f] > threshold && (f - lastPeakFrame) >= minBeatSpacingFrames) {
                val beatMs = f * 20L
                detectedBeats += beatMs
                lastPeakFrame = f
            }
        }

        if (detectedBeats.size < 3) {
            return synthesizeFallbackBeatGrid(
                bpm = fallbackBpm,
                durationMs = totalMs,
                sourceLabel = sourceLabel,
                waveform = waveform,
            )
        }

        // Estimate BPM from median inter-beat interval
        val intervals = mutableListOf<Long>()
        for (i in 1 until detectedBeats.size) {
            val delta = detectedBeats[i] - detectedBeats[i - 1]
            if (delta in 280L..1200L) intervals += delta
        }
        val medianIbiMs = if (intervals.isNotEmpty()) {
            intervals.sorted()[intervals.size / 2]
        } else {
            (60_000L / fallbackBpm.coerceIn(70, 175))
        }
        var estimatedBpm = (60_000.0 / medianIbiMs.toDouble()).roundToInt()
        while (estimatedBpm < 75) estimatedBpm *= 2
        while (estimatedBpm > 168) estimatedBpm /= 2

        return DetectedBeatGrid(
            bpm = estimatedBpm.coerceIn(75, 168),
            beatTimestampsMs = detectedBeats,
            waveformPeaks = waveform,
            audioDurationMs = totalMs,
            sourceLabel = sourceLabel,
        )
    }

    fun synthesizeFallbackBeatGrid(
        bpm: Int,
        durationMs: Long,
        sourceLabel: String,
        waveform: List<Float>? = null,
    ): DetectedBeatGrid {
        val safeBpm = bpm.coerceIn(75, 168)
        val intervalMs = (60_000.0 / safeBpm.toDouble()).roundToInt().toLong().coerceAtLeast(350L)
        val safeDuration = durationMs.coerceAtLeast(4_000L)
        val beats = mutableListOf<Long>()
        var t = 0L
        while (t < safeDuration) {
            beats += t
            t += intervalMs
        }
        val preview = waveform ?: List(48) { idx ->
            when {
                idx % 4 == 0 -> 0.92f
                idx % 2 == 0 -> 0.62f
                else -> 0.34f
            }
        }
        return DetectedBeatGrid(
            bpm = safeBpm,
            beatTimestampsMs = beats,
            waveformPeaks = preview,
            audioDurationMs = safeDuration,
            sourceLabel = sourceLabel,
        )
    }

    /**
     * Scans normalized RMS activity [0f..1f] across evenly spaced frames and trims
     * leading and trailing "dead air" (silence / static dark frames) while preserving at least [minKeepMs].
     */
    fun trimDeadAirFromActivityEnvelope(
        activityScores: FloatArray,
        totalDurationMs: Long,
        minKeepMs: Long = 900L,
        activityThreshold: Float = 0.16f,
    ): Pair<Long, Long> {
        if (totalDurationMs <= minKeepMs || activityScores.isEmpty()) {
            return 0L to totalDurationMs.coerceAtLeast(0L)
        }
        val n = activityScores.size
        val peak = activityScores.maxOrNull()?.coerceAtLeast(1e-4f) ?: 1f
        val normalized = FloatArray(n) { i -> activityScores[i] / peak }

        var firstActiveIdx = normalized.indexOfFirst { it >= activityThreshold }
        var lastActiveIdx = normalized.indexOfLast { it >= activityThreshold }

        if (firstActiveIdx < 0 || lastActiveIdx < firstActiveIdx) {
            return 0L to totalDurationMs
        }

        // Leave a tiny natural breath before/after the active peak
        firstActiveIdx = (firstActiveIdx - 1).coerceAtLeast(0)
        lastActiveIdx = (lastActiveIdx + 1).coerceAtMost(n - 1)

        val frameMs = totalDurationMs.toDouble() / n.toDouble()
        var startMs = (firstActiveIdx * frameMs).roundToInt().toLong().coerceIn(0L, totalDurationMs)
        var endMs = (((lastActiveIdx + 1) * frameMs).roundToInt().toLong()).coerceIn(startMs, totalDurationMs)

        if ((endMs - startMs) < minKeepMs) {
            val mid = (startMs + endMs) / 2L
            val half = minKeepMs / 2L
            startMs = (mid - half).coerceIn(0L, (totalDurationMs - minKeepMs).coerceAtLeast(0L))
            endMs = (startMs + minKeepMs).coerceAtMost(totalDurationMs)
        }
        return startMs to endMs
    }

    /**
     * Builds a beat-synced cut plan across 1..6 raw clips using each clip's dead-air-trimmed
     * active region and snapping segment durations to beat grid intervals.
     */
    fun buildBeatSyncedTimeline(
        clips: List<DirectorClipInput>,
        beatGrid: DetectedBeatGrid,
        vibe: DirectorVibe,
        maxReelDurationMs: Long = 30_000L,
    ): DirectorCutPlan {
        if (clips.isEmpty()) {
            return DirectorCutPlan(
                vibe = vibe,
                beatGrid = beatGrid,
                segments = emptyList(),
                totalDurationMs = 0L,
                totalDeadAirTrimmedMs = 0L,
            )
        }

        val beatIntervalMs = (60_000.0 / beatGrid.bpm.coerceIn(75, 168)).roundToInt().toLong()
        val targetSlotMs = (beatIntervalMs * vibe.beatsPerCut)
            .coerceIn(vibe.minClipMs, vibe.maxClipMs)

        val segments = mutableListOf<TrimmedClipWindow>()
        var outputCursorMs = 0L
        var totalDeadAirMs = 0L

        // Allocate up to 6 cuts cleanly across the supplied clips
        val expandedClips = if (clips.size == 1 && clips.first().durationMs >= targetSlotMs * 2.4) {
            // If user dropped 1 long raw video, automatically slice it into 3 beat-synced highlights
            val single = clips.first()
            val usable = (single.activeEndMs - single.activeStartMs).coerceAtLeast(targetSlotMs)
            val partLen = usable / 3L
            listOf(
                single.copy(
                    activeStartMs = single.activeStartMs,
                    activeEndMs = single.activeStartMs + partLen,
                ),
                single.copy(
                    activeStartMs = single.activeStartMs + partLen,
                    activeEndMs = single.activeStartMs + partLen * 2L,
                ),
                single.copy(
                    activeStartMs = single.activeStartMs + partLen * 2L,
                    activeEndMs = single.activeEndMs,
                ),
            )
        } else {
            clips.take(6)
        }

        expandedClips.forEachIndexed { idx, clip ->
            if (outputCursorMs >= maxReelDurationMs - 600L) return@forEachIndexed

            val rawDuration = clip.durationMs.coerceAtLeast(1500L)
            val safeActiveStart = clip.activeStartMs.coerceIn(0L, max(0L, rawDuration - 400L))
            val safeActiveEnd = clip.activeEndMs.coerceIn(safeActiveStart + 400L, rawDuration)
            val activeSpan = (safeActiveEnd - safeActiveStart).coerceAtLeast(500L)

            // Snap desired cut duration to nearest beat multiple
            val snappedDuration = snapDurationToBeat(
                desiredMs = targetSlotMs,
                availableMs = if (clip.mediaType == MediaType.IMAGE) targetSlotMs else activeSpan,
                beatIntervalMs = beatIntervalMs,
                minClipMs = vibe.minClipMs,
            ).coerceAtMost(maxReelDurationMs - outputCursorMs)

            val trimStart = if (clip.mediaType == MediaType.IMAGE) {
                0L
            } else {
                // Pick centered high-action window inside the dead-air-trimmed span
                val slack = (activeSpan - snappedDuration).coerceAtLeast(0L)
                safeActiveStart + (slack / 3L)
            }
            val trimEnd = if (clip.mediaType == MediaType.IMAGE) {
                snappedDuration
            } else {
                (trimStart + snappedDuration).coerceAtMost(rawDuration)
            }
            val actualDuration = (trimEnd - trimStart).coerceAtLeast(450L)

            totalDeadAirMs += clip.deadAirTrimmedMs
            segments += TrimmedClipWindow(
                sourceIndex = idx,
                uriString = clip.uriString,
                mediaType = clip.mediaType,
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                cutStartInOutputMs = outputCursorMs,
                cutEndInOutputMs = outputCursorMs + actualDuration,
                deadAirRemovedMs = clip.deadAirTrimmedMs,
            )
            outputCursorMs += actualDuration
        }

        return DirectorCutPlan(
            vibe = vibe,
            beatGrid = beatGrid,
            segments = segments,
            totalDurationMs = outputCursorMs,
            totalDeadAirTrimmedMs = totalDeadAirMs,
        )
    }

    private fun snapDurationToBeat(
        desiredMs: Long,
        availableMs: Long,
        beatIntervalMs: Long,
        minClipMs: Long,
    ): Long {
        if (availableMs <= minClipMs) return availableMs
        val cappedDesired = min(desiredMs, availableMs)
        val beatCount = max(1L, (cappedDesired.toDouble() / beatIntervalMs.toDouble()).roundToInt().toLong())
        var snapped = beatCount * beatIntervalMs
        if (snapped > availableMs && beatCount > 1L) {
            snapped = (beatCount - 1L) * beatIntervalMs
        }
        return snapped.coerceIn(min(minClipMs, availableMs), availableMs)
    }
}
