package dev.aether.core.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

class ShizukuBridge(
    context: Context,
    private val isDebuggable: Boolean,
    private val versionCode: Int
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bindLock = Any()
    private val initialized = AtomicBoolean(false)

    private val _state = MutableStateFlow<ShizukuState>(ShizukuState.Unavailable)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    private var service: IPrivilegedService? = null

    @Volatile
    private var isBinding: Boolean = false

    @Volatile
    private var bindStartedAtMs: Long = 0L

    @Volatile
    private var attachRetryAttempt: Int = 0

    @Volatile
    private var attachRetryJob: Job? = null

    @Volatile
    var onTaskVisibilityChanged: ((packageName: String, isHomeActivity: Boolean) -> Unit)? = null

    @Volatile
    var onTaskMonitorModeChanged: ((Int) -> Unit)? = null

    @Volatile
    private var taskMonitoringRequested: Boolean = false

    private val taskVisibilityCallback = object : ITaskVisibilityCallback.Stub() {
        override fun onTopPackageChanged(packageName: String?, isHomeActivity: Boolean) {
            val pkg = packageName.orEmpty()
            if (pkg.isNotBlank()) {
                onTaskVisibilityChanged?.invoke(pkg, isHomeActivity)
            }
        }

        override fun onMonitoringStateChanged(mode: Int) {
            onTaskMonitorModeChanged?.invoke(mode)
        }
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, PrivilegedUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("privileged")
            .debuggable(isDebuggable)
            .version(versionCode)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            synchronized(bindLock) {
                isBinding = false
                bindStartedAtMs = 0L
                attachRetryAttempt = 0
                attachRetryJob?.cancel()
                attachRetryJob = null
            }
            if (binder != null && binder.pingBinder()) {
                val proxy = IPrivilegedService.Stub.asInterface(binder)
                service = proxy
                scope.launch {
                    val uid = runCatching { proxy.uid }.getOrDefault(-1)
                    if (service !== proxy) return@launch
                    if (uid >= 0) {
                        _state.value = ShizukuState.Connected(uid)
                        if (taskMonitoringRequested) {
                            registerTaskVisibilityCallbackInternal(proxy)
                        }
                    } else {
                        service = null
                        _state.value = ShizukuState.Unavailable
                        onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
            synchronized(bindLock) {
                isBinding = false
                bindStartedAtMs = 0L
            }
            scheduleAttachRetry(delayMs = ATTACH_SETTLE_DELAY_MS)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        // Defer slightly so Shizuku's client attachApplication finishes before bindUserService.
        scheduleAttachRetry(delayMs = ATTACH_SETTLE_DELAY_MS, resetAttempts = true)
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        resetBindTracking()
        _state.value = ShizukuState.Unavailable
        onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    scheduleAttachRetry(delayMs = 150L, resetAttempts = true)
                } else {
                    _state.value = ShizukuState.Unauthorized
                }
            }
        }

    fun initialize() {
        if (!initialized.compareAndSet(false, true)) return
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        // Check binder off main thread; sticky listener also handles arrival.
        scope.launch {
            if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                scheduleAttachRetry(delayMs = ATTACH_SETTLE_DELAY_MS, resetAttempts = true)
            }
        }
    }

    private fun resetBindTracking() {
        synchronized(bindLock) {
            isBinding = false
            bindStartedAtMs = 0L
            attachRetryAttempt = 0
            attachRetryJob?.cancel()
            attachRetryJob = null
        }
    }

    private fun scheduleAttachRetry(delayMs: Long, resetAttempts: Boolean = false) {
        synchronized(bindLock) {
            if (resetAttempts) {
                attachRetryAttempt = 0
            }
            if (attachRetryJob?.isActive == true && !resetAttempts) {
                return
            }
            attachRetryJob?.cancel()
            attachRetryJob = scope.launch {
                delay(delayMs)
                refreshStatusInternal(showToastOnCheck = false, fromRetry = true)
            }
        }
    }

    private fun isTransientAttachError(error: Throwable): Boolean {
        val msg = error.message.orEmpty()
        return msg.contains("not an attached client", ignoreCase = true) ||
            msg.contains("not attached", ignoreCase = true) ||
            msg.contains("binder haven't been received", ignoreCase = true)
    }

    fun refreshStatus(showToastOnCheck: Boolean = false) {
        scope.launch {
            refreshStatusInternal(showToastOnCheck = showToastOnCheck, fromRetry = false)
        }
    }

    private fun refreshStatusInternal(showToastOnCheck: Boolean, fromRetry: Boolean) {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            service = null
            resetBindTracking()
            _state.value = ShizukuState.Unavailable
            if (showToastOnCheck) {
                showToast("Shizuku is INACTIVE. Please start Shizuku app first.")
            }
            return
        }

        val permissionResult = runCatching { Shizuku.checkSelfPermission() }
        val permission = permissionResult.getOrElse { err ->
            Log.w(TAG, "Shizuku checkSelfPermission failed (${err.javaClass.simpleName}): ${err.message}")
            if (attachRetryAttempt < ATTACH_RETRY_DELAYS_MS.size) {
                val nextDelay = ATTACH_RETRY_DELAYS_MS[attachRetryAttempt]
                attachRetryAttempt++
                _state.value = ShizukuState.Connecting
                scheduleAttachRetry(delayMs = nextDelay)
            } else {
                service = null
                resetBindTracking()
                _state.value = ShizukuState.Unavailable
                onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
                if (showToastOnCheck) {
                    showToast("Shizuku is still starting. Please try again.")
                }
            }
            return
        }

        if (permission != PackageManager.PERMISSION_GRANTED) {
            service = null
            resetBindTracking()
            _state.value = ShizukuState.Unauthorized
            if (showToastOnCheck) {
                requestPermission()
            }
            return
        }

        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            val uid = runCatching { current.uid }.getOrDefault(-1)
            if (uid >= 0) {
                resetBindTracking()
                _state.value = ShizukuState.Connected(uid)
                if (showToastOnCheck) showToast("Shizuku Connected (UID $uid)")
                return
            }
        }
        bindUserService(fromRetry = fromRetry)
    }

    fun requestPermission() {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            _state.value = ShizukuState.Unavailable
            showToast("Shizuku is INACTIVE. Open Shizuku app and start the service first.")
            return
        }
        runCatching {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindUserService()
                showToast("Shizuku permission granted. Connecting...")
            } else if (!Shizuku.isPreV11()) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                showToast("Requesting Shizuku permission... Check Shizuku Manager app if prompt does not appear.")
            }
        }.onFailure { err ->
            Log.w(TAG, "requestPermission failed: ${err.message}")
            if (isTransientAttachError(err)) {
                showToast("Shizuku is still attaching. Please try again in a moment.")
                scheduleAttachRetry(delayMs = ATTACH_SETTLE_DELAY_MS)
            } else {
                showToast("Failed to request permission: ${err.message}")
            }
        }
    }

    private fun showToast(message: String) {
        scope.launch(Dispatchers.Main) {
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    fun bindUserService() {
        bindUserService(fromRetry = false)
    }

    private fun bindUserService(fromRetry: Boolean) {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            resetBindTracking()
            _state.value = ShizukuState.Unavailable
            return
        }
        val now = System.currentTimeMillis()
        synchronized(bindLock) {
            if (isBinding && (now - bindStartedAtMs) < BIND_STALE_TIMEOUT_MS && !fromRetry) {
                return
            }
            isBinding = true
            bindStartedAtMs = now
        }
        _state.value = ShizukuState.Connecting
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure { err ->
            Log.w(TAG, "bindUserService failed (${err.javaClass.simpleName}): ${err.message}")
            synchronized(bindLock) {
                isBinding = false
                bindStartedAtMs = 0L
            }
            if (attachRetryAttempt < ATTACH_RETRY_DELAYS_MS.size) {
                val nextDelay = ATTACH_RETRY_DELAYS_MS[attachRetryAttempt]
                attachRetryAttempt++
                scheduleAttachRetry(delayMs = nextDelay)
            } else {
                _state.value = ShizukuState.Unavailable
            }
        }
    }

    fun unbind() {
        resetBindTracking()
        val proxy = service
        if (proxy != null) {
            runCatching { proxy.clearTaskVisibilityCallback() }
        }
        onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        service = null
    }

    fun enableTaskVisibilityMonitoring(enabled: Boolean) {
        taskMonitoringRequested = enabled
        val proxy = service
        if (proxy == null || !proxy.asBinder().pingBinder()) {
            if (!enabled) {
                onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
            }
            return
        }
        scope.launch {
            if (enabled) {
                registerTaskVisibilityCallbackInternal(proxy)
            } else {
                runCatching { proxy.clearTaskVisibilityCallback() }
                onTaskMonitorModeChanged?.invoke(PrivilegedUserService.MODE_INACTIVE)
            }
        }
    }

    private fun registerTaskVisibilityCallbackInternal(proxy: IPrivilegedService) {
        val mode = runCatching {
            proxy.setTaskVisibilityCallback(taskVisibilityCallback)
        }.getOrElse { err ->
            Log.w(TAG, "setTaskVisibilityCallback failed (${err.javaClass.simpleName}): ${err.message}")
            PrivilegedUserService.MODE_INACTIVE
        }
        onTaskMonitorModeChanged?.invoke(mode)
    }

    suspend fun queryHomeVisibilityState(): Pair<String, Boolean>? = withContext(Dispatchers.IO) {
        val proxy = service ?: return@withContext null
        val encoded = runCatching { proxy.queryHomeVisibilityState() }.getOrNull().orEmpty()
        if (encoded.isBlank()) return@withContext null
        val sep = encoded.indexOf('|')
        val pkg = if (sep >= 0) encoded.substring(0, sep) else encoded
        if (pkg.isBlank()) return@withContext null
        val isHome = if (sep >= 0) encoded.substring(sep + 1) == "1" else false
        pkg to isHome
    }

    suspend fun exec(vararg command: String): ShellResult = withContext(Dispatchers.IO) {
        val proxy = service ?: return@withContext ShellResult(-1, "", "Shizuku service not connected")
        runCatching {
            proxy.exec(arrayOf(*command))
        }.getOrElse {
            ShellResult(-1, "", it.message ?: "IPC failure")
        }
    }

    suspend fun execShell(script: String): ShellResult = exec("sh", "-c", script)

    suspend fun listFiles(path: String): List<String> = withContext(Dispatchers.IO) {
        val proxy = service ?: return@withContext emptyList()
        runCatching { proxy.listFiles(path).toList() }.getOrDefault(emptyList())
    }

    suspend fun copyFile(sourcePath: String, destinationPath: String): ShellResult =
        withContext(Dispatchers.IO) {
            val proxy = service ?: return@withContext ShellResult(-1, "", "Shizuku service not connected")
            runCatching { proxy.copyFile(sourcePath, destinationPath) }.getOrElse {
                ShellResult(-1, "", it.message ?: "IPC failure")
            }
        }

    suspend fun mkdirs(path: String): Boolean = withContext(Dispatchers.IO) {
        val proxy = service ?: return@withContext false
        runCatching { proxy.mkdirs(path) }.getOrDefault(false)
    }

    suspend fun deletePath(path: String): Boolean = withContext(Dispatchers.IO) {
        val proxy = service ?: return@withContext false
        runCatching { proxy.deletePath(path) }.getOrDefault(false)
    }

    suspend fun runSelfSetup(): SelfSetupReport = withContext(Dispatchers.IO) {
        val pkg = appContext.packageName
        val idleRes = exec("dumpsys", "deviceidle", "whitelist", "+$pkg")
        val opsBg = exec("cmd", "appops", "set", pkg, "RUN_ANY_IN_BACKGROUND", "allow")
        val opsStorage = exec("cmd", "appops", "set", pkg, "MANAGE_EXTERNAL_STORAGE", "allow")

        val summary = buildString {
            append("deviceidle=${idleRes.exitCode}")
            append(" bg=${opsBg.exitCode}")
            append(" storage=${opsStorage.exitCode}")
        }
        SelfSetupReport(
            batteryWhitelistOk = idleRes.isSuccess,
            appOpsOk = opsBg.isSuccess,
            detail = summary
        )
    }

    companion object {
        private const val TAG = "ShizukuBridge"
        private const val REQUEST_CODE_SHIZUKU = 1001
        private const val ATTACH_SETTLE_DELAY_MS = 250L
        private const val BIND_STALE_TIMEOUT_MS = 5_000L
        private val ATTACH_RETRY_DELAYS_MS = longArrayOf(250L, 600L, 1200L)
    }
}
