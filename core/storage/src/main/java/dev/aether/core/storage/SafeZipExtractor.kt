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
        val canonicalPrefix = canonicalDestRoot.path + File.separator
        val extractedFiles = mutableListOf<File>()

        var entryCount = 0
        var totalBytesWritten = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > limits.maxEntries) {
                    throw ZipSecurityException("Archive exceeds maximum entry count (${limits.maxEntries})")
                }

                val targetFile = File(canonicalDestRoot, entry.name)
                val canonicalTarget = targetFile.canonicalFile
                if (!canonicalTarget.path.startsWith(canonicalPrefix) && canonicalTarget != canonicalDestRoot) {
                    throw ZipSecurityException("Zip Slip blocked: ${entry.name}")
                }

                if (entry.isDirectory) {
                    canonicalTarget.mkdirs()
                } else {
                    canonicalTarget.parentFile?.mkdirs()
                    var entryBytes = 0L
                    FileOutputStream(canonicalTarget).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            entryBytes += read
                            totalBytesWritten += read
                            if (entryBytes > limits.maxSingleEntryBytes) {
                                throw ZipSecurityException("Entry exceeds max size: ${entry.name}")
                            }
                            if (totalBytesWritten > limits.maxTotalBytes) {
                                throw ZipSecurityException("Archive exceeds total uncompressed size limit")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                    extractedFiles.add(canonicalTarget)
                }
                zis.closeEntry()
            }
        }
        return extractedFiles
    }
}
