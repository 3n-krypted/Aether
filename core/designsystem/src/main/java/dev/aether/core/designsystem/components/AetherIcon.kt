package dev.aether.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import dev.aether.core.designsystem.theme.AetherColors

@Composable
fun AetherIcon(
    imageVector: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = AetherColors.LabelPrimary,
    contentDescription: String? = null
) {
    Image(
        imageVector = imageVector,
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier
    )
}
