package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostModeShieldTest {

    @Test
    fun ghostSecureTokenCounter_handlesNestedOverlappingTokens() {
        val counter = GhostSecureTokenCounter()
        assertFalse(counter.isSecured())
        assertEquals(0, counter.activeCount())

        assertTrue(counter.acquire("ghost_dm_user1"))
        assertTrue(counter.acquire("passkey_lock_screen"))
        assertEquals(2, counter.activeCount())

        // Releasing one token keeps FLAG_SECURE active for the other surface
        assertTrue(counter.release("passkey_lock_screen"))
        assertTrue(counter.isSecured())
        assertEquals(1, counter.activeCount())

        // Releasing the final token clears FLAG_SECURE
        assertFalse(counter.release("ghost_dm_user1"))
        assertFalse(counter.isSecured())
        assertEquals(0, counter.activeCount())
    }

    @Test
    fun ghostSecureTokenCounter_deduplicatesSameTokenAndIgnoresBlank() {
        val counter = GhostSecureTokenCounter()
        assertFalse(counter.acquire("   "))
        assertEquals(0, counter.activeCount())

        assertTrue(counter.acquire("vault_inbox"))
        assertTrue(counter.acquire("vault_inbox"))
        assertEquals(1, counter.activeCount())

        assertFalse(counter.release("vault_inbox"))
        assertEquals(0, counter.activeCount())
    }

    @Test
    fun mp4LocationAtomScrubber_neutralizesXyzAndLociWithoutChangingLength() {
        val xyzPayload = "+37.7749-122.4194/".toByteArray(Charsets.US_ASCII)
        val xyzBoxSize = 8 + xyzPayload.size
        val lociPayload = "37.7749N,122.4194W".toByteArray(Charsets.US_ASCII)
        val lociBoxSize = 8 + lociPayload.size

        val mp4 = ByteArray(16 + xyzBoxSize + 8 + lociBoxSize + 8)
        var cursor = 16

        // Write QuickTime ©xyz box
        writeBigEndianInt(mp4, cursor, xyzBoxSize)
        mp4[cursor + 4] = 0xA9.toByte()
        mp4[cursor + 5] = 'x'.code.toByte()
        mp4[cursor + 6] = 'y'.code.toByte()
        mp4[cursor + 7] = 'z'.code.toByte()
        System.arraycopy(xyzPayload, 0, mp4, cursor + 8, xyzPayload.size)
        val xyzPayloadStart = cursor + 8
        cursor += xyzBoxSize + 8

        // Write 3GPP loci box
        writeBigEndianInt(mp4, cursor, lociBoxSize)
        mp4[cursor + 4] = 'l'.code.toByte()
        mp4[cursor + 5] = 'o'.code.toByte()
        mp4[cursor + 6] = 'c'.code.toByte()
        mp4[cursor + 7] = 'i'.code.toByte()
        System.arraycopy(lociPayload, 0, mp4, cursor + 8, lociPayload.size)
        val lociPayloadStart = cursor + 8

        val originalSize = mp4.size
        val scrubbedCount = GhostExifScrubPolicy.scrubMp4LocationAtomsInBytes(mp4)

        assertEquals(2, scrubbedCount)
        assertEquals(originalSize, mp4.size)

        // Box headers remain valid while GPS coordinates are zeroed
        assertEquals(0xA9.toByte(), mp4[xyzPayloadStart - 4])
        for (i in xyzPayloadStart until xyzPayloadStart + xyzPayload.size) {
            assertEquals(0.toByte(), mp4[i])
        }
        assertEquals('l'.code.toByte(), mp4[lociPayloadStart - 4])
        for (i in lociPayloadStart until lociPayloadStart + lociPayload.size) {
            assertEquals(0.toByte(), mp4[i])
        }
    }

    @Test
    fun ghostChatKeys_areNamespacedAndTrimmed() {
        assertEquals("dm:abc-123", GhostChatKey.direct("  abc-123 "))
        assertEquals("group:grp-9", GhostChatKey.group(" grp-9"))
    }

    private fun writeBigEndianInt(buffer: ByteArray, offset: Int, value: Int) {
        buffer[offset] = ((value ushr 24) and 0xFF).toByte()
        buffer[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buffer[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buffer[offset + 3] = (value and 0xFF).toByte()
    }
}
