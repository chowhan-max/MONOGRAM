package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class UltrasonicBeamCodecTest {

    @Test
    fun frameRoundtrip_compressesUuidAndRejectsCrcTampering() {
        val uuid = "550e8400-e29b-41d4-a716-446655440000"
        val payload = UltrasonicBeamPayload(
            type = UltrasonicBeamType.CHAT_KEY,
            targetId = uuid,
            label = "alex.mono",
            keyHint = "A9F2-4B1C-88D0",
        )
        val frame = UltrasonicBeamCodec.encodePayloadToFrame(payload)
        // Binary UUID compression keeps the frame compact (< 50 bytes)
        assertTrue("Expected compact frame, got ${frame.size}", frame.size < 50)

        val decoded = UltrasonicBeamCodec.decodeFrameToPayload(frame)
        assertNotNull(decoded)
        assertEquals(payload, decoded)

        // Flipping any byte must fail CRC-16 validation
        val corrupted = frame.copyOf()
        corrupted[frame.size / 2] = (corrupted[frame.size / 2].toInt() xor 0x10).toByte()
        assertNull(UltrasonicBeamCodec.decodeFrameToPayload(corrupted))
    }

    @Test
    fun acousticModemRoundtrip_18To20kHz_survivesLeadingSilenceAttenuationAndNoise() {
        val original = UltrasonicBeamPayload(
            type = UltrasonicBeamType.PROFILE,
            targetId = "123e4567-e89b-12d3-a456-426614174000",
            label = "maya_v",
            keyHint = "E2EE-7712",
        )
        val frame = UltrasonicBeamCodec.encodePayloadToFrame(original)
        val cleanPcm = UltrasonicBeamCodec.modulateToPcm16(
            frame = frame,
            band = UltrasonicBand.ULTRASONIC_18_20KHZ,
        )

        // Simulate real room capture: 180 ms leading silence + 0.35x attenuation + ambient voice & noise
        val leadSamples = 7_938
        val tailSamples = 4_410
        val captured = ShortArray(leadSamples + cleanPcm.size + tailSamples)
        val rng = Random(42)
        for (i in captured.indices) {
            // Add loud 440 Hz ambient speech + broadband white noise
            val speech = 3200.0 * sin(2.0 * PI * 440.0 * i / UltrasonicBeamCodec.SAMPLE_RATE_HZ)
            val noise = rng.nextDouble(-750.0, 750.0)
            val signal = if (i in leadSamples until (leadSamples + cleanPcm.size)) {
                cleanPcm[i - leadSamples].toDouble() * 0.35
            } else {
                0.0
            }
            captured[i] = (signal + speech + noise)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        val result = UltrasonicBeamCodec.demodulateFromPcm16(
            samples = captured,
            band = UltrasonicBand.ULTRASONIC_18_20KHZ,
        )
        assertNotNull("Expected successful ultrasonic decode", result)
        assertEquals(original, result!!.payload)
        assertTrue("Expected positive SNR, got ${result.snrDb}", result.snrDb > 3f)
    }

    @Test
    fun acousticModemRoundtrip_compat16To18kHz_decodesRoomInvite() {
        val invite = UltrasonicBeamPayload(
            type = UltrasonicBeamType.ROOM_INVITE,
            targetId = "99a1b2c3-d4e5-4f6a-8b7c-123456789abc",
            label = "Midnight Rooftop",
        )
        val frame = UltrasonicBeamCodec.encodePayloadToFrame(invite)
        val pcm = UltrasonicBeamCodec.modulateToPcm16(
            frame = frame,
            band = UltrasonicBand.COMPAT_16_18KHZ,
        )

        val decoded = UltrasonicBeamCodec.demodulateFromPcm16(
            samples = pcm,
            band = UltrasonicBand.COMPAT_16_18KHZ,
        )
        assertNotNull(decoded)
        assertEquals(invite, decoded!!.payload)
        assertEquals(UltrasonicBand.COMPAT_16_18KHZ, decoded.band)
    }

    @Test
    fun spectrumAnalyzer_peaksAtTransmittedUltrasonicTone() {
        val len = UltrasonicBeamCodec.SYMBOL_SAMPLES
        val toneHz = 18_850.0
        val pcm = ShortArray(len) { n ->
            (18_000.0 * sin(2.0 * PI * toneHz * n / UltrasonicBeamCodec.SAMPLE_RATE_HZ)).roundToInt().toShort()
        }
        val bars = UltrasonicBeamCodec.computeSpectrumBars(pcm, UltrasonicBand.ULTRASONIC_18_20KHZ, 20)
        assertEquals(20, bars.size)
        val peakIdx = bars.indices.maxByOrNull { bars[it] } ?: -1
        // 18.85 kHz sits cleanly in the middle of [17.9 kHz .. 20.0 kHz] (around bins 7..11)
        assertTrue("Expected peak near center bin, got $peakIdx", peakIdx in 6..12)
        assertTrue("Expected strong peak energy, got ${bars[peakIdx]}", bars[peakIdx] > 0.85f)
    }
}
