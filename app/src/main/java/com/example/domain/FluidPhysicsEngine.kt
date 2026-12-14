package com.example.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single expanding 2D fluid shockwave ring in normalized viewport coordinates `[0..1]`.
 */
data class FluidRipple(
    val originX: Float,
    val originY: Float,
    val ageSec: Float,
    val strength: Float,
    val warmth: Float, // 0f = cool cyan/prism, 1f = warm crimson/rose (e.g. Like shockwave)
) {
    val radiusNorm: Float
        get() = ageSec * WAVE_SPEED_NORM_PER_SEC

    val envelope: Float
        get() = (strength * exp(-ageSec * 2.15f)).coerceIn(0f, 1.5f)

    val isExpired: Boolean
        get() = ageSec >= MAX_RIPPLE_LIFETIME_SEC || envelope < 0.015f

    companion object {
        const val WAVE_SPEED_NORM_PER_SEC = 1.35f
        const val MAX_RIPPLE_LIFETIME_SEC = 1.35f
    }
}

/**
 * Immutable 60fps snapshot of the Zero-Static Fluid Physics simulation.
 * Consumed by `LiquidGlass3DShaders.kt`, `ProfileLiquidGlassKit.kt`, and `FeedPostCard`.
 */
data class FluidPhysicsSnapshot(
    val sloshX: Float = 0f,
    val sloshY: Float = 0f,
    val sloshVelX: Float = 0f,
    val sloshVelY: Float = 0f,
    val sloshEnergy: Float = 0f,
    val scrollVelocityNorm: Float = 0f,
    val chromaticAberration: Float = 0f,
    val touchVelX: Float = 0f,
    val touchVelY: Float = 0f,
    val ambientSoundLevel: Float = 0f,
    val activeRipples: List<FluidRipple> = emptyList(),
    val isAmbientSoundEnabled: Boolean = false,
    val hasAccelerometer: Boolean = false,
) {
    val primaryRipple: FluidRipple?
        get() = activeRipples.lastOrNull()

    val hasActiveMotion: Boolean
        get() = sloshEnergy > 0.004f ||
            abs(sloshX) > 0.003f ||
            abs(sloshY) > 0.003f ||
            abs(scrollVelocityNorm) > 0.004f ||
            chromaticAberration > 0.004f ||
            ambientSoundLevel > 0.004f ||
            activeRipples.isNotEmpty()
}

/**
 * Pure-Kotlin 2D liquid slosh, shockwave ripple, scroll chromatic aberration,
 * and ambient sound wave physics integrator.
 */
class FluidPhysicsSimulator {
    // 2D underdamped spring-mass state for liquid-glass card slosh
    private var sloshX = 0f
    private var sloshY = 0f
    private var velX = 0f
    private var velY = 0f

    // Gravity low-pass filter (for raw TYPE_ACCELEROMETER fallback)
    private var hasGravityBaseline = false
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 9.81f

    // Scroll & touch velocity optics state
    private var scrollVelNorm = 0f
    private var touchVelX = 0f
    private var touchVelY = 0f
    private var chromaticAberration = 0f
    private var ambientSound = 0f

    // Active expanding shockwave ripples (capped to 3 for crisp GPU shader performance)
    private val ripples = ArrayDeque<FluidRipple>()

    private var ambientSoundEnabled = false
    private var hasAccelerometer = false

    fun configureHardware(hasAccel: Boolean) {
        hasAccelerometer = hasAccel
    }

    fun setAmbientSoundEnabled(enabled: Boolean) {
        ambientSoundEnabled = enabled
        if (!enabled) {
            ambientSound = 0f
        }
    }

    /**
     * Feeds raw `TYPE_ACCELEROMETER` (m/s^2 including gravity); automatically
     * separates gravity from dynamic shake acceleration.
     */
    fun onRawAccelerometer(ax: Float, ay: Float, az: Float) {
        if (!hasGravityBaseline) {
            gravityX = ax
            gravityY = ay
            gravityZ = az
            hasGravityBaseline = true
            return
        }
        val alpha = 0.82f
        gravityX = alpha * gravityX + (1f - alpha) * ax
        gravityY = alpha * gravityY + (1f - alpha) * ay
        gravityZ = alpha * gravityZ + (1f - alpha) * az

        val linX = ax - gravityX
        val linY = ay - gravityY
        val linZ = az - gravityZ
        onLinearAcceleration(linX, linY, linZ)
    }

