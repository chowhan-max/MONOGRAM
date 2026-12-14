package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwarmAudioEngineTest {

    @Test
    fun ntpFourTimestampSync_recoversExactOffsetAndRejectsJitterOutliers() {
        // Host clock is +250 ms ahead of peer clock, symmetric 6 ms one-way flight time
        val s1 = SwarmClockSyncMath.computeSample(
            t1PeerTx = 1000L,
            t2HostRx = 1256L,
            t3HostTx = 1258L,
            t4PeerRx = 1014L,
        )
        assertEquals(12L, s1.rttMs)
        assertEquals(250L, s1.offsetMs)

        // Include a noisy Wi-Fi jitter outlier (high RTT = 180 ms, skewed offset)
        val samples = listOf(
            SwarmClockSample(rttMs = 10L, offsetMs = 249L),
            SwarmClockSample(rttMs = 12L, offsetMs = 250L),
            SwarmClockSample(rttMs = 14L, offsetMs = 251L),
            SwarmClockSample(rttMs = 180L, offsetMs = 410L),
            SwarmClockSample(rttMs = 220L, offsetMs = 90L),
        )
        val stable = SwarmClockSyncMath.estimateStableOffsetMs(samples)
        assertEquals(250L, stable)
    }

    @Test
    fun wireCodec_roundtripsAllSwarmPacketsCleanly() {
        val play = SwarmWirePacket.PlayCommand(
            trackId = SwarmTrackPreset.HYPER_DRIFT.id,
            customFileName = "rooftop_set.mp3",
            bpm = 134,
            startHostTimeMs = 998_123L,
            lightMode = SwarmLightMode.ROOM_WAVE,
            ledEnabled = true,
        )
        val decodedPlay = SwarmWireCodec.decode(SwarmWireCodec.encode(play))
        assertEquals(play, decodedPlay)

        val assign = SwarmWirePacket.AssignChannel(
            targetEndpointId = "ep_42",
            channel = SwarmSpeakerChannel.SURROUND_RIGHT,
            totalNodes = 5,
        )
        assertEquals(assign, SwarmWireCodec.decode(SwarmWireCodec.encode(assign)))

        val pong = SwarmWirePacket.Pong(seq = 7, t1PeerTx = 100L, t2HostRx = 310L, t3HostTx = 312L)
        assertEquals(pong, SwarmWireCodec.decode(SwarmWireCodec.encode(pong)))
    }

    @Test
    fun beatFrame_firesRoomWaveSequentiallyAcrossPhonesAndSynthesizesSpatialStems() {
        // At exact beat start (elapsed = 0 ms, 120 BPM => 500 ms/beat), phone #0 (CENTER_SUB) fires LED
        val f0 = SwarmClockSyncMath.computeBeatFrame(
            hostNowMs = 5_000L,
            playStartHostMs = 5_000L,
            bpm = 120,
            channel = SwarmSpeakerChannel.CENTER_SUB,
            totalNodes = 4,
            lightMode = SwarmLightMode.ROOM_WAVE,
        )
        assertTrue(f0.isPlaying)
        assertTrue(f0.shouldFireLed)

        // Phone #2 (FRONT_RIGHT, slot 2 of 4 -> offset 0.50 beat) should NOT fire at beatPhase=0,
        // and SHOULD fire at +250 ms (half beat later)
        val f2Early = SwarmClockSyncMath.computeBeatFrame(
            hostNowMs = 5_000L,
            playStartHostMs = 5_000L,
            bpm = 120,
            channel = SwarmSpeakerChannel.FRONT_RIGHT,
            totalNodes = 4,
            lightMode = SwarmLightMode.ROOM_WAVE,
        )
        assertFalse(f2Early.shouldFireLed)

        val f2OnWave = SwarmClockSyncMath.computeBeatFrame(
            hostNowMs = 5_255L,
            playStartHostMs = 5_000L,
            bpm = 120,
            channel = SwarmSpeakerChannel.FRONT_RIGHT,
            totalNodes = 4,
            lightMode = SwarmLightMode.ROOM_WAVE,
        )
        assertTrue(f2OnWave.shouldFireLed)

        // Verify procedural stereo PCM differs spatially between FRONT_LEFT and FRONT_RIGHT
        val leftStem = SwarmChannelSynthesizer.renderStereoChunk(0L, 512, SwarmTrackPreset.CYBER_PULSE, SwarmSpeakerChannel.FRONT_LEFT)
        val rightStem = SwarmChannelSynthesizer.renderStereoChunk(0L, 512, SwarmTrackPreset.CYBER_PULSE, SwarmSpeakerChannel.FRONT_RIGHT)
        assertNotNull(leftStem)
        assertEquals(1024, leftStem.size)
        assertTrue(leftStem.any { it != 0.toShort() })
        assertTrue(leftStem.indices.any { leftStem[it] != rightStem[it] })
    }
}
