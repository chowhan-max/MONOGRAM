package com.example.ui.components

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DepthPhotoAssets
import com.example.data.GyroscopeTiltManager
import com.example.data.OnDeviceDepthEstimator
import com.example.domain.DepthSource
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.cos
import kotlin.math.sin

val LocalGyroTiltManager = compositionLocalOf<GyroscopeTiltManager?> { null }
val LocalDepthEstimator = compositionLocalOf<OnDeviceDepthEstimator?> { null }

// ============================================================================
// AGSL 3D Depth Parallax + Live Liquid Glass Optical Refraction Shader (API 33+)
// - 2-pass depth-map parallax occlusion displacement (foreground pops out cleanly)
// - Subtle chromatic edge dispersion along subject depth boundaries
// - Real-time tilt-driven Liquid Glass caustic specular sheen & curved rim glint
// ============================================================================
private const val DEPTH_PARALLAX_REFRACTION_AGSL = """
uniform shader uImage;
uniform shader uDepthMap;
uniform float2 uSize;
uniform float2 uImgSize;
uniform float2 uDepthSize;
uniform float2 uTilt;
uniform float uTime;
uniform float uStrength;
uniform float uLight;

float2 screenUvToCropUv(float2 uv, float2 canvasSz, float2 imgSz) {
    float scale = max(canvasSz.x / max(imgSz.x, 1.0), canvasSz.y / max(imgSz.y, 1.0));
    float2 scaledImg = imgSz * scale;
    float2 pad = (scaledImg - canvasSz) * 0.5;
    float2 imgPx = uv * canvasSz + pad;
    return imgPx / max(scaledImg, float2(1.0));
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));

    // Gentle overscan zoom (1.07x) so depth displacement never hits texture borders
    float2 overscanUv = (uv - float2(0.5)) / 1.07 + float2(0.5);
    float2 cropUv = screenUvToCropUv(overscanUv, uSize, uImgSize);

    // 2-step iterative parallax lookup for crisp foreground/background separation
    float2 depthPx0 = clamp(cropUv, float2(0.002), float2(0.998)) * uDepthSize;
    float d0 = float(uDepthMap.eval(depthPx0).r);

    float2 parallaxVec = uTilt * uStrength;
    float2 midUv = clamp(cropUv - (d0 - 0.35) * parallaxVec * 0.55, float2(0.002), float2(0.998));
    float d1 = float(uDepthMap.eval(midUv * uDepthSize).r);
    float depth = mix(d0, d1, 0.65);

    // Final depth-displaced sample coordinate
    float2 displacedUv = clamp(cropUv - (depth - 0.35) * parallaxVec, float2(0.002), float2(0.998));

    // Estimate depth-edge gradient for subtle optical chromatic refraction along subject contour
    float2 gradStep = float2(2.0 / max(uDepthSize.x, 1.0), 2.0 / max(uDepthSize.y, 1.0));
    float dRight = float(uDepthMap.eval(clamp(midUv + float2(gradStep.x, 0.0), float2(0.002), float2(0.998)) * uDepthSize).r);
    float dDown = float(uDepthMap.eval(clamp(midUv + float2(0.0, gradStep.y), float2(0.002), float2(0.998)) * uDepthSize).r);
    float edgeGrad = clamp((abs(depth - dRight) + abs(depth - dDown)) * 2.8, 0.0, 1.0);

    float tiltMag = clamp(length(uTilt), 0.0, 1.2);
    float2 chromaShift = uTilt * (0.0028 * edgeGrad * tiltMag);

    float r = float(uImage.eval(clamp(displacedUv + chromaShift, float2(0.002), float2(0.998)) * uImgSize).r);
    float g = float(uImage.eval(displacedUv * uImgSize).g);
    float b = float(uImage.eval(clamp(displacedUv - chromaShift, float2(0.002), float2(0.998)) * uImgSize).b);
    float3 col = float3(r, g, b);

    // Live Liquid Glass specular caustic sweeping across the photo as the phone tilts
    float2 lightDir = float2(0.72, 0.69);
    float sheenCoord = dot(uv - float2(0.5), lightDir);
    float sheenCenter = uTilt.x * 0.42 + uTilt.y * 0.30 + sin(uTime * 0.65) * 0.03;
    float sheenBand = exp(-pow((sheenCoord - sheenCenter) * 4.8, 2.0));
    float depthSparkle = mix(0.45, 1.15, depth);
    float sheenIntensity = sheenBand * depthSparkle * (0.045 + tiltMag * 0.115);

    // Subtle cool cyan/rose prismatic edge reflection around card perimeter
    float2 centered = abs(uv - float2(0.5)) * 2.0;
    float rim = smoothstep(0.74, 1.0, max(centered.x, centered.y));
    float3 prismRim = mix(float3(0.74, 0.91, 1.0), float3(1.0, 0.84, 0.95), clamp(uv.x + uTilt.x * 0.5, 0.0, 1.0));

    col += float3(0.96, 0.98, 1.0) * sheenIntensity;
    col += prismRim * rim * (0.055 + tiltMag * 0.095);

    return half4(clamp(col, float3(0.0), float3(1.0)), 1.0);
}
"""

