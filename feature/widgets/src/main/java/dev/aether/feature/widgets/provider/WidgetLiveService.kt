package dev.aether.feature.widgets.provider

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import android.app.KeyguardManager
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.R
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.engine.HomeScreenStateStore
import dev.aether.feature.widgets.engine.HomeVisibilitySnapshot
import dev.aether.feature.widgets.engine.LiveTickPolicy
import dev.aether.feature.widgets.engine.PrivilegedStateStore
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetUpdateMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class WidgetLiveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var tickerJob: Job? = null
    @Volatile private var fallbackPollJob: Job? = null
    @Volatile private var cachedConfig: WidgetEngineConfig? = null
    @Volatile private var cachedBundles: List<WidgetBundleRecord>? = null
    @Volatile private var lastPrivilegedRefreshMs: Long = 0L

    private val homeStateListener: (HomeVisibilitySnapshot, Boolean) -> Unit = { snap, resumedToHome ->
        WidgetLiveState.markHomeState(
            pausedInApp = snap.isPausedInApp,
            signalSource = snap.signalSource
        )
        if (!snap.effectiveHomeVisible) {
            stopTicker()
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val pauseSaver = cachedConfig?.pauseLiveOnBatterySaver ?: true
            WidgetLiveState.markPaused(
                screenOff = pm?.isInteractive == false,
                batterySaver = (pm?.isPowerSaveMode == true) && pauseSaver,
                inApp = snap.isPausedInApp
            )
            refreshFallbackPollOnly()
        } else if (resumedToHome) {
            refreshStateAndReschedule(reloadFromDisk = false, immediateCatchUp = true)
        } else {
            refreshFallbackPollOnly()
        }
    }

    private val repository: WidgetRepository by lazy {
        WidgetRepository(
            applicationContext,
            AppDirectories(applicationContext),
            PreferencesStore(applicationContext)
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeRef = WeakReference(this)
        if (!enterForeground()) {
            stopSelf()
            return
        }
        HomeScreenStateStore.init(applicationContext)
        HomeScreenStateStore.addListener(homeStateListener)
        WidgetUpdateScheduler.registerScreenOnTickReceiver(applicationContext, repository)
        WidgetLiveState.markRunning(true)
        val snap = HomeScreenStateStore.current
        WidgetLiveState.markHomeState(pausedInApp = snap.isPausedInApp, signalSource = snap.signalSource)
        Log.i(TAG, "WidgetLiveService started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (activeRef?.get() === this) activeRef = null
            stopAllJobs()
            WidgetLiveState.markRunning(false)
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            stopSelf(startId)
            return START_NOT_STICKY
        }
        activeRef = WeakReference(this)
        if (!enterForeground()) {
            stopAllJobs()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        WidgetUpdateScheduler.registerScreenOnTickReceiver(applicationContext, repository)
        WidgetLiveState.markRunning(true)
        refreshStateAndReschedule(reloadFromDisk = true, immediateCatchUp = false)
        return START_STICKY
    }

    override fun onTimeout(startId: Int) {
        handleTimeout(startId = startId, fgsType = null)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        handleTimeout(startId = startId, fgsType = fgsType)
    }

    private fun handleTimeout(startId: Int, fgsType: Int?) {
        Log.w(TAG, "WidgetLiveService timed out (startId=$startId, fgsType=$fgsType) — stopping cleanly")
        if (activeRef?.get() === this) activeRef = null
        stopAllJobs()
        WidgetLiveState.markStartRestricted(
            if (fgsType != null) "FGS timeout (fgsType=$fgsType)" else "FGS timeout"
        )
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf(startId)
    }

    override fun onDestroy() {
        if (activeRef?.get() === this) activeRef = null
        HomeScreenStateStore.removeListener(homeStateListener)
        stopAllJobs()
        WidgetLiveState.markRunning(false)
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        serviceScope.cancel()
        Log.i(TAG, "WidgetLiveService stopped")
        super.onDestroy()
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun stopFallbackPoll() {
        fallbackPollJob?.cancel()
        fallbackPollJob = null
    }

    private fun stopAllJobs() {
        stopTicker()
        stopFallbackPoll()
    }

    private fun refreshFallbackPollOnly() {
        serviceScope.launch {
            val cfg = cachedConfig ?: return@launch
            manageFallbackHomePoll(cfg, repository.dispatcher.hasAnyActiveWidgets())
        }
    }

    private fun manageFallbackHomePoll(cfg: WidgetEngineConfig, hasWidgets: Boolean) {
        val shouldPoll = LiveTickPolicy.shouldRunLiveService(cfg.effectiveUpdateMode, hasWidgets) &&
            HomeScreenStateStore.needsBinderFallbackPoll
        if (!shouldPoll) {
            stopFallbackPoll()
            return
        }
        if (fallbackPollJob?.isActive == true) return
        fallbackPollJob = serviceScope.launch {
            while (HomeScreenStateStore.needsBinderFallbackPoll) {
                runCatching { HomeScreenStateStore.pollShizukuFallbackOnce() }
                delay(FALLBACK_HOME_POLL_INTERVAL_MS)
            }
            fallbackPollJob = null
        }
    }

    private fun refreshStateAndReschedule(
        reloadFromDisk: Boolean,
        immediateCatchUp: Boolean = false
    ) {
        serviceScope.launch {
            val cfg = if (reloadFromDisk || cachedConfig == null) {
                repository.config.first().also { cachedConfig = it }
            } else {
                cachedConfig!!
            }
            val bundles = if (reloadFromDisk || cachedBundles == null) {
                repository.bundles.first().also { cachedBundles = it }
            } else {
                cachedBundles!!
            }
            val hasWidgets = repository.dispatcher.hasAnyActiveWidgets()
            if (!LiveTickPolicy.shouldRunLiveService(cfg.effectiveUpdateMode, hasWidgets)) {
                stopAllJobs()
                WidgetLiveState.markRunning(false)
                stopSelf()
                return@launch
            }
            manageFallbackHomePoll(cfg, hasWidgets)
            evaluateAndManageTicker(cfg, bundles, hasWidgets, immediateCatchUp)
        }
    }

    private fun evaluateAndManageTicker(
        cfg: WidgetEngineConfig,
        bundles: List<WidgetBundleRecord>,
        hasWidgets: Boolean,
        immediateCatchUp: Boolean = false
    ) {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isInteractive = pm?.isInteractive ?: true
        val isPowerSave = pm?.isPowerSaveMode == true
        val isLocked = km?.isKeyguardLocked ?: false
        HomeScreenStateStore.updateKeyguardAndInteractive(isInteractive, isLocked)
        val homeSnap = HomeScreenStateStore.current

        val needs = repository.dispatcher.inspectActiveLiveNeeds(bundles, cfg)
        WidgetLiveState.markCounts(needs.secondCount, needs.vitalCount)
        WidgetLiveState.markHomeState(
            pausedInApp = homeSnap.isPausedInApp,
            signalSource = homeSnap.signalSource
        )

        val shouldTick = LiveTickPolicy.shouldTickNow(
            mode = cfg.effectiveUpdateMode,
            isScreenInteractive = isInteractive,
            isPowerSave = isPowerSave,
            pauseOnBatterySaver = cfg.pauseLiveOnBatterySaver,
            hasActiveWidgets = hasWidgets,
            isHomeVisible = homeSnap.effectiveHomeVisible,
            pauseInApps = cfg.pauseInApps,
            isKeyguardLocked = isLocked
        )
        WidgetLiveState.markPaused(
            screenOff = !isInteractive,
            batterySaver = isPowerSave && cfg.pauseLiveOnBatterySaver,
            inApp = homeSnap.isPausedInApp
        )

        if (!shouldTick || (!needs.hasSecondWidgets && !needs.hasMediaPosWidgets && !needs.hasVitalWidgets)) {
            stopTicker()
            return
        }

        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            var tickCount = 0L
            var doImmediateFirst = immediateCatchUp
            while (true) {
                try {
                    val activeCfg = cachedConfig ?: repository.config.first().also { cachedConfig = it }
                    val activeBundles = cachedBundles ?: repository.bundles.first().also { cachedBundles = it }
                    val currentHasWidgets = repository.dispatcher.hasAnyActiveWidgets()
                    if (!LiveTickPolicy.shouldRunLiveService(activeCfg.effectiveUpdateMode, currentHasWidgets)) {
                        stopSelf()
                        break
                    }
                    val screenOn = pm?.isInteractive ?: true
                    val powerSaveOn = pm?.isPowerSaveMode == true
                    val lockedNow = km?.isKeyguardLocked ?: false
                    val homeNow = HomeScreenStateStore.current
                    if (!LiveTickPolicy.shouldTickNow(
                            mode = activeCfg.effectiveUpdateMode,
                            isScreenInteractive = screenOn,
                            isPowerSave = powerSaveOn,
                            pauseOnBatterySaver = activeCfg.pauseLiveOnBatterySaver,
                            hasActiveWidgets = currentHasWidgets,
                            isHomeVisible = homeNow.effectiveHomeVisible,
                            pauseInApps = activeCfg.pauseInApps,
                            isKeyguardLocked = lockedNow
                        )
                    ) {
                        WidgetLiveState.markPaused(
                            screenOff = !screenOn,
                            batterySaver = powerSaveOn && activeCfg.pauseLiveOnBatterySaver,
                            inApp = homeNow.isPausedInApp
                        )
                        break
                    }

                    val liveNeeds = repository.dispatcher.inspectActiveLiveNeeds(activeBundles, activeCfg)
                    WidgetLiveState.markCounts(liveNeeds.secondCount, liveNeeds.vitalCount)

                    val mediaPlaying = if (liveNeeds.hasMediaPosWidgets) {
                        MediaStateStore.readSnapshot(applicationContext).isPlaying
                    } else {
                        false
                    }
                    val needsOneSecondCadence = liveNeeds.hasSecondWidgets || mediaPlaying

                    if (!needsOneSecondCadence && !liveNeeds.hasVitalWidgets) {
                        break
                    }

                    if (doImmediateFirst) {
                        doImmediateFirst = false
                    } else {
                        val delayMs = if (needsOneSecondCadence) {
                            LiveTickPolicy.computeAlignedSecondDelayMs(System.currentTimeMillis())
                        } else {
                            VITALS_POLL_INTERVAL_MS
                        }
                        delay(delayMs)
                    }

                    // Re-verify screen, lockscreen, and home visibility right after wake so leaving home never fires a stray frame
                    val wakeScreenOn = pm?.isInteractive ?: true
                    val wakeLocked = km?.isKeyguardLocked ?: false
                    val wakeHome = HomeScreenStateStore.current
                    if (!wakeScreenOn || (activeCfg.pauseInApps && (wakeLocked || !wakeHome.effectiveHomeVisible))) {
                        WidgetLiveState.markPaused(
                            screenOff = !wakeScreenOn,
                            batterySaver = (pm?.isPowerSaveMode == true) && activeCfg.pauseLiveOnBatterySaver,
                            inApp = wakeHome.isPausedInApp
                        )
                        break
                    }

                    tickCount++
                    val tickVitals = !needsOneSecondCadence || (tickCount % 2L == 0L)
                    if (tickVitals && liveNeeds.hasPrivilegedVitalWidgets) {
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastPrivilegedRefreshMs >= PRIVILEGED_POLL_INTERVAL_MS) {
                            lastPrivilegedRefreshMs = nowMs
                            runCatching {
                                PrivilegedStateStore.refreshIfStale(
                                    applicationContext,
                                    maxAgeMs = PRIVILEGED_POLL_INTERVAL_MS
                                )
                            }
                        }
                    }

                    val snap = repository.tokenResolver.captureSnapshot(
                        toggleStates = activeCfg.toggleStates,
                        cycleStates = activeCfg.cycleStates
                    )
                    repository.dispatcher.updateLiveTickInstances(
                        allBundles = activeBundles,
                        config = activeCfg,
                        snapshot = snap,
                        tickSeconds = needsOneSecondCadence,
                        tickVitals = tickVitals
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Live widget tick error: ${t.message}")
                    delay(VITALS_POLL_INTERVAL_MS)
                }
            }
            tickerJob = null
        }
    }

    private fun enterForeground(): Boolean {
        return try {
            ensureNotificationChannel(applicationContext)
            val notification = buildSilentNotification()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (err: SecurityException) {
            val reason = formatFailureReason("SecurityException", err, fromBoot = false)
            Log.e(TAG, "Failed to enter foreground mode: $reason", err)
            WidgetLiveState.markStartRestricted(reason)
            false
        } catch (err: IllegalStateException) {
            val kind = if (isFgsStartNotAllowed(err)) {
                "ForegroundServiceStartNotAllowedException"
            } else {
                "IllegalStateException"
            }
            val reason = formatFailureReason(kind, err, fromBoot = false)
            Log.e(TAG, "Failed to enter foreground mode: $reason", err)
            WidgetLiveState.markStartRestricted(reason)
            false
        }
    }

    private fun buildSilentNotification(): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_live_sync)
            .setContentTitle(getString(R.string.aether_widget_live_notif_title))
            .setContentText(getString(R.string.aether_widget_live_notif_text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
            }
            .build()
    }

    companion object {
        private const val TAG = "AetherWidgetLive"
        const val ACTION_START = "dev.aether.feature.widgets.live.ACTION_START"
        const val ACTION_SYNC = "dev.aether.feature.widgets.live.ACTION_SYNC"
        const val ACTION_STOP = "dev.aether.feature.widgets.live.ACTION_STOP"
        const val CHANNEL_ID = "aether_widget_live_silent"
        private const val NOTIFICATION_ID = 4108
        private const val VITALS_POLL_INTERVAL_MS = 2_000L
        private const val PRIVILEGED_POLL_INTERVAL_MS = 8_000L
        private const val FALLBACK_HOME_POLL_INTERVAL_MS = 2_000L

        @Volatile
        private var activeRef: WeakReference<WidgetLiveService>? = null

        fun ensureNotificationChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.aether_widget_live_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = context.getString(R.string.aether_widget_live_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            nm.createNotificationChannel(channel)
        }

        fun start(context: Context, fromBoot: Boolean = false): Boolean {
            val appContext = context.applicationContext
            val existing = activeRef?.get()
            if (existing != null) {
                existing.refreshStateAndReschedule(reloadFromDisk = true, immediateCatchUp = false)
                return true
            }
            val intent = Intent(appContext, WidgetLiveService::class.java).apply {
                action = ACTION_START
            }
            return try {
                ensureNotificationChannel(appContext)
                ContextCompat.startForegroundService(appContext, intent)
                true
            } catch (err: SecurityException) {
                val reason = formatFailureReason("SecurityException", err, fromBoot)
                Log.w(TAG, "Unable to start WidgetLiveService: $reason", err)
                WidgetLiveState.markStartRestricted(reason)
                false
            } catch (err: IllegalStateException) {
                val kind = if (isFgsStartNotAllowed(err)) {
                    "ForegroundServiceStartNotAllowedException"
                } else {
                    "IllegalStateException"
                }
                val reason = formatFailureReason(kind, err, fromBoot)
                Log.w(TAG, "Unable to start WidgetLiveService: $reason", err)
                WidgetLiveState.markStartRestricted(reason)
                false
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            activeRef?.get()?.let { svc ->
                svc.stopAllJobs()
            }
            runCatching {
                appContext.stopService(Intent(appContext, WidgetLiveService::class.java))
            }
            WidgetLiveState.markRunning(false)
        }

        fun onScreenStateChanged(isInteractive: Boolean) {
            val svc = activeRef?.get() ?: return
            if (!isInteractive) {
                svc.stopAllJobs()
                val pm = svc.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val pauseSaver = svc.cachedConfig?.pauseLiveOnBatterySaver ?: true
                WidgetLiveState.markPaused(
                    screenOff = true,
                    batterySaver = (pm?.isPowerSaveMode == true) && pauseSaver,
                    inApp = HomeScreenStateStore.current.isPausedInApp
                )
            } else {
                svc.refreshStateAndReschedule(reloadFromDisk = false, immediateCatchUp = true)
            }
        }

        fun onPowerSaveChanged(isPowerSave: Boolean) {
            val svc = activeRef?.get() ?: return
            val cfg = svc.cachedConfig
            if (isPowerSave && (cfg?.pauseLiveOnBatterySaver != false)) {
                svc.stopTicker()
                val pm = svc.getSystemService(Context.POWER_SERVICE) as? PowerManager
                WidgetLiveState.markPaused(
                    screenOff = pm?.isInteractive == false,
                    batterySaver = true,
                    inApp = HomeScreenStateStore.current.isPausedInApp
                )
            } else {
                svc.refreshStateAndReschedule(reloadFromDisk = false, immediateCatchUp = false)
            }
        }

        fun notifyConfigOrBundlesChanged() {
            activeRef?.get()?.refreshStateAndReschedule(reloadFromDisk = true, immediateCatchUp = false)
        }

        fun notifyMediaStateChanged() {
            activeRef?.get()?.refreshStateAndReschedule(reloadFromDisk = false, immediateCatchUp = false)
        }

        private fun isFgsStartNotAllowed(err: Throwable): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                err is ForegroundServiceStartNotAllowedException

        private fun formatFailureReason(kind: String, err: Throwable, fromBoot: Boolean): String {
            val origin = if (fromBoot) "boot" else "start"
            val detail = err.message?.trim()?.takeIf { it.isNotEmpty() }
            return if (detail != null) "$origin $kind: $detail" else "$origin $kind"
        }
    }
}
