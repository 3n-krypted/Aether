package dev.aether.core.designsystem.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.aether.core.designsystem.theme.rememberAetherHaptics

@Composable
fun AetherSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactive: Boolean = true
) {
    val haptics = rememberAetherHaptics()

    Switch(
        checked = checked,
        onCheckedChange = if (interactive) {
            { next ->
                haptics.toggle(next)
                onCheckedChange(next)
            }
        } else {
            null
        },
        enabled = enabled,
        modifier = if (interactive) modifier.minimumInteractiveComponentSize() else modifier,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}
