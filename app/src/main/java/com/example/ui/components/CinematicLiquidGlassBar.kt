package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor

@Immutable
data class CinematicNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector = selectedIcon,
    val badgeCount: Int = 0,
    val testTag: String = "",
)

// ============================================================================
// Adaptive AGSL Liquid Glass Navigation Bar Shader:
// - Dark / AMOLED mode: Obsidian Black capsule (#121316) with glossy refracting droplet lens
// - Light / White mode: Crystal-Clear White Liquid Glass capsule (transparent optical glass,
//   crisp white bevel rim, subtle cool/rose prism edge, zero gray mud)
// - Smooth canvas-boundary shadow fade guarantees ZERO rectangular clipping artifacts
// ============================================================================
private const val LIQUID_GLASS_BAR_AGSL = """
uniform float uDensity;
uniform shader uBarTex;
uniform float2 uTexSize;
uniform float2 uStageSize;
uniform float4 uBarRect;
uniform float4 uLensRect;
uniform float uVelocity;
uniform float uMagnify;
uniform float uLight;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r, r);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float stageEdgeFade(float2 cssPos) {
    float dEdge = min(min(cssPos.x, uStageSize.x - cssPos.x), min(cssPos.y, uStageSize.y - cssPos.y));
    return smoothstep(0.0, 9.0, dEdge);
}

float4 sampleBar(float2 cssPos) {
    float2 barCenter = uBarRect.xy + uBarRect.zw * 0.5;
    float2 barHalf   = uBarRect.zw * 0.5;
    float barR       = barHalf.y;

    float dBar = sdRoundedBox(cssPos - barCenter, barHalf, barR);
    if (dBar > 26.0) {
        return float4(0.0, 0.0, 0.0, 0.0);
    }

    float edgeFade = stageEdgeFade(cssPos);

    // Compact contact shadow that smoothly reaches zero before canvas edges (zero rectangle box)
    float dShadow = sdRoundedBox(cssPos - (barCenter + float2(0.0, 6.0)), barHalf - float2(4.0, 2.0), barR);
    float dCon    = sdRoundedBox(cssPos - (barCenter + float2(0.0, 2.5)), barHalf - float2(1.0, 0.5), barR);
    float ambMul  = (uLight > 0.5) ? 0.12 : 0.34;
    float conMul  = (uLight > 0.5) ? 0.10 : 0.28;
    float ambSh   = exp(-max(dShadow, 0.0) * 0.13) * ambMul;
    float conSh   = exp(-max(dCon, 0.0) * 0.24) * conMul;
    float shAlpha = clamp((ambSh + conSh) * edgeFade, 0.0, (uLight > 0.5) ? 0.16 : 0.54);
    float3 shadowCol = (uLight > 0.5) ? float3(0.08, 0.10, 0.16) : float3(0.0, 0.0, 0.0);

    float barMask = 1.0 - smoothstep(-0.9, 0.9, dBar);
    if (barMask <= 0.001) {
        return float4(shadowCol * shAlpha, shAlpha);
    }

    float2 localBar = (cssPos - barCenter) / max(barHalf, float2(1.0, 1.0));
    float2 texUV = (cssPos - uBarRect.xy) / max(uBarRect.zw, float2(1.0, 1.0));
    half4 ui = half4(0.0);
    if (texUV.x >= 0.0 && texUV.x <= 1.0 && texUV.y >= 0.0 && texUV.y <= 1.0) {
        ui = uBarTex.eval(texUV * uTexSize);
    }
    float uiA = float(ui.a);
    float rim = 1.0 - smoothstep(0.0, 1.9, abs(dBar));
    float rimLight = mix(0.28, 0.88, 1.0 - smoothstep(-1.0, 1.0, localBar.y));

    if (uLight < 0.5) {
        // Dark Mode: Obsidian Black Liquid Glass Bar
        float3 surf = float3(0.072, 0.075, 0.086);
        surf += float3(0.026, 0.028, 0.034) * (1.0 - smoothstep(-1.0, 0.35, localBar.y));
        surf -= float3(0.020, 0.020, 0.020) * smoothstep(0.35, 1.0, localBar.y);
        surf += float3(0.34, 0.36, 0.42) * rim * rimLight;
        surf = surf * (1.0 - uiA) + float3(ui.rgb);

        float barAlpha = 0.94 * barMask;
        float outAlpha = barAlpha + shAlpha * (1.0 - barAlpha);
        return float4(surf * barAlpha + shadowCol * shAlpha * (1.0 - barAlpha), outAlpha);
    } else {
        // Light / White Mode: Pure Crystal-Clear Liquid Glass connected seamlessly to backdrop
        float topArc = 1.0 - smoothstep(-1.0, 0.15, localBar.y);
        float3 glassCol = float3(1.0, 1.0, 1.0);
        // Subtle icy/rose prism accent only on bevel rim
        float3 prism = mix(float3(0.84, 0.93, 1.0), float3(1.0, 0.91, 0.96), clamp(localBar.x * 0.5 + 0.5, 0.0, 1.0));
        glassCol = mix(glassCol, prism, rim * 0.35);

        float glassAlpha = clamp(0.18 + topArc * 0.16 + rim * mix(0.22, 0.56, rimLight), 0.18, 0.68);
        // Outer 1px whisper hairline so clear glass reads cleanly on pure white backgrounds
        float outerStroke = (1.0 - smoothstep(0.0, 1.15, abs(dBar))) * 0.14;
        float3 strokeCol = float3(0.55, 0.62, 0.74);

        // Straight color compositing of sharp dark icons over clear white glass
        float3 uiStraight = (uiA > 0.001) ? (float3(ui.rgb) / uiA) : float3(0.0);
        float3 baseCol = mix(glassCol, strokeCol, outerStroke);
        float baseA = max(glassAlpha, outerStroke);

        float finalA = (uiA + baseA * (1.0 - uiA)) * barMask;
        float3 finalPremul = (uiStraight * uiA + baseCol * baseA * (1.0 - uiA)) * barMask;
        float outAlpha = finalA + shAlpha * (1.0 - finalA);
        return float4(finalPremul + shadowCol * shAlpha * (1.0 - finalA), outAlpha);
    }
}

float4 renderPixel(float2 cssPos) {
    float4 base = sampleBar(cssPos);

    float2 lensCenter = uLensRect.xy;
    float2 lensHalf   = uLensRect.zw * 0.5;
    float2 rel        = cssPos - lensCenter;
    float r           = lensHalf.y;

    float dLens = sdRoundedBox(rel, lensHalf, r);
    if (dLens > 20.0) {
        return base;
    }

    // Moving droplet drop shadow (bounded inside stage via edgeFade)
    if (dLens > -1.0) {
        float edgeFade = stageEdgeFade(cssPos);
        float liftY = 4.5 + 3.5 * uMagnify;
        float dSoft  = sdRoundedBox(rel - float2(0.0, liftY), lensHalf - float2(4.0, 2.0), lensHalf.y);
        float dTight = sdRoundedBox(rel - float2(0.0, 2.0 + 1.2 * uMagnify), lensHalf - float2(1.0, 1.0), lensHalf.y);
        float pillMul = (uLight > 0.5) ? 0.12 : 0.34;
        float pillSh = clamp(
            (exp(-max(dSoft, 0.0) * 0.13) * (pillMul + 0.14 * uMagnify) +
             exp(-max(dTight, 0.0) * 0.24) * (pillMul * 0.8 + 0.12 * uMagnify)) * edgeFade,
            0.0, (uLight > 0.5) ? 0.16 : 0.54
        );
        base.rgb *= (1.0 - pillSh);
        base.a = base.a + pillSh * (1.0 - base.a);
    }

    float lensMask = 1.0 - smoothstep(-0.85, 0.85, dLens);
    if (lensMask <= 0.001) {
        return base;
    }

    float eps = 0.55;
    float gx = sdRoundedBox(rel + float2(eps, 0.0), lensHalf, r) - sdRoundedBox(rel - float2(eps, 0.0), lensHalf, r);
    float gy = sdRoundedBox(rel + float2(0.0, eps), lensHalf, r) - sdRoundedBox(rel - float2(0.0, eps), lensHalf, r);
    float2 outDir = normalize(float2(gx, gy) + float2(0.00001, 0.00001));
    float2 inwardDir = -outDir;

    float bevelW = min(lensHalf.y * 0.25, 7.5);
    float edgeT = clamp(max(0.0, -dLens) / max(bevelW, 0.001), 0.0, 1.0);

    float rimSlope = pow(max(1.0 - edgeT, 0.0001), 1.85) * (1.75 + 0.45 * uMagnify);
    float2 normP = rel / max(lensHalf, float2(1.0, 1.0));
    float2 slopeXY = outDir * rimSlope + normP * (0.03 + 0.05 * uMagnify) - float2(uVelocity * 0.028, 0.0);
    float3 N = normalize(float3(slopeXY.x, slopeXY.y, 1.0));

    // Meniscus wrap-around refraction confined cleanly to outer glass rim so text stays crisp
    float rimCurve   = pow(max(1.0 - edgeT, 0.0001), 2.15);
    float2 baseDisp  = inwardDir * (9.5 + 5.5 * uMagnify) * rimCurve;
    float2 magOffset = -rel * (0.025 + 0.10 * uMagnify) * (0.65 + 0.35 * edgeT);
    float spread     = 0.06 + 0.04 * uMagnify;

    float4 sR = sampleBar(cssPos + baseDisp * (1.0 - spread) + magOffset);
    float4 sG = sampleBar(cssPos + baseDisp + magOffset);
    float4 sB = sampleBar(cssPos + baseDisp * (1.0 + spread) + magOffset);

    float3 glassPremul = float3(sR.r, sG.g, sB.b);
    float refAlpha     = clamp((sR.a + sG.a + sB.a) / 3.0, 0.0, 1.0);

    // Borderless glossy studio highlights & Fresnel grazing reflection
    float3 V  = float3(0.0, 0.0, 1.0);
    float3 H1 = normalize(normalize(float3(-0.32, -0.82, 0.48)) + V);
    float3 H2 = normalize(normalize(float3( 0.34,  0.80, 0.50)) + V);
    float specTop = pow(max(dot(N, H1), 0.0001), 115.0) * (0.48 + 0.14 * uMagnify);
    float specBot = pow(max(dot(N, H2), 0.0001),  95.0) * (0.28 + 0.10 * uMagnify);

    float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 2.8);
    float topBias = clamp(0.65 - N.y * 0.45, 0.25, 1.0);

    if (uLight < 0.5) {
        float3 studioRefl = float3(0.25, 0.27, 0.34) * fresnel * topBias * (0.85 + 0.25 * uMagnify);
        glassPremul += float3(0.046, 0.048, 0.058) * (0.55 + 0.45 * edgeT) * (0.35 + 0.65 * refAlpha);
        glassPremul += studioRefl + float3(1.0, 0.99, 0.98) * (specTop + specBot);

        float glassAlpha = clamp(max(refAlpha, 0.16 + fresnel * 0.52 + (specTop + specBot) * 0.90), 0.0, 1.0);
        float4 glassSample = float4(clamp(glassPremul, float3(0.0, 0.0, 0.0), float3(glassAlpha, glassAlpha, glassAlpha)), glassAlpha);
        return mix(base, glassSample, lensMask);
    } else {
        // Light Mode Crystal Droplet Lens: pure white optical refraction & bright ice prism rim
        float3 lightRimCol = mix(float3(1.0, 1.0, 1.0), float3(0.86, 0.94, 1.0), 0.30);
        float3 whiteSparkle = lightRimCol * fresnel * topBias * 0.55 + float3(1.0, 1.0, 1.0) * (specTop + specBot) * 0.85;
        // Whisper-clean outer ring around the crystal droplet so its shape is crisp over white
        float dropletRim = (1.0 - smoothstep(0.0, 1.4, abs(dLens))) * 0.20;
        float3 dropletOutline = float3(0.62, 0.70, 0.82) * dropletRim;

        float glassAlpha = clamp(max(refAlpha, 0.12 + fresnel * 0.38 + (specTop + specBot) * 0.72 + dropletRim), 0.0, 0.92);
        float3 outPremul = glassPremul + whiteSparkle + dropletOutline;
        float4 glassSample = float4(clamp(outPremul, float3(0.0, 0.0, 0.0), float3(glassAlpha, glassAlpha, glassAlpha)), glassAlpha);
        return mix(base, glassSample, lensMask);
    }
}

half4 main(float2 fragCoord) {
    float dpr = max(uDensity, 0.5);
    float2 cssFrag = fragCoord / dpr;
    float4 col = clamp(renderPixel(cssFrag), float4(0.0, 0.0, 0.0, 0.0), float4(1.0, 1.0, 1.0, 1.0));
    return half4(col.r, col.g, col.b, col.a);
}
"""

