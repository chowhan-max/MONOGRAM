package com.example.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SwarmRole {
    IDLE,
    HOST,
    PEER,
}

enum class SwarmLightMode(val label: String) {
    BEAT_PULSE("Beat Pulse"),
    ROOM_WAVE("Room Wave"),
    STROBE_SYNC("Strobe Sync");

    companion object {
        fun fromNameOrDefault(raw: String?): SwarmLightMode =
            entries.firstOrNull { it.name == raw } ?: ROOM_WAVE
    }
}

/**
 * Spatial speaker channels for 1–10 linked Android devices in a single room.
 */
enum class SwarmSpeakerChannel(
    val shortCode: String,
    val displayName: String,
    val stageX: Float, // -1f (left) .. +1f (right)
    val stageY: Float, // -1f (front) .. +1f (rear)
    val panLeft: Float,
    val panRight: Float,
    val waveOrderIndex: Int,
) {
    CENTER_SUB("SUB", "Center Sub", 0.0f, -0.78f, 1.0f, 1.0f, 0),
    FRONT_LEFT("FL", "Front Left", -0.75f, -0.58f, 1.0f, 0.25f, 1),
    FRONT_RIGHT("FR", "Front Right", 0.75f, -0.58f, 0.25f, 1.0f, 2),
    SURROUND_LEFT("SL", "Surround Left", -0.92f, 0.05f, 1.0f, 0.15f, 3),
    SURROUND_RIGHT("SR", "Surround Right", 0.92f, 0.05f, 0.15f, 1.0f, 4),
    REAR_LEFT("RL", "Rear Left", -0.68f, 0.68f, 0.90f, 0.30f, 5),
    REAR_RIGHT("RR", "Rear Right", 0.68f, 0.68f, 0.30f, 0.90f, 6),
    HEIGHT_LEFT("HL", "Height Left", -0.40f, -0.10f, 0.85f, 0.45f, 7),
    HEIGHT_RIGHT("HR", "Height Right", 0.40f, -0.10f, 0.45f, 0.85f, 8),
    AMBIENT_PULSE("AMB", "Center Ambient", 0.0f, 0.42f, 0.80f, 0.80f, 9);

    companion object {
        fun forSlotIndex(index: Int): SwarmSpeakerChannel =
            entries[index.coerceAtLeast(0) % entries.size]

        fun fromNameOrDefault(raw: String?): SwarmSpeakerChannel =
            entries.firstOrNull { it.name == raw } ?: CENTER_SUB
    }
}

enum class SwarmTrackPreset(
    val id: String,
    val title: String,
    val genre: String,
    val bpm: Int,
    val rootFreqHz: Double,
    val accentHex: Long,
) {
    CYBER_PULSE("cyber_pulse", "Cyber Pulse", "AMOLED Deep House", 124, 55.0, 0xFF38BDF8L),
    LIQUID_HORIZON("liquid_horizon", "Liquid Horizon", "Glass Progressive", 116, 65.41, 0xFFA78BFAL),
    HYPER_DRIFT("hyper_drift", "Hyper Drift", "Spatial Sub D&B", 134, 49.0, 0xFF10B981L);

    companion object {
        fun fromId(id: String?): SwarmTrackPreset =
            entries.firstOrNull { it.id == id } ?: CYBER_PULSE
    }
}

data class SwarmPeerNode(
    val endpointId: String,
    val handle: String,
    val channel: SwarmSpeakerChannel,
    val rttMs: Long = 0L,
    val clockOffsetMs: Long = 0L,
    val isLocalSelf: Boolean = false,
)

data class SwarmBeatFrame(
    val isPlaying: Boolean = false,
    val beatIndex: Long = 0L,
    val barBeat: Int = 0,          // 0..3
    val beatPhase: Float = 0f,     // 0f..1f within current beat
    val waveIntensity: Float = 0f, // 0f..1f synchronized visual energy
    val shouldFireLed: Boolean = false,
    val hostTrackPositionMs: Long = 0L,
)

data class SwarmClockSample(
    val rttMs: Long,
    val offsetMs: Long, // hostTime - peerTime
)

/**
 * Cristian / NTP 4-timestamp millisecond clock synchronization + beat phase engine.
 */
object SwarmClockSyncMath {

