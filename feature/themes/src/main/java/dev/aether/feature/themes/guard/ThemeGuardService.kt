package dev.aether.feature.themes.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.aether.feature.themes.R
import java.util.concurrent.atomic.AtomicBoolean

class ThemeGuardService : Service() {

    private val receiverRegistered = AtomicBoolean(false)

    private val revertInterceptReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            if (action == ACTION_CHECK_TIME_UP) {
                if (isOrderedBroadcast) {
                    runCatching { abortBroadcast() }
                }
                Log.i(TAG, "Intercepted and aborted $action (ordered=$isOrderedBroadcast)")
                ThemeGuardState.recordBlocked(applicationContext, action)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        enterForeground()
        registerGuardReceiver()
        ThemeGuardState.setServiceConnected(applicationContext, true)
        Log.i(TAG, "Aether Theme Guard foreground service started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            unregisterGuardReceiver()
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        enterForeground()
        registerGuardReceiver()
        ThemeGuardState.setServiceConnected(applicationContext, true)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterGuardReceiver()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        ThemeGuardState.setServiceConnected(applicationContext, false)
        Log.i(TAG, "Aether Theme Guard foreground service stopped")
        super.onDestroy()
    }

    private fun enterForeground() {
        ensureNotificationChannel(applicationContext)
        val notification = buildSilentNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure { err ->
            Log.e(TAG, "Failed to enter foreground mode", err)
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
            .setSmallIcon(R.drawable.ic_theme_guard_shield)
            .setContentTitle(getString(R.string.aether_theme_guard_notif_title))
            .setContentText(getString(R.string.aether_theme_guard_notif_text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .apply {
                if (contentIntent != null) {
                    setContentIntent(contentIntent)
                }
            }
            .build()
    }

    private fun registerGuardReceiver() {
        if (!receiverRegistered.compareAndSet(false, true)) return
        val filter = IntentFilter().apply {
            priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1
            addAction(ACTION_CHECK_TIME_UP)
        }
        runCatching {
            ContextCompat.registerReceiver(
                applicationContext,
                revertInterceptReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure { err ->
            receiverRegistered.set(false)
            Log.e(TAG, "Failed to register CHECK_TIME_UP interceptor", err)
        }
    }

    private fun unregisterGuardReceiver() {
        if (!receiverRegistered.compareAndSet(true, false)) return
        runCatching {
            applicationContext.unregisterReceiver(revertInterceptReceiver)
        }
    }

    companion object {
        private const val TAG = "AetherThemeGuard"
        const val ACTION_CHECK_TIME_UP = "miui.intent.action.CHECK_TIME_UP"
        const val ACTION_START = "dev.aether.feature.themes.guard.ACTION_START"
        const val ACTION_STOP = "dev.aether.feature.themes.guard.ACTION_STOP"
        const val CHANNEL_ID = "aether_theme_guard_silent"
        private const val NOTIFICATION_ID = 4107

        fun ensureNotificationChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.aether_theme_guard_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = context.getString(R.string.aether_theme_guard_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            nm.createNotificationChannel(channel)
        }

        fun start(context: Context): Boolean {
            val appContext = context.applicationContext
            ensureNotificationChannel(appContext)
            val intent = Intent(appContext, ThemeGuardService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                ContextCompat.startForegroundService(appContext, intent)
                true
            }.onFailure { err ->
                Log.w(TAG, "Unable to start ThemeGuardService: ${err.message}")
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                appContext.stopService(Intent(appContext, ThemeGuardService::class.java))
            }
        }
    }
}
