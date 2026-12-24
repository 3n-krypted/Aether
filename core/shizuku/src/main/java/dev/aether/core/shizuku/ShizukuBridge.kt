package dev.aether.core.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class ShizukuBridge(
    context: Context,
    private val isDebuggable: Boolean,
    private val versionCode: Int
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ShizukuState>(ShizukuState.Unavailable)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    private var service: IPrivilegedService? = null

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
            if (binder != null && binder.pingBinder()) {
                val proxy = IPrivilegedService.Stub.asInterface(binder)
                service = proxy
                scope.launch {
                    val uid = runCatching { proxy.uid }.getOrDefault(-1)
                    _state.value = if (uid >= 0) {
                        ShizukuState.Connected(uid)
                    } else {
                        ShizukuState.Unavailable
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        _state.value = ShizukuState.Unavailable
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindUserService()
                } else {
                    _state.value = ShizukuState.Unauthorized
                }
            }
        }

    fun initialize() {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    fun refreshStatus(showToastOnCheck: Boolean = false) {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            service = null
            _state.value = ShizukuState.Unavailable
            if (showToastOnCheck) {
                showToast("Shizuku is INACTIVE. Please start Shizuku app first.")
            }
            return
        }

        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            service = null
            _state.value = ShizukuState.Unauthorized
            requestPermission()
            return
        }

        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            val uid = runCatching { current.uid }.getOrDefault(-1)
            if (uid >= 0) {
                _state.value = ShizukuState.Connected(uid)
                if (showToastOnCheck) showToast("Shizuku Connected (UID $uid)")
                return
            }
        }
        bindUserService()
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
        }.onFailure {
            showToast("Failed to request permission: ${it.message}")
        }
    }

    private fun showToast(message: String) {
        scope.launch(Dispatchers.Main) {
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    fun bindUserService() {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            _state.value = ShizukuState.Unavailable
            return
        }
        _state.value = ShizukuState.Connecting
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            _state.value = ShizukuState.Unavailable
        }
    }

    fun unbind() {
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        service = null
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
        private const val REQUEST_CODE_SHIZUKU = 1001
    }
}
