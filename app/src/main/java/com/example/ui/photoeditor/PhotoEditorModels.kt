package com.example.ui.photoeditor

enum class PhotoEditorTool {
    FILTERS,
    ADJUST,
    CROP,
    MARKUP,
    AI_EDIT,
}

enum class PhotoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    OBSIDIAN("Obsidian"),
    VIVID("Vivid"),
    WARM_FILM("Warm Film"),
    COOL_MATTE("Cool Matte"),
    CHROME("Chrome"),
    FADE("Fade"),
    NOIR("Noir"),
    GOLDEN_HOUR("Golden"),
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
    LANDSCAPE("16:9", 16f / 9f),
}

enum class AdjustMetric(
    val label: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
) {
    BRIGHTNESS("Brightness", -0.45f, 0.45f, 0f),
    CONTRAST("Contrast", 0.55f, 1.55f, 1f),
    SATURATION("Saturation", 0f, 1.8f, 1f),
    WARMTH("Warmth", -1f, 1f, 0f),
    FADE("Fade", 0f, 0.55f, 0f),
    VIGNETTE("Vignette", 0f, 0.9f, 0f),
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val isFull: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f

    val widthFraction: Float
        get() = (right - left).coerceAtLeast(0.15f)

    val heightFraction: Float
        get() = (bottom - top).coerceAtLeast(0.15f)
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class MarkupStroke(
    val points: List<NormalizedPoint>,
    val colorArgb: Long,
    val strokeWidthFraction: Float = 0.012f,
)

enum class StickerStyle(val label: String) {
    GLASS_PILL("Glass"),
    MONO_BOLD("Mono"),
    MINIMAL_SHADOW("Clean"),
}

data class TextOverlayItem(
    val id: String,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val style: StickerStyle = StickerStyle.GLASS_PILL,
)

data class PhotoEditParams(
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val filterIntensity: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val rotationSteps90: Int = 0,
    val flipHorizontal: Boolean = false,
    val straightenDegrees: Float = 0f,
    val aspectPreset: CropAspectPreset = CropAspectPreset.FREE,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val strokes: List<MarkupStroke> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val aiEditedBaseUriString: String? = null,
    val aiEditPrompt: String? = null,
) {
    val hasAnyEdits: Boolean
        get() = filterPreset != PhotoFilterPreset.ORIGINAL ||
            kotlin.math.abs(brightness) > 0.01f ||
            kotlin.math.abs(contrast - 1f) > 0.01f ||
            kotlin.math.abs(saturation - 1f) > 0.01f ||
            kotlin.math.abs(warmth) > 0.01f ||
            fade > 0.01f ||
            vignette > 0.01f ||
            (rotationSteps90 % 4) != 0 ||
            flipHorizontal ||
            kotlin.math.abs(straightenDegrees) > 0.2f ||
            !cropRect.isFull ||
            strokes.isNotEmpty() ||
            textOverlays.isNotEmpty() ||
            !aiEditedBaseUriString.isNullOrBlank()

    fun metricValue(metric: AdjustMetric): Float = when (metric) {
        AdjustMetric.BRIGHTNESS -> brightness
        AdjustMetric.CONTRAST -> contrast
        AdjustMetric.SATURATION -> saturation
        AdjustMetric.WARMTH -> warmth
        AdjustMetric.FADE -> fade
        AdjustMetric.VIGNETTE -> vignette
    }

    fun withMetricValue(metric: AdjustMetric, value: Float): PhotoEditParams {
        val clamped = value.coerceIn(metric.min, metric.max)
        return when (metric) {
            AdjustMetric.BRIGHTNESS -> copy(brightness = clamped)
            AdjustMetric.CONTRAST -> copy(contrast = clamped)
            AdjustMetric.SATURATION -> copy(saturation = clamped)
            AdjustMetric.WARMTH -> copy(warmth = clamped)
            AdjustMetric.FADE -> copy(fade = clamped)
            AdjustMetric.VIGNETTE -> copy(vignette = clamped)
        }
    }
}
