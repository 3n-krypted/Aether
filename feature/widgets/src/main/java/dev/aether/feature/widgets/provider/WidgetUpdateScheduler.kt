package dev.aether.feature.widgets.provider

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    private val tickRegistered = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val action = intent.action
                val interactive = powerManager?.isInteractive ?: true
                if (!interactive && action == Intent.ACTION_TIME_TICK) return
                if (interactive && (action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT)) {
                    AetherMediaListenerService.triggerSync(appContext)
                }

                scope.launch {
                    val cfg = repository.config.first()
                    val hasWidgets = repository.dispatcher.hasAnyActiveWidgets()
                    val hasBindings = cfg.slotBindings.isNotEmpty() || cfg.instanceBindings.isNotEmpty()
                    if (cfg.liveTickEnabled && (hasWidgets || hasBindings)) {
                        repository.refreshAllWidgets(cfg)
                        syncMinuteAlarm(appContext, hasWidgets)
                    } else {
                        syncMinuteAlarm(appContext, false)
                    }
                }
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
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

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
