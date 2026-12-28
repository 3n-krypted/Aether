package dev.aether.feature.widgets.provider

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.engine.HomeScreenStateStore
import dev.aether.feature.widgets.engine.LiveTickPolicy
import dev.aether.feature.widgets.engine.PrivilegedStateStore
import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.engine.TorchStateStore
import dev.aether.feature.widgets.media.AetherMediaListenerService
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetUpdateMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = WidgetRepository(
            applicationContext,
            AppDirectories(applicationContext),
            PreferencesStore(applicationContext)
        )
        val cfg = repo.config.first()
        repo.refreshAllWidgets(cfg)
        WidgetUpdateScheduler.syncUpdateEngine(applicationContext, cfg, repo.dispatcher.hasAnyActiveWidgets())
        return Result.success()
    }
}

object WidgetUpdateScheduler {

    private const val WORK_NAME = "aether_widget_periodic_refresh"
    private const val CLOCK_ALARM_REQUEST_CODE = 40917
    internal const val EVENT_COALESCE_WINDOW_MS = 300L
    private val tickRegistered = AtomicBoolean(false)
    private val dirtyLock = Any()
    private val dirtyKinds = LinkedHashSet<RefreshKind>()
    @Volatile private var lastBatteryKey = ""
    @Volatile private var lastMinuteBucket = -1L
    @Volatile private var cachedPauseInApps = true
    @Volatile private var activeCoalescer: EventBurstCoalescer<RefreshKind>? = null
    @Volatile private var activeAppContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal enum class RefreshKind {
        BATTERY,
        CONNECTIVITY,
        MEDIA,
        CALENDAR,
        NOTIFICATIONS,
        MINUTE,
        ALL
    }

    internal data class CoalescedRefreshPlan(
        val runAll: Boolean,
        val runConnectivity: Boolean,
        val runMedia: Boolean,
        val runBattery: Boolean = false,
        val runCalendar: Boolean = false,
        val runNotifications: Boolean = false,
        val runMinute: Boolean = false
    )

    internal fun resolveCoalescedRefreshPlan(events: Set<RefreshKind>): CoalescedRefreshPlan {
        if (RefreshKind.ALL in events) {
            return CoalescedRefreshPlan(runAll = true, runConnectivity = false, runMedia = false)
        }
        return CoalescedRefreshPlan(
            runAll = false,
            runConnectivity = RefreshKind.CONNECTIVITY in events,
            runMedia = RefreshKind.MEDIA in events,
            runBattery = RefreshKind.BATTERY in events,
            runCalendar = RefreshKind.CALENDAR in events,
            runNotifications = RefreshKind.NOTIFICATIONS in events,
            runMinute = RefreshKind.MINUTE in events
        )
    }

    /**
     * Fixed-window event burst coalescer with zero idle coroutines/polling.
     * The first event opens a single [windowMs] timer; subsequent events within that window
     * merge into the pending batch and flush together once without starving sustained bursts.
     */
    internal class EventBurstCoalescer<T>(
        private val scope: CoroutineScope,
        private val windowMs: Long = EVENT_COALESCE_WINDOW_MS,
        private val delayFn: suspend (Long) -> Unit = { delay(it) },
        private val onFlush: suspend (Set<T>) -> Unit
    ) {
        private val lock = Any()
        private val pending = LinkedHashSet<T>()
        private var scheduled = false

        fun submit(event: T) {
            val shouldSchedule = synchronized(lock) {
                pending.add(event)
                if (scheduled) {
                    false
                } else {
                    scheduled = true
                    true
                }
            }
            if (!shouldSchedule) return

            scope.launch {
                try {
                    if (windowMs > 0L) {
                        delayFn(windowMs)
                    }
                    val batch = synchronized(lock) {
                        if (pending.isEmpty()) {
                            scheduled = false
                            emptySet()
                        } else {
                            val snapshot = LinkedHashSet(pending)
                            pending.clear()
                            scheduled = false
                            snapshot
                        }
                    }
                    if (batch.isNotEmpty()) {
                        onFlush(batch)
                    }
                } catch (e: CancellationException) {
                    synchronized(lock) {
                        pending.clear()
                        scheduled = false
                    }
                    throw e
                } catch (t: Throwable) {
                    synchronized(lock) {
                        scheduled = false
                    }
                    throw t
                }
            }
        }
    }

