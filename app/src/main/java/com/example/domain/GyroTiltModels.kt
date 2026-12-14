package com.example.domain

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Real-time normalized device tilt sample in [-1f, 1f] on X (left/right roll) and Y (up/down pitch).
 */
@Immutable
data class TiltSample(
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val hasMotionSensor: Boolean = false,
    val sensorSource: String = "none",
)

enum class DepthSource {
    MLKIT_SUBJECT,
    HEURISTIC_SALIENCY,
}

/**
 * Pure-Kotlin signal-processing and depth-map math for Feature 2 (Gyroscope 3D Depth Posts).
 * Kept free of Android framework dependencies so it can be deterministically verified in JVM unit tests.
 */
object GyroTiltMath {

    /**
     * Converts a relative angular delta (in radians) into a clamped normalized tilt in [-1f, 1f].
     * Defaults to saturating at ~24 degrees (0.42 rad) for comfortable handheld wrist tilts.
     */
    fun normalizeAngleRadToTilt(deltaRad: Float, maxAngleRad: Float = 0.42f): Float {
        if (!deltaRad.isFinite() || maxAngleRad <= 0.001f) return 0f
        return (deltaRad / maxAngleRad).coerceIn(-1f, 1f)
    }

    /**
     * Wraps angular difference across the +/- PI seam to avoid jumps when crossing +/-180 deg.
     */
    fun shortestAngleDeltaRad(currentRad: Float, baselineRad: Float): Float {
        var delta = currentRad - baselineRad
        val twoPi = (2.0 * PI).toFloat()
        while (delta > PI) delta -= twoPi
        while (delta < -PI) delta += twoPi
        return delta
    }

    /**
     * Exponential low-pass filter for buttery-smooth 60fps shader uniforms.
     */
    fun lowPassFilter(previous: Float, target: Float, alpha: Float = 0.16f): Float {
        val clampedAlpha = alpha.coerceIn(0.01f, 1f)
        return previous + (target - previous) * clampedAlpha
    }

    /**
     * Suppresses sub-threshold sensor noise while preserving smooth continuity outside the deadzone.
     */
    fun applyDeadzone(value: Float, threshold: Float = 0.012f): Float {
        if (abs(value) <= threshold) return 0f
        val sign = if (value >= 0f) 1f else -1f
        val scaled = (abs(value) - threshold) / (1f - threshold).coerceAtLeast(0.001f)
        return (sign * scaled).coerceIn(-1f, 1f)
    }

