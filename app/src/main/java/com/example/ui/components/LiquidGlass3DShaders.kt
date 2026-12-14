package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.StrokeCap
import coil.compose.AsyncImage
import com.example.data.AmbientLightManager
import com.example.data.FluidPhysicsManager
import com.example.data.ShakeSerendipityManager
import com.example.domain.AmbientLightSnapshot
import com.example.domain.BackdropConfig
import com.example.domain.FluidPhysicsSnapshot
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min

/**
 * Shared real-time studio ambient clock, gyroscope tilt, and Zero-Static Fluid Physics state.
 * Synchronizes every pure 3D Clear Liquid Glass slab across the viewport with live
 * 2D slosh, shockwave ripples, scroll chromatic aberration, and ambient sound waves.
 */
@Immutable
data class LiquidGlassAmbientState(
    val timeSec: Float = 0f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val isLight: Boolean = false,
    val hasCustomBackdrop: Boolean = false,
    val sloshX: Float = 0f,
    val sloshY: Float = 0f,
    val sloshEnergy: Float = 0f,
    val scrollVelocity: Float = 0f,
    val chromaticAberration: Float = 0f,
    val ambientSound: Float = 0f,
    val rippleOriginX: Float = 0.5f,
    val rippleOriginY: Float = 0.5f,
    val rippleAge: Float = 10f,
    val rippleStrength: Float = 0f,
    val rippleWarmth: Float = 0f,
    val ambientLux: Float = 120f,
    val ambientWarmth: Float = 0f,
    val ambientTwilight: Float = 0f,
    val ambientSpecularGain: Float = 1f,
)

val LocalLiquidGlassAmbient = compositionLocalOf { LiquidGlassAmbientState() }
val LocalBackdropConfig = compositionLocalOf { BackdropConfig() }
val LocalFluidPhysicsManager = staticCompositionLocalOf<FluidPhysicsManager?> { null }
val LocalAmbientLightManager = staticCompositionLocalOf<AmbientLightManager?> { null }
val LocalShakeSerendipityManager = staticCompositionLocalOf<ShakeSerendipityManager?> { null }

// ============================================================================
// Studio Backdrop Palette:
// Pure AMOLED black (#000000) in Dark mode and crisp pure white (#FFFFFF) in Light mode.
// ============================================================================

