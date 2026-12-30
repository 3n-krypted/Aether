package dev.aether.feature.widgets.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

class AetherMediaListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var mediaDebounceJob: Job? = null
    @Volatile private var nonMediaDebounceJob: Job? = null
    private var mediaSessionManager: MediaSessionManager? = null
    private val attachedControllers = CopyOnWriteArrayList<MediaController>()

    private val repository: WidgetRepository by lazy {
        WidgetRepository(
            applicationContext,
            AppDirectories(applicationContext),
            PreferencesStore(applicationContext)
        )
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            syncAndScheduleRefresh(debounceMs = 90L)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            syncAndScheduleRefresh(debounceMs = 35L)
        }

        override fun onSessionDestroyed() {
            rebindActiveSessions()
            syncAndScheduleRefresh()
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachControllers(controllers.orEmpty())
            syncAndScheduleRefresh()
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeRef = WeakReference(this)
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        mediaSessionManager = manager
        val component = ComponentName(applicationContext, AetherMediaListenerService::class.java)
        runCatching {
            manager?.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
        }
        scanActiveMediaNotifications()
        updateNotificationStats()
        rebindActiveSessions()
        syncAndScheduleRefresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notif = sbn?.notification ?: return
        if (isMediaNotification(notif)) {
            cacheNotificationMediaMeta(sbn.packageName, notif)
            cacheNotificationLargeIcon(sbn.packageName, notif)
            rebindActiveSessions()
            syncAndScheduleRefresh()
        } else {
            updateNotificationStats()
            scheduleNonMediaRefresh()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        val notif = sbn?.notification ?: return
        if (isMediaNotification(notif)) {
            MediaStateStore.clearNotificationMediaMeta(sbn.packageName)
            rebindActiveSessions()
            syncAndScheduleRefresh()
        } else {
            updateNotificationStats()
            scheduleNonMediaRefresh()
        }
    }

    override fun onListenerDisconnected() {
        if (activeRef?.get() === this) activeRef = null
        detachAllControllers()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (activeRef?.get() === this) activeRef = null
        detachAllControllers()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isMediaNotification(notif: Notification): Boolean {
        val extras = notif.extras
        val hasSessionToken = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
        return hasSessionToken || notif.category == Notification.CATEGORY_TRANSPORT
    }

    private fun updateNotificationStats() {
        serviceScope.launch {
            runCatching {
                val active = activeNotifications ?: return@launch
                val filtered = active.filter { sbn ->
                    val n = sbn.notification ?: return@filter false
                    if (isMediaNotification(n)) return@filter false
                    if (sbn.isOngoing) return@filter false
                    if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return@filter false
                    if (sbn.packageName == applicationContext.packageName) return@filter false
                    true
                }.sortedByDescending { it.postTime }

                val latest = filtered.firstOrNull()
                val latestTitle = latest?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)
                    ?.toString().orEmpty().trim()
                val latestApp = latest?.packageName?.let { pkg ->
                    runCatching {
                        val info = applicationContext.packageManager.getApplicationInfo(pkg, 0)
                        applicationContext.packageManager.getApplicationLabel(info).toString()
                    }.getOrDefault(pkg)
                }.orEmpty()

                MediaStateStore.saveNotificationSnapshot(
                    applicationContext,
                    NotificationSnapshot(
                        count = filtered.size,
                        latestTitle = latestTitle,
                        latestApp = latestApp
                    )
                )
            }
        }
    }

    private fun scheduleNonMediaRefresh() {
        nonMediaDebounceJob?.cancel()
        nonMediaDebounceJob = serviceScope.launch {
            delay(400L)
            repository.refreshAllWidgets()
        }
    }

    private fun scanActiveMediaNotifications() {
        runCatching {
            val active = activeNotifications ?: return
            for (sbn in active) {
                val notif = sbn.notification ?: continue
                if (isMediaNotification(notif)) {
                    cacheNotificationMediaMeta(sbn.packageName, notif)
                    cacheNotificationLargeIcon(sbn.packageName, notif)
                }
            }
        }
    }

    private fun cacheNotificationMediaMeta(packageName: String, notif: Notification) {
        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val album = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        MediaStateStore.updateNotificationMediaMeta(packageName, title, artist, album)
    }

    private fun cacheNotificationLargeIcon(packageName: String, notif: Notification) {
        serviceScope.launch {
            val icon = notif.getLargeIcon() ?: return@launch
            val drawable = runCatching { icon.loadDrawable(applicationContext) }.getOrNull() ?: return@launch
            val bmp = when (drawable) {
                is BitmapDrawable -> drawable.bitmap
                else -> {
                    val w = drawable.intrinsicWidth.coerceIn(64, 420)
                    val h = drawable.intrinsicHeight.coerceIn(64, 420)
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { created ->
                        val canvas = Canvas(created)
                        drawable.setBounds(0, 0, w, h)
                        drawable.draw(canvas)
                    }
                }
            }
            if (bmp != null && !bmp.isRecycled) {
                MediaStateStore.updateNotificationArt(applicationContext, packageName, bmp)
                syncAndScheduleRefresh(debounceMs = 60L)
            }
        }
    }

    private fun queryFreshControllers(): List<MediaController> {
        val manager = mediaSessionManager
            ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)?.also {
                mediaSessionManager = it
            }
            ?: return emptyList()
        val component = ComponentName(applicationContext, AetherMediaListenerService::class.java)
        return runCatching { manager.getActiveSessions(component) }.getOrNull().orEmpty()
    }

    private fun rebindActiveSessions() {
        val controllers = queryFreshControllers()
        attachControllers(controllers)
    }

    private fun attachControllers(controllers: List<MediaController>) {
        detachAllControllers()
        for (c in controllers) {
            runCatching {
                c.registerCallback(controllerCallback)
                attachedControllers.add(c)
            }
        }
    }

    private fun detachAllControllers() {
        for (c in attachedControllers) {
            runCatching { c.unregisterCallback(controllerCallback) }
        }
        attachedControllers.clear()
    }

    private fun syncAndScheduleRefresh(debounceMs: Long = 100L) {
        mediaDebounceJob?.cancel()
        mediaDebounceJob = serviceScope.launch {
            val attached = attachedControllers.toList()
            val best = MediaStateStore.pickBestController(attached)
                ?: MediaStateStore.pickBestController(queryFreshControllers())
            MediaStateStore.updateFromController(applicationContext, best)
            if (debounceMs > 0L) delay(debounceMs)
            repository.refreshMediaWidgets()
            dev.aether.feature.widgets.provider.WidgetLiveService.notifyMediaStateChanged()
        }
    }

    companion object {
        @Volatile
        private var activeRef: WeakReference<AetherMediaListenerService>? = null

        fun triggerSync(context: Context) {
            val svc = activeRef?.get()
            if (svc != null) {
                svc.serviceScope.launch {
                    svc.rebindActiveSessions()
                    svc.syncAndScheduleRefresh(debounceMs = 0L)
                }
            } else {
                MediaStateStore.requestRebindIfEnabled(context.applicationContext)
            }
        }
    }
}
