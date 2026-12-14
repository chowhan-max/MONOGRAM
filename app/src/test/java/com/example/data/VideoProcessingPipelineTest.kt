package com.example.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VideoProcessingPipelineTest {

    @Test
    fun computeTargetResolution_scalesPortrait1080pTo720x1280() {
        val result = VideoProcessingPipeline.computeTargetResolution(
            sourceWidth = 1080,
            sourceHeight = 1920,
            maxShortSide = VideoExportProfile.STANDARD_720P.shortSidePx,
        )
        assertTrue(result.needsResize)
        assertEquals(720, result.width)
        assertEquals(1280, result.height)
    }

    @Test
    fun computeTargetResolution_scalesLandscape4kTo1280x720() {
        val result = VideoProcessingPipeline.computeTargetResolution(
            sourceWidth = 3840,
            sourceHeight = 2160,
            maxShortSide = VideoExportProfile.STANDARD_720P.shortSidePx,
        )
        assertTrue(result.needsResize)
        assertEquals(1280, result.width)
        assertEquals(720, result.height)
    }

    @Test
    fun computeTargetResolution_neverUpscalesSmallerVideoAndAlignsEven() {
        val result = VideoProcessingPipeline.computeTargetResolution(
            sourceWidth = 481,
            sourceHeight = 853,
            maxShortSide = VideoExportProfile.STANDARD_720P.shortSidePx,
        )
        assertFalse(result.needsResize)
        assertEquals(0, result.width % 2)
        assertEquals(0, result.height % 2)
        assertEquals(480, result.width)
        assertEquals(852, result.height)
    }

    @Test
    fun computeTargetBitrate_respectsSourceAndSizeBudget() {
        val standard720p = VideoProcessingPipeline.computeTargetBitrate(
            outputWidth = 720,
            outputHeight = 1280,
            durationMs = 30_000L,
            profile = VideoExportProfile.STANDARD_720P,
            sourceBitrateBps = 12_000_000,
        )
        assertTrue("Expected bitrate <= 2.8 Mbps, got $standard720p", standard720p <= 2_800_000)
        assertTrue("Expected bitrate >= 650 kbps, got $standard720p", standard720p >= 650_000)

        val lowSource = VideoProcessingPipeline.computeTargetBitrate(
            outputWidth = 720,
            outputHeight = 1280,
            durationMs = 15_000L,
            profile = VideoExportProfile.STANDARD_720P,
            sourceBitrateBps = 1_100_000,
        )
        assertEquals(1_100_000, lowSource)
    }

    @Test
    fun fastStartOptimizer_relocatesMoovBeforeMdatAndPatchesStcoAndCo64() {
        val tempDir = java.nio.file.Files.createTempDirectory("mp4_faststart_test_").toFile()
        try {
            val ftypPayload = "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.ISO_8859_1)
            val ftypBox = makeBox("ftyp", ftypPayload)

            val chunk1Marker = byteArrayOf(0x11, 0x22, 0x33, 0x44)
            val chunk2Marker = byteArrayOf(0x55, 0x66, 0x77, 0x7F)
            val mdatPayload = ByteArray(24).apply {
                System.arraycopy(chunk1Marker, 0, this, 4, 4)
                System.arraycopy(chunk2Marker, 0, this, 16, 4)
            }
            val mdatBox = makeBox("mdat", mdatPayload)

            val mdatDataStart = ftypBox.size + 8 // after ftyp + mdat 8-byte header
            val origChunk1Offset = (mdatDataStart + 4).toLong()
            val origChunk2Offset = (mdatDataStart + 16).toLong()

            val stcoBox = makeStcoBox(listOf(origChunk1Offset))
            val co64Box = makeCo64Box(listOf(origChunk2Offset))
            val stblBox = makeBox("stbl", stcoBox + co64Box)
            val minfBox = makeBox("minf", stblBox)
            val mdiaBox = makeBox("mdia", minfBox)
            val trakBox = makeBox("trak", mdiaBox)
            val moovBox = makeBox("moov", trakBox)

            val inputFile = File(tempDir, "input_tail_moov.mp4")
            inputFile.writeBytes(ftypBox + mdatBox + moovBox)
            assertFalse(Mp4FastStartOptimizer.isFastStartOptimized(inputFile))

            val outputFile = File(tempDir, "output_faststart.mp4")
            val result = Mp4FastStartOptimizer.optimize(inputFile, outputFile)

            assertTrue("Expected FastStartResult.Relocated, got $result", result is FastStartResult.Relocated)
            val relocated = result as FastStartResult.Relocated
            assertEquals(moovBox.size.toLong(), relocated.moovSizeBytes)
            assertEquals(2, relocated.patchedChunkOffsets)
            assertEquals(inputFile.length(), outputFile.length())
            assertTrue(Mp4FastStartOptimizer.isFastStartOptimized(outputFile))

            // Verify patched stco & co64 offsets point directly to the exact marker bytes in relocated mdat
            val outBytes = outputFile.readBytes()
            val expectedChunk1Offset = (origChunk1Offset + moovBox.size).toInt()
            val expectedChunk2Offset = (origChunk2Offset + moovBox.size).toInt()
            assertArrayEquals(chunk1Marker, outBytes.copyOfRange(expectedChunk1Offset, expectedChunk1Offset + 4))
            assertArrayEquals(chunk2Marker, outBytes.copyOfRange(expectedChunk2Offset, expectedChunk2Offset + 4))

            // Running optimizer again on already-optimized file should return AlreadyOptimized
            val secondPass = Mp4FastStartOptimizer.optimize(outputFile, File(tempDir, "second.mp4"))
            assertTrue(secondPass is FastStartResult.AlreadyOptimized)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun makeBox(type: String, payload: ByteArray): ByteArray {
        val totalSize = 8 + payload.size
        return ByteBuffer.allocate(totalSize).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(totalSize)
            put(type.toByteArray(Charsets.ISO_8859_1))
            put(payload)
        }.array()
    }

    private fun makeStcoBox(offsets: List<Long>): ByteArray {
        val baos = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(8 + offsets.size * 4).order(ByteOrder.BIG_ENDIAN)
        header.putInt(0) // version + flags
        header.putInt(offsets.size)
        offsets.forEach { header.putInt(it.toInt()) }
        baos.write(header.array())
        return makeBox("stco", baos.toByteArray())
    }

    private fun makeCo64Box(offsets: List<Long>): ByteArray {
        val baos = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(8 + offsets.size * 8).order(ByteOrder.BIG_ENDIAN)
        header.putInt(0) // version + flags
        header.putInt(offsets.size)
        offsets.forEach { header.putLong(it) }
        baos.write(header.array())
        return makeBox("co64", baos.toByteArray())
    }
}
