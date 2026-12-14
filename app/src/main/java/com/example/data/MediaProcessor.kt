package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.domain.ExifStripReport
import com.example.domain.MediaType
import com.example.domain.ScrubbedMediaKind
import com.example.domain.StegoLayerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class InspectedMedia(
    val uri: Uri,
    val mediaType: MediaType,
    val durationMs: Long,
    val aspectRatio: Float,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val previewThumbnailFile: File? = null,
)

data class ProcessedMedia(
    val mediaFile: File,
    val mimeType: String,
    val thumbnailFile: File?,
    val durationMs: Long,
    val aspectRatio: Float,
    val videoReport: VideoProcessingReport? = null,
    val exifReport: ExifStripReport? = null,
    val preserveLosslessBytes: Boolean = false,
) {
    fun cleanup() {
        runCatching { mediaFile.delete() }
        runCatching { thumbnailFile?.delete() }
    }
}

class MediaProcessor(
    private val context: Context,
    private val ghostShieldManager: GhostModeShieldManager? = null,
    private val steganographyManager: SteganographyManager? = null,
) {
    val appContext: Context
        get() = context.applicationContext

    val videoPipeline: VideoProcessingPipeline = VideoProcessingPipeline(context.applicationContext)

    suspend fun inspectUri(uri: Uri): InspectedMedia = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val isVideo = mime.startsWith("video/", ignoreCase = true) ||
            uri.toString().endsWith(".mp4", ignoreCase = true) ||
            uri.toString().endsWith(".mov", ignoreCase = true) ||
            uri.toString().endsWith(".mkv", ignoreCase = true) ||
            uri.toString().endsWith(".webm", ignoreCase = true)

        if (isVideo) {
            val meta = videoPipeline.inspectVideo(uri)
            val previewThumb = runCatching {
                videoPipeline.extractThumbnail(
                    uri = uri,
                    durationHintMs = meta.durationMs,
                    maxEdgePx = 480,
                )
            }.getOrNull()
            InspectedMedia(
                uri = uri,
                mediaType = MediaType.VIDEO,
                durationMs = meta.durationMs,
                aspectRatio = meta.aspectRatio,
                width = meta.width,
                height = meta.height,
                sizeBytes = meta.sizeBytes,
                previewThumbnailFile = previewThumb,
            )
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching {
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            }
            val rotation = readExifRotation(uri)
            val rawW = if (bounds.outWidth > 0) bounds.outWidth else 1080
            val rawH = if (bounds.outHeight > 0) bounds.outHeight else 1080
            val (w, h) = if (rotation == 90 || rotation == 270) rawH to rawW else rawW to rawH
            val ratio = (w.toFloat() / h.toFloat().coerceAtLeast(1f)).coerceIn(0.65f, 1.9f)
            InspectedMedia(
                uri = uri,
                mediaType = MediaType.IMAGE,
                durationMs = 0L,
                aspectRatio = ratio,
                width = w,
                height = h,
            )
        }
    }

    suspend fun extractVideoCoverPreview(
        uri: Uri,
        timestampMs: Long,
        durationMs: Long,
    ): File? = videoPipeline.extractThumbnail(
        uri = uri,
        preferredTimestampMs = timestampMs,
        durationHintMs = durationMs,
        maxEdgePx = 480,
    )?.also { thumb ->
        ExifMetadataScrubber.scrubAndVerifyJpeg(thumb, kind = ScrubbedMediaKind.THUMBNAIL)
    }

    suspend fun compressImage(
        uri: Uri,
        stegoLayer: StegoLayerInput? = null,
    ): ProcessedMedia = withContext(Dispatchers.IO) {
        // Audit source EXIF/GPS tags before decoding so we accurately track stripped metadata
        val sourceAudit = ExifMetadataScrubber.auditSourceUri(context, uri)

        val bitmap: Bitmap = decodeImageBitmap(uri)
            ?: throw IllegalStateException("Could not decode the selected photo. Try another image.")

        val scaled = scaleDownIfNeeded(bitmap, MAX_IMAGE_EDGE)
        if (scaled !== bitmap) bitmap.recycle()

        val ratio = (scaled.width.toFloat() / scaled.height.toFloat().coerceAtLeast(1f))
            .coerceIn(0.65f, 1.9f)

        val outDir = File(context.cacheDir, "processed").apply { mkdirs() }
        val activeStegoLayer = stegoLayer?.takeIf { it.isReady }

        if (activeStegoLayer != null && steganographyManager != null) {
            val stegoBitmap = steganographyManager.embedIntoCoverBitmap(scaled, activeStegoLayer)
            if (stegoBitmap !== scaled) scaled.recycle()

            val outFile = File(outDir, "img_stego_${UUID.randomUUID()}.png")
            FileOutputStream(outFile).use { stream ->
                val ok = stegoBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                if (!ok) throw IllegalStateException("Failed to encode lossless steganographic PNG.")
            }
            stegoBitmap.recycle()

            val exifReport = ExifStripReport(
                fileKind = ScrubbedMediaKind.IMAGE,
                tagsStrippedCount = sourceAudit.sensitiveTagCount,
                hadGpsCoordinates = sourceAudit.hadGps,
                hadDeviceInfo = sourceAudit.hadDevice,
                hadDateTime = sourceAudit.hadDateTime,
                stripVerified = true,
                timestampMs = System.currentTimeMillis(),
            )
            ghostShieldManager?.recordStripReport(exifReport)

            return@withContext ProcessedMedia(
                mediaFile = outFile,
                mimeType = "image/png",
                thumbnailFile = null,
                durationMs = 0L,
                aspectRatio = ratio,
                exifReport = exifReport,
                preserveLosslessBytes = true,
            )
        }

        val outFile = File(outDir, "img_${UUID.randomUUID()}.jpg")

        FileOutputStream(outFile).use { stream ->
            val ok = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            if (!ok) throw IllegalStateException("Failed to encode compressed JPEG image.")
        }
        scaled.recycle()

        // Hardware Anti-Leak Shield: scrub & verify zero GPS/EXIF/camera metadata remains before upload
        val exifReport = ExifMetadataScrubber.scrubAndVerifyJpeg(
            jpegFile = outFile,
            sourceAudit = sourceAudit,
            kind = ScrubbedMediaKind.IMAGE,
        )
        ghostShieldManager?.recordStripReport(exifReport)

        ProcessedMedia(
            mediaFile = outFile,
            mimeType = "image/jpeg",
            thumbnailFile = null,
            durationMs = 0L,
            aspectRatio = ratio,
            exifReport = exifReport,
        )
    }

    suspend fun processVideo(
        uri: Uri,
        profile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
        thumbnailTimestampMs: Long? = null,
        onProgress: (VideoProcessingProgress) -> Unit = {},
    ): ProcessedMedia {
        val result = videoPipeline.processVideoForUpload(
            uri = uri,
            profile = profile,
            thumbnailTimestampMs = thumbnailTimestampMs,
            onProgress = onProgress,
        )
        // Strip QuickTime/MP4 GPS location atoms and scrub cover thumbnail EXIF before upload
        val videoExifReport = withContext(Dispatchers.IO) {
            result.thumbnailFile?.let { thumb ->
                ExifMetadataScrubber.scrubAndVerifyJpeg(thumb, kind = ScrubbedMediaKind.THUMBNAIL)
            }
            ExifMetadataScrubber.scrubMp4LocationMetadata(result.videoFile)
        }
        ghostShieldManager?.recordStripReport(videoExifReport)

        return ProcessedMedia(
            mediaFile = result.videoFile,
            mimeType = result.mimeType,
            thumbnailFile = result.thumbnailFile,
            durationMs = result.durationMs,
            aspectRatio = result.aspectRatio,
            videoReport = result.report,
            exifReport = videoExifReport,
        )
    }

    suspend fun compressVideo(
        uri: Uri,
        onProgress: (Int) -> Unit,
    ): ProcessedMedia = processVideo(
        uri = uri,
        profile = VideoExportProfile.STANDARD_720P,
        onProgress = { progress -> onProgress(progress.percent) },
    )

    private fun decodeImageBitmap(uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > MAX_IMAGE_EDGE && w > 0 && h > 0) {
                        val scale = MAX_IMAGE_EDGE.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            max(1, (w * scale).roundToInt()),
                            max(1, (h * scale).roundToInt()),
                        )
                    }
                }
            }.onFailure {
                Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory: ${it.message}")
            }.getOrNull()

            if (decoded != null) return decoded
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open the selected image.")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }

        val sampleSize = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE)
        } else {
            1
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val rotated = rotateBitmapIfNeeded(decoded, readExifRotation(uri))
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun readExifRotation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / longest.toFloat()
        val targetW = max(1, (bitmap.width * scale).roundToInt())
        val targetH = max(1, (bitmap.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while ((longest / inSampleSize) > maxEdge * 2) {
            inSampleSize *= 2
        }
        return min(inSampleSize, 16)
    }

    private companion object {
        const val TAG = "MediaProcessor"
        const val MAX_IMAGE_EDGE = 1440
        const val JPEG_QUALITY = 82
    }
}
