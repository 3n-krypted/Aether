package dev.aether.core.shizuku

import android.os.Process
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.system.exitProcess

@Keep
class PrivilegedUserService : IPrivilegedService.Stub() {

    override fun destroy() {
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

            var stdout = ""
            var stderr = ""
            val stdoutThread = Thread {
                runCatching {
                    stdout = process.inputStream.bufferedReader().use { it.readText() }.trimEnd()
                }
            }
            val stderrThread = Thread {
                runCatching {
                    stderr = process.errorStream.bufferedReader().use { it.readText() }.trimEnd()
                }
            }
            stdoutThread.start()
            stderrThread.start()

            val exitCode = process.waitFor()
            stdoutThread.join(2000)
            stderrThread.join(2000)

            ShellResult(exitCode = exitCode, stdout = stdout, stderr = stderr)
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
        return try {
            val src = File(sourcePath)
            val dst = File(destinationPath)
            if (!src.exists()) {
                return ShellResult(1, "", "Source not found: $sourcePath")
            }
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            ShellResult(0, dst.absolutePath, "")
        } catch (t: Throwable) {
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
}
