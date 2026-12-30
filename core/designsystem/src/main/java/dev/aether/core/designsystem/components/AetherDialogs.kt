package dev.aether.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun DiscardChangesDialog(
    visible: Boolean,
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit
) {
    ConfirmDestructiveDialog(
        visible = visible,
        title = "Discard changes?",
        message = "Your unsaved edits will be lost.",
        confirmLabel = "Discard",
        cancelLabel = "Keep editing",
        onCancel = onKeepEditing,
        onConfirm = onDiscard
    )
}

@Composable
fun ConfirmDestructiveDialog(
    visible: Boolean,
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String = "Cancel",
    icon: ImageVector? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!visible) return

    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = icon?.let { vector ->
            {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = if (message.isNotBlank() || extraContent != null) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (message.isNotBlank()) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (extraContent != null) {
                        extraContent()
                    }
                }
            }
        } else null,
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(text = cancelLabel)
            }
        }
    )
}

@Composable
fun ConfirmBatchDeleteDialog(
    visible: Boolean,
    count: Int,
    singularLabel: String,
    pluralLabel: String,
    warningText: String? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var cachedCount by remember { mutableIntStateOf(count) }
    if (visible && count > 0) {
        cachedCount = count
    }
    val displayCount = if (count > 0) count else cachedCount
    val label = if (displayCount == 1) singularLabel else pluralLabel
    val body = warningText?.takeIf { it.isNotBlank() }
        ?: "This permanently removes $displayCount ${label.lowercase()} from Aether."

    ConfirmDestructiveDialog(
        visible = visible && count > 0,
        title = "Delete $displayCount $label?",
        message = body,
        confirmLabel = "Delete",
        cancelLabel = "Cancel",
        extraContent = extraContent,
        onCancel = onDismiss,
        onConfirm = onConfirm
    )
}
