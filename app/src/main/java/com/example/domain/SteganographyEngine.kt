package com.example.domain

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class StegoLayerType(val code: Byte, val label: String) {
    TEXT_MESSAGE(1, "Secret Message"),
    VOICE_NOTE(2, "Secret Voice Note"),
    PRIVATE_PHOTO(3, "Private Photo"),
    ;

    companion object {
        fun fromCode(code: Byte): StegoLayerType? =
            entries.firstOrNull { it.code == code }
    }
}

data class StegoLayerInput(
    val layerType: StegoLayerType,
    val passphrase: String,
    val textMessage: String = "",
    val audioBytes: ByteArray = ByteArray(0),
    val audioDurationMs: Long = 0L,
    val photoBytes: ByteArray = ByteArray(0),
) {
    fun payloadSizeEstimateBytes(): Int = when (layerType) {
        StegoLayerType.TEXT_MESSAGE -> textMessage.trim().toByteArray(Charsets.UTF_8).size + 48
        StegoLayerType.VOICE_NOTE -> audioBytes.size + 48
        StegoLayerType.PRIVATE_PHOTO -> photoBytes.size + 48
    }

    val isReady: Boolean
        get() = passphrase.trim().isNotEmpty() && when (layerType) {
            StegoLayerType.TEXT_MESSAGE -> textMessage.trim().isNotEmpty()
            StegoLayerType.VOICE_NOTE -> audioBytes.size > 128
            StegoLayerType.PRIVATE_PHOTO -> photoBytes.size > 128
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StegoLayerInput) return false
        return layerType == other.layerType &&
            passphrase == other.passphrase &&
            textMessage == other.textMessage &&
            audioBytes.contentEquals(other.audioBytes) &&
            audioDurationMs == other.audioDurationMs &&
            photoBytes.contentEquals(other.photoBytes)
    }

    override fun hashCode(): Int {
        var result = layerType.hashCode()
        result = 31 * result + passphrase.hashCode()
        result = 31 * result + textMessage.hashCode()
        result = 31 * result + audioBytes.contentHashCode()
        result = 31 * result + audioDurationMs.hashCode()
        result = 31 * result + photoBytes.contentHashCode()
        return result
    }
}

data class StegoDecryptedFrame(
    val type: StegoLayerType,
    val metaLong: Long,
    val contentBytes: ByteArray,
)

sealed interface StegoDecodeResult {
    data object NoHiddenLayer : StegoDecodeResult
    data class LockedFound(val totalPayloadBytes: Int, val version: Int = 1) : StegoDecodeResult
    data class WrongPassphrase(val message: String = "Incorrect decryption key. Try another passphrase.") : StegoDecodeResult
    data class UnlockedMessage(val text: String, val unlockedWithKey: String) : StegoDecodeResult
    data class UnlockedVoiceNote(
        val audioBytes: ByteArray,
        val audioUriString: String,
        val durationMs: Long,
        val unlockedWithKey: String,
    ) : StegoDecodeResult
    data class UnlockedPhoto(val imageBytes: ByteArray, val unlockedWithKey: String) : StegoDecodeResult
}

/**
 * PBKDF2-HMAC-SHA256 + AES-256-GCM authenticated encryption for steganographic
 * pixel payloads embedded inside Monogram cover images.
 */
object StegoCryptoEngine {
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 10_000
    private val DOMAIN_PREFIX = "MG-STEGO-V1:".toByteArray(Charsets.UTF_8)
    private val rng = SecureRandom()

