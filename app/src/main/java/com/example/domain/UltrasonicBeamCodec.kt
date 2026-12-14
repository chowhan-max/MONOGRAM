package com.example.domain

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class UltrasonicBeamType(val wireCode: Byte) {
    PROFILE(1),
    CHAT_KEY(2),
    ROOM_INVITE(3),
    SILENT_DROP(4);

    companion object {
        fun fromWire(code: Byte): UltrasonicBeamType =
            entries.firstOrNull { it.wireCode == code } ?: PROFILE
    }
}

enum class UltrasonicBand(
    val label: String,
    val rangeLabel: String,
    val syncStartHz: Double,
    val syncLockHz: Double,
    val bankABaseHz: Double,
    val bankBBaseHz: Double,
    val toneStepHz: Double,
) {
    ULTRASONIC_18_20KHZ(
        label = "Silent 18–20 kHz",
        rangeLabel = "18.0 – 19.9 kHz",
        syncStartHz = 18_000.0,
        syncLockHz = 19_850.0,
        bankABaseHz = 18_150.0,
        bankBBaseHz = 19_050.0,
        toneStepHz = 100.0,
    ),
    COMPAT_16_18KHZ(
        label = "Extended 16–18 kHz",
        rangeLabel = "16.0 – 17.9 kHz",
        syncStartHz = 16_000.0,
        syncLockHz = 17_850.0,
        bankABaseHz = 16_150.0,
        bankBBaseHz = 17_050.0,
        toneStepHz = 100.0,
    );

    fun frequencyForSymbol(bankB: Boolean, symbolIndex: Int): Double {
        val clamped = symbolIndex.coerceIn(0, 7)
        val base = if (bankB) bankBBaseHz else bankABaseHz
        return base + clamped * toneStepHz
    }
}

data class UltrasonicBeamPayload(
    val type: UltrasonicBeamType,
    val targetId: String,
    val label: String,
    val keyHint: String = "",
) {
    fun toHandshakePayload(): HandshakePayload? {
        val hsType = when (type) {
            UltrasonicBeamType.PROFILE -> HandshakeType.PROFILE
            UltrasonicBeamType.CHAT_KEY -> HandshakeType.CHAT
            UltrasonicBeamType.ROOM_INVITE -> HandshakeType.GROUP_DROP
            UltrasonicBeamType.SILENT_DROP -> return null
        }
        val expires = if (hsType == HandshakeType.GROUP_DROP) {
            System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        } else {
            null
        }
        return HandshakePayload(
            type = hsType,
            targetId = targetId,
            label = label,
            expiresAtMs = expires,
            publicKeyB64 = keyHint.takeIf { it.length >= 32 },
        )
    }
}

