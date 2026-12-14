package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

// ============================================================================
// AGSL Port of the 3D Clear Liquid Glass Slab Shader (`bg-fs` in Profile & Settings HTML)
// - Sphere-traced 3D glass slab with soft front dome bulge & bevel
// - Fresnel F0=0.042, RGB chromatic refraction, Studio softboxes (warm top-left, cool right, cyan side)
// - Dual sharp specular highlights (spec1 pow 210, spec2 pow 130) + prismatic iridescent rim
// - Tactile press compression (scale = 1 - 0.035*press, thickness thinning)
// ============================================================================
private const val PROFILE_SLAB_3D_AGSL = """
uniform float2 uSize;
uniform float uDensity;
uniform float uCornerDp;
uniform float uPress;
uniform float uThickMul;
uniform float uLight;
uniform float2 uTilt;
uniform float2 uSlosh;
uniform float uChromatic;
uniform float uSound;
uniform float uTime;
uniform float3 uAmbientLight; // x = warmth, y = twilight, z = specularGain

float3 acesToneMap(float3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), float3(0.0, 0.0, 0.0), float3(1.0, 1.0, 1.0));
}

float3 sampleStudioEnv(float3 R, float isLight) {
    if (isLight > 0.5) {
        float3 env = float3(0.92, 0.95, 1.0);
        float3 softboxDir1 = normalize(float3(-0.48, -0.72, 0.50));
        env += float3(0.42, 0.42, 0.40) * smoothstep(0.68, 0.96, dot(R, softboxDir1));

        float3 softboxDir2 = normalize(float3(0.62, 0.58, 0.52));
        env += float3(0.28, 0.30, 0.36) * smoothstep(0.74, 0.97, dot(R, softboxDir2));

        float3 sideLight = normalize(float3(-0.85, 0.15, 0.50));
        env += float3(0.22, 0.28, 0.40) * smoothstep(0.76, 0.98, dot(R, sideLight));
        return env;
    }

    float3 env = float3(0.032, 0.034, 0.042);

    float3 softboxDir1 = normalize(float3(-0.48, -0.72, 0.50));
    env += float3(1.52, 1.49, 1.46) * smoothstep(0.72, 0.96, dot(R, softboxDir1));

    float strip = exp(-pow(max((R.y + 0.58 - R.x * 0.22) * 14.0, -20.0), 2.0)) * smoothstep(-0.2, 0.5, R.z);
    env += float3(1.10, 1.06, 1.02) * strip * 0.78;

    float3 softboxDir2 = normalize(float3(0.62, 0.58, 0.52));
    env += float3(0.95, 0.96, 1.04) * smoothstep(0.76, 0.97, dot(R, softboxDir2)) * 0.84;

    float3 sideLight = normalize(float3(-0.85, 0.15, 0.50));
    env += float3(0.84, 0.92, 1.15) * smoothstep(0.80, 0.98, dot(R, sideLight)) * 0.64;

    return env;
}

float sdGlassSlab(float3 p, float3 halfExt, float cornerR, float bevelR) {
    float2 q2 = abs(p.xy) - (halfExt.xy - float2(cornerR, cornerR));
    float d2 = length(max(q2, float2(0.0, 0.0))) + min(max(q2.x, q2.y), 0.0) - cornerR;
    float2 w = float2(d2 + bevelR, abs(p.z) - (halfExt.z - bevelR));
    float d = length(max(w, float2(0.0, 0.0))) + min(max(w.x, w.y), 0.0) - bevelR;
    float2 nr = p.xy / max(halfExt.xy, float2(0.01, 0.01));
    d -= 0.0018 * max(0.0, 1.0 - dot(nr, nr) * 0.75);
    return d;
}

float3 calcNormal(float3 p, float3 halfExt, float cornerR, float bevelR) {
    float e = 0.0018;
    float dx = sdGlassSlab(p + float3(e, 0.0, 0.0), halfExt, cornerR, bevelR)
             - sdGlassSlab(p - float3(e, 0.0, 0.0), halfExt, cornerR, bevelR);
    float dy = sdGlassSlab(p + float3(0.0, e, 0.0), halfExt, cornerR, bevelR)
             - sdGlassSlab(p - float3(0.0, e, 0.0), halfExt, cornerR, bevelR);
    float dz = sdGlassSlab(p + float3(0.0, 0.0, e), halfExt, cornerR, bevelR)
             - sdGlassSlab(p - float3(0.0, 0.0, e), halfExt, cornerR, bevelR);
    return normalize(float3(dx, dy, dz) + float3(0.0, 0.0, 0.00001));
}

half4 main(float2 fragCoord) {
    float dpr = max(uDensity, 0.5);
    float2 cssSize = uSize / dpr;
    float2 cssFrag = fragCoord / dpr;
    float2 elCenter = cssSize * 0.5;
    float2 halfSz = elCenter;
    float2 rel = cssFrag - elCenter;

    float S = 140.0;
    float persp = 1200.0 / S;
    float uDepth = 1.10;
    float uSpecular = 1.75;

    float scale = 1.0 - 0.035 * uPress;
    float2 effHalfPx = halfSz * scale;
    float cornerPx = min(uCornerDp, min(halfSz.x, halfSz.y));
    float effCornerPx = min(cornerPx * scale, min(effHalfPx.x, effHalfPx.y));

    float minSide = min(effHalfPx.x, effHalfPx.y);
    float baseThickPx = clamp(minSide * 0.44, 7.5, 18.5) * uThickMul;
    float thickness = ((baseThickPx - 1.8 * uPress) * uDepth) / S;
    float cornerR = effCornerPx / S;
    float bevelR = min(thickness * 0.94, min(minSide * 0.50, baseThickPx * 0.90 * uDepth) / S);
    float3 halfExt = float3(effHalfPx.x / S, effHalfPx.y / S, thickness);

    float3 ro = float3(0.0, 0.0, persp);
    float3 rd = normalize(float3(rel.x / S, rel.y / S, -persp));

    float t = max(0.0, (halfExt.z + 0.14 - ro.z) / rd.z);
    bool hit = false;
    float3 hitPos = float3(0.0, 0.0, 0.0);

    for (int s = 0; s < 18; s++) {
        float3 p = ro + rd * t;
        float d = sdGlassSlab(p, halfExt, cornerR, bevelR);
        if (d < 0.0009) {
            hit = true;
            hitPos = p;
            break;
        }
        t += d;
        if (t > persp + 1.2) break;
    }

    if (!hit) {
        return half4(0.0, 0.0, 0.0, 0.0);
    }

    float3 N = calcNormal(hitPos, halfExt, cornerR, bevelR);
    float3 V = -rd;
    float NdotV = max(dot(N, V), 0.0);

    float F0 = 0.042;
    float fresnel = F0 + (1.0 - F0) * pow(max(1.0 - NdotV, 0.0001), 5.0);

    // Combine gyroscope tilt + 2D fluid shake slosh + ambient sound capillary waves
    float2 uvNorm = clamp(fragCoord / max(uSize, float2(1.0)), float2(0.0), float2(1.0));
    float soundRipple = sin(uvNorm.x * 24.0 + uTime * 4.0) * cos(uvNorm.y * 20.0 - uTime * 3.1) * uSound * 0.14;
    float2 fluidVec = uTilt + uSlosh * 0.72 + float2(soundRipple, -soundRipple * 0.8);

    // Rotate reflected studio environment & dual softboxes with live gyro + fluid slosh
    float3 R = normalize(reflect(rd, N) + float3(fluidVec.x * 0.36, fluidVec.y * 0.32, 0.0));
    float3 envRefl = sampleStudioEnv(R, uLight);

    float3 L1 = normalize(float3(-0.52 + fluidVec.x * 0.46, -0.70 + fluidVec.y * 0.42, 0.62));
    float3 L2 = normalize(float3(0.64 - fluidVec.x * 0.40, 0.56 - fluidVec.y * 0.36, 0.52));
    float3 H1 = normalize(L1 + V);
    float3 H2 = normalize(L2 + V);

    float ndh1 = max(dot(N, H1), 0.0001);
    float ndh2 = max(dot(N, H2), 0.0001);
    float spec1 = pow(ndh1, 210.0) * 1.40 + pow(ndh1, 36.0) * 0.20;
    float spec2 = pow(ndh2, 130.0) * 0.72;
    float ambientWarmth = clamp(uAmbientLight.x, 0.0, 1.0);
    float ambientTwilight = clamp(uAmbientLight.y, 0.0, 1.0);
    float ambientGain = clamp(uAmbientLight.z, 0.50, 1.45);
    float3 warmSunTint = mix(float3(1.0, 0.99, 0.97), float3(1.0, 0.86, 0.68), ambientWarmth * 0.72);
    float3 specular = warmSunTint * (spec1 + spec2) * (0.48 * uSpecular * ambientGain);

    float edgeCurve = clamp(1.0 - abs(N.z), 0.0, 1.0);
    float prismMix = clamp(0.24 + uChromatic * 0.46 + uSound * 0.18 + ambientWarmth * 0.14, 0.24, 0.82);
    float3 prism = 0.5 + 0.5 * cos(6.2831 * (edgeCurve * 0.65 + float3(0.0, 0.33, 0.67) + dot(N.xy, float2(0.75, 0.45)) + fluidVec.x * 0.22 + uChromatic * 0.25 + ambientWarmth * 0.12));
    float3 adaptiveRim = mix(prism, float3(1.0, 0.80, 0.58), ambientWarmth * 0.38);
    float3 rimEdge = mix(float3(1.0, 1.0, 1.0), adaptiveRim, prismMix) * pow(max(1.0 - NdotV, 0.0001), 3.4) * (0.42 + uChromatic * 0.24) * uSpecular * mix(0.84, 1.15, ambientGain * 0.7);

    float edgeAlpha = smoothstep(0.0, 0.068, NdotV + 0.026);

    if (uLight < 0.5) {
        float3 glassBody = mix(float3(0.022, 0.024, 0.030), float3(0.030, 0.024, 0.020), ambientWarmth * 0.45);
        float envWeight = clamp(fresnel * (0.68 + 0.34 * uSpecular) * ambientGain, 0.0, 0.92);
        float3 glassCol = acesToneMap(envRefl * envWeight + glassBody + specular + rimEdge);

        float specLuma = clamp((spec1 + spec2) * 0.65 + length(rimEdge) * 0.55 + envWeight * 0.78, 0.0, 0.92);
        float outA = clamp((0.075 - ambientTwilight * 0.012) + specLuma, 0.0, 0.95) * edgeAlpha;
        float3 premul = clamp(glassCol * outA, float3(0.0, 0.0, 0.0), float3(outA, outA, outA));
        return half4(premul.r, premul.g, premul.b, outA);
    } else {
        // Pure Crystal-Clear White Liquid Glass (NO ACES darkening, NO gray mud!)
        float rimPow = pow(max(1.0 - NdotV, 0.0001), 3.0);
        float3 lightPrism = mix(float3(1.0, 1.0, 1.0), float3(0.84, 0.92, 1.0), edgeCurve * 0.32);
        float3 glassCol = clamp(mix(float3(1.0, 1.0, 1.0), envRefl, fresnel * 0.35) + specular * 0.6 + lightPrism * rimPow * 0.25, float3(0.0), float3(1.0));
        // Subtle crisp outline on extreme outer grazing silhouette so crystal glass stands out on white
        float outerLine = smoothstep(0.04, 0.38, rimPow) * 0.14;
        glassCol = mix(glassCol, float3(0.76, 0.82, 0.92), outerLine);

        float specBoost = clamp((spec1 + spec2) * 0.45 + fresnel * 0.45 + rimPow * 0.38, 0.0, 0.78);
        float outA = clamp(0.16 + specBoost, 0.0, 0.86) * edgeAlpha;
        float3 premul = clamp(glassCol * outA, float3(0.0, 0.0, 0.0), float3(outA, outA, outA));
        return half4(premul.r, premul.g, premul.b, outA);
    }
}
"""