    fun encryptLayer(input: StegoLayerInput): ByteArray {
        val pass = input.passphrase.trim()
        require(pass.isNotEmpty()) { "Enter a decryption passphrase to hide a layer." }

        val (contentBytes, metaLong) = when (input.layerType) {
            StegoLayerType.TEXT_MESSAGE -> {
                val msgBytes = input.textMessage.trim().toByteArray(Charsets.UTF_8)
                require(msgBytes.isNotEmpty()) { "Enter a secret message to hide." }
                msgBytes to 0L
            }
            StegoLayerType.VOICE_NOTE -> {
                require(input.audioBytes.isNotEmpty()) { "Record a secret voice note first." }
                input.audioBytes to input.audioDurationMs.coerceAtLeast(400L)
            }
            StegoLayerType.PRIVATE_PHOTO -> {
                require(input.photoBytes.isNotEmpty()) { "Select a private photo to hide inside pixels." }
                input.photoBytes to 0L
            }
        }

        // Plaintext frame: [1B layerType][8B metaLong][raw content]
        val plain = ByteBuffer.allocate(9 + contentBytes.size)
            .put(input.layerType.code)
            .putLong(metaLong)
            .put(contentBytes)
            .array()

        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveAesKey(pass, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(DOMAIN_PREFIX)
        val ciphertext = cipher.doFinal(plain)

        return ByteBuffer.allocate(SALT_BYTES + IV_BYTES + ciphertext.size)
            .put(salt)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    fun decryptLayer(passphrase: String, envelope: ByteArray): StegoDecryptedFrame? {
        val pass = passphrase.trim()
        if (pass.isEmpty()) return null
        // Minimum: 16B salt + 12B IV + 9B frame + 16B GCM tag
        if (envelope.size < SALT_BYTES + IV_BYTES + 9 + 16) return null

        return runCatching {
            val salt = envelope.copyOfRange(0, SALT_BYTES)
            val iv = envelope.copyOfRange(SALT_BYTES, SALT_BYTES + IV_BYTES)
            val ciphertext = envelope.copyOfRange(SALT_BYTES + IV_BYTES, envelope.size)

            val key = deriveAesKey(pass, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(DOMAIN_PREFIX)
            val plain = cipher.doFinal(ciphertext)
            if (plain.size < 9) return@runCatching null

            val buf = ByteBuffer.wrap(plain)
            val type = StegoLayerType.fromCode(buf.get()) ?: return@runCatching null
            val meta = buf.long
            val content = ByteArray(buf.remaining())
            buf.get(content)
            StegoDecryptedFrame(type = type, metaLong = meta, contentBytes = content)
        }.getOrNull()
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val raw = factory.generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }
}

/**
 * Lossless 2-bit-per-channel (6 bits/pixel) RGB Least-Significant-Bit steganography codec.
 *
 * Operates directly on `ARGB_8888` pixel arrays while forcing Alpha = `0xFF` so Android's
 * bitmap encoder/decoder never applies lossy alpha premultiplication during PNG serialization.
 */
object StegoPixelCodec {
    private val MAGIC = byteArrayOf('M'.code.toByte(), 'G'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte())
    private const val VERSION: Byte = 1
    private const val HEADER_BYTES = 12 // [4B 'MGST'][1B version][3B reserved][4B payloadLength]

    /**
     * Maximum encrypted payload size (in bytes) that can be invisibly stored
     * inside an image with [pixelCount] pixels using 6 bits/pixel (2 LSBs each of R, G, B).
     */
    fun maxPayloadBytes(pixelCount: Int): Int {
        if (pixelCount <= 0) return 0
        val totalCapacityBytes = (pixelCount.toLong() * 6L) / 8L
        return (totalCapacityBytes - HEADER_BYTES).toInt().coerceAtLeast(0)
    }

    /**
     * Embeds [encryptedPayload] into the 2 least significant bits of R, G, and B channels
     * across [pixels] (returns a mutated copy of [pixels] with alpha normalized to `0xFF`).
     */
    fun embed(pixels: IntArray, encryptedPayload: ByteArray): IntArray {
        require(encryptedPayload.isNotEmpty()) { "Payload cannot be empty." }
        val maxCap = maxPayloadBytes(pixels.size)
        require(encryptedPayload.size <= maxCap) {
            "Hidden layer (${encryptedPayload.size} B) exceeds pixel capacity ($maxCap B)."
        }

        val frame = ByteBuffer.allocate(HEADER_BYTES + encryptedPayload.size)
            .put(MAGIC)
            .put(VERSION)
            .put(0)
            .put(0)
            .put(0)
            .putInt(encryptedPayload.size)
            .put(encryptedPayload)
            .array()

        val out = IntArray(pixels.size) { idx -> pixels[idx] or (0xFF shl 24) }
        val totalDibits = frame.size * 4
        var dibitIndex = 0
        var pixelIndex = 0

        while (dibitIndex < totalDibits && pixelIndex < out.size) {
            val px = out[pixelIndex]
            var r = (px ushr 16) and 0xFF
            var g = (px ushr 8) and 0xFF
            var b = px and 0xFF

            val d0 = readDibit(frame, dibitIndex++)
            r = (r and 0xFC) or d0

            if (dibitIndex < totalDibits) {
                val d1 = readDibit(frame, dibitIndex++)
                g = (g and 0xFC) or d1
            }
            if (dibitIndex < totalDibits) {
                val d2 = readDibit(frame, dibitIndex++)
                b = (b and 0xFC) or d2
            }

            out[pixelIndex] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            pixelIndex++
        }
        return out
    }

    /**
     * Fast inspection of the first 16 pixels to determine if an encrypted Monogram
     * stego layer is present. Returns payload byte length or `null`.
     */
    fun inspectPayloadLength(pixels: IntArray): Int? {
        if (pixels.size < 16) return null
        val header = extractBytes(pixels, offsetByte = 0, byteCount = HEADER_BYTES) ?: return null
        if (header[0] != MAGIC[0] ||
            header[1] != MAGIC[1] ||
            header[2] != MAGIC[2] ||
            header[3] != MAGIC[3]
        ) {
            return null
        }
        if (header[4] != VERSION) return null
        val length = ByteBuffer.wrap(header, 8, 4).int
        val maxCap = maxPayloadBytes(pixels.size)
        return if (length in 1..maxCap) length else null
    }

    /**
     * Extracts the raw encrypted steganographic envelope from [pixels], or returns `null`
     * if no valid stego layer exists.
     */
    fun extract(pixels: IntArray): ByteArray? {
        val length = inspectPayloadLength(pixels) ?: return null
        return extractBytes(pixels, offsetByte = HEADER_BYTES, byteCount = length)
    }

    private fun extractBytes(pixels: IntArray, offsetByte: Int, byteCount: Int): ByteArray? {
        if (byteCount <= 0) return null
        val startDibit = offsetByte * 4
        val totalDibitsNeeded = (offsetByte + byteCount) * 4
        if (totalDibitsNeeded > pixels.size * 3) return null

        val result = ByteArray(byteCount)
        var dibitIdx = startDibit
        val endDibit = startDibit + byteCount * 4
        var outByteIdx = 0
        var shift = 6
        var accum = 0

        while (dibitIdx < endDibit) {
            val px = pixels[dibitIdx / 3]
            val channel = dibitIdx % 3
            val dibit = when (channel) {
                0 -> (px ushr 16) and 0x03
                1 -> (px ushr 8) and 0x03
                else -> px and 0x03
            }
            accum = accum or (dibit shl shift)
            shift -= 2
            if (shift < 0) {
                result[outByteIdx++] = accum.toByte()
                accum = 0
                shift = 6
            }
            dibitIdx++
        }
        return result
    }

    private fun readDibit(bytes: ByteArray, dibitIndex: Int): Int {
        val byteIndex = dibitIndex ushr 2
        val posInByte = dibitIndex and 0x03
        val shift = 6 - posInByte * 2
        return (bytes[byteIndex].toInt() ushr shift) and 0x03
    }
}
