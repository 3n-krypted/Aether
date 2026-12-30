package dev.aether.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val AetherMaterialMonoDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE4E3DF),
    onPrimary = Color(0xFF161618),
    primaryContainer = Color(0xFF323237),
    onPrimaryContainer = Color(0xFFF4F3EF),
    secondary = Color(0xFFC6C5C0),
    onSecondary = Color(0xFF1B1B1E),
    secondaryContainer = Color(0xFF2D2D33),
    onSecondaryContainer = Color(0xFFEAE9E5),
    tertiary = Color(0xFFD5D4CF),
    onTertiary = Color(0xFF1B1B1E),
    tertiaryContainer = Color(0xFF303036),
    onTertiaryContainer = Color(0xFFF0EFEA),
    background = Color(0xFF111114),
    onBackground = Color(0xFFF4F3EF),
    surface = Color(0xFF111114),
    onSurface = Color(0xFFF4F3EF),
    surfaceVariant = Color(0xFF1E1E23),
    onSurfaceVariant = Color(0xFFA5A4A0),
    surfaceContainerLowest = Color(0xFF0B0B0E),
    surfaceContainerLow = Color(0xFF18181C),
    surfaceContainer = Color(0xFF1E1E23),
    surfaceContainerHigh = Color(0xFF28282E),
    surfaceContainerHighest = Color(0xFF33333A),
    inverseSurface = Color(0xFFEAE9E5),
    inverseOnSurface = Color(0xFF1C1C1F),
    inversePrimary = Color(0xFF2B2B30),
    outline = Color(0xFF5A5A60),
    outlineVariant = Color(0xFF2E2E35),
    error = Color(0xFFF28B82),
    onError = Color(0xFF410E0B),
    errorContainer = Color(0xFF601410),
    onErrorContainer = Color(0xFFFFDAD6)
)

val AetherMaterialMonoLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1B1B1F),
    onPrimary = Color(0xFFFAF9F6),
    primaryContainer = Color(0xFFDFDED9),
    onPrimaryContainer = Color(0xFF161619),
    secondary = Color(0xFF494845),
    onSecondary = Color(0xFFFAF9F6),
    secondaryContainer = Color(0xFFE3E2DD),
    onSecondaryContainer = Color(0xFF1C1B19),
    tertiary = Color(0xFF3A3A3D),
    onTertiary = Color(0xFFFAF9F6),
    tertiaryContainer = Color(0xFFE6E5E0),
    onTertiaryContainer = Color(0xFF1B1B1E),
    background = Color(0xFFFAF9F6),
    onBackground = Color(0xFF18181B),
    surface = Color(0xFFFAF9F6),
    onSurface = Color(0xFF18181B),
    surfaceVariant = Color(0xFFECEBE6),
    onSurfaceVariant = Color(0xFF52514E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F2EE),
    surfaceContainer = Color(0xFFECEBE6),
    surfaceContainerHigh = Color(0xFFE4E3DE),
    surfaceContainerHighest = Color(0xFFDCDBD6),
    inverseSurface = Color(0xFF222226),
    inverseOnSurface = Color(0xFFF4F3EF),
    inversePrimary = Color(0xFFE4E3DF),
    outline = Color(0xFF767570),
    outlineVariant = Color(0xFFD2D1CC),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

@Immutable
data class AetherColorPalette(
    val IsDark: Boolean,
    val Canvas: Color,
    val SurfaceLowest: Color,
    val SurfaceElevated: Color,
    val SurfaceSecondary: Color,
    val SurfaceTertiary: Color,
    val SurfaceHighest: Color,
    val FrostedChrome: Color,
    val Scrim: Color,
    val Hairline: Color,
    val Outline: Color,
    val SeamDivider: Color,
    val LabelPrimary: Color,
    val LabelSecondary: Color,
    val LabelTertiary: Color,
    val Accent: Color,
    val OnAccent: Color,
    val SelectionTint: Color,
    val PrimaryContainer: Color,
    val OnPrimaryContainer: Color,
    val SecondaryContainer: Color,
    val OnSecondaryContainer: Color,
    val ErrorContainer: Color,
    val OnErrorContainer: Color,
    val InverseSurface: Color,
    val InverseOnSurface: Color,
    val Green: Color,
    val Orange: Color,
    val Red: Color,
    val BannerSuccessIcon: Color,
    val BannerErrorIcon: Color,
    val OnError: Color,
    val SwitchOff: Color,
    val FloatingChrome: Color,
    val FloatingBorder: Color,
    val FabBorder: Color,
    val OverlayPill: Color,
    val OverlayPanel: Color,
    val BadgeScrim: Color,
    val SliderDot: Color,
    val SliderDotSubtle: Color,
    val HandleShadow: Color,
    val LightPreviewBackdrop: Color,
    val LightWidgetStageBackdrop: Color,
    val DarkPreviewBackdrop: Color,
    val LightPreviewBorder: Color,
    val DarkSwatchRim: Color,
    val CanvasContrastLight: Color,
    val CanvasContrastDark: Color
)

