package dev.aether.core.storage

import android.content.Context
import java.io.File

class AppDirectories(context: Context) {

    private val root: File = context.applicationContext.filesDir

    val wallpapers: File
        get() = ensureDir("wallpapers")

    val widgets: File
        get() = ensureDir("widgets")

    val widgetRenders: File
        get() = ensureDir("widget_renders")

    val widgetExports: File
        get() = ensureDir("widget_exports")

    val widgetFonts: File
        get() = ensureDir("widget_fonts")

    val themes: File
        get() = ensureDir("themes")

    val themePreviews: File
        get() = ensureDir("theme_previews")

    val themesStaging: File
        get() = ensureDir("themes_staging")

    private fun ensureDir(name: String): File {
        val dir = File(root, name)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }
}
