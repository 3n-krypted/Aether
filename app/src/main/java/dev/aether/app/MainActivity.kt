package dev.aether.app

import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.service.quicksettings.TileService
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.aether.app.ui.AetherRoot
import dev.aether.app.ui.importBundledThemeExtrasBanner
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.theme.AetherAppearanceConfig
import dev.aether.core.designsystem.theme.AetherTheme
import dev.aether.core.designsystem.theme.resolveAetherIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var routeRequestSeq by mutableLongStateOf(0L)
    private var routeTargetTab by mutableIntStateOf(0)
    private var revealSystemWallpaper by mutableStateOf(false)
    private var currentWindowBgArgb by mutableIntStateOf(Color.TRANSPARENT)
    private var externalBannerSeq by mutableLongStateOf(0L)
    private var externalBannerMessage by mutableStateOf("")
    private var externalBannerTone by mutableStateOf(AetherBannerTone.INFO)
    private var replaceAppWidgetId by mutableStateOf<Int?>(null)
    private var replaceSlotName by mutableStateOf<String?>(null)
    private var wallpaperColorsEpoch by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.setFormat(PixelFormat.TRANSLUCENT)

        if (savedInstanceState == null) {
            requestNotificationPermissionIfNeeded()
            handleIncomingIntent(intent)
        }

        val container = (application as AetherApplication).container

        setContent {
            val appearance by container.appearanceStore.appearance.collectAsStateWithLifecycle(
                initialValue = AetherAppearanceConfig()
            )
            val isDark = resolveAetherIsDark(appearance.themeMode)

            AetherTheme(
                themeMode = appearance.themeMode,
                colorSource = appearance.colorSource,
                transparentCanvas = revealSystemWallpaper,
                colorRefreshKey = wallpaperColorsEpoch
            ) {
                val windowBgArgb = MaterialTheme.colorScheme.background.toArgb()

                DisposableEffect(revealSystemWallpaper, windowBgArgb, isDark) {
                    currentWindowBgArgb = windowBgArgb
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        }
                    )
                    applySystemWallpaperWindow(revealSystemWallpaper, windowBgArgb)
                    onDispose {}
                }

                AetherRoot(
                    container = container,
                    appearance = appearance,
                    onThemeModeChange = { mode ->
                        lifecycleScope.launch { container.appearanceStore.setThemeMode(mode) }
                    },
                    onColorSourceChange = { source ->
                        lifecycleScope.launch { container.appearanceStore.setColorSource(source) }
                    },
                    routeRequestSeq = routeRequestSeq,
                    routeTargetTab = routeTargetTab,
                    externalBannerSeq = externalBannerSeq,
                    externalBannerMessage = externalBannerMessage,
                    externalBannerTone = externalBannerTone,
                    replaceAppWidgetId = replaceAppWidgetId,
                    replaceSlotName = replaceSlotName,
                    onClearReplaceTarget = {
                        replaceAppWidgetId = null
                        replaceSlotName = null
                    },
                    onRevealSystemWallpaperChange = { show ->
                        if (revealSystemWallpaper != show) {
                            revealSystemWallpaper = show
                            applySystemWallpaperWindow(show, currentWindowBgArgb)
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        wallpaperColorsEpoch++
        val container = (application as AetherApplication).container
        container.shizuku.refreshStatus()
        dev.aether.feature.widgets.media.MediaStateStore.requestRebindIfEnabled(this)
        lifecycleScope.launch {
            container.wallpapers.syncActiveStateWithSystem()
        }
    }

    private fun applySystemWallpaperWindow(reveal: Boolean, backgroundArgb: Int) {
        if (reveal) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(backgroundArgb))
        }
        window.decorView.invalidate()
    }

    private fun showExternalBanner(message: String, tone: AetherBannerTone) {
        externalBannerMessage = message
        externalBannerTone = tone
        externalBannerSeq++
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1002)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent != null && intent.getBooleanExtra(
                dev.aether.app.update.AppUpdateManager.EXTRA_OPEN_UPDATE_SHEET,
                false
            )
        ) {
            val container = (application as AetherApplication).container
            container.updater.openUpdateSheetIfAvailable()
            return
        }
        if (intent != null) {
            val replaceId = intent.getIntExtra(
                dev.aether.feature.widgets.engine.RemoteViewsDispatcher.EXTRA_REPLACE_APPWIDGET_ID,
                -1
            )
            val slotName = intent.getStringExtra(
                dev.aether.feature.widgets.engine.RemoteViewsDispatcher.EXTRA_REPLACE_SLOT_NAME
            )
            if (replaceId > 0 && !slotName.isNullOrBlank()) {
                replaceAppWidgetId = replaceId
                replaceSlotName = slotName
                routeTargetTab = 1
                routeRequestSeq++
                return
            }
        }
        val action = intent?.action ?: return
        if (action == TileService.ACTION_QS_TILE_PREFERENCES) {
            routeTargetTab = 0
            routeRequestSeq++
            return
        }

        val uri: Uri? = when (action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri == null) return

        val container = (application as AetherApplication).container
        routeTargetTab = 2
        routeRequestSeq++

        lifecycleScope.launch {
            val isMtz = withContext(Dispatchers.IO) {
                container.themes.isLikelyMtzUri(uri)
            }
            if (!isMtz) {
                showExternalBanner("Not a valid .mtz theme file", AetherBannerTone.ERROR)
                return@launch
            }
            val result = container.themes.importMtz(uri)
            result.onSuccess { pkg ->
                val (msg, tone) = importBundledThemeExtrasBanner(
                    container = container,
                    themeTitle = pkg.title,
                    mtzFile = java.io.File(pkg.filePath),
                    sourceThemeId = pkg.id
                )
                showExternalBanner(msg, tone)
            }.onFailure { err ->
                showExternalBanner(err.message ?: "Failed to import MTZ file", AetherBannerTone.ERROR)
            }
        }
    }
}
