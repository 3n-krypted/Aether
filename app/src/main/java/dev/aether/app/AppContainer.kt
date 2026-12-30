package dev.aether.app

import android.content.Context
import dev.aether.app.ui.AppearanceStore
import dev.aether.app.update.AppUpdateManager
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.themes.data.ThemeRepository
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.widgets.data.WidgetRepository

class AppContainer(context: Context) {
    val directories = AppDirectories(context)
    val preferences = PreferencesStore(context)
    val appearanceStore = AppearanceStore(context, preferences)
    val shizuku = ShizukuBridge(
        context = context,
        isDebuggable = BuildConfig.DEBUG,
        versionCode = BuildConfig.VERSION_CODE
    )
    val wallpapers = WallpaperRepository(
        context = context,
        directories = directories,
        preferences = preferences
    )
    val widgets = WidgetRepository(
        context = context,
        directories = directories,
        preferences = preferences
    )
    val themes = ThemeRepository(
        context = context,
        directories = directories,
        preferences = preferences,
        shizuku = shizuku
    )
    val updater = AppUpdateManager(
        context = context,
        preferences = preferences,
        shizuku = shizuku,
        currentVersionName = BuildConfig.VERSION_NAME
    )
}