    /**
     * Feeds gravity-free `TYPE_LINEAR_ACCELERATION` (m/s^2).
     * Shaking the phone injects real lateral momentum into the 2D liquid slosh spring.
     */
    fun onLinearAcceleration(linX: Float, linY: Float, linZ: Float) {
        val mag = sqrt(linX * linX + linY * linY + linZ * linZ)
        if (mag < 0.35f) return

        // Convert m/s^2 impulse into normalized screen-space fluid slosh velocity
        val scale = 0.24f
        velX = (velX - linX * scale).coerceIn(-8.5f, 8.5f)
        velY = (velY + linY * scale).coerceIn(-8.5f, 8.5f)

        // Strong shake (e.g. > 9.5 m/s^2) also emits a subtle cool liquid ripple across the glass
        if (mag > 9.5f && (ripples.isEmpty() || ripples.last().ageSec > 0.28f)) {
            triggerShockwave(
                originX = (0.5f - (linX / 24f)).coerceIn(0.15f, 0.85f),
                originY = (0.5f + (linY / 24f)).coerceIn(0.15f, 0.85f),
                strength = ((mag - 8f) / 14f).coerceIn(0.45f, 1.0f),
                warmth = 0.15f,
            )
        }
    }

    /**
     * Injects a synthetic lateral shake impulse (useful on emulators or accessibility triggers).
     */
    fun injectShakeImpulse(impulseX: Float = 5.4f, impulseY: Float = -2.8f) {
        velX = (velX + impulseX).coerceIn(-8.5f, 8.5f)
        velY = (velY + impulseY).coerceIn(-8.5f, 8.5f)
    }

    /**
     * Injects scroll velocity in pixels/sec; fast scrolling drives smooth chromatic aberration.
     */
    fun onScrollVelocityPxPerSec(velocityPxPerSec: Float) {
        // Normalize ~4500 px/s fast fling to 1.0
        val target = (velocityPxPerSec / 4_500f).coerceIn(-1f, 1f)
        scrollVelNorm = scrollVelNorm * 0.42f + target * 0.58f
        val scrollChroma = (abs(scrollVelNorm) * 1.15f).coerceIn(0f, 1f)
        if (scrollChroma > chromaticAberration) {
            chromaticAberration = scrollChroma
        }
    }

    /**
     * Feeds pointer drag velocity (px/sec) to subtly ripple and bend light under moving fingers.
     */
    fun onTouchVelocityPxPerSec(vxPxPerSec: Float, vyPxPerSec: Float) {
        val nx = (vxPxPerSec / 3_500f).coerceIn(-1f, 1f)
        val ny = (vyPxPerSec / 3_500f).coerceIn(-1f, 1f)
        touchVelX = touchVelX * 0.5f + nx * 0.5f
        touchVelY = touchVelY * 0.5f + ny * 0.5f
        val speed = hypot(touchVelX, touchVelY).coerceIn(0f, 1f)
        if (speed > 0.2f) {
            velX = (velX + touchVelX * 0.55f).coerceIn(-8.5f, 8.5f)
            velY = (velY + touchVelY * 0.55f).coerceIn(-8.5f, 8.5f)
            chromaticAberration = maxOf(chromaticAberration, (speed * 0.65f).coerceIn(0f, 0.85f))
        }
    }

    /**
     * Updates smoothed ambient microphone energy `[0..1]`.
     */
    fun onAmbientSoundLevel(rmsNorm: Float) {
        val clamped = rmsNorm.coerceIn(0f, 1f)
        ambientSound = ambientSound * 0.62f + clamped * 0.38f
    }

    /**
     * Spawns a physical refractive shockwave ring from normalized viewport coordinates `(originX, originY)`.
     */
    fun triggerShockwave(
        originX: Float = 0.5f,
        originY: Float = 0.5f,
        strength: Float = 1.0f,
        warmth: Float = 1.0f,
    ) {
        val ripple = FluidRipple(
            originX = originX.coerceIn(0.02f, 0.98f),
            originY = originY.coerceIn(0.02f, 0.98f),
            ageSec = 0f,
            strength = strength.coerceIn(0.2f, 1.35f),
            warmth = warmth.coerceIn(0f, 1f),
        )
        while (ripples.size >= MAX_ACTIVE_RIPPLES) {
            ripples.removeFirst()
        }
        ripples.addLast(ripple)
        // Shockwave also imparts a crisp chromatic dispersion glint
        chromaticAberration = maxOf(chromaticAberration, (strength * 0.55f).coerceIn(0f, 0.85f))
    }

