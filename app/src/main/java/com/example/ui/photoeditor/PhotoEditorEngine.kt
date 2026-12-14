package com.example.ui.photoeditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BakedPhotoResult(
    val uri: Uri,
    val aspectRatio: Float,
)

object PhotoEditorEngine {

    private val IdentityMatrix = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    fun buildColorMatrixValues(
        params: PhotoEditParams,
        overridePreset: PhotoFilterPreset? = null,
    ): FloatArray {
        val preset = overridePreset ?: params.filterPreset
        val intensity = if (overridePreset != null) 1f else params.filterIntensity.coerceIn(0f, 1f)

        val result = ColorMatrix()

        // 1. Filter preset matrix interpolated by intensity
        if (preset != PhotoFilterPreset.ORIGINAL && intensity > 0.001f) {
            val target = presetMatrix(preset)
            val blended = FloatArray(20) { i ->
                IdentityMatrix[i] + (target[i] - IdentityMatrix[i]) * intensity
            }
            result.postConcat(ColorMatrix(blended))
        }

        // 2. Saturation
        if (kotlin.math.abs(params.saturation - 1f) > 0.001f) {
            val satMatrix = ColorMatrix().apply { setSaturation(params.saturation) }
            result.postConcat(satMatrix)
        }

        // 3. Contrast & Brightness
        val c = params.contrast
        val brightOffset = params.brightness * 255f + (1f - c) * 128f
        if (kotlin.math.abs(c - 1f) > 0.001f || kotlin.math.abs(params.brightness) > 0.001f) {
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, brightOffset,
                        0f, c, 0f, 0f, brightOffset,
                        0f, 0f, c, 0f, brightOffset,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

        // 4. Warmth (Red / Blue color temperature shift)
        if (kotlin.math.abs(params.warmth) > 0.001f) {
            val w = params.warmth
            val rScale = (1f + w * 0.16f).coerceIn(0.75f, 1.3f)
            val gScale = (1f + w * 0.03f).coerceIn(0.9f, 1.1f)
            val bScale = (1f - w * 0.18f).coerceIn(0.72f, 1.3f)
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        rScale, 0f, 0f, 0f, w * 10f,
                        0f, gScale, 0f, 0f, 0f,
                        0f, 0f, bScale, 0f, -w * 10f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

        // 5. Fade (matte black-point lift)
        if (params.fade > 0.001f) {
            val lift = params.fade * 68f
            val scale = 1f - params.fade * 0.22f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, lift,
                        0f, scale, 0f, 0f, lift,
                        0f, 0f, scale, 0f, lift,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

        return result.array.copyOf()
    }

    private fun presetMatrix(preset: PhotoFilterPreset): FloatArray = when (preset) {
        PhotoFilterPreset.ORIGINAL -> IdentityMatrix
        PhotoFilterPreset.OBSIDIAN -> floatArrayOf(
            1.14f, 0f, 0f, 0f, -14f,
            0f, 1.14f, 0f, 0f, -14f,
            0f, 0f, 1.18f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.VIVID -> floatArrayOf(
            1.28f, -0.10f, -0.10f, 0f, -6f,
            -0.08f, 1.24f, -0.08f, 0f, -6f,
            -0.08f, -0.08f, 1.26f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.WARM_FILM -> floatArrayOf(
            1.12f, 0.06f, 0f, 0f, 8f,
            0.03f, 1.04f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.COOL_MATTE -> floatArrayOf(
            0.90f, 0f, 0.04f, 0f, 8f,
            0f, 0.96f, 0.05f, 0f, 10f,
            0.02f, 0.06f, 1.08f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.CHROME -> floatArrayOf(
            1.18f, 0.02f, 0.02f, 0f, -12f,
            0.02f, 1.18f, 0.02f, 0f, -12f,
            0.02f, 0.02f, 1.22f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.FADE -> floatArrayOf(
            0.88f, 0.04f, 0.02f, 0f, 22f,
            0.02f, 0.88f, 0.04f, 0f, 22f,
            0.02f, 0.03f, 0.86f, 0f, 24f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.NOIR -> floatArrayOf(
            0.36f, 0.62f, 0.14f, 0f, -10f,
            0.36f, 0.62f, 0.14f, 0f, -10f,
            0.36f, 0.62f, 0.14f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.GOLDEN_HOUR -> floatArrayOf(
            1.18f, 0.08f, 0f, 0f, 12f,
            0.04f, 1.06f, 0f, 0f, 4f,
            0f, 0f, 0.80f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    suspend fun loadOrientedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1440,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDimension || (rawH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { exifStream ->
                ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val exifMatrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> exifMatrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> exifMatrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> exifMatrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> exifMatrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> exifMatrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                exifMatrix.postRotate(90f)
                exifMatrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                exifMatrix.postRotate(270f)
                exifMatrix.postScale(-1f, 1f)
            }
        }

        if (exifMatrix.isIdentity) {
            decoded
        } else {
            val rotated = Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                exifMatrix,
                true,
            )
            if (rotated != decoded) decoded.recycle()
            rotated
        }
    }

    suspend fun renderEditedBitmapToCache(
        context: Context,
        sourceUri: Uri,
        params: PhotoEditParams,
    ): BakedPhotoResult = withContext(Dispatchers.Default) {
        val base = loadOrientedBitmap(context, sourceUri, maxDimension = 2160)
            ?: throw IllegalStateException("Could not decode image for editing.")

        // Step 1: Apply 90° rotation, horizontal flip, and straighten
        val transformMatrix = Matrix().apply {
            if (params.flipHorizontal) {
                postScale(-1f, 1f, base.width / 2f, base.height / 2f)
            }
            val totalAngle = (params.rotationSteps90 % 4) * 90f + params.straightenDegrees
            if (kotlin.math.abs(totalAngle) > 0.05f) {
                postRotate(totalAngle, base.width / 2f, base.height / 2f)
            }
        }

        val transformed = if (transformMatrix.isIdentity) {
            base
        } else {
            Bitmap.createBitmap(base, 0, 0, base.width, base.height, transformMatrix, true).also {
                if (it != base) base.recycle()
            }
        }

        // Step 2: Crop rectangle in normalized coordinates
        val crop = params.cropRect
        val cropX = (crop.left.coerceIn(0f, 0.85f) * transformed.width).roundToInt()
            .coerceIn(0, (transformed.width - 2).coerceAtLeast(0))
        val cropY = (crop.top.coerceIn(0f, 0.85f) * transformed.height).roundToInt()
            .coerceIn(0, (transformed.height - 2).coerceAtLeast(0))
        val cropRight = (crop.right.coerceIn(0.15f, 1f) * transformed.width).roundToInt()
            .coerceIn(cropX + 1, transformed.width)
        val cropBottom = (crop.bottom.coerceIn(0.15f, 1f) * transformed.height).roundToInt()
            .coerceIn(cropY + 1, transformed.height)
        val cropW = max(1, cropRight - cropX)
        val cropH = max(1, cropBottom - cropY)

        val output = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // Step 3: Draw cropped image with ColorMatrix filter + adjustments
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(buildColorMatrixValues(params)))
        }
        val srcRect = android.graphics.Rect(cropX, cropY, cropRight, cropBottom)
        val dstRect = RectF(0f, 0f, cropW.toFloat(), cropH.toFloat())
        canvas.drawBitmap(transformed, srcRect, dstRect, imagePaint)
        if (transformed != output) {
            transformed.recycle()
        }

        // Step 4: Vignette radial gradient
        if (params.vignette > 0.01f) {
            val radius = max(cropW, cropH) * 0.72f
            val alpha = (params.vignette.coerceIn(0f, 0.9f) * 235f).roundToInt().coerceIn(0, 235)
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cropW / 2f,
                    cropH / 2f,
                    radius,
                    intArrayOf(0x00000000, android.graphics.Color.argb(alpha, 0, 0, 0)),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, cropW.toFloat(), cropH.toFloat(), vigPaint)
        }

        // Step 5: Freehand markup strokes
        val minDim = min(cropW, cropH).toFloat()
        for (stroke in params.strokes) {
            if (stroke.points.isEmpty()) continue
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.colorArgb.toInt()
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f)
            }
            val path = Path()
            val first = stroke.points.first()
            path.moveTo(first.x * cropW, first.y * cropH)
            for (i in 1 until stroke.points.size) {
                val prev = stroke.points[i - 1]
                val curr = stroke.points[i]
                val midX = ((prev.x + curr.x) * 0.5f) * cropW
                val midY = ((prev.y + curr.y) * 0.5f) * cropH
                path.quadTo(prev.x * cropW, prev.y * cropH, midX, midY)
            }
            val last = stroke.points.last()
            path.lineTo(last.x * cropW, last.y * cropH)
            canvas.drawPath(path, strokePaint)
        }

        // Step 6: Text overlays
        for (sticker in params.textOverlays) {
            val textSizePx = (minDim * 0.065f * sticker.scale).coerceIn(22f, minDim * 0.24f)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sticker.colorArgb.toInt()
                textSize = textSizePx
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                if (sticker.style == StickerStyle.MINIMAL_SHADOW) {
                    setShadowLayer(textSizePx * 0.22f, 0f, textSizePx * 0.08f, android.graphics.Color.BLACK)
                }
            }
            val cx = sticker.x.coerceIn(0.05f, 0.95f) * cropW
            val cy = sticker.y.coerceIn(0.05f, 0.95f) * cropH
            val textWidth = textPaint.measureText(sticker.text)
            val fm = textPaint.fontMetrics
            val textHeight = fm.descent - fm.ascent
            val baselineY = cy - (fm.ascent + fm.descent) / 2f

            if (sticker.style != StickerStyle.MINIMAL_SHADOW) {
                val padX = textSizePx * 0.65f
                val padY = textSizePx * 0.36f
                val pillRect = RectF(
                    cx - textWidth / 2f - padX,
                    cy - textHeight / 2f - padY,
                    cx + textWidth / 2f + padX,
                    cy + textHeight / 2f + padY,
                )
                val corner = if (sticker.style == StickerStyle.GLASS_PILL) pillRect.height() / 2f else textSizePx * 0.28f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (sticker.style == StickerStyle.GLASS_PILL) {
                        android.graphics.Color.argb(190, 14, 14, 20)
                    } else {
                        android.graphics.Color.argb(235, 0, 0, 0)
                    }
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(pillRect, corner, corner, bgPaint)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(115, 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, textSizePx * 0.05f)
                }
                canvas.drawRoundRect(pillRect, corner, corner, borderPaint)
            }
            canvas.drawText(sticker.text, cx, baselineY, textPaint)
        }

        // Step 7: Write baked JPEG to app cache
        val outDir = File(context.cacheDir, "edited_photos").apply { mkdirs() }
        val outFile = File(outDir, "edit_${System.currentTimeMillis()}.jpg")
        withContext(Dispatchers.IO) {
            FileOutputStream(outFile).use { fos ->
                output.compress(Bitmap.CompressFormat.JPEG, 94, fos)
            }
        }
        val aspect = (cropW.toFloat() / cropH.toFloat()).coerceIn(0.4f, 2.2f)
        output.recycle()

        BakedPhotoResult(
            uri = Uri.fromFile(outFile),
            aspectRatio = aspect,
        )
    }

    fun computeAspectCropRect(
        imageWidth: Int,
        imageHeight: Int,
        rotationSteps90: Int,
        targetAspect: Float?,
    ): NormalizedCropRect {
        if (targetAspect == null || imageWidth <= 0 || imageHeight <= 0) {
            return NormalizedCropRect()
        }
        val swapDims = (rotationSteps90 % 2) != 0
        val effectiveW = if (swapDims) imageHeight.toFloat() else imageWidth.toFloat()
        val effectiveH = if (swapDims) imageWidth.toFloat() else imageHeight.toFloat()
        val currentAspect = effectiveW / effectiveH

        return if (currentAspect > targetAspect) {
            val wFrac = (targetAspect / currentAspect).coerceIn(0.2f, 1f)
            val margin = (1f - wFrac) / 2f
            NormalizedCropRect(left = margin, top = 0f, right = 1f - margin, bottom = 1f)
        } else {
            val hFrac = (currentAspect / targetAspect).coerceIn(0.2f, 1f)
            val margin = (1f - hFrac) / 2f
            NormalizedCropRect(left = 0f, top = margin, right = 1f, bottom = 1f - margin)
        }
    }

    /**
     * Composites a translucent Liquid Glass "Monogram • @username" pill watermark
     * into the bottom-right corner of the supplied bitmap. Returns a new mutable ARGB_8888 bitmap.
     */
    fun applyLiquidGlassWatermark(
        source: Bitmap,
        username: String,
    ): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val cleanHandle = username.trim().removePrefix("@").ifBlank { "monogram" }
        val minSide = min(out.width, out.height).toFloat().coerceAtLeast(240f)
        val pillTargetW = (minSide * 0.42f).roundToInt().coerceIn(180, 560)
        val pillBmp = createLiquidGlassWatermarkPillBitmap(cleanHandle, pillTargetW)

        val marginX = (out.width * 0.036f).coerceIn(14f, 52f)
        val marginY = (out.height * 0.034f).coerceIn(14f, 52f)
        val left = (out.width - pillBmp.width - marginX).coerceAtLeast(8f)
        val top = (out.height - pillBmp.height - marginY).coerceAtLeast(8f)
        canvas.drawBitmap(pillBmp, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        pillBmp.recycle()
        return out
    }

    /**
     * Renders a standalone transparent-background Liquid Glass "Monogram • @username" pill bitmap
     * suitable for both photo compositing and Media3 Transformer video BitmapOverlay.
     */
    fun createLiquidGlassWatermarkPillBitmap(
        username: String,
        targetWidthPx: Int = 340,
    ): Bitmap {
        val cleanHandle = username.trim().removePrefix("@").ifBlank { "monogram" }
        val brandText = "Monogram"
        val handleText = " • @$cleanHandle"

        val baseTextSize = (targetWidthPx * 0.095f).coerceIn(18f, 44f)
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 224, 236, 255)
            textSize = baseTextSize * 0.92f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val dotRadius = baseTextSize * 0.24f
        val padX = baseTextSize * 0.85f
        val padY = baseTextSize * 0.48f
        val dotGap = baseTextSize * 0.42f
        val brandW = brandPaint.measureText(brandText)
        val handleW = handlePaint.measureText(handleText)
        val fm = brandPaint.fontMetrics
        val textH = fm.descent - fm.ascent

        val pillW = (padX * 2f + dotRadius * 2f + dotGap + brandW + handleW).roundToInt().coerceAtLeast(160)
        val pillH = (textH + padY * 2f).roundToInt().coerceAtLeast(44)
        val padShadow = 8
        val bmp = Bitmap.createBitmap(pillW + padShadow * 2, pillH + padShadow * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(
            padShadow.toFloat(),
            padShadow.toFloat(),
            (padShadow + pillW).toFloat(),
            (padShadow + pillH).toFloat(),
        )
        val corner = rect.height() / 2f

        // Soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(120, 4, 6, 12)
            setShadowLayer(6f, 0f, 3f, android.graphics.Color.argb(135, 0, 0, 0))
        }
        canvas.drawRoundRect(rect, corner, corner, shadowPaint)

        // Translucent liquid glass body gradient
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                intArrayOf(
                    android.graphics.Color.argb(185, 24, 28, 42),
                    android.graphics.Color.argb(150, 12, 14, 22),
                    android.graphics.Color.argb(175, 22, 24, 38),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, corner, corner, glassPaint)

        // Specular top highlight rim
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.8f, baseTextSize * 0.065f)
            shader = android.graphics.LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                intArrayOf(
                    android.graphics.Color.argb(235, 196, 232, 255),
                    android.graphics.Color.argb(115, 255, 255, 255),
                    android.graphics.Color.argb(195, 255, 210, 234),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        // Luminous Monogram crystal orb
        val orbCx = rect.left + padX + dotRadius
        val orbCy = rect.centerY()
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orbCx - dotRadius * 0.3f,
                orbCy - dotRadius * 0.3f,
                dotRadius * 1.4f,
                intArrayOf(
                    android.graphics.Color.WHITE,
                    android.graphics.Color.rgb(125, 211, 252),
                    android.graphics.Color.rgb(244, 114, 182),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(orbCx, orbCy, dotRadius, orbPaint)

        // Text baseline
        val textStartX = orbCx + dotRadius + dotGap
        val baselineY = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(brandText, textStartX, baselineY, brandPaint)
        canvas.drawText(handleText, textStartX + brandW, baselineY, handlePaint)

        return bmp
    }

    /**
     * Generates a sleek 9:16 Liquid Glass branded end-card image used as a 1.5-second outro on shared Reels.
     */
    fun createReelEndCardBitmap(
        username: String,
        widthPx: Int = 720,
        heightPx: Int = 1280,
    ): Bitmap {
        val cleanHandle = username.trim().removePrefix("@").ifBlank { "monogram" }
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Obsidian studio canvas with subtle cyan/rose atmospheric aurora
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f,
                0f,
                widthPx.toFloat(),
                heightPx.toFloat(),
                intArrayOf(
                    android.graphics.Color.rgb(6, 7, 12),
                    android.graphics.Color.rgb(12, 16, 28),
                    android.graphics.Color.rgb(8, 7, 14),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), bgPaint)

        val auroraCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                widthPx * 0.28f,
                heightPx * 0.36f,
                widthPx * 0.72f,
                intArrayOf(android.graphics.Color.argb(95, 56, 189, 248), android.graphics.Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), auroraCyan)

        val auroraRose = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                widthPx * 0.76f,
                heightPx * 0.64f,
                widthPx * 0.70f,
                intArrayOf(android.graphics.Color.argb(85, 244, 114, 182), android.graphics.Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), auroraRose)

        // Centered Liquid Glass plaque
        val cardW = widthPx * 0.78f
        val cardH = heightPx * 0.25f
        val cardRect = RectF(
            (widthPx - cardW) / 2f,
            (heightPx - cardH) / 2f,
            (widthPx + cardW) / 2f,
            (heightPx + cardH) / 2f,
        )
        val cardR = widthPx * 0.08f
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                cardRect.left,
                cardRect.top,
                cardRect.right,
                cardRect.bottom,
                intArrayOf(
                    android.graphics.Color.argb(56, 255, 255, 255),
                    android.graphics.Color.argb(18, 255, 255, 255),
                    android.graphics.Color.argb(38, 210, 232, 255),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(cardRect, cardR, cardR, cardFill)

        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = android.graphics.LinearGradient(
                cardRect.left,
                cardRect.top,
                cardRect.right,
                cardRect.bottom,
                intArrayOf(
                    android.graphics.Color.argb(220, 196, 232, 255),
                    android.graphics.Color.argb(90, 255, 255, 255),
                    android.graphics.Color.argb(200, 255, 210, 234),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(cardRect, cardR, cardR, cardBorder)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = widthPx * 0.088f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(196, 232, 255)
            textSize = widthPx * 0.052f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(185, 255, 255, 255)
            textSize = widthPx * 0.032f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val cx = widthPx / 2f
        val cy = cardRect.centerY()
        canvas.drawText("MONOGRAM", cx, cy - widthPx * 0.045f, titlePaint)
        canvas.drawText("@$cleanHandle", cx, cy + widthPx * 0.045f, handlePaint)
        canvas.drawText("Shot & edited on Monogram Liquid Glass", cx, cy + widthPx * 0.115f, subPaint)

        return bmp
    }
}
