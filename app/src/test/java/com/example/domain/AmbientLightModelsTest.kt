package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientLightModelsTest {

    @Test
    fun `classifyLuxBand categorizes full light spectrum accurately`() {
        assertEquals(AmbientLuxBand.PITCH_DARK, AmbientLightShaderMapper.classifyLuxBand(2f))
        assertEquals(AmbientLuxBand.DIM_TWILIGHT, AmbientLightShaderMapper.classifyLuxBand(90f))
        assertEquals(AmbientLuxBand.INDOOR_SOFT, AmbientLightShaderMapper.classifyLuxBand(500f))
        assertEquals(AmbientLuxBand.BRIGHT_DAYLIGHT, AmbientLightShaderMapper.classifyLuxBand(5_000f))
        assertEquals(AmbientLuxBand.PITCH_DARK, AmbientLightShaderMapper.classifyLuxBand(-10f))
    }

    @Test
    fun `fromWire parses valid wire values and falls back to SENSOR_AUTO`() {
        assertEquals(AmbientAtmosphereMode.SENSOR_AUTO, AmbientAtmosphereMode.fromWire("auto"))
        assertEquals(AmbientAtmosphereMode.TWILIGHT_AMBER, AmbientAtmosphereMode.fromWire("TWILIGHT"))
        assertEquals(AmbientAtmosphereMode.SOLAR_CRISP, AmbientAtmosphereMode.fromWire("solar"))
        assertEquals(AmbientAtmosphereMode.MIDNIGHT_OBSIDIAN, AmbientAtmosphereMode.fromWire("midnight"))
        assertEquals(AmbientAtmosphereMode.OFF, AmbientAtmosphereMode.fromWire("off"))
        assertEquals(AmbientAtmosphereMode.SENSOR_AUTO, AmbientAtmosphereMode.fromWire("unknown"))
        assertEquals(AmbientAtmosphereMode.SENSOR_AUTO, AmbientAtmosphereMode.fromWire(null))
    }

    @Test
    fun `SENSOR_AUTO maps log-lux smoothly from pitch dark through twilight to daylight`() {
        val pitchDark = AmbientLightShaderMapper.mapSnapshot(
            mode = AmbientAtmosphereMode.SENSOR_AUTO,
            rawLux = 2f,
            smoothedLux = 2f,
            hasLightSensor = true,
        )
        val twilight = AmbientLightShaderMapper.mapSnapshot(
            mode = AmbientAtmosphereMode.SENSOR_AUTO,
            rawLux = 90f,
            smoothedLux = 90f,
            hasLightSensor = true,
        )
        val indoor = AmbientLightShaderMapper.mapSnapshot(
            mode = AmbientAtmosphereMode.SENSOR_AUTO,
            rawLux = 500f,
            smoothedLux = 500f,
            hasLightSensor = true,
        )
        val daylight = AmbientLightShaderMapper.mapSnapshot(
            mode = AmbientAtmosphereMode.SENSOR_AUTO,
            rawLux = 5_000f,
            smoothedLux = 5_000f,
            hasLightSensor = true,
        )

        assertTrue(pitchDark.isAdaptiveEnabled)
        assertTrue(pitchDark.hasLightSensor)
        assertTrue(pitchDark.twilightFactor > twilight.twilightFactor)
        assertTrue(twilight.twilightFactor > indoor.twilightFactor)
        assertTrue(indoor.twilightFactor > daylight.twilightFactor)

        // Golden-hour / twilight warmth peaks gently around dusk relative to bright daylight
        assertTrue(twilight.warmthFactor > daylight.warmthFactor)
        assertTrue(daylight.specularBoost > pitchDark.specularBoost)
    }

    @Test
    fun `manual presets and OFF mode produce expected adaptive parameters`() {
        val amber = AmbientLightShaderMapper.mapSnapshot(AmbientAtmosphereMode.TWILIGHT_AMBER, 400f)
        assertTrue(amber.isAdaptiveEnabled)
        assertEquals(0.78f, amber.twilightFactor, 0.001f)
        assertEquals(0.88f, amber.warmthFactor, 0.001f)
        assertEquals(0.96f, amber.specularBoost, 0.001f)

        val solar = AmbientLightShaderMapper.mapSnapshot(AmbientAtmosphereMode.SOLAR_CRISP, 400f)
        assertTrue(solar.isAdaptiveEnabled)
        assertEquals(0.06f, solar.twilightFactor, 0.001f)
        assertEquals(0.08f, solar.warmthFactor, 0.001f)
        assertEquals(1.28f, solar.specularBoost, 0.001f)

        val midnight = AmbientLightShaderMapper.mapSnapshot(AmbientAtmosphereMode.MIDNIGHT_OBSIDIAN, 400f)
        assertTrue(midnight.isAdaptiveEnabled)
        assertEquals(0.96f, midnight.twilightFactor, 0.001f)
        assertEquals(0.22f, midnight.warmthFactor, 0.001f)
        assertEquals(0.62f, midnight.specularBoost, 0.001f)

        val off = AmbientLightShaderMapper.mapSnapshot(AmbientAtmosphereMode.OFF, 400f)
        assertFalse(off.isAdaptiveEnabled)
        assertEquals(0f, off.twilightFactor, 0.001f)
        assertEquals(0f, off.warmthFactor, 0.001f)
        assertEquals(1f, off.specularBoost, 0.001f)
    }
}