    /**
     * Given NTP 4 timestamps:
     * - [t1PeerTx]: peer elapsedRealtime when PING was sent
     * - [t2HostRx]: host elapsedRealtime when PING arrived
     * - [t3HostTx]: host elapsedRealtime when PONG was sent
     * - [t4PeerRx]: peer elapsedRealtime when PONG arrived
     */
    fun computeSample(
        t1PeerTx: Long,
        t2HostRx: Long,
        t3HostTx: Long,
        t4PeerRx: Long,
    ): SwarmClockSample {
        val rtt = ((t4PeerRx - t1PeerTx) - (t3HostTx - t2HostRx)).coerceAtLeast(0L)
        val offset = ((t2HostRx - t1PeerTx) + (t3HostTx - t4PeerRx)) / 2L
        return SwarmClockSample(rttMs = rtt, offsetMs = offset)
    }

    /**
     * Filters jitter spikes by taking the lowest-RTT half of recent samples and computing
     * the median offset. Gives sub-5ms accuracy over local Wi-Fi Direct / Nearby links.
     */
    fun estimateStableOffsetMs(samples: List<SwarmClockSample>): Long {
        if (samples.isEmpty()) return 0L
        if (samples.size == 1) return samples.first().offsetMs
        val bestHalfCount = ((samples.size + 1) / 2).coerceAtLeast(1)
        val bestByRtt = samples.sortedBy { it.rttMs }.take(bestHalfCount)
        val sortedOffsets = bestByRtt.map { it.offsetMs }.sorted()
        val mid = sortedOffsets.size / 2
        return if (sortedOffsets.size % 2 == 1) {
            sortedOffsets[mid]
        } else {
            (sortedOffsets[mid - 1] + sortedOffsets[mid]) / 2L
        }
    }

    /**
     * Computes deterministic beat phase, AMOLED liquid-glass wave intensity, and Camera LED
     * strobe trigger for a specific device's [channel] at synchronized [hostNowMs].
     */
    fun computeBeatFrame(
        hostNowMs: Long,
        playStartHostMs: Long,
        bpm: Int,
        channel: SwarmSpeakerChannel,
        totalNodes: Int,
        lightMode: SwarmLightMode,
    ): SwarmBeatFrame {
        val elapsedMs = hostNowMs - playStartHostMs
        if (elapsedMs < 0L || bpm <= 0) {
            return SwarmBeatFrame(isPlaying = false, hostTrackPositionMs = elapsedMs.coerceAtLeast(0L))
        }
        val beatDurationMs = 60_000.0 / bpm.toDouble()
        val exactBeats = elapsedMs.toDouble() / beatDurationMs
        val beatIndex = exactBeats.toLong()
        val beatPhase = (exactBeats - beatIndex.toDouble()).toFloat().coerceIn(0f, 0.9999f)
        val barBeat = (beatIndex % 4L).toInt()

        val nodeCount = totalNodes.coerceAtLeast(1)
        val channelSlot = channel.waveOrderIndex % nodeCount
        val slotPhaseOffset = channelSlot.toFloat() / nodeCount.toFloat()

        val waveIntensity: Float
        val shouldFireLed: Boolean
        when (lightMode) {
            SwarmLightMode.BEAT_PULSE -> {
                // Sharp kick attack decaying smoothly across the beat
                waveIntensity = exp(-beatPhase.toDouble() * 4.8).toFloat().coerceIn(0.05f, 1f)
                shouldFireLed = beatPhase < 0.13f
            }
            SwarmLightMode.ROOM_WAVE -> {
                // Sweeps light + LED pulse sequentially around the phones in the room!
                val localPhase = ((beatPhase - slotPhaseOffset) + 1f) % 1f
                waveIntensity = exp(-localPhase.toDouble() * 5.2).toFloat().coerceIn(0.06f, 1f)
                shouldFireLed = localPhase < 0.15f
            }
            SwarmLightMode.STROBE_SYNC -> {
                // Double-time 8th-note strobe locked across every phone simultaneously
                val eighthPhase = (beatPhase * 2f) % 1f
                waveIntensity = if (eighthPhase < 0.35f) 1f else 0.12f
                shouldFireLed = eighthPhase < 0.22f
            }
        }

        return SwarmBeatFrame(
            isPlaying = true,
            beatIndex = beatIndex,
            barBeat = barBeat,
            beatPhase = beatPhase,
            waveIntensity = waveIntensity,
            shouldFireLed = shouldFireLed,
            hostTrackPositionMs = elapsedMs,
        )
    }
}

