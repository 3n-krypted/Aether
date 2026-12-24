package dev.aether.feature.themes.guard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import dev.aether.core.shizuku.ShellResult
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.shizuku.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ThemeGuardSnapshot(
    val isEnabledInSettings: Boolean = false,
    val isServiceConnected: Boolean = false,
    val blockedCount: Int = 0,
    val lastBlockedAtMs: Long = 0L
) {
    val isActive: Boolean
        get() = isServiceConnected

    val isPausedBySystem: Boolean
        get() = isEnabledInSettings && !isServiceConnected
}

data class ThemeGuardToggleResult(
    val isSuccess: Boolean,
    val fallbackToSettings: Boolean = false,
    val message: String
)

object ThemeGuardState {

    private const val PREFS_NAME = "aether_theme_guard_v1"
    private const val KEY_BLOCKED_COUNT = "blocked_count"
    private const val KEY_LAST_BLOCKED_AT = "last_blocked_at"

    @Volatile
    private var serviceConnectedFlag: Boolean = false

    @Volatile
    internal var onGuardEvent: ((String) -> Unit)? = null

    private val _state = MutableStateFlow(ThemeGuardSnapshot())
    val state: StateFlow<ThemeGuardSnapshot> = _state.asStateFlow()

    fun refresh(context: Context): ThemeGuardSnapshot {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val snap = ThemeGuardSnapshot(
            isEnabledInSettings = isAccessibilityEnabled(appContext),
            isServiceConnected = serviceConnectedFlag,
            blockedCount = prefs.getInt(KEY_BLOCKED_COUNT, 0),
            lastBlockedAtMs = prefs.getLong(KEY_LAST_BLOCKED_AT, 0L)
        )
        _state.value = snap
        return snap
    }

    internal fun setServiceConnected(context: Context, connected: Boolean) {
        serviceConnectedFlag = connected
        refresh(context)
        if (connected) {
            onGuardEvent?.invoke("[guard] Theme Guard connected — intercepting CHECK_TIME_UP")
        } else {
            onGuardEvent?.invoke("[guard] Theme Guard disconnected")
        }
    }

