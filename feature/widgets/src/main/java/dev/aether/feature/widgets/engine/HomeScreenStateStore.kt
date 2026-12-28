package dev.aether.feature.widgets.engine

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

enum class HomeSignalSource(val shortLabel: String) {
    NONE("Screen-on fallback"),
    WALLPAPER("Wallpaper"),
    SHIZUKU("Shizuku"),
    WALLPAPER_AND_SHIZUKU("Wallpaper + Shizuku")
}

data class HomeVisibilityDecision(
    val effectiveHomeVisible: Boolean,
    val isPausedInApp: Boolean,
    val signalSource: HomeSignalSource
)

data class HomeVisibilitySnapshot(
    val wallpaperVisible: Boolean? = null,
    val shizukuHomeVisible: Boolean? = null,
    val topPackage: String? = null,
    val shizukuMonitorMode: Int = SHIZUKU_MODE_INACTIVE,
    val isInteractive: Boolean = true,
    val keyguardLocked: Boolean = false,
    val pauseInApps: Boolean = true,
    val effectiveHomeVisible: Boolean = true,
    val isPausedInApp: Boolean = false,
    val signalSource: HomeSignalSource = HomeSignalSource.NONE
) {
    companion object {
        const val SHIZUKU_MODE_INACTIVE = 0
        const val SHIZUKU_MODE_PUSH_LISTENER = 1
        const val SHIZUKU_MODE_BINDER_FALLBACK = 2
    }
}

object HomeScreenVisibilityPolicy {

    fun evaluate(
        wallpaperVisible: Boolean?,
        shizukuHomeVisible: Boolean?,
        keyguardLocked: Boolean,
        pauseInApps: Boolean
    ): HomeVisibilityDecision {
        val source = when {
            wallpaperVisible != null && shizukuHomeVisible != null -> HomeSignalSource.WALLPAPER_AND_SHIZUKU
            wallpaperVisible != null -> HomeSignalSource.WALLPAPER
            shizukuHomeVisible != null -> HomeSignalSource.SHIZUKU
            else -> HomeSignalSource.NONE
        }
        if (!pauseInApps) {
            return HomeVisibilityDecision(
                effectiveHomeVisible = true,
                isPausedInApp = false,
                signalSource = source
            )
        }
        if (keyguardLocked) {
            return HomeVisibilityDecision(
                effectiveHomeVisible = false,
                isPausedInApp = false,
                signalSource = source
            )
        }
        if (source == HomeSignalSource.NONE) {
            return HomeVisibilityDecision(
                effectiveHomeVisible = true,
                isPausedInApp = false,
                signalSource = source
            )
        }
        val homeVisible = (wallpaperVisible ?: true) && (shizukuHomeVisible ?: true)
        return HomeVisibilityDecision(
            effectiveHomeVisible = homeVisible,
            isPausedInApp = !homeVisible,
            signalSource = source
        )
    }
}

object HomeScreenStateStore {

    private const val TAG = "AetherHomeVis"
    const val RESUME_DEBOUNCE_MS = 150L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<(HomeVisibilitySnapshot, Boolean) -> Unit>()

    private val _state = MutableStateFlow(HomeVisibilitySnapshot())
    val state: StateFlow<HomeVisibilitySnapshot> = _state.asStateFlow()

    val current: HomeVisibilitySnapshot
        get() = _state.value

    private var resumeDebounceJob: Job? = null
    private var monitoringActive: Boolean = false
    private var cachedHomePackages: Set<String> = emptySet()

    @Volatile var resolveHomePackages: (() -> Set<String>)? = null
    @Volatile var queryShizukuHomeFallback: (suspend () -> Pair<String, Boolean>?)? = null
    @Volatile var onMonitoringNeededChanged: ((Boolean) -> Unit)? = null

    val needsBinderFallbackPoll: Boolean
        get() {
            val s = _state.value
            return s.pauseInApps &&
                s.shizukuMonitorMode == HomeVisibilitySnapshot.SHIZUKU_MODE_BINDER_FALLBACK &&
                s.isInteractive &&
                !s.keyguardLocked
        }

    fun init(context: Context) {
        val appContext = context.applicationContext
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive ?: true
        val locked = km?.isKeyguardLocked ?: false
        refreshHomePackagesCache()
        updateRaw {
            it.copy(isInteractive = interactive, keyguardLocked = locked)
        }
    }

    fun refreshHomePackagesCache() {
        val resolved = runCatching { resolveHomePackages?.invoke().orEmpty() }.getOrDefault(emptySet())
        if (resolved.isNotEmpty()) {
            cachedHomePackages = resolved
        }
    }

    fun addListener(listener: (snapshot: HomeVisibilitySnapshot, resumedToHome: Boolean) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (snapshot: HomeVisibilitySnapshot, resumedToHome: Boolean) -> Unit) {
        listeners.remove(listener)
    }

    fun setPauseInAppsEnabled(enabled: Boolean) {
        updateRaw { it.copy(pauseInApps = enabled) }
    }

    fun setMonitoringActive(active: Boolean) {
        val changed = synchronized(lock) {
            if (monitoringActive == active) false
            else {
                monitoringActive = active
                true
            }
        }
        if (changed) {
            onMonitoringNeededChanged?.invoke(active)
        }
    }

    fun updateWallpaperVisibility(visible: Boolean?) {
        updateRaw { it.copy(wallpaperVisible = visible) }
    }