/**
 * Core 3D Clear Liquid Glass Card matching `.lg-card` (`border-radius: 26px`) in Monogram — Profile & Settings HTML.
 */
@Composable
fun ProfileGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    thickMul: Float = 1.15f,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressValue by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "profile_card_press",
    )
    val ambient = LocalLiquidGlassAmbient.current
    val densityPx = LocalDensity.current.density
    val scale = 1f - 0.022f * pressValue
    val sloshTx = ambient.sloshX * 7f * densityPx
    val sloshTy = ambient.sloshY * 4f * densityPx
    val sloshRotZ = ambient.sloshX * 1.55f

    val sloshLayerMod = if (ambient.sloshEnergy > 0.008f || onClick != null) {
        modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = sloshTx
            translationY = sloshTy
            rotationZ = sloshRotZ
        }
    } else {
        modifier
    }

    val interactiveMod = if (onClick != null) {
        sloshLayerMod
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.16f)),
                onClick = onClick,
            )
    } else {
        sloshLayerMod
    }

    ProfileGlass3DSurface(
        shape = shape,
        cornerRadiusDp = cornerRadius,
        press = pressValue,
        thickMul = thickMul,
        modifier = interactiveMod,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
    }
}

/**
 * 3D Clear Liquid Glass Pill matching `.lg-pill` and `.lg-pill.active-bright` in Profile & Settings HTML.
 */
