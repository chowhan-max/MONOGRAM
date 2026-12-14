package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.example.domain.DepthSource
import com.example.domain.GyroTiltMath
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Cached decoded photo + generated on-device grayscale depth map for 3D gyroscope parallax.
 */
data class DepthPhotoAssets(
    val sourceUrl: String,
    val sourceBitmap: Bitmap,
    val depthBitmap: Bitmap,
    val foregroundCutoutBitmap: Bitmap?,
    val depthSource: DepthSource,
)

/**
 * On-device photo depth estimator powered by Google ML Kit Subject Segmentation
 * with an instant local saliency + focus-sharpness heuristic fallback.
 *
 * - Reuses Coil's ImageLoader disk/memory cache (zero redundant downloads).
 * - Deduplicates concurrent in-flight estimations for the same photo URL.
 * - Caches finished [DepthPhotoAssets] in a bounded [LruCache] for smooth 60fps feed scrolling.
 */
class OnDeviceDepthEstimator(context: Context) {

    private val appContext: Context = context.applicationContext
    private val cache = LruCache<String, DepthPhotoAssets>(16)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<DepthPhotoAssets?>>()

    private val segmenter: SubjectSegmenter? by lazy {
        runCatching {
            val options = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
            SubjectSegmentation.getClient(options)
        }.getOrNull()
    }

    fun getCached(url: String): DepthPhotoAssets? = cache.get(url)

    suspend fun estimateDepthForUrl(url: String): DepthPhotoAssets? {
        if (url.isBlank()) return null
        cache.get(url)?.let { return it }

        val existing = inFlight[url]
        if (existing != null) {
            return runCatching { existing.await() }.getOrNull()
        }

        val deferred = CompletableDeferred<DepthPhotoAssets?>()
        val raced = inFlight.putIfAbsent(url, deferred)
        if (raced != null) {
            return runCatching { raced.await() }.getOrNull()
        }

        return try {
            val computed = computeAssets(url)
            if (computed != null) {
                cache.put(url, computed)
            }
            deferred.complete(computed)
            computed
        } catch (_: Throwable) {
            deferred.complete(null)
            null
        } finally {
            inFlight.remove(url, deferred)
        }
    }

    private suspend fun computeAssets(url: String): DepthPhotoAssets? = withContext(Dispatchers.Default) {
        val loadedBitmap = loadSoftwareBitmap(url) ?: return@withContext null
        val analysisBitmap = downscaleForAnalysis(loadedBitmap, maxSide = 320)

        val width = analysisBitmap.width
        val height = analysisBitmap.height

        // 1. Primary: ML Kit Subject Segmentation foreground confidence mask (bounded timeout so UI never stalls)
        val mlConfidences = tryRunMlKitSubjectMask(analysisBitmap)
        val useMlKit = mlConfidences != null && GyroTiltMath.hasMeaningfulSubjectSeparation(mlConfidences)

        val depthPixels: IntArray
        val depthSource: DepthSource
        val cutoutBitmap: Bitmap?

        if (useMlKit && mlConfidences != null) {
            depthPixels = GyroTiltMath.confidenceMaskToDepthPixels(mlConfidences, width, height)
            depthSource = DepthSource.MLKIT_SUBJECT
            cutoutBitmap = buildForegroundCutout(analysisBitmap, mlConfidences)
        } else {
            val argb = IntArray(width * height)
            analysisBitmap.getPixels(argb, 0, width, 0, 0, width, height)
            depthPixels = GyroTiltMath.computeHeuristicDepthPixels(argb, width, height)
            depthSource = DepthSource.HEURISTIC_SALIENCY
            cutoutBitmap = null
        }

        val depthBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        depthBitmap.setPixels(depthPixels, 0, width, 0, 0, width, height)

        if (analysisBitmap !== loadedBitmap) {
            analysisBitmap.recycle()
        }

        DepthPhotoAssets(
            sourceUrl = url,
            sourceBitmap = loadedBitmap,
            depthBitmap = depthBitmap,
            foregroundCutoutBitmap = cutoutBitmap,
            depthSource = depthSource,
        )
    }

    private suspend fun loadSoftwareBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(appContext)
                .data(url)
                .size(1080, 1080)
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .build()
            val result = appContext.imageLoader.execute(request)
            val drawable = (result as? SuccessResult)?.drawable as? BitmapDrawable
            val bmp = drawable?.bitmap ?: return@runCatching null
            if (bmp.config == Bitmap.Config.ARGB_8888) {
                bmp
            } else {
                bmp.copy(Bitmap.Config.ARGB_8888, false)
            }
        }.getOrNull()
    }

    private fun downscaleForAnalysis(source: Bitmap, maxSide: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = maxOf(w, h)
        if (longest <= maxSide) return source
        val scale = maxSide.toFloat() / longest.toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(32)
        val targetH = (h * scale).toInt().coerceAtLeast(32)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private suspend fun tryRunMlKitSubjectMask(bitmap: Bitmap): FloatArray? {
        val client = segmenter ?: return null
        return withTimeoutOrNull(2_400L) {
            suspendCancellableCoroutine { cont ->
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                client.process(inputImage)
                    .addOnSuccessListener { result ->
                        val maskBuffer = result.foregroundConfidenceMask
                        if (maskBuffer != null) {
                            val total = bitmap.width * bitmap.height
                            val arr = FloatArray(total)
                            maskBuffer.rewind()
                            val readable = minOf(total, maskBuffer.remaining())
                            maskBuffer.get(arr, 0, readable)
                            if (cont.isActive) cont.resume(arr)
                        } else {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }
    }

    /**
     * Builds a feathered foreground-only ARGB cutout for API < 33 layered 3D parallax fallback.
     */
    private fun buildForegroundCutout(analysisBitmap: Bitmap, confidences: FloatArray): Bitmap? {
        val w = analysisBitmap.width
        val h = analysisBitmap.height
        val total = w * h
        if (confidences.size < total) return null
        val pixels = IntArray(total)
        analysisBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in 0 until total) {
            val c = confidences[i].coerceIn(0f, 1f)
            val alphaFloat = ((c - 0.35f) / 0.45f).coerceIn(0f, 1f)
            val alpha = (alphaFloat * 255f).toInt()
            pixels[i] = (alpha shl 24) or (pixels[i] and 0x00FFFFFF)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }
}