private class LiquidBarPhysicsState(initialIndex: Int) {
    var pos: Float = initialIndex.toFloat()
    var vel: Float = 0f
    var target: Float = initialIndex.toFloat()
    var magnify: Float = 0f
    var dragging: Boolean = false
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    fun wake() {
        wakeSignal.trySend(Unit)
    }

    suspend fun awaitWake() {
        wakeSignal.receive()
    }

    fun needsStep(): Boolean =
        dragging ||
            abs(target - pos) >= 0.0005f ||
            abs(vel) >= 0.0005f ||
            magnify >= 0.0005f
}

private class LiquidBarTextureCache {
    var bitmap: Bitmap? = null
    var canvas: AndroidCanvas? = null
    var shader: BitmapShader? = null
    var width: Int = 0
    var height: Int = 0
    var lastPos: Float = Float.NaN
    var lastCount: Int = -1
    var lastSignature: String = ""

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = AndroidColor.rgb(255, 56, 76)
    }
    val rectTmp = RectF()
    val pathTmp = Path()

    fun ensureBitmap(wPx: Int, hPx: Int): Boolean {
        val safeW = wPx.coerceAtLeast(16)
        val safeH = hPx.coerceAtLeast(16)
        if (bitmap != null && width == safeW && height == safeH) {
            return false
        }
        bitmap?.recycle()
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        bitmap = bmp
        canvas = AndroidCanvas(bmp)
        shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        width = safeW
        height = safeH
        lastPos = Float.NaN
        return true
    }

    fun release() {
        bitmap?.recycle()
        bitmap = null
        canvas = null
        shader = null
    }
}

