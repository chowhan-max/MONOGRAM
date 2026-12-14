package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Target video export quality presets for web-optimized H.264/AAC MP4 output.
 */
enum class VideoExportProfile(
    val shortSidePx: Int,
    val targetVideoBitrateBps: Int,
    val maxFrameRateFps: Float,
    val label: String,
    val resolutionTag: String,
) {
    COMPACT_540P(
        shortSidePx = 540,
        targetVideoBitrateBps = 1_600_000,
        maxFrameRateFps = 30f,
        label = "540p Compact",
        resolutionTag = "540p",
    ),
    STANDARD_720P(
        shortSidePx = 720,
        targetVideoBitrateBps = 2_800_000,
        maxFrameRateFps = 30f,
        label = "720p Standard",
        resolutionTag = "720p",
    ),
    HD_1080P(
        shortSidePx = 1080,
        targetVideoBitrateBps = 5_000_000,
        maxFrameRateFps = 30f,
        label = "1080p HD",
        resolutionTag = "1080p",
    ),
}

enum class VideoProcessingStage {
    ANALYZING,
    EXTRACTING_THUMBNAIL,
    COMPRESSING_VIDEO,
    OPTIMIZING_WEB_MP4,
    COMPLETED,
}

data class VideoProcessingProgress(
    val stage: VideoProcessingStage,
    val percent: Int,
    val detail: String,
)

data class VideoMetadata(
    val width: Int,
    val height: Int,
    val rawWidth: Int,
    val rawHeight: Int,
    val rotationDegrees: Int,
    val durationMs: Long,
    val bitrateBps: Int,
    val frameRate: Float,
    val sizeBytes: Long,
    val aspectRatio: Float,
    val mimeType: String,
) {
    val shortSide: Int get() = min(width, height)
    val resolutionLabel: String get() = "${width}×${height}"
}

data class TargetVideoDimensions(
    val width: Int,
    val height: Int,
    val needsResize: Boolean,
)

data class VideoProcessingReport(
    val originalBytes: Long,
    val processedBytes: Long,
    val originalWidth: Int,
    val originalHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val videoCodec: String,
    val audioCodec: String,
    val isFastStartOptimized: Boolean,
    val thumbnailBytes: Long,
    val profile: VideoExportProfile,
    val usedTranscode: Boolean,
    val processingTimeMs: Long,
) {
    val savedBytes: Long get() = (originalBytes - processedBytes).coerceAtLeast(0L)
    val savedPercent: Int
        get() = if (originalBytes > 0L && processedBytes in 1L until originalBytes) {
            (((originalBytes - processedBytes) * 100L) / originalBytes).toInt().coerceIn(0, 99)
        } else {
            0
        }

    fun formatCompactSummary(): String {
        val outRes = "${outputWidth}×${outputHeight}"
        val sizeText = VideoProcessingPipeline.formatFileSize(processedBytes)
        val fastStartTag = if (isFastStartOptimized) "FastStart" else "MP4"
        return if (savedPercent >= 5) {
            "$outRes • $sizeText (-$savedPercent%) • $fastStartTag"
        } else {
            "$outRes • $sizeText • $fastStartTag"
        }
    }
}

data class ProcessedVideoResult(
    val videoFile: File,
    val mimeType: String,
    val thumbnailFile: File?,
    val durationMs: Long,
    val aspectRatio: Float,
    val report: VideoProcessingReport,
)

/**
 * End-to-end on-device video processing pipeline executed before any video reaches storage or the database:
 *
 * 1. **Inspect & Validate**: Extracts display dimensions (rotation-corrected), duration, bitrate,
 *    frame rate, and source file size. Enforces max duration.
 * 2. **Smart Thumbnail Extraction**: Evaluates candidate frames (or a user-chosen cover timestamp)
 *    with luminance/contrast scoring to avoid black fade-in frames, then writes a crisp JPEG thumbnail.
 * 3. **Standard Resolution Compression (720p default)**: Transcodes via Jetpack Media3 `Transformer`
 *    into universally web-playable H.264 (AVC) + AAC MP4 with aspect-aware downscaling (no upscaling,
 *    even dimensions for hardware encoder compatibility), adaptive bitrate control, 30fps cap,
 *    and OpenGL HDR-to-SDR tone-mapping. Includes automatic safe-mode retry if a device codec rejects
 *    advanced encoder settings.
 * 4. **Web-Optimized MP4 FastStart**: Relocates the ISO BMFF `moov` metadata atom ahead of `mdat`
 *    (rewriting `stco`/`co64` chunk offsets) so browsers and mobile players begin progressive streaming
 *    immediately on first byte.
 */