    internal fun recordBlocked(context: Context, action: String) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextCount = prefs.getInt(KEY_BLOCKED_COUNT, 0) + 1
        val now = System.currentTimeMillis()
        prefs.edit()
            .putInt(KEY_BLOCKED_COUNT, nextCount)
            .putLong(KEY_LAST_BLOCKED_AT, now)
            .apply()
        refresh(appContext)
        onGuardEvent?.invoke("[guard] Blocked $action (#$nextCount)")
    }

    fun resetStats(context: Context) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BLOCKED_COUNT, 0)
            .putLong(KEY_LAST_BLOCKED_AT, 0L)
            .apply()
        refresh(appContext)
    }

    suspend fun setEnabledViaShizuku(
        context: Context,
        shizuku: ShizukuBridge,
        enable: Boolean
    ): ThemeGuardToggleResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (shizuku.state.value !is ShizukuState.Connected) {
            return@withContext ThemeGuardToggleResult(
                isSuccess = false,
                fallbackToSettings = true,
                message = "Shizuku offline — opening Accessibility Settings"
            )
        }

        val expected = ComponentName(appContext, ThemeGuardService::class.java)
        val fullComponent = expected.flattenToString()
        val shortComponent = expected.flattenToShortString()

        fun isAetherEntry(entry: String): Boolean {
            return entry.equals(fullComponent, ignoreCase = true) ||
                entry.equals(shortComponent, ignoreCase = true) ||
                ComponentName.unflattenFromString(entry) == expected ||
                (entry.contains(appContext.packageName) &&
                    entry.contains(ThemeGuardService::class.java.simpleName))
        }

        fun isBlocked(res: ShellResult): Boolean {
            if (!res.isSuccess) return true
            val combined = "${res.stdout}\n${res.stderr}"
            return combined.contains("SecurityException", ignoreCase = true) ||
                combined.contains("Permission denial", ignoreCase = true) ||
                combined.contains("WRITE_SECURE_SETTINGS", ignoreCase = true)
        }

        suspend fun writeEnabledServices(entries: List<String>): ShellResult {
            return if (entries.isEmpty()) {
                shizuku.exec("settings", "delete", "secure", "enabled_accessibility_services")
            } else {
                shizuku.exec(
                    "settings",
                    "put",
                    "secure",
                    "enabled_accessibility_services",
                    entries.joinToString(":")
                )
            }
        }

        val readRes = shizuku.exec("settings", "get", "secure", "enabled_accessibility_services")
        val rawCurrent = if (readRes.isSuccess) {
            readRes.stdout.trim().let { if (it.equals("null", ignoreCase = true)) "" else it }
        } else {
            runCatching {
                Settings.Secure.getString(
                    appContext.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
            }.getOrDefault("")
        }

        val existingEntries = rawCurrent.split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

        val hadAether = existingEntries.any { isAetherEntry(it) }
        val otherEntries = existingEntries.filterNot { isAetherEntry(it) }

        if (enable) {
            // If already registered in Settings but unbound by OS, remove briefly to force a clean rebind.
            if (hadAether && !serviceConnectedFlag) {
                val clearRes = writeEnabledServices(otherEntries)
                if (isBlocked(clearRes)) {
                    onGuardEvent?.invoke("[guard] Shizuku WRITE_SECURE_SETTINGS blocked — enable USB debugging (Security settings)")
                    return@withContext ThemeGuardToggleResult(
                        isSuccess = false,
                        fallbackToSettings = true,
                        message = "Enable USB debugging (Security settings) for 1-tap — opening Accessibility"
                    )
                }
                delay(250L)
            }

            val putRes = writeEnabledServices(otherEntries + fullComponent)
            if (isBlocked(putRes)) {
                onGuardEvent?.invoke("[guard] Shizuku WRITE_SECURE_SETTINGS blocked — enable USB debugging (Security settings)")
                return@withContext ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Enable USB debugging (Security settings) for 1-tap — opening Accessibility"
                )
            }

            val flagRes = shizuku.exec("settings", "put", "secure", "accessibility_enabled", "1")
            if (isBlocked(flagRes)) {
                onGuardEvent?.invoke("[guard] Shizuku accessibility_enabled blocked — falling back to Settings")
                return@withContext ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Blocked by HyperOS Security — opening Accessibility Settings"
                )
            }

            // Quietly whitelist Aether against Doze / background restrictions to reduce OS kills.
            shizuku.exec("dumpsys", "deviceidle", "whitelist", "+${appContext.packageName}")
            shizuku.exec("cmd", "appops", "set", appContext.packageName, "RUN_ANY_IN_BACKGROUND", "allow")

            repeat(12) {
                if (refresh(appContext).isActive) return@repeat
                delay(120L)
            }

            val finalSnap = refresh(appContext)
            if (finalSnap.isActive) {
                onGuardEvent?.invoke("[guard] Enabled via Shizuku (10s countdown bypassed)")
                ThemeGuardToggleResult(
                    isSuccess = true,
                    fallbackToSettings = false,
                    message = "Theme Guard active (10s countdown bypassed)"
                )
            } else if (finalSnap.isEnabledInSettings) {
                onGuardEvent?.invoke("[guard] Registered via Shizuku — awaiting OS bind")
                ThemeGuardToggleResult(
                    isSuccess = true,
                    fallbackToSettings = false,
                    message = "Theme Guard enabled via Shizuku"
                )
            } else {
                onGuardEvent?.invoke("[guard] Shizuku toggle did not stick — opening Accessibility Settings")
                ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Could not bind via Shizuku — opening Accessibility Settings"
                )
            }
        } else {
            val putRes = writeEnabledServices(otherEntries)
            if (isBlocked(putRes)) {
                onGuardEvent?.invoke("[guard] Shizuku disable blocked — opening Accessibility Settings")
                return@withContext ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Blocked by HyperOS Security — opening Accessibility Settings"
                )
            }
            if (otherEntries.isEmpty()) {
                shizuku.exec("settings", "put", "secure", "accessibility_enabled", "0")
            }

            repeat(10) {
                if (!refresh(appContext).isActive) return@repeat
                delay(100L)
            }

            refresh(appContext)
            onGuardEvent?.invoke("[guard] Disabled via Shizuku")
            ThemeGuardToggleResult(
                isSuccess = true,
                fallbackToSettings = false,
                message = "Theme Guard turned off"
            )
        }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val appContext = context.applicationContext
        val expected = ComponentName(appContext, ThemeGuardService::class.java)
        val expectedFull = expected.flattenToString()
        val expectedShort = expected.flattenToShortString()
        return runCatching {
            val enabled = Settings.Secure.getString(
                appContext.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabled.split(':').any { entry ->
                entry.equals(expectedFull, ignoreCase = true) ||
                    entry.equals(expectedShort, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry) == expected ||
                    (entry.contains(appContext.packageName) &&
                        entry.contains(ThemeGuardService::class.java.simpleName))
            }
        }.getOrDefault(false)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppBatterySettings(context: Context) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName
        val label = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("Aether")

        val candidates = listOf(
            // HyperOS / MIUI Background Autostart management screens
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
                putExtra("extra_pkgname", pkg)
                putExtra("package_name", pkg)
            },
            Intent("miui.intent.action.OP_AUTO_START").apply {
                setPackage("com.miui.securitycenter")
                putExtra("extra_pkgname", pkg)
                putExtra("package_name", pkg)
            },
            Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
                putExtra("package_name", pkg)
                putExtra("package_label", label)
            },
            // Fallback: App Info details
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkg, null)
            )
        )

        for (candidate in candidates) {
            val intent = candidate.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = runCatching {
                pm.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            if (resolved && runCatching { appContext.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
    }

    fun formatBlockedSummary(snapshot: ThemeGuardSnapshot): String {
        if (snapshot.blockedCount <= 0) return "0"
        val ts = snapshot.lastBlockedAtMs
        if (ts <= 0L) return snapshot.blockedCount.toString()
        val nowCal = Calendar.getInstance()
        val hitCal = Calendar.getInstance().apply { timeInMillis = ts }
        val sameDay = nowCal.get(Calendar.YEAR) == hitCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == hitCal.get(Calendar.DAY_OF_YEAR)
        val pattern = if (sameDay) "HH:mm" else "MMM d, HH:mm"
        val formatted = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))
        return "${snapshot.blockedCount} · $formatted"
    }
}
