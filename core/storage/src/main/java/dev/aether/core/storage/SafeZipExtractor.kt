package dev.aether.core.storage

import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ZipLimits(
    val maxEntries: Int = 500,
    val maxTotalBytes: Long = 50L * 1024L * 1024L,
    val maxSingleEntryBytes: Long = 20L * 1024L * 1024L
)

class ZipSecurityException(message: String) : SecurityException(message)

object SafeZipExtractor {

    private const val BUFFER_SIZE = 8192

    fun extract(
        inputStream: InputStream,
        destinationDir: File,
        limits: ZipLimits = ZipLimits()
    ): List<File> {
        if (!destinationDir.exists() && !destinationDir.mkdirs()) {
            throw IllegalStateException("Unable to create destination directory")
        }

        val canonicalDestRoot = destinationDir.canonicalFile
        val canonicalPrefix = if (canonicalDestRoot.path.endsWith(File.separator)) {
            canonicalDestRoot.path
        } else {
            canonicalDestRoot.path + File.separator
        }
        val extractedFiles = mutableListOf<File>()
        var currentTarget: File? = null

        var entryCount = 0
        var totalBytesWritten = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        try {
            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > limits.maxEntries) {
                        throw ZipSecurityException("Archive exceeds maximum entry count (${limits.maxEntries})")
                    }

                    val rawName = entry.name
                    if (rawName.isBlank() || rawName.contains('\u0000')) {
                        throw ZipSecurityException("Invalid archive entry name")
                    }
                    val normalizedName = rawName.replace('\\', File.separatorChar)
                    val targetFile = File(canonicalDestRoot, normalizedName)
                    val canonicalTarget = targetFile.canonicalFile
                    if (!canonicalTarget.path.startsWith(canonicalPrefix) && canonicalTarget != canonicalDestRoot) {
                        throw ZipSecurityException("Zip Slip blocked: $rawName")
                    }

                    if (entry.isDirectory) {
                        if (canonicalTarget != canonicalDestRoot) {
                            canonicalTarget.mkdirs()
                        }
                    } else {
                        if (canonicalTarget == canonicalDestRoot) {
                            throw ZipSecurityException("Invalid archive file entry: $rawName")
                        }
                        canonicalTarget.parentFile?.mkdirs()
                        currentTarget = canonicalTarget
                        var entryBytes = 0L
                        FileOutputStream(canonicalTarget).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read == -1) break
                                entryBytes += read
                                totalBytesWritten += read
                                if (entryBytes > limits.maxSingleEntryBytes) {
                                    throw ZipSecurityException("Entry exceeds max size: $rawName")
                                }
                                if (totalBytesWritten > limits.maxTotalBytes) {
                                    throw ZipSecurityException("Archive exceeds total uncompressed size limit")
                                }
                                fos.write(buffer, 0, read)
                            }
                        }
                        currentTarget = null
                        extractedFiles.add(canonicalTarget)
                    }
                    zis.closeEntry()
                }
            }
        } catch (t: Throwable) {
            currentTarget?.let { runCatching { it.delete() } }
            extractedFiles.forEach { runCatching { it.delete() } }
            throw t
        }
        return extractedFiles
    }
}
