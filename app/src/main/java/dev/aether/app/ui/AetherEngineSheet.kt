package dev.aether.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.theme.AetherColors

internal object AetherEngineLinks {
    const val REPO_URL = "https://github.com/3n-krypted/Aether-Engine"
    const val CLONE_COMMAND = "git clone https://github.com/3n-krypted/Aether-Engine.git"

    val AI_STARTER_PROMPT = """
        Clone or inspect https://github.com/3n-krypted/Aether-Engine and strictly follow AGENTS.md and docs/AETHER_WIDGETS.md.
        Use only supported Schema v2 tokens, formulas, and tap actions targeting the 5 official slots (2×1, 4×1, 2×2, 4×2, 4×4) with adaptive Material You dark/light palettes and zero unsupported tokens.
        Help me build custom Aether widgets (.aether / .json) or synced HyperOS .mtz themes.
    """.trimIndent()
}

@Composable
fun AetherEngineSheet(
    visible: Boolean,
    onBanner: (String, AetherBannerTone) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    fun copyToClipboard(label: String, text: String, bannerMessage: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            onDismiss()
            onBanner(bannerMessage, AetherBannerTone.SUCCESS)
        } else {
            onBanner("Clipboard unavailable", AetherBannerTone.ERROR)
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Aether Engine",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Create custom widgets and synced .mtz themes with any AI coding assistant.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection {
            AetherActionRow(
                label = "Copy AI starter prompt",
                labelColor = AetherColors.Accent,
                trailingText = "Prompt",
                onClick = {
                    copyToClipboard(
                        label = "Aether Engine AI prompt",
                        text = AetherEngineLinks.AI_STARTER_PROMPT,
                        bannerMessage = "AI starter prompt copied"
                    )
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Copy clone command",
                trailingText = "git clone",
                onClick = {
                    copyToClipboard(
                        label = "Aether Engine clone command",
                        text = AetherEngineLinks.CLONE_COMMAND,
                        bannerMessage = "Clone command copied"
                    )
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Open GitHub repo",
                trailingText = "GitHub",
                showChevron = true,
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AetherEngineLinks.REPO_URL))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                    onDismiss()
                    if (!ok) {
                        onBanner("Could not open browser", AetherBannerTone.ERROR)
                    }
                }
            )
        }
    }
}
