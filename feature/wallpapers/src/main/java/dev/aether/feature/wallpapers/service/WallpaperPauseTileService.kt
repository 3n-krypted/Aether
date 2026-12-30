package dev.aether.feature.wallpapers.service

import android.app.StatusBarManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.wallpapers.R
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.wallpapers.model.WallpaperType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WallpaperPauseTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var refreshJob: Job? = null

    private val repository: WallpaperRepository by lazy {
        WallpaperRepository(
            context = applicationContext,
            directories = AppDirectories(applicationContext),
            preferences = PreferencesStore(applicationContext)
        )
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        if (tile.state == Tile.STATE_UNAVAILABLE) {
            refreshTileState()
            return
        }

        // Option 1: ON (STATE_ACTIVE) = Playing, OFF (STATE_INACTIVE) = Paused
        val currentlyPlaying = tile.state == Tile.STATE_ACTIVE
        val nextPaused = currentlyPlaying

        // Optimistic immediate tile flip for snappy Control Center feedback
        applyVisualState(
            tile = tile,
            available = true,
            isPlaying = !nextPaused,
            unavailableReason = null
        )

        refreshJob?.cancel()
        refreshJob = tileScope.launch {
            repository.setManuallyPaused(nextPaused)
            refreshTileStateNow()
        }
    }

    override fun onDestroy() {
        refreshJob?.cancel()
        refreshJob = null
        tileScope.cancel()
        super.onDestroy()
    }

    private fun refreshTileState() {
        refreshJob?.cancel()
        refreshJob = tileScope.launch {
            refreshTileStateNow()
        }
    }

    private suspend fun refreshTileStateNow() {
        val config = runCatching { repository.config.first() }.getOrNull()
        val items = runCatching { repository.items.first() }.getOrNull().orEmpty()
        val activeId = config?.activeWallpaperId ?: config?.pendingWallpaperId
        val activeItem = items.firstOrNull { it.id == activeId }

        val isAetherLive = repository.isSystemAetherWallpaperActive()

        val isVideoLive = isAetherLive && activeItem?.type == WallpaperType.VIDEO
        val isPlaying = !(config?.manuallyPaused ?: false)
        val unavailableReason = when {
            !isAetherLive -> "Not active"
            activeItem?.type == WallpaperType.PHOTO -> "Static photo"
            else -> "No video"
        }

        withContext(Dispatchers.Main.immediate) {
            val tile = qsTile ?: return@withContext
            applyVisualState(
                tile = tile,
                available = isVideoLive,
                isPlaying = isPlaying,
                unavailableReason = unavailableReason
            )
        }
    }

    private fun applyVisualState(
        tile: Tile,
        available: Boolean,
        isPlaying: Boolean,
        unavailableReason: String?
    ) {
        tile.label = TILE_LABEL
        if (!available) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = unavailableReason ?: "Not active"
            tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_qs_live_wallpaper)
        } else if (isPlaying) {
            tile.state = Tile.STATE_ACTIVE
            tile.subtitle = "Playing"
            tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_qs_live_wallpaper)
        } else {
            tile.state = Tile.STATE_INACTIVE
            tile.subtitle = "Paused"
            tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_qs_live_wallpaper_paused)
        }
        tile.updateTile()
    }

    companion object {
        private const val TILE_LABEL = "Live Wallpaper"

        fun requestSync(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                requestListeningState(
                    appContext,
                    ComponentName(appContext, WallpaperPauseTileService::class.java)
                )
            }
        }

        fun isSystemLiveWallpaperSelected(context: Context): Boolean {
            return runCatching {
                val expected = ComponentName(context.applicationContext, AetherWallpaperService::class.java)
                val current = WallpaperManager.getInstance(context.applicationContext).wallpaperInfo?.component
                current == expected
            }.getOrDefault(false)
        }

        fun requestAddTile(
            context: Context,
            onResult: (message: String, isPositive: Boolean) -> Unit
        ) {
            val appContext = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val sbm = appContext.getSystemService(StatusBarManager::class.java)
                if (sbm != null) {
                    runCatching {
                        sbm.requestAddTileService(
                            ComponentName(appContext, WallpaperPauseTileService::class.java),
                            TILE_LABEL,
                            Icon.createWithResource(appContext, R.drawable.ic_qs_live_wallpaper),
                            appContext.mainExecutor
                        ) { resultCode ->
                            when (resultCode) {
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                    onResult("Added 'Live Wallpaper' to Control Center", true)
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                    onResult("'Live Wallpaper' is already in Control Center", true)
                                else ->
                                    onResult("Swipe Control Center → Edit to add 'Live Wallpaper'", false)
                            }
                        }
                    }.onFailure {
                        onResult("Swipe Control Center → Edit to add 'Live Wallpaper'", false)
                    }
                    return
                }
            }
            onResult("Swipe Control Center → Edit to add 'Live Wallpaper'", false)
        }
    }
}
