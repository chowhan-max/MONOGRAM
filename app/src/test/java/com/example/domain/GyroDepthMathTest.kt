package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GyroDepthMathTest {

    @Test
    fun normalizeAngleRadToTilt_clampsAndPreservesSign() {
        assertEquals(0f, GyroTiltMath.normalizeAngleRadToTilt(0f), 1e-4f)
        assertEquals(0.5f, GyroTiltMath.normalizeAngleRadToTilt(0.21f, maxAngleRad = 0.42f), 1e-4f)
        assertEquals(1f, GyroTiltMath.normalizeAngleRadToTilt(1.5f, maxAngleRad = 0.42f), 1e-4f)
        assertEquals(-1f, GyroTiltMath.normalizeAngleRadToTilt(-1.5f, maxAngleRad = 0.42f), 1e-4f)
        assertEquals(0f, GyroTiltMath.normalizeAngleRadToTilt(Float.NaN), 1e-4f)
    }

    @Test
    fun shortestAngleDeltaRad_wrapsAcrossPiSeam() {
        val almostPi = (PI - 0.1).toFloat()
        val almostNegPi = (-PI + 0.1).toFloat()
        val delta = GyroTiltMath.shortestAngleDeltaRad(almostNegPi, almostPi)
        assertEquals(0.2f, delta, 1e-3f)
    }

    @Test
    fun lowPassAndDeadzone_smoothAndSuppressNoise() {
        val smoothed = GyroTiltMath.lowPassFilter(previous = 0f, target = 1f, alpha = 0.2f)
        assertEquals(0.2f, smoothed, 1e-4f)
        assertEquals(0f, GyroTiltMath.applyDeadzone(0.008f, threshold = 0.012f), 1e-4f)
        assertTrue(GyroTiltMath.applyDeadzone(0.5f, threshold = 0.012f) > 0.45f)
        assertTrue(GyroTiltMath.applyDeadzone(-0.5f, threshold = 0.012f) < -0.45f)
    }

    @Test
    fun gravityToAnglesRad_levelPhoneReadsNearZero() {
        val (roll, pitch) = GyroTiltMath.gravityToAnglesRad(ax = 0f, ay = 0f, az = 9.81f)
        assertEquals(0f, roll, 1e-3f)
        assertEquals(0f, pitch, 1e-3f)
    }

    @Test
    fun integrateGyroWithDecay_movesAndDecaysGracefully() {
        val afterPulse = GyroTiltMath.integrateGyroWithDecay(
            previousTilt = 0f,
            angularVelRadPerSec = 1.0f,
            dtSec = 0.1f,
        )
        assertTrue(afterPulse > 0.1f)
        val afterCalm = GyroTiltMath.integrateGyroWithDecay(
            previousTilt = afterPulse,
            angularVelRadPerSec = 0f,
            dtSec = 0.2f,
        )
        assertTrue(afterCalm < afterPulse)
    }

    @Test
    fun confidenceMaskToDepthPixels_elevatesForegroundAboveBackground() {
        val width = 16
        val height = 16
        val mask = FloatArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if (x in 5..10 && y in 5..10) 0.95f else 0.02f
        }
        assertTrue(GyroTiltMath.hasMeaningfulSubjectSeparation(mask))

        val depthArgb = GyroTiltMath.confidenceMaskToDepthPixels(mask, width, height)
        assertEquals(width * height, depthArgb.size)

        val centerDepth = depthArgb[8 * width + 8] and 0xFF
        val cornerDepth = depthArgb[0] and 0xFF
        assertTrue("Expected center foreground ($centerDepth) > corner background ($cornerDepth)", centerDepth > cornerDepth + 40)
    }

    @Test
    fun hasMeaningfulSubjectSeparation_rejectsFlatMasks() {
        assertFalse(GyroTiltMath.hasMeaningfulSubjectSeparation(FloatArray(256) { 0.0f }))
        assertFalse(GyroTiltMath.hasMeaningfulSubjectSeparation(FloatArray(256) { 1.0f }))
    }

    @Test
    fun computeHeuristicDepthPixels_scoresCenterSubjectHigherThanTopSky() {
        val width = 24
        val height = 24
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            // High-contrast sharp checkerboard subject in the center, flat sky at top
            if (x in 8..15 && y in 8..15) {
                if ((x + y) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF101010.toInt()
            } else {
                0xFF88AACC.toInt()
            }
        }
        val depth = GyroTiltMath.computeHeuristicDepthPixels(pixels, width, height)
        assertEquals(width * height, depth.size)
        val centerVal = depth[12 * width + 12] and 0xFF
        val topCornerVal = depth[0] and 0xFF
        assertTrue("Expected sharp center ($centerVal) > flat top corner ($topCornerVal)", centerVal > topCornerVal + 30)
    }
}
