package dev.aether.core.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object AetherTypography {
    val LargeTitle = TextStyle(
        color = AetherColors.LabelPrimary,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-1.1).sp
    )
    val NavTitle = TextStyle(
        color = AetherColors.LabelPrimary,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    )
    val SectionTitle = TextStyle(
        color = AetherColors.LabelSecondary,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.85.sp
    )
    val Body = TextStyle(
        color = AetherColors.LabelPrimary,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.15).sp
    )
    val BodyMedium = Body.copy(fontWeight = FontWeight.SemiBold)
    val Caption = TextStyle(
        color = AetherColors.LabelSecondary,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium
    )
    val TabLabel = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    )
    val Mono = TextStyle(
        color = AetherColors.LabelPrimary,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum"
    )
}

private val AetherDarkColorScheme = darkColorScheme(
    primary = AetherColors.Accent,
    onPrimary = AetherColors.OnAccent,
    primaryContainer = AetherColors.SurfaceTertiary,
    onPrimaryContainer = AetherColors.LabelPrimary,
    secondary = Color(0xFFB8B7B2),
    onSecondary = AetherColors.OnAccent,
    secondaryContainer = AetherColors.SurfaceSecondary,
    onSecondaryContainer = AetherColors.LabelPrimary,
    tertiary = Color(0xFFD0CFCB),
    onTertiary = AetherColors.OnAccent,
    background = AetherColors.Canvas,
    onBackground = AetherColors.LabelPrimary,
    surface = AetherColors.Canvas,
    onSurface = AetherColors.LabelPrimary,
    surfaceVariant = AetherColors.SurfaceSecondary,
    onSurfaceVariant = AetherColors.LabelSecondary,
    surfaceContainerLowest = AetherColors.SurfaceLowest,
    surfaceContainerLow = AetherColors.SurfaceElevated,
    surfaceContainer = AetherColors.SurfaceSecondary,
    surfaceContainerHigh = AetherColors.SurfaceTertiary,
    surfaceContainerHighest = AetherColors.SurfaceHighest,
    outline = AetherColors.Outline,
    outlineVariant = AetherColors.Hairline,
    error = AetherColors.Red,
    onError = AetherColors.OnError
)

private val AetherM3Typography = Typography(
    displaySmall = AetherTypography.LargeTitle,
    headlineSmall = AetherTypography.NavTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = AetherTypography.NavTitle,
    titleSmall = AetherTypography.SectionTitle,
    bodyLarge = AetherTypography.Body,
    bodyMedium = AetherTypography.Caption,
    labelLarge = AetherTypography.BodyMedium,
    labelMedium = AetherTypography.Caption,
    labelSmall = AetherTypography.TabLabel
)

private val AetherM3Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalAetherColors = staticCompositionLocalOf { AetherColors }

@Composable
fun AetherTheme(
    transparentCanvas: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AetherDarkColorScheme,
        typography = AetherM3Typography,
        shapes = AetherM3Shapes
    ) {
        CompositionLocalProvider(LocalAetherColors provides AetherColors) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (transparentCanvas) Color.Transparent else AetherColors.Canvas)
            ) {
                content()
            }
        }
    }
}