/**
 * Renders any standard photo as a live Gyroscope 3D Depth Parallax & Liquid Glass Refraction card.
 *
 * - Android 13+ (API 33+): Real-time GPU AGSL depth displacement + chromatic edge dispersion +
 *   tilt-reactive liquid-glass specular sheen using the cached ML Kit / heuristic depth map.
 * - Android 7–12 (API < 33): Smooth multi-layer 3D perspective & foreground cutout parallax +
 *   tilt-reactive glass specular Canvas overlay.
 * - Graceful fallbacks: While depth is computing (or when 3D toggle is off), displays the regular
 *   [MonogramMediaImage] with zero layout shift. On devices without motion sensors, animates a gentle
 *   studio micro-parallax so 3D depth remains visible.
 */
@Composable
fun Gyro3DDepthPhotoCard(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    postKey: String = url,
    enable3DDepth: Boolean = true,
    showBadge: Boolean = true,
) {
    val ambient = LocalLiquidGlassAmbient.current
    val tiltManager = LocalGyroTiltManager.current
    val depthEstimator = LocalDepthEstimator.current

    var cardDepthEnabled by remember(postKey) { mutableStateOf(true) }
    val is3DActive = enable3DDepth && cardDepthEnabled

    var depthAssets by remember(url) { mutableStateOf(depthEstimator?.getCached(url)) }

    LaunchedEffect(url, is3DActive, depthEstimator) {
        if (is3DActive && depthEstimator != null && depthAssets == null) {
            depthAssets = depthEstimator.estimateDepthForUrl(url)
        }
    }

    val hasHardwareSensor = tiltManager?.hasMotionSensor == true
    val targetTiltX = when {
        !is3DActive -> 0f
        hasHardwareSensor -> ambient.tiltX
        else -> sin(ambient.timeSec * 1.15f) * 0.34f
    }
    val targetTiltY = when {
        !is3DActive -> 0f
        hasHardwareSensor -> ambient.tiltY
        else -> cos(ambient.timeSec * 0.85f) * 0.24f
    }

    val smoothTiltX by animateFloatAsState(
        targetValue = targetTiltX,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 240f),
        label = "gyro_3d_tilt_x",
    )
    val smoothTiltY by animateFloatAsState(
        targetValue = targetTiltY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 240f),
        label = "gyro_3d_tilt_y",
    )

    val assets = depthAssets

    Box(modifier = modifier) {
        if (is3DActive && assets != null && !assets.sourceBitmap.isRecycled && !assets.depthBitmap.isRecycled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AgslDepthParallaxLayer(
                    assets = assets,
                    tiltX = smoothTiltX,
                    tiltY = smoothTiltY,
                    timeSec = ambient.timeSec,
                    isLight = ambient.isLight,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LegacyLayeredDepthParallax(
                    assets = assets,
                    contentDescription = contentDescription,
                    tiltX = smoothTiltX,
                    tiltY = smoothTiltY,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            MonogramMediaImage(
                url = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Compact Clear Liquid Glass 3D Depth indicator pill (tap to toggle 3D/2D & recenter gyro)
        if (showBadge && enable3DDepth) {
            val badgeText = when {
                !cardDepthEnabled -> stringResource(R.string.depth_3d_badge_off)
                assets?.depthSource == DepthSource.MLKIT_SUBJECT -> stringResource(R.string.depth_3d_badge_ml)
                else -> stringResource(R.string.depth_3d_badge_live)
            }

            Surface(
                onClick = {
                    val next = !cardDepthEnabled
                    cardDepthEnabled = next
                    if (next) {
                        tiltManager?.recenter()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                color = if (cardDepthEnabled) Color(0x99080B14) else Color(0x73080B14),
                contentColor = Color.White,
                border = BorderStroke(
                    width = 1.dp,
                    brush = if (cardDepthEnabled) {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF7DD3FC).copy(alpha = 0.80f),
                                Color(0xFFE0F2FE).copy(alpha = 0.55f),
                                Color(0xFFD8B4FE).copy(alpha = 0.72f),
                            ),
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.14f),
                            ),
                        )
                    },
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .testTag("post_3d_depth_badge_$postKey"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = stringResource(R.string.depth_3d_toggle_cd),
                        tint = if (cardDepthEnabled) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = badgeText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cardDepthEnabled) Color.White else Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AgslDepthParallaxLayer(
    assets: DepthPhotoAssets,
    tiltX: Float,
    tiltY: Float,
    timeSec: Float,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    val shaderBundle = remember(assets.sourceUrl, assets.sourceBitmap, assets.depthBitmap) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val runtimeShader = RuntimeShader(DEPTH_PARALLAX_REFRACTION_AGSL)
                val imgShader = BitmapShader(
                    assets.sourceBitmap,
                    Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP,
                )
                val depthShader = BitmapShader(
                    assets.depthBitmap,
                    Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP,
                )
                runtimeShader.setInputShader("uImage", imgShader)
                runtimeShader.setInputShader("uDepthMap", depthShader)
                runtimeShader
            }.getOrNull()
        } else {
            null
        }
    }

    if (shaderBundle != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val density = LocalDensity.current.density
        Canvas(
            modifier = modifier.graphicsLayer {
                rotationY = tiltX * 3.2f
                rotationX = -tiltY * 2.8f
                cameraDistance = 14f * density
            },
        ) {
            shaderBundle.setFloatUniform(
                "uSize",
                size.width.coerceAtLeast(1f),
                size.height.coerceAtLeast(1f),
            )
            shaderBundle.setFloatUniform(
                "uImgSize",
                assets.sourceBitmap.width.toFloat().coerceAtLeast(1f),
                assets.sourceBitmap.height.toFloat().coerceAtLeast(1f),
            )
            shaderBundle.setFloatUniform(
                "uDepthSize",
                assets.depthBitmap.width.toFloat().coerceAtLeast(1f),
                assets.depthBitmap.height.toFloat().coerceAtLeast(1f),
            )
            shaderBundle.setFloatUniform("uTilt", tiltX, tiltY)
            shaderBundle.setFloatUniform("uTime", timeSec)
            shaderBundle.setFloatUniform("uStrength", 0.046f)
            shaderBundle.setFloatUniform("uLight", if (isLight) 1f else 0f)
            drawRect(brush = ShaderBrush(shaderBundle), size = size)
        }
    } else {
        LegacyLayeredDepthParallax(
            assets = assets,
            contentDescription = null,
            tiltX = tiltX,
            tiltY = tiltY,
            modifier = modifier,
        )
    }
}

@Composable
private fun LegacyLayeredDepthParallax(
    assets: DepthPhotoAssets,
    contentDescription: String?,
    tiltX: Float,
    tiltY: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val baseImageBitmap = remember(assets.sourceBitmap) { assets.sourceBitmap.asImageBitmap() }
    val fgCutoutBitmap = remember(assets.foregroundCutoutBitmap) {
        assets.foregroundCutoutBitmap?.asImageBitmap()
    }

    Box(modifier = modifier) {
        // Background layer shifts subtly opposite to tilt
        Image(
            bitmap = baseImageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.07f
                    scaleY = 1.07f
                    translationX = -tiltX * 9f * density
                    translationY = -tiltY * 9f * density
                    rotationY = tiltX * 4.0f
                    rotationX = -tiltY * 3.5f
                    cameraDistance = 12f * density
                },
        )

        // Foreground ML Kit cutout shifts forward for true multi-plane 3D separation
        if (fgCutoutBitmap != null) {
            Image(
                bitmap = fgCutoutBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.08f
                        scaleY = 1.08f
                        translationX = tiltX * 11f * density
                        translationY = tiltY * 11f * density
                        rotationY = tiltX * 4.5f
                        rotationX = -tiltY * 4.0f
                        cameraDistance = 12f * density
                    },
            )
        }

        // Tilt-reactive liquid glass specular caustic sheen
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerOffsetX = size.width * (0.5f + tiltX * 0.42f)
            val centerOffsetY = size.height * (0.5f + tiltY * 0.34f)
            val sheenRadius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color(0xFF7DD3FC).copy(alpha = 0.05f),
                        Color.Transparent,
                    ),
                    center = Offset(centerOffsetX, centerOffsetY),
                    radius = sheenRadius,
                ),
            )
        }
    }
}
