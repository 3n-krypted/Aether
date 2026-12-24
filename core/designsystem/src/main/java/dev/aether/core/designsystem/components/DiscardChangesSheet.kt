package dev.aether.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography

@Composable
fun DiscardChangesSheet(
    visible: Boolean,
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit
) {
    ConfirmDestructiveSheet(
        visible = visible,
        title = "Discard changes?",
        message = "Your unsaved edits will be lost.",
        confirmLabel = "Discard",
        cancelLabel = "Keep Editing",
        onCancel = onKeepEditing,
        onConfirm = onDiscard
    )
}

@Composable
fun ConfirmDestructiveSheet(
    visible: Boolean,
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String = "Cancel",
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    IosModalSheet(visible = visible, title = title, onDismiss = onCancel) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (message.isNotBlank()) {
                BasicText(
                    text = message,
                    style = AetherTypography.Caption
                )
            }
            IosPillButton(
                label = cancelLabel,
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
                containerColor = AetherColors.Accent,
                contentColor = AetherColors.OnAccent
            )
            IosPillButton(
                label = confirmLabel,
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth(),
                containerColor = AetherColors.SurfaceTertiary,
                contentColor = AetherColors.Red
            )
        }
    }
}
