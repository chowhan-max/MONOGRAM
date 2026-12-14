package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class AiDirectorMathTest {

    @Test
    fun detectBeatsFromPcm_findsAccurateTempoAndTransientBeats() {
        val sampleRate = 16_000
        val bpm = 120 // 500ms per beat
        val durationSec = 6
        val samples = ShortArray(sampleRate * durationSec)
        val beatSamples = sampleRate * 60 / bpm

        for (i in samples.indices) {
            val beatOffset = i % beatSamples
            val env = exp(-beatOffset / (sampleRate * 0.035))
            val tone = sin(2.0 * PI * 90.0 * (i.toDouble() / sampleRate))
            samples[i] = (tone * env * 28_000.0).toInt().toShort()
        }

        val grid = AiDirectorBeatMath.detectBeatsFromPcm(
            samples = samples,
            sampleRateHz = sampleRate,
            fallbackBpm = 100,
            sourceLabel = "Test 120 BPM",
        )

        assertTrue("Expected detected beats >= 8, got ${grid.beatTimestampsMs.size}", grid.beatTimestampsMs.size >= 8)
        assertTrue("Expected BPM near 120, got ${grid.bpm}", grid.bpm in 114..126)
        assertEquals(48, grid.waveformPeaks.size)
    }

    @Test
    fun trimDeadAirFromActivityEnvelope_stripsSilentStartAndEnd() {
        // 10 windows over 10_000ms: silent first 2 slots (0..2s) and last 2 slots (8..10s)
        val envelope = floatArrayOf(0.02f, 0.04f, 0.72f, 0.95f, 0.88f, 0.61f, 0.80f, 0.65f, 0.03f, 0.01f)
        val (startMs, endMs) = AiDirectorBeatMath.trimDeadAirFromActivityEnvelope(
            activityScores = envelope,
            totalDurationMs = 10_000L,
            minKeepMs = 1_000L,
            activityThreshold = 0.2f,
        )

        assertTrue("Expected leading dead air trimmed (>0ms), got $startMs", startMs >= 500L)
        assertTrue("Expected trailing dead air trimmed (<10_000ms), got $endMs", endMs <= 9_500L)
        assertTrue("Expected retained active core >= 4_000ms", (endMs - startMs) >= 4_000L)
    }

    @Test
    fun buildBeatSyncedTimeline_alignsFiveClipsToBeatIntervals() {
        val grid = AiDirectorBeatMath.synthesizeFallbackBeatGrid(
            bpm = 120, // 500ms per beat
            durationMs = 20_000L,
            sourceLabel = "Midnight Sub",
        )
        val clips = (1..5).map { idx ->
            DirectorClipInput(
                uriString = "content://media/video/$idx",
                mediaType = MediaType.VIDEO,
                durationMs = 5_000L,
                activeStartMs = 600L,
                activeEndMs = 4_200L,
            )
        }

        val plan = AiDirectorBeatMath.buildBeatSyncedTimeline(
            clips = clips,
            beatGrid = grid,
            vibe = DirectorVibe.NEON_PULSE, // 2 beats = 1000ms target per cut
        )

        assertEquals(5, plan.segments.size)
        assertTrue(plan.totalDeadAirTrimmedMs > 0L)
        plan.segments.forEachIndexed { idx, seg ->
            assertTrue("Segment $idx should stay inside active start", seg.trimStartMs >= 600L)
            assertTrue("Segment $idx should stay inside active end", seg.trimEndMs <= 4_200L)
            assertEquals(1_000L, seg.clipDurationMs)
        }
        assertEquals(5_000L, plan.totalDurationMs)
    }
}
