package dev.aether.feature.widgets.media

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import dev.aether.core.storage.AppDirectories
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.roundToInt

data class NotificationMediaFallback(
    val packageName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val updatedAtMs: Long = 0L
)

data class MediaPlaybackSnapshot(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val hasSession: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val packageName: String = "",
    val albumArtPath: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class NotificationSnapshot(
    val count: Int = 0,
    val latestTitle: String = "",
    val latestApp: String = ""
)

object MediaStateStore {

    private const val PREFS_NAME = "aether_media_cache_v1"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ALBUM = "album"
    private const val KEY_PACKAGE = "package"
    private const val KEY_ART_PATH = "art_path"
    private const val KEY_DURATION = "duration"
    private const val KEY_POSITION = "position"
    private const val KEY_NOTIF_COUNT = "notif_count"
    private const val KEY_NOTIF_TITLE = "notif_title"
    private const val KEY_NOTIF_APP = "notif_app"

    private val POPULAR_MEDIA_PACKAGES = listOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.miui.player",
        "com.apple.android.music",
        "com.soundcloud.android",
        "com.amazon.mp3",
        "com.google.android.youtube"
    )

    @Volatile
    private var cached: MediaPlaybackSnapshot = MediaPlaybackSnapshot()

    @Volatile
    private var loadedFromDisk: Boolean = false

    @Volatile
    private var lastArtSignature: String = ""

    @Volatile
    private var lastNotificationArtPath: String? = null

    @Volatile
    private var lastNotificationArtPkg: String = ""

    @Volatile
    private var notificationMediaFallback: NotificationMediaFallback? = null

    @Volatile
    private var lastValidTrackAtMs: Long = 0L

    private val artFileSeq = AtomicLong(1L)

    @Volatile
    private var optimisticPlaying: Boolean? = null

    @Volatile
    private var optimisticUntilElapsedMs: Long = 0L

    // Covers render + 210ms ROI glide + 260ms URI settle + 520ms reconcile; clears early once player confirms.
    private const val OPTIMISTIC_TTL_MS = 1200L

    fun isListenerEnabled(context: Context): Boolean {
        val appContext = context.applicationContext
        val component = ComponentName(appContext, AetherMediaListenerService::class.java)
        val grantedViaNm = runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.isNotificationListenerAccessGranted(component) == true
        }.getOrDefault(false)
        if (grantedViaNm) return true

        return runCatching {
            val flat = Settings.Secure.getString(
                appContext.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            flat.split(':').any { entry ->
                ComponentName.unflattenFromString(entry) == component ||
                    (entry.contains(appContext.packageName) &&
                        entry.contains(AetherMediaListenerService::class.java.simpleName))
            }
        }.getOrDefault(false)
    }

    fun requestRebindIfEnabled(context: Context) {
        val appContext = context.applicationContext
        if (!isListenerEnabled(appContext)) return
        val component = ComponentName(appContext, AetherMediaListenerService::class.java)
        runCatching {
            NotificationListenerService.requestRebind(component)
        }
    }

    fun openListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppDetailsSettings(context: Context) {
        val appContext = context.applicationContext
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", appContext.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    fun updateNotificationMediaMeta(
        packageName: String,
        title: String,
        artist: String,
        album: String
    ) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album.trim()
        if (cleanTitle.isEmpty() && cleanArtist.isEmpty() && cleanAlbum.isEmpty()) return
        notificationMediaFallback = NotificationMediaFallback(
            packageName = packageName,
            title = cleanTitle,
            artist = cleanArtist,
            album = cleanAlbum,
            updatedAtMs = SystemClock.elapsedRealtime()
        )
    }

    fun clearNotificationMediaMeta(packageName: String) {
        if (notificationMediaFallback?.packageName == packageName) {
            notificationMediaFallback = null
        }
        if (lastNotificationArtPkg == packageName) {
            lastNotificationArtPath = null
            lastNotificationArtPkg = ""
        }
    }

    fun updateNotificationArt(context: Context, packageName: String, bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        val appContext = context.applicationContext
        val dir = AppDirectories(appContext).widgetRenders
        val artFile = File(dir, "media_art_notif_${artFileSeq.incrementAndGet()}.png")
        val saved = saveBitmapToFile(bitmap, artFile)
        if (saved != null) {
            pruneOldArtFiles(dir, "media_art_notif_", keepCount = 2)
            lastNotificationArtPath = saved
            lastNotificationArtPkg = packageName
        }
    }

    private fun pruneOldArtFiles(dir: File, prefix: String, keepCount: Int) {
        runCatching {
            dir.listFiles { f -> f.name.startsWith(prefix) && f.name.endsWith(".png") }
                .orEmpty()
                .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
                .drop(keepCount)
                .forEach { it.delete() }
        }
    }

    private fun applyOptimisticOverride(snapshot: MediaPlaybackSnapshot): MediaPlaybackSnapshot {
        val target = optimisticPlaying ?: return snapshot
        val now = SystemClock.elapsedRealtime()
        if (now >= optimisticUntilElapsedMs) {
            optimisticPlaying = null
            return snapshot
        }
        if (snapshot.isPlaying == target) {
            optimisticPlaying = null
            return snapshot
        }
        return snapshot.copy(isPlaying = target, hasSession = snapshot.hasSession || snapshot.title.isNotBlank())
    }

    fun readSnapshot(context: Context): MediaPlaybackSnapshot {
        val appContext = context.applicationContext
        ensureLoadedFromDisk(appContext)

        if (isListenerEnabled(appContext)) {
            val live = queryActiveSession(appContext)
            if (live != null) {
                val effective = applyOptimisticOverride(live)
                cached = effective
                persistToDisk(appContext, live)
                return effective
            }
        }

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioActive = runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
        val fallback = notificationMediaFallback
        val current = cached
        val base = when {
            fallback != null && fallback.title.isNotBlank() && audioActive -> {
                val notifArt = lastNotificationArtPath?.takeIf {
                    lastNotificationArtPkg == fallback.packageName && File(it).exists()
                } ?: current.albumArtPath?.takeIf { current.packageName == fallback.packageName && File(it).exists() }
                MediaPlaybackSnapshot(
                    title = fallback.title,
                    artist = fallback.artist,
                    album = fallback.album,
                    isPlaying = true,
                    hasSession = true,
                    positionMs = current.positionMs,
                    durationMs = current.durationMs,
                    packageName = fallback.packageName,
                    albumArtPath = notifArt
                )
            }
            current.title.isNotBlank() || current.hasSession -> {
                current.copy(isPlaying = audioActive)
            }
            else -> {
                MediaPlaybackSnapshot(
                    title = if (audioActive) "Playing" else "",
                    artist = if (audioActive) "Audio Active" else "",
                    isPlaying = audioActive,
                    hasSession = false
                )
            }
        }
        return applyOptimisticOverride(base)
    }

    fun updateFromController(context: Context, controller: MediaController?): MediaPlaybackSnapshot {
        val appContext = context.applicationContext
        ensureLoadedFromDisk(appContext)
        if (controller == null) {
            val prev = cached
            val stopped = if (prev.title.isNotBlank()) {
                prev.copy(isPlaying = false, hasSession = false)
            } else {
                MediaPlaybackSnapshot()
            }
            val effective = applyOptimisticOverride(stopped)
            cached = effective
            return effective
        }
        val snapshot = extractSnapshot(appContext, controller)
        val effective = applyOptimisticOverride(snapshot)
        cached = effective
        persistToDisk(appContext, snapshot)
        return effective
    }

    fun dispatchPlayPause(context: Context) {
        val appContext = context.applicationContext
        ensureLoadedFromDisk(appContext)
        requestRebindIfEnabled(appContext)
        val controller = findBestController(appContext)
        val wasPlaying = if (controller != null) {
            isControllerPlaying(controller)
        } else {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            cached.isPlaying || runCatching { am?.isMusicActive == true }.getOrDefault(false)
        }

        // Flip UI state optimistically so the widget updates immediately while the player processes the command
        val nextPlaying = !wasPlaying
        optimisticPlaying = nextPlaying
        optimisticUntilElapsedMs = SystemClock.elapsedRealtime() + OPTIMISTIC_TTL_MS
        cached = cached.copy(
            isPlaying = nextPlaying,
            hasSession = cached.hasSession || cached.title.isNotBlank() || controller != null
        )

        if (controller != null) {
            val actions = controller.playbackState?.actions ?: 0L
            val handledByTransport = runCatching {
                if (wasPlaying) {
                    if ((actions and PlaybackState.ACTION_PAUSE) != 0L || actions == 0L) {
                        controller.transportControls.pause()
                        true
                    } else {
                        false
                    }
                } else {
                    if ((actions and PlaybackState.ACTION_PLAY) != 0L || actions == 0L) {
                        controller.transportControls.play()
                        true
                    } else {
                        false
                    }
                }
            }.getOrDefault(false)

            if (!handledByTransport) {
                dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            }
            return
        }
        dispatchHardwareMediaKey(appContext, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun dispatchNext(context: Context) {
        val appContext = context.applicationContext
        requestRebindIfEnabled(appContext)
        val controller = findBestController(appContext)
        if (controller != null) {
            val ok = runCatching {
                controller.transportControls.skipToNext()
                true
            }.getOrDefault(false)
            if (!ok) {
                dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_NEXT)
            }
            return
        }
        dispatchHardwareMediaKey(appContext, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun dispatchPrevious(context: Context) {
        val appContext = context.applicationContext
        requestRebindIfEnabled(appContext)
        val controller = findBestController(appContext)
        if (controller != null) {
            val ok = runCatching {
                controller.transportControls.skipToPrevious()
                true
            }.getOrDefault(false)
            if (!ok) {
                dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
            return
        }
        dispatchHardwareMediaKey(appContext, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun resolveMediaLaunchIntent(context: Context): Intent? {
        val appContext = context.applicationContext
        ensureLoadedFromDisk(appContext)
        val pm = appContext.packageManager

        val activePkg = findBestController(appContext)?.packageName
            ?: cached.packageName.takeIf { it.isNotBlank() }
        if (!activePkg.isNullOrBlank()) {
            pm.getLaunchIntentForPackage(activePkg)?.let { return it }
        }

        val musicCatIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
        }
        if (musicCatIntent.resolveActivity(pm) != null) {
            return musicCatIntent
        }

        for (pkg in POPULAR_MEDIA_PACKAGES) {
            pm.getLaunchIntentForPackage(pkg)?.let { return it }
        }
        return null
    }

    fun openActiveMediaApp(context: Context) {
        val appContext = context.applicationContext
        val launch = resolveMediaLaunchIntent(appContext) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(launch) }
    }

    internal fun findBestController(context: Context): MediaController? {
        if (!isListenerEnabled(context)) return null
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return null
        val component = ComponentName(context.applicationContext, AetherMediaListenerService::class.java)
        val controllers = runCatching { manager.getActiveSessions(component) }.getOrNull().orEmpty()
        return pickBestController(controllers)
    }

    internal fun pickBestController(controllers: List<MediaController>): MediaController? {
        if (controllers.isEmpty()) return null
        return controllers.maxByOrNull { scoreController(it) }
    }

    private fun scoreController(controller: MediaController): Int {
        var score = 0
        val st = controller.playbackState?.state
        if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
            score += 100
        } else if (st == PlaybackState.STATE_PAUSED) {
            score += 40
        }
        val md = controller.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (!title.isNullOrBlank()) score += 30
        if (md != null) score += 10
        return score
    }

    private fun queryActiveSession(context: Context): MediaPlaybackSnapshot? {
        val controller = findBestController(context) ?: return null
        return extractSnapshot(context, controller)
    }

    private fun extractSnapshot(context: Context, controller: MediaController): MediaPlaybackSnapshot {
        val metadata = controller.metadata
        val state = controller.playbackState
        val pkg = controller.packageName.orEmpty()
        val fallback = notificationMediaFallback?.takeIf {
            pkg.isBlank() || it.packageName == pkg
        }
        val prev = cached
        val preserveTransientPrev = metadata == null &&
            prev.packageName == pkg &&
            prev.title.isNotBlank() &&
            (SystemClock.elapsedRealtime() - lastValidTrackAtMs) < 3_000L

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
            ?: fallback?.title?.takeIf { it.isNotBlank() }
            ?: if (preserveTransientPrev) prev.title else ""

        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.takeIf { it.isNotBlank() }
            ?: fallback?.artist?.takeIf { it.isNotBlank() }
            ?: if (preserveTransientPrev) prev.artist else ""

        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?.takeIf { it.isNotBlank() }
            ?: fallback?.album?.takeIf { it.isNotBlank() }
            ?: if (preserveTransientPrev) prev.album else ""

        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L)
            ?: if (preserveTransientPrev) prev.durationMs else 0L
        val isPlaying = isControllerPlaying(controller)
        val positionMs = computeCurrentPosition(state, durationMs)

        if (title.isNotBlank()) {
            lastValidTrackAtMs = SystemClock.elapsedRealtime()
        }

        val trackKey = "$pkg|$title|$artist|$album"
        val artPath = resolveAndCacheAlbumArt(context, metadata, pkg, trackKey)
            ?: if (preserveTransientPrev) prev.albumArtPath?.takeIf { File(it).exists() } else null

        return MediaPlaybackSnapshot(
            title = title,
            artist = artist,
            album = album,
            isPlaying = isPlaying,
            hasSession = true,
            positionMs = positionMs,
            durationMs = durationMs,
            packageName = pkg,
            albumArtPath = artPath
        )
    }

    private fun isControllerPlaying(controller: MediaController): Boolean {
        val s = controller.playbackState?.state ?: return false
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
    }

    private fun computeCurrentPosition(state: PlaybackState?, durationMs: Long): Long {
        if (state == null) return 0L
        var pos = state.position.coerceAtLeast(0L)
        if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0L) {
            val delta = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
            val speed = if (state.playbackSpeed > 0f) state.playbackSpeed else 1f
            pos += (delta * speed).toLong()
        }
        return if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos
    }

    private fun resolveAndCacheAlbumArt(
        context: Context,
        metadata: MediaMetadata?,
        pkg: String,
        trackKey: String
    ): String? {
        val dir = AppDirectories(context).widgetRenders
        val existingPath = cached.albumArtPath?.takeIf { File(it).exists() }

        val directBitmap = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        if (directBitmap != null && !directBitmap.isRecycled) {
            val sig = "$trackKey|bmp|${directBitmap.width}x${directBitmap.height}"
            if (sig == lastArtSignature && existingPath != null) return existingPath
            val artFile = File(dir, "media_art_${artFileSeq.incrementAndGet()}.png")
            val saved = saveBitmapToFile(directBitmap, artFile)
            if (saved != null) {
                pruneOldArtFiles(dir, "media_art_", keepCount = 2)
                lastArtSignature = sig
                return saved
            }
        }

        // Try URI-based album art (Spotify, YouTube Music, Apple Music, SoundCloud on Android 13+)
        val artUriStr = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)?.takeIf { it.isNotBlank() }

        if (!artUriStr.isNullOrBlank()) {
            val uriSig = "$trackKey|uri|$artUriStr"
            if (uriSig == lastArtSignature && existingPath != null) return existingPath

            val loadedFromUri = loadBitmapFromUri(context, artUriStr)
            if (loadedFromUri != null) {
                try {
                    val artFile = File(dir, "media_art_${artFileSeq.incrementAndGet()}.png")
                    val saved = saveBitmapToFile(loadedFromUri, artFile)
                    if (saved != null) {
                        pruneOldArtFiles(dir, "media_art_", keepCount = 2)
                        lastArtSignature = uriSig
                        return saved
                    }
                } finally {
                    loadedFromUri.recycle()
                }
            }
        }

        // Fallback to notification largeIcon cached by AetherMediaListenerService
        val notifArt = lastNotificationArtPath
        if (!notifArt.isNullOrBlank() && lastNotificationArtPkg == pkg && File(notifArt).exists()) {
            return notifArt
        }

        return existingPath?.takeIf { lastArtSignature.startsWith(trackKey) }
    }

    private fun decodeBoundedBytes(bytes: ByteArray, maxDimPx: Int = 840): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun readStreamCapped(input: InputStream, maxBytes: Int = 8 * 1024 * 1024): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun loadBitmapFromUri(context: Context, uriString: String): Bitmap? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val scheme = uri.scheme?.lowercase().orEmpty()
            when (scheme) {
                "content", "android.resource" -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        readStreamCapped(input)?.let { decodeBoundedBytes(it) }
                    }
                }
                "file" -> {
                    uri.path?.let { path ->
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(path, bounds)
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@let null
                        var sample = 1
                        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 840) {
                            sample *= 2
                        }
                        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                }
                "http", "https" -> {
                    if (Looper.myLooper() == Looper.getMainLooper()) return@runCatching null
                    val conn = (URL(uriString).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 2500
                        instanceFollowRedirects = true
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { readStreamCapped(it)?.let { bytes -> decodeBoundedBytes(bytes) } }
                        } else {
                            null
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun saveBitmapToFile(bitmap: Bitmap, artFile: File): String? {
        return runCatching {
            val maxDim = 420
            val w = bitmap.width.coerceAtLeast(1)
            val h = bitmap.height.coerceAtLeast(1)
            val outBmp = if (w > maxDim || h > maxDim) {
                val scale = maxDim.toFloat() / max(w, h).toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (w * scale).roundToInt().coerceAtLeast(1),
                    (h * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }

            val tmp = File(artFile.parentFile, "${artFile.name}.tmp")
            FileOutputStream(tmp).use { fos ->
                outBmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            if (outBmp !== bitmap) outBmp.recycle()
            if (!tmp.renameTo(artFile)) {
                tmp.copyTo(artFile, overwrite = true)
                tmp.delete()
            }
            artFile.absolutePath
        }.getOrNull()
    }

    @Synchronized
    private fun ensureLoadedFromDisk(context: Context) {
        if (loadedFromDisk) return
        loadedFromDisk = true
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TITLE, "").orEmpty()
            val pkg = prefs.getString(KEY_PACKAGE, "").orEmpty()
            if (title.isNotBlank() || pkg.isNotBlank()) {
                val art = prefs.getString(KEY_ART_PATH, null)?.takeIf { File(it).exists() }
                cached = MediaPlaybackSnapshot(
                    title = title,
                    artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
                    album = prefs.getString(KEY_ALBUM, "").orEmpty(),
                    isPlaying = false,
                    hasSession = title.isNotBlank(),
                    positionMs = prefs.getLong(KEY_POSITION, 0L),
                    durationMs = prefs.getLong(KEY_DURATION, 0L),
                    packageName = pkg,
                    albumArtPath = art
                )
            }
        }
    }

    private fun persistToDisk(context: Context, snap: MediaPlaybackSnapshot) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_TITLE, snap.title)
                .putString(KEY_ARTIST, snap.artist)
                .putString(KEY_ALBUM, snap.album)
                .putString(KEY_PACKAGE, snap.packageName)
                .putString(KEY_ART_PATH, snap.albumArtPath)
                .putLong(KEY_DURATION, snap.durationMs)
                .putLong(KEY_POSITION, snap.positionMs)
                .apply()
        }
    }

    @Volatile
    private var cachedNotifications: NotificationSnapshot? = null

    fun saveNotificationSnapshot(context: Context, snapshot: NotificationSnapshot) {
        cachedNotifications = snapshot
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt(KEY_NOTIF_COUNT, snapshot.count)
                .putString(KEY_NOTIF_TITLE, snapshot.latestTitle)
                .putString(KEY_NOTIF_APP, snapshot.latestApp)
                .apply()
        }
    }

    fun readNotificationSnapshot(context: Context): NotificationSnapshot {
        cachedNotifications?.let { return it }
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            NotificationSnapshot(
                count = prefs.getInt(KEY_NOTIF_COUNT, 0),
                latestTitle = prefs.getString(KEY_NOTIF_TITLE, "").orEmpty(),
                latestApp = prefs.getString(KEY_NOTIF_APP, "").orEmpty()
            ).also { cachedNotifications = it }
        }.getOrDefault(NotificationSnapshot())
    }

    private fun dispatchControllerKey(controller: MediaController, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        runCatching {
            controller.dispatchMediaButtonEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            controller.dispatchMediaButtonEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    private fun dispatchHardwareMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }
}
