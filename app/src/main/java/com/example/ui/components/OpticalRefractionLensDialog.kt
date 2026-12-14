package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import kotlin.math.roundToInt

/**
 * Interactive 3D Optical Refraction Lens inspector matching `#optical-fs` from the design spec.
 * Users drag or tap anywhere over the photo to bend light inside a magnified crown-glass droplet
 * with real-time adjustable refraction power and chromatic prism dispersion.
 */
@Composable
fun OpticalRefractionLensDialog(
    imageUrl: String,
    authorUsername: String,
    aspectRatio: Float,
    onDismiss: () -> Unit,
) {
    var lensNorm by remember(imageUrl) { mutableStateOf(Offset(0.5f, 0.45f)) }
    var refractionPower by remember { mutableFloatStateOf(0.58f) }
    var chromaticDispersion by remember { mutableFloatStateOf(0.50f) }

    val lensDiameter = 148.dp
    val density = LocalDensity.current
    val magScale = 1.45f + refractionPower * 1.35f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("optical_lens_dialog"),
        ) {
            // Top HUD bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = PureWhite.copy(alpha = 0.08f),
                        contentColor = Color(0xFF7DD3FC),
                        shape = RoundedCornerShape(999.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, PureWhite.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LensBlur,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.optical_lens_title),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Text(
                        text = "@$authorUsername",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = PureWhite.copy(alpha = 0.65f),
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PureWhite.copy(alpha = 0.08f))
                        .border(1.dp, PureWhite.copy(alpha = 0.22f), CircleShape)
                        .testTag("optical_lens_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.optical_lens_close_cd),
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.optical_lens_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.68f),
            )

            Spacer(Modifier.height(14.dp))

            // Interactive Optical Refraction Stage
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio.coerceIn(0.68f, 1.45f))
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, PureWhite.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                        .background(Color(0xFF0A0A0D))
                        .pointerInput(imageUrl) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                                val ny = (offset.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                                lensNorm = Offset(nx, ny)
                            }
                        }
                        .pointerInput(imageUrl) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val nx = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                                val ny = (change.position.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                                lensNorm = Offset(nx, ny)
                            }
                        }
                        .testTag("optical_lens_stage"),
                ) {
                    val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val stageWDp = maxWidth
                    val stageHDp = maxHeight
                    val lensRadiusPx = with(density) { (lensDiameter * 0.5f).toPx() }

                    // Base photograph
                    MonogramMediaImage(
                        url = imageUrl,
                        contentDescription = "Optical lens base image by @$authorUsername",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )

                    val centerX = lensNorm.x * stageW
                    val centerY = lensNorm.y * stageH
                    val chromaShiftPx = chromaticDispersion * 10f

                    // Refracting Crown-Glass Droplet Lens
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (centerX - lensRadiusPx).roundToInt(),
                                    y = (centerY - lensRadiusPx).roundToInt(),
                                )
                            }
                            .size(lensDiameter)
                            .clip(CircleShape),
                    ) {
                        // Chromatic Blue Channel Shift (behind main)
                        if (chromaticDispersion > 0.05f) {
                            MonogramMediaImage(
                                url = imageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .requiredSize(stageWDp, stageHDp)
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(lensNorm.x, lensNorm.y)
                                        scaleX = magScale + 0.02f * chromaticDispersion
                                        scaleY = magScale + 0.02f * chromaticDispersion
                                        translationX = (0.5f - lensNorm.x) * stageW - chromaShiftPx
                                        translationY = (0.5f - lensNorm.y) * stageH
                                        alpha = 0.28f * chromaticDispersion
                                    },
                            )
                        }

                        // Primary Magnified Refracted Layer
                        MonogramMediaImage(
                            url = imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .requiredSize(stageWDp, stageHDp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(lensNorm.x, lensNorm.y)
                                    scaleX = magScale
                                    scaleY = magScale
                                    translationX = (0.5f - lensNorm.x) * stageW
                                    translationY = (0.5f - lensNorm.y) * stageH
                                },
                        )

                        // Chromatic Rose Channel Shift
                        if (chromaticDispersion > 0.05f) {
                            MonogramMediaImage(
                                url = imageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .requiredSize(stageWDp, stageHDp)
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(lensNorm.x, lensNorm.y)
                                        scaleX = magScale - 0.015f * chromaticDispersion
                                        scaleY = magScale - 0.015f * chromaticDispersion
                                        translationX = (0.5f - lensNorm.x) * stageW + chromaShiftPx
                                        translationY = (0.5f - lensNorm.y) * stageH
                                        alpha = 0.24f * chromaticDispersion
                                    },
                            )
                        }

                        // Optical Meniscus Bevel, Chromatic Rim & Specular Crescent
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = size.minDimension * 0.5f
                            val center = Offset(size.width * 0.5f, size.height * 0.5f)
                            val rimAlpha = 0.35f + chromaticDispersion * 0.48f

                            // Chromatic outer prism ring
                            drawCircle(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF38BDF8).copy(alpha = rimAlpha),
                                        PureWhite.copy(alpha = 0.92f),
                                        Color(0xFFF472B6).copy(alpha = rimAlpha),
                                        Color(0xFF818CF8).copy(alpha = rimAlpha * 0.85f),
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height),
                                ),
                                radius = r - 1.5.dp.toPx(),
                                center = center,
                                style = Stroke(width = 3.dp.toPx()),
                            )

                            // Soft top-left droplet dome specular arc
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        PureWhite.copy(alpha = 0.36f),
                                        PureWhite.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.32f, size.height * 0.26f),
                                    radius = r * 0.58f,
                                ),
                                radius = r,
                                center = center,
                            )

                            // Center optical reticle hairlines
                            drawLine(
                                color = PureWhite.copy(alpha = 0.45f),
                                start = Offset(center.x - 8.dp.toPx(), center.y),
                                end = Offset(center.x + 8.dp.toPx(), center.y),
                                strokeWidth = 1.dp.toPx(),
                            )
                            drawLine(
                                color = PureWhite.copy(alpha = 0.45f),
                                start = Offset(center.x, center.y - 8.dp.toPx()),
                                end = Offset(center.x, center.y + 8.dp.toPx()),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    }

                    // Live Optical Coordinate Readout
                    Surface(
                        color = Color(0xAA000000),
                        contentColor = PureWhite,
                        shape = RoundedCornerShape(999.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, PureWhite.copy(alpha = 0.20f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "${String.format("%.2f", magScale)}x  •  ${(lensNorm.x * 100).roundToInt()},${(lensNorm.y * 100).roundToInt()}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Optical Tuning Controls Glass Card
            ProfileGlassCard(
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.optical_lens_refraction_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = PureWhite,
                        )
                        Text(
                            text = "${String.format("%.2f", magScale)}x",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color(0xFF7DD3FC),
                        )
                    }
                    Slider(
                        value = refractionPower,
                        onValueChange = { refractionPower = it },
                        colors = SliderDefaults.colors(
                            thumbColor = PureWhite,
                            activeTrackColor = Color(0xFF38BDF8),
                            inactiveTrackColor = PureWhite.copy(alpha = 0.16f),
                        ),
                        modifier = Modifier.testTag("optical_lens_refraction_slider"),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.optical_lens_dispersion_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = PureWhite,
                        )
                        Text(
                            text = "${(chromaticDispersion * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color(0xFFF472B6),
                        )
                    }
                    Slider(
                        value = chromaticDispersion,
                        onValueChange = { chromaticDispersion = it },
                        colors = SliderDefaults.colors(
                            thumbColor = PureWhite,
                            activeTrackColor = Color(0xFFF472B6),
                            inactiveTrackColor = PureWhite.copy(alpha = 0.16f),
                        ),
                        modifier = Modifier.testTag("optical_lens_dispersion_slider"),
                    )
                }
            }
        }
    }
}