fun aetherPaletteFrom(scheme: ColorScheme, isDark: Boolean): AetherColorPalette {
    return AetherColorPalette(
        IsDark = isDark,
        Canvas = scheme.surface,
        SurfaceLowest = scheme.surfaceContainerLowest,
        SurfaceElevated = scheme.surfaceContainerLow,
        SurfaceSecondary = scheme.surfaceContainer,
        SurfaceTertiary = scheme.surfaceContainerHigh,
        SurfaceHighest = scheme.surfaceContainerHighest,
        FrostedChrome = scheme.surfaceContainer.copy(alpha = 0.96f),
        Scrim = Color.Black.copy(alpha = if (isDark) 0.56f else 0.36f),
        Hairline = scheme.outlineVariant,
        Outline = scheme.outline,
        SeamDivider = scheme.outlineVariant.copy(alpha = 0.55f),
        LabelPrimary = scheme.onSurface,
        LabelSecondary = scheme.onSurfaceVariant,
        LabelTertiary = scheme.onSurfaceVariant.copy(alpha = if (isDark) 0.78f else 0.90f),
        Accent = scheme.primary,
        OnAccent = scheme.onPrimary,
        SelectionTint = scheme.primaryContainer.copy(alpha = if (isDark) 0.34f else 0.42f),
        PrimaryContainer = scheme.primaryContainer,
        OnPrimaryContainer = scheme.onPrimaryContainer,
        SecondaryContainer = scheme.secondaryContainer,
        OnSecondaryContainer = scheme.onSecondaryContainer,
        ErrorContainer = scheme.errorContainer,
        OnErrorContainer = scheme.onErrorContainer,
        InverseSurface = scheme.inverseSurface,
        InverseOnSurface = scheme.inverseOnSurface,
        Green = if (isDark) Color(0xFF7FD99B) else Color(0xFF1B7A43),
        Orange = if (isDark) Color(0xFFE5B567) else Color(0xFF9A5B00),
        Red = scheme.error,
        // Contrasting tints for inverseSurface banners (light surface in dark mode, dark surface in light mode).
        BannerSuccessIcon = if (isDark) Color(0xFF1B7A43) else Color(0xFF7FD99B),
        BannerErrorIcon = if (isDark) Color(0xFFB3261E) else Color(0xFFF28B82),
        OnError = scheme.onError,
        SwitchOff = scheme.surfaceContainerHighest,
        FloatingChrome = scheme.surfaceContainerHigh.copy(alpha = 0.96f),
        FloatingBorder = scheme.outlineVariant,
        FabBorder = scheme.outlineVariant.copy(alpha = 0.35f),
        OverlayPill = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
        OverlayPanel = scheme.surfaceContainerHigh.copy(alpha = 0.96f),
        BadgeScrim = Color(0xB30B0B0D),
        SliderDot = scheme.onSurfaceVariant.copy(alpha = 0.45f),
        SliderDotSubtle = scheme.onSurfaceVariant.copy(alpha = 0.32f),
        HandleShadow = Color.Black.copy(alpha = if (isDark) 0.45f else 0.18f),
        LightPreviewBackdrop = Color(0xFFE8E7E3),
        LightWidgetStageBackdrop = Color(0xFFECECF0),
        DarkPreviewBackdrop = Color(0xFF1C1C22),
        LightPreviewBorder = Color(0x24000000),
        DarkSwatchRim = if (isDark) Color(0x55FFFFFF) else Color(0x33000000),
        CanvasContrastLight = Color(0xFFF4F3EF),
        CanvasContrastDark = Color(0xFF1B1B1F)
    )
}

val LocalAetherPalette = staticCompositionLocalOf {
    aetherPaletteFrom(AetherMaterialMonoDarkScheme, isDark = true)
}

object AetherColors {
    val IsDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.IsDark
    val Canvas: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Canvas
    val SurfaceLowest: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SurfaceLowest
    val SurfaceElevated: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SurfaceElevated
    val SurfaceSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SurfaceSecondary
    val SurfaceTertiary: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SurfaceTertiary
    val SurfaceHighest: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SurfaceHighest
    val FrostedChrome: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.FrostedChrome
    val Scrim: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Scrim
    val Hairline: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Hairline
    val Outline: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Outline
    val SeamDivider: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SeamDivider
    val LabelPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LabelPrimary
    val LabelSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LabelSecondary
    val LabelTertiary: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LabelTertiary
    val Accent: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Accent
    val OnAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OnAccent
    val SelectionTint: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SelectionTint
    val PrimaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.PrimaryContainer
    val OnPrimaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OnPrimaryContainer
    val SecondaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SecondaryContainer
    val OnSecondaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OnSecondaryContainer
    val ErrorContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.ErrorContainer
    val OnErrorContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OnErrorContainer
    val InverseSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.InverseSurface
    val InverseOnSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.InverseOnSurface
    val Green: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Green
    val Orange: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Orange
    val Red: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.Red
    val BannerSuccessIcon: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.BannerSuccessIcon
    val BannerErrorIcon: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.BannerErrorIcon
    val OnError: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OnError
    val SwitchOff: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SwitchOff
    val FloatingChrome: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.FloatingChrome
    val FloatingBorder: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.FloatingBorder
    val FabBorder: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.FabBorder
    val OverlayPill: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OverlayPill
    val OverlayPanel: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.OverlayPanel
    val BadgeScrim: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.BadgeScrim
    val SliderDot: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SliderDot
    val SliderDotSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.SliderDotSubtle
    val HandleShadow: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.HandleShadow
    val LightPreviewBackdrop: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LightPreviewBackdrop
    val LightWidgetStageBackdrop: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LightWidgetStageBackdrop
    val DarkPreviewBackdrop: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.DarkPreviewBackdrop
    val LightPreviewBorder: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.LightPreviewBorder
    val DarkSwatchRim: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.DarkSwatchRim
    val CanvasContrastLight: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.CanvasContrastLight
    val CanvasContrastDark: Color
        @Composable @ReadOnlyComposable get() = LocalAetherPalette.current.CanvasContrastDark
}