@Composable
fun ProfileGlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeBright: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressValue by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "profile_pill_press",
    )
    val scale = 1f - 0.045f * pressValue
    val pillShape = RoundedCornerShape(999.dp)

    val contentColor = when {
        activeBright && !isLight -> Color(0xFF070709)
        activeBright && isLight -> Color(0xFFFFFFFF)
        !isLight -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }

    val baseMod = modifier
        .alpha(if (enabled) 1f else 0.45f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(pillShape)
        .clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = ripple(
                color = if (activeBright && !isLight) {
                    Color.Black.copy(alpha = 0.14f)
                } else {
                    Color.White.copy(alpha = 0.22f)
                },
            ),
            onClick = onClick,
        )

    if (activeBright) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = baseMod.background(
                brush = Brush.linearGradient(
                    colors = if (isLight) {
                        listOf(Color(0xFF1A1926), Color(0xFF0A0912))
                    } else {
                        listOf(Color(0xF7FFFFFF), Color(0xEBEEF0F8))
                    },
                    start = Offset.Zero,
                    end = Offset(120f, 120f),
                ),
            ).border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (isLight) 0.24f else 0.95f),
                shape = pillShape,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(contentPadding),
                    content = content,
                )
            }
        }
    } else {
        ProfileGlass3DSurface(
            shape = pillShape,
            cornerRadiusDp = 999.dp,
            press = pressValue,
            thickMul = 1.0f,
            modifier = baseMod,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(contentPadding),
                    content = content,
                )
            }
        }
    }
}

