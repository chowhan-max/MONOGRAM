package com.example.domain

import kotlin.math.exp
import kotlin.math.ln

enum class AmbientAtmosphereMode(
    val wireValue: String,
    val label: String,
) {
    SENSOR_AUTO("auto", "Sensor Auto"),
    TWILIGHT_AMBER("twilight", "Twilight Amber"),
    SOLAR_CRISP("solar", "Solar Daylight"),
    MIDNIGHT_OBSIDIAN("midnight", "Midnight Obsidian"),
    OFF("off", "Neutral Studio"),
    ;

    companion object {
        fun fromWire(raw: String?): AmbientAtmosphereMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: SENSOR_AUTO
    }
}

enum class AmbientLuxBand(val label: String) {
    PITCH_DARK("Pitch Dark"),
    DIM_TWILIGHT("Dim Twilight"),
    INDOOR_SOFT("Indoor Studio"),
    BRIGHT_DAYLIGHT("Bright Daylight"),
}

data class AmbientLightSnapshot(
    val mode: AmbientAtmosphereMode = AmbientAtmosphereMode.SENSOR_AUTO,
    val lux: Float = 120f,
    val smoothedLux: Float = 120f,
    val hasLightSensor: Boolean = false,
    val isAdaptiveEnabled: Boolean = true,
    val twilightFactor: Float = 0.48f,
    val warmthFactor: Float = 0.56f,
    val specularBoost: Float = 0.94f,
    val luxBand: AmbientLuxBand = AmbientLuxBand.DIM_TWILIGHT,
)

object AmbientLightShaderMapper {
    private const val MAX_LOG_LUX = 10_000f

    fun classifyLuxBand(lux: Float): AmbientLuxBand {
        val clamped = lux.coerceIn(0f, 100_000f)
        return when {
            clamped < 15f -> AmbientLuxBand.PITCH_DARK
            clamped < 180f -> AmbientLuxBand.DIM_TWILIGHT
            clamped < 1_200f -> AmbientLuxBand.INDOOR_SOFT
            else -> AmbientLuxBand.BRIGHT_DAYLIGHT
        }
    }

    fun mapSnapshot(
        mode: AmbientAtmosphereMode,
        rawLux: Float,
        smoothedLux: Float = rawLux,
        hasLightSensor: Boolean = false,
    ): AmbientLightSnapshot {
        val clampedRaw = rawLux.coerceIn(0f, 100_000f)
        val clampedSmoothed = smoothedLux.coerceIn(0f, 100_000f)
        val band = classifyLuxBand(clampedSmoothed)
        val logNorm = (ln(clampedSmoothed.coerceAtLeast(1f)) / ln(MAX_LOG_LUX)).coerceIn(0f, 1f)

        return when (mode) {
            AmbientAtmosphereMode.SENSOR_AUTO -> {
                val twilight = (1f - logNorm).coerceIn(0f, 1f)
                // Golden-hour / room warmth peaks gently around dim twilight (30..250 lx),
                // settling toward moonlight indigo at 1 lx and cool crisp silver at daylight.
                val deltaFromDusk = logNorm - 0.42f
                val duskBell = exp(-((deltaFromDusk * deltaFromDusk) / 0.065f))
                val warmth = (0.14f * twilight + duskBell * 0.72f).coerceIn(0.06f, 0.92f)
                val specular = (0.58f + logNorm * 0.72f).coerceIn(0.55f, 1.35f)
                AmbientLightSnapshot(
                    mode = mode,
                    lux = clampedRaw,
                    smoothedLux = clampedSmoothed,
                    hasLightSensor = hasLightSensor,
                    isAdaptiveEnabled = true,
                    twilightFactor = twilight,
                    warmthFactor = warmth,
                    specularBoost = specular,
                    luxBand = band,
                )
            }

            AmbientAtmosphereMode.TWILIGHT_AMBER -> AmbientLightSnapshot(
                mode = mode,
                lux = clampedRaw,
                smoothedLux = clampedSmoothed,
                hasLightSensor = hasLightSensor,
                isAdaptiveEnabled = true,
                twilightFactor = 0.78f,
                warmthFactor = 0.88f,
                specularBoost = 0.96f,
                luxBand = band,
            )

            AmbientAtmosphereMode.SOLAR_CRISP -> AmbientLightSnapshot(
                mode = mode,
                lux = clampedRaw,
                smoothedLux = clampedSmoothed,
                hasLightSensor = hasLightSensor,
                isAdaptiveEnabled = true,
                twilightFactor = 0.06f,
                warmthFactor = 0.08f,
                specularBoost = 1.28f,
                luxBand = band,
            )

            AmbientAtmosphereMode.MIDNIGHT_OBSIDIAN -> AmbientLightSnapshot(
                mode = mode,
                lux = clampedRaw,
                smoothedLux = clampedSmoothed,
                hasLightSensor = hasLightSensor,
                isAdaptiveEnabled = true,
                twilightFactor = 0.96f,
                warmthFactor = 0.22f,
                specularBoost = 0.62f,
                luxBand = band,
            )

            AmbientAtmosphereMode.OFF -> AmbientLightSnapshot(
                mode = mode,
                lux = clampedRaw,
                smoothedLux = clampedSmoothed,
                hasLightSensor = hasLightSensor,
                isAdaptiveEnabled = false,
                twilightFactor = 0f,
                warmthFactor = 0f,
                specularBoost = 1f,
                luxBand = band,
            )
        }
    }
}
