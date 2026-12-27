package dev.aether.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
object AetherColors {
    // Pure AMOLED black canvas + 5 tonal charcoal elevation steps
    val Canvas = Color(0xFF000000)
    val SurfaceLowest = Color(0xFF0A0A0C)
    val SurfaceElevated = Color(0xFF131316)   // M3 surfaceContainerLow
    val SurfaceSecondary = Color(0xFF1B1B1F)  // M3 surfaceContainer
    val SurfaceTertiary = Color(0xFF28282E)   // M3 surfaceContainerHigh
    val SurfaceHighest = Color(0xFF34343B)    // M3 surfaceContainerHighest
    val FrostedChrome = Color(0xF0111114)
    val Scrim = Color(0xB3000000)

    val Hairline = Color(0x18F4F3EF)
    val Outline = Color(0x3AF4F3EF)
    val SeamDivider = Color(0xFF09090B)

    // Warm ivory / monochrome ink scale
    val LabelPrimary = Color(0xFFF4F3EF)
    val LabelSecondary = Color(0xFF989792)
    val LabelTertiary = Color(0xFF8A8A8F)

    // Primary Monochrome Expressive accent (Warm Ivory #E1E0DC + Obsidian ink)
    val Accent = Color(0xFFE1E0DC)
    val OnAccent = Color(0xFF0B0B0D)
    val SelectionTint = Color(0x22E1E0DC)

    // Minimal muted status tints (status dots, active guard, & delete/error)
    val Green = Color(0xFF7FD99B)
    val Orange = Color(0xFFE5B567)
    val Red = Color(0xFFE56B6F)
    val OnError = Color(0xFF1A0808)
    val SwitchOff = Color(0xFF28282E)

    // Floating chrome, overlays, badges & slider accents
    val FloatingChrome = Color(0xF5151519)
    val FloatingBorder = Color(0x20F4F3EF)
    val FabBorder = Color(0x33FFFFFF)
    val OverlayPill = Color(0xCC16161A)
    val OverlayPanel = Color(0xEB131316)
    val BadgeScrim = Color(0xA60B0B0D)
    val SliderDot = Color(0x4DF4F3EF)
    val SliderDotSubtle = Color(0x40F4F3EF)
    val HandleShadow = Color(0x55000000)
    val LightPreviewBackdrop = Color(0xFFE8E7E3)
    val LightPreviewBorder = Color(0x24000000)
    val DarkSwatchRim = Color(0x55FFFFFF)
}
