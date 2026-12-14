package com.example.data

import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Result of running ISO BMFF / MP4 FastStart optimization (`moov` atom relocation).
 */
sealed class FastStartResult {
    /** File already had `moov` positioned before `mdat` (progressive-stream ready). */
    data object AlreadyOptimized : FastStartResult()

    /** File was rewritten with `moov` relocated ahead of `mdat` and all chunk offsets patched. */
    data class Relocated(
        val outputFile: File,
        val moovSizeBytes: Long,
        val patchedChunkOffsets: Int,
    ) : FastStartResult()

    /** File did not match a safe standard MP4 layout (e.g., fragmented fMP4 or non-MP4). */
    data class Skipped(val reason: String) : FastStartResult()
}

/**
 * Pure-Kotlin ISO BMFF (MP4) FastStart optimizer — equivalent to `ffmpeg -movflags +faststart`.
 *
 * Android's MediaMuxer writes the `moov` index atom at the END of an MP4 file (`ftyp` -> `mdat` -> `moov`).
 * For web-optimized progressive playback in browsers and mobile players, `moov` must precede `mdat`
 * (`ftyp` -> `moov` -> `mdat`) so playback can begin immediately without extra HTTP range round-trips
 * or downloading the entire video first.
 *
 * This optimizer:
 * 1. Scans top-level ISO BMFF boxes (supporting both 32-bit and 64-bit extended box sizes).
 * 2. Detects whether `moov` already precedes `mdat`, or if the stream is fragmented (`mvex` / `moof`).
 * 3. Copies `moov` into memory (bounded to a safe maximum size), walks container boxes
 *    (`moov` -> `trak` -> `mdia` -> `minf` -> `stbl`) and shifts every `stco` (32-bit) and `co64`
 *    (64-bit) chunk offset by `+moovSize`.
 * 4. Streams `ftyp` -> patched `moov` -> remaining boxes (`mdat`, `free`, etc.) into [outputFile].
 */
object Mp4FastStartOptimizer {

    private const val TAG = "Mp4FastStartOptimizer"
    private const val MAX_MOOV_BYTES = 32L * 1024L * 1024L // 32 MB safety cap
    private const val COPY_BUFFER_SIZE = 64 * 1024

    private val CONTAINER_ATOMS = setOf("moov", "trak", "mdia", "minf", "stbl", "dinf")

    private data class TopLevelAtom(
        val type: String,
        val offset: Long,
        val size: Long,
        val headerSize: Int,
    )