/**
 * Circular `38.dp` `.lg-pill` Header Icon Button inside an accessible `48.dp` touch target.
 */
@Composable
fun ProfileGlassIconPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    enabled: Boolean = true,
    badgeCount: Int = 0,
    showDotBadge: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        ProfileGlassPill(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(size),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(size),
                content = content,
            )
        }
        if (badgeCount > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .size(if (badgeCount > 9) 18.dp else 16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B5C)),
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 9.sp,
                )
            }
        } else if (showDotBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B5C)),
            )
        }
    }
}

/**
 * Compact `AMOLED` / `WHITE` 3D Clear Liquid Glass theme toggle pill for top headers.
 */
@Composable
fun LiquidThemeModePill(
    isLight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showIcon: Boolean = true,
) {
    ProfileGlassPill(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
        modifier = modifier.height(34.dp),
    ) {
        if (showIcon) {
            Icon(
                imageVector = if (isLight) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = if (isLight) "WHITE" else "AMOLED",
            fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Custom Switch matching `.lg-switch` (`48x28dp`, white pill track when ON with dark `#0A0810` knob,
 * translucent glass track when OFF with white `#FFFFFF` knob).
 */
@Composable
fun ProfileGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val trackColor by animateColorAsState(
        targetValue = when {
            checked && !isLight -> Color.White
            checked && isLight -> Color(0xFF0A0810)
            !isLight -> Color.White.copy(alpha = 0.14f)
            else -> Color.Black.copy(alpha = 0.12f)
        },
        label = "lg_switch_track",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            checked && !isLight -> Color.White
            checked && isLight -> Color(0xFF0A0810)
            !isLight -> Color.White.copy(alpha = 0.24f)
            else -> Color.Black.copy(alpha = 0.20f)
        },
        label = "lg_switch_border",
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            checked && !isLight -> Color(0xFF0A0810)
            checked && isLight -> Color.White
            else -> Color.White
        },
        label = "lg_switch_thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "lg_switch_offset",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                enabled = enabled,
                role = Role.Switch,
            ) { onCheckedChange(!checked) },
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor)
                .border(1.dp, borderColor, RoundedCornerShape(999.dp))
                .padding(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

/**
 * Clean non-frosted gradient header scrim matching `.lg-header` in `Monogram — Profile & Settings`.
 */
@Composable
fun ProfileGlassHeader(
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val scrim = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFFFFFFFF).copy(alpha = 0.92f),
                    0.68f to Color(0xFFFFFFFF).copy(alpha = 0.52f),
                    1.0f to Color.Transparent,
                ),
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF050507).copy(alpha = 0.85f),
                    0.68f to Color(0xFF050507).copy(alpha = 0.45f),
                    1.0f to Color.Transparent,
                ),
            )
        }
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(scrim)
                .statusBarsPadding(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 14.dp),
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f),
                ) {
                    title()
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = trailing,
                )
            }
        }
    }
}