    fun updateShizukuMonitorMode(mode: Int) {
        updateRaw {
            if (mode == HomeVisibilitySnapshot.SHIZUKU_MODE_INACTIVE) {
                it.copy(shizukuMonitorMode = mode, shizukuHomeVisible = null, topPackage = null)
            } else {
                it.copy(shizukuMonitorMode = mode)
            }
        }
    }

    fun updateShizukuTaskState(packageName: String, isHomeActivity: Boolean) {
        if (cachedHomePackages.isEmpty()) {
            refreshHomePackagesCache()
        }
        val isHome = isHomeActivity || (packageName in cachedHomePackages)
        updateRaw {
            it.copy(topPackage = packageName, shizukuHomeVisible = isHome)
        }
    }

    fun updateKeyguardAndInteractive(isInteractive: Boolean, keyguardLocked: Boolean) {
        updateRaw {
            it.copy(isInteractive = isInteractive, keyguardLocked = keyguardLocked)
        }
    }

    suspend fun pollShizukuFallbackOnce() {
        val result = runCatching { queryShizukuHomeFallback?.invoke() }.getOrNull() ?: return
        updateShizukuTaskState(result.first, result.second)
    }

    private fun updateRaw(transform: (HomeVisibilitySnapshot) -> HomeVisibilitySnapshot) {
        var emitSnapshot: HomeVisibilitySnapshot? = null
        var emitResumed = false
        var scheduleResumeTarget: HomeVisibilitySnapshot? = null

        synchronized(lock) {
            val prev = _state.value
            val raw = transform(prev)
            val decision = HomeScreenVisibilityPolicy.evaluate(
                wallpaperVisible = raw.wallpaperVisible,
                shizukuHomeVisible = raw.shizukuHomeVisible,
                keyguardLocked = raw.keyguardLocked,
                pauseInApps = raw.pauseInApps
            )
            val nextImmediate = raw.copy(
                effectiveHomeVisible = prev.effectiveHomeVisible,
                isPausedInApp = decision.isPausedInApp,
                signalSource = decision.signalSource
            )

            when {
                // Transition true -> false: pause immediately (0ms), cancel any pending resume
                !decision.effectiveHomeVisible -> {
                    resumeDebounceJob?.cancel()
                    resumeDebounceJob = null
                    val finalSnap = raw.copy(
                        effectiveHomeVisible = false,
                        isPausedInApp = decision.isPausedInApp,
                        signalSource = decision.signalSource
                    )
                    _state.value = finalSnap
                    if (finalSnap != prev) {
                        Log.d(
                            TAG,
                            "home=false (wp=${raw.wallpaperVisible}, sz=${raw.shizukuHomeVisible}, pkg=${raw.topPackage}, lock=${raw.keyguardLocked}, src=${decision.signalSource})"
                        )
                        emitSnapshot = finalSnap
                        emitResumed = false
                    }
                }

                // Transition false -> true: debounce RESUME_DEBOUNCE_MS so fast Recents swipes don't render
                !prev.effectiveHomeVisible && decision.effectiveHomeVisible -> {
                    val staged = nextImmediate.copy(isPausedInApp = prev.isPausedInApp)
                    _state.value = staged
                    scheduleResumeTarget = raw.copy(
                        effectiveHomeVisible = true,
                        isPausedInApp = decision.isPausedInApp,
                        signalSource = decision.signalSource
                    )
                }

                else -> {
                    val finalSnap = raw.copy(
                        effectiveHomeVisible = true,
                        isPausedInApp = decision.isPausedInApp,
                        signalSource = decision.signalSource
                    )
                    _state.value = finalSnap
                    if (finalSnap.signalSource != prev.signalSource ||
                        finalSnap.isPausedInApp != prev.isPausedInApp ||
                        finalSnap.pauseInApps != prev.pauseInApps ||
                        finalSnap.shizukuMonitorMode != prev.shizukuMonitorMode ||
                        finalSnap.isInteractive != prev.isInteractive
                    ) {
                        emitSnapshot = finalSnap
                        emitResumed = false
                    }
                }
            }
        }

        val pendingResume = scheduleResumeTarget
        if (pendingResume != null) {
            synchronized(lock) {
                resumeDebounceJob?.cancel()
                resumeDebounceJob = scope.launch {
                    delay(RESUME_DEBOUNCE_MS)
                    val committed = synchronized(lock) {
                        val cur = _state.value
                        val latestDecision = HomeScreenVisibilityPolicy.evaluate(
                            wallpaperVisible = cur.wallpaperVisible,
                            shizukuHomeVisible = cur.shizukuHomeVisible,
                            keyguardLocked = cur.keyguardLocked,
                            pauseInApps = cur.pauseInApps
                        )
                        if (!latestDecision.effectiveHomeVisible) {
                            null
                        } else {
                            val finalSnap = cur.copy(
                                effectiveHomeVisible = true,
                                isPausedInApp = latestDecision.isPausedInApp,
                                signalSource = latestDecision.signalSource
                            )
                            _state.value = finalSnap
                            finalSnap
                        }
                    }
                    if (committed != null) {
                        Log.d(
                            TAG,
                            "home=true (debounced ${RESUME_DEBOUNCE_MS}ms, wp=${committed.wallpaperVisible}, sz=${committed.shizukuHomeVisible}, src=${committed.signalSource})"
                        )
                        dispatch(committed, resumedToHome = true)
                    }
                }
            }
            return
        }

        emitSnapshot?.let { dispatch(it, resumedToHome = emitResumed) }
    }

    private fun dispatch(snapshot: HomeVisibilitySnapshot, resumedToHome: Boolean) {
        for (listener in listeners) {
            runCatching { listener(snapshot, resumedToHome) }
        }
    }
}