    /**
     * Advances the 2D underdamped spring slosh, expanding ripples, and optical decay by [dtSec].
     */
    fun step(dtSec: Float): FluidPhysicsSnapshot {
        var remaining = dtSec.coerceIn(0.001f, 0.5f)
        while (remaining > 0.0005f) {
            val dt = remaining.coerceAtMost(0.033f)
            remaining -= dt
            stepSingle(dt)
        }
        return snapshot()
    }

    private fun stepSingle(dt: Float) {
        // Underdamped spring-damper for authentic liquid sloshing (omega = 11.5 rad/s, zeta = 0.24)
        val stiffness = 132f
        val damping = 5.5f

        val ax = -stiffness * sloshX - damping * velX
        val ay = -stiffness * sloshY - damping * velY

        velX += ax * dt
        velY += ay * dt
        sloshX = (sloshX + velX * dt).coerceIn(-1f, 1f)
        sloshY = (sloshY + velY * dt).coerceIn(-1f, 1f)

        // Snap tiny residuals cleanly to zero so idle GPU frames stay static & battery-efficient
        if (abs(sloshX) < 0.0015f && abs(velX) < 0.008f) {
            sloshX = 0f
            velX = 0f
        }
        if (abs(sloshY) < 0.0015f && abs(velY) < 0.008f) {
            sloshY = 0f
            velY = 0f
        }

        // Exponential decay for scroll velocity, touch velocity, and chromatic aberration
        val scrollDecay = exp(-7.2f * dt)
        val chromaDecay = exp(-4.8f * dt)
        scrollVelNorm *= scrollDecay
        touchVelX *= scrollDecay
        touchVelY *= scrollDecay
        if (abs(scrollVelNorm) < 0.002f) scrollVelNorm = 0f
        if (abs(touchVelX) < 0.002f) touchVelX = 0f
        if (abs(touchVelY) < 0.002f) touchVelY = 0f

        val sloshMag = (hypot(sloshX, sloshY) * 0.72f + hypot(velX, velY) * 0.08f).coerceIn(0f, 1f)
        val targetChroma = maxOf(
            abs(scrollVelNorm) * 0.95f,
            sloshMag * 0.42f,
            ambientSound * 0.22f,
        ).coerceIn(0f, 1f)
        chromaticAberration = maxOf(chromaticAberration * chromaDecay, targetChroma)
        if (chromaticAberration < 0.002f) chromaticAberration = 0f

        // Advance active shockwave ripples
        if (ripples.isNotEmpty()) {
            val updated = ArrayList<FluidRipple>(ripples.size)
            for (r in ripples) {
                val next = r.copy(ageSec = r.ageSec + dt)
                if (!next.isExpired) {
                    updated.add(next)
                }
            }
            ripples.clear()
            ripples.addAll(updated)
        }

        if (!ambientSoundEnabled) {
            ambientSound = 0f
        }
    }

    fun snapshot(): FluidPhysicsSnapshot {
        val sloshEnergy = (hypot(sloshX, sloshY) + hypot(velX, velY) * 0.14f).coerceIn(0f, 1f)
        return FluidPhysicsSnapshot(
            sloshX = sloshX,
            sloshY = sloshY,
            sloshVelX = velX,
            sloshVelY = velY,
            sloshEnergy = sloshEnergy,
            scrollVelocityNorm = scrollVelNorm,
            chromaticAberration = chromaticAberration,
            touchVelX = touchVelX,
            touchVelY = touchVelY,
            ambientSoundLevel = ambientSound,
            activeRipples = ripples.toList(),
            isAmbientSoundEnabled = ambientSoundEnabled,
            hasAccelerometer = hasAccelerometer,
        )
    }

    companion object {
        const val MAX_ACTIVE_RIPPLES = 3

        /**
         * Analytic 2D refractive wave height for a single expanding shockwave ring
         * at normalized point `(x, y)`. Used both by unit tests and Canvas fallbacks.
         */
        fun evaluateWaveHeight(x: Float, y: Float, ripple: FluidRipple): Float {
            val dx = x - ripple.originX
            val dy = y - ripple.originY
            val dist = hypot(dx, dy)
            val waveFront = ripple.radiusNorm
            val bandDelta = dist - waveFront
            val sigma = 0.075f
            val gaussian = exp(-(bandDelta * bandDelta) / (2f * sigma * sigma))
            val oscillation = sin(bandDelta * (2f * PI.toFloat() * 14f))
            return oscillation * gaussian * ripple.envelope
        }
    }
}
