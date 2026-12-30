package dev.aether.feature.widgets.ui

import androidx.compose.ui.graphics.Color

internal object WidgetStylePalette {
    val CuratedAccents = listOf(
        ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
        ColorSwatch("Titanium", "#C8C8D0", Color(0xFFC8C8D0)),
        ColorSwatch("Orange", "#FF6A2B", Color(0xFFFF6A2B)),
        ColorSwatch("Emerald", "#30D158", Color(0xFF30D158)),
        ColorSwatch("Gold", "#D4AF37", Color(0xFFD4AF37)),
        ColorSwatch("Ice", "#5AC8FA", Color(0xFF5AC8FA))
    )

    val CuratedSurfaceTints = listOf(
        ColorSwatch("Default", null, null),
        ColorSwatch("Charcoal", "#141416", Color(0xFF141416)),
        ColorSwatch("Espresso", "#1E1916", Color(0xFF1E1916)),
        ColorSwatch("Slate", "#161B22", Color(0xFF161B22)),
        ColorSwatch("Olive", "#181E18", Color(0xFF181E18)),
        ColorSwatch("Midnight", "#121624", Color(0xFF121624))
    )

    val CuratedTextColors = listOf(
        ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
        ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
        ColorSwatch("Silver", "#C7C7CC", Color(0xFFC7C7CC)),
        ColorSwatch("Muted", "#8E8E93", Color(0xFF8E8E93)),
        ColorSwatch("Obsidian", "#111113", Color(0xFF111113))
    )

    val CuratedBorderColors = listOf(
        ColorSwatch("Off", null, null),
        ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
        ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
        ColorSwatch("Steel", "#7C7D85", Color(0xFF7C7D85)),
        ColorSwatch("Graphite", "#3A3A40", Color(0xFF3A3A40)),
        ColorSwatch("Amber", "#E5B567", Color(0xFFE5B567))
    )

    val GradientStartHexes = listOf(
        ColorSwatch("Charcoal", "#141416", Color(0xFF141416)),
        ColorSwatch("Black", "#000000", Color(0xFF000000)),
        ColorSwatch("Slate", "#161B22", Color(0xFF161B22)),
        ColorSwatch("Espresso", "#1E1916", Color(0xFF1E1916)),
        ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC))
    )

    val GradientEndHexes = listOf(
        ColorSwatch("Obsidian", "#0A0A0D", Color(0xFF0A0A0D)),
        ColorSwatch("Graphite", "#2A2A32", Color(0xFF2A2A32)),
        ColorSwatch("Midnight", "#121A2C", Color(0xFF121A2C)),
        ColorSwatch("Warm", "#2C221E", Color(0xFF2C221E)),
        ColorSwatch("Steel", "#4A4B54", Color(0xFF4A4B54))
    )

    val HsvHueSpectrum = listOf(
        Color(0xFFFF0000),
        Color(0xFFFFFF00),
        Color(0xFF00FF00),
        Color(0xFF00FFFF),
        Color(0xFF0000FF),
        Color(0xFFFF00FF),
        Color(0xFFFF0000)
    )
}
