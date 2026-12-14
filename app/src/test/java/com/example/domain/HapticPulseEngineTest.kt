package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class HapticPulseEngineTest {

    @Test
    fun `codec roundtrip preserves preset intensity pitch hold and sanitizes note`() {
        val original = HapticPulseMessage(
            preset = HapticPulsePreset.SHOCKWAVE,
            intensity = 0.87f,
            peakPitchHz = 264,
            holdDurationMs = 1120L,
            note = "Let's go | hype]",
        )
        val encoded = HapticPulseCodec.encode(original)
        assertTrue(encoded.startsWith("[MONO_PULSE:v1|shockwave|"))
        assertTrue(HapticPulseCodec.isHapticPulse(encoded))

        val decoded = HapticPulseCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(HapticPulsePreset.SHOCKWAVE, decoded!!.preset)
        assertEquals(0.87f, decoded.intensity, 0.01f)
        assertEquals(264, decoded.peakPitchHz)
        assertEquals(1120L, decoded.holdDurationMs)
        assertFalse(decoded.note.contains("|"))
        assertFalse(decoded.note.contains("]"))
        assertTrue(decoded.note.contains("Let's go"))
    }

    @Test
    fun `codec ignores plain messages and formats friendly preview`() {
        assertNull(HapticPulseCodec.decode("Hey, are you free tonight?"))
        assertFalse(HapticPulseCodec.isHapticPulse("Normal text"))
        assertEquals("Normal text", HapticPulseCodec.formatPreviewOrOriginal("Normal text"))

        val encoded = HapticPulseCodec.encode(
            HapticPulseMessage(
                preset = HapticPulsePreset.HEARTBEAT,
                intensity = 0.92f,
                note = "Miss you",
            ),
        )
        val preview = HapticPulseCodec.formatPreviewOrOriginal(encoded)
        assertEquals("Pulse: Heartbeat • Miss you", preview)
    }

    @Test
    fun `voice pitch analyzer estimates deep and excited vocal frequencies accurately`() {
        val sampleRate = VoicePitchAnalyzer.DEFAULT_SAMPLE_RATE_HZ
        val deepPcm = synthesizeSinePcm16(freqHz = 140.0, amplitude = 0.28, sampleRate = sampleRate, samples = 1024)
        val deepFrame = VoicePitchAnalyzer.analyzePcm16(deepPcm, sampleRateHz = sampleRate)
        assertTrue("Expected voice detected for 140Hz tone", deepFrame.isVoiceDetected)
        assertTrue(
            "Expected pitch near 140Hz, got ${deepFrame.pitchHz}",
            abs(deepFrame.pitchHz - 140f) < 6f,
        )
        assertEquals(OrbEmotionState.DEEP_SHOCKWAVE, deepFrame.emotion)

        val highPcm = synthesizeSinePcm16(freqHz = 320.0, amplitude = 0.30, sampleRate = sampleRate, samples = 1024)
        val highFrame = VoicePitchAnalyzer.analyzePcm16(highPcm, sampleRateHz = sampleRate)
        assertTrue("Expected voice detected for 320Hz tone", highFrame.isVoiceDetected)
        assertTrue(
            "Expected pitch near 320Hz, got ${highFrame.pitchHz}",
            abs(highFrame.pitchHz - 320f) < 10f,
        )
        assertEquals(OrbEmotionState.EUPHORIC_SPARK, highFrame.emotion)
    }

    @Test
    fun `voice pitch analyzer detects silence as calm aura`() {
        val silence = ShortArray(1024) { 0 }
        val frame = VoicePitchAnalyzer.analyzePcm16(silence)
        assertFalse(frame.isVoiceDetected)
        assertEquals(0f, frame.pitchHz, 0.001f)
        assertEquals(OrbEmotionState.CALM_AURA, frame.emotion)
    }

    @Test
    fun `all presets have matching waveform arrays and safe scaled amplitudes`() {
        for (preset in HapticPulsePreset.entries) {
            assertEquals(
                "Timings and amplitudes length must match for ${preset.name}",
                preset.waveformTimingsMs.size,
                preset.waveformAmplitudes.size,
            )
            assertTrue(preset.compositionSteps.isNotEmpty())
            val scaled = VoicePitchAnalyzer.scaleWaveformAmplitudes(preset.waveformAmplitudes, 0.5f)
            for (i in scaled.indices) {
                if (preset.waveformAmplitudes[i] == 0) {
                    assertEquals(0, scaled[i])
                } else {
                    assertTrue(scaled[i] in 1..255)
                }
            }
        }
    }

    private fun synthesizeSinePcm16(
        freqHz: Double,
        amplitude: Double,
        sampleRate: Int,
        samples: Int,
    ): ShortArray = ShortArray(samples) { i ->
        val sample = amplitude * sin(2.0 * PI * freqHz * i / sampleRate)
        (sample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
    }
}
