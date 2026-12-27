package dev.aether.feature.widgets.provider

import android.app.AlarmManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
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
import dev.aether.feature.widgets.media.AetherMediaListenerService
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
        WidgetUpdateScheduler.syncMinuteAlarm(applicationContext, cfg.liveTickEnabled && repo.dispatcher.hasAnyActiveWidgets())
        return Result.success()
    }
}

object WidgetUpdateScheduler {

    private const val WORK_NAME = "aether_widget_periodic_refresh"
    private const val CLOCK_ALARM_REQUEST_CODE = 40917
    internal const val EVENT_COALESCE_WINDOW_MS = 300L
    private val tickRegistered = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal enum class RefreshKind {
        CONNECTIVITY,
        MEDIA,
        ALL
    }

    internal data class CoalescedRefreshPlan(
        val runAll: Boolean,
        val runConnectivity: Boolean,
        val runMedia: Boolean
    )

    internal fun resolveCoalescedRefreshPlan(events: Set<RefreshKind>): CoalescedRefreshPlan {
        if (RefreshKind.ALL in events) {
            return CoalescedRefreshPlan(runAll = true, runConnectivity = false, runMedia = false)
        }
        return CoalescedRefreshPlan(
            runAll = false,
            runConnectivity = RefreshKind.CONNECTIVITY in events,
            runMedia = RefreshKind.MEDIA in events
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

    fun registerScreenOnTickReceiver(context: Context, repository: WidgetRepository) {
        if (!tickRegistered.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = scope,
            windowMs = EVENT_COALESCE_WINDOW_MS
        ) { events ->
            runCatching {
                val plan = resolveCoalescedRefreshPlan(events)
                if (plan.runAll) {
                    val cfg = repository.config.first()
                    val hasWidgets = repository.dispatcher.hasAnyActiveWidgets()
                    val hasBindings = cfg.slotBindings.isNotEmpty() || cfg.instanceBindings.isNotEmpty()
                    if (cfg.liveTickEnabled && (hasWidgets || hasBindings)) {
                        repository.refreshAllWidgets(cfg)
                        syncMinuteAlarm(appContext, hasWidgets)
                    } else {
                        syncMinuteAlarm(appContext, false)
                    }
                    return@runCatching
                }
                if (!repository.dispatcher.hasAnyActiveWidgets()) return@runCatching
                if (plan.runConnectivity) {
                    repository.refreshConnectivityWidgets()
                }
                if (plan.runMedia) {
                    repository.refreshMediaWidgets(bypassOptimisticHold = false)
                }
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val action = intent.action
                val isConnectivityBroadcast = action == BluetoothAdapter.ACTION_STATE_CHANGED ||
                    action == WifiManager.WIFI_STATE_CHANGED_ACTION
                if (isConnectivityBroadcast) {
                    if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                        if (state != BluetoothAdapter.STATE_ON && state != BluetoothAdapter.STATE_OFF) return
                    } else if (action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
                        val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                        if (state != WifiManager.WIFI_STATE_ENABLED && state != WifiManager.WIFI_STATE_DISABLED) return
                    }
                    coalescer.submit(RefreshKind.CONNECTIVITY)
                    return
                }

                if (action == "android.media.VOLUME_CHANGED_ACTION") {
                    val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm?.isInteractive == false) return
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == -1 ||
                        streamType == android.media.AudioManager.STREAM_MUSIC ||
                        streamType == android.media.AudioManager.STREAM_RING ||
                        streamType == android.media.AudioManager.STREAM_ALARM
                    ) {
                        coalescer.submit(RefreshKind.MEDIA)
                    }
                    return
                }

                val interactive = powerManager?.isInteractive ?: true
                if (!interactive && action == Intent.ACTION_TIME_TICK) return
                if (interactive && (action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT)) {
                    AetherMediaListenerService.triggerSync(appContext)
                }

                coalescer.submit(RefreshKind.ALL)
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        // Audit (Android 14–17): All 11 actions above are framework protected system broadcasts
        // dispatched by core UIDs (SYSTEM_UID / BLUETOOTH_UID). RECEIVER_NOT_EXPORTED satisfies
        // explicit-export rules while blocking spoofed broadcasts from third-party apps.
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Observe Settings.Global toggles so Control Center / Settings changes reflect immediately
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                coalescer.submit(RefreshKind.CONNECTIVITY)
            }
        }
        val cr = appContext.contentResolver
        listOf("wifi_on", Settings.Global.BLUETOOTH_ON, "mobile_data").forEach { key ->
            runCatching {
                cr.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
            }
        }

        // React to Wi-Fi / cellular connect & disconnect transitions without polling
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    coalescer.submit(RefreshKind.CONNECTIVITY)
                }

                override fun onLost(network: Network) {
                    coalescer.submit(RefreshKind.CONNECTIVITY)
                }
            })
        }

        // Arm initial minute sync if widgets are already placed
        scope.launch {
            val cfg = repository.config.first()
            syncMinuteAlarm(appContext, cfg.liveTickEnabled && repository.dispatcher.hasAnyActiveWidgets())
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