private fun resolveIconKind(tab: CinematicNavTab): String {
    val key = "${tab.testTag} ${tab.label}".lowercase()
    return when {
        "home" in key -> "home"
        "search" in key -> "search"
        "discover" in key || "explore" in key -> "discover"
        "create" in key -> "create"
        "reels" in key -> "reels"
        "chat" in key || "messages" in key -> "chat"
        "profile" in key -> "profile"
        "monitor" in key || "shield" in key -> "monitor"
        else -> "home"
    }
}

private fun drawExactBarIcon(
    canvas: AndroidCanvas,
    cache: LiquidBarTextureCache,
    kind: String,
    cx: Float,
    cy: Float,
    size: Float,
    color: Int,
) {
    val s = size * 0.5f
    val stroke = cache.strokePaint
    val fill = cache.fillPaint
    val path = cache.pathTmp
    val rect = cache.rectTmp

    stroke.color = color
    fill.color = color

    canvas.save()
    canvas.translate(cx, cy)

    when (kind) {
        "home" -> {
            path.reset()
            path.moveTo(0f, -s * 0.96f)
            path.lineTo(s * 0.95f, -s * 0.14f)
            path.quadTo(s * 1.02f, -s * 0.06f, s * 0.95f, s * 0.02f)
            path.lineTo(s * 0.78f, s * 0.02f)
            path.lineTo(s * 0.78f, s * 0.84f)
            path.quadTo(s * 0.78f, s * 0.96f, s * 0.64f, s * 0.96f)
            path.lineTo(s * 0.22f, s * 0.96f)
            path.lineTo(s * 0.22f, s * 0.42f)
            path.quadTo(s * 0.22f, s * 0.28f, s * 0.08f, s * 0.28f)
            path.lineTo(-s * 0.08f, s * 0.28f)
            path.quadTo(-s * 0.22f, s * 0.28f, -s * 0.22f, s * 0.42f)
            path.lineTo(-s * 0.22f, s * 0.96f)
            path.lineTo(-s * 0.64f, s * 0.96f)
            path.quadTo(-s * 0.78f, s * 0.96f, -s * 0.78f, s * 0.84f)
            path.lineTo(-s * 0.78f, s * 0.02f)
            path.lineTo(-s * 0.95f, s * 0.02f)
            path.quadTo(-s * 1.02f, -s * 0.06f, -s * 0.95f, -s * 0.14f)
            path.close()
            canvas.drawPath(path, fill)
        }

        "search" -> {
            stroke.strokeWidth = s * 0.22f
            canvas.drawCircle(-s * 0.14f, -s * 0.14f, s * 0.62f, stroke)
            canvas.drawLine(s * 0.32f, s * 0.32f, s * 0.86f, s * 0.86f, stroke)
        }

        "discover" -> {
            stroke.strokeWidth = s * 0.20f
            canvas.drawCircle(0f, 0f, s * 0.86f, stroke)
            path.reset()
            path.moveTo(s * 0.40f, -s * 0.40f)
            path.lineTo(s * 0.12f, s * 0.12f)
            path.lineTo(-s * 0.40f, s * 0.40f)
            path.lineTo(-s * 0.12f, -s * 0.12f)
            path.close()
            canvas.drawPath(path, fill)
        }

        "create" -> {
            stroke.strokeWidth = s * 0.20f
            rect.set(-s * 0.80f, -s * 0.80f, s * 0.80f, s * 0.80f)
            canvas.drawRoundRect(rect, s * 0.34f, s * 0.34f, stroke)
            canvas.drawLine(0f, -s * 0.40f, 0f, s * 0.40f, stroke)
            canvas.drawLine(-s * 0.40f, 0f, s * 0.40f, 0f, stroke)
        }

        "reels" -> {
            stroke.strokeWidth = s * 0.18f
            path.reset()
            path.moveTo(-s * 0.86f, -s * 0.38f)
            path.lineTo(-s * 0.86f, s * 0.56f)
            path.quadTo(-s * 0.86f, s * 0.86f, -s * 0.56f, s * 0.86f)
            path.lineTo(s * 0.42f, s * 0.86f)
            canvas.drawPath(path, stroke)

            rect.set(-s * 0.48f, -s * 0.84f, s * 0.86f, s * 0.50f)
            canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, stroke)

            path.reset()
            path.moveTo(-s * 0.02f, -s * 0.42f)
            path.lineTo(s * 0.46f, -s * 0.17f)
            path.lineTo(-s * 0.02f, s * 0.08f)
            path.close()
            canvas.drawPath(path, fill)
        }

        "chat" -> {
            stroke.strokeWidth = s * 0.20f
            path.reset()
            path.moveTo(-s * 0.56f, -s * 0.72f)
            path.lineTo(s * 0.56f, -s * 0.72f)
            path.quadTo(s * 0.86f, -s * 0.72f, s * 0.86f, -s * 0.42f)
            path.lineTo(s * 0.86f, s * 0.28f)
            path.quadTo(s * 0.86f, s * 0.58f, s * 0.56f, s * 0.58f)
            path.lineTo(-s * 0.26f, s * 0.58f)
            path.lineTo(-s * 0.74f, s * 0.86f)
            path.lineTo(-s * 0.68f, s * 0.44f)
            path.quadTo(-s * 0.86f, s * 0.36f, -s * 0.86f, s * 0.20f)
            path.lineTo(-s * 0.86f, -s * 0.42f)
            path.quadTo(-s * 0.86f, -s * 0.72f, -s * 0.56f, -s * 0.72f)
            path.close()
            canvas.drawPath(path, stroke)

            canvas.drawCircle(-s * 0.28f, -s * 0.08f, s * 0.10f, fill)
            canvas.drawCircle(s * 0.02f, -s * 0.08f, s * 0.10f, fill)
            canvas.drawCircle(s * 0.32f, -s * 0.08f, s * 0.10f, fill)
        }

        "profile" -> {
            stroke.strokeWidth = s * 0.20f
            canvas.drawCircle(0f, -s * 0.42f, s * 0.38f, stroke)
            path.reset()
            path.moveTo(-s * 0.78f, s * 0.82f)
            path.quadTo(-s * 0.78f, s * 0.24f, 0f, s * 0.24f)
            path.quadTo(s * 0.78f, s * 0.24f, s * 0.78f, s * 0.82f)
            path.close()
            canvas.drawPath(path, stroke)
        }

        else -> {
            stroke.strokeWidth = s * 0.20f
            path.reset()
            path.moveTo(0f, -s * 0.88f)
            path.lineTo(s * 0.72f, -s * 0.56f)
            path.lineTo(s * 0.72f, s * 0.06f)
            path.quadTo(s * 0.72f, s * 0.62f, 0f, s * 0.92f)
            path.quadTo(-s * 0.72f, s * 0.62f, -s * 0.72f, s * 0.06f)
            path.lineTo(-s * 0.72f, -s * 0.56f)
            path.close()
            canvas.drawPath(path, stroke)
        }
    }

    canvas.restore()
}

