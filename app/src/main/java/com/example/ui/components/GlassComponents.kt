package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Crystal-Clear 3D Liquid Glass Card (matches `.lg-card` in online_viewer_net (2).html).
 * Zero frosting, zero opaque boxes; luminous 3D bevel rim and subtle specular arc.
 */
@Composable
fun MonogramGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    elevated: Boolean = false,
    @Suppress("UNUSED_PARAMETER") shadowElevation: Dp = 14.dp,
    accentTint: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cornerDp = when (shape) {
        CircleShape -> 999.dp
        else -> 26.dp
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.982f else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glass_card_scale",
    )

    val interactiveMod = if (onClick != null) {
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.20f)),
                onClick = onClick,
            )
    } else {
        modifier
    }

    LiquidGlass3DSlab(
        shape = shape,
        cornerRadiusDp = cornerDp,
        elevated = elevated,
        accentTint = accentTint,
        modifier = interactiveMod,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

/**
 * 3D Clear Liquid Glass Pill (matches `.lg-pill` and `.lg-pill.active-bright` in online_viewer_net (2).html).
 *
 * When [selected] or [activeBright] is true:
 * - Dark mode renders high-contrast crystal white (`#FFFFFF -> #EEF0F8`) with carbon ink `#09080F` content.
 * - Light mode renders deep obsidian crystal (`#1C1A28 -> #0A0912`) with pure white content.
 */
@Composable
fun MonogramGlassPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    activeBright: Boolean = selected,
    elevated: Boolean = false,
    accentTint: Color = Color.Transparent,
    accentColor: Color = accentTint,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && enabled) 0.955f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glass_pill_scale",
    )

    val resolvedTint = when {
        accentTint.alpha > 0.005f -> accentTint
        accentColor.alpha > 0.005f -> accentColor.copy(alpha = accentColor.alpha.coerceAtMost(0.24f))
        else -> Color.Transparent
    }

    val contentColor = when {
        activeBright && !isLight -> Color(0xFF09080F)
        activeBright && isLight -> Color(0xFFFFFFFF)
        else -> MaterialTheme.colorScheme.onSurface
    }

    val pillShape = RoundedCornerShape(999.dp)
    val interactiveMod = modifier
        .alpha(if (enabled) 1f else 0.45f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (onClick != null) {
                Modifier
                    .clip(pillShape)
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = ripple(
                            color = if (activeBright && !isLight) {
                                Color.Black.copy(alpha = 0.14f)
                            } else {
                                Color.White.copy(alpha = 0.24f)
                            },
                        ),
                        onClick = onClick,
                    )
            } else {
                Modifier
            },
        )

    LiquidGlass3DSlab(
        shape = pillShape,
        cornerRadiusDp = 999.dp,
        elevated = elevated || activeBright,
        activeBright = activeBright,
        accentTint = resolvedTint,
        modifier = interactiveMod,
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

/**
 * 3D Clear Liquid Glass Wide Button (matches `.lg-btn` `18.dp` in online_viewer_net (2).html).
 * Used for primary studio controls, Gallery / Camera pickers, and Publish CTAs.
 */
@Composable
fun MonogramGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeBright: Boolean = false,
    accentTint: Color = Color.Transparent,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glass_btn_scale",
    )

    val contentColor = when {
        activeBright && !isLight -> Color(0xFF09080F)
        activeBright && isLight -> Color(0xFFFFFFFF)
        else -> MaterialTheme.colorScheme.onSurface
    }

    val shape = RoundedCornerShape(cornerRadius)
    LiquidGlass3DSlab(
        shape = shape,
        cornerRadiusDp = cornerRadius,
        elevated = !activeBright,
        activeBright = activeBright,
        accentTint = accentTint,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(
                    color = if (activeBright && !isLight) {
                        Color.Black.copy(alpha = 0.14f)
                    } else {
                        Color.White.copy(alpha = 0.24f)
                    },
                ),
                onClick = onClick,
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Circular 3D Clear Liquid Glass Icon Pill (matches `.lg-pill.w-[38px].h-[38px]` header buttons
 * in online_viewer_net (2).html). Ensures accessible 48dp touch target around a crisp 40dp glass circle.
 */
@Composable
fun MonogramGlassIconPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    elevated: Boolean = false,
    activeBright: Boolean = false,
    accentTint: Color = Color.Transparent,
    badgeCount: Int = 0,
    showDotBadge: Boolean = false,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        MonogramGlassPill(
            elevated = elevated,
            activeBright = activeBright,
            accentTint = accentTint,
            enabled = enabled,
            onClick = onClick,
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
                    .background(Color(0xFFFF384C)),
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
                    .padding(top = 5.dp, end = 5.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF384C)),
            )
        }
    }
}