sealed class SwarmWirePacket {
    data class Ping(val seq: Int, val t1PeerTx: Long) : SwarmWirePacket()
    data class Pong(val seq: Int, val t1PeerTx: Long, val t2HostRx: Long, val t3HostTx: Long) : SwarmWirePacket()
    data class AssignChannel(
        val targetEndpointId: String,
        val channel: SwarmSpeakerChannel,
        val totalNodes: Int,
    ) : SwarmWirePacket()
    data class PlayCommand(
        val trackId: String,
        val customFileName: String,
        val bpm: Int,
        val startHostTimeMs: Long,
        val lightMode: SwarmLightMode,
        val ledEnabled: Boolean,
    ) : SwarmWirePacket()
    data object StopCommand : SwarmWirePacket()
}

object SwarmWireCodec {
    fun encode(packet: SwarmWirePacket): ByteArray {
        val raw = when (packet) {
            is SwarmWirePacket.Ping -> "PING|${packet.seq}|${packet.t1PeerTx}"
            is SwarmWirePacket.Pong -> "PONG|${packet.seq}|${packet.t1PeerTx}|${packet.t2HostRx}|${packet.t3HostTx}"
            is SwarmWirePacket.AssignChannel -> "ASSIGN|${packet.targetEndpointId}|${packet.channel.name}|${packet.totalNodes}"
            is SwarmWirePacket.PlayCommand -> {
                val safeFile = packet.customFileName.replace("|", "_")
                "PLAY|${packet.trackId}|$safeFile|${packet.bpm}|${packet.startHostTimeMs}|${packet.lightMode.name}|${if (packet.ledEnabled) 1 else 0}"
            }
            SwarmWirePacket.StopCommand -> "STOP"
        }
        return raw.toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): SwarmWirePacket? {
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return null
        val parts = text.split("|")
        return when (parts.firstOrNull()) {
            "PING" -> {
                if (parts.size < 3) return null
                SwarmWirePacket.Ping(
                    seq = parts[1].toIntOrNull() ?: return null,
                    t1PeerTx = parts[2].toLongOrNull() ?: return null,
                )
            }
            "PONG" -> {
                if (parts.size < 5) return null
                SwarmWirePacket.Pong(
                    seq = parts[1].toIntOrNull() ?: return null,
                    t1PeerTx = parts[2].toLongOrNull() ?: return null,
                    t2HostRx = parts[3].toLongOrNull() ?: return null,
                    t3HostTx = parts[4].toLongOrNull() ?: return null,
                )
            }
            "ASSIGN" -> {
                if (parts.size < 4) return null
                SwarmWirePacket.AssignChannel(
                    targetEndpointId = parts[1],
                    channel = SwarmSpeakerChannel.fromNameOrDefault(parts[2]),
                    totalNodes = parts[3].toIntOrNull()?.coerceIn(1, 10) ?: 1,
                )
            }
            "PLAY" -> {
                if (parts.size < 7) return null
                SwarmWirePacket.PlayCommand(
                    trackId = parts[1],
                    customFileName = parts[2],
                    bpm = parts[3].toIntOrNull()?.coerceIn(60, 200) ?: 124,
                    startHostTimeMs = parts[4].toLongOrNull() ?: return null,
                    lightMode = SwarmLightMode.fromNameOrDefault(parts[5]),
                    ledEnabled = parts[6] == "1",
                )
            }
            "STOP" -> SwarmWirePacket.StopCommand
            else -> null
        }
    }
}

/**
 * Sample-accurate procedural spatial stem synthesizer (44.1 kHz stereo PCM16).
 * Each phone renders a channel-tailored stem (Sub/Kick, Front L/R Melodic Synth,
 * Surround L/R Shimmer/Hats, Rear/Height Atmos) locked directly to synchronized host time.
 */
object SwarmChannelSynthesizer {
    const val SAMPLE_RATE = 44_100

    private val MINOR_ARP_SEMITONES = intArrayOf(0, 3, 7, 10, 12, 10, 7, 3)

