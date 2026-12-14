package com.example.domain

/**
 * Canonical per-chat identifiers for Hardware Ghost Mode (FLAG_SECURE).
 */
object GhostChatKey {
    fun direct(partnerId: String): String = "dm:${partnerId.trim()}"
    fun group(groupId: String): String = "group:${groupId.trim()}"
}

enum class ScrubbedMediaKind {
    IMAGE,
    VIDEO,
    THUMBNAIL,
}

data class ExifStripReport(
    val fileKind: ScrubbedMediaKind,
    val tagsStrippedCount: Int,
    val hadGpsCoordinates: Boolean,
    val hadDeviceInfo: Boolean,
    val hadDateTime: Boolean,
    val stripVerified: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class GhostShieldStats(
    val photosScrubbed: Int = 0,
    val videosScrubbed: Int = 0,
    val totalTagsStripped: Int = 0,
    val gpsLeaksBlocked: Int = 0,
    val lastReport: ExifStripReport? = null,
) {
    val totalUploadsProtected: Int
        get() = photosScrubbed + videosScrubbed
}

data class DecoyStarterCard(
    val id: String,
    val authorHandle: String,
    val location: String,
    val caption: String,
    val accentHex: Long,
    val likeCount: Int,
    val timeLabel: String,
)

/**
 * Clean, zero-trace starter content displayed when a user unlocks with their
 * secondary Decoy PIN/Pattern without linking a second real account.
 */
object DecoyVaultDefaults {
    const val DUMMY_HANDLE = "studio.notes"
    const val DUMMY_BIO = "Minimalist architecture, monochrome coffee & daily sketches."

    val starterFeed: List<DecoyStarterCard> = listOf(
        DecoyStarterCard(
            id = "decoy_1",
            authorHandle = "nordic.forms",
            location = "Copenhagen",
            caption = "Morning concrete shadows across the courtyard skylight.",
            accentHex = 0xFF38BDF8L,
            likeCount = 142,
            timeLabel = "2h",
        ),
        DecoyStarterCard(
            id = "decoy_2",
            authorHandle = "espresso.ritual",
            location = "Kyoto",
            caption = "Single-origin pour over before the rain starts.",
            accentHex = 0xFFF59E0BL,
            likeCount = 89,
            timeLabel = "5h",
        ),
        DecoyStarterCard(
            id = "decoy_3",
            authorHandle = "mono.frames",
            location = "Zurich",
            caption = "Glass reflections on the tram line at dusk.",
            accentHex = 0xFF34D399L,
            likeCount = 214,
            timeLabel = "1d",
        ),
    )
}

/**
 * Sensitive EXIF / XMP / GPS / Camera hardware tags stripped automatically from every
 * uploaded image in MediaProcessor before bytes ever leave the device.
 */
object GhostExifScrubPolicy {
    val GPS_TAGS: List<String> = listOf(
        "GPSLatitude",
        "GPSLatitudeRef",
        "GPSLongitude",
        "GPSLongitudeRef",
        "GPSAltitude",
        "GPSAltitudeRef",
        "GPSTimeStamp",
        "GPSDateStamp",
        "GPSProcessingMethod",
        "GPSAreaInformation",
        "GPSSpeed",
        "GPSSpeedRef",
        "GPSTrack",
        "GPSTrackRef",
        "GPSImgDirection",
        "GPSImgDirectionRef",
        "GPSDestLatitude",
        "GPSDestLatitudeRef",
        "GPSDestLongitude",
        "GPSDestLongitudeRef",
        "GPSMapDatum",
        "GPSVersionID",
    )

    val DEVICE_TAGS: List<String> = listOf(
        "Make",
        "Model",
        "Software",
        "Artist",
        "Copyright",
        "CameraOwnerName",
        "BodySerialNumber",
        "LensMake",
        "LensModel",
        "LensSerialNumber",
        "MakerNote",
        "UserComment",
        "ImageDescription",
        "ImageUniqueID",
        "Xmp",
    )

    val DATETIME_TAGS: List<String> = listOf(
        "DateTime",
        "DateTimeOriginal",
        "DateTimeDigitized",
        "SubSecTime",
        "SubSecTimeOriginal",
        "SubSecTimeDigitized",
        "OffsetTime",
        "OffsetTimeOriginal",
        "OffsetTimeDigitized",
    )

    val ALL_SENSITIVE_EXIF_TAGS: List<String> = GPS_TAGS + DEVICE_TAGS + DATETIME_TAGS

    /**
     * Scans raw ISO BMFF / QuickTime MP4 bytes for GPS location atom markers (`©xyz` / `loci`)
     * and scrubs their coordinate payloads in place without altering container atom sizes or offsets.
     *
     * Returns the count of location atoms neutralized.
     */
    fun scrubMp4LocationAtomsInBytes(bytes: ByteArray): Int {
        if (bytes.size < 16) return 0
        // QuickTime GPS atom fourCC: 0xA9 'x' 'y' 'z' and 3GPP 'l' 'o' 'c' 'i'
        val xyzSig = byteArrayOf(0xA9.toByte(), 'x'.code.toByte(), 'y'.code.toByte(), 'z'.code.toByte())
        val lociSig = byteArrayOf('l'.code.toByte(), 'o'.code.toByte(), 'c'.code.toByte(), 'i'.code.toByte())
        var scrubbed = 0
        var i = 4
        while (i <= bytes.size - 8) {
            val isXyz = matchesAt(bytes, i, xyzSig)
            val isLoci = !isXyz && matchesAt(bytes, i, lociSig)
            if (isXyz || isLoci) {
                val boxSize = readBigEndianInt(bytes, i - 4)
                if (boxSize in 12..1024 && (i - 4 + boxSize) <= bytes.size) {
                    // Zero coordinate payload bytes while keeping the box header intact
                    val payloadStart = i + 4
                    val payloadEnd = i - 4 + boxSize
                    for (p in payloadStart until payloadEnd) {
                        bytes[p] = 0
                    }
                    scrubbed++
                    i = payloadEnd + 4
                    continue
                }
            }
            i++
        }
        return scrubbed
    }

    private fun matchesAt(data: ByteArray, offset: Int, sig: ByteArray): Boolean {
        for (j in sig.indices) {
            if (data[offset + j] != sig[j]) return false
        }
        return true
    }

    private fun readBigEndianInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }
}

/**
 * Reference-counted token tracker for Android FLAG_SECURE so nested screens/dialogs
 * never accidentally drop hardware screenshot blocking while another Ghost surface is visible.
 */
class GhostSecureTokenCounter {
    private val activeTokens = linkedSetOf<String>()

    @Synchronized
    fun acquire(token: String): Boolean {
        if (token.isNotBlank()) activeTokens.add(token)
        return activeTokens.isNotEmpty()
    }

    @Synchronized
    fun release(token: String): Boolean {
        activeTokens.remove(token)
        return activeTokens.isNotEmpty()
    }

    @Synchronized
    fun isSecured(): Boolean = activeTokens.isNotEmpty()

    @Synchronized
    fun activeCount(): Int = activeTokens.size
}
