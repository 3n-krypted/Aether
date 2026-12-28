package dev.aether.feature.widgets.engine

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

enum class SystemToggleTarget(val displayName: String) {
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    MOBILE_DATA("Mobile data"),
    AIRPLANE("Airplane mode"),
    DND("Do Not Disturb"),
    DARK_MODE("Dark mode"),
    POWER_SAVE("Battery saver"),
    AUTO_ROTATE("Auto-rotate"),
    LOCATION("Location"),
    NFC("NFC"),
    AUTO_BRIGHTNESS("Auto-brightness")
}

data class PrivilegedReadSnapshot(
    val cpuUsedPct: Float? = null,
    val btDeviceName: String = "",
    val btDeviceBatteryPct: Int? = null,
    val wifiSsid: String = "",
    val wifiRssiDbm: Int? = null,
    val dndEnabled: Boolean? = null,
    val autoRotateEnabled: Boolean? = null,
    val locationEnabled: Boolean? = null,
    val nfcEnabled: Boolean? = null,
    val autoBrightnessEnabled: Boolean? = null,
    val refreshRateHz: Int? = null,
    val updatedAtMs: Long = 0L
)

/**
 * Caches privileged Shizuku reads strictly on demand during widget refreshes.
 * Zero background polling loops or wake locks.
 */
object PrivilegedStateStore {
    private const val CACHE_TTL_MS = 20_000L

    @Volatile
    var reader: (suspend (Context) -> PrivilegedReadSnapshot?)? = null

    @Volatile
    private var cached: PrivilegedReadSnapshot = PrivilegedReadSnapshot()

    fun getCached(): PrivilegedReadSnapshot = cached

    fun updateCached(snapshot: PrivilegedReadSnapshot) {
        cached = snapshot
    }

    fun invalidate() {
        cached = cached.copy(updatedAtMs = 0L)
    }

    suspend fun refreshIfStale(
        context: Context,
        force: Boolean = false,
        maxAgeMs: Long = CACHE_TTL_MS
    ): PrivilegedReadSnapshot {
        val now = System.currentTimeMillis()
        val current = cached
        if (!force && current.updatedAtMs > 0L && (now - current.updatedAtMs) < maxAgeMs) {
            return current
        }
        val fn = reader ?: return current
        val next = runCatching { fn(context.applicationContext) }.getOrNull() ?: return current
        cached = next.copy(updatedAtMs = now)
        return cached
    }
}

sealed interface SystemToggleResult {
    data class Toggled(val enabled: Boolean) : SystemToggleResult
    data object Unavailable : SystemToggleResult
    data class Failed(val reason: String? = null) : SystemToggleResult
}

/**
 * Tracks and toggles the device camera flash torch using Android's standard
 * `CameraManager` APIs without requiring Shizuku or camera permissions.
 */
object TorchStateStore {
    private val initialized = AtomicBoolean(false)

    @Volatile
    private var torchEnabled: Boolean = false

    @Volatile
    private var cachedCameraId: String? = null

    @Volatile
    var onTorchChanged: ((Boolean) -> Unit)? = null

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext ?: return
        runCatching {
            val cm = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val targetId = resolveTorchCameraId(cm) ?: return
            cachedCameraId = targetId
            cm.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == cachedCameraId) {
                            val changed = torchEnabled != enabled
                            torchEnabled = enabled
                            if (changed) onTorchChanged?.invoke(enabled)
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        if (cameraId == cachedCameraId) {
                            val changed = torchEnabled
                            torchEnabled = false
                            if (changed) onTorchChanged?.invoke(false)
                        }
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }
    }

    fun isEnabled(context: Context): Boolean {
        init(context)
        return torchEnabled
    }

    fun setCachedState(enabled: Boolean) {
        torchEnabled = enabled
    }

    fun toggle(context: Context): SystemToggleResult {
        init(context)
        val appContext = context.applicationContext ?: return SystemToggleResult.Unavailable
        return runCatching {
            val cm = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return SystemToggleResult.Unavailable
            val camId = cachedCameraId ?: resolveTorchCameraId(cm)?.also { cachedCameraId = it }
                ?: return SystemToggleResult.Unavailable
            val next = !torchEnabled
            cm.setTorchMode(camId, next)
            torchEnabled = next
            SystemToggleResult.Toggled(next)
        }.getOrElse { SystemToggleResult.Failed(it.message) }
    }

    private fun resolveTorchCameraId(cm: CameraManager): String? {
        var fallbackId: String? = null
        for (id in cm.cameraIdList) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            if (!hasFlash) continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_BACK) return id
            if (fallbackId == null) fallbackId = id
        }
        return fallbackId
    }
}

/**
 * Lightweight hook allowing `:app` to back widget 1-tap toggles with `ShizukuBridge`
 * without coupling `:feature:widgets` directly to `:core:shizuku`.
 */
object SystemToggleBridge {
    @Volatile
    var handler: (suspend (Context, SystemToggleTarget) -> SystemToggleResult)? = null

    suspend fun toggle(context: Context, target: SystemToggleTarget): SystemToggleResult {
        val fn = handler ?: return SystemToggleResult.Unavailable
        return runCatching { fn(context.applicationContext, target) }
            .getOrElse { SystemToggleResult.Failed(it.message) }
    }
}

/**
 * Optional hook allowing `:app` to whitelist Aether against Doze / background kills
 * when the user enables Real-time live widget updates and Shizuku is connected.
 */
object LiveEnginePrivilegedHook {
    @Volatile
    var whitelistBackground: (suspend (Context) -> Unit)? = null
}