    fun renderStereoChunk(
        startSampleIndex: Long,
        frameCount: Int,
        preset: SwarmTrackPreset,
        channel: SwarmSpeakerChannel,
    ): ShortArray {
        val out = ShortArray(frameCount * 2)
        val samplesPerBeat = (SAMPLE_RATE * 60.0) / preset.bpm.toDouble()
        val root = preset.rootFreqHz

        val subWeight = when (channel) {
            SwarmSpeakerChannel.CENTER_SUB -> 1.0
            SwarmSpeakerChannel.FRONT_LEFT, SwarmSpeakerChannel.FRONT_RIGHT -> 0.55
            SwarmSpeakerChannel.REAR_LEFT, SwarmSpeakerChannel.REAR_RIGHT -> 0.45
            else -> 0.25
        }
        val leadWeight = when (channel) {
            SwarmSpeakerChannel.FRONT_LEFT, SwarmSpeakerChannel.FRONT_RIGHT -> 0.85
            SwarmSpeakerChannel.HEIGHT_LEFT, SwarmSpeakerChannel.HEIGHT_RIGHT -> 0.78
            SwarmSpeakerChannel.CENTER_SUB -> 0.40
            else -> 0.50
        }
        val hatWeight = when (channel) {
            SwarmSpeakerChannel.SURROUND_LEFT, SwarmSpeakerChannel.SURROUND_RIGHT -> 0.82
            SwarmSpeakerChannel.AMBIENT_PULSE, SwarmSpeakerChannel.REAR_LEFT, SwarmSpeakerChannel.REAR_RIGHT -> 0.65
            else -> 0.30
        }
        val detuneMul = if (channel.stageX < 0f) 0.9965 else if (channel.stageX > 0f) 1.0035 else 1.0

        for (i in 0 until frameCount) {
            val sIdx = startSampleIndex + i
            val tSec = sIdx.toDouble() / SAMPLE_RATE.toDouble()
            val beatPos = sIdx.toDouble() / samplesPerBeat
            val beatNum = beatPos.toLong()
            val beatFrac = beatPos - beatNum.toDouble()
            val eighthFrac = (beatPos * 2.0) % 1.0
            val sixteenthIdx = (beatPos * 4.0).toLong()
            val sixteenthFrac = (beatPos * 4.0) % 1.0

            // 1. Punchy pitch-dropped Kick + Sub Bass
            val kickEnv = exp(-beatFrac * 9.5)
            val kickFreq = 44.0 + 110.0 * exp(-beatFrac * 22.0)
            val kick = sin(2.0 * PI * kickFreq * (beatFrac * samplesPerBeat / SAMPLE_RATE)) * kickEnv
            val bassNote = root * 2.0.pow((if ((beatNum / 4L) % 2L == 0L) 0 else 5) / 12.0)
            val bass = sin(2.0 * PI * bassNote * tSec) * (0.45 + 0.35 * exp(-eighthFrac * 4.0))

            // 2. Spatial Melodic Liquid-Glass Arpeggio
            val semi = MINOR_ARP_SEMITONES[(sixteenthIdx % MINOR_ARP_SEMITONES.size).toInt()]
            val arpFreq = root * 4.0 * 2.0.pow(semi / 12.0) * detuneMul
            val arpEnv = exp(-sixteenthFrac * 6.5)
            val arp = (sin(2.0 * PI * arpFreq * tSec) + 0.35 * sin(2.0 * PI * arpFreq * 2.0 * tSec)) * arpEnv * 0.48

            // 3. Off-beat Crisp Hi-Hat / Rim Percussion (deterministic hash noise)
            val offBeat = ((beatPos + 0.5) % 1.0)
            val hatEnv = exp(-offBeat * 28.0)
            val hashNoise = ((((sIdx * 1103515245L + 12345L) ushr 16) and 0x7FFF).toDouble() / 16384.0) - 1.0
            val hat = hashNoise * hatEnv * 0.35

            val monoMix = (kick * 0.65 + bass * 0.40) * subWeight + arp * leadWeight + hat * hatWeight
            val left = (monoMix * channel.panLeft).coerceIn(-0.95, 0.95)
            val right = (monoMix * channel.panRight).coerceIn(-0.95, 0.95)

            out[i * 2] = (left * Short.MAX_VALUE * 0.85).roundToInt().toShort()
            out[i * 2 + 1] = (right * Short.MAX_VALUE * 0.85).roundToInt().toShort()
        }
        return out
    }
}