/**
 * Floating top glass pill toast matching `#toast` in `Monogram — Profile & Settings`.
 */
@Composable
fun ProfileFloatingToast(
    message: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 12.dp),
    ) {
        Surface(
            color = Color(0xE00C0914),
            contentColor = Color.White,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
            shadowElevation = 14.dp,
        ) {
            Text(
                text = message.orEmpty(),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ProfileGlass3DSurface(
    shape: Shape,
    cornerRadiusDp: Dp,
    press: Float,
    thickMul: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val ambient = LocalLiquidGlassAmbient.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(PROFILE_SLAB_3D_AGSL) }.getOrNull()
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
                val cornerDpVal = if (cornerRadiusDp.value > 500f) {
                    (min(size.width, size.height) * 0.5f) / density
                } else {
                    cornerRadiusDp.value
                }

                val cachedFill = Brush.linearGradient(
                    colors = if (isLight) {
                        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.14f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.085f), Color.White.copy(alpha = 0.025f))
                    },
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val cachedBorder = Brush.verticalGradient(
                    colors = if (isLight) {
                        listOf(
                            Color.White.copy(alpha = 0.96f),
                            Color(0xFF94A3B8).copy(alpha = 0.22f),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.10f),
                        )
                    },
                )

                onDrawBehind {
                    if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                        shader.setFloatUniform("uDensity", density)
                        shader.setFloatUniform("uCornerDp", cornerDpVal)
                        shader.setFloatUniform("uPress", press)
                        shader.setFloatUniform("uThickMul", thickMul)
                        shader.setFloatUniform("uLight", if (isLight) 1f else 0f)
                        shader.setFloatUniform("uTilt", ambient.tiltX, ambient.tiltY)
                        shader.setFloatUniform("uSlosh", ambient.sloshX, ambient.sloshY)
                        shader.setFloatUniform("uChromatic", ambient.chromaticAberration)
                        shader.setFloatUniform("uSound", ambient.ambientSound)
                        shader.setFloatUniform("uTime", ambient.timeSec)
                        shader.setFloatUniform(
                            "uAmbientLight",
                            ambient.ambientWarmth,
                            ambient.ambientTwilight,
                            ambient.ambientSpecularGain,
                        )
                        drawRect(brush = ShaderBrush(shader), size = size)
                    } else {
                        drawRoundRect(
                            brush = cachedFill,
                            cornerRadius = corner,
                            size = size,
                        )
                        drawRoundRect(
                            brush = cachedBorder,
                            topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                            size = Size(
                                (size.width - strokePx).coerceAtLeast(0f),
                                (size.height - strokePx).coerceAtLeast(0f),
                            ),
                            cornerRadius = corner,
                            style = Stroke(width = strokePx),
                        )
                    }
                }
            },
        content = content,
    )
}
