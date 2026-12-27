package dev.aether.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AetherButtonStyle {
    FILLED,
    TONAL,
    OUTLINED,
    DESTRUCTIVE
}

@Composable
fun AetherButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: AetherButtonStyle = AetherButtonStyle.TONAL,
    containerColor: Color? = null,
    contentColor: Color? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    border: BorderStroke? = null,
    shadowElevation: Dp = 0.dp,
    contentPadding: PaddingValues = if (compact) {
        PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    } else {
        PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    }
) {
    val labelContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    val sizedModifier = if (compact) {
        modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp)
    } else {
        modifier.heightIn(min = 48.dp)
    }

    when (style) {
        AetherButtonStyle.FILLED -> {
            val colors = ButtonDefaults.buttonColors(
                containerColor = containerColor ?: MaterialTheme.colorScheme.primary,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onPrimary
            )
            Button(
                onClick = onClick,
                modifier = sizedModifier,
                enabled = enabled,
                colors = colors,
                border = border,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = shadowElevation),
                contentPadding = contentPadding,
                content = { labelContent() }
            )
        }

        AetherButtonStyle.DESTRUCTIVE -> {
            val colors = ButtonDefaults.buttonColors(
                containerColor = containerColor ?: MaterialTheme.colorScheme.error,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onError
            )
            Button(
                onClick = onClick,
                modifier = sizedModifier,
                enabled = enabled,
                colors = colors,
                border = border,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = shadowElevation),
                contentPadding = contentPadding,
                content = { labelContent() }
            )
        }

        AetherButtonStyle.OUTLINED -> {
            val colors = ButtonDefaults.outlinedButtonColors(
                containerColor = containerColor ?: Color.Transparent,
                contentColor = contentColor ?: MaterialTheme.colorScheme.primary
            )
            OutlinedButton(
                onClick = onClick,
                modifier = sizedModifier,
                enabled = enabled,
                colors = colors,
                border = border ?: ButtonDefaults.outlinedButtonBorder(enabled),
                contentPadding = contentPadding,
                content = { labelContent() }
            )
        }

        AetherButtonStyle.TONAL -> {
            val colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = containerColor ?: MaterialTheme.colorScheme.secondaryContainer,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onSecondaryContainer
            )
            FilledTonalButton(
                onClick = onClick,
                modifier = sizedModifier,
                enabled = enabled,
                colors = colors,
                border = border,
                elevation = ButtonDefaults.filledTonalButtonElevation(defaultElevation = shadowElevation),
                contentPadding = contentPadding,
                content = { labelContent() }
            )
        }
    }
}
