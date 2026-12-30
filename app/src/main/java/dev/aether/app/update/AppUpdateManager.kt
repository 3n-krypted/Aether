package dev.aether.app.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.shizuku.ShizukuState
import dev.aether.core.storage.PreferencesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal

class AppUpdateManager(
    context: Context,
    private val preferences: PreferencesStore,
    private val shizuku: ShizukuBridge,
    val currentVersionName: String
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()
    @Volatile
    private var downloadJob: Job? = null

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val updatesDir: File
        get() = File(appContext.cacheDir, "updates").apply { if (!exists()) mkdirs() }

    private val shizukuStageDir: File
        get() = File(appContext.externalCacheDir ?: appContext.cacheDir, "ota_stage").apply {
            if (!exists()) mkdirs()
        }

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _showSheet = MutableStateFlow(false)
    val showSheet: StateFlow<Boolean> = _showSheet.asStateFlow()

    @Volatile
    private var latestRelease: ReleaseInfo? = null

    @Volatile
    private var verifiedApkFile: File? = null

    @Volatile
    private var lastAutoShownTagInSession: String? = null

    suspend fun cleanupOldApks() = withContext(Dispatchers.IO) {
        val activeRelease = latestRelease
        val keepName = if (
            activeRelease != null &&
            SemanticVersion.isNewer(activeRelease.tagName, currentVersionName) &&
            verifiedApkFile?.exists() == true
        ) {
            verifiedApkFile?.name
        } else {
            null
        }

        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                if (keepName == null || file.name != keepName) {
                    runCatching { file.delete() }
                }
            }
        }
        shizukuStageDir.listFiles()?.forEach { file ->
            runCatching { file.deleteRecursively() }
        }
    }

    fun openUpdateSheetIfAvailable(): Boolean {
        val release = latestRelease ?: return false
        if (!SemanticVersion.isNewer(release.tagName, currentVersionName)) return false
        if (_state.value !is UpdateUiState.Downloading &&
            _state.value !is UpdateUiState.Verifying &&
            _state.value !is UpdateUiState.Installing
        ) {
            _state.value = UpdateUiState.Available(
                release = release,
                cachedApkPath = verifiedApkFile?.takeIf { it.isFile }?.absolutePath
            )
        }
        _showSheet.value = true
        return true
    }

    fun dismissSheet(rememberDismissal: Boolean = false) {
        _showSheet.value = false
        val release = latestRelease
        if (release != null) {
            lastAutoShownTagInSession = release.tagName
        }
        if (rememberDismissal && release != null) {
            scope.launch {
                preferences.set(KEY_DISMISSED_TAG, release.tagName)
            }
        }
    }

    private suspend fun handleAvailableRelease(
        release: ReleaseInfo,
        manual: Boolean,
        dismissedTag: String
    ) {
        latestRelease = release
        val existingApk = findCachedApkFor(release)
        verifiedApkFile = existingApk
        val currentState = _state.value
        if (currentState !is UpdateUiState.Downloading &&
            currentState !is UpdateUiState.Verifying &&
            currentState !is UpdateUiState.Installing
        ) {
            _state.value = UpdateUiState.Available(
                release = release,
                cachedApkPath = existingApk?.absolutePath
            )
        }
        if (manual || (dismissedTag != release.tagName && lastAutoShownTagInSession != release.tagName)) {
            lastAutoShownTagInSession = release.tagName
            _showSheet.value = true
        }
        maybeNotifyUpdateAvailable(release)
    }

    suspend fun checkForUpdates(manual: Boolean): UpdateCheckOutcome = checkMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val prefs = preferences.dataStore.data.first()
            val lastCheck = prefs[KEY_LAST_CHECK_MILLIS] ?: 0L
            val cachedEtag = prefs[KEY_LAST_ETAG].orEmpty()
            val cachedBody = prefs[KEY_LAST_RELEASE_JSON].orEmpty()
            val dismissedTag = prefs[KEY_DISMISSED_TAG].orEmpty()

            if (!manual && lastCheck > 0L && (now - lastCheck) < AUTO_CHECK_COOLDOWN_MS) {
                val cachedRelease = parseRelease(cachedBody)
                if (cachedRelease != null && SemanticVersion.isNewer(cachedRelease.tagName, currentVersionName)) {
                    handleAvailableRelease(
                        release = cachedRelease,
                        manual = false,
                        dismissedTag = dismissedTag
                    )
                    return@withContext UpdateCheckOutcome.UpdateAvailable(cachedRelease)
                }
                return@withContext UpdateCheckOutcome.SkippedCooldown
            }

            if (manual || _state.value is UpdateUiState.Idle) {
                _state.value = UpdateUiState.Checking
            }

            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(
                    url = RELEASES_LATEST_URL,
                    accept = "application/vnd.github+json",
                    allowRedirectHosts = false
                ).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    if (cachedEtag.isNotBlank() && cachedBody.isNotBlank()) {
                        setRequestProperty("If-None-Match", cachedEtag)
                    }
                }

                val code = conn.responseCode
                preferences.set(KEY_LAST_CHECK_MILLIS, now)

                val releaseJson: String = when (code) {
                    HttpURLConnection.HTTP_OK -> {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val etag = conn.getHeaderField("ETag")?.trim().orEmpty()
                        if (etag.isNotBlank()) {
                            preferences.set(KEY_LAST_ETAG, etag)
                        } else {
                            preferences.remove(KEY_LAST_ETAG)
                        }
                        preferences.set(KEY_LAST_RELEASE_JSON, body)
                        body
                    }

                    HttpURLConnection.HTTP_NOT_MODIFIED -> {
                        if (cachedBody.isBlank()) {
                            preferences.remove(KEY_LAST_ETAG)
                            return@withContext fallbackUpToDate(now, manual)
                        }
                        cachedBody
                    }

                    HttpURLConnection.HTTP_NOT_FOUND -> {
                        latestRelease = null
                        _state.value = UpdateUiState.UpToDate(now)
                        return@withContext UpdateCheckOutcome.NoReleasesYet
                    }

                    else -> {
                        val msg = readErrorSnippet(conn, code)
                        if (manual) {
                            _state.value = UpdateUiState.Error(msg, latestRelease)
                        } else if (_state.value is UpdateUiState.Checking) {
                            _state.value = UpdateUiState.Idle
                        }
                        return@withContext UpdateCheckOutcome.Failed(msg)
                    }
                }

                val release = parseRelease(releaseJson)
                if (release == null) {
                    return@withContext fallbackUpToDate(now, manual)
                }

                if (SemanticVersion.isNewer(release.tagName, currentVersionName)) {
                    handleAvailableRelease(
                        release = release,
                        manual = manual,
                        dismissedTag = dismissedTag
                    )
                    UpdateCheckOutcome.UpdateAvailable(release)
                } else {
                    latestRelease = null
                    verifiedApkFile = null
                    cleanupOldApks()
                    _state.value = UpdateUiState.UpToDate(now)
                    UpdateCheckOutcome.UpToDate
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "Could not check for updates"
                if (manual) {
                    _state.value = UpdateUiState.Error(msg, latestRelease)
                } else if (_state.value is UpdateUiState.Checking) {
                    _state.value = UpdateUiState.Idle
                }
                UpdateCheckOutcome.Failed(msg)
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun startUpdate(release: ReleaseInfo) {
        if (downloadJob?.isActive == true) return
        _showSheet.value = true
        downloadJob = scope.launch {
            runUpdatePipeline(release)
        }
    }

    fun installCachedOrDownload(release: ReleaseInfo) {
        val cached = verifiedApkFile?.takeIf { it.isFile } ?: findCachedApkFor(release)
        if (cached != null && cached.isFile) {
            if (downloadJob?.isActive == true) return
            _showSheet.value = true
            downloadJob = scope.launch {
                installVerifiedApk(release, cached)
            }
        } else {
            startUpdate(release)
        }
    }

    fun cancelDownload() {
        val previousJob = downloadJob
        downloadJob = null
        previousJob?.cancel()
        val release = latestRelease
        if (release != null) {
            scope.launch {
                previousJob?.join()
                if (downloadJob == null) {
                    updatesDir.listFiles()?.forEach { file ->
                        if (file.isFile && file.name.endsWith(".part")) {
                            runCatching { file.delete() }
                        }
                    }
                }
            }
            _state.value = UpdateUiState.Available(
                release = release,
                cachedApkPath = verifiedApkFile?.takeIf { it.isFile }?.absolutePath
            )
        } else {
            _state.value = UpdateUiState.Idle
        }
    }

    private suspend fun runUpdatePipeline(release: ReleaseInfo) = withContext(Dispatchers.IO) {
        val safeName = sanitizeApkFileName(release.apkName, release.tagName)
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        try {
            if (release.sha256Url.isNullOrBlank()) {
                _state.value = UpdateUiState.Available(
                    release = release,
                    errorMessage = "Release is missing SHA-256 checksum file. Update blocked for safety."
                )
                return@withContext
            }
            if (!isAllowedReleaseAssetUrl(release.apkUrl) || !isAllowedReleaseAssetUrl(release.sha256Url)) {
                _state.value = UpdateUiState.Available(
                    release = release,
                    errorMessage = "Update URL failed HTTPS GitHub host verification. Update blocked for safety."
                )
                return@withContext
            }

            // Remove older APKs before downloading the new one
            updatesDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name != safeName && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                    runCatching { file.delete() }
                }
            }
            if (partFile.exists()) partFile.delete()
            if (finalFile.exists()) finalFile.delete()

            _state.value = UpdateUiState.Downloading(
                release = release,
                bytesDownloaded = 0L,
                totalBytes = release.apkSizeBytes,
                progress = 0f
            )

            val sha256Hex = streamDownloadWithRedirects(
                url = release.apkUrl,
                destFile = partFile,
                expectedSize = release.apkSizeBytes
            ) { downloaded, total ->
                val effectiveTotal = if (total > 0L) total else release.apkSizeBytes
                val frac = if (effectiveTotal > 0L) {
                    (downloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                _state.value = UpdateUiState.Downloading(
                    release = release,
                    bytesDownloaded = downloaded,
                    totalBytes = effectiveTotal,
                    progress = frac
                )
            }

            _state.value = UpdateUiState.Verifying(release)
            val expectedSha = fetchExpectedSha256(release.sha256Url)
            if (expectedSha == null) {
                partFile.delete()
                _state.value = UpdateUiState.Available(
                    release = release,
                    errorMessage = "Could not fetch SHA-256 checksum file."
                )
                return@withContext
            }
            if (!expectedSha.equals(sha256Hex, ignoreCase = true)) {
                partFile.delete()
                _state.value = UpdateUiState.Available(
                    release = release,
                    errorMessage = "Checksum mismatch. Download deleted for safety."
                )
                return@withContext
            }

            val pkgSigError = verifyApkIdentityAndSignature(partFile)
            if (pkgSigError != null) {
                partFile.delete()
                verifiedApkFile = null
                _state.value = UpdateUiState.Available(
                    release = release,
                    errorMessage = pkgSigError
                )
                return@withContext
            }

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            verifiedApkFile = finalFile

            installVerifiedApk(release, finalFile)
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            _state.value = UpdateUiState.Available(
                release = release,
                errorMessage = t.message?.takeIf { it.isNotBlank() } ?: "Update download failed."
            )
        }
    }

    private suspend fun installVerifiedApk(release: ReleaseInfo, apkFile: File) = withContext(Dispatchers.IO) {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            verifiedApkFile = null
            _state.value = UpdateUiState.Available(
                release = release,
                errorMessage = "Downloaded APK is missing. Please retry."
            )
            return@withContext
        }

        val identityError = verifyApkIdentityAndSignature(apkFile)
        if (identityError != null) {
            runCatching { apkFile.delete() }
            verifiedApkFile = null
            _state.value = UpdateUiState.Available(
                release = release,
                errorMessage = identityError
            )
            return@withContext
        }

        // 1. Try silent install via Shizuku when connected
        var shizukuFailureReason: String? = null
        if (shizuku.state.value is ShizukuState.Connected) {
            _state.value = UpdateUiState.Installing(release = release, viaShizuku = true)
            val shizukuResult = tryInstallViaShizuku(apkFile)
            if (shizukuResult.ok) {
                return@withContext
            }
            shizukuFailureReason = shizukuResult.reason ?: "unknown error"
            Log.w(TAG, "Shizuku silent install failed; falling back to Android installer: $shizukuFailureReason")
        }

        // 2. Clean fallback to standard Android PackageInstaller / FileProvider
        _state.value = UpdateUiState.Installing(release = release, viaShizuku = false)
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(settingsIntent) }
            val permissionMessage = if (shizukuFailureReason != null) {
                "Shizuku install failed ($shizukuFailureReason). Allow \"Install unknown apps\" for Aether, then tap Install Update."
            } else {
                "Allow \"Install unknown apps\" for Aether, then tap Install Update."
            }
            _state.value = UpdateUiState.Available(
                release = release,
                errorMessage = permissionMessage,
                needsUnknownSourcesPermission = true,
                cachedApkPath = apkFile.absolutePath
            )
            return@withContext
        }

        if (shizukuFailureReason != null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    "Shizuku install failed ($shizukuFailureReason). Using Android installer…",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val launched = runCatching {
            val apkUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(installIntent)
            true
        }.getOrDefault(false)

        if (launched) {
            _state.value = UpdateUiState.Available(
                release = release,
                cachedApkPath = apkFile.absolutePath
            )
            _showSheet.value = false
        } else {
            _state.value = UpdateUiState.Available(
                release = release,
                errorMessage = "Could not launch Android package installer.",
                cachedApkPath = apkFile.absolutePath
            )
        }
    }

    private fun verifyApkIdentityAndSignature(apkFile: File): String? {
        val pm = appContext.packageManager
        val archiveInfo = runCatching {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        }.getOrNull() ?: return "Downloaded APK is corrupted or unreadable."

        if (archiveInfo.packageName != appContext.packageName) {
            return "Update package (${archiveInfo.packageName}) does not match Aether."
        }

        val installedInfo = runCatching {
            pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }.getOrNull() ?: return "Could not verify installed Aether signature."

        val installedDigests = extractSignerDigests(installedInfo.signingInfo)
        val archiveDigests = extractSignerDigests(archiveInfo.signingInfo)
        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) {
            return "Update signature metadata is missing. Update blocked for safety."
        }
        if (installedDigests.intersect(archiveDigests).isEmpty()) {
            return buildSignatureMismatchMessage(installedInfo.signingInfo, archiveInfo.signingInfo)
        }
        return null
    }

    private fun buildSignatureMismatchMessage(
        installed: SigningInfo?,
        archive: SigningInfo?
    ): String {
        val installedIsDebug = isDebugSigned(installed)
        val archiveIsDebug = isDebugSigned(archive)
        return when {
            installedIsDebug && !archiveIsDebug ->
                "Installed Aether uses a Debug signature, which cannot receive GitHub OTA updates. Back up your data, uninstall Aether once, and install the official release APK."
            !installedIsDebug && archiveIsDebug ->
                "Downloaded update uses a Debug signature and was blocked for safety."
            else ->
                "Update signature does not match installed Aether build. Update blocked for safety."
        }
    }

    private fun isDebugSigned(signingInfo: SigningInfo?): Boolean {
        val sigs = signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() }
            ?: extractSigners(signingInfo)
        if (sigs.isEmpty()) return false
        val factory = runCatching { CertificateFactory.getInstance("X.509") }.getOrNull() ?: return false
        return sigs.any { sig ->
            runCatching {
                val cert = factory.generateCertificate(ByteArrayInputStream(sig.toByteArray())) as? X509Certificate
                val rfc2253 = cert?.subjectX500Principal?.getName(X500Principal.RFC2253).orEmpty()
                DEBUG_CN_REGEX.containsMatchIn(rfc2253)
            }.getOrDefault(false)
        }
    }

    private fun extractSigners(signingInfo: SigningInfo?): Array<Signature> {
        if (signingInfo == null) return emptyArray()
        val sigs = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        return sigs ?: emptyArray()
    }

    private fun extractSignerDigests(signingInfo: SigningInfo?): Set<String> {
        return extractSigners(signingInfo).map { sig ->
            val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            digest.joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private data class ShizukuInstallResult(
        val ok: Boolean,
        val reason: String? = null
    )

    private suspend fun tryInstallViaShizuku(apkFile: File): ShizukuInstallResult = withContext(Dispatchers.IO) {
        val stagedFile = File(shizukuStageDir, apkFile.name)
        val tmpPath = "/data/local/tmp/aether_ota_update.apk"
        val sizeBytes = apkFile.length()

        return@withContext try {
            shizukuStageDir.mkdirs()
            FileInputStream(apkFile).use { input ->
                FileOutputStream(stagedFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            stagedFile.setReadable(true, false)

            val qStaged = shellQuote(stagedFile.absolutePath)
            val qTmp = shellQuote(tmpPath)
            val relaunchCmd = shellQuote("sleep 1; am start -n ${appContext.packageName}/.MainActivity")

            // Stream into cmd package install; fallback to /data/local/tmp only when stdin install fails
            // (not on deterministic PM errors). Schedule detached relaunch in the same shell call so it
            // does not race with Shizuku tearing down the user service after package replacement.
            val installScript = buildString {
                append("OUT=$(cmd package install -r -S $sizeBytes < $qStaged 2>&1); RC=\$?; ")
                append("if [ \$RC -ne 0 ] || ! printf '%s' \"\$OUT\" | grep -qi 'Success'; then ")
                append("if ! printf '%s' \"\$OUT\" | grep -qiE 'Failure \\[(INSTALL_FAILED_|INSTALL_PARSE_FAILED_)'; then ")
                append("cp -f $qStaged $qTmp && chmod 644 $qTmp && ")
                append("OUT=$(pm install -r $qTmp 2>&1); RC=\$?; ")
                append("rm -f $qTmp; ")
                append("fi; ")
                append("fi; ")
                append("rm -f $qStaged; ")
                append("if [ \$RC -eq 0 ] && printf '%s' \"\$OUT\" | grep -qi 'Success'; then ")
                append("if command -v setsid >/dev/null 2>&1; then ")
                append("setsid sh -c $relaunchCmd </dev/null >/dev/null 2>&1 & ")
                append("else ")
                append("(sleep 1; am start -n ${appContext.packageName}/.MainActivity) </dev/null >/dev/null 2>&1 & ")
                append("fi; ")
                append("fi; ")
                append("printf '%s' \"\$OUT\"; ")
                append("exit \$RC")
            }

            val result = shizuku.execShell(installScript)
            val output = (result.stdout + "\n" + result.stderr).trim()
            val ok = result.isSuccess && output.contains("Success", ignoreCase = true)

            if (ok) {
                runCatching { apkFile.delete() }
                verifiedApkFile = null
                ShizukuInstallResult(ok = true)
            } else {
                ShizukuInstallResult(
                    ok = false,
                    reason = summarizeShizukuInstallError(result.exitCode, output)
                )
            }
        } catch (t: Throwable) {
            ShizukuInstallResult(
                ok = false,
                reason = summarizeShizukuInstallError(exitCode = -1, rawOutput = t.message.orEmpty())
            )
        } finally {
            runCatching { stagedFile.delete() }
        }
    }

    private suspend fun streamDownloadWithRedirects(
        url: String,
        destFile: File,
        expectedSize: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): String {
        var currentUrl = url
        var conn: HttpURLConnection? = null
        try {
            if (!isAllowedReleaseAssetUrl(currentUrl)) {
                throw IllegalStateException("Blocked untrusted download URL.")
            }
            var redirects = 0
            while (true) {
                conn?.disconnect()
                conn = openConnection(
                    url = currentUrl,
                    accept = "application/octet-stream",
                    readTimeoutMs = DOWNLOAD_READ_TIMEOUT_MS,
                    allowRedirectHosts = redirects > 0
                ).apply {
                    instanceFollowRedirects = false
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        throw IllegalStateException("Too many redirects while downloading update.")
                    }
                    val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                    if (resolved == null || !isAllowedDownloadRedirectUrl(resolved)) {
                        throw IllegalStateException("Blocked untrusted redirect while downloading update.")
                    }
                    currentUrl = resolved
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP $code).")
                }
                break
            }

            val activeConn = conn ?: throw IllegalStateException("No download connection.")
            val contentLength = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastEmitMs = 0L

            BufferedInputStream(activeConn.inputStream).use { input ->
                FileOutputStream(destFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= PROGRESS_THROTTLE_MS) {
                            lastEmitMs = nowMs
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, contentLength)
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchExpectedSha256(url: String): String? {
        if (!isAllowedReleaseAssetUrl(url)) return null
        var currentUrl = url
        var conn: HttpURLConnection? = null
        return try {
            var redirects = 0
            while (true) {
                conn?.disconnect()
                conn = openConnection(
                    url = currentUrl,
                    accept = "text/plain, application/octet-stream",
                    allowRedirectHosts = redirects > 0
                ).apply {
                    instanceFollowRedirects = false
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) return null
                    val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                        ?: return null
                    if (!isAllowedDownloadRedirectUrl(resolved)) return null
                    currentUrl = resolved
                    redirects++
                    continue
                }
                if (code !in 200..299) return null
                break
            }
            val text = conn?.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            extractSha256Hex(text)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun openConnection(
        url: String,
        accept: String,
        readTimeoutMs: Int = API_READ_TIMEOUT_MS,
        allowRedirectHosts: Boolean = false
    ): HttpURLConnection {
        val allowed = if (allowRedirectHosts) {
            isAllowedDownloadRedirectUrl(url)
        } else {
            isAllowedGitHubApiUrl(url) || isAllowedReleaseAssetUrl(url)
        }
        require(allowed) { "Blocked non-HTTPS or unpinned update URL" }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = readTimeoutMs
        conn.setRequestProperty("Accept", accept)
        conn.setRequestProperty("User-Agent", "Aether-Android/$currentVersionName")
        return conn
    }

    private fun parseRelease(rawJson: String): ReleaseInfo? {
        if (rawJson.isBlank()) return null
        val dto = runCatching {
            json.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
        }.getOrNull() ?: return null

        if (dto.draft || dto.prerelease || dto.tagName.isBlank()) return null

        val apkAsset = dto.assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                asset.size >= 0L &&
                isAllowedReleaseAssetUrl(asset.browserDownloadUrl.trim())
        } ?: return null

        val shaAsset = dto.assets.firstOrNull { asset ->
            asset.name.equals("${apkAsset.name}.sha256", ignoreCase = true) &&
                isAllowedReleaseAssetUrl(asset.browserDownloadUrl.trim())
        } ?: dto.assets.firstOrNull { asset ->
            asset.name.endsWith(".sha256", ignoreCase = true) &&
                isAllowedReleaseAssetUrl(asset.browserDownloadUrl.trim())
        }

        val safeHtmlUrl = dto.htmlUrl.trim().takeIf { isAllowedReleasePageUrl(it) }.orEmpty()

        return ReleaseInfo(
            tagName = dto.tagName.trim(),
            normalizedVersion = SemanticVersion.normalize(dto.tagName),
            title = dto.name.ifBlank { dto.tagName }.trim(),
            changelog = dto.body.trim(),
            apkName = apkAsset.name.trim(),
            apkUrl = apkAsset.browserDownloadUrl.trim(),
            apkSizeBytes = apkAsset.size,
            sha256Url = shaAsset?.browserDownloadUrl?.trim()?.takeIf { it.isNotBlank() },
            htmlUrl = safeHtmlUrl
        )
    }

    private fun findCachedApkFor(release: ReleaseInfo): File? {
        val safeName = sanitizeApkFileName(release.apkName, release.tagName)
        val file = File(updatesDir, safeName)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    private fun fallbackUpToDate(now: Long, manual: Boolean): UpdateCheckOutcome {
        if (manual || _state.value is UpdateUiState.Checking) {
            _state.value = UpdateUiState.UpToDate(now)
        }
        return UpdateCheckOutcome.UpToDate
    }

    private fun readErrorSnippet(conn: HttpURLConnection, code: Int): String {
        val err = runCatching {
            conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        return when {
            code == 403 && err.contains("rate limit", ignoreCase = true) ->
                "GitHub API rate limit reached. Try again later."
            else -> "Update check failed (HTTP $code)"
        }
    }

    private suspend fun maybeNotifyUpdateAvailable(release: ReleaseInfo) {
        val prefs = preferences.dataStore.data.first()
        if (prefs[KEY_LAST_NOTIFIED_TAG] == release.tagName) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "App Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when a new Aether version is available."
        }
        nm.createNotificationChannel(channel)

        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
            ?.apply {
                setPackage(appContext.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_OPEN_UPDATE_SHEET, true)
            }?.takeIf { it.component != null } ?: return

        val pendingIntent = PendingIntent.getActivity(
            appContext,
            UPDATE_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Aether ${release.tagName} Available")
            .setContentText("Tap to download and install the latest update.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(UPDATE_NOTIFICATION_ID, notif)
            preferences.set(KEY_LAST_NOTIFIED_TAG, release.tagName)
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    companion object {
        private const val TAG = "AetherOTA"
        const val GITHUB_OWNER = "3n-krypted"
        const val GITHUB_REPO = "Aether"
        const val EXTRA_OPEN_UPDATE_SHEET = "dev.aether.extra.OPEN_UPDATE_SHEET"
        internal const val ALLOWED_API_HOST = "api.github.com"
        internal const val ALLOWED_GITHUB_HOST = "github.com"
        internal val ALLOWED_DOWNLOAD_REDIRECT_HOSTS: Set<String> = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com"
        )
        private const val API_REPO_PATH_PREFIX = "/repos/$GITHUB_OWNER/$GITHUB_REPO/"
        private const val RELEASE_ASSET_PATH_PREFIX = "/$GITHUB_OWNER/$GITHUB_REPO/releases/download/"
        private const val RELEASE_PAGE_PATH_PREFIX = "/$GITHUB_OWNER/$GITHUB_REPO/releases/"
        private const val NOTIFICATION_CHANNEL_ID = "aether_updates"
        private const val UPDATE_NOTIFICATION_ID = 1001
        private const val RELEASES_LATEST_URL =
            "https://$ALLOWED_API_HOST${API_REPO_PATH_PREFIX}releases/latest"

        private const val AUTO_CHECK_COOLDOWN_MS = 30L * 60L * 1000L
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val API_READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 45_000
        private const val PROGRESS_THROTTLE_MS = 80L
        private const val MAX_REDIRECTS = 5

        private val SHA256_EXACT_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private val SHA256_TOKEN_REGEX = Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])")
        private val DEBUG_CN_REGEX = Regex("(?:^|,)\\s*CN=Android Debug\\s*(?:,|$)", RegexOption.IGNORE_CASE)

        internal fun isAllowedGitHubApiUrl(rawUrl: String): Boolean {
            val uri = parseStrictHttpsUri(rawUrl) ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (host != ALLOWED_API_HOST) return false
            return hasSafePathPrefix(uri, API_REPO_PATH_PREFIX)
        }

        internal fun isAllowedReleaseAssetUrl(rawUrl: String): Boolean {
            val uri = parseStrictHttpsUri(rawUrl) ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (host != ALLOWED_GITHUB_HOST) return false
            return hasSafePathPrefix(uri, RELEASE_ASSET_PATH_PREFIX)
        }

        internal fun isAllowedReleasePageUrl(rawUrl: String): Boolean {
            val uri = parseStrictHttpsUri(rawUrl) ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (host != ALLOWED_GITHUB_HOST) return false
            return hasSafePathPrefix(uri, RELEASE_PAGE_PATH_PREFIX)
        }

        internal fun isAllowedDownloadRedirectUrl(rawUrl: String): Boolean {
            val uri = parseStrictHttpsUri(rawUrl) ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (host !in ALLOWED_DOWNLOAD_REDIRECT_HOSTS) return false
            if (host == ALLOWED_GITHUB_HOST) {
                return hasSafePathPrefix(uri, RELEASE_ASSET_PATH_PREFIX)
            }
            return hasSafePathPrefix(uri, "/")
        }

        internal fun isValidSha256Hex(raw: String): Boolean =
            SHA256_EXACT_REGEX.matches(raw.trim())

        internal fun extractSha256Hex(rawText: String): String? =
            SHA256_TOKEN_REGEX.find(rawText)?.value?.lowercase()

        internal fun sanitizeApkFileName(rawName: String, tag: String): String {
            val cleanedTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.')
            val base = rawName.ifBlank { "Aether-${cleanedTag.ifBlank { "update" }}.apk" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trimStart('.')
                .ifBlank { "Aether-${cleanedTag.ifBlank { "update" }}.apk" }
            return if (base.endsWith(".apk", ignoreCase = true)) base else "$base.apk"
        }

        internal fun isUpdateVersionNewer(remoteTag: String, currentVersion: String): Boolean =
            SemanticVersion.isNewer(remoteTag, currentVersion)

        internal fun summarizeShizukuInstallError(exitCode: Int, rawOutput: String): String {
            val cleaned = rawOutput.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val pmFailure = cleaned.firstOrNull {
                it.contains("Failure [", ignoreCase = true) ||
                    it.contains("INSTALL_FAILED_", ignoreCase = true) ||
                    it.contains("INSTALL_PARSE_FAILED_", ignoreCase = true)
            }
            val chosen = pmFailure
                ?: cleaned.firstOrNull { it.contains("not an attached client", ignoreCase = true) }
                ?: cleaned.firstOrNull { it.contains("service not connected", ignoreCase = true) }
                ?: cleaned.firstOrNull()
                ?: "exit code $exitCode"
            return if (chosen.length > 120) chosen.take(117) + "…" else chosen
        }

        private fun parseStrictHttpsUri(rawUrl: String): URI? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) {
                return null
            }
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (uri.rawUserInfo != null || uri.userInfo != null) return null
            if (uri.port != -1 && uri.port != 443) return null
            if (uri.host.isNullOrBlank()) return null
            return uri
        }

        private fun hasSafePathPrefix(uri: URI, prefix: String): Boolean {
            val rawPath = uri.rawPath ?: return false
            val decodedPath = uri.path ?: return false
            if (rawPath.contains('\\') || decodedPath.contains('\\')) return false
            if (rawPath.contains("%2e%2e", ignoreCase = true) ||
                rawPath.contains("%2f", ignoreCase = true) ||
                rawPath.contains("%5c", ignoreCase = true)
            ) {
                return false
            }
            val rawSegments = rawPath.split('/')
            val decodedSegments = decodedPath.split('/')
            if (rawSegments.any { it == ".." || it == "." } ||
                decodedSegments.any { it == ".." || it == "." }
            ) {
                return false
            }
            return decodedPath.startsWith(prefix) && rawPath.startsWith(prefix)
        }

        private val KEY_LAST_CHECK_MILLIS = longPreferencesKey("ota_last_check_millis_v1")
        private val KEY_LAST_ETAG = stringPreferencesKey("ota_last_etag_v1")
        private val KEY_LAST_RELEASE_JSON = stringPreferencesKey("ota_last_release_json_v1")
        private val KEY_DISMISSED_TAG = stringPreferencesKey("ota_dismissed_tag_v1")
        private val KEY_LAST_NOTIFIED_TAG = stringPreferencesKey("ota_last_notified_tag_v1")
    }
}
