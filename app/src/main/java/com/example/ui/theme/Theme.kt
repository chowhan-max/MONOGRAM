package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class MonogramExtendedColors(
    val isDarkTheme: Boolean,
    val likeCrimson: Color,
    val closeFriendsGreen: Color,
    val warningAmber: Color,
    val strengthTeal: Color,
    val hairline: Color,
    val scrimOverlay: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val glassSurfaceLow: Color,
    val glassSurfaceCard: Color,
    val glassSurfaceElevated: Color,
    val glassSurfaceFloating: Color,
    val glassSpecularTop: Color,
    val glassSpecularMid: Color,
    val glassSpecularBottom: Color,
    val glassInnerGlow: Color,
    val glassShadow: Color,
    val liquidFrostTint: Color,
    val liquidCausticWarm: Color,
    val liquidCausticCool: Color,
    val liquidIconSurface: Color,
    val liquidIconGloss: Color,
)

val LocalMonogramColors = staticCompositionLocalOf {
    MonogramExtendedColors(
        isDarkTheme = true,
        likeCrimson = CrimsonAccent,
        closeFriendsGreen = CloseFriendsEmerald,
        warningAmber = WarningAmber,
        strengthTeal = StrengthTeal,
        hairline = HairlineDark,
        scrimOverlay = Color(0xB3000000),
        badgeBg = Color(0xCC000000),
        badgeFg = PureWhite,
        glassSurfaceLow = GlassSurfaceLowDark,
        glassSurfaceCard = GlassSurfaceCardDark,
        glassSurfaceElevated = GlassSurfaceElevatedDark,
        glassSurfaceFloating = GlassSurfaceFloatingDark,
        glassSpecularTop = GlassSpecularTopDark,
        glassSpecularMid = GlassSpecularMidDark,
        glassSpecularBottom = GlassSpecularBottomDark,
        glassInnerGlow = GlassInnerGlowDark,
        glassShadow = GlassShadowDark,
        liquidFrostTint = LiquidGlassFrostTintDark,
        liquidCausticWarm = LiquidGlassCausticWarmDark,
        liquidCausticCool = LiquidGlassCausticCoolDark,
        liquidIconSurface = LiquidGlassIconSurfaceDark,
        liquidIconGloss = LiquidGlassIconGlossDark,
    )
}

private val MonogramDarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = ObsidianCanvas,
    primaryContainer = SlateSurfaceHigh,
    onPrimaryContainer = ChalkInk,
    secondary = ChalkInk,
    onSecondary = ObsidianCanvas,
    secondaryContainer = SlateSurfaceElevated,
    onSecondaryContainer = ChalkInk,
    tertiary = CrimsonAccent,
    onTertiary = PureWhite,
    background = ObsidianCanvas,
    onBackground = ChalkInk,
    surface = ObsidianCanvas,
    onSurface = ChalkInk,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = PewterInk,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = Color(0xFF26262E),
    outline = Color(0xFF3A3A44),
    outlineVariant = HairlineDark,
    error = CrimsonAccent,
    onError = PureWhite,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFFFB3C0),
)

private val MonogramLightColorScheme = lightColorScheme(
    primary = CarbonInk,
    onPrimary = PureWhite,
    primaryContainer = GallerySurfaceHigh,
    onPrimaryContainer = CarbonInk,
    secondary = CarbonInk,
    onSecondary = PureWhite,
    secondaryContainer = GallerySurfaceElevated,
    onSecondaryContainer = CarbonInk,
    tertiary = CrimsonAccentDark,
    onTertiary = PureWhite,
    background = AlabasterCanvas,
    onBackground = CarbonInk,
    surface = GallerySurface,
    onSurface = CarbonInk,
    surfaceVariant = GallerySurfaceElevated,
    onSurfaceVariant = GraphiteInk,
    surfaceContainerLowest = GallerySurface,
    surfaceContainerLow = AlabasterCanvas,
    surfaceContainer = GallerySurfaceElevated,
    surfaceContainerHigh = GallerySurfaceHigh,
    surfaceContainerHighest = Color(0xFFDFDFE7),
    outline = Color(0xFFB8B8C4),
    outlineVariant = HairlineLight,
    error = CrimsonAccentDark,
    onError = PureWhite,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = Color(0xFF7A0C22),
)

val MonogramShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun MonogramTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MonogramDarkColorScheme else MonogramLightColorScheme
    val extendedColors = MonogramExtendedColors(
        isDarkTheme = darkTheme,
        likeCrimson = if (darkTheme) CrimsonAccent else CrimsonAccentDark,
        closeFriendsGreen = if (darkTheme) CloseFriendsEmerald else CloseFriendsEmeraldDark,
        warningAmber = if (darkTheme) WarningAmber else WarningAmberDark,
        strengthTeal = if (darkTheme) StrengthTeal else StrengthTealDark,
        hairline = if (darkTheme) HairlineDark else HairlineLight,
        scrimOverlay = Color(0xB3000000),
        badgeBg = Color(0xCC000000),
        badgeFg = PureWhite,
        glassSurfaceLow = if (darkTheme) GlassSurfaceLowDark else GlassSurfaceLowLight,
        glassSurfaceCard = if (darkTheme) GlassSurfaceCardDark else GlassSurfaceCardLight,
        glassSurfaceElevated = if (darkTheme) GlassSurfaceElevatedDark else GlassSurfaceElevatedLight,
        glassSurfaceFloating = if (darkTheme) GlassSurfaceFloatingDark else GlassSurfaceFloatingLight,
        glassSpecularTop = if (darkTheme) GlassSpecularTopDark else GlassSpecularTopLight,
        glassSpecularMid = if (darkTheme) GlassSpecularMidDark else GlassSpecularMidLight,
        glassSpecularBottom = if (darkTheme) GlassSpecularBottomDark else GlassSpecularBottomLight,
        glassInnerGlow = if (darkTheme) GlassInnerGlowDark else GlassInnerGlowLight,
        glassShadow = if (darkTheme) GlassShadowDark else GlassShadowLight,
        liquidFrostTint = if (darkTheme) LiquidGlassFrostTintDark else LiquidGlassFrostTintLight,
        liquidCausticWarm = if (darkTheme) LiquidGlassCausticWarmDark else LiquidGlassCausticWarmLight,
        liquidCausticCool = if (darkTheme) LiquidGlassCausticCoolDark else LiquidGlassCausticCoolLight,
        liquidIconSurface = if (darkTheme) LiquidGlassIconSurfaceDark else LiquidGlassIconSurfaceLight,
        liquidIconGloss = if (darkTheme) LiquidGlassIconGlossDark else LiquidGlassIconGlossLight,
    )

    CompositionLocalProvider(
        LocalMonogramColors provides extendedColors,
        LocalContentColor provides colorScheme.onBackground,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = MonogramShapes,
            content = content,
        )
    }
}
