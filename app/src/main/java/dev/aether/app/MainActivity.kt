package dev.aether.app

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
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
import dev.aether.core.designsystem.theme.AetherTheme
import dev.aether.core.designsystem.theme.resolveAetherIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var routeRequestSeq by mutableLongStateOf(0L)
    private var routeTargetTab by mutableIntStateOf(0)
    private var revealSystemWallpaper by mutableStateOf(false)
    private var isWindowTranslucent by mutableStateOf(false)
    private var currentWindowBgArgb by mutableIntStateOf(DEFAULT_LIGHT_BG_ARGB)
    private var lastAppliedReveal: Boolean? = false
    private var lastAppliedBgArgb: Int? = null
    private var lastAppliedFormat: Int? = null
    private var lastWallpaperColorSignature: Long? = null
    private var cachedWindowBgDrawable: ColorDrawable? = null
    private var externalBannerSeq by mutableLongStateOf(0L)
    private var externalBannerMessage by mutableStateOf("")
    private var externalBannerTone by mutableStateOf(AetherBannerTone.INFO)
    private var replaceAppWidgetId by mutableStateOf<Int?>(null)
    private var replaceSlotName by mutableStateOf<String?>(null)
    private var wallpaperColorsEpoch by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Keep window opaque during normal browsing to avoid alpha-compositing flicker on HyperOS/Pixel.
        window.setFormat(PixelFormat.OPAQUE)
        lastAppliedFormat = PixelFormat.OPAQUE

        if (savedInstanceState == null) {
            requestNotificationPermissionIfNeeded()
            handleIncomingIntent(intent)
        }

        val container = (application as AetherApplication).container

        setContent {
            val appearance by container.appearanceStore.appearance.collectAsStateWithLifecycle(
                initialValue = container.appearanceStore.initialAppearance
            )
            val isDark = resolveAetherIsDark(appearance.themeMode)

            AetherTheme(
                themeMode = appearance.themeMode,
                colorSource = appearance.colorSource,
                transparentCanvas = revealSystemWallpaper,
                colorRefreshKey = wallpaperColorsEpoch
            ) {
                val windowBgArgb = MaterialTheme.colorScheme.background.toArgb()

                LaunchedEffect(isDark) {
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
                }

                LaunchedEffect(revealSystemWallpaper, windowBgArgb, isDark) {
                    val safeBg = if (windowBgArgb != Color.TRANSPARENT) {
                        windowBgArgb
                    } else if (isDark) {
                        DEFAULT_DARK_BG_ARGB
                    } else {
                        DEFAULT_LIGHT_BG_ARGB
                    }
                    currentWindowBgArgb = safeBg
                    applySystemWallpaperWindow(revealSystemWallpaper, safeBg)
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
                    isWindowTranslucent = isWindowTranslucent,
                    onRevealSystemWallpaperChange = { show ->
                        if (revealSystemWallpaper != show) {
                            revealSystemWallpaper = show
                            if (!show) {
                                isWindowTranslucent = false
                            }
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
        val container = (application as AetherApplication).container
        container.shizuku.refreshStatus()
        dev.aether.feature.widgets.media.MediaStateStore.requestRebindIfEnabled(this)
        lifecycleScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val signature = withContext(Dispatchers.IO) {
                    readSystemWallpaperColorSignature()
                }
                val previous = lastWallpaperColorSignature
                lastWallpaperColorSignature = signature
                if (previous != null && signature != null && previous != signature) {
                    wallpaperColorsEpoch++
                }
            }
            container.wallpapers.syncActiveStateWithSystem()
        }
    }

    private fun readSystemWallpaperColorSignature(): Long? {
        val wm = runCatching { WallpaperManager.getInstance(applicationContext) }.getOrNull()
            ?: return null
        val colors: WallpaperColors = runCatching {
            wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return null
        return computeWallpaperColorSignature(
            primaryArgb = colors.primaryColor.toArgb(),
            secondaryArgb = colors.secondaryColor?.toArgb(),
            tertiaryArgb = colors.tertiaryColor?.toArgb(),
            colorHints = colors.colorHints
        )
    }

    private fun applySystemWallpaperWindow(reveal: Boolean, backgroundArgb: Int) {
        if (lastAppliedReveal == reveal && (reveal || lastAppliedBgArgb == backgroundArgb)) {
            return
        }
        val revealChanged = lastAppliedReveal != reveal
        val targetFormat = if (reveal) PixelFormat.TRANSLUCENT else PixelFormat.OPAQUE
        if (reveal) {
            if (lastAppliedFormat != targetFormat) {
                window.setFormat(targetFormat)
                lastAppliedFormat = targetFormat
            }
            if (cachedWindowBgDrawable == null || cachedWindowBgDrawable?.color != Color.TRANSPARENT) {
                cachedWindowBgDrawable = ColorDrawable(Color.TRANSPARENT)
            }
            window.setBackgroundDrawable(cachedWindowBgDrawable)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            // Delay BlendMode.Clear until the window format switch has settled for a frame.
            window.decorView.post {
                if (revealSystemWallpaper && lastAppliedReveal == true) {
                    isWindowTranslucent = true
                }
            }
        } else {
            isWindowTranslucent = false
            val safeBg = if (backgroundArgb != Color.TRANSPARENT) backgroundArgb else DEFAULT_DARK_BG_ARGB
            if (cachedWindowBgDrawable == null || cachedWindowBgDrawable?.color != safeBg) {
                cachedWindowBgDrawable = ColorDrawable(safeBg)
            }
            window.setBackgroundDrawable(cachedWindowBgDrawable)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            if (lastAppliedFormat != targetFormat) {
                window.setFormat(targetFormat)
                lastAppliedFormat = targetFormat
            }
            lastAppliedBgArgb = safeBg
        }
        if (revealChanged) {
            // Flush one clean frame on reveal/opaque transitions so SurfaceFlinger clears the buffer.
            window.decorView.postInvalidateOnAnimation()
        }
        lastAppliedReveal = reveal
    }

    internal companion object {
        private const val DEFAULT_LIGHT_BG_ARGB = 0xFFFAF9F6.toInt()
        private const val DEFAULT_DARK_BG_ARGB = 0xFF111114.toInt()

        internal fun computeWallpaperColorSignature(
            primaryArgb: Int,
            secondaryArgb: Int?,
            tertiaryArgb: Int?,
            colorHints: Int
        ): Long {
            var h = 1125899906842597L
            h = 31L * h + primaryArgb.toLong()
            h = 31L * h + (secondaryArgb?.toLong() ?: Long.MIN_VALUE)
            h = 31L * h + (tertiaryArgb?.toLong() ?: Long.MIN_VALUE)
            h = 31L * h + colorHints.toLong()
            return h
        }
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