// ============================================================================
// AGSL 2: Crystal-Clear 3D Liquid Glass Optical Slab (Zero Frosting, Crisp Bevel)
// Matches .lg-card / .lg-pill / .lg-btn in online_viewer_net (2).html:
// Ultra-transparent interior with optical bevel rim highlight & chromatic sheen.
// Outputs premultiplied RGBA so whatever sits behind (Silk or blurred Photo) shines cleanly.
// ============================================================================
private const val CLEAR_LIQUID_GLASS_SLAB_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float uTime;
uniform float2 uTilt;
uniform float uLight;
uniform float uElevated;
uniform float uBright;
uniform float2 uSlosh;
uniform float uChromatic;
uniform float uSound;
uniform float2 uRippleOrigin;
uniform float3 uRippleState; // x = ageSec, y = strength, z = warmth
uniform float3 uAmbientLight; // x = warmth [0..1], y = twilight [0..1], z = specularGain [0.5..1.4]

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));
    float d = sdRoundedBox(p, halfSize - float2(0.5), r);

    if (d > 1.2) {
        return half4(0.0);
    }

    float2 uv = fragCoord / max(uSize, float2(1.0));
    float insideMask = 1.0 - smoothstep(-0.8, 1.0, d);
    float distFromEdge = max(-d, 0.0);

    // Real-time 2D Fluid Physics perturbation:
    // 1. Expanding refractive shockwave ring (Like tap / glass touch / shake)
    float rDist = length(uv - uRippleOrigin);
    float rFront = uRippleState.x * 1.35;
    float rDelta = rDist - rFront;
    float rEnv = uRippleState.y * exp(-uRippleState.x * 2.15) * exp(-(rDelta * rDelta) / 0.016);
    float rWave = sin(rDelta * 46.0) * rEnv;

    // 2. Ambient sound capillary surface ripples
    float soundWave = sin(uv.x * 26.0 + uTime * 4.2) * cos(uv.y * 22.0 - uTime * 3.4) * uSound * 0.085;

    // 3. Combined fluid surface normal shift (gyro tilt + shake slosh + shockwave + sound)
    float2 fluidShift = uTilt + uSlosh * 0.65 + float2(rWave * 0.35 + soundWave, rWave * 0.28 - soundWave);

    // Bevel zone near outer glass curvature (1px .. 14px)
    float bevelBand = exp(-distFromEdge / 6.5);
    float rimLine = 1.0 - smoothstep(0.2, 1.8, distFromEdge);

    // Subtle curved surface normal estimation for softbox lighting shifted by live fluid surface
    float topHighlight = (1.0 - smoothstep(0.0, 0.58, uv.y - fluidShift.y * 0.16)) * bevelBand;
    float bottomBounce = smoothstep(0.56, 1.0, uv.y - fluidShift.y * 0.16) * bevelBand;
    float sheenCenter = 0.34 + sin(uTime * 0.5) * 0.03 + fluidShift.x * 0.24 + fluidShift.y * 0.18 + rWave * 0.14;
    float diagSheen = pow(clamp(1.0 - abs((uv.x * 0.7 + uv.y * 0.9) - sheenCenter), 0.0001, 1.0), 4.0);

    // Chromatic dispersion glint along curved edges intensified by fast scrolling & shockwaves
    float chromaBoost = 1.0 + uChromatic * 1.55 + abs(rWave) * 1.4;
    float cyanGlint = (1.0 - smoothstep(0.0, 0.68, uv.x + uv.y * 0.8 - fluidShift.x * 0.24 - uChromatic * 0.16)) * bevelBand;
    float roseGlint = smoothstep(1.22, 1.95, uv.x + uv.y + fluidShift.x * 0.24 + uChromatic * 0.16) * bevelBand;
    float shockBand = clamp(abs(rWave) * 1.35 + abs(soundWave) * 1.1, 0.0, 0.55);

    if (uBright > 0.5) {
        // Active Bright Crystal Pill (#FFFFFF -> #EEF0F8 in Dark, #181724 -> #0B0A12 in Light)
        if (uLight < 0.5) {
            float3 topC = float3(1.0, 1.0, 1.0);
            float3 botC = float3(0.925, 0.935, 0.972);
            float3 col = mix(topC, botC, uv.y);
            col += float3(0.08) * topHighlight;
            float a = insideMask;
            return half4(clamp(col, 0.0, 1.0) * a, a);
        } else {
            float3 topC = float3(0.11, 0.105, 0.155);
            float3 botC = float3(0.045, 0.042, 0.072);
            float3 col = mix(topC, botC, uv.y);
            col += float3(0.22) * topHighlight + float3(0.14) * rimLine;
            float a = insideMask * 0.96;
            return half4(clamp(col, 0.0, 1.0) * a, a);
        }
    }

    float ambientWarmth = clamp(uAmbientLight.x, 0.0, 1.0);
    float ambientTwilight = clamp(uAmbientLight.y, 0.0, 1.0);
    float ambientGain = clamp(uAmbientLight.z, 0.50, 1.45);
    float3 twilightAmber = float3(1.0, 0.84, 0.66);
    float3 duskIndigo = float3(0.68, 0.78, 1.0);
    float3 solarCool = float3(0.92, 0.97, 1.0);
    float3 adaptiveBaseTint = mix(
        mix(solarCool, duskIndigo, ambientTwilight * 0.55),
        twilightAmber,
        ambientWarmth * 0.72
    );

    if (uLight < 0.5) {
        // Dark Mode: Ultra-clear crystal glass adapted to ambient lux & twilight temperature
        float baseAlpha = mix(0.082, 0.142, uElevated) * mix(0.92, 1.08, clamp(ambientGain - 0.5, 0.0, 1.0));
        float verticalGrad = mix(1.28, 0.65, clamp(uv.y - uSlosh.y * 0.18, 0.0, 1.0));
        float alpha = baseAlpha * verticalGrad;

        // Add crisp optical bevel, top specular arc & fluid wave refraction sheen
        float3 col = mix(float3(0.94, 0.96, 1.0), adaptiveBaseTint, 0.55);
        alpha += topHighlight * mix(0.18, 0.24, uElevated) * ambientGain;
        alpha += bottomBounce * 0.075 * ambientGain;
        alpha += diagSheen * (0.045 + uChromatic * 0.055) * ambientGain;
        alpha += rimLine * mix(0.22, 0.30, uElevated) * mix(0.84, 1.16, ambientGain * 0.7);
        alpha += shockBand * 0.18;

        // Chromatic edge & shockwave prism dispersion shifted subtly by twilight warmth
        float3 shockTint = mix(float3(0.55, 0.92, 1.0), float3(1.0, 0.42, 0.66), uRippleState.z);
        float3 coolEdge = mix(float3(0.68, 0.92, 1.0), float3(0.98, 0.80, 0.60), ambientWarmth * 0.65);
        float3 warmEdge = mix(float3(1.0, 0.76, 0.88), float3(1.0, 0.66, 0.48), ambientWarmth * 0.55);
        col = mix(col, coolEdge, clamp(cyanGlint * 0.38 * chromaBoost, 0.0, 0.85));
        col = mix(col, warmEdge, clamp(roseGlint * 0.32 * chromaBoost, 0.0, 0.85));
        col = mix(col, shockTint, clamp(shockBand * 0.85, 0.0, 0.65));

        float finalA = clamp(alpha, 0.0, 0.76) * insideMask;
        return half4(clamp(col, 0.0, 1.0) * finalA, finalA);
    } else {
        // Light Mode: Pure Crystal-Clear Liquid Glass over bright alabaster / photo (zero gray)
        float baseAlpha = mix(0.16, 0.24, uElevated);
        float verticalGrad = mix(1.22, 0.72, clamp(uv.y - uSlosh.y * 0.18, 0.0, 1.0));
        float alpha = baseAlpha * verticalGrad;

        float3 col = mix(float3(1.0, 1.0, 1.0), adaptiveBaseTint, ambientWarmth * 0.28);
        alpha += topHighlight * 0.28 * ambientGain;
        alpha += bottomBounce * 0.10;
        alpha += diagSheen * (0.06 + uChromatic * 0.06);
        alpha += rimLine * 0.34;
        alpha += shockBand * 0.14;

        float3 shockTint = mix(float3(0.68, 0.90, 1.0), float3(1.0, 0.64, 0.78), uRippleState.z);
        col = mix(col, float3(0.84, 0.94, 1.0), clamp(cyanGlint * 0.24 * chromaBoost, 0.0, 0.72));
        col = mix(col, mix(float3(1.0, 0.88, 0.94), twilightAmber, ambientWarmth * 0.45), clamp(roseGlint * 0.20 * chromaBoost, 0.0, 0.72));
        col = mix(col, shockTint, clamp(shockBand * 0.65, 0.0, 0.50));

        float finalA = clamp(alpha, 0.0, 0.64) * insideMask;
        return half4(clamp(col, 0.0, 1.0) * finalA, finalA);
    }
}
"""

/**
 * Full-bleed adaptive Studio Backdrop:
 * - If user uploaded a custom photo in Settings, displays their photo with real-time adjustable blur
 *   and a subtle atmospheric scrim so crystal-clear 3D Liquid Glass slabs remain crisp and readable.
 * - Otherwise renders the Silk Liquid Ribbon studio backdrop matching `online_viewer_net (2).html`.
 */
@Composable
fun LiquidRibbonStudioBackdrop(
    modifier: Modifier = Modifier,
    backdropConfig: BackdropConfig = BackdropConfig(),
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    fluidState: FluidPhysicsSnapshot = FluidPhysicsSnapshot(),
    ambientLightState: AmbientLightSnapshot = AmbientLightSnapshot(),
    content: @Composable BoxScope.() -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val infiniteTransition = rememberInfiniteTransition(label = "silk_studio_clock")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "silk_phase",
    )

    val primaryRipple = fluidState.primaryRipple
    val ambientState = remember(
        phase,
        tiltX,
        tiltY,
        isLight,
        backdropConfig.hasCustomPhoto,
        fluidState,
        ambientLightState,
    ) {
        LiquidGlassAmbientState(
            timeSec = phase,
            tiltX = tiltX,
            tiltY = tiltY,
            isLight = isLight,
            hasCustomBackdrop = backdropConfig.hasCustomPhoto,
            sloshX = fluidState.sloshX,
            sloshY = fluidState.sloshY,
            sloshEnergy = fluidState.sloshEnergy,
            scrollVelocity = fluidState.scrollVelocityNorm,
            chromaticAberration = fluidState.chromaticAberration,
            ambientSound = fluidState.ambientSoundLevel,
            rippleOriginX = primaryRipple?.originX ?: 0.5f,
            rippleOriginY = primaryRipple?.originY ?: 0.5f,
            rippleAge = primaryRipple?.ageSec ?: 10f,
            rippleStrength = primaryRipple?.strength ?: 0f,
            rippleWarmth = primaryRipple?.warmth ?: 0f,
            ambientLux = ambientLightState.smoothedLux,
            ambientWarmth = if (ambientLightState.isAdaptiveEnabled) ambientLightState.warmthFactor else 0f,
            ambientTwilight = if (ambientLightState.isAdaptiveEnabled) ambientLightState.twilightFactor else 0f,
            ambientSpecularGain = if (ambientLightState.isAdaptiveEnabled) ambientLightState.specularBoost else 1f,
        )
    }

    CompositionLocalProvider(
        LocalLiquidGlassAmbient provides ambientState,
        LocalBackdropConfig provides backdropConfig,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(if (isLight) Color(0xFFFFFFFF) else Color(0xFF000000)),
        ) {
            if (backdropConfig.hasCustomPhoto) {
                val effectiveBlurDp = backdropConfig.blurRadiusDp.coerceIn(0f, 32f)
                AsyncImage(
                    model = backdropConfig.customPhotoUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (effectiveBlurDp > 0.5f) {
                                Modifier.blur(
                                    radius = effectiveBlurDp.dp,
                                    edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                )
                            } else {
                                Modifier
                            },
                        ),
                )
                // Subtle adaptive atmospheric veil for crisp text readability over any photo
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = if (isLight) {
                                    listOf(
                                        Color(0xFFFFFFFF).copy(alpha = 0.42f),
                                        Color(0xFFFFFFFF).copy(alpha = 0.24f),
                                        Color(0xFFFFFFFF).copy(alpha = 0.36f),
                                    )
                                } else {
                                    listOf(
                                        Color(0xFF000000).copy(alpha = 0.48f),
                                        Color(0xFF000000).copy(alpha = 0.28f),
                                        Color(0xFF000000).copy(alpha = 0.44f),
                                    )
                                },
                            ),
                        ),
                )
            }

            if (!backdropConfig.hasCustomPhoto && !isLight && ambientLightState.isAdaptiveEnabled && ambientLightState.warmthFactor > 0.15f) {
                val horizonAlpha = (ambientLightState.warmthFactor * 0.085f).coerceIn(0f, 0.09f)
                val edgeColor = if (ambientLightState.warmthFactor >= 0.45f) {
                    Color(0xFFF59E0B)
                } else {
                    Color(0xFF38BDF8)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to edgeColor.copy(alpha = horizonAlpha),
                                0.24f to Color.Transparent,
                                0.78f to Color.Transparent,
                                1.0f to Color(0xFF818CF8).copy(alpha = horizonAlpha * 0.65f),
                            ),
                        ),
                )
            }

            content()

            // Non-blocking viewport-wide physical refractive shockwave & fast-scroll chromatic aberration overlay
            if (fluidState.hasActiveMotion) {
                FluidPhysicsViewportOverlay(
                    fluidState = fluidState,
                    isLight = isLight,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Non-interactive optical glass overlay rendering:
 * - Physical refractive shockwave rings (with split RGB cyan/rose dispersion) on Like taps & shakes
 * - Fast-scroll chromatic aberration prism edges
 * - Ambient sound harmonic edge aura when ambient mic mode is active
 */
@Composable
private fun FluidPhysicsViewportOverlay(
    fluidState: FluidPhysicsSnapshot,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val diag = hypot(w, h)

        // 1. Expanding refractive shockwave rings (dual chromatic dispersion crests)
        for (ripple in fluidState.activeRipples) {
            val cx = ripple.originX * w
            val cy = ripple.originY * h
            val center = Offset(cx, cy)
            val radius = ripple.radiusNorm * diag * 0.72f
            val env = ripple.envelope.coerceIn(0f, 1f)
            if (radius > 4f && env > 0.02f) {
                val warmColor = Color(0xFFFF3B6B)
                val coolColor = Color(0xFF38BDF8)
                val primaryRing = if (ripple.warmth > 0.5f) warmColor else coolColor
                val secondaryRing = if (ripple.warmth > 0.5f) coolColor else Color(0xFFF0ABFC)
                val alphaMul = if (isLight) 0.46f else 0.58f

                // Outer cyan/prism chromatic split ring
                drawCircle(
                    color = secondaryRing.copy(alpha = env * alphaMul * 0.55f),
                    radius = radius + 6.dp.toPx(),
                    center = center,
                    style = Stroke(width = (3.2f * env + 1.2f).dp.toPx()),
                )
                // Primary refractive glass crest
                drawCircle(
                    color = Color.White.copy(alpha = env * (if (isLight) 0.55f else 0.62f)),
                    radius = radius,
                    center = center,
                    style = Stroke(width = (4.2f * env + 1.4f).dp.toPx()),
                )
                // Trailing chromatic warmth fringe
                if (radius > 10.dp.toPx()) {
                    drawCircle(
                        color = primaryRing.copy(alpha = env * alphaMul * 0.65f),
                        radius = radius - 6.dp.toPx(),
                        center = center,
                        style = Stroke(width = (2.6f * env + 1.0f).dp.toPx()),
                    )
                }
            }
        }

        // 2. Fast-scroll chromatic aberration prism bands along viewport vertical edges
        val chroma = fluidState.chromaticAberration.coerceIn(0f, 1f)
        if (chroma > 0.08f) {
            val bandW = (10f + chroma * 18f).dp.toPx()
            val edgeAlpha = (chroma * (if (isLight) 0.16f else 0.24f)).coerceIn(0f, 0.28f)
            val topCyan = fluidState.scrollVelocityNorm >= 0f
            val leftTint = if (topCyan) Color(0xFF38BDF8) else Color(0xFFFF3B6B)
            val rightTint = if (topCyan) Color(0xFFFF3B6B) else Color(0xFF38BDF8)

            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(leftTint.copy(alpha = edgeAlpha), Color.Transparent),
                    startX = 0f,
                    endX = bandW,
                ),
                topLeft = Offset.Zero,
                size = Size(bandW, h),
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, rightTint.copy(alpha = edgeAlpha)),
                    startX = w - bandW,
                    endX = w,
                ),
                topLeft = Offset(w - bandW, 0f),
                size = Size(bandW, h),
            )
        }

        // 3. Ambient sound luminous capillary edge shimmer when opt-in mic reactivity is live
        val sound = fluidState.ambientSoundLevel.coerceIn(0f, 1f)
        if (sound > 0.05f) {
            val glowH = (12f + sound * 28f).dp.toPx()
            val alpha = (sound * (if (isLight) 0.18f else 0.26f)).coerceIn(0f, 0.30f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF38BDF8).copy(alpha = alpha), Color.Transparent),
                    startY = 0f,
                    endY = glowH,
                ),
                topLeft = Offset.Zero,
                size = Size(w, glowH),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xFFD946EF).copy(alpha = alpha)),
                    startY = h - glowH,
                    endY = h,
                ),
                topLeft = Offset(0f, h - glowH),
                size = Size(w, glowH),
            )
        }
    }
}

/**
 * Legacy alias preserved for compatibility with any caller referencing MonogramBackdropCanvas.
 */
@Composable
fun MonogramBackdropCanvas(
    modifier: Modifier = Modifier,
    backdropConfig: BackdropConfig = BackdropConfig(),
    content: @Composable BoxScope.() -> Unit,
) {
    LiquidRibbonStudioBackdrop(
        modifier = modifier,
        backdropConfig = backdropConfig,
        content = content,
    )
}

/**
 * Core 3D Clear Liquid Glass optical slab (`online_viewer_net (2).html` `.lg-card`, `.lg-pill`, `.lg-btn`).
 * Renders crystal-clear optical glass with curved bevel specular highlights and zero heavy frosting.
 */
@Composable
fun LiquidGlass3DSlab(
    shape: Shape,
    cornerRadiusDp: Dp,
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    activeBright: Boolean = false,
    accentTint: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val ambient = LocalLiquidGlassAmbient.current
    val isLight = ambient.isLight

    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CLEAR_LIQUID_GLASS_SLAB_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val radiusPx = min(cornerRadiusDp.toPx(), min(size.width, size.height) * 0.5f)
                val corner = CornerRadius(radiusPx, radiusPx)
                val strokePx = 1.dp.toPx()

                // Cached translucent gradient brushes so LITE_GRADIENT / fallback avoids per-frame allocations
                val cachedFillBrush = when {
                    activeBright && !isLight -> Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFEEF0F8)),
                    )
                    activeBright && isLight -> Brush.verticalGradient(
                        listOf(Color(0xFF1C1A28), Color(0xFF0A0912)),
                    )
                    !isLight -> Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (elevated) 0.145f else 0.095f),
                            Color.White.copy(alpha = if (elevated) 0.045f else 0.028f),
                            Color.White.copy(alpha = if (elevated) 0.085f else 0.055f),
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                    else -> Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (elevated) 0.44f else 0.30f),
                            Color.White.copy(alpha = if (elevated) 0.18f else 0.12f),
                            Color.White.copy(alpha = if (elevated) 0.34f else 0.22f),
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                }

                val cachedBorderBrush = when {
                    activeBright && !isLight -> Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            Color.White.copy(alpha = 0.45f),
                        ),
                    )
                    activeBright && isLight -> Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                    )
                    !isLight -> Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (elevated) 0.44f else 0.34f),
                            Color(0xFFC4E4FF).copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.08f),
                            Color(0xFFFFD8EC).copy(alpha = 0.16f),
                            Color.White.copy(alpha = if (elevated) 0.24f else 0.18f),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    )
                    else -> Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.98f),
                            Color(0xFFD6E6FF).copy(alpha = 0.65f),
                            Color(0xFF94A3B8).copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.92f),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    )
                }

                val insetX = radiusPx.coerceIn(10f, (size.width * 0.35f).coerceAtLeast(10f))
                val cachedTopGlint = if (!activeBright && size.width > 24f && size.height > 20f) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isLight) 0.85f else 0.42f),
                            Color.Transparent,
                        ),
                        startX = insetX,
                        endX = (size.width - insetX).coerceAtLeast(insetX + 1f),
                    )
                } else {
                    null
                }

                onDrawBehind {
                    if (runtimeShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runtimeShader.setFloatUniform(
                            "uSize",
                            size.width.coerceAtLeast(1f),
                            size.height.coerceAtLeast(1f),
                        )
                        runtimeShader.setFloatUniform("uRadius", radiusPx.coerceAtLeast(1f))
                        runtimeShader.setFloatUniform("uTime", ambient.timeSec)
                        runtimeShader.setFloatUniform("uTilt", ambient.tiltX, ambient.tiltY)
                        runtimeShader.setFloatUniform("uLight", if (isLight) 1f else 0f)
                        runtimeShader.setFloatUniform("uElevated", if (elevated) 1f else 0f)
                        runtimeShader.setFloatUniform("uBright", if (activeBright) 1f else 0f)
                        runtimeShader.setFloatUniform("uSlosh", ambient.sloshX, ambient.sloshY)
                        runtimeShader.setFloatUniform("uChromatic", ambient.chromaticAberration)
                        runtimeShader.setFloatUniform("uSound", ambient.ambientSound)
                        runtimeShader.setFloatUniform("uRippleOrigin", ambient.rippleOriginX, ambient.rippleOriginY)
                        runtimeShader.setFloatUniform(
                            "uRippleState",
                            ambient.rippleAge,
                            ambient.rippleStrength,
                            ambient.rippleWarmth,
                        )
                        runtimeShader.setFloatUniform(
                            "uAmbientLight",
                            ambient.ambientWarmth,
                            ambient.ambientTwilight,
                            ambient.ambientSpecularGain,
                        )
                        drawRect(brush = ShaderBrush(runtimeShader), size = size)
                    } else {
                        drawRoundRect(brush = cachedFillBrush, cornerRadius = corner, size = size)
                    }

                    // Optional subtle luminous accent tint (e.g., error, liked, close-friends)
                    if (accentTint.alpha > 0.005f && !activeBright) {
                        drawRoundRect(
                            color = accentTint,
                            cornerRadius = corner,
                            size = size,
                        )
                    }

                    drawRoundRect(
                        brush = cachedBorderBrush,
                        topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                        size = Size(
                            (size.width - strokePx).coerceAtLeast(0f),
                            (size.height - strokePx).coerceAtLeast(0f),
                        ),
                        cornerRadius = corner,
                        style = Stroke(width = strokePx),
                    )

                    if (cachedTopGlint != null) {
                        drawLine(
                            brush = cachedTopGlint,
                            start = Offset(insetX, strokePx * 1.4f),
                            end = Offset(size.width - insetX, strokePx * 1.4f),
                            strokeWidth = strokePx,
                        )
                    }
                }
            },
        content = content,
    )
}
