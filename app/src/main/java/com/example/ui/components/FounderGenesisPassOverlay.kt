package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.UserSession
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PureWhite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class FounderPassFinish {
    OBSIDIAN,
    PRISM_ICE,
    TITANIUM,
}

/**
 * Interactive 3D Tiltable Founder Glass Pass arrival screen shown immediately after claiming a handle.
 * Matches the Monogram Genesis -> Welcome to Monogram Founder Pass flow from the prototype.
 */
@Composable
fun FounderGenesisPassOverlay(
    session: UserSession,
    onContinue: () -> Unit,
    onEditHandle: (() -> Unit)? = null,
) {
    BackHandler(onBack = onContinue)

    val ambient = LocalLiquidGlassAmbient.current
    val fluidPhysicsManager = LocalFluidPhysicsManager.current
    val density = LocalDensity.current

    var selectedFinish by remember { mutableStateOf(FounderPassFinish.OBSIDIAN) }
    var dragTiltX by remember { mutableFloatStateOf(0f) }
    var dragTiltY by remember { mutableFloatStateOf(0f) }
    var slideProgress by remember { mutableFloatStateOf(0f) }
    val passSeed = remember(session.username, session.userId) {
        abs("${session.username}_${session.userId}".ifBlank { "monogram" }.hashCode())
    }
    val passNumber = remember(passSeed) {
        "#%05d".format((passSeed % 899) + 100)
    }
    val keySignature = remember(passSeed) {
        "KEY %04X • %04X".format(passSeed and 0xFFFF, (passSeed ushr 16) and 0xFFFF)
    }

    val targetRotY = (ambient.tiltX * 14f + dragTiltX * 18f).coerceIn(-22f, 22f)
    val targetRotX = (-ambient.tiltY * 12f - dragTiltY * 16f).coerceIn(-18f, 18f)

    val rotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "founderPassRotY",
    )
    val rotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "founderPassRotX",
    )
    val animatedSlide by animateFloatAsState(
        targetValue = slideProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "founderSlideThumb",
    )

    val cardBaseColor by animateColorAsState(
        targetValue = when (selectedFinish) {
            FounderPassFinish.OBSIDIAN -> Color(0xFF0A0A0E)
            FounderPassFinish.PRISM_ICE -> Color(0xFF0E1624)
            FounderPassFinish.TITANIUM -> Color(0xFF16181F)
        },
        label = "founderFinishBg",
    )

    val cardBorderBrush = remember(selectedFinish, rotX, rotY) {
        when (selectedFinish) {
            FounderPassFinish.OBSIDIAN -> Brush.linearGradient(
                colors = listOf(
                    PureWhite.copy(alpha = 0.45f),
                    PureWhite.copy(alpha = 0.12f),
                    PureWhite.copy(alpha = 0.28f),
                ),
            )
            FounderPassFinish.PRISM_ICE -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.72f),
                    Color(0xFFC084FC).copy(alpha = 0.65f),
                    Color(0xFFF472B6).copy(alpha = 0.58f),
                    PureWhite.copy(alpha = 0.55f),
                ),
            )
            FounderPassFinish.TITANIUM -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE2E8F0).copy(alpha = 0.58f),
                    Color(0xFF64748B).copy(alpha = 0.25f),
                    Color(0xFFCBD5E1).copy(alpha = 0.46f),
                ),
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas.copy(alpha = 0.96f))
            .safeDrawingPadding()
            .testTag("founder_genesis_pass_overlay"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            // Identity Forged pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PureWhite.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.20f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399)),
                    )
                    Text(
                        text = stringResource(R.string.founder_pass_forged_badge),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = PureWhite,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.founder_pass_welcome_prefix),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                color = PureWhite,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.founder_pass_subtitle),
                fontSize = 12.5.sp,
                color = PureWhite.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            // Interactive 3D Tiltable Founder Glass Pass Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        rotationX = rotX
                        rotationY = rotY
                        cameraDistance = 14f * density.density
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBaseColor)
                    .border(1.2.dp, cardBorderBrush, RoundedCornerShape(26.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                dragTiltX = 0f
                                dragTiltY = 0f
                            },
                            onDragCancel = {
                                dragTiltX = 0f
                                dragTiltY = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            dragTiltX = (dragTiltX + dragAmount.x / 220f).coerceIn(-1f, 1f)
                            dragTiltY = (dragTiltY + dragAmount.y / 220f).coerceIn(-1f, 1f)
                        }
                    }
                    .testTag("founder_3d_glass_pass"),
            ) {
                // Specular diagonal bevel sheen driven by tilt/rotation
                val sheenOffset = 0.5f + rotY / 44f
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                colors = when (selectedFinish) {
                                    FounderPassFinish.OBSIDIAN -> listOf(
                                        PureWhite.copy(alpha = 0.14f),
                                        Color.Transparent,
                                        PureWhite.copy(alpha = 0.06f),
                                    )
                                    FounderPassFinish.PRISM_ICE -> listOf(
                                        Color(0xFF38BDF8).copy(alpha = 0.24f),
                                        Color(0xFFC084FC).copy(alpha = 0.12f),
                                        Color(0xFFF472B6).copy(alpha = 0.18f),
                                    )
                                    FounderPassFinish.TITANIUM -> listOf(
                                        Color(0xFFE2E8F0).copy(alpha = 0.20f),
                                        Color.Transparent,
                                        Color(0xFF94A3B8).copy(alpha = 0.16f),
                                    )
                                },
                                start = Offset(0f, 0f),
                                end = Offset(900f * sheenOffset.coerceIn(0.2f, 1.5f), 600f),
                            ),
                        ),
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                ) {
                    // Top label + pass number + live spatial node indicator
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${stringResource(R.string.founder_pass_card_title)}  $passNumber",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = PureWhite.copy(alpha = 0.72f),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399)),
                            )
                            Text(
                                text = stringResource(R.string.founder_pass_node_live),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                color = Color(0xFF6EE7B7),
                            )
                        }
                    }

                    // Identity header row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MonogramAvatar(
                            username = session.username,
                            avatarUrl = session.avatarUrl,
                            size = 52.dp,
                            hasFounderRing = true,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = "@${session.username}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = "NODE #${session.userId.takeLast(6).uppercase()}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = PureWhite.copy(alpha = 0.56f),
                            )
                        }
                    }

                    // Handle Signature Waveform
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.founder_pass_sig_label),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp,
                                color = PureWhite.copy(alpha = 0.48f),
                            )
                            Text(
                                text = keySignature,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.6.sp,
                                color = PureWhite.copy(alpha = 0.62f),
                            )
                        }
                        HandleSignatureWaveform(
                            seedKey = session.username,
                            accentColor = when (selectedFinish) {
                                FounderPassFinish.OBSIDIAN -> PureWhite
                                FounderPassFinish.PRISM_ICE -> Color(0xFF7DD3FC)
                                FounderPassFinish.TITANIUM -> Color(0xFFCBD5E1)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3 Finish Selector Pills (Obsidian / Prism Ice / Titanium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val finishes = listOf(
                    FounderPassFinish.OBSIDIAN to R.string.founder_pass_finish_obsidian,
                    FounderPassFinish.PRISM_ICE to R.string.founder_pass_finish_ice,
                    FounderPassFinish.TITANIUM to R.string.founder_pass_finish_titanium,
                )
                finishes.forEach { (finish, labelRes) ->
                    val selected = selectedFinish == finish
                    ProfileGlassPill(
                        activeBright = selected,
                        onClick = { selectedFinish = finish },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("founder_finish_${finish.name.lowercase()}"),
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 3 Capability Tiles
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FounderCapabilityTile(
                    icon = Icons.Filled.LensBlur,
                    title = stringResource(R.string.founder_pass_cap_optical_title),
                    subtitle = stringResource(R.string.founder_pass_cap_optical_sub),
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.weight(1f),
                )
                FounderCapabilityTile(
                    icon = Icons.Filled.Sensors,
                    title = stringResource(R.string.founder_pass_cap_mesh_title),
                    subtitle = stringResource(R.string.founder_pass_cap_mesh_sub),
                    tint = Color(0xFF34D399),
                    modifier = Modifier.weight(1f),
                )
                FounderCapabilityTile(
                    icon = Icons.Filled.Lock,
                    title = stringResource(R.string.founder_pass_cap_ghost_title),
                    subtitle = stringResource(R.string.founder_pass_cap_ghost_sub),
                    tint = Color(0xFFC084FC),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(22.dp))

            // Interactive Liquid Slide-or-Tap to Enter Capsule
            BoxWithConstraints(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PureWhite.copy(alpha = 0.08f))
                    .border(1.dp, PureWhite.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                    .clickable {
                        fluidPhysicsManager?.triggerShockwave(
                            originX = 0.5f,
                            originY = 0.85f,
                            strength = 1.25f,
                            warmth = 0.35f,
                        )
                        onContinue()
                    }
                    .testTag("founder_enter_slider"),
            ) {
                val trackW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val thumbSizePx = with(density) { 48.dp.toPx() }
                val padPx = with(density) { 5.dp.toPx() }
                val maxTravelPx = (trackW - thumbSizePx - padPx * 2f).coerceAtLeast(1f)

                Text(
                    text = stringResource(R.string.founder_pass_slide_enter),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite.copy(alpha = (1f - animatedSlide * 0.7f).coerceIn(0.2f, 1f)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (padPx + animatedSlide * maxTravelPx).roundToInt(),
                                y = 0,
                            )
                        }
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(PureWhite)
                        .pointerInput(maxTravelPx) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (slideProgress >= 0.65f) {
                                        fluidPhysicsManager?.triggerShockwave(
                                            originX = 0.5f,
                                            originY = 0.85f,
                                            strength = 1.25f,
                                            warmth = 0.35f,
                                        )
                                        onContinue()
                                    } else {
                                        slideProgress = 0f
                                    }
                                },
                                onDragCancel = { slideProgress = 0f },
                            ) { change, dragAmount ->
                                change.consume()
                                slideProgress = (slideProgress + dragAmount / maxTravelPx).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.founder_pass_slide_enter),
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (onEditHandle != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.founder_pass_edit_handle),
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onEditHandle)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("founder_edit_handle_button"),
                )
            }
        }
    }
}

@Composable
private fun FounderCapabilityTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PureWhite.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.14f)),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = PureWhite.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HandleSignatureWaveform(
    seedKey: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val barCount = 32
        val gap = size.width / barCount.toFloat()
        val barWidth = (gap * 0.48f).coerceAtLeast(2f)
        val seed = abs(seedKey.ifBlank { "monogram" }.hashCode())
        for (i in 0 until barCount) {
            val charCode = seedKey.getOrNull(i % seedKey.length.coerceAtLeast(1))?.code ?: 77
            val wave = 0.28f + 0.72f * abs(sin(((seed % 97) + i * 0.62 + charCode * 0.13) * PI / 4.2).toFloat())
            val barH = (size.height * wave).coerceAtLeast(4f)
            val top = (size.height - barH) * 0.5f
            drawRoundRect(
                color = accentColor.copy(alpha = 0.35f + 0.55f * wave),
                topLeft = Offset(i * gap, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
            )
        }
    }
}
