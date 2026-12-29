package dev.aether.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.wifi.WifiManager
import dev.aether.core.shizuku.ShizukuState
import dev.aether.feature.themes.guard.ThemeGuardState
import dev.aether.feature.wallpapers.service.WallpaperVisibilityBridge
import dev.aether.feature.widgets.engine.HomeScreenStateStore
import dev.aether.feature.widgets.engine.PrivilegedReadSnapshot
import dev.aether.feature.widgets.engine.PrivilegedStateStore
import dev.aether.feature.widgets.engine.SystemToggleBridge
import dev.aether.feature.widgets.engine.SystemToggleResult
import dev.aether.feature.widgets.engine.SystemToggleTarget
import dev.aether.feature.widgets.engine.TorchStateStore
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler

class AetherApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        HomeScreenStateStore.resolveHomePackages = {
            runCatching {
                val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                    .mapNotNullTo(HashSet()) { it.activityInfo?.packageName?.takeIf(String::isNotBlank) }
            }.getOrDefault(emptySet())
        }
        HomeScreenStateStore.queryShizukuHomeFallback = {
            container.shizuku.queryHomeVisibilityState()
        }
        HomeScreenStateStore.onMonitoringNeededChanged = { needed ->
            container.shizuku.enableTaskVisibilityMonitoring(needed)
        }
        container.shizuku.onTaskVisibilityChanged = { pkg, isHome ->
            HomeScreenStateStore.updateShizukuTaskState(pkg, isHome)
        }
        container.shizuku.onTaskMonitorModeChanged = { mode ->
            HomeScreenStateStore.updateShizukuMonitorMode(mode)
        }
        WallpaperVisibilityBridge.onVisibilityChanged = { visible ->
            HomeScreenStateStore.updateWallpaperVisibility(visible)
        }
        HomeScreenStateStore.init(this)
        container.shizuku.initialize()
        SystemToggleBridge.handler = { ctx, target -> toggleViaShizuku(ctx, target) }
        PrivilegedStateStore.reader = { ctx -> readPrivilegedStateViaShizuku(ctx) }
        dev.aether.feature.widgets.engine.LiveEnginePrivilegedHook.whitelistBackground = { ctx ->
            if (container.shizuku.state.value is ShizukuState.Connected) {
                val pkg = ctx.packageName
                container.shizuku.exec("dumpsys", "deviceidle", "whitelist", "+$pkg")
                container.shizuku.exec("cmd", "appops", "set", pkg, "RUN_ANY_IN_BACKGROUND", "allow")
            }
        }
        TorchStateStore.init(this)
        ThemeGuardState.refresh(this)
        ThemeGuardState.ensureRunningIfEnabled(this)
        WidgetUpdateScheduler.ensurePeriodicWork(this)
        WidgetUpdateScheduler.registerScreenOnTickReceiver(this, container.widgets)
        dev.aether.feature.widgets.media.MediaStateStore.requestRebindIfEnabled(this)
    }

    private suspend fun toggleViaShizuku(
        context: Context,
        target: SystemToggleTarget
    ): SystemToggleResult {
        val shizuku = container.shizuku
        if (shizuku.state.value !is ShizukuState.Connected) {
            shizuku.refreshStatus(showToastOnCheck = false)
            if (shizuku.state.value !is ShizukuState.Connected) {
                return SystemToggleResult.Unavailable
            }
        }

        val currentEnabled = when (target) {
            SystemToggleTarget.WIFI -> {
                val res = shizuku.exec("settings", "get", "global", "wifi_on")
                val raw = res.stdout.trim()
                if (res.isSuccess && (raw == "0" || raw == "1" || raw == "2" || raw == "3")) {
                    raw != "0"
                } else {
                    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    wm?.isWifiEnabled == true
                }
            }

            SystemToggleTarget.BLUETOOTH -> {
                val res = shizuku.exec("settings", "get", "global", "bluetooth_on")
                val raw = res.stdout.trim()
                if (res.isSuccess && (raw == "0" || raw == "1" || raw == "2")) {
                    raw != "0"
                } else {
                    return SystemToggleResult.Failed("Unable to read Bluetooth state")
                }
            }

            SystemToggleTarget.MOBILE_DATA -> {
                val res = shizuku.exec("settings", "get", "global", "mobile_data")
                val raw = res.stdout.trim()
                if (res.isSuccess && (raw == "0" || raw == "1")) {
                    raw == "1"
                } else {
                    return SystemToggleResult.Failed("Unable to read mobile data state")
                }
            }

            SystemToggleTarget.AIRPLANE -> {
                val res = shizuku.exec("settings", "get", "global", "airplane_mode_on")
                res.stdout.trim() == "1"
            }

            SystemToggleTarget.DND -> {
                val res = shizuku.exec("settings", "get", "global", "zen_mode")
                (res.stdout.trim().toIntOrNull() ?: 0) != 0
            }

            SystemToggleTarget.DARK_MODE -> {
                val res = shizuku.exec("cmd", "uimode", "night")
                val raw = res.stdout.trim().lowercase()
                if (res.isSuccess && raw.contains("yes")) true
                else if (res.isSuccess && raw.contains("no")) false
                else (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            }

            SystemToggleTarget.POWER_SAVE -> {
                val res = shizuku.exec("settings", "get", "global", "low_power")
                res.stdout.trim() == "1"
            }

            SystemToggleTarget.AUTO_ROTATE -> {
                val res = shizuku.exec("settings", "get", "system", "accelerometer_rotation")
                res.stdout.trim() == "1"
            }

            SystemToggleTarget.LOCATION -> {
                val res = shizuku.exec("settings", "get", "secure", "location_mode")
                (res.stdout.trim().toIntOrNull() ?: 0) != 0
            }

            SystemToggleTarget.NFC -> {
                val res = shizuku.exec("dumpsys", "nfc")
                res.stdout.contains("mState=on", ignoreCase = true)
            }

            SystemToggleTarget.AUTO_BRIGHTNESS -> {
                val res = shizuku.exec("settings", "get", "system", "screen_brightness_mode")
                res.stdout.trim() == "1"
            }
        }

        val nextEnabled = !currentEnabled
        val stateArg = if (nextEnabled) "enable" else "disable"
        val bitArg = if (nextEnabled) "1" else "0"

        val result = when (target) {
            SystemToggleTarget.WIFI -> shizuku.exec("svc", "wifi", stateArg)
            SystemToggleTarget.BLUETOOTH -> {
                val primary = shizuku.exec("svc", "bluetooth", stateArg)
                if (primary.isSuccess) primary
                else shizuku.exec("cmd", "bluetooth_manager", stateArg)
            }
            SystemToggleTarget.MOBILE_DATA -> shizuku.exec("svc", "data", stateArg)
            SystemToggleTarget.AIRPLANE -> shizuku.exec("cmd", "connectivity", "airplane-mode", stateArg)
            SystemToggleTarget.DND -> shizuku.exec("cmd", "notification", "set_dnd", if (nextEnabled) "on" else "off")
            SystemToggleTarget.DARK_MODE -> shizuku.exec("cmd", "uimode", "night", if (nextEnabled) "yes" else "no")
            SystemToggleTarget.POWER_SAVE -> shizuku.exec("settings", "put", "global", "low_power", bitArg)
            SystemToggleTarget.AUTO_ROTATE -> shizuku.exec("settings", "put", "system", "accelerometer_rotation", bitArg)
            SystemToggleTarget.LOCATION -> shizuku.exec("settings", "put", "secure", "location_mode", if (nextEnabled) "3" else "0")
            SystemToggleTarget.NFC -> shizuku.exec("svc", "nfc", stateArg)
            SystemToggleTarget.AUTO_BRIGHTNESS -> shizuku.exec("settings", "put", "system", "screen_brightness_mode", bitArg)
        }

        PrivilegedStateStore.invalidate()

        return if (result.isSuccess) {
            SystemToggleResult.Toggled(nextEnabled)
        } else {
            SystemToggleResult.Failed(result.stderr.ifBlank { "Exit code ${result.exitCode}" })
        }
    }

    private suspend fun readPrivilegedStateViaShizuku(context: Context): PrivilegedReadSnapshot? {
        val shizuku = container.shizuku
        if (shizuku.state.value !is ShizukuState.Connected) return null

        val cmd = listOf(
            "echo __ZEN=$(settings get global zen_mode 2>/dev/null)",
            "echo __ROT=$(settings get system accelerometer_rotation 2>/dev/null)",
            "echo __LOC=$(settings get secure location_mode 2>/dev/null)",
            "echo __AB=$(settings get system screen_brightness_mode 2>/dev/null)",
            "echo __RR=$(settings get system peak_refresh_rate 2>/dev/null)",
            "echo __NFC=$(dumpsys nfc 2>/dev/null | grep -m1 'mState=')",
            "echo __CPU=$(dumpsys cpuinfo 2>/dev/null | grep -m1 'TOTAL')",
            "echo __WIFI=$(cmd wifi status 2>/dev/null | grep -m1 'Wifi is connected')",
            "echo __BT=$(dumpsys bluetooth_manager 2>/dev/null | grep -E -m6 'mBatteryLevel|BatteryLevel|Active device:|mActiveDevice' )"
        ).joinToString("; ")

        val res = shizuku.exec("sh", "-c", cmd)
        if (!res.isSuccess && res.stdout.isBlank()) return null

        var dnd: Boolean? = null
        var autoRotate: Boolean? = null
        var location: Boolean? = null
        var autoBrightness: Boolean? = null
        var nfc: Boolean? = null
        var refreshRate: Int? = null
        var cpuPct: Float? = null
        var wifiSsid = ""
        var wifiRssi: Int? = null
        var btName = ""
        var btBattery: Int? = null

        val lines = res.stdout.lineSequence()
        for (line in lines) {
            when {
                line.startsWith("__ZEN=") -> {
                    val v = line.removePrefix("__ZEN=").trim().toIntOrNull()
                    if (v != null) dnd = v != 0
                }
                line.startsWith("__ROT=") -> {
                    val v = line.removePrefix("__ROT=").trim()
                    if (v == "0" || v == "1") autoRotate = v == "1"
                }
                line.startsWith("__LOC=") -> {
                    val v = line.removePrefix("__LOC=").trim().toIntOrNull()
                    if (v != null) location = v != 0
                }
                line.startsWith("__AB=") -> {
                    val v = line.removePrefix("__AB=").trim()
                    if (v == "0" || v == "1") autoBrightness = v == "1"
                }
                line.startsWith("__RR=") -> {
                    val v = line.removePrefix("__RR=").trim().toFloatOrNull()
                    if (v != null && v in 30f..240f) refreshRate = v.toInt()
                }
                line.startsWith("__NFC=") -> {
                    val v = line.removePrefix("__NFC=").trim().lowercase()
                    if (v.contains("mstate=on")) nfc = true
                    else if (v.contains("mstate=off")) nfc = false
                }
                line.startsWith("__CPU=") -> {
                    val m = CPU_TOTAL_RE.find(line)
                    m?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let {
                        cpuPct = (it / 100f).coerceIn(0f, 1f)
                    }
                }
                line.startsWith("__WIFI=") -> {
                    WIFI_SSID_RE.find(line)?.groupValues?.getOrNull(1)?.let {
                        if (it != "<unknown ssid>") wifiSsid = it.trim()
                    }
                    WIFI_RSSI_RE.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                        wifiRssi = it
                    }
                }
                line.startsWith("__BT=") -> {
                    val body = line.removePrefix("__BT=")
                    BT_BATTERY_RE.find(body)
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }?.let {
                            if (btBattery == null) btBattery = it
                        }
                    BT_ACTIVE_DEVICE_RE.find(body)
                        ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }?.let {
                            if (btName.isEmpty()) btName = it
                        }
                }
                btBattery == null && (line.contains("BatteryLevel", ignoreCase = true) || line.contains("mBatteryLevel", ignoreCase = true)) -> {
                    BT_BATTERY_RE.find(line)
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }?.let {
                            btBattery = it
                        }
                }
            }
        }

        return PrivilegedReadSnapshot(
            cpuUsedPct = cpuPct,
            btDeviceName = btName,
            btDeviceBatteryPct = btBattery,
            wifiSsid = wifiSsid,
            wifiRssiDbm = wifiRssi,
            dndEnabled = dnd,
            autoRotateEnabled = autoRotate,
            locationEnabled = location,
            nfcEnabled = nfc,
            autoBrightnessEnabled = autoBrightness,
            refreshRateHz = refreshRate,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private companion object {
        val CPU_TOTAL_RE = Regex("([0-9]+(?:\\.[0-9]+)?)%\\s*TOTAL")
        val WIFI_SSID_RE = Regex("SSID:\\s*\"?([^\",]+)\"?")
        val WIFI_RSSI_RE = Regex("RSSI:\\s*(-?\\d+)")
        val BT_BATTERY_RE = Regex("(?:mBatteryLevel|BatteryLevel)[=:\\s]+(\\d{1,3})")
        val BT_ACTIVE_DEVICE_RE = Regex("Active device:\\s*([^,(]+)")
    }
}