private fun renderBarIconsToBitmap(
    cache: LiquidBarTextureCache,
    tabs: List<CinematicNavTab>,
    currentPos: Float,
    isLight: Boolean,
) {
    val bmp = cache.bitmap ?: return
    val canvas = cache.canvas ?: return
    val w = cache.width.toFloat()
    val h = cache.height.toFloat()
    if (w <= 0f || h <= 0f || tabs.isEmpty()) return

    val signature = (if (isLight) "L:" else "D:") + tabs.joinToString("|") { "${it.label}:${it.badgeCount}:${it.testTag}" }
    if (!cache.lastPos.isNaN() &&
        abs(cache.lastPos - currentPos) < 0.0004f &&
        cache.lastCount == tabs.size &&
        cache.lastSignature == signature
    ) {
        return
    }
    cache.lastPos = currentPos
    cache.lastCount = tabs.size
    cache.lastSignature = signature

    bmp.eraseColor(AndroidColor.TRANSPARENT)

    val padX = w * 0.042f
    val slotW = (w - padX * 2f) / tabs.size.toFloat()
    val iconSize = min(h * 0.34f, slotW * 0.36f)
    val fontSize = min(h * 0.165f, slotW * 0.185f).roundToInt().toFloat().coerceAtLeast(10f)

    cache.textPaint.textSize = fontSize
    val fm = cache.textPaint.fontMetrics
    val textBaselineOffset = -(fm.ascent + fm.descent) * 0.5f

    tabs.forEachIndexed { i, tab ->
        val cx = padX + slotW * (i + 0.5f)
        val t = (1.0f - abs(currentPos - i) * 1.45f).coerceAtLeast(0f)
        val s = t * t * (3.0f - 2.0f * t)

        val color = if (isLight) {
            val r = (93f + (12f - 93f) * s).roundToInt()
            val g = (87f + (9f - 87f) * s).roundToInt()
            val b = (110f + (20f - 110f) * s).roundToInt()
            AndroidColor.rgb(r, g, b)
        } else {
            val r = (138f + (255f - 138f) * s).roundToInt()
            val g = (142f + (255f - 142f) * s).roundToInt()
            val b = (154f + (255f - 154f) * s).roundToInt()
            AndroidColor.rgb(r, g, b)
        }

        drawExactBarIcon(
            canvas = canvas,
            cache = cache,
            kind = resolveIconKind(tab),
            cx = cx,
            cy = h * 0.38f,
            size = iconSize,
            color = color,
        )

        if (tab.badgeCount > 0) {
            canvas.drawCircle(
                cx + iconSize * 0.46f,
                h * 0.38f - iconSize * 0.38f,
                iconSize * 0.14f,
                cache.badgePaint,
            )
        }

        cache.textPaint.color = color
        canvas.drawText(
            tab.label,
            cx,
            h * 0.77f + textBaselineOffset,
            cache.textPaint,
        )
    }
}