    /**
     * Computes pitch and roll angles (radians) from an accelerometer gravity vector (m/s^2).
     * Returns Pair(rollRad, pitchRad).
     */
    fun gravityToAnglesRad(ax: Float, ay: Float, az: Float): Pair<Float, Float> {
        val roll = atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble()).coerceAtLeast(1e-4)).toFloat()
        val pitch = atan2(ay.toDouble(), sqrt((ax * ax + az * az).toDouble()).coerceAtLeast(1e-4)).toFloat()
        return roll to pitch
    }

    /**
     * Integrates raw gyroscope angular velocity (rad/s) with gentle spring-like centering decay.
     */
    fun integrateGyroWithDecay(
        previousTilt: Float,
        angularVelRadPerSec: Float,
        dtSec: Float,
        sensitivity: Float = 1.45f,
        decayRatePerSec: Float = 0.85f,
    ): Float {
        if (!dtSec.isFinite() || dtSec <= 0f || dtSec > 0.25f) return previousTilt
        val decayed = previousTilt * exp((-decayRatePerSec * dtSec).toDouble()).toFloat()
        return (decayed + angularVelRadPerSec * dtSec * sensitivity).coerceIn(-1f, 1f)
    }

    /**
     * Converts ML Kit Subject Segmentation foreground confidence mask (0f..1f per pixel)
     * into an ARGB grayscale depth map with smooth depth layering:
     * - Foreground subject sits elevated in [0.68..1.0]
     * - Background slopes gently from 0.10 (top/far) to 0.36 (bottom/ground plane)
     * - Applies a fast separable box blur to feather depth transitions and prevent tearing.
     */
    fun confidenceMaskToDepthPixels(
        confidences: FloatArray,
        width: Int,
        height: Int,
    ): IntArray {
        val total = width * height
        if (total <= 0 || confidences.size < total) return IntArray(0)

        val rawDepth = FloatArray(total)
        for (y in 0 until height) {
            val yNorm = y.toFloat() / (height - 1).coerceAtLeast(1).toFloat()
            val bgPlane = 0.10f + yNorm * 0.26f
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                val fg = confidences[idx].coerceIn(0f, 1f)
                // Smooth S-curve separation so subject pops cleanly above background
                val smoothFg = fg * fg * (3f - 2f * fg)
                val fgDepth = 0.72f + smoothFg * 0.28f
                rawDepth[idx] = bgPlane * (1f - smoothFg) + fgDepth * smoothFg
            }
        }

        val smoothed = separableBoxBlur(rawDepth, width, height, radius = 3)
        return floatDepthToArgb(smoothed)
    }

    /**
     * Checks whether a foreground confidence mask actually detected a distinct subject
     * (between 3% and 95% foreground coverage), avoiding flat 0% or 100% masks.
     */
    fun hasMeaningfulSubjectSeparation(confidences: FloatArray): Boolean {
        if (confidences.isEmpty()) return false
        var fgCount = 0
        val step = (confidences.size / 1024).coerceAtLeast(1)
        var sampled = 0
        var i = 0
        while (i < confidences.size) {
            if (confidences[i] > 0.45f) fgCount++
            sampled++
            i += step
        }
        if (sampled == 0) return false
        val ratio = fgCount.toFloat() / sampled.toFloat()
        return ratio in 0.03f..0.95f
    }

    /**
     * Fast on-device heuristic depth estimator used whenever ML Kit Subject Segmentation
     * hasn't downloaded yet or the scene has no discrete segmented subject.
     * Combines:
     * 1. Local sharpness / focus contrast (in-focus subjects carry higher gradient magnitude)
     * 2. Center-weighted portrait/subject prior
     * 3. Perspective ground-plane vertical gradient
     * 4. Smooth separable blur so AGSL parallax displacement has zero jagged tearing.
     */
    fun computeHeuristicDepthPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
    ): IntArray {
        val total = width * height
        if (total <= 0 || argbPixels.size < total) return IntArray(0)

        val luma = FloatArray(total)
        for (i in 0 until total) {
            val c = argbPixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }

        val rawDepth = FloatArray(total)
        val invW = 1f / (width - 1).coerceAtLeast(1).toFloat()
        val invH = 1f / (height - 1).coerceAtLeast(1).toFloat()

        for (y in 0 until height) {
            val yNorm = y * invH
            val dyCenter = (yNorm - 0.52f) / 0.42f
            val row = y * width
            val rowUp = (y - 1).coerceAtLeast(0) * width
            val rowDown = (y + 1).coerceAtMost(height - 1) * width

            for (x in 0 until width) {
                val xNorm = x * invW
                val dxCenter = (xNorm - 0.5f) / 0.38f

                // Gaussian subject prior around upper-center/center frame
                val centerPrior = exp((-0.5f * (dxCenter * dxCenter + dyCenter * dyCenter)).toDouble()).toFloat()

                // Local sharpness (Sobel-like magnitude) -> sharp subjects sit closer than blurred bokeh
                val xL = (x - 1).coerceAtLeast(0)
                val xR = (x + 1).coerceAtMost(width - 1)
                val gx = abs(luma[row + xR] - luma[row + xL])
                val gy = abs(luma[rowDown + x] - luma[rowUp + x])
                val sharpness = ((gx + gy) * 2.4f).coerceIn(0f, 1f)

                // Subtle ground-plane perspective depth (bottom closer than top sky)
                val perspective = 0.14f + yNorm * 0.34f

                val combined = (perspective * 0.42f + centerPrior * 0.42f + sharpness * 0.24f)
                    .coerceIn(0.05f, 1f)
                rawDepth[row + x] = combined
            }
        }

        val smoothed = separableBoxBlur(rawDepth, width, height, radius = 4)
        return floatDepthToArgb(smoothed)
    }

    private fun separableBoxBlur(
        src: FloatArray,
        width: Int,
        height: Int,
        radius: Int,
    ): FloatArray {
        val temp = FloatArray(src.size)
        val dst = FloatArray(src.size)

        // Horizontal pass
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var sum = 0f
                var count = 0
                val xStart = (x - radius).coerceAtLeast(0)
                val xEnd = (x + radius).coerceAtMost(width - 1)
                for (kx in xStart..xEnd) {
                    sum += src[row + kx]
                    count++
                }
                temp[row + x] = sum / count.coerceAtLeast(1)
            }
        }

        // Vertical pass
        for (y in 0 until height) {
            val yStart = (y - radius).coerceAtLeast(0)
            val yEnd = (y + radius).coerceAtMost(height - 1)
            for (x in 0 until width) {
                var sum = 0f
                var count = 0
                for (ky in yStart..yEnd) {
                    sum += temp[ky * width + x]
                    count++
                }
                dst[y * width + x] = sum / count.coerceAtLeast(1)
            }
        }

        return dst
    }

    private fun floatDepthToArgb(depth: FloatArray): IntArray {
        val out = IntArray(depth.size)
        for (i in depth.indices) {
            val v = (depth[i].coerceIn(0f, 1f) * 255f).toInt()
            out[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return out
    }
}