data class UltrasonicDecodeResult(
    val payload: UltrasonicBeamPayload,
    val frameByteCount: Int,
    val snrDb: Float,
    val band: UltrasonicBand,
    val decodedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Pure Kotlin near-ultrasonic acoustic modem (Dual-Bank 8-FSK, 44.1 kHz PCM16).
 *
 * Design highlights for real-world smartphone air gaps:
 * - Uses single-tone frequency modulation (no simultaneous dual-tones) to eliminate
 *   intermodulation difference tones that cause audible buzz on micro-speakers.
 * - Alternates every consecutive 3-bit symbol between Bank A (18.15–18.85 kHz) and
 *   Bank B (19.05–19.75 kHz), creating a self-clocking transition on every symbol even
 *   across repeated zero bytes and mitigating room reverberation/echo overlap.
 * - Applies a 5 ms raised-cosine (Hann) taper to each symbol edge so transitions produce
 *   zero audible speaker clicks.
 * - Compresses standard 36-char UUIDs into 16 binary bytes and guards every frame with
 *   CRC-16/CCITT so background noise never produces false positives.
 */
object UltrasonicBeamCodec {
    const val SAMPLE_RATE_HZ: Int = 44_100
    const val SYMBOL_SAMPLES: Int = 1_146 // ~26.0 ms per 3-bit symbol (~115 bps)
    private const val RAMP_SAMPLES: Int = 220 // ~5.0 ms smooth Hann ramp
    private const val MAGIC_BYTE: Byte = 0xB7.toByte()
    private const val FLAG_BINARY_UUID: Int = 0x01
    private const val MAX_PAYLOAD_BYTES: Int = 96
    private const val PREAMBLE_SYMBOLS: Int = 4 // START, START, LOCK, START

    fun encodePayloadToFrame(payload: UltrasonicBeamPayload): ByteArray {
        val trimmedId = payload.targetId.trim()
        val parsedUuid = runCatching { UUID.fromString(trimmedId) }.getOrNull()
        val idBytes = if (parsedUuid != null) {
            ByteBuffer.allocate(16)
                .putLong(parsedUuid.mostSignificantBits)
                .putLong(parsedUuid.leastSignificantBits)
                .array()
        } else {
            trimmedId.toByteArray(StandardCharsets.UTF_8).copyOfRange(
                0,
                min(trimmedId.toByteArray(StandardCharsets.UTF_8).size, 32),
            )
        }
        val labelBytes = payload.label.trim().toByteArray(StandardCharsets.UTF_8).let {
            if (it.size > 24) it.copyOf(24) else it
        }
        val keyBytes = payload.keyHint.trim().toByteArray(StandardCharsets.UTF_8).let {
            if (it.size > 32) it.copyOf(32) else it
        }

        val flags = if (parsedUuid != null) FLAG_BINARY_UUID else 0
        val bodySize = 1 + 1 + idBytes.size + 1 + labelBytes.size + 1 + keyBytes.size
        require(bodySize <= MAX_PAYLOAD_BYTES) { "Ultrasonic beam payload exceeds $MAX_PAYLOAD_BYTES bytes." }

        val frame = ByteArray(3 + bodySize + 2)
        var pos = 0
        frame[pos++] = MAGIC_BYTE
        frame[pos++] = payload.type.wireCode
        frame[pos++] = bodySize.toByte()
        frame[pos++] = flags.toByte()
        frame[pos++] = idBytes.size.toByte()
        System.arraycopy(idBytes, 0, frame, pos, idBytes.size)
        pos += idBytes.size
        frame[pos++] = labelBytes.size.toByte()
        System.arraycopy(labelBytes, 0, frame, pos, labelBytes.size)
        pos += labelBytes.size
        frame[pos++] = keyBytes.size.toByte()
        System.arraycopy(keyBytes, 0, frame, pos, keyBytes.size)
        pos += keyBytes.size

        val crc = crc16Ccitt(frame, 0, pos)
        frame[pos++] = ((crc ushr 8) and 0xFF).toByte()
        frame[pos] = (crc and 0xFF).toByte()
        return frame
    }

    fun decodeFrameToPayload(frame: ByteArray): UltrasonicBeamPayload? {
        if (frame.size < 9) return null
        if (frame[0] != MAGIC_BYTE) return null
        val type = UltrasonicBeamType.fromWire(frame[1])
        val bodySize = frame[2].toInt() and 0xFF
        if (bodySize < 4 || bodySize > MAX_PAYLOAD_BYTES) return null
        val expectedLength = 3 + bodySize + 2
        if (frame.size < expectedLength) return null

        val computedCrc = crc16Ccitt(frame, 0, 3 + bodySize)
        val wireCrc = ((frame[3 + bodySize].toInt() and 0xFF) shl 8) or
            (frame[3 + bodySize + 1].toInt() and 0xFF)
        if (computedCrc != wireCrc) return null

        var pos = 3
        val end = 3 + bodySize
        val flags = frame[pos++].toInt() and 0xFF
        val idLen = frame[pos++].toInt() and 0xFF
        if (pos + idLen > end) return null
        val targetId = if ((flags and FLAG_BINARY_UUID) != 0 && idLen == 16) {
            val bb = ByteBuffer.wrap(frame, pos, 16)
            UUID(bb.long, bb.long).toString()
        } else {
            String(frame, pos, idLen, StandardCharsets.UTF_8)
        }
        pos += idLen

        if (pos >= end) return null
        val labelLen = frame[pos++].toInt() and 0xFF
        if (pos + labelLen > end) return null
        val label = String(frame, pos, labelLen, StandardCharsets.UTF_8)
        pos += labelLen

        if (pos >= end) return null
        val keyLen = frame[pos++].toInt() and 0xFF
        if (pos + keyLen > end) return null
        val keyHint = String(frame, pos, keyLen, StandardCharsets.UTF_8)

        return UltrasonicBeamPayload(
            type = type,
            targetId = targetId,
            label = label,
            keyHint = keyHint,
        )
    }

    fun estimateTransmissionSeconds(payload: UltrasonicBeamPayload): Float {
        val frame = encodePayloadToFrame(payload)
        val totalSymbols = PREAMBLE_SYMBOLS + bytesToThreeBitSymbols(frame).size + 2
        return (totalSymbols * SYMBOL_SAMPLES).toFloat() / SAMPLE_RATE_HZ.toFloat()
    }

    /**
     * Modulates a framed byte array into a click-free 16-bit mono PCM waveform at 44.1 kHz.
     */
    fun modulateToPcm16(
        frame: ByteArray,
        band: UltrasonicBand = UltrasonicBand.ULTRASONIC_18_20KHZ,
        amplitude: Double = 0.82,
    ): ShortArray {
        val dataSymbols = bytesToThreeBitSymbols(frame)
        val leadSilence = SYMBOL_SAMPLES
        val tailSilence = SYMBOL_SAMPLES
        val totalSymbols = PREAMBLE_SYMBOLS + dataSymbols.size
        val output = ShortArray(leadSilence + totalSymbols * SYMBOL_SAMPLES + tailSilence)

        val toneFreqs = DoubleArray(totalSymbols)
        toneFreqs[0] = band.syncStartHz
        toneFreqs[1] = band.syncStartHz
        toneFreqs[2] = band.syncLockHz
        toneFreqs[3] = band.syncStartHz
        for (i in dataSymbols.indices) {
            toneFreqs[PREAMBLE_SYMBOLS + i] = band.frequencyForSymbol(
                bankB = (i and 1) == 1,
                symbolIndex = dataSymbols[i],
            )
        }

        val scale = (Short.MAX_VALUE * amplitude.coerceIn(0.1, 0.95))
        var cursor = leadSilence
        for (s in toneFreqs.indices) {
            val freq = toneFreqs[s]
            val omega = 2.0 * PI * freq / SAMPLE_RATE_HZ.toDouble()
            for (n in 0 until SYMBOL_SAMPLES) {
                val env = symbolEnvelope(n)
                val sample = sin(omega * n) * env * scale
                output[cursor + n] = sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            cursor += SYMBOL_SAMPLES
        }
        return output
    }

    /**
     * Scans a PCM16 audio capture buffer for a valid Monogram Silent Beam preamble,
     * aligns to symbol boundaries, demodulates alternating Bank A/B 8-FSK symbols,
     * and validates the CRC-16 checksum.
     */
    fun demodulateFromPcm16(
        samples: ShortArray,
        band: UltrasonicBand = UltrasonicBand.ULTRASONIC_18_20KHZ,
    ): UltrasonicDecodeResult? {
        val minNeeded = (PREAMBLE_SYMBOLS + 24) * SYMBOL_SAMPLES
        if (samples.size < minNeeded) return null

        val hop = SYMBOL_SAMPLES / 4 // 6.5 ms coarse scan step
        val maxStart = samples.size - minNeeded
        val candidates = ArrayList<Pair<Int, Double>>()

        var offset = 0
        while (offset <= maxStart) {
            val score = preambleScore(samples, offset, band)
            if (score > 4.2) {
                candidates.add(offset to score)
                // Keep strongest local peak within one symbol window
                offset += SYMBOL_SAMPLES / 2
            } else {
                offset += hop
            }
        }

        if (candidates.isEmpty()) return null
        // Sort strongest preamble detections first
        candidates.sortByDescending { it.second }

        val topCandidates = candidates.take(6)
        for ((coarseOffset, _) in topCandidates) {
            // Fine-align around coarse peak in 3 ms steps
            var bestOffset = coarseOffset
            var bestScore = preambleScore(samples, coarseOffset, band)
            val fineStep = SYMBOL_SAMPLES / 10
            var delta = -SYMBOL_SAMPLES / 2
            while (delta <= SYMBOL_SAMPLES / 2) {
                val probe = coarseOffset + delta
                if (probe in 0..maxStart) {
                    val sc = preambleScore(samples, probe, band)
                    if (sc > bestScore) {
                        bestScore = sc
                        bestOffset = probe
                    }
                }
                delta += fineStep
            }

            val decoded = tryDecodeAtOffset(samples, bestOffset, band)
            if (decoded != null) return decoded
        }

        return null
    }

    /**
     * Computes normalized [0f..1f] Goertzel energy bars across the target ultrasonic band
     * for live acoustic spectrum visualization.
     */
    fun computeSpectrumBars(
        samples: ShortArray,
        band: UltrasonicBand = UltrasonicBand.ULTRASONIC_18_20KHZ,
        barCount: Int = 20,
    ): List<Float> {
        if (samples.size < 256 || barCount <= 0) return List(barCount.coerceAtLeast(1)) { 0f }
        val windowLen = min(samples.size, SYMBOL_SAMPLES)
        val start = samples.size - windowLen
        val startHz = band.syncStartHz - 100.0
        val endHz = band.syncLockHz + 150.0
        val stepHz = (endHz - startHz) / (barCount - 1).coerceAtLeast(1)

        val raw = FloatArray(barCount)
        var maxMag = 1e-6
        for (i in 0 until barCount) {
            val freq = startHz + i * stepHz
            val mag = goertzelMagnitude(samples, start, windowLen, freq)
            raw[i] = mag.toFloat()
            if (mag > maxMag) maxMag = mag
        }

        // Convert to visually responsive normalized height with soft noise floor
        val ref = max(maxMag, 650.0)
        return List(barCount) { idx ->
            val ratio = (raw[idx] / ref.toFloat()).coerceIn(0f, 1f)
            if (ratio < 0.04f) 0.04f else ratio
        }
    }

    /**
     * Quick scalar carrier activity metric [0f..1f] in the ultrasonic band.
     */
    fun measureUltrasonicActivity(
        samples: ShortArray,
        band: UltrasonicBand = UltrasonicBand.ULTRASONIC_18_20KHZ,
    ): Float {
        if (samples.size < 512) return 0f
        val windowLen = min(samples.size, SYMBOL_SAMPLES)
        val start = samples.size - windowLen
        val syncE = goertzelMagnitude(samples, start, windowLen, band.syncStartHz)
        val lockE = goertzelMagnitude(samples, start, windowLen, band.syncLockHz)
        val midE = goertzelMagnitude(samples, start, windowLen, band.bankABaseHz + 300.0)
        val peak = max(syncE, max(lockE, midE))
        return (peak / 3_500.0).toFloat().coerceIn(0f, 1f)
    }

    private fun tryDecodeAtOffset(
        samples: ShortArray,
        preambleStart: Int,
        band: UltrasonicBand,
    ): UltrasonicDecodeResult? {
        val dataStart = preambleStart + PREAMBLE_SYMBOLS * SYMBOL_SAMPLES
        // First 3 bytes = 24 bits = 8 symbols (magic, type, bodySize)
        if (dataStart + 8 * SYMBOL_SAMPLES > samples.size) return null

        val headerSymbols = IntArray(8)
        var snrRatioSum = 0.0
        for (i in 0 until 8) {
            val (sym, ratio) = decodeSymbol(
                samples = samples,
                offset = dataStart + i * SYMBOL_SAMPLES,
                band = band,
                bankB = (i and 1) == 1,
            )
            headerSymbols[i] = sym
            snrRatioSum += ratio
        }

        val headerBytes = threeBitSymbolsToBytes(headerSymbols, 3)
        if (headerBytes[0] != MAGIC_BYTE) return null
        val bodySize = headerBytes[2].toInt() and 0xFF
        if (bodySize < 4 || bodySize > MAX_PAYLOAD_BYTES) return null

        val totalFrameBytes = 3 + bodySize + 2
        val totalSymbols = (totalFrameBytes * 8 + 2) / 3
        if (dataStart + totalSymbols * SYMBOL_SAMPLES > samples.size) return null

        val allSymbols = IntArray(totalSymbols)
        System.arraycopy(headerSymbols, 0, allSymbols, 0, 8)
        for (i in 8 until totalSymbols) {
            val (sym, ratio) = decodeSymbol(
                samples = samples,
                offset = dataStart + i * SYMBOL_SAMPLES,
                band = band,
                bankB = (i and 1) == 1,
            )
            allSymbols[i] = sym
            snrRatioSum += ratio
        }

        val frame = threeBitSymbolsToBytes(allSymbols, totalFrameBytes)
        val payload = decodeFrameToPayload(frame) ?: return null
        val avgRatio = (snrRatioSum / totalSymbols.toDouble()).coerceAtLeast(1.0)
        val snrDb = (20.0 * ln(avgRatio) / ln(10.0)).toFloat().coerceIn(0f, 48f)

        return UltrasonicDecodeResult(
            payload = payload,
            frameByteCount = totalFrameBytes,
            snrDb = snrDb,
            band = band,
        )
    }

    private fun preambleScore(
        samples: ShortArray,
        offset: Int,
        band: UltrasonicBand,
    ): Double {
        val s0 = goertzelMagnitude(samples, offset, SYMBOL_SAMPLES, band.syncStartHz)
        val s1 = goertzelMagnitude(samples, offset + SYMBOL_SAMPLES, SYMBOL_SAMPLES, band.syncStartHz)
        val s2 = goertzelMagnitude(samples, offset + 2 * SYMBOL_SAMPLES, SYMBOL_SAMPLES, band.syncLockHz)
        val s3 = goertzelMagnitude(samples, offset + 3 * SYMBOL_SAMPLES, SYMBOL_SAMPLES, band.syncStartHz)

        val signal = (s0 + s1 + s2 + s3) * 0.25
        if (signal < 120.0) return 0.0

        // Compare against cross-tones in the same slots to reject broadband noise spikes
        val n0 = goertzelMagnitude(samples, offset, SYMBOL_SAMPLES, band.syncLockHz)
        val n2 = goertzelMagnitude(samples, offset + 2 * SYMBOL_SAMPLES, SYMBOL_SAMPLES, band.syncStartHz)
        val n3 = goertzelMagnitude(samples, offset + 3 * SYMBOL_SAMPLES, SYMBOL_SAMPLES, band.syncLockHz)
        val noiseFloor = ((n0 + n2 + n3) / 3.0) + 15.0

        // Every individual slot must be clearly above noise
        val minSlot = min(min(s0, s1), min(s2, s3))
        if (minSlot < noiseFloor * 1.45) return 0.0

        return signal / noiseFloor
    }

    private fun decodeSymbol(
        samples: ShortArray,
        offset: Int,
        band: UltrasonicBand,
        bankB: Boolean,
    ): Pair<Int, Double> {
        // Trim 12% edge margins to stay inside steady-state center of symbol
        val trim = SYMBOL_SAMPLES / 8
        val start = offset + trim
        val len = SYMBOL_SAMPLES - trim * 2

        var bestIdx = 0
        var bestMag = -1.0
        var secondMag = 1e-6
        for (sym in 0 until 8) {
            val freq = band.frequencyForSymbol(bankB, sym)
            val mag = goertzelMagnitude(samples, start, len, freq)
            if (mag > bestMag) {
                secondMag = max(bestMag, 1e-6)
                bestMag = mag
                bestIdx = sym
            } else if (mag > secondMag) {
                secondMag = mag
            }
        }
        return bestIdx to (bestMag / secondMag.coerceAtLeast(1e-6))
    }

    /**
     * Hann-windowed Goertzel DFT magnitude at exact target frequency [freqHz].
     */
    internal fun goertzelMagnitude(
        samples: ShortArray,
        offset: Int,
        length: Int,
        freqHz: Double,
    ): Double {
        if (length <= 0 || offset < 0 || offset + length > samples.size) return 0.0
        val k = length * freqHz / SAMPLE_RATE_HZ.toDouble()
        val omega = 2.0 * PI * k / length.toDouble()
        val coeff = 2.0 * cos(omega)
        val invLenMinus1 = 1.0 / (length - 1).coerceAtLeast(1).toDouble()

        var q0: Double
        var q1 = 0.0
        var q2 = 0.0
        for (i in 0 until length) {
            // Hann window suppresses spectral leakage by -32 dB
            val w = 0.5 * (1.0 - cos(2.0 * PI * i * invLenMinus1))
            val x = samples[offset + i].toDouble() * w
            q0 = coeff * q1 - q2 + x
            q2 = q1
            q1 = q0
        }
        val power = q1 * q1 + q2 * q2 - q1 * q2 * coeff
        return if (power <= 0.0) 0.0 else sqrt(power) / (length * 0.25)
    }

    private fun symbolEnvelope(sampleIndex: Int): Double {
        return when {
            sampleIndex < RAMP_SAMPLES -> {
                0.5 * (1.0 - cos(PI * sampleIndex.toDouble() / RAMP_SAMPLES.toDouble()))
            }
            sampleIndex >= SYMBOL_SAMPLES - RAMP_SAMPLES -> {
                val rem = (SYMBOL_SAMPLES - 1 - sampleIndex).coerceAtLeast(0)
                0.5 * (1.0 - cos(PI * rem.toDouble() / RAMP_SAMPLES.toDouble()))
            }
            else -> 1.0
        }
    }

    internal fun bytesToThreeBitSymbols(bytes: ByteArray): IntArray {
        val totalBits = bytes.size * 8
        val symbolCount = (totalBits + 2) / 3
        val out = IntArray(symbolCount)
        var bitPos = 0
        for (s in 0 until symbolCount) {
            var v = 0
            for (b in 0 until 3) {
                v = v shl 1
                if (bitPos < totalBits) {
                    val byteIdx = bitPos ushr 3
                    val bitInByte = 7 - (bitPos and 7)
                    val bit = (bytes[byteIdx].toInt() ushr bitInByte) and 1
                    v = v or bit
                }
                bitPos++
            }
            out[s] = v
        }
        return out
    }

    internal fun threeBitSymbolsToBytes(symbols: IntArray, byteCount: Int): ByteArray {
        val out = ByteArray(byteCount)
        val totalBits = byteCount * 8
        var bitPos = 0
        for (s in symbols) {
            for (b in 2 downTo 0) {
                if (bitPos >= totalBits) break
                val bit = (s ushr b) and 1
                val byteIdx = bitPos ushr 3
                val bitInByte = 7 - (bitPos and 7)
                if (bit == 1) {
                    out[byteIdx] = (out[byteIdx].toInt() or (1 shl bitInByte)).toByte()
                }
                bitPos++
            }
        }
        return out
    }

    internal fun crc16Ccitt(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0xFFFF
        for (i in offset until offset + length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }
}
