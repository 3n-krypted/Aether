package dev.aether.core.shizuku

import android.content.ComponentName
import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.Process
import android.util.Log
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.exitProcess

@Keep
class PrivilegedUserService : IPrivilegedService.Stub() {

    private val taskLock = Any()
    private val taskExecutor = Executors.newSingleThreadExecutor()
    private val dispatchPending = AtomicBoolean(false)

    @Volatile private var taskCallback: ITaskVisibilityCallback? = null
    @Volatile private var callbackDeathRecipient: IBinder.DeathRecipient? = null
    @Volatile private var registeredListenerProxy: Any? = null
    @Volatile private var lastTopState: String = ""

    @Volatile private var cachedAtmService: Any? = null
    @Volatile private var cachedMonitorMode: Int = MODE_INACTIVE

    override fun destroy() {
        clearTaskVisibilityCallbackInternal()
        runCatching { taskExecutor.shutdownNow() }
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun exec(command: Array<String>?): ShellResult {
        if (command.isNullOrEmpty()) {
            return ShellResult(exitCode = -1, stdout = "", stderr = "Empty command")
        }
        return try {
            val process = ProcessBuilder(*command)
                .redirectErrorStream(false)
                .start()

            val stdoutRef = AtomicReference("")
            val stderrRef = AtomicReference("")
            val stdoutThread = Thread {
                runCatching {
                    stdoutRef.set(process.inputStream.bufferedReader().use { it.readText() }.trimEnd())
                }
            }
            val stderrThread = Thread {
                runCatching {
                    stderrRef.set(process.errorStream.bufferedReader().use { it.readText() }.trimEnd())
                }
            }
            stdoutThread.start()
            stderrThread.start()

            val exitCode = process.waitFor()
            stdoutThread.join(2000)
            stderrThread.join(2000)

            ShellResult(exitCode = exitCode, stdout = stdoutRef.get(), stderr = stderrRef.get())
        } catch (t: Throwable) {
            ShellResult(exitCode = -1, stdout = "", stderr = t.message ?: t.javaClass.simpleName)
        }
    }

    override fun listFiles(path: String?): Array<String> {
        if (path.isNullOrBlank()) return emptyArray()
        return try {
            val dir = File(path)
            dir.listFiles()?.map { it.absolutePath }?.sorted()?.toTypedArray() ?: emptyArray()
        } catch (_: Throwable) {
            emptyArray()
        }
    }

    override fun copyFile(sourcePath: String?, destinationPath: String?): ShellResult {
        if (sourcePath.isNullOrBlank() || destinationPath.isNullOrBlank()) {
            return ShellResult(-1, "", "Invalid source or destination path")
        }
        val dst = File(destinationPath)
        val createdDst = !dst.exists()
        return try {
            val src = File(sourcePath)
            if (!src.exists()) {
                return ShellResult(1, "", "Source not found: $sourcePath")
            }
            if (src.canonicalFile == dst.canonicalFile) {
                return ShellResult(0, dst.absolutePath, "")
            }
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            ShellResult(0, dst.absolutePath, "")
        } catch (t: Throwable) {
            if (createdDst) {
                runCatching { dst.delete() }
            }
            ShellResult(-1, "", t.message ?: t.javaClass.simpleName)
        }
    }

    override fun mkdirs(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return try {
            val dir = File(path)
            dir.exists() || dir.mkdirs()
        } catch (_: Throwable) {
            false
        }
    }

    override fun deletePath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return try {
            val target = File(path)
            if (!target.exists()) true else target.deleteRecursively()
        } catch (_: Throwable) {
            false
        }
    }

    override fun setTaskVisibilityCallback(callback: ITaskVisibilityCallback?): Int {
        if (callback == null) {
            clearTaskVisibilityCallbackInternal()
            return MODE_INACTIVE
        }
        return synchronized(taskLock) {
            clearTaskVisibilityCallbackLocked()
            taskCallback = callback
            val deathRecipient = IBinder.DeathRecipient {
                clearTaskVisibilityCallbackInternal()
            }
            callbackDeathRecipient = deathRecipient
            runCatching { callback.asBinder().linkToDeath(deathRecipient, 0) }

            val mode = tryRegisterTaskStackListenerLocked()
            cachedMonitorMode = mode
            runCatching { callback.onMonitoringStateChanged(mode) }
            scheduleTopTaskDispatch(forceEmit = true)
            mode
        }
    }

