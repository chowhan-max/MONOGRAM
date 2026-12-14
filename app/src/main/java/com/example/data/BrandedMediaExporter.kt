package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.ui.photoeditor.PhotoEditorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@androidx.annotation.OptIn(UnstableApi::class)
object BrandedMediaExporter {

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun sharedDir(context: Context): File =
        File(context.cacheDir, "shared").apply { mkdirs() }

    /**
     * Loads a local URI or remote HTTPS image, optionally composites the sleek Liquid Glass
     * "Monogram • @username" corner pill watermark, and writes a shareable JPEG to cacheDir/shared.
     */
    suspend fun exportWatermarkedPhoto(
        context: Context,
        imageSource: String,
        username: String,
        includeWatermark: Boolean = true,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = decodeSourceBitmap(context, imageSource)
                ?: throw IllegalStateException("Could not load photo for sharing.")
            val finalBitmap = if (includeWatermark) {
                PhotoEditorEngine.applyLiquidGlassWatermark(rawBitmap, username).also {
                    if (it != rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }
            val outFile = File(sharedDir(context), "monogram_photo_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 94, fos)
            }
            finalBitmap.recycle()
            outFile
        }
    }

    /**
     * Downloads/reads a Reel video and renders:
     * 1) A translucent Liquid Glass "Monogram • @username" corner pill BitmapOverlay over the video, AND
     * 2) A 1.5-second animated/static Liquid Glass branded end-card concatenated at the end.
     * Falls back cleanly to watermark-only or direct cached MP4 if a device encoder rejects image concat.
     */
    suspend fun exportBrandedReel(
        context: Context,
        videoSource: String,
        username: String,
        includeWatermark: Boolean = true,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(5)
            val localSourceFile = resolveVideoToLocalFile(context, videoSource)
                ?: throw IllegalStateException("Could not download video for sharing.")
            if (!includeWatermark) {
                onProgress(100)
                return@runCatching localSourceFile
            }

            onProgress(22)
            val endCardFile = File(sharedDir(context), "endcard_${System.currentTimeMillis()}.png")
            val endCardBmp = PhotoEditorEngine.createReelEndCardBitmap(username, widthPx = 720, heightPx = 1280)
            FileOutputStream(endCardFile).use { fos ->
                endCardBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            endCardBmp.recycle()

            val pillBmp = PhotoEditorEngine.createLiquidGlassWatermarkPillBitmap(username, targetWidthPx = 300)
            val outFile = File(sharedDir(context), "monogram_reel_${System.currentTimeMillis()}.mp4")

            // Attempt 1: Full watermarked video + 1.5s Liquid Glass end-card sequence
            val fullOk = runTransformerExport(
                context = context,
                videoFile = localSourceFile,
                watermarkPill = pillBmp,
                endCardFile = endCardFile,
                outFile = outFile,
                onProgress = { pct -> onProgress(22 + (pct * 0.76f).toInt()) },
            )
            if (fullOk && outFile.exists() && outFile.length() > 4096L) {
                pillBmp.recycle()
                endCardFile.delete()
                onProgress(100)
                return@runCatching outFile
            }

            // Attempt 2: Watermarked video without end-card (for hardware encoders that decline image clips)
            outFile.delete()
            val watermarkOnlyOk = runTransformerExport(
                context = context,
                videoFile = localSourceFile,
                watermarkPill = pillBmp,
                endCardFile = null,
                outFile = outFile,
                onProgress = { pct -> onProgress(40 + (pct * 0.58f).toInt()) },
            )
            pillBmp.recycle()
            endCardFile.delete()
            if (watermarkOnlyOk && outFile.exists() && outFile.length() > 4096L) {
                onProgress(100)
                return@runCatching outFile
            }

            // Final safe fallback: share the cached MP4 directly so sharing never fails silently
            onProgress(100)
            localSourceFile
        }
    }

    fun shareFileExternally(
        context: Context,
        file: File,
        mimeType: String,
        caption: String,
        chooserTitle: String = "Share via Monogram",
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (caption.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private suspend fun runTransformerExport(
        context: Context,
        videoFile: File,
        watermarkPill: Bitmap,
        endCardFile: File?,
        outFile: File,
        onProgress: (Int) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var transformer: Transformer? = null
            var pollingRunnable: Runnable? = null

            fun stopPolling() {
                pollingRunnable?.let { handler.removeCallbacks(it) }
                pollingRunnable = null
            }

            try {
                val overlaySettings = OverlaySettings.Builder()
                    .setOverlayFrameAnchor(1f, -1f)
                    .setBackgroundFrameAnchor(0.92f, -0.88f)
                    .setScale(0.42f, 0.42f)
                    .build()
                val pillOverlay = BitmapOverlay.createStaticBitmapOverlay(watermarkPill, overlaySettings)
                val videoEffects = Effects(
                    emptyList(),
                    listOf<Effect>(OverlayEffect(listOf(pillOverlay))),
                )

                val mainClip = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(videoFile)))
                    .setEffects(videoEffects)
                    .build()

                val sequenceItems = buildList {
                    add(mainClip)
                    if (endCardFile != null && endCardFile.exists()) {
                        val endCardItem = MediaItem.Builder()
                            .setUri(Uri.fromFile(endCardFile))
                            .setImageDurationMs(1_500L)
                            .build()
                        add(
                            EditedMediaItem.Builder(endCardItem)
                                .setFrameRate(30)
                                .setRemoveAudio(true)
                                .build(),
                        )
                    }
                }

                val composition = Composition.Builder(EditedMediaItemSequence(sequenceItems))
                    .build()

                transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                stopPolling()
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                stopPolling()
                                if (cont.isActive) cont.resume(false)
                            }
                        },
                    )
                    .build()

                val activeTransformer = transformer
                val poll = object : Runnable {
                    override fun run() {
                        val state = activeTransformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(progressHolder.progress.coerceIn(0, 100))
                        }
                        if (cont.isActive) {
                            handler.postDelayed(this, 160L)
                        }
                    }
                }
                pollingRunnable = poll
                handler.postDelayed(poll, 160L)

                activeTransformer.start(composition, outFile.absolutePath)

                cont.invokeOnCancellation {
                    stopPolling()
                    handler.post { runCatching { activeTransformer.cancel() } }
                }
            } catch (_: Throwable) {
                stopPolling()
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    private fun decodeSourceBitmap(context: Context, source: String): Bitmap? {
        if (source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true)) {
            val req = Request.Builder().url(source).build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }
        val uri = Uri.parse(source)
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: runCatching {
            BitmapFactory.decodeFile(source)
        }.getOrNull()
    }

    private fun resolveVideoToLocalFile(context: Context, source: String): File? {
        val dest = File(sharedDir(context), "src_reel_${System.currentTimeMillis()}.mp4")
        if (source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true)) {
            val req = Request.Builder().url(source).build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                body.byteStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            }
            return dest.takeIf { it.exists() && it.length() > 0L }
        }
        val uri = Uri.parse(source)
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
            return dest.takeIf { it.exists() && it.length() > 0L }
        }
        val directFile = File(source)
        return directFile.takeIf { it.exists() && it.length() > 0L }
    }
}