class VideoProcessingPipeline(private val context: Context) {

    private val workDir: File
        get() = File(context.cacheDir, "processed").apply { mkdirs() }

    /**
     * Inspects metadata for a local video [uri] without decoding video frames.
     */
    suspend fun inspectVideo(uri: Uri): VideoMetadata = withContext(Dispatchers.IO) {
        val sizeBytes = queryUriSizeBytes(uri)
        val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "video/mp4" }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.takeIf { it > 0 } ?: 720
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.takeIf { it > 0 } ?: 1280
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.takeIf { it > 0 } ?: 0
            val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()?.takeIf { it > 0f }
            val frameCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                    ?.toLongOrNull()?.takeIf { it > 0L }
            } else {
                null
            }
            val derivedFps = if (frameCount != null && durationMs > 0L) {
                (frameCount * 1000f) / durationMs.toFloat()
            } else {
                30f
            }
            val fps = (captureFps ?: derivedFps).coerceIn(10f, 240f)

            val (displayW, displayH) = if (rotation == 90 || rotation == 270) {
                rawH to rawW
            } else {
                rawW to rawH
            }
            val ratio = (displayW.toFloat() / displayH.toFloat().coerceAtLeast(1f)).coerceIn(0.5f, 2.0f)

            VideoMetadata(
                width = displayW,
                height = displayH,
                rawWidth = rawW,
                rawHeight = rawH,
                rotationDegrees = rotation,
                durationMs = durationMs,
                bitrateBps = bitrate,
                frameRate = fps,
                sizeBytes = sizeBytes,
                aspectRatio = ratio,
                mimeType = mime,
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Extracts a representative cover thumbnail JPEG from [uri].
     *
     * If [preferredTimestampMs] is provided, captures that specific frame; otherwise evaluates
     * multiple candidate timestamps and chooses the clearest non-black frame.
     */
    suspend fun extractThumbnail(
        uri: Uri,
        preferredTimestampMs: Long? = null,
        durationHintMs: Long = 0L,
        maxEdgePx: Int = MAX_THUMBNAIL_EDGE,
    ): File? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = durationHintMs.takeIf { it > 0L }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L

            val chosenFrame: Bitmap? = if (preferredTimestampMs != null) {
                val clampedUs = preferredTimestampMs.coerceIn(0L, durationMs.coerceAtLeast(0L)) * 1_000L
                retriever.getFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            } else {
                pickBestRepresentativeFrame(retriever, durationMs)
            }

            val frame = chosenFrame ?: return@withContext null
            val scaled = scaleDownBitmap(frame, maxEdgePx)
            if (scaled !== frame) frame.recycle()

            val thumbFile = File(workDir, "thumb_${UUID.randomUUID()}.jpg")
            FileOutputStream(thumbFile).use { out ->
                val encoded = scaled.compress(Bitmap.CompressFormat.JPEG, THUMBNAIL_JPEG_QUALITY, out)
                if (!encoded) {
                    scaled.recycle()
                    runCatching { thumbFile.delete() }
                    return@withContext null
                }
            }
            scaled.recycle()
            thumbFile
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail extraction failed: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Runs the complete video processing pipeline:
     * inspect -> extract thumbnail -> compress & transcode to target resolution (default 720p H.264/AAC)
     * -> relocate `moov` atom for web FastStart streaming.
     */
    @OptIn(UnstableApi::class)
    suspend fun processVideoForUpload(
        uri: Uri,
        profile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
        thumbnailTimestampMs: Long? = null,
        onProgress: (VideoProcessingProgress) -> Unit = {},
    ): ProcessedVideoResult {
        val startedAtMs = System.currentTimeMillis()
        cleanupStaleCacheFiles()

        // Stage 1: Analyze source video
        onProgress(
            VideoProcessingProgress(
                stage = VideoProcessingStage.ANALYZING,
                percent = 3,
                detail = "Analyzing video stream…",
            ),
        )
        val metadata = inspectVideo(uri)
        if (metadata.durationMs > MAX_VIDEO_DURATION_MS) {
            throw IllegalArgumentException("Videos must be 60 seconds or shorter.")
        }

        val targetDims = computeTargetResolution(
            sourceWidth = metadata.width,
            sourceHeight = metadata.height,
            maxShortSide = profile.shortSidePx,
        )
        val targetBitrateBps = computeTargetBitrate(
            outputWidth = targetDims.width,
            outputHeight = targetDims.height,
            durationMs = metadata.durationMs,
            profile = profile,
            sourceBitrateBps = metadata.bitrateBps,
        )

        // Stage 2: Extract representative cover thumbnail
        onProgress(
            VideoProcessingProgress(
                stage = VideoProcessingStage.EXTRACTING_THUMBNAIL,
                percent = 10,
                detail = "Extracting cover thumbnail…",
            ),
        )
        val thumbnailFile = extractThumbnail(
            uri = uri,
            preferredTimestampMs = thumbnailTimestampMs,
            durationHintMs = metadata.durationMs,
        )

        // Stage 3: Transcode & compress to standard resolution H.264 / AAC MP4
        onProgress(
            VideoProcessingProgress(
                stage = VideoProcessingStage.COMPRESSING_VIDEO,
                percent = 15,
                detail = "Compressing to ${profile.resolutionTag} (H.264/AAC)…",
            ),
        )

        val transcodedFile = File(workDir, "vid_enc_${UUID.randomUUID()}.mp4")
        val shouldCapFrameRate = metadata.frameRate > (profile.maxFrameRateFps + 4f)
        var usedTranscode = false

        // Primary attempt: Full pipeline (target bitrate, aspect-aware scaling, 30fps cap, HDR->SDR tone-map)
        usedTranscode = tryTranscode(
            uri = uri,
            outputFile = transcodedFile,
            targetDims = targetDims,
            targetBitrateBps = targetBitrateBps,
            capFrameRateFps = if (shouldCapFrameRate) profile.maxFrameRateFps else null,
            toneMapHdrToSdr = true,
            onTranscodePct = { pct ->
                val mapped = 15 + ((pct * 72) / 100)
                onProgress(
                    VideoProcessingProgress(
                        stage = VideoProcessingStage.COMPRESSING_VIDEO,
                        percent = mapped.coerceIn(15, 87),
                        detail = "Compressing to ${profile.resolutionTag} ($pct%)…",
                    ),
                )
            },
        )

        // Retry fallback 1: Simpler Transformer config (no FrameDropEffect, default encoder bitrate & HDR)
        if (!usedTranscode) {
            Log.w(TAG, "Primary Media3 transcode failed; retrying with safe-mode Transformer config.")
            runCatching { transcodedFile.delete() }
            usedTranscode = tryTranscode(
                uri = uri,
                outputFile = transcodedFile,
                targetDims = targetDims,
                targetBitrateBps = null,
                capFrameRateFps = null,
                toneMapHdrToSdr = false,
                onTranscodePct = { pct ->
                    val mapped = 15 + ((pct * 72) / 100)
                    onProgress(
                        VideoProcessingProgress(
                            stage = VideoProcessingStage.COMPRESSING_VIDEO,
                            percent = mapped.coerceIn(15, 87),
                            detail = "Compressing video ($pct%)…",
                        ),
                    )
                },
            )
        }

        // Fallback 2: Direct validated copy if hardware/software codecs are unavailable on device
        val preFastStartFile = if (usedTranscode) {
            transcodedFile
        } else {
            runCatching { transcodedFile.delete() }
            val copied = File(workDir, "vid_src_${UUID.randomUUID()}.mp4")
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(copied).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Unable to read selected video.")
            }
            if (copied.length() > MAX_VIDEO_BYTES) {
                runCatching { copied.delete() }
                runCatching { thumbnailFile?.delete() }
                throw IllegalStateException("Video exceeds the 50 MB upload limit and could not be transcoded.")
            }
            copied
        }

        if (preFastStartFile.length() > MAX_VIDEO_BYTES) {
            runCatching { preFastStartFile.delete() }
            runCatching { thumbnailFile?.delete() }
            throw IllegalStateException("Compressed video exceeds the 50 MB upload limit.")
        }

        // Stage 4: Optimize MP4 container layout for progressive web streaming (moov before mdat)
        onProgress(
            VideoProcessingProgress(
                stage = VideoProcessingStage.OPTIMIZING_WEB_MP4,
                percent = 90,
                detail = "Optimizing MP4 for instant web streaming…",
            ),
        )

        val fastStartCandidate = File(workDir, "vid_web_${UUID.randomUUID()}.mp4")
        val (finalVideoFile, isFastStart) = withContext(Dispatchers.IO) {
            when (val opt = Mp4FastStartOptimizer.optimize(preFastStartFile, fastStartCandidate)) {
                is FastStartResult.Relocated -> {
                    Log.d(
                        TAG,
                        "FastStart relocated moov (${opt.moovSizeBytes} B, patched ${opt.patchedChunkOffsets} chunk offsets)",
                    )
                    runCatching { preFastStartFile.delete() }
                    opt.outputFile to true
                }
                is FastStartResult.AlreadyOptimized -> {
                    runCatching { fastStartCandidate.delete() }
                    preFastStartFile to true
                }
                is FastStartResult.Skipped -> {
                    Log.d(TAG, "FastStart skipped: ${opt.reason}")
                    runCatching { fastStartCandidate.delete() }
                    preFastStartFile to Mp4FastStartOptimizer.isFastStartOptimized(preFastStartFile)
                }
            }
        }

        val finalMeta = runCatching { inspectFileDimensions(finalVideoFile) }.getOrNull()
        val finalWidth = finalMeta?.first ?: targetDims.width
        val finalHeight = finalMeta?.second ?: targetDims.height
        val finalRatio = (finalWidth.toFloat() / finalHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.5f, 2.0f)

        val report = VideoProcessingReport(
            originalBytes = metadata.sizeBytes.takeIf { it > 0L } ?: finalVideoFile.length(),
            processedBytes = finalVideoFile.length(),
            originalWidth = metadata.width,
            originalHeight = metadata.height,
            outputWidth = finalWidth,
            outputHeight = finalHeight,
            videoCodec = "H.264 / AVC",
            audioCodec = "AAC-LC",
            isFastStartOptimized = isFastStart,
            thumbnailBytes = thumbnailFile?.length() ?: 0L,
            profile = profile,
            usedTranscode = usedTranscode,
            processingTimeMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L),
        )

        onProgress(
            VideoProcessingProgress(
                stage = VideoProcessingStage.COMPLETED,
                percent = 100,
                detail = "Ready • ${report.formatCompactSummary()}",
            ),
        )

        return ProcessedVideoResult(
            videoFile = finalVideoFile,
            mimeType = "video/mp4",
            thumbnailFile = thumbnailFile,
            durationMs = metadata.durationMs.coerceAtMost(60_000L),
            aspectRatio = finalRatio,
            report = report,
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun tryTranscode(
        uri: Uri,
        outputFile: File,
        targetDims: TargetVideoDimensions,
        targetBitrateBps: Int?,
        capFrameRateFps: Float?,
        toneMapHdrToSdr: Boolean,
        onTranscodePct: (Int) -> Unit,
    ): Boolean {
        return try {
            transcodeWithMedia3(
                uri = uri,
                outputFile = outputFile,
                targetDims = targetDims,
                targetBitrateBps = targetBitrateBps,
                capFrameRateFps = capFrameRateFps,
                toneMapHdrToSdr = toneMapHdrToSdr,
                onTranscodePct = onTranscodePct,
            )
            outputFile.exists() && outputFile.length() in 1L..MAX_VIDEO_BYTES
        } catch (e: Exception) {
            Log.w(TAG, "Media3 Transformer pass failed: ${e.message}")
            runCatching { outputFile.delete() }
            false
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeWithMedia3(
        uri: Uri,
        outputFile: File,
        targetDims: TargetVideoDimensions,
        targetBitrateBps: Int?,
        capFrameRateFps: Float?,
        toneMapHdrToSdr: Boolean,
        onTranscodePct: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var finished = false

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!finished) {
                        finished = true
                        onTranscodePct(100)
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    if (!finished) {
                        finished = true
                        if (continuation.isActive) continuation.resumeWithException(exportException)
                    }
                }
            }

            val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
            if (targetBitrateBps != null) {
                val videoSettings = VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrateBps)
                    .build()
                encoderFactoryBuilder.setRequestedVideoEncoderSettings(videoSettings)
            }

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactoryBuilder.build())
                .addListener(listener)
                .build()

            val videoEffects = mutableListOf<Effect>()
            if (targetDims.needsResize) {
                videoEffects += Presentation.createForHeight(targetDims.height)
            }
            if (capFrameRateFps != null) {
                videoEffects += FrameDropEffect.createDefaultFrameDropEffect(capFrameRateFps)
            }

            val mediaItem = MediaItem.fromUri(uri)
            val editedItem = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            if (toneMapHdrToSdr) {
                val composition = Composition.Builder(EditedMediaItemSequence(editedItem))
                    .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                    .build()
                transformer.start(composition, outputFile.absolutePath)
            } else {
                transformer.start(editedItem, outputFile.absolutePath)
            }

            val poller = object : Runnable {
                override fun run() {
                    if (finished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onTranscodePct(progressHolder.progress.coerceIn(0, 99))
                    }
                    if (!finished && state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        mainHandler.postDelayed(this, 200L)
                    }
                }
            }
            mainHandler.postDelayed(poller, 200L)

            continuation.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
                runCatching { outputFile.delete() }
            }
        }
    }

    /**
     * Evaluates up to 3 candidate keyframes and selects the clearest, non-black frame
     * using brightness + luminance variance scoring.
     */
    private fun pickBestRepresentativeFrame(
        retriever: MediaMetadataRetriever,
        durationMs: Long,
    ): Bitmap? {
        val candidateTimesUs = if (durationMs > 1_500L) {
            listOf(
                (durationMs * 120L).coerceAtMost(durationMs * 1000L - 100_000L), // ~12%
                (durationMs * 280L).coerceAtMost(durationMs * 1000L - 100_000L), // ~28%
                500_000L.coerceAtMost(durationMs * 1000L / 2L),                  // 0.5s
            ).distinct()
        } else {
            listOf((durationMs * 500L).coerceAtLeast(0L), 0L).distinct()
        }

        var bestBitmap: Bitmap? = null
        var bestScore = -1.0

        for (timeUs in candidateTimesUs) {
            val frame = runCatching {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull() ?: continue

            val score = scoreFrameQuality(frame)
            if (score > bestScore) {
                bestBitmap?.recycle()
                bestBitmap = frame
                bestScore = score
            } else {
                frame.recycle()
            }

            // Early exit if frame is already clearly lit and rich in detail
            if (bestScore >= 1200.0) break
        }

        return bestBitmap ?: runCatching { retriever.getFrameAtTime(0L) }.getOrNull()
    }

    /**
     * Computes a fast quality score combining mid-tone brightness and pixel luminance variance
     * on a tiny 32×32 downsample so pitch-black fade-ins and flat solid frames score near zero.
     */
    private fun scoreFrameQuality(bitmap: Bitmap): Double {
        val sample = Bitmap.createScaledBitmap(bitmap, 32, 32, false)
        return try {
            val pixels = IntArray(32 * 32)
            sample.getPixels(pixels, 0, 32, 0, 0, 32, 32)
            var sum = 0.0
            var sumSq = 0.0
            for (px in pixels) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sum += luma
                sumSq += luma * luma
            }
            val n = pixels.size.toDouble()
            val mean = sum / n
            val variance = (sumSq / n) - (mean * mean)
            // Penalize near-black or washed-out pure white frames
            val brightnessFactor = when {
                mean < 16.0 -> 0.15
                mean > 242.0 -> 0.4
                else -> 1.0
            }
            variance * brightnessFactor
        } finally {
            if (sample !== bitmap) sample.recycle()
        }
    }

    private fun inspectFileDimensions(file: File): Pair<Int, Int>? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) h to w else w to h
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryUriSizeBytes(uri: Uri): Long {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else {
                    0L
                }
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / longest.toFloat()
        val targetW = max(1, (bitmap.width * scale).roundToInt())
        val targetH = max(1, (bitmap.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun cleanupStaleCacheFiles() {
        runCatching {
            val cutoff = System.currentTimeMillis() - STALE_CACHE_TTL_MS
            workDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    companion object {
        private const val TAG = "VideoProcessingPipeline"
        private const val MAX_THUMBNAIL_EDGE = 720
        private const val THUMBNAIL_JPEG_QUALITY = 82
        private const val MAX_VIDEO_DURATION_MS = 61_500L
        private const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L
        private const val AUDIO_BITRATE_BUDGET_BPS = 128_000
        private const val MIN_VIDEO_BITRATE_BPS = 650_000
        private const val STALE_CACHE_TTL_MS = 2L * 60L * 60L * 1000L // 2 hours

        /**
         * Computes aspect-preserving, encoder-safe (even-aligned) target video dimensions
         * capped at [maxShortSide] pixels on the shorter edge without ever upscaling.
         */
        fun computeTargetResolution(
            sourceWidth: Int,
            sourceHeight: Int,
            maxShortSide: Int,
        ): TargetVideoDimensions {
            val safeW = sourceWidth.coerceAtLeast(2)
            val safeH = sourceHeight.coerceAtLeast(2)
            val currentShort = min(safeW, safeH)
            if (currentShort <= maxShortSide) {
                val alignedW = alignEven(safeW)
                val alignedH = alignEven(safeH)
                return TargetVideoDimensions(
                    width = alignedW,
                    height = alignedH,
                    needsResize = false,
                )
            }
            val scale = maxShortSide.toFloat() / currentShort.toFloat()
            val targetW = alignEven((safeW * scale).roundToInt())
            val targetH = alignEven((safeH * scale).roundToInt())
            return TargetVideoDimensions(
                width = targetW,
                height = targetH,
                needsResize = true,
            )
        }

        /**
         * Computes an adaptive video bitrate (bps) scaled for output resolution and bounded
         * so the resulting MP4 always fits safely inside the 50 MB upload limit.
         */
        fun computeTargetBitrate(
            outputWidth: Int,
            outputHeight: Int,
            durationMs: Long,
            profile: VideoExportProfile,
            sourceBitrateBps: Int = 0,
        ): Int {
            val refPixels = profile.shortSidePx.toDouble() * (profile.shortSidePx * 16.0 / 9.0)
            val actualPixels = outputWidth.toDouble() * outputHeight.toDouble()
            val areaScale = (actualPixels / refPixels).coerceIn(0.45, 1.15)
            var target = (profile.targetVideoBitrateBps * areaScale).roundToInt()

            // Avoid inflating bitrate above source when source is already efficiently compressed
            if (sourceBitrateBps in MIN_VIDEO_BITRATE_BPS until target) {
                target = sourceBitrateBps
            }

            // Cap bitrate so (video + audio) * duration stays within 85% of MAX_VIDEO_BYTES
            val durationSec = (durationMs / 1000.0).coerceAtLeast(1.0)
            val maxTotalBits = (MAX_VIDEO_BYTES * 0.85 * 8.0)
            val maxVideoBps = ((maxTotalBits / durationSec) - AUDIO_BITRATE_BUDGET_BPS).roundToInt()
            if (maxVideoBps > 0) {
                target = min(target, maxVideoBps)
            }

            return target.coerceIn(MIN_VIDEO_BITRATE_BPS, profile.targetVideoBitrateBps)
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.1f MB", mb)
        }

        private fun alignEven(px: Int): Int = max(2, (px / 2) * 2)
    }
}