    override fun clearTaskVisibilityCallback() {
        clearTaskVisibilityCallbackInternal()
    }

    override fun queryHomeVisibilityState(): String {
        return readTopActivityEncoded().orEmpty()
    }

    private fun clearTaskVisibilityCallbackInternal() {
        synchronized(taskLock) {
            clearTaskVisibilityCallbackLocked()
        }
    }

    private fun clearTaskVisibilityCallbackLocked() {
        val oldProxy = registeredListenerProxy
        registeredListenerProxy = null
        if (oldProxy != null) {
            runCatching {
                val atm = getAtmService()
                if (atm != null) {
                    val listenerClass = Class.forName("android.app.ITaskStackListener")
                    val unregister = atm.javaClass.getMethod("unregisterTaskStackListener", listenerClass)
                    unregister.invoke(atm, oldProxy)
                }
            }
        }
        val oldCallback = taskCallback
        val oldRecipient = callbackDeathRecipient
        taskCallback = null
        callbackDeathRecipient = null
        if (oldCallback != null && oldRecipient != null) {
            runCatching { oldCallback.asBinder().unlinkToDeath(oldRecipient, 0) }
        }
        lastTopState = ""
        cachedMonitorMode = MODE_INACTIVE
    }

    private fun tryRegisterTaskStackListenerLocked(): Int {
        val atm = getAtmService() ?: return MODE_INACTIVE
        val listenerResult = runCatching {
            val listenerClass = Class.forName("android.app.ITaskStackListener")
            val stubClass = Class.forName("android.app.ITaskStackListener\$Stub")
            val descriptor = stubClass.getDeclaredField("DESCRIPTOR").apply { isAccessible = true }.get(null) as? String
                ?: "android.app.ITaskStackListener"

            val interestingCodes = HashSet<Int>()
            listOf(
                "TRANSACTION_onTaskStackChanged",
                "TRANSACTION_onTaskMovedToFront",
                "TRANSACTION_onTaskFocusChanged",
                "TRANSACTION_onTaskRemoved"
            ).forEach { fieldName ->
                runCatching {
                    val f = stubClass.getDeclaredField(fieldName).apply { isAccessible = true }
                    interestingCodes.add(f.getInt(null))
                }
            }
            if (interestingCodes.isEmpty()) {
                return@runCatching if (readTopActivityEncoded() != null) MODE_BINDER_FALLBACK else MODE_INACTIVE
            }

            lateinit var proxyObj: Any
            val binder = object : Binder() {
                override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                    if (code == INTERFACE_TRANSACTION) {
                        reply?.writeString(descriptor)
                        return true
                    }
                    if (code in interestingCodes) {
                        runCatching { data.enforceInterface(descriptor) }
                        scheduleTopTaskDispatch(forceEmit = false)
                        return true
                    }
                    if (code in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) {
                        runCatching { data.enforceInterface(descriptor) }
                        return true
                    }
                    return super.onTransact(code, data, reply, flags)
                }
            }

            proxyObj = Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass)
            ) { proxy, method, args ->
                when (method.name) {
                    "asBinder" -> binder
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    "toString" -> "AetherTaskStackListenerProxy"
                    else -> null
                }
            }
            runCatching { binder.attachInterface(proxyObj as IInterface, descriptor) }

            val registerMethod = atm.javaClass.getMethod("registerTaskStackListener", listenerClass)
            registerMethod.invoke(atm, proxyObj)
            registeredListenerProxy = proxyObj
            MODE_PUSH_LISTENER
        }

        return listenerResult.getOrElse { err ->
            Log.w(TAG, "ITaskStackListener unavailable (${err.javaClass.simpleName}): ${err.message}")
            if (readTopActivityEncoded() != null) MODE_BINDER_FALLBACK else MODE_INACTIVE
        }
    }

    private fun scheduleTopTaskDispatch(forceEmit: Boolean) {
        if (!forceEmit && !dispatchPending.compareAndSet(false, true)) return
        runCatching {
            taskExecutor.execute {
                dispatchPending.set(false)
                val cb = taskCallback ?: return@execute
                val encoded = readTopActivityEncoded() ?: return@execute
                if (!forceEmit && encoded == lastTopState) return@execute
                lastTopState = encoded
                val sep = encoded.indexOf('|')
                val pkg = if (sep >= 0) encoded.substring(0, sep) else encoded
                val isHome = if (sep >= 0) encoded.substring(sep + 1) == "1" else false
                runCatching {
                    cb.onTopPackageChanged(pkg, isHome)
                }.onFailure {
                    clearTaskVisibilityCallbackInternal()
                }
            }
        }
    }

    private fun getAtmService(): Any? {
        cachedAtmService?.let { return it }
        val atm = runCatching {
            val atmClass = Class.forName("android.app.ActivityTaskManager")
            atmClass.getMethod("getService").invoke(null)
        }.getOrNull() ?: runCatching {
            val amClass = Class.forName("android.app.ActivityManager")
            amClass.getMethod("getService").invoke(null)
        }.getOrNull()
        if (atm != null) cachedAtmService = atm
        return atm
    }

    private fun readTopActivityEncoded(): String? {
        val atm = getAtmService() ?: return null
        // Primary: getFocusedRootTaskInfo (Android 12+)
        val rootInfo = runCatching {
            atm.javaClass.getMethod("getFocusedRootTaskInfo").invoke(atm)
        }.getOrNull()
        if (rootInfo != null) {
            extractTaskInfoEncoded(rootInfo)?.let { return it }
        }
        // Fallback: getTasks overloads across Android 10-17
        val tasks = readFirstTaskList(atm)
        val first = tasks?.firstOrNull() ?: return null
        return extractTaskInfoEncoded(first)
    }

    private fun readFirstTaskList(atm: Any): List<*>? {
        val methods = atm.javaClass.methods.filter { it.name == "getTasks" }
        val candidates = listOf(
            listOf(Int::class.javaPrimitiveType),
            listOf(Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType),
            listOf(Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        )
        for (sig in candidates) {
            val match = methods.firstOrNull { m -> m.parameterTypes.toList() == sig } ?: continue
            val args: Array<Any> = when (sig.size) {
                1 -> arrayOf(1)
                3 -> arrayOf(1, false, false)
                else -> arrayOf(1, false, false, 0)
            }
            val res = runCatching { match.invoke(atm, *args) as? List<*> }.getOrNull()
            if (!res.isNullOrEmpty()) return res
        }
        return null
    }

    private fun extractTaskInfoEncoded(taskInfo: Any): String? {
        val topComponent = runCatching {
            val field = findField(taskInfo.javaClass, "topActivity")
            field?.get(taskInfo) as? ComponentName
        }.getOrNull() ?: runCatching {
            val field = findField(taskInfo.javaClass, "baseActivity")
            field?.get(taskInfo) as? ComponentName
        }.getOrNull() ?: return null

        val pkg = topComponent.packageName
        if (pkg.isBlank()) return null

        val activityType = runCatching {
            val directMethod = taskInfo.javaClass.methods.firstOrNull {
                it.name == "getActivityType" && it.parameterCount == 0
            }
            if (directMethod != null) {
                directMethod.invoke(taskInfo) as? Int
            } else {
                val cfg = findField(taskInfo.javaClass, "configuration")?.get(taskInfo)
                val winCfg = cfg?.let { findField(it.javaClass, "windowConfiguration")?.get(it) }
                winCfg?.javaClass?.getMethod("getActivityType")?.invoke(winCfg) as? Int
            }
        }.getOrNull()

        val isHome = activityType == ACTIVITY_TYPE_HOME
        return "$pkg|${if (isHome) "1" else "0"}"
    }

    private fun findField(startClass: Class<*>, name: String): java.lang.reflect.Field? {
        var cur: Class<*>? = startClass
        while (cur != null) {
            runCatching {
                return cur.getDeclaredField(name).apply { isAccessible = true }
            }
            cur = cur.superclass
        }
        return null
    }

    companion object {
        private const val TAG = "AetherPrivTask"
        private const val ACTIVITY_TYPE_HOME = 2
        const val MODE_INACTIVE = 0
        const val MODE_PUSH_LISTENER = 1
        const val MODE_BINDER_FALLBACK = 2
    }
}
