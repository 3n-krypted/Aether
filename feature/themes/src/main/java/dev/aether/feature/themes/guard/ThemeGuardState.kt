package dev.aether.feature.themes.guard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
    val lastBlockedAtMs: Long = 0L,
    val isBootStartBlocked: Boolean = false,
    val lastStartRestrictedAtMs: Long = 0L,
    val lastStartRestrictedReason: String? = null,
    val isTimedOut: Boolean = false,
    val lastTimeoutAtMs: Long = 0L,
    val lastTimeoutReason: String? = null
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
    private const val KEY_GUARD_ENABLED = "guard_foreground_enabled"
    private const val KEY_BLOCKED_COUNT = "blocked_count"
    private const val KEY_LAST_BLOCKED_AT = "last_blocked_at"
    private const val KEY_BOOT_START_BLOCKED = "boot_start_blocked"
    private const val KEY_LAST_START_RESTRICTED_AT = "last_start_restricted_at"
    private const val KEY_LAST_START_RESTRICTED_REASON = "last_start_restricted_reason"
    private const val KEY_TIMED_OUT = "fgs_timed_out"
    private const val KEY_LAST_TIMEOUT_AT = "last_timeout_at"
    private const val KEY_LAST_TIMEOUT_REASON = "last_timeout_reason"

    private val stateLock = Any()

    @Volatile
    private var serviceConnectedFlag: Boolean = false

    @Volatile
    internal var onGuardEvent: ((String) -> Unit)? = null

    private val _state = MutableStateFlow(ThemeGuardSnapshot())
    val state: StateFlow<ThemeGuardSnapshot> = _state.asStateFlow()

    fun isDesiredEnabled(context: Context): Boolean {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_GUARD_ENABLED)) {
            val migrated = hasLegacyAccessibilityEntry(appContext)
            if (migrated) {
                prefs.edit().putBoolean(KEY_GUARD_ENABLED, true).apply()
                return true
            }
            return false
        }
        return prefs.getBoolean(KEY_GUARD_ENABLED, false)
    }

    fun refresh(context: Context): ThemeGuardSnapshot {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val snap = ThemeGuardSnapshot(
            isEnabledInSettings = isDesiredEnabled(appContext),
            isServiceConnected = serviceConnectedFlag,
            blockedCount = prefs.getInt(KEY_BLOCKED_COUNT, 0),
            lastBlockedAtMs = prefs.getLong(KEY_LAST_BLOCKED_AT, 0L),
            isBootStartBlocked = prefs.getBoolean(KEY_BOOT_START_BLOCKED, false),
            lastStartRestrictedAtMs = prefs.getLong(KEY_LAST_START_RESTRICTED_AT, 0L),
            lastStartRestrictedReason = prefs.getString(KEY_LAST_START_RESTRICTED_REASON, null),
            isTimedOut = prefs.getBoolean(KEY_TIMED_OUT, false),
            lastTimeoutAtMs = prefs.getLong(KEY_LAST_TIMEOUT_AT, 0L),
            lastTimeoutReason = prefs.getString(KEY_LAST_TIMEOUT_REASON, null)
        )
        _state.value = snap
        return snap
    }

    fun ensureRunningIfEnabled(context: Context) {
        val appContext = context.applicationContext
        if (isDesiredEnabled(appContext) && !serviceConnectedFlag) {
            ThemeGuardService.start(appContext)
        }
    }

    internal fun applyConnectedTransition(
        current: ThemeGuardSnapshot,
        connected: Boolean
    ): ThemeGuardSnapshot = if (connected) {
        current.copy(
            isServiceConnected = true,
            isBootStartBlocked = false,
            lastStartRestrictedReason = null,
            isTimedOut = false,
            lastTimeoutReason = null
        )
    } else {
        current.copy(isServiceConnected = false)
    }

    internal fun applyBlockedTransition(
        current: ThemeGuardSnapshot,
        timestampMs: Long
    ): ThemeGuardSnapshot = current.copy(
        blockedCount = current.blockedCount + 1,
        lastBlockedAtMs = timestampMs
    )

    internal fun applyStartRestrictedTransition(
        current: ThemeGuardSnapshot,
        timestampMs: Long,
        reason: String
    ): ThemeGuardSnapshot {
        val normalizedReason = reason.trim().ifEmpty { "Foreground service start restricted by OS" }
        return current.copy(
            isServiceConnected = false,
            isBootStartBlocked = true,
            lastStartRestrictedAtMs = timestampMs,
            lastStartRestrictedReason = normalizedReason
        )
    }

    internal fun applyTimeoutTransition(
        current: ThemeGuardSnapshot,
        timestampMs: Long,
        reason: String
    ): ThemeGuardSnapshot {
        val normalizedReason = reason.trim().ifEmpty { "Foreground service timeout reached" }
        return current.copy(
            isServiceConnected = false,
            isTimedOut = true,
            lastTimeoutAtMs = timestampMs,
            lastTimeoutReason = normalizedReason
        )
    }

    internal fun applyResetStatsTransition(
        current: ThemeGuardSnapshot
    ): ThemeGuardSnapshot = current.copy(
        blockedCount = 0,
        lastBlockedAtMs = 0L
    )

    internal fun setServiceConnected(context: Context, connected: Boolean) {
        val appContext = context.applicationContext
        synchronized(stateLock) {
            serviceConnectedFlag = connected
            if (connected) {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_BOOT_START_BLOCKED, false)
                    .remove(KEY_LAST_START_RESTRICTED_REASON)
                    .putBoolean(KEY_TIMED_OUT, false)
                    .remove(KEY_LAST_TIMEOUT_REASON)
                    .apply()
            }
            refresh(appContext)
        }
        if (connected) {
            onGuardEvent?.invoke("[guard] Theme Guard active (silent foreground service) — intercepting CHECK_TIME_UP")
        } else {
            onGuardEvent?.invoke("[guard] Theme Guard stopped")
        }
    }

    internal fun recordStartRestricted(
        context: Context,
        reason: String,
        fromBoot: Boolean = false
    ) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val next = synchronized(stateLock) {
            val updated = applyStartRestrictedTransition(_state.value, now, reason)
            serviceConnectedFlag = false
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BOOT_START_BLOCKED, updated.isBootStartBlocked)
                .putLong(KEY_LAST_START_RESTRICTED_AT, updated.lastStartRestrictedAtMs)
                .putString(KEY_LAST_START_RESTRICTED_REASON, updated.lastStartRestrictedReason)
                .apply()
            refresh(appContext)
            updated
        }
        val tag = if (fromBoot) "Boot start blocked" else "Start restricted"
        onGuardEvent?.invoke("[guard] $tag: ${next.lastStartRestrictedReason}")
    }

    internal fun recordTimeout(
        context: Context,
        startId: Int,
        fgsType: Int? = null
    ) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val reason = if (fgsType != null) {
            "FGS timeout (startId=$startId, fgsType=$fgsType)"
        } else {
            "FGS timeout (startId=$startId)"
        }
        val next = synchronized(stateLock) {
            val updated = applyTimeoutTransition(_state.value, now, reason)
            serviceConnectedFlag = false
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_TIMED_OUT, updated.isTimedOut)
                .putLong(KEY_LAST_TIMEOUT_AT, updated.lastTimeoutAtMs)
                .putString(KEY_LAST_TIMEOUT_REASON, updated.lastTimeoutReason)
                .apply()
            refresh(appContext)
            updated
        }
        onGuardEvent?.invoke("[guard] Timed out — stopped cleanly (${next.lastTimeoutReason})")
    }

    internal fun recordBlocked(context: Context, action: String) {
        val appContext = context.applicationContext
        val nextCount = synchronized(stateLock) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val count = prefs.getInt(KEY_BLOCKED_COUNT, 0) + 1
            val now = System.currentTimeMillis()
            prefs.edit()
                .putInt(KEY_BLOCKED_COUNT, count)
                .putLong(KEY_LAST_BLOCKED_AT, now)
                .apply()
            refresh(appContext)
            count
        }
        onGuardEvent?.invoke("[guard] Blocked $action (#$nextCount)")
    }

    fun resetStats(context: Context) {
        val appContext = context.applicationContext
        synchronized(stateLock) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_BLOCKED_COUNT, 0)
                .putLong(KEY_LAST_BLOCKED_AT, 0L)
                .apply()
            refresh(appContext)
        }
    }

    suspend fun setEnabled(
        context: Context,
        shizuku: ShizukuBridge,
        enable: Boolean
    ): ThemeGuardToggleResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (enable) {
            prefs.edit().putBoolean(KEY_GUARD_ENABLED, true).apply()
            val started = ThemeGuardService.start(appContext)

            if (shizuku.state.value is ShizukuState.Connected) {
                // Quietly whitelist Aether against Doze / background restrictions to reduce OS kills.
                shizuku.exec("dumpsys", "deviceidle", "whitelist", "+${appContext.packageName}")
                shizuku.exec("cmd", "appops", "set", appContext.packageName, "RUN_ANY_IN_BACKGROUND", "allow")
                cleanupLegacyAccessibilityEntry(appContext, shizuku)
            }

            repeat(12) {
                if (refresh(appContext).isActive) return@repeat
                delay(100L)
            }

            val finalSnap = refresh(appContext)
            if (finalSnap.isActive) {
                onGuardEvent?.invoke("[guard] Theme Guard enabled (no Accessibility Service)")
                ThemeGuardToggleResult(
                    isSuccess = true,
                    fallbackToSettings = false,
                    message = "Theme Guard active (banking-app safe)"
                )
            } else if (!started) {
                onGuardEvent?.invoke("[guard] Foreground service start blocked by OS — check Autostart & Battery")
                ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Allow Background Autostart & No restrictions for Aether"
                )
            } else {
                onGuardEvent?.invoke("[guard] Theme Guard did not stay active — check Battery settings")
                ThemeGuardToggleResult(
                    isSuccess = false,
                    fallbackToSettings = true,
                    message = "Check Background Autostart & Battery restrictions"
                )
            }
        } else {
            prefs.edit()
                .putBoolean(KEY_GUARD_ENABLED, false)
                .putBoolean(KEY_BOOT_START_BLOCKED, false)
                .remove(KEY_LAST_START_RESTRICTED_REASON)
                .putBoolean(KEY_TIMED_OUT, false)
                .remove(KEY_LAST_TIMEOUT_REASON)
                .apply()
            ThemeGuardService.stop(appContext)

            if (shizuku.state.value is ShizukuState.Connected) {
                cleanupLegacyAccessibilityEntry(appContext, shizuku)
            }

            repeat(10) {
                if (!refresh(appContext).isActive) return@repeat
                delay(80L)
            }

            refresh(appContext)
            ThemeGuardToggleResult(
                isSuccess = true,
                fallbackToSettings = false,
                message = "Theme Guard turned off"
            )
        }
    }

    suspend fun cleanupLegacyAccessibilityEntry(
        context: Context,
        shizuku: ShizukuBridge
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (shizuku.state.value !is ShizukuState.Connected) return@withContext false

        val expected = ComponentName(appContext, ThemeGuardService::class.java)
        val isAether = { entry: String -> isLegacyAetherAccessibilityEntry(appContext, entry, expected) }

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

        if (existingEntries.none(isAether)) return@withContext false

        val otherEntries = existingEntries.filterNot(isAether)
        val writeRes = if (otherEntries.isEmpty()) {
            shizuku.exec("settings", "delete", "secure", "enabled_accessibility_services")
        } else {
            shizuku.exec(
                "settings",
                "put",
                "secure",
                "enabled_accessibility_services",
                otherEntries.joinToString(":")
            )
        }
        if (writeRes.isSuccess && otherEntries.isEmpty()) {
            shizuku.exec("settings", "put", "secure", "accessibility_enabled", "0")
        }
        if (writeRes.isSuccess) {
            onGuardEvent?.invoke("[guard] Removed legacy Accessibility entry (banking-app safe)")
        }
        writeRes.isSuccess
    }

    private fun hasLegacyAccessibilityEntry(context: Context): Boolean {
        val appContext = context.applicationContext
        val expected = ComponentName(appContext, ThemeGuardService::class.java)
        return runCatching {
            val enabled = Settings.Secure.getString(
                appContext.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabled.split(':').any { entry ->
                isLegacyAetherAccessibilityEntry(appContext, entry.trim(), expected)
            }
        }.getOrDefault(false)
    }

    private fun isLegacyAetherAccessibilityEntry(
        appContext: Context,
        entry: String,
        expected: ComponentName
    ): Boolean {
        if (entry.isEmpty()) return false
        return entry.equals(expected.flattenToString(), ignoreCase = true) ||
            entry.equals(expected.flattenToShortString(), ignoreCase = true) ||
            ComponentName.unflattenFromString(entry) == expected ||
            (entry.contains(appContext.packageName) &&
                entry.contains(ThemeGuardService::class.java.simpleName))
    }

    fun openNotificationChannelSettings(context: Context) {
        val appContext = context.applicationContext
        val pkg = appContext.packageName
        ThemeGuardService.ensureNotificationChannel(appContext)

        val candidates = listOf(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                putExtra(Settings.EXTRA_CHANNEL_ID, ThemeGuardService.CHANNEL_ID)
            },
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
            },
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkg, null)
            )
        )

        for (candidate in candidates) {
            val intent = candidate.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            if (runCatching { appContext.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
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
