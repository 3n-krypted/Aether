package dev.aether.feature.widgets.ui

internal data class SvgIconPreset(
    val id: String,
    val label: String,
    val pathData: String
)

internal object SvgIconPresets {
    val all: List<SvgIconPreset> = listOf(
        SvgIconPreset(
            id = "clock",
            label = "Clock",
            pathData = "M12 2 C6.48 2 2 6.48 2 12 S6.48 22 12 22 S22 17.52 22 12 S17.52 2 12 2 Z " +
                "M12 20 C7.58 20 4 16.42 4 12 S7.58 4 12 4 S20 7.58 20 12 S16.42 20 12 20 Z " +
                "M12.5 7 H11 V13 L16.25 16.15 L17 14.92 L12.5 12.25 V7 Z"
        ),
        SvgIconPreset(
            id = "battery",
            label = "Battery",
            pathData = "M15.67 4 H14 V2 H10 V4 H8.33 C7.6 4 7 4.6 7 5.33 V20.67 " +
                "C7 21.4 7.6 22 8.33 22 H15.67 C16.4 22 17 21.4 17 20.67 V5.33 " +
                "C17 4.6 16.4 4 15.67 4 Z"
        ),
        SvgIconPreset(
            id = "bolt",
            label = "Bolt",
            pathData = "M13.5 2 L4.5 13.5 H11.2 L10.5 22 L19.5 10.5 H12.8 L13.5 2 Z"
        ),
        SvgIconPreset(
            id = "music",
            label = "Music",
            pathData = "M12 3 V13.55 C11.41 13.21 10.73 13 10 13 C7.79 13 6 14.79 6 17 " +
                "S7.79 21 10 21 S14 19.21 14 17 V7 H18 V3 H12 Z"
        ),
        SvgIconPreset(
            id = "play",
            label = "Play",
            pathData = "M8 5.14 V18.86 C8 19.65 8.87 20.13 9.54 19.7 L20.15 12.84 " +
                "C20.76 12.44 20.76 11.56 20.15 11.16 L9.54 4.3 C8.87 3.87 8 4.35 8 5.14 Z"
        ),
        SvgIconPreset(
            id = "pause",
            label = "Pause",
            pathData = "M7 5 H9 C9.55 5 10 5.45 10 6 V18 C10 18.55 9.55 19 9 19 H7 " +
                "C6.45 19 6 18.55 6 18 V6 C6 5.45 6.45 5 7 5 Z " +
                "M15 5 H17 C17.55 5 18 5.45 18 6 V18 C18 18.55 17.55 19 17 19 H15 " +
                "C14.45 19 14 18.55 14 18 V6 C14 5.45 14.45 5 15 5 Z"
        ),
        SvgIconPreset(
            id = "next",
            label = "Next",
            pathData = "M6 18 L14.5 12 L6 6 V18 Z M16 6 V18 H18 V6 H16 Z"
        ),
        SvgIconPreset(
            id = "prev",
            label = "Prev",
            pathData = "M6 6 H8 V18 H6 V6 Z M9.5 12 L18 18 V6 L9.5 12 Z"
        ),
        SvgIconPreset(
            id = "heart",
            label = "Heart",
            pathData = "M12 21.35 L10.55 20.03 C5.4 15.36 2 12.28 2 8.5 C2 5.42 4.42 3 7.5 3 " +
                "C9.24 3 10.91 3.81 12 5.09 C13.09 3.81 14.76 3 16.5 3 C19.58 3 22 5.42 22 8.5 " +
                "C22 12.28 18.6 15.36 13.45 20.04 L12 21.35 Z"
        ),
        SvgIconPreset(
            id = "star",
            label = "Star",
            pathData = "M12 17.27 L18.18 21 L16.54 13.97 L22 9.24 L14.81 8.63 L12 2 " +
                "L9.19 8.63 L2 9.24 L7.46 13.97 L5.82 21 L12 17.27 Z"
        ),
        SvgIconPreset(
            id = "sparkle",
            label = "Sparkle",
            pathData = "M12 2 C12.4 7.6 16.4 11.6 22 12 C16.4 12.4 12.4 16.4 12 22 " +
                "C11.6 16.4 7.6 12.4 2 12 C7.6 11.6 11.6 7.6 12 2 Z"
        ),
        SvgIconPreset(
            id = "bell",
            label = "Bell",
            pathData = "M12 22 C13.1 22 14 21.1 14 20 H10 C10 21.1 10.9 22 12 22 Z " +
                "M18 16 V11 C18 7.93 16.37 5.36 13.5 4.68 V4 C13.5 3.17 12.83 2.5 12 2.5 " +
                "S10.5 3.17 10.5 4 V4.68 C7.64 5.36 6 7.92 6 11 V16 L4 18 V19 H20 V18 L18 16 Z"
        ),
        SvgIconPreset(
            id = "calendar",
            label = "Calendar",
            pathData = "M19 3 H18 V1 H16 V3 H8 V1 H6 V3 H5 C3.89 3 3 3.9 3 5 V19 " +
                "C3 20.1 3.89 21 5 21 H19 C20.1 21 21 20.1 21 19 V5 C21 3.9 20.1 3 19 3 Z " +
                "M5 8 V19 H19 V8 H5 Z"
        ),
        SvgIconPreset(
            id = "sun",
            label = "Sun",
            pathData = "M12 7 C9.24 7 7 9.24 7 12 S9.24 17 12 17 S17 14.76 17 12 " +
                "S14.76 7 12 7 Z " +
                "M11 1 H13 V4 H11 V1 Z " +
                "M11 20 H13 V23 H11 V20 Z " +
                "M1 11 H4 V13 H1 V11 Z " +
                "M20 11 H23 V13 H20 V11 Z " +
                "M3.51 4.93 L4.93 3.51 L7.05 5.64 L5.64 7.05 L3.51 4.93 Z " +
                "M16.95 5.64 L19.07 3.51 L20.49 4.93 L18.36 7.05 L16.95 5.64 Z " +
                "M16.95 18.36 L18.36 16.95 L20.49 19.07 L19.07 20.49 L16.95 18.36 Z " +
                "M3.51 19.07 L5.64 16.95 L7.05 18.36 L4.93 20.49 L3.51 19.07 Z"
        ),
        SvgIconPreset(
            id = "moon",
            label = "Moon",
            pathData = "M12 3 A9 9 0 1 0 21 12 A7 7 0 0 1 12 3 Z"
        ),
        SvgIconPreset(
            id = "wifi",
            label = "Wi-Fi",
            pathData = "M12 16.4 C11.01 16.4 10.2 17.21 10.2 18.2 S11.01 20 12 20 " +
                "S13.8 19.19 13.8 18.2 S12.99 16.4 12 16.4 Z " +
                "M7.62 14.62 A6.2 6.2 0 0 1 16.38 14.62 L14.97 16.03 " +
                "A4.2 4.2 0 0 0 9.03 16.03 Z " +
                "M4.65 11.65 A10.4 10.4 0 0 1 19.35 11.65 L17.94 13.06 " +
                "A8.4 8.4 0 0 0 6.06 13.06 Z " +
                "M1.68 8.68 A14.6 14.6 0 0 1 22.32 8.68 L20.91 10.09 " +
                "A12.6 12.6 0 0 0 3.09 10.09 Z"
        )
    )
}