/**
 * Clean non-frosted top header scrim matching `.lg-header` in `online_viewer_net (2).html`.
 * Smoothly blends into the scrolling backdrop with zero harsh bottom borders or opaque boxes.
 */
@Composable
fun MonogramGlassTopBar(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val scrimBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFFFFFFFF).copy(alpha = 0.90f),
                    0.68f to Color(0xFFFFFFFF).copy(alpha = 0.48f),
                    1.0f to Color.Transparent,
                ),
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF050507).copy(alpha = 0.85f),
                    0.68f to Color(0xFF050507).copy(alpha = 0.42f),
                    1.0f to Color.Transparent,
                ),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(scrimBrush)
            .statusBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 14.dp),
        ) {
            if (navigationIcon != null) {
                navigationIcon()
                Spacer(Modifier.width(6.dp))
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                title()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions,
            )
        }
    }
}

/**
 * Compact 3D Clear Liquid Glass Icon Badge (`online_viewer_net (2).html` circular/squircle glass badge).
 * Compatible with existing callers across Discover, Search, Create, AI Studio, Photo Editor, and Video Error Handler.
 */
@Composable
fun LiquidGlassIconBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    selected: Boolean = false,
    shape: Shape = CircleShape,
    tint: Color = Color.Unspecified,
    accentColor: Color = Color.Transparent,
    accentTint: Color = accentColor,
    onClick: (() -> Unit)? = null,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val effectiveAccent = when {
        accentTint.alpha > 0.01f -> accentTint
        accentColor.alpha > 0.01f -> accentColor
        else -> Color.Transparent
    }
    val resolvedTint = when {
        tint != Color.Unspecified -> tint
        selected && !isLight -> Color(0xFF09080F)
        selected && isLight -> Color(0xFFFFFFFF)
        effectiveAccent.alpha > 0.01f -> effectiveAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val cornerDp = if (shape == CircleShape) 999.dp else 14.dp
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glass_icon_badge_scale",
    )

    val clickMod = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(size)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.24f)),
                onClick = onClick,
            )
    } else {
        modifier.size(size)
    }

    LiquidGlass3DSlab(
        shape = shape,
        cornerRadiusDp = cornerDp,
        elevated = selected || effectiveAccent.alpha > 0.01f,
        activeBright = selected,
        accentTint = if (!selected && effectiveAccent.alpha > 0.01f) {
            effectiveAccent.copy(alpha = 0.20f)
        } else {
            Color.Transparent
        },
        modifier = clickMod,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size),
        ) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = resolvedTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * 3D Clear Liquid Glass Shimmer Card for active AI Studio generation and Photo Editor loading stages.
 * Renders a translucent glass surface with a subtle diagonal specular light sweep.
 */
@Composable
fun LiquidGlassShimmerCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    accentTint: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val infiniteTransition = rememberInfiniteTransition(label = "liquid_glass_shimmer")
    val sweep by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_sweep",
    )

    LiquidGlass3DSlab(
        shape = shape,
        cornerRadiusDp = 26.dp,
        elevated = true,
        accentTint = accentTint,
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .drawWithContent {
                    val w = size.width
                    val h = size.height
                    val startX = w * (sweep - 0.35f)
                    val endX = w * (sweep + 0.35f)
                    val highlightColor = if (isLight) {
                        Color.White.copy(alpha = 0.42f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    }
                    val prismTint = Color(0xFFB8D4FF).copy(alpha = if (isLight) 0.20f else 0.10f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                prismTint,
                                highlightColor,
                                prismTint,
                                Color.Transparent,
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(endX, h),
                        ),
                    )
                    drawContent()
                },
            content = content,
        )
    }
}

@androidx.compose.runtime.Immutable
data class GlassNavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String,
    val badgeCount: Int = 0,
)

/**
 * Adaptive 3D Clear Liquid Glass Navigation Rail for Expanded / Tablet screens.
 */
@Composable
fun FloatingGlassNavRail(
    tabs: List<GlassNavTabItem>,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 12.dp, top = 16.dp, bottom = 16.dp),
    ) {
        MonogramGlassCard(
            elevated = true,
            shape = RoundedCornerShape(30.dp),
            modifier = Modifier.width(76.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 8.dp),
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.route == currentRoute
                    MonogramGlassPill(
                        activeBright = isSelected,
                        onClick = { onSelectTab(tab.route) },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag(tab.testTag),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(21.dp),
                                )
                                Text(
                                    text = tab.label,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    maxLines = 1,
                                )
                            }
                            if (tab.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 6.dp)
                                        .size(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color(0xFFEF4444)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