    fun ensurePeriodicWork(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val pkgUri = Uri.parse("package:${context.packageName}")
        val exactIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(exactIntent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallback) }
        }
    }

    fun syncMinuteAlarm(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildClockTickPendingIntent(appContext)

        if (!enabled) {
            runCatching { alarmManager.cancel(pi) }
            return
        }

        val now = System.currentTimeMillis()
        val nextMinuteMs = ((now / 60_000L) + 1L) * 60_000L + 150L
        val canExact = canScheduleExactAlarms(appContext)

        runCatching {
            if (canExact) {
                alarmManager.setExact(AlarmManager.RTC, nextMinuteMs, pi)
            } else {
                alarmManager.setWindow(AlarmManager.RTC, nextMinuteMs, 15_000L, pi)
            }
        }.onFailure {
            runCatching { alarmManager.set(AlarmManager.RTC, nextMinuteMs, pi) }
        }
    }

    fun syncUpdateEngine(
        context: Context,
        config: WidgetEngineConfig,
        hasActiveWidgets: Boolean,
        fromBoot: Boolean = false
    ) {
        val mode = config.effectiveUpdateMode
        cachedPauseInApps = config.pauseInApps
        HomeScreenStateStore.setPauseInAppsEnabled(config.pauseInApps)
        val monitoringActive = mode != WidgetUpdateMode.OFF && hasActiveWidgets && config.pauseInApps
        HomeScreenStateStore.setMonitoringActive(monitoringActive)
        if (mode == WidgetUpdateMode.OFF || !hasActiveWidgets) {
            synchronized(dirtyLock) { dirtyKinds.clear() }
        }
        syncMinuteAlarm(context, mode != WidgetUpdateMode.OFF && hasActiveWidgets)
        if (LiveTickPolicy.shouldRunLiveService(mode, hasActiveWidgets)) {
            WidgetLiveService.start(context, fromBoot = fromBoot)
        } else {
            WidgetLiveService.stop(context)
        }
    }

    internal fun tryClaimMinuteTick(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        synchronized(dirtyLock) {
            if (!LiveTickPolicy.shouldRunMinuteTick(nowEpochMs, lastMinuteBucket)) return false
            lastMinuteBucket = nowEpochMs / 60_000L
            return true
        }
    }

    private fun canDeliverNow(appContext: Context, pauseInApps: Boolean = cachedPauseInApps): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive ?: true
        val locked = km?.isKeyguardLocked ?: false
        return LiveTickPolicy.shouldDeliverEventNow(
            isScreenInteractive = interactive,
            isKeyguardLocked = locked,
            isHomeVisible = HomeScreenStateStore.current.effectiveHomeVisible,
            pauseInApps = pauseInApps
        )
    }

    private fun submitOrDefer(kind: RefreshKind) {
        val appContext = activeAppContext
        val coalescer = activeCoalescer
        if (appContext == null || coalescer == null) return
        if (canDeliverNow(appContext)) {
            coalescer.submit(kind)
        } else {
            synchronized(dirtyLock) {
                dirtyKinds.add(kind)
            }
        }
    }

    internal fun flushDirtyIfAllowed(forceMinuteCheck: Boolean = false) {
        val appContext = activeAppContext ?: return
        val coalescer = activeCoalescer ?: return
        if (!canDeliverNow(appContext)) return
        val batch = synchronized(dirtyLock) {
            val out = LinkedHashSet(dirtyKinds)
            dirtyKinds.clear()
            if (forceMinuteCheck && LiveTickPolicy.shouldRunMinuteTick(System.currentTimeMillis(), lastMinuteBucket)) {
                out.add(RefreshKind.MINUTE)
            }
            out
        }
        for (kind in batch) {
            coalescer.submit(kind)
        }
    }

    suspend fun handleMinuteTick(
        appContext: Context,
        repository: WidgetRepository,
        config: WidgetEngineConfig
    ) {
        val nowMs = System.currentTimeMillis()
        if (!canDeliverNow(appContext, config.pauseInApps)) {
            synchronized(dirtyLock) { dirtyKinds.add(RefreshKind.MINUTE) }
            return
        }
        if (!tryClaimMinuteTick(nowMs)) return
        repository.refreshMinuteTickWidgets(config)
    }

    fun registerScreenOnTickReceiver(context: Context, repository: WidgetRepository) {
        if (!tickRegistered.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        activeAppContext = appContext
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = scope,
            windowMs = EVENT_COALESCE_WINDOW_MS
        ) { events ->
            runCatching {
                val cfg = repository.config.first()
                cachedPauseInApps = cfg.pauseInApps
                val hasWidgets = repository.dispatcher.hasAnyActiveWidgets()
                val plan = resolveCoalescedRefreshPlan(events)
                if (plan.runAll) {
                    val hasBindings = cfg.slotBindings.isNotEmpty() || cfg.instanceBindings.isNotEmpty()
                    if (cfg.effectiveUpdateMode != WidgetUpdateMode.OFF && (hasWidgets || hasBindings)) {
                        if (canDeliverNow(appContext, cfg.pauseInApps)) {
                            synchronized(dirtyLock) { lastMinuteBucket = System.currentTimeMillis() / 60_000L }
                            repository.refreshAllWidgets(cfg)
                        } else {
                            synchronized(dirtyLock) { dirtyKinds.add(RefreshKind.ALL) }
                        }
                        syncUpdateEngine(appContext, cfg, hasWidgets)
                    } else {
                        syncUpdateEngine(appContext, cfg, false)
                    }
                    return@runCatching
                }
                if (!hasWidgets || cfg.effectiveUpdateMode == WidgetUpdateMode.OFF) return@runCatching
                if (!canDeliverNow(appContext, cfg.pauseInApps)) {
                    synchronized(dirtyLock) { dirtyKinds.addAll(events) }
                    return@runCatching
                }
                if (plan.runBattery) {
                    repository.refreshCategoryWidgets(RemoteViewsDispatcher.WidgetEventCategory.BATTERY, cfg)
                }
                if (plan.runConnectivity) {
                    repository.refreshConnectivityWidgets(cfg)
                }
                if (plan.runMedia) {
                    repository.refreshMediaWidgets(cfg, bypassOptimisticHold = false)
                }
                if (plan.runCalendar) {
                    repository.refreshCategoryWidgets(RemoteViewsDispatcher.WidgetEventCategory.CALENDAR, cfg)
                }
                if (plan.runNotifications) {
                    repository.refreshCategoryWidgets(RemoteViewsDispatcher.WidgetEventCategory.NOTIFICATIONS, cfg)
                }
                if (plan.runMinute && tryClaimMinuteTick()) {
                    repository.refreshMinuteTickWidgets(cfg)
                }
            }
        }
        activeCoalescer = coalescer

        HomeScreenStateStore.addListener { snap, resumedToHome ->
            WidgetLiveState.markHomeState(
                pausedInApp = snap.isPausedInApp,
                signalSource = snap.signalSource
            )
            if (resumedToHome) {
                flushDirtyIfAllowed(forceMinuteCheck = true)
            }
        }
        val initialHomeSnap = HomeScreenStateStore.current
        WidgetLiveState.markHomeState(
            pausedInApp = initialHomeSnap.isPausedInApp,
            signalSource = initialHomeSnap.signalSource
        )

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (val action = intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        val locked = keyguardManager?.isKeyguardLocked ?: true
                        HomeScreenStateStore.updateKeyguardAndInteractive(
                            isInteractive = false,
                            keyguardLocked = locked
                        )
                        WidgetLiveService.onScreenStateChanged(isInteractive = false)
                        return
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        val locked = keyguardManager?.isKeyguardLocked ?: false
                        HomeScreenStateStore.updateKeyguardAndInteractive(
                            isInteractive = true,
                            keyguardLocked = locked
                        )
                        if (!locked) {
                            WidgetLiveService.onScreenStateChanged(isInteractive = true)
                            AetherMediaListenerService.triggerSync(appContext)
                            flushDirtyIfAllowed(forceMinuteCheck = true)
                        }
                        return
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        HomeScreenStateStore.updateKeyguardAndInteractive(
                            isInteractive = true,
                            keyguardLocked = false
                        )
                        WidgetLiveService.onScreenStateChanged(isInteractive = true)
                        AetherMediaListenerService.triggerSync(appContext)
                        flushDirtyIfAllowed(forceMinuteCheck = true)
                        return
                    }

                    Intent.ACTION_TIME_TICK -> {
                        submitOrDefer(RefreshKind.MINUTE)
                        return
                    }

                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                        val tempWhole = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) / 10
                        val key = "$level|$status|$plugged|$tempWhole"
                        if (key == lastBatteryKey) return
                        lastBatteryKey = key
                        submitOrDefer(RefreshKind.BATTERY)
                        return
                    }

                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        val isSaver = powerManager?.isPowerSaveMode == true
                        WidgetLiveService.onPowerSaveChanged(isSaver)
                        submitOrDefer(RefreshKind.BATTERY)
                        submitOrDefer(RefreshKind.CONNECTIVITY)
                        return
                    }

                    Intent.ACTION_AIRPLANE_MODE_CHANGED,
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                        submitOrDefer(RefreshKind.CONNECTIVITY)
                        return
                    }

                    NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
                    BluetoothDevice.ACTION_ACL_CONNECTED,
                    BluetoothDevice.ACTION_ACL_DISCONNECTED,
                    BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                    NfcAdapter.ACTION_ADAPTER_STATE_CHANGED -> {
                        PrivilegedStateStore.invalidate()
                        submitOrDefer(RefreshKind.CONNECTIVITY)
                        return
                    }

                    AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> {
                        submitOrDefer(RefreshKind.CALENDAR)
                        return
                    }

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                        if (state != BluetoothAdapter.STATE_ON && state != BluetoothAdapter.STATE_OFF) return
                        PrivilegedStateStore.invalidate()
                        submitOrDefer(RefreshKind.CONNECTIVITY)
                        return
                    }

                    WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                        if (state != WifiManager.WIFI_STATE_ENABLED && state != WifiManager.WIFI_STATE_DISABLED) return
                        submitOrDefer(RefreshKind.CONNECTIVITY)
                        return
                    }

                    "android.media.VOLUME_CHANGED_ACTION" -> {
                        val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                        if (streamType == -1 ||
                            streamType == AudioManager.STREAM_MUSIC ||
                            streamType == AudioManager.STREAM_RING ||
                            streamType == AudioManager.STREAM_ALARM
                        ) {
                            submitOrDefer(RefreshKind.MEDIA)
                        }
                        return
                    }

                    Intent.ACTION_CONFIGURATION_CHANGED -> {
                        submitOrDefer(RefreshKind.ALL)
                        return
                    }

                    else -> {
                        // TIME_CHANGED, TIMEZONE_CHANGED, DATE_CHANGED, POWER_CONNECTED/DISCONNECTED
                        if (action == Intent.ACTION_POWER_CONNECTED || action == Intent.ACTION_POWER_DISCONNECTED) {
                            submitOrDefer(RefreshKind.BATTERY)
                        } else {
                            submitOrDefer(RefreshKind.ALL)
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        // Audit (Android 14–17): All actions above are framework protected system broadcasts.
        // RECEIVER_NOT_EXPORTED satisfies explicit-export rules while blocking spoofed broadcasts.
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val mainHandler = Handler(Looper.getMainLooper())
        val connectivityObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                submitOrDefer(RefreshKind.CONNECTIVITY)
            }
        }
        val calendarObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                submitOrDefer(RefreshKind.CALENDAR)
            }
        }
        val cr = appContext.contentResolver
        listOf(
            "wifi_on",
            Settings.Global.BLUETOOTH_ON,
            "mobile_data",
            "zen_mode",
            Settings.Global.AIRPLANE_MODE_ON,
            "low_power"
        ).forEach { key ->
            runCatching {
                cr.registerContentObserver(Settings.Global.getUriFor(key), false, connectivityObserver)
            }
        }
        listOf(
            Settings.System.SCREEN_BRIGHTNESS,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.ACCELEROMETER_ROTATION,
            "peak_refresh_rate"
        ).forEach { key ->
            runCatching {
                cr.registerContentObserver(Settings.System.getUriFor(key), false, connectivityObserver)
            }
        }
        runCatching {
            cr.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.LOCATION_MODE), false, connectivityObserver)
        }
        if (ContextCompat.checkSelfPermission(appContext, android.Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            runCatching {
                cr.registerContentObserver(CalendarContract.CONTENT_URI, true, calendarObserver)
            }
        }

        // Torch changes from Control Center / Quick Settings update flashlight widgets immediately
        TorchStateStore.onTorchChanged = {
            submitOrDefer(RefreshKind.CONNECTIVITY)
        }

        // React to Wi-Fi / cellular connect & disconnect transitions without polling
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    submitOrDefer(RefreshKind.CONNECTIVITY)
                }

                override fun onLost(network: Network) {
                    submitOrDefer(RefreshKind.CONNECTIVITY)
                }
            })
        }

        // Arm initial minute sync / real-time service if widgets are already placed
        scope.launch {
            val cfg = repository.config.first()
            syncUpdateEngine(appContext, cfg, repository.dispatcher.hasAnyActiveWidgets())
        }
    }

    private fun buildClockTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_CLOCK_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            CLOCK_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
