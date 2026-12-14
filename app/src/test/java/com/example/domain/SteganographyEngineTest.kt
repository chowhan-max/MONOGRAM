package com.example.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SteganographyEngineTest {

    @Test
    fun pixelCodec_embedAndExtract_roundtripWithImperceptibleDelta() {
        val rng = Random(42)
        val pixels = IntArray(400) {
            val r = rng.nextInt(256)
            val g = rng.nextInt(256)
            val b = rng.nextInt(256)
            (0x80 shl 24) or (r shl 16) or (g shl 8) or b
        }
        val payload = "Stego-Secret-Payload-2026".encodeToByteArray()

        val embedded = StegoPixelCodec.embed(pixels, payload)
        assertEquals(payload.size, StegoPixelCodec.inspectPayloadLength(embedded))

        val extracted = StegoPixelCodec.extract(embedded)
        assertNotNull(extracted)
        assertArrayEquals(payload, extracted)

        // Verify alpha = 0xFF and per-channel RGB delta <= 3 (2 LSBs)
        for (i in pixels.indices) {
            val orig = pixels[i]
            val out = embedded[i]
            assertEquals(0xFF, (out ushr 24) and 0xFF)
            assertTrue(abs(((orig ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)) <= 3)
            assertTrue(abs(((orig ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)) <= 3)
            assertTrue(abs((orig and 0xFF) - (out and 0xFF)) <= 3)
        }
    }

    @Test
    fun pixelCodec_plainPixelsWithoutMagic_returnNull() {
        val rng = Random(99)
        val plainPixels = IntArray(500) { (0xFF shl 24) or rng.nextInt(0xFFFFFF) }
        assertNull(StegoPixelCodec.inspectPayloadLength(plainPixels))
        assertNull(StegoPixelCodec.extract(plainPixels))
    }

    @Test
    fun cryptoEngine_allLayerTypes_roundtripAndRejectWrongKey() {
        val textInput = StegoLayerInput(
            layerType = StegoLayerType.TEXT_MESSAGE,
            passphrase = "skyline-midnight-key",
            textMessage = "Meet at platform 9 at 23:45.",
        )
        val textEnvelope = StegoCryptoEngine.encryptLayer(textInput)
        assertNull(StegoCryptoEngine.decryptLayer("wrong-key", textEnvelope))
        val textDecrypted = StegoCryptoEngine.decryptLayer("skyline-midnight-key", textEnvelope)
        assertNotNull(textDecrypted)
        assertEquals(StegoLayerType.TEXT_MESSAGE, textDecrypted!!.type)
        assertEquals("Meet at platform 9 at 23:45.", textDecrypted.contentBytes.toString(Charsets.UTF_8))

        val fakeAudio = ByteArray(1024) { (it * 7).toByte() }
        val voiceInput = StegoLayerInput(
            layerType = StegoLayerType.VOICE_NOTE,
            passphrase = "espresso-vault",
            audioBytes = fakeAudio,
            audioDurationMs = 4_200L,
        )
        val voiceEnvelope = StegoCryptoEngine.encryptLayer(voiceInput)
        val voiceDecrypted = StegoCryptoEngine.decryptLayer("espresso-vault", voiceEnvelope)
        assertNotNull(voiceDecrypted)
        assertEquals(StegoLayerType.VOICE_NOTE, voiceDecrypted!!.type)
        assertEquals(4_200L, voiceDecrypted.metaLong)
        assertArrayEquals(fakeAudio, voiceDecrypted.contentBytes)

        val fakeJpeg = ByteArray(2048) { (it * 13 + 3).toByte() }
        val photoInput = StegoLayerInput(
            layerType = StegoLayerType.PRIVATE_PHOTO,
            passphrase = "rooftop-polaroid",
            photoBytes = fakeJpeg,
        )
        val photoEnvelope = StegoCryptoEngine.encryptLayer(photoInput)
        val photoDecrypted = StegoCryptoEngine.decryptLayer("rooftop-polaroid", photoEnvelope)
        assertNotNull(photoDecrypted)
        assertEquals(StegoLayerType.PRIVATE_PHOTO, photoDecrypted!!.type)
        assertArrayEquals(fakeJpeg, photoDecrypted.contentBytes)
    }

    @Test
    fun fullEndToEnd_encryptEmbedExtractDecrypt_matchesOriginalSecret() {
        val coverPixels = IntArray(4_000) { idx ->
            (0xFF shl 24) or ((idx * 3) and 0xFF shl 16) or ((idx * 5) and 0xFF shl 8) or ((idx * 11) and 0xFF)
        }
        val secretInput = StegoLayerInput(
            layerType = StegoLayerType.TEXT_MESSAGE,
            passphrase = "coffee-table-42",
            textMessage = "Top secret coordinates hidden in latte foam.",
        )
        val encrypted = StegoCryptoEngine.encryptLayer(secretInput)
        val encodedPixels = StegoPixelCodec.embed(coverPixels, encrypted)
        val extracted = StegoPixelCodec.extract(encodedPixels)
        assertNotNull(extracted)
        val decoded = StegoCryptoEngine.decryptLayer("coffee-table-42", extracted!!)
        assertNotNull(decoded)
        assertEquals("Top secret coordinates hidden in latte foam.", decoded!!.contentBytes.toString(Charsets.UTF_8))
    }
}