/**
 * Adaptive 3D Liquid Glass Navigation Bar:
 * - Dark / AMOLED mode: Obsidian Black capsule with borderless refracting droplet lens.
 * - Light / White mode: Crystal-Clear White Liquid Glass capsule connected seamlessly to the
 *   Alabaster Silk / custom photo backdrop with crisp white bevels and dark carbon icons.
 * - Smooth edge-faded shadow prevents any rectangular clipping around the bar.
 */
@Composable
fun CinematicLiquidGlassNavBar(
    tabs: List<CinematicNavTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return

    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val count = tabs.size
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val latestOnTabSelected by rememberUpdatedState(onTabSelected)
    val latestTabs by rememberUpdatedState(tabs)

    val physics = remember { LiquidBarPhysicsState(safeSelected) }
    val texCache = remember { LiquidBarTextureCache() }
    var frameTick by remember { mutableLongStateOf(0L) }
    var containerWidthPx by remember { mutableLongStateOf(0L) }
    var lastHapticSlot by remember { mutableLongStateOf(safeSelected.toLong()) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { texCache.release() }
    }

    val safeSelectedState by rememberUpdatedState(safeSelected)

    LaunchedEffect(safeSelected) {
        if (!physics.dragging) {
            physics.target = safeSelected.toFloat()
            physics.wake()
        }
    }

    LaunchedEffect(count) {
        physics.pos = physics.pos.coerceIn(0f, (count - 1).toFloat())
        physics.target = physics.target.coerceIn(0f, (count - 1).toFloat())
        physics.wake()
    }

    LaunchedEffect(Unit) {
        while (true) {
            var lastNanos = 0L
            while (physics.needsStep()) {
                withFrameNanos { now ->
                    if (lastNanos == 0L) {
                        lastNanos = now
                        return@withFrameNanos
                    }
                    val dt = min(0.033f, (now - lastNanos) * 1e-9f).coerceAtLeast(0.001f)
                    lastNanos = now

                    val stiffness = if (physics.dragging) 420.0f else 220.0f
                    val damping = if (physics.dragging) 32.0f else 23.0f
                    physics.vel += ((physics.target - physics.pos) * stiffness - physics.vel * damping) * dt
                    physics.pos += physics.vel * dt
                    physics.pos = physics.pos.coerceIn(-0.12f, (count - 1) + 0.12f)

                    val speed = abs(physics.vel)
                    val targetMag = if (physics.dragging) 1.0f else min(1.0f, speed * 0.55f)
                    val magRate = if (targetMag > physics.magnify) 14.0f else 7.5f
                    physics.magnify += (targetMag - physics.magnify) * min(1.0f, dt * magRate)

                    frameTick = now
                }
            }
            physics.pos = physics.target.coerceIn(0f, (count - 1).toFloat())
            physics.vel = 0f
            physics.magnify = 0f
            frameTick = System.nanoTime()
            physics.awaitWake()
        }
    }

    fun computeBarWidthCss(cssW: Float): Float {
        val edgeGapPerSide = (cssW * 0.038f).coerceIn(10f, 18f)
        return (cssW - edgeGapPerSide * 2f).coerceIn(220f, 460f)
    }

    fun isInsidePillTouchArea(posPx: Offset): Boolean {
        val d = max(density, 0.5f)
        val cssW = (containerWidthPx.toFloat() / d).coerceAtLeast(1f)
        val cssH = 92f
        val barW = computeBarWidthCss(cssW)
        val barH = 64f
        val barX = (cssW - barW) * 0.5f
        val barY = (cssH - barH) * 0.5f - 1f
        val xCss = posPx.x / d
        val yCss = posPx.y / d
        return xCss in (barX - 12f)..(barX + barW + 12f) &&
            yCss in (barY - 10f)..(barY + barH + 10f)
    }

    fun xPxToSlot(xPx: Float): Float {
        val cssW = (containerWidthPx.toFloat() / max(density, 0.5f)).coerceAtLeast(1f)
        val barW = computeBarWidthCss(cssW)
        val barX = (cssW - barW) * 0.5f
        val padX = barW * 0.042f
        val slotW = (barW - padX * 2f) / count.toFloat()
        val xCss = xPx / max(density, 0.5f)
        val raw = (xCss - (barX + padX)) / max(slotW, 1f) - 0.5f
        return raw.coerceIn(0f, (count - 1).toFloat())
    }

    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_BAR_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(92.dp)
                .onSizeChanged { containerWidthPx = it.width.toLong() }
                .pointerInput(count, density) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isInsidePillTouchArea(down.position)) {
                            return@awaitEachGesture
                        }
                        down.consume()
                        physics.dragging = true
                        physics.target = xPxToSlot(down.position.x)
                        physics.wake()
                        val startSnap = physics.target.roundToInt().coerceIn(0, count - 1)
                        lastHapticSlot = startSnap.toLong()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        frameTick = System.nanoTime()

                        var completedCleanly = false
                        var finalIdx = startSnap
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null) {
                                    break
                                }
                                if (!change.pressed) {
                                    if (!change.isConsumed) {
                                        change.consume()
                                    }
                                    finalIdx = xPxToSlot(change.position.x).roundToInt().coerceIn(0, count - 1)
                                    completedCleanly = true
                                    break
                                }
                                change.consume()
                                val slotF = xPxToSlot(change.position.x)
                                physics.target = slotF
                                physics.wake()
                                val snapped = slotF.roundToInt().coerceIn(0, count - 1)
                                finalIdx = snapped
                                if (snapped.toLong() != lastHapticSlot) {
                                    lastHapticSlot = snapped.toLong()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        } finally {
                            physics.dragging = false
                            if (completedCleanly) {
                                physics.target = finalIdx.toFloat()
                                physics.wake()
                                latestOnTabSelected(finalIdx)
                            } else {
                                physics.target = safeSelectedState.toFloat()
                                physics.wake()
                            }
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick

                val cssW = size.width / max(density, 0.5f)
                val cssH = size.height / max(density, 0.5f)
                if (cssW < 10f || cssH < 10f) return@Canvas

                val barW = computeBarWidthCss(cssW)
                val barH = 64f
                val barX = (cssW - barW) * 0.5f
                val barY = (cssH - barH) * 0.5f - 1f

                val padX = barW * 0.042f
                val slotW = (barW - padX * 2f) / count.toFloat()
                val lensX = barX + padX + slotW * (physics.pos + 0.5f)
                val lensY = barY + barH * 0.5f

                val clampedSpd = abs(physics.vel).coerceAtMost(5.0f)
                val lensW = slotW * 1.08f * (1.0f + physics.magnify * 0.14f + clampedSpd * 0.02f)
                val lensH = barH * 0.90f * (1.0f + physics.magnify * 0.18f - clampedSpd * 0.008f)

                val texScale = density.coerceIn(1.5f, 2.5f)
                val texW = (barW * texScale).roundToInt().coerceAtLeast(16)
                val texH = (barH * texScale).roundToInt().coerceAtLeast(16)
                texCache.ensureBitmap(texW, texH)
                renderBarIconsToBitmap(
                    cache = texCache,
                    tabs = latestTabs,
                    currentPos = physics.pos,
                    isLight = isLight,
                )

                val shader = runtimeShader
                val barTexShader = texCache.shader
                if (shader != null && barTexShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    shader.setInputShader("uBarTex", barTexShader)
                    shader.setFloatUniform("uDensity", density)
                    shader.setFloatUniform("uTexSize", texW.toFloat(), texH.toFloat())
                    shader.setFloatUniform("uStageSize", cssW, cssH)
                    shader.setFloatUniform("uBarRect", barX, barY, barW, barH)
                    shader.setFloatUniform("uLensRect", lensX, lensY, lensW, lensH)
                    shader.setFloatUniform("uVelocity", physics.vel.coerceIn(-4.0f, 4.0f))
                    shader.setFloatUniform("uMagnify", physics.magnify)
                    shader.setFloatUniform("uLight", if (isLight) 1f else 0f)
                    drawRect(brush = ShaderBrush(shader), size = size)
                } else {
                    val bx = barX * density
                    val by = barY * density
                    val bw = barW * density
                    val bh = barH * density
                    val br = bh * 0.5f

                    drawRoundRect(
                        color = if (isLight) Color(0xFF0C1222).copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.34f),
                        topLeft = Offset(bx + 2f * density, by + 5f * density),
                        size = Size(bw - 4f * density, bh),
                        cornerRadius = CornerRadius(br, br),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isLight) {
                                listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.24f))
                            } else {
                                listOf(Color(0xF0191A1E), Color(0xF00E0F12))
                            },
                            startY = by,
                            endY = by + bh,
                        ),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(br, br),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isLight) {
                                listOf(Color.White.copy(alpha = 0.96f), Color(0xFFD6E6FF).copy(alpha = 0.55f))
                            } else {
                                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                            },
                            startY = by,
                            endY = by + bh,
                        ),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(br, br),
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    val barClipPath = ComposePath().apply {
                        addRoundRect(RoundRect(bx, by, bx + bw, by + bh, br, br))
                    }
                    clipPath(barClipPath) {
                        texCache.bitmap?.let { bmp ->
                            drawContext.canvas.nativeCanvas.drawBitmap(
                                bmp,
                                null,
                                RectF(bx, by, bx + bw, by + bh),
                                null,
                            )
                        }
                    }

                    val lx = (lensX - lensW * 0.5f) * density
                    val ly = (lensY - lensH * 0.5f) * density
                    val lw = lensW * density
                    val lh = lensH * density
                    val lr = lh * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isLight) {
                                listOf(
                                    Color.White.copy(alpha = 0.40f),
                                    Color.White.copy(alpha = 0.10f),
                                    Color.White.copy(alpha = 0.28f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.30f),
                                    Color.White.copy(alpha = 0.08f),
                                    Color.White.copy(alpha = 0.18f),
                                )
                            },
                            startY = ly,
                            endY = ly + lh,
                        ),
                        topLeft = Offset(lx, ly),
                        size = Size(lw, lh),
                        cornerRadius = CornerRadius(lr, lr),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isLight) {
                                listOf(
                                    Color.White.copy(alpha = 0.96f),
                                    Color(0xFF94A3B8).copy(alpha = 0.24f),
                                    Color.White.copy(alpha = 0.80f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    Color.White.copy(alpha = 0.18f),
                                    Color.White.copy(alpha = 0.42f),
                                )
                            },
                            startY = ly,
                            endY = ly + lh,
                        ),
                        topLeft = Offset(lx, ly),
                        size = Size(lw, lh),
                        cornerRadius = CornerRadius(lr, lr),
                        style = Stroke(width = 1.25.dp.toPx()),
                    )
                }
            }

            val cssWidthForRow = (containerWidthPx.toFloat() / max(density, 0.5f)).coerceAtLeast(220f)
            val rowBarWidthDp = computeBarWidthCss(cssWidthForRow).dp
            Row(
                modifier = Modifier
                    .width(rowBarWidthDp)
                    .padding(horizontal = (rowBarWidthDp.value * 0.042f).dp)
                    .height(64.dp),
            ) {
                tabs.forEachIndexed { index, tab ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(if (tab.testTag.isNotBlank()) Modifier.testTag(tab.testTag) else Modifier)
                            .semantics {
                                selected = (index == safeSelected)
                                role = Role.Tab
                                onClick(label = tab.label) {
                                    latestOnTabSelected(index)
                                    true
                                }
                            },
                    )
                }
            }
        }
    }
}
