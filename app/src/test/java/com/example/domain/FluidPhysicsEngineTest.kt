package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FluidPhysicsEngineTest {

    @Test
    fun `lateral shake excites underdamped liquid slosh and settles back to rest`() {
        val sim = FluidPhysicsSimulator()
        sim.onLinearAcceleration(linX = 12.0f, linY = -4.0f, linZ = 0f)

        var peakSlosh = 0f
        repeat(20) {
            val snap = sim.step(0.016f)
            peakSlosh = maxOf(peakSlosh, abs(snap.sloshX))
        }
        assertTrue("Expected noticeable slosh displacement after shake, got $peakSlosh", peakSlosh > 0.15f)

        // Advance ~3 seconds with zero external acceleration -> spring must damp cleanly to rest
        var finalSnap = sim.snapshot()
        repeat(200) {
            finalSnap = sim.step(0.016f)
        }
        assertEquals(0f, finalSnap.sloshX, 0.01f)
        assertEquals(0f, finalSnap.sloshY, 0.01f)
        assertFalse(finalSnap.hasActiveMotion)
    }

    @Test
    fun `like shockwave expands radially and expires cleanly`() {
        val sim = FluidPhysicsSimulator()
        sim.triggerShockwave(originX = 0.5f, originY = 0.5f, strength = 1.0f, warmth = 1.0f)

        val early = sim.step(0.12f)
        assertEquals(1, early.activeRipples.size)
        val ripple = early.activeRipples.first()
        assertTrue(ripple.radiusNorm > 0.1f)

        // Evaluate wave height near the expanding wavefront vs far away
        val nearFront = abs(FluidPhysicsSimulator.evaluateWaveHeight(0.5f + ripple.radiusNorm + 0.015f, 0.5f, ripple))
        val farAway = abs(FluidPhysicsSimulator.evaluateWaveHeight(0.99f, 0.99f, ripple))
        assertTrue("Expected stronger wave amplitude near wavefront", nearFront > farAway)

        // Advance past ripple lifetime -> must auto-prune
        var latest = early
        repeat(100) {
            latest = sim.step(0.02f)
        }
        assertTrue("Expired ripples should be removed", latest.activeRipples.isEmpty())
    }

    @Test
    fun `fast scrolling drives chromatic aberration and decays to zero when stopped`() {
        val sim = FluidPhysicsSimulator()
        sim.onScrollVelocityPxPerSec(4_200f)
        val duringFling = sim.step(0.016f)
        assertTrue(
            "Expected chromatic aberration during fast scroll, got ${duringFling.chromaticAberration}",
            duringFling.chromaticAberration > 0.4f,
        )

        var resting = duringFling
        repeat(120) {
            resting = sim.step(0.016f)
        }
        assertEquals(0f, resting.chromaticAberration, 0.01f)
        assertEquals(0f, resting.scrollVelocityNorm, 0.01f)
    }

    @Test
    fun `ambient sound reactivity clamps smoothly and resets when disabled`() {
        val sim = FluidPhysicsSimulator()
        sim.setAmbientSoundEnabled(true)
        repeat(6) { sim.onAmbientSoundLevel(0.85f) }
        val active = sim.step(0.016f)
        assertTrue(active.ambientSoundLevel in 0.5f..1.0f)

        sim.setAmbientSoundEnabled(false)
        val disabled = sim.step(0.016f)
        assertEquals(0f, disabled.ambientSoundLevel, 0.001f)
    }
}