    fun optimize(inputFile: File, outputFile: File): FastStartResult {
        if (!inputFile.exists() || inputFile.length() < 16L) {
            return FastStartResult.Skipped("Input file missing or too small")
        }

        return try {
            RandomAccessFile(inputFile, "r").use { raf ->
                val fileLength = raf.length()
                val atoms = parseTopLevelAtoms(raf, fileLength)
                if (atoms.isEmpty()) {
                    return FastStartResult.Skipped("Not a valid ISO BMFF container")
                }

                // Do not rewrite fragmented MP4s (moof boxes already stream incrementally)
                if (atoms.any { it.type == "moof" }) {
                    return FastStartResult.AlreadyOptimized
                }

                val ftypAtom = atoms.firstOrNull { it.type == "ftyp" }
                    ?: return FastStartResult.Skipped("Missing ftyp atom")
                val moovIndex = atoms.indexOfFirst { it.type == "moov" }
                val mdatIndex = atoms.indexOfFirst { it.type == "mdat" }

                if (moovIndex < 0 || mdatIndex < 0) {
                    return FastStartResult.Skipped("Missing moov or mdat atom")
                }
                if (moovIndex < mdatIndex) {
                    return FastStartResult.AlreadyOptimized
                }

                val moovAtom = atoms[moovIndex]
                if (moovAtom.size <= 8L || moovAtom.size > MAX_MOOV_BYTES) {
                    return FastStartResult.Skipped("moov atom size out of safe bounds (${moovAtom.size})")
                }

                // Read entire moov atom into memory
                val moovBytes = ByteArray(moovAtom.size.toInt())
                raf.seek(moovAtom.offset)
                raf.readFully(moovBytes)

                // Check for mvex (fragmented MP4 header) inside moov
                if (containsMvexAtom(moovBytes, moovAtom.headerSize)) {
                    return FastStartResult.AlreadyOptimized
                }

                // Every box that originally lived AFTER ftyp and BEFORE moov will shift forward by +moovAtom.size
                // (Wait: boxes placed before moov in the original file that end up AFTER moov in the new file
                // shift forward by +moovAtom.size. Because we place: [ftyp] [moov] [all other boxes in order],
                // every mdat box shifts by +moovAtom.size if it was after ftyp and before moov!)
                val ftypIndex = atoms.indexOfFirst { it.type == "ftyp" }
                if (ftypIndex != 0) {
                    return FastStartResult.Skipped("ftyp is not the leading atom")
                }

                val shiftDelta = moovAtom.size
                val patchedCount = patchChunkOffsetsInMoov(
                    moovBytes = moovBytes,
                    startOffset = moovAtom.headerSize,
                    endOffset = moovBytes.size,
                    shiftDelta = shiftDelta,
                    originalMoovOffset = moovAtom.offset,
                )
                if (patchedCount < 0) {
                    return FastStartResult.Skipped("32-bit stco chunk offset overflow would occur")
                }

                // Write output: ftyp -> patched moov -> remaining atoms (excluding ftyp and moov)
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { out ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    copyRange(raf, ftypAtom.offset, ftypAtom.size, out, buffer)
                    out.write(moovBytes)
                    for (idx in atoms.indices) {
                        if (idx == ftypIndex || idx == moovIndex) continue
                        val atom = atoms[idx]
                        copyRange(raf, atom.offset, atom.size, out, buffer)
                    }
                    out.flush()
                }

                if (outputFile.length() != fileLength) {
                    runCatching { outputFile.delete() }
                    return FastStartResult.Skipped("Rewritten MP4 size mismatch")
                }

                FastStartResult.Relocated(
                    outputFile = outputFile,
                    moovSizeBytes = moovAtom.size,
                    patchedChunkOffsets = patchedCount,
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "FastStart optimization skipped: ${t.message}")
            runCatching { outputFile.delete() }
            FastStartResult.Skipped(t.message ?: "Unexpected MP4 parse error")
        }
    }

    /**
     * Quick structural inspection to verify whether an MP4 already has `moov` ahead of `mdat`.
     */
    fun isFastStartOptimized(file: File): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val atoms = parseTopLevelAtoms(raf, raf.length())
                val moovIndex = atoms.indexOfFirst { it.type == "moov" }
                val mdatIndex = atoms.indexOfFirst { it.type == "mdat" }
                moovIndex >= 0 && mdatIndex >= 0 && moovIndex < mdatIndex
            }
        }.getOrDefault(false)
    }

    private fun parseTopLevelAtoms(raf: RandomAccessFile, fileLength: Long): List<TopLevelAtom> {
        val result = mutableListOf<TopLevelAtom>()
        var offset = 0L
        val header = ByteArray(8)
        val extSizeBuf = ByteArray(8)

        while (offset + 8L <= fileLength) {
            raf.seek(offset)
            raf.readFully(header)
            val rawSize = readUnsignedInt32(header, 0)
            val type = String(header, 4, 4, Charsets.ISO_8859_1)

            val (boxSize, headerSize) = when (rawSize) {
                0L -> (fileLength - offset) to 8
                1L -> {
                    if (offset + 16L > fileLength) return emptyList()
                    raf.readFully(extSizeBuf)
                    val largeSize = readInt64(extSizeBuf, 0)
                    if (largeSize < 16L) return emptyList()
                    largeSize to 16
                }
                else -> {
                    if (rawSize < 8L) return emptyList()
                    rawSize to 8
                }
            }

            if (offset + boxSize > fileLength) return emptyList()
            result += TopLevelAtom(
                type = type,
                offset = offset,
                size = boxSize,
                headerSize = headerSize,
            )
            offset += boxSize
            if (result.size > 4096) return emptyList() // sanity cap
        }

        return if (offset == fileLength) result else emptyList()
    }

    private fun containsMvexAtom(moovBytes: ByteArray, contentStart: Int): Boolean {
        var pos = contentStart
        while (pos + 8 <= moovBytes.size) {
            val (boxSize, _) = readBoxHeader(moovBytes, pos, moovBytes.size) ?: break
            val type = String(moovBytes, pos + 4, 4, Charsets.ISO_8859_1)
            if (type == "mvex") return true
            pos += boxSize
        }
        return false
    }

    /**
     * Walks container boxes inside `moov` and adjusts all `stco` and `co64` chunk offsets whose
     * original target lies before [originalMoovOffset].
     *
     * Returns the total number of patched chunk entries, or `-1` if a 32-bit `stco` overflow would occur.
     */
    private fun patchChunkOffsetsInMoov(
        moovBytes: ByteArray,
        startOffset: Int,
        endOffset: Int,
        shiftDelta: Long,
        originalMoovOffset: Long,
    ): Int {
        var totalPatched = 0
        var pos = startOffset

        while (pos + 8 <= endOffset) {
            val (boxSize, headerSize) = readBoxHeader(moovBytes, pos, endOffset) ?: break
            val type = String(moovBytes, pos + 4, 4, Charsets.ISO_8859_1)
            val contentStart = pos + headerSize
            val boxEnd = pos + boxSize

            when {
                type in CONTAINER_ATOMS -> {
                    val sub = patchChunkOffsetsInMoov(
                        moovBytes = moovBytes,
                        startOffset = contentStart,
                        endOffset = boxEnd,
                        shiftDelta = shiftDelta,
                        originalMoovOffset = originalMoovOffset,
                    )
                    if (sub < 0) return -1
                    totalPatched += sub
                }
                type == "stco" -> {
                    // FullBox: 4 bytes version+flags, 4 bytes entry_count, entry_count * 4 bytes uint32 offset
                    if (contentStart + 8 <= boxEnd) {
                        val entryCount = readUnsignedInt32(moovBytes, contentStart + 4).toInt()
                        val tableStart = contentStart + 8
                        val tableEnd = tableStart + entryCount * 4
                        if (entryCount >= 0 && tableEnd <= boxEnd) {
                            for (i in 0 until entryCount) {
                                val entryPos = tableStart + i * 4
                                val oldOffset = readUnsignedInt32(moovBytes, entryPos)
                                if (oldOffset < originalMoovOffset) {
                                    val newOffset = oldOffset + shiftDelta
                                    if (newOffset > 0xFFFFFFFFL) {
                                        return -1
                                    }
                                    writeUnsignedInt32(moovBytes, entryPos, newOffset)
                                    totalPatched++
                                }
                            }
                        }
                    }
                }
                type == "co64" -> {
                    // FullBox: 4 bytes version+flags, 4 bytes entry_count, entry_count * 8 bytes uint64 offset
                    if (contentStart + 8 <= boxEnd) {
                        val entryCount = readUnsignedInt32(moovBytes, contentStart + 4).toInt()
                        val tableStart = contentStart + 8
                        val tableEnd = tableStart + entryCount * 8
                        if (entryCount >= 0 && tableEnd <= boxEnd) {
                            for (i in 0 until entryCount) {
                                val entryPos = tableStart + i * 8
                                val oldOffset = readInt64(moovBytes, entryPos)
                                if (oldOffset < originalMoovOffset) {
                                    val newOffset = oldOffset + shiftDelta
                                    writeInt64(moovBytes, entryPos, newOffset)
                                    totalPatched++
                                }
                            }
                        }
                    }
                }
            }

            pos = boxEnd
        }

        return totalPatched
    }

    private fun readBoxHeader(bytes: ByteArray, pos: Int, limit: Int): Pair<Int, Int>? {
        if (pos + 8 > limit) return null
        val rawSize = readUnsignedInt32(bytes, pos)
        val (sizeLong, headerSize) = when (rawSize) {
            0L -> (limit - pos).toLong() to 8
            1L -> {
                if (pos + 16 > limit) return null
                readInt64(bytes, pos + 8) to 16
            }
            else -> rawSize to 8
        }
        if (sizeLong < headerSize || pos + sizeLong > limit) return null
        return sizeLong.toInt() to headerSize
    }

    private fun copyRange(
        raf: RandomAccessFile,
        startOffset: Long,
        length: Long,
        out: FileOutputStream,
        buffer: ByteArray,
    ) {
        raf.seek(startOffset)
        var remaining = length
        while (remaining > 0L) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = raf.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun readUnsignedInt32(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    private fun writeUnsignedInt32(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = ((value ushr 24) and 0xFFL).toByte()
        bytes[offset + 1] = ((value ushr 16) and 0xFFL).toByte()
        bytes[offset + 2] = ((value ushr 8) and 0xFFL).toByte()
        bytes[offset + 3] = (value and 0xFFL).toByte()
    }

    private fun readInt64(bytes: ByteArray, offset: Int): Long {
        return ByteBuffer.wrap(bytes, offset, 8).order(ByteOrder.BIG_ENDIAN).long
    }

    private fun writeInt64(bytes: ByteArray, offset: Int, value: Long) {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()
        System.arraycopy(buf, 0, bytes, offset, 8)
    }
}
