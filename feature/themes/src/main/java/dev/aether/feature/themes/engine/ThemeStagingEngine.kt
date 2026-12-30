package dev.aether.feature.themes.engine

import android.content.Context
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.shizuku.ShizukuState
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.SafeZipExtractor
import dev.aether.core.storage.ZipLimits
import dev.aether.feature.themes.model.ConsoleEntry
import dev.aether.feature.themes.model.ConsoleLevel
import dev.aether.feature.themes.model.ThemeEngineConfig
import dev.aether.feature.themes.guard.ThemeGuardState
import dev.aether.feature.themes.model.ThemePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class StagingResult(
    val isSuccess: Boolean,
    val message: String
)

private data class ModuleSpec(
    val resourceCode: String,
    val sourceFile: File,
    val isZipFolder: Boolean = false
)

private data class BuiltSubResource(
    val localId: String,
    val resourceCode: String,
    val sha1: String,
    val sizeBytes: Long
)

private data class CachedCompanionAsset(
    val resourceCode: String,
    val file: File,
    val sha1: String
)

class ThemeStagingEngine(
    context: Context,
    private val directories: AppDirectories,
    private val shizuku: ShizukuBridge
) {
    private val appContext = context.applicationContext
    private val lineSeq = AtomicLong(1L)

    private val _console = MutableStateFlow<List<ConsoleEntry>>(
        listOf(ConsoleEntry(0L, "[ready] Console initialized", ConsoleLevel.INFO))
    )
    val console: StateFlow<List<ConsoleEntry>> = _console.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        ThemeGuardState.onGuardEvent = { message ->
            log(message, ConsoleLevel.SUCCESS)
        }
    }

    fun clearConsole() {
        _console.value = listOf(
            ConsoleEntry(lineSeq.getAndIncrement(), "[ready] Console cleared", ConsoleLevel.INFO)
        )
    }

    fun exportConsoleText(): String =
        _console.value.joinToString("\n") { it.text }

    suspend fun inspectTargetPath(targetPath: String) = withContext(Dispatchers.IO) {
        val cleanPath = targetPath.trim()
        if (cleanPath.isBlank()) {
            log("Target path is empty", ConsoleLevel.ERROR)
            return@withContext
        }
        if (!ensureShizukuConnected()) return@withContext

        if (!_isBusy.compareAndSet(false, true)) {
            log("[warn] Another staging operation is already running", ConsoleLevel.INFO)
            return@withContext
        }
        try {
            val uid = (shizuku.state.value as? ShizukuState.Connected)?.uid ?: -1
            log("[info] Shizuku UID=$uid", ConsoleLevel.INFO)
            val cmd =
                "ls -la ${shellQuote("$cleanPath/meta/theme")} 2>&1 && " +
                    "echo '--- rights/theme ---' && " +
                    "ls -la ${shellQuote("$cleanPath/rights/theme")} 2>&1"
            log("$ $cmd", ConsoleLevel.COMMAND)
            val result = shizuku.execShell(cmd)
            if (result.stdout.isNotBlank()) log(result.stdout, ConsoleLevel.INFO)
            if (result.stderr.isNotBlank()) log(result.stderr, ConsoleLevel.ERROR)
            log(
                "[exit ${result.exitCode}]",
                if (result.isSuccess) ConsoleLevel.SUCCESS else ConsoleLevel.ERROR
            )
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun cleanAetherThemes(config: ThemeEngineConfig): StagingResult =
        withContext(Dispatchers.IO) {
            if (!ensureShizukuConnected()) {
                return@withContext StagingResult(false, "Shizuku is not connected")
            }

            if (!_isBusy.compareAndSet(false, true)) {
                return@withContext StagingResult(false, "Another staging operation is already running.")
            }
            try {
                val roots = resolveCandidateDataRoots(config.targetStagingPath)
                var removedCount = 0
                for (root in roots) {
                    removedCount += cleanupAetherEntriesInRoot(root, removeAllAetherInstalled = true)
                }
                shizuku.execShell("am force-stop com.android.thememanager")
                log("[ok] Cleaned $removedCount Aether theme entry(s)", ConsoleLevel.SUCCESS)
                StagingResult(true, "Cleaned Aether themes ($removedCount removed).")
            } finally {
                _isBusy.value = false
            }
        }

    suspend fun stageTheme(theme: ThemePackage, config: ThemeEngineConfig): StagingResult =
        withContext(Dispatchers.IO) {
            val mtzFile = File(theme.filePath)
            if (!mtzFile.exists()) {
                val err = "Missing MTZ file: ${theme.fileName}"
                log(err, ConsoleLevel.ERROR)
                return@withContext StagingResult(false, err)
            }

            if (!config.dryRun && !ensureShizukuConnected()) {
                val err = "Shizuku is not connected"
                log(err, ConsoleLevel.ERROR)
                return@withContext StagingResult(false, err)
            }

            if (!_isBusy.compareAndSet(false, true)) {
                return@withContext StagingResult(false, "Another staging operation is already running.")
            }
            val stageRoot = resolveShizukuReadableStageDir()
            val workDir = File(stageRoot, theme.id)
            val extractedDir = File(workDir, "extracted")
            val stageTree = File(workDir, "dotdata")

            try {
                val shizukuUid = (shizuku.state.value as? ShizukuState.Connected)?.uid ?: -1
                val cleanTitle = theme.title.ifBlank { theme.fileName.removeSuffix(".mtz") }.ifBlank { "Theme" }
                val mainThemeId = UUID.randomUUID().toString()

                log(
                    "[stage] $cleanTitle (uid=$shizukuUid, modules=${theme.modules.joinToString(", ").ifBlank { "raw" }})",
                    ConsoleLevel.INFO
                )

                if (workDir.exists()) workDir.deleteRecursively()
                extractedDir.mkdirs()
                stageTree.mkdirs()

                val extracted = FileInputStream(mtzFile).use { fis ->
                    SafeZipExtractor.extract(
                        inputStream = fis,
                        destinationDir = extractedDir,
                        limits = MTZ_ZIP_LIMITS
                    )
                }
                log("[extract] ${extracted.size} files unpacked from MTZ", ConsoleLevel.INFO)

                val moduleSpecs = discoverModules(extractedDir)
                val previewFiles = collectPreviewImages(extractedDir)
                log(
                    "[modules] ${moduleSpecs.size} module(s): ${moduleSpecs.joinToString(", ") { it.resourceCode }.ifBlank { "none" }}",
                    ConsoleLevel.INFO
                )

                val mainThemeHash = computeSha1(mtzFile)
                val mainThemeSize = mtzFile.length()

                if (config.dryRun) {
                    log("[dry-run] Main theme UUID=$mainThemeId hash=$mainThemeHash", ConsoleLevel.COMMAND)
                    log("[dry-run] Rights -> rights/theme/$mainThemeHash.mra (ChaoMe ODRL XML)", ConsoleLevel.COMMAND)
                    if (config.createApplyMeClone) {
                        log("[dry-run] Clone -> (Apply me) $cleanTitle linked via parentResources/subResources", ConsoleLevel.COMMAND)
                    }
                    log("[dry-run] Complete", ConsoleLevel.SUCCESS)
                    return@withContext StagingResult(true, "Dry run complete")
                }

                // 1. Resolve primary writable .data root (Scoped Android/data always preferred over legacy /sdcard)
                val dataRoot = resolvePrimaryWritableDataRoot(config.targetStagingPath)
                if (dataRoot == null) {
                    val err = "Cannot access Xiaomi Themes .data directory via Shizuku (UID $shizukuUid)."
                    log("[error] $err", ConsoleLevel.ERROR)
                    return@withContext StagingResult(false, err)
                }
                log("[target] $dataRoot", ConsoleLevel.INFO)

                // 2. Cache ChaoMe companion base modules BEFORE cleaning (dynamically verified by SHA-1 set)
                val companionCache = if (config.createApplyMeClone) {
                    ensureCompanionBaseAssets(dataRoot, workDir)
                } else {
                    emptyMap()
                }
                val canCreateClone = config.createApplyMeClone && companionCache.size == COMPANION_RESOURCE_CODES.size
                if (config.createApplyMeClone && !canCreateClone) {
                    val missing = COMPANION_RESOURCE_CODES.filterNot { companionCache.containsKey(it) }
                    log(
                        "[warn] Companion (Apply me) base incomplete (${companionCache.size}/${COMPANION_RESOURCE_CODES.size}). Missing: ${missing.joinToString(", ")}",
                        ConsoleLevel.ERROR
                    )
                }

                // 3. Clean legacy broken Aether entries (990*, aether_*) and previous Aether install of the same title
                cleanupAetherEntriesInRoot(dataRoot, removeAllAetherInstalled = false, removeTitleMatch = cleanTitle)

                // 4. Detect HyperOS/MIUI platform version from existing .mrm files (e.g., 17 on HyperOS 4.0)
                val detectedPlatform = detectPlatformVersion(dataRoot)
                    ?: theme.uiVersion.trim().toIntOrNull()
                    ?: 17
                log("[info] Platform=$detectedPlatform, clone=${if (canCreateClone) "ON" else "OFF"}", ConsoleLevel.INFO)

                // 5. Build exact ChaoMe 4-folder .data tree (content, meta, preview, rights)
                val cloneThemeId = if (canCreateClone) UUID.randomUUID().toString() else null
                val builtOk = buildChaoMeThemeTree(
                    stageTree = stageTree,
                    mainThemeId = mainThemeId,
                    cloneThemeId = cloneThemeId,
                    mainThemeHash = mainThemeHash,
                    mainThemeSize = mainThemeSize,
                    theme = theme,
                    cleanTitle = cleanTitle,
                    platformVersion = detectedPlatform,
                    moduleSpecs = moduleSpecs,
                    previewFiles = previewFiles,
                    companionCache = companionCache
                )
                if (!builtOk) {
                    return@withContext StagingResult(false, "Failed preparing theme files for '$cleanTitle'.")
                }

                // 6. Push staged .data tree into Xiaomi Themes private folder via Shizuku
                val installCmd =
                    "mkdir -p ${shellQuote(dataRoot)} && " +
                        "cp -rf ${shellQuote(stageTree.absolutePath)}/. ${shellQuote(dataRoot)}/"
                log("$ $installCmd", ConsoleLevel.COMMAND)
                val installRes = shizuku.execShell(installCmd)
                if (!installRes.isSuccess) {
                    val err = "Install failed: ${installRes.stderr.ifBlank { "exit ${installRes.exitCode}" }}"
                    log("[error] $err", ConsoleLevel.ERROR)
                    return@withContext StagingResult(false, err)
                }

                // Verify main theme .mrm + .mra, plus (Apply me) clone .mrm + .mra if enabled
                val verifyMeta = "$dataRoot/meta/theme/$mainThemeId.mrm"
                val verifyMra = "$dataRoot/rights/theme/$mainThemeHash.mra"
                val verifyCmd = buildString {
                    append("test -s ${shellQuote(verifyMeta)} && test -s ${shellQuote(verifyMra)}")
                    if (cloneThemeId != null) {
                        val cloneMeta = "$dataRoot/meta/theme/$cloneThemeId.mrm"
                        val cloneMra = "$dataRoot/rights/theme/$APPLY_ME_BASE_HASH.mra"
                        append(" && test -s ${shellQuote(cloneMeta)} && test -s ${shellQuote(cloneMra)}")
                    }
                }
                val verifyRes = shizuku.execShell(verifyCmd)
                if (!verifyRes.isSuccess) {
                    log("[error] Verification failed for installed .mrm/.mra files", ConsoleLevel.ERROR)
                    return@withContext StagingResult(false, "Files copied but verification failed. Check Console.")
                }

                log("[ok] Installed '$cleanTitle' + rights/theme/$mainThemeHash.mra", ConsoleLevel.SUCCESS)
                if (cloneThemeId != null) {
                    log("[ok] Installed '(Apply me) $cleanTitle' clone ($cloneThemeId)", ConsoleLevel.SUCCESS)
                }

                // 7. Force-stop Xiaomi Themes so it re-indexes .data/, then open Themes app normally
                val stopCmd = "am force-stop com.android.thememanager"
                log("$ $stopCmd", ConsoleLevel.COMMAND)
                shizuku.execShell(stopCmd)

                val customPostCmd = config.postStageCommand.trim()
                if (customPostCmd.isNotBlank() && customPostCmd != stopCmd) {
                    log("$ $customPostCmd", ConsoleLevel.COMMAND)
                    val postRes = shizuku.execShell(customPostCmd)
                    if (!postRes.isSuccess && postRes.stderr.isNotBlank()) {
                        log("[warn] Post command: ${postRes.stderr}", ConsoleLevel.ERROR)
                    }
                }

                delay(350L)
                val openedDirect = openXiaomiThemesSection()

                val msg = when {
                    cloneThemeId != null && openedDirect ->
                        "Ready! Tap '(Apply me) $cleanTitle' and hit Apply."
                    cloneThemeId != null ->
                        "Ready! Open My Account -> Themes and apply '(Apply me) $cleanTitle'."
                    else ->
                        "Installed '$cleanTitle' (no Apply me clone - check Console log)."
                }
                return@withContext StagingResult(true, msg)
            } catch (t: Throwable) {
                val err = "Error: ${t.message ?: t.javaClass.simpleName}"
                log(err, ConsoleLevel.ERROR)
                return@withContext StagingResult(false, err)
            } finally {
                workDir.deleteRecursively()
                _isBusy.value = false
            }
        }

    private fun buildChaoMeThemeTree(
        stageTree: File,
        mainThemeId: String,
        cloneThemeId: String?,
        mainThemeHash: String,
        mainThemeSize: Long,
        theme: ThemePackage,
        cleanTitle: String,
        platformVersion: Int,
        moduleSpecs: List<ModuleSpec>,
        previewFiles: List<File>,
        companionCache: Map<String, CachedCompanionAsset>
    ): Boolean {
        val nowMs = System.currentTimeMillis()
        val author = theme.author.ifBlank { "Unknown" }
        val version = theme.version.ifBlank { "1.0" }

        // 1. Prepare preview image filenames (exact names like preview_launcher_0.jpg)
        val previewFileNames = mutableListOf<String>()
        val mainPreviewDir = File(stageTree, "preview/theme/$mainThemeId").apply { mkdirs() }
        val clonePreviewDir = cloneThemeId?.let { File(stageTree, "preview/theme/$it").apply { mkdirs() } }
        for ((idx, srcPreview) in previewFiles.take(8).withIndex()) {
            val safeName = srcPreview.name
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "preview_launcher_$idx.jpg" }
            srcPreview.copyTo(File(mainPreviewDir, safeName), overwrite = true)
            clonePreviewDir?.let { srcPreview.copyTo(File(it, safeName), overwrite = true) }
            previewFileNames.add(safeName)
        }

        // 2. Write 0-byte content/theme/<mainThemeId>.mrc (exact ChaoMe & official Store behavior)
        File(stageTree, "content/theme/$mainThemeId.mrc").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(0))
        }

        // 3. Unpack every real module into content/<rc>/<subUuid>.mrc & meta/<rc>/<subUuid>.mrm
        val builtMainSubs = mutableListOf<BuiltSubResource>()
        for (spec in moduleSpecs) {
            val subUuid = UUID.randomUUID().toString()
            val destContent = File(stageTree, "content/${spec.resourceCode}/$subUuid.mrc").apply {
                parentFile?.mkdirs()
            }
            if (spec.isZipFolder) {
                zipDirectoryContents(spec.sourceFile, destContent)
            } else {
                spec.sourceFile.copyTo(destContent, overwrite = true)
            }
            if (!destContent.exists() || destContent.length() == 0L) continue

            val subSha1 = computeSha1(destContent)
            val subSize = destContent.length()

            val subMrm = buildChaoMeMrmJson(
                localId = subUuid,
                hash = subSha1,
                platformVersion = platformVersion,
                sizeBytes = subSize,
                updatedTime = nowMs,
                version = version,
                author = author,
                title = cleanTitle,
                previewFileNames = emptyList(),
                parentResources = JSONArray().apply {
                    put(makeResourceLink(mainThemeId, "theme", withInstallerTag = true))
                },
                subResources = JSONArray(),
                includeInstallerExtraMeta = false
            )
            File(stageTree, "meta/${spec.resourceCode}/$subUuid.mrm").apply {
                parentFile?.mkdirs()
                writeText(subMrm, Charsets.UTF_8)
            }

            builtMainSubs.add(
                BuiltSubResource(
                    localId = subUuid,
                    resourceCode = spec.resourceCode,
                    sha1 = subSha1,
                    sizeBytes = subSize
                )
            )
        }

        // 4. Write Main Theme's ChaoMe <?KIDDING ... ?> ODRL-EX rights file named by mainThemeHash
        val subHashesCsv = builtMainSubs.joinToString(",") { it.sha1 }
        val mainMraXml = buildKiddingRightsXml(mainThemeHash, subHashesCsv)
        File(stageTree, "rights/theme/$mainThemeHash.mra").apply {
            parentFile?.mkdirs()
            writeText(mainMraXml, Charsets.UTF_8)
        }

        // 5. Build Main Theme's subResources list (+ cross-link to cloneThemeId if active)
        val mainSubResourcesJson = JSONArray().apply {
            for (sub in builtMainSubs) {
                put(makeResourceLink(sub.localId, sub.resourceCode, withInstallerTag = false))
            }
            if (cloneThemeId != null) {
                put(makeResourceLink(cloneThemeId, "theme", withInstallerTag = true))
            }
        }

        val mainThemeMrm = buildChaoMeMrmJson(
            localId = mainThemeId,
            hash = mainThemeHash,
            platformVersion = platformVersion,
            sizeBytes = mainThemeSize,
            updatedTime = nowMs,
            version = version,
            author = author,
            title = cleanTitle,
            previewFileNames = previewFileNames,
            parentResources = JSONArray(),
            subResources = mainSubResourcesJson,
            includeInstallerExtraMeta = true
        )
        File(stageTree, "meta/theme/$mainThemeId.mrm").apply {
            parentFile?.mkdirs()
            writeText(mainThemeMrm, Charsets.UTF_8)
        }

        // 6. Build "(Apply me) <Title>" companion clone (1:1 ChaoMe double/clone trick)
        if (cloneThemeId != null && companionCache.size == COMPANION_RESOURCE_CODES.size) {
            val cloneTitle = "(Apply me) $cleanTitle"

            File(stageTree, "content/theme/$cloneThemeId.mrc").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(0))
            }

            val cloneSubResourcesJson = JSONArray()
            for (rc in COMPANION_RESOURCE_CODES) {
                val asset = companionCache[rc] ?: continue
                val subUuid = UUID.randomUUID().toString()
                val destContent = File(stageTree, "content/$rc/$subUuid.mrc").apply {
                    parentFile?.mkdirs()
                }
                asset.file.copyTo(destContent, overwrite = true)

                val subMrm = buildChaoMeMrmJson(
                    localId = subUuid,
                    hash = asset.sha1,
                    platformVersion = platformVersion,
                    sizeBytes = destContent.length(),
                    updatedTime = 0L,
                    version = version,
                    author = author,
                    title = cloneTitle,
                    previewFileNames = emptyList(),
                    parentResources = JSONArray().apply {
                        put(makeResourceLink(cloneThemeId, "theme", withInstallerTag = true))
                    },
                    subResources = JSONArray(),
                    includeInstallerExtraMeta = false
                )
                File(stageTree, "meta/$rc/$subUuid.mrm").apply {
                    parentFile?.mkdirs()
                    writeText(subMrm, Charsets.UTF_8)
                }

                cloneSubResourcesJson.put(
                    makeResourceLink(subUuid, rc, withInstallerTag = false)
                )
            }

            val cloneThemeMrm = buildChaoMeMrmJson(
                localId = cloneThemeId,
                hash = APPLY_ME_BASE_HASH,
                platformVersion = platformVersion,
                sizeBytes = mainThemeSize,
                updatedTime = 0L,
                version = version,
                author = author,
                title = cloneTitle,
                previewFileNames = previewFileNames,
                parentResources = JSONArray().apply {
                    put(makeResourceLink(mainThemeId, "theme", withInstallerTag = true))
                },
                subResources = cloneSubResourcesJson,
                includeInstallerExtraMeta = true
            )
            File(stageTree, "meta/theme/$cloneThemeId.mrm").apply {
                parentFile?.mkdirs()
                writeText(cloneThemeMrm, Charsets.UTF_8)
            }

            File(stageTree, "rights/theme/$APPLY_ME_BASE_HASH.mra").apply {
                parentFile?.mkdirs()
                writeText(APPLY_ME_SIGNED_MRA_XML, Charsets.UTF_8)
            }
        }

        return true
    }

    private suspend fun ensureCompanionBaseAssets(
        dataRoot: String,
        workDir: File
    ): Map<String, CachedCompanionAsset> {
        val cacheDir = File(appContext.filesDir, "chaome_companion_base").apply { mkdirs() }
        val result = linkedMapOf<String, CachedCompanionAsset>()

        // Step 1: Load already-cached files verified against the 7 official signed SHA-1 hashes
        for (rc in COMPANION_RESOURCE_CODES) {
            val cachedFile = File(cacheDir, "$rc.mrc")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                val actualSha1 = computeSha1(cachedFile).lowercase(Locale.US)
                if (actualSha1 in APPLY_ME_VALID_HASHES) {
                    result[rc] = CachedCompanionAsset(rc, cachedFile, actualSha1)
                }
            }
        }
        if (result.size == COMPANION_RESOURCE_CODES.size) {
            log("[cache] Companion (Apply me) base loaded from local cache (7/7)", ConsoleLevel.INFO)
            return result
        }

        // Step 2 (Pass A): Parse existing ChaoMe "(Apply me)" parent theme .mrm (hash = APPLY_ME_BASE_HASH)
        val themeScanDir = File(workDir, "companion_theme_mrms").apply { mkdirs() }
        val copyThemeMrmsCmd =
            "for f in ${shellQuote("$dataRoot/meta/theme")}/*.mrm; do " +
                "[ -f \"\$f\" ] && cp -f \"\$f\" ${shellQuote(themeScanDir.absolutePath)}/; " +
                "done; true"
        shizuku.execShell(copyThemeMrmsCmd)

        val themeMrmFiles = themeScanDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mrm") }.orEmpty()
        for (mrmFile in themeMrmFiles) {
            val json = runCatching { JSONObject(mrmFile.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            if (!json.optString("hash", "").equals(APPLY_ME_BASE_HASH, ignoreCase = true)) continue

            val subArr = json.optJSONArray("subResources") ?: continue
            for (i in 0 until subArr.length()) {
                val subObj = subArr.optJSONObject(i) ?: continue
                val rc = subObj.optString("resourceCode", "").trim()
                val subId = subObj.optString("localId", "").trim()
                if (rc !in COMPANION_RESOURCE_CODES || !StoreThemeExtractor.isSafePathSegment(subId) || result.containsKey(rc)) continue

                val remoteMrc = "$dataRoot/content/$rc/$subId.mrc"
                val tempCopy = File(workDir, "companion_a_${rc}.mrc")
                val cpRes = shizuku.execShell(
                    "cp -f ${shellQuote(remoteMrc)} ${shellQuote(tempCopy.absolutePath)}"
                )
                if (cpRes.isSuccess && tempCopy.exists() && tempCopy.length() > 0L) {
                    val actualSha1 = computeSha1(tempCopy).lowercase(Locale.US)
                    if (actualSha1 in APPLY_ME_VALID_HASHES) {
                        val destCache = File(cacheDir, "$rc.mrc")
                        tempCopy.copyTo(destCache, overwrite = true)
                        result[rc] = CachedCompanionAsset(rc, destCache, actualSha1)
                    }
                }
            }
            if (result.size == COMPANION_RESOURCE_CODES.size) break
        }

        // Step 3 (Pass B Fallback): Scan individual meta/<rc>/*.mrm for ANY of the 7 signed hashes
        for (rc in COMPANION_RESOURCE_CODES) {
            if (result.containsKey(rc)) continue
            val rcScanDir = File(workDir, "companion_sub_$rc").apply { mkdirs() }
            val copySubMrmsCmd =
                "for f in ${shellQuote("$dataRoot/meta/$rc")}/*.mrm; do " +
                    "[ -f \"\$f\" ] && cp -f \"\$f\" ${shellQuote(rcScanDir.absolutePath)}/; " +
                    "done; true"
            shizuku.execShell(copySubMrmsCmd)

            val subMrms = rcScanDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mrm") }.orEmpty()
            for (subMrm in subMrms) {
                val json = runCatching { JSONObject(subMrm.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
                val mrmHash = json.optString("hash", "").trim().lowercase(Locale.US)
                if (mrmHash !in APPLY_ME_VALID_HASHES) continue

                val subId = json.optString("localId", subMrm.nameWithoutExtension).trim()
                if (!StoreThemeExtractor.isSafePathSegment(subId)) continue
                val remoteMrc = "$dataRoot/content/$rc/$subId.mrc"
                val tempCopy = File(workDir, "companion_b_${rc}.mrc")
                val cpRes = shizuku.execShell(
                    "cp -f ${shellQuote(remoteMrc)} ${shellQuote(tempCopy.absolutePath)}"
                )
                if (cpRes.isSuccess && tempCopy.exists() && tempCopy.length() > 0L) {
                    val actualSha1 = computeSha1(tempCopy).lowercase(Locale.US)
                    if (actualSha1 in APPLY_ME_VALID_HASHES) {
                        val destCache = File(cacheDir, "$rc.mrc")
                        tempCopy.copyTo(destCache, overwrite = true)
                        result[rc] = CachedCompanionAsset(rc, destCache, actualSha1)
                        break
                    }
                }
            }
        }

        log(
            "[cache] Companion (Apply me) base ready (${result.size}/${COMPANION_RESOURCE_CODES.size})",
            if (result.size == COMPANION_RESOURCE_CODES.size) ConsoleLevel.SUCCESS else ConsoleLevel.INFO
        )
        return result
    }

    private fun buildChaoMeMrmJson(
        localId: String,
        hash: String,
        platformVersion: Int,
        sizeBytes: Long,
        updatedTime: Long,
        version: String,
        author: String,
        title: String,
        previewFileNames: List<String>,
        parentResources: JSONArray,
        subResources: JSONArray,
        includeInstallerExtraMeta: Boolean
    ): String {
        val previewObj = JSONObject().apply {
            if (previewFileNames.isNotEmpty()) {
                put("fallback", JSONArray().apply { previewFileNames.forEach { put(it) } })
            }
        }
        val extraMeta = JSONObject().apply {
            if (includeInstallerExtraMeta) {
                put("installedBy", INSTALLER_TAG)
            }
        }
        val root = JSONObject().apply {
            put("localId", localId)
            put("onlineId", JSONObject.NULL)
            put("assemblyId", JSONObject.NULL)
            put("productId", JSONObject.NULL)
            put("hash", hash)
            put("platform", platformVersion)
            put("miuiAdapterVersion", MIUI_ADAPTER_VERSION)
            put("size", sizeBytes)
            put("updatedTime", updatedTime)
            put("version", version)
            put("authors", JSONObject().apply { put("fallback", author) })
            put("designers", JSONObject().apply { put("fallback", author) })
            put("titles", JSONObject().apply { put("fallback", title) })
            put("descriptions", JSONObject())
            put("builtInThumbnails", previewObj)
            put("builtInPreviews", previewObj)
            put("thumbnails", JSONArray())
            put("previews", JSONArray())
            put("parentResources", parentResources)
            put("subResources", subResources)
            put("extraMeta", extraMeta)
            put("metaPath", JSONObject.NULL)
            put("contentPath", JSONObject.NULL)
            put("rightsPath", JSONObject.NULL)
        }
        return root.toString()
    }

    private fun makeResourceLink(
        localId: String,
        resourceCode: String,
        withInstallerTag: Boolean
    ): JSONObject = JSONObject().apply {
        put("localId", localId)
        put("resourceCode", resourceCode)
        put(
            "extraMeta",
            JSONObject().apply {
                if (withInstallerTag) put("installedBy", INSTALLER_TAG)
            }
        )
        put("metaPath", JSONObject.NULL)
        put("contentPath", JSONObject.NULL)
    }

    private fun buildKiddingRightsXml(themeHash: String, subHashesCsv: String): String {
        val uidValue = if (subHashesCsv.isBlank()) themeHash else "$themeHash:$subHashesCsv"
        return KIDDING_MRA_PREFIX + uidValue + KIDDING_MRA_SUFFIX
    }

    private fun discoverModules(extractedDir: File): List<ModuleSpec> {
        val result = mutableListOf<ModuleSpec>()
        val seenCodes = mutableSetOf<String>()

        fun addIfNew(spec: ModuleSpec) {
            if (seenCodes.add(spec.resourceCode)) {
                result.add(spec)
            }
        }

        // Standard MIUI / HyperOS modules at MTZ root (matching exact ThemeManager resourceCodes)
        val zipModuleMap = linkedMapOf(
            "icons" to "icons",
            "lockscreen" to "lockstyle",
            "com.miui.home" to "launcher",
            "com.android.systemui" to "statusbar",
            "framework-res" to "framework",
            "framework-miui-res" to "framework-miui-res",
            "com.android.contacts" to "contact",
            "com.android.mms" to "mms",
            "com.android.settings" to "com.android.settings",
            "com.miui.notification" to "com.miui.notification",
            "com.miui.personalassistant" to "com.miui.personalassistant",
            "com.miui.securitycenter" to "com.miui.securitycenter",
            "com.xiaomi.market" to "com.xiaomi.market",
            "miui.systemui.plugin" to "miui.systemui.plugin",
            "com.miui.gallery" to "com.miui.gallery",
            "com.miui.touchassistant" to "com.miui.touchassistant",
            "com.miui.fliphome" to "com.miui.fliphome",
            "com.miui.aod" to "aod",
            "clock_2x4" to "clock_2x4",
            "clock_1x2" to "clock_1x2",
            "clock_2x2" to "clock_2x2",
            "plugin_config.xml" to "plugin_config.xml"
        )

        for ((entryName, resourceCode) in zipModuleMap) {
            val candidate = File(extractedDir, entryName)
            when {
                candidate.isFile && candidate.length() > 0L ->
                    addIfNew(ModuleSpec(resourceCode, candidate, isZipFolder = false))
                candidate.isDirectory && (candidate.listFiles()?.isNotEmpty() == true) ->
                    addIfNew(ModuleSpec(resourceCode, candidate, isZipFolder = true))
            }
        }

        // Wallpapers inside wallpaper/ folder (saved as .mrc just like ChaoMe)
        val wallpaperDir = File(extractedDir, "wallpaper")
        if (wallpaperDir.isDirectory) {
            val images = wallpaperDir.listFiles()
                ?.filter { it.isFile && it.extension.lowercase(Locale.US) in IMAGE_EXTENSIONS }
                ?.sortedBy { it.name.lowercase(Locale.US) }
                .orEmpty()

            val lockWp = images.firstOrNull { it.name.lowercase(Locale.US).contains("lock") }
            val homeWp = images.firstOrNull {
                val n = it.name.lowercase(Locale.US)
                n.startsWith("default_wallpaper") || (!n.contains("lock"))
            } ?: lockWp

            if (lockWp != null) {
                addIfNew(ModuleSpec("lockscreen", lockWp, isZipFolder = false))
            }
            if (homeWp != null) {
                addIfNew(ModuleSpec("wallpaper", homeWp, isZipFolder = false))
            }
        }

        // Fonts
        val fontsEntry = File(extractedDir, "fonts")
        when {
            fontsEntry.isFile && fontsEntry.length() > 0L ->
                addIfNew(ModuleSpec("fonts", fontsEntry, isZipFolder = false))
            fontsEntry.isDirectory && (fontsEntry.listFiles()?.isNotEmpty() == true) ->
                addIfNew(ModuleSpec("fonts", fontsEntry, isZipFolder = true))
        }

        // Boot animation
        val bootZip = File(extractedDir, "boots/bootanimation.zip")
        if (bootZip.isFile && bootZip.length() > 0L) {
            addIfNew(ModuleSpec("bootanimation", bootZip, isZipFolder = false))
        }

        return result
    }

    private suspend fun cleanupAetherEntriesInRoot(
        dataRoot: String,
        removeAllAetherInstalled: Boolean,
        removeTitleMatch: String? = null
    ): Int {
        // 1. Delete legacy Aether-owned entries (aether_* prefix, or 990* ONLY when tagged with INSTALLER_TAG)
        val legacyCmd =
            "if [ -d ${shellQuote(dataRoot)} ]; then " +
                "rm -rf ${shellQuote("$dataRoot/meta")}/*/aether_*.mrm " +
                "${shellQuote("$dataRoot/content")}/*/aether_* " +
                "${shellQuote("$dataRoot/rights")}/*/aether_*.mra " +
                "${shellQuote("$dataRoot/preview")}/*/aether_* 2>/dev/null; " +
                "for f in ${shellQuote("$dataRoot/meta")}/*/990*.mrm; do " +
                "[ -f \"\$f\" ] || continue; " +
                "if grep -q ${shellQuote(INSTALLER_TAG)} \"\$f\" 2>/dev/null; then " +
                "base=\$(basename \"\$f\" .mrm); " +
                "sub=\$(basename \"\$(dirname \"\$f\")\"); " +
                "rm -rf \"\$f\" " +
                "${shellQuote("$dataRoot/content")}/\"\$sub\"/\"\$base\"* " +
                "${shellQuote("$dataRoot/rights")}/\"\$sub\"/\"\$base\".mra " +
                "${shellQuote("$dataRoot/preview")}/\"\$sub\"/\"\$base\"* 2>/dev/null; " +
                "fi; " +
                "done; " +
                "fi; true"
        shizuku.execShell(legacyCmd)

        // 2. Scan meta/theme/*.mrm owned by dev.aether.app and remove matching themes + their sub-modules
        val stageRoot = resolveShizukuReadableStageDir()
        val scanDir = File(stageRoot, "clean_scan_${System.currentTimeMillis()}_${System.nanoTime()}").apply { mkdirs() }
        var removedThemes = 0
        try {
            val metaThemeDir = "$dataRoot/meta/theme"
            val copyCmd =
                "for f in ${shellQuote(metaThemeDir)}/*.mrm; do " +
                    "[ -f \"\$f\" ] && grep -q ${shellQuote(INSTALLER_TAG)} \"\$f\" 2>/dev/null && " +
                    "cp -f \"\$f\" ${shellQuote(scanDir.absolutePath)}/; " +
                    "done; true"
            shizuku.execShell(copyCmd)

            val mrmFiles = scanDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mrm") }.orEmpty()
            for (mrmFile in mrmFiles) {
                val json = runCatching { JSONObject(mrmFile.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
                val localId = json.optString("localId", mrmFile.nameWithoutExtension)
                val themeHash = json.optString("hash", "")
                val titlesObj = json.optJSONObject("titles")
                val fallbackTitle = titlesObj?.optString("fallback", "").orEmpty()

                val shouldRemove = removeAllAetherInstalled || (
                    removeTitleMatch != null && (
                        fallbackTitle.equals(removeTitleMatch, ignoreCase = true) ||
                            fallbackTitle.equals("(Apply me) $removeTitleMatch", ignoreCase = true)
                        )
                    )
                if (!shouldRemove) continue

                if (!StoreThemeExtractor.isSafePathSegment(localId)) continue
                val deleteTargets = mutableListOf<String>()
                deleteTargets.add("$dataRoot/meta/theme/$localId.mrm")
                deleteTargets.add("$dataRoot/content/theme/$localId.mrc")
                deleteTargets.add("$dataRoot/preview/theme/$localId")
                if (StoreThemeExtractor.isSafePathSegment(themeHash) && themeHash != APPLY_ME_BASE_HASH) {
                    deleteTargets.add("$dataRoot/rights/theme/$themeHash.mra")
                }

                val subArr = json.optJSONArray("subResources")
                if (subArr != null) {
                    for (i in 0 until subArr.length()) {
                        val subObj = subArr.optJSONObject(i) ?: continue
                        val subId = subObj.optString("localId", "").trim()
                        val subRc = subObj.optString("resourceCode", "").trim()
                        if (StoreThemeExtractor.isSafePathSegment(subId) &&
                            StoreThemeExtractor.isSafePathSegment(subRc) &&
                            subRc != "theme"
                        ) {
                            deleteTargets.add("$dataRoot/meta/$subRc/$subId.mrm")
                            deleteTargets.add("$dataRoot/content/$subRc/$subId.mrc")
                        }
                    }
                }

                val rmCmd = "rm -rf " + deleteTargets.joinToString(" ") { shellQuote(it) }
                shizuku.execShell(rmCmd)
                removedThemes++
            }
        } finally {
            scanDir.deleteRecursively()
        }
        return removedThemes
    }

    private suspend fun resolvePrimaryWritableDataRoot(configuredPath: String): String? {
        val candidates = resolveCandidateDataRoots(configuredPath)
        for (root in candidates) {
            val probe = shizuku.execShell("mkdir -p ${shellQuote("$root/meta/theme")} && test -w ${shellQuote("$root/meta/theme")}")
            if (probe.isSuccess) return root
        }
        return null
    }

    private suspend fun detectPlatformVersion(dataRoot: String): Int? {
        val res = shizuku.execShell(
            "grep -h '\"platform\"' ${shellQuote("$dataRoot/meta/theme")}/*.mrm 2>/dev/null | head -n 1"
        )
        if (res.isSuccess && res.stdout.isNotBlank()) {
            val match = Regex("\"platform\"\\s*:\\s*(\\d+)").find(res.stdout)
            val num = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (num != null && num in 8..30) return num
        }
        return null
    }

    private fun resolveCandidateDataRoots(configuredPath: String): List<String> = buildList {
        val custom = normalizeThemeDataRoot(configuredPath)
        val isLegacyPath = custom != null && (
            custom.equals("/sdcard/MIUI/theme/.data", ignoreCase = true) ||
                custom.equals(LEGACY_THEME_DATA_ROOT, ignoreCase = true)
            )
        // Always prioritize scoped Xiaomi Themes folder unless user explicitly set a non-legacy custom path
        if (custom != null && !isLegacyPath) {
            add(custom)
        }
        add(SCOPED_THEME_DATA_ROOT)
        add(LEGACY_THEME_DATA_ROOT)
    }.distinct()

    private fun collectPreviewImages(extractedDir: File): List<File> {
        val previewDir = File(extractedDir, "preview")
        if (!previewDir.isDirectory) return emptyList()
        return previewDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase(Locale.US) in IMAGE_EXTENSIONS }
            .sortedBy { it.name.lowercase(Locale.US) }
            .toList()
    }

    private fun zipDirectoryContents(sourceDir: File, destZip: File) {
        destZip.parentFile?.mkdirs()
        val basePrefix = sourceDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zos ->
            sourceDir.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val rel = file.canonicalPath.removePrefix(basePrefix).replace(File.separatorChar, '/')
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(file).use { fis -> fis.copyTo(zos, bufferSize = 16 * 1024) }
                    zos.closeEntry()
                }
        }
    }

    private fun normalizeThemeDataRoot(rawPath: String): String? {
        val trimmed = rawPath.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        return when {
            trimmed.endsWith("/.data/content") -> trimmed.removeSuffix("/content")
            trimmed.endsWith("/.data") -> trimmed
            else -> null
        }
    }

    private fun computeSha1(file: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        val buf = ByteArray(16 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    private suspend fun openXiaomiThemesSection(): Boolean {
        val deepLinkCmd =
            "am start -f 335544320 " +
                "-a android.intent.action.VIEW " +
                "-d ${shellQuote(THEMES_LOCAL_LIST_URI)} " +
                "-n com.android.thememanager/.activity.ThemeTabActivity"
        log("$ $deepLinkCmd", ConsoleLevel.COMMAND)
        val deepRes = shizuku.execShell(deepLinkCmd)
        val combined = (deepRes.stdout + "\n" + deepRes.stderr).trim()
        val deepOk = deepRes.isSuccess &&
            !combined.contains("Error:", ignoreCase = true) &&
            !combined.contains("Exception", ignoreCase = true)
        if (deepOk) {
            log("[ok] Opened Xiaomi Themes -> My Themes directly", ConsoleLevel.SUCCESS)
            return true
        }

        log("[warn] Direct ThemeTabActivity launch failed: ${combined.ifBlank { "exit ${deepRes.exitCode}" }}", ConsoleLevel.INFO)
        val fallbackCmd = "monkey -p com.android.thememanager -c android.intent.category.LAUNCHER 1"
        log("$ $fallbackCmd", ConsoleLevel.COMMAND)
        shizuku.execShell(fallbackCmd)
        return false
    }

    private fun ensureShizukuConnected(): Boolean {
        val state = shizuku.state.value
        if (state !is ShizukuState.Connected) {
            log("Shizuku not connected", ConsoleLevel.ERROR)
            return false
        }
        return true
    }

    private fun resolveShizukuReadableStageDir(): File {
        val ext = appContext.getExternalFilesDir("mtz_stage")
        val target = ext ?: directories.themesStaging
        if (!target.exists()) target.mkdirs()
        return target
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun log(text: String, level: ConsoleLevel) {
        _console.update { list ->
            (list + ConsoleEntry(lineSeq.getAndIncrement(), text, level)).takeLast(MAX_CONSOLE_LINES)
        }
    }

    companion object {
        private const val MAX_CONSOLE_LINES = 200
        private const val INSTALLER_TAG = "dev.aether.app"
        private const val MIUI_ADAPTER_VERSION = 3.299999952316284
        private const val APPLY_ME_BASE_HASH = "b85235ec89d4db9c1a61d941d40fe5f5b4755a33"
        private const val THEMES_LOCAL_LIST_URI = "theme://zhuti.xiaomi.com/list?category=Theme&miback=true"

        private const val SCOPED_THEME_DATA_ROOT =
            "/storage/emulated/0/Android/data/com.android.thememanager/files/MIUI/theme/.data"
        private const val LEGACY_THEME_DATA_ROOT =
            "/storage/emulated/0/MIUI/theme/.data"

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

        private val COMPANION_RESOURCE_CODES = listOf(
            "com.miui.gallery",
            "com.miui.touchassistant",
            "framework-miui-res",
            "icons",
            "launcher",
            "lockscreen",
            "wallpaper"
        )

        private val APPLY_ME_VALID_HASHES = setOf(
            "ad3ac1f84d79b075c45ffbd69741939eabb83030",
            "de188f4d2d72f038b912312fdf78b2165e4bb313",
            "0dadcba6a6163c891e0482757d25bce7e93a0b15",
            "d286f1ee1856af0302ff856ecabd74f7517cffe8",
            "2c137834c8c5a2f99bcfbaf73839c28b21523f9e",
            "f2d9fded0326cfaeee9e9679549a3dd07db826e4",
            "fe12ae789533ddbbf37c62f11c9600b06ac74826"
        )

        private const val KIDDING_MRA_PREFIX = "<?KIDDING <o-ex:rights xmlns:o-ex=\"http://odrl.net/1.1/ODRL-EX\" xmlns:o-dd=\"http://odrl.net/1.1/ODRL-DD\" xmlns:oma-dd=\"http://www.openmobilealliance.com/oma-dd\" xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\" xmlns:xenc=\"http://www.w3.org/2001/04/xmlenc#\" o-ex:id=\"540180671866f5de38c61886bdc4cde83efeee720195636c7c18b204525443fd694d98b688f6a3611e6dc365ebec63689c4037bb064bd4ba2aadbaf5697ecde177a8f54b29c164a0b2dd6289873463e37ffb89a7d86c6a088588dd07bef602d95036e3fa61188493a98e683b26fe006aeb05942c70933cc0687693d2bd9a1910\"><o-ex:context><o-dd:version>2.1</o-dd:version><o-dd:uid>1482197195000</o-dd:uid></o-ex:context><o-ex:agreement><o-ex:asset><o-ex:context><o-dd:uid>a1b10f79828212e3565052c26af487f92c03fcbb:081c07c9eddeefa74cb5acde9dbc7715bd04401c,e9195710e65cb3fdf364a885f7f5bd3760622e92,5a85776374872e6ed4c009b6f567536b4f99c16b,925e6d97421d60f44903f6e14bf51ea6b72d6759,46c48d70b7f21ae696305d3a6dbca4aaf73f9be0,0dfa7b78f453f4d96a583bb386d54f3e81e7e697,83bb0b1583d61c06a6e436492255cac8e93a735d,1444df81a6271e0e9aa781b659dc59db72c660a5,4330fa564ef32bfda3b11e8c6e245bb90c5e8d39,da39a3ee5e6b4b0d3255bfef95601890afd80709,43598b7a7b7d2add00094be471af795204fd2917,30fcfc141f29840257f58497584b7ebeeb2082ef,a5c856d85b91885dfaa059df42f1f38eb856c903,b9f449b46b62bd4cad7cc4168c41e30c101b4259,f733f2010c8fce2b6811ce7d60045979aa69695b,8c1b6677fd44d388fca27bcb0709b2a90738e29b</o-dd:uid></o-ex:context><o-ex:digest><ds:DigestMethod Algorithm=\"nop\" /><ds:DigestValue /></o-ex:digest><ds:KeyInfo><xenc:EncryptedKey><xenc:EncryptionMethod Algorithm=\"nop\" /><ds:KeyInfo><ds:RetrievalMethod URI=\"nop\" /></ds:KeyInfo><xenc:CipherData><xenc:CipherValue /></xenc:CipherData></xenc:EncryptedKey></ds:KeyInfo></o-ex:asset><o-ex:permission><o-dd:execute><o-ex:constraint><oma-dd:individual><o-ex:context><o-dd:uid>m-1</o-dd:uid><o-dd:uid>d-1</o-dd:uid></o-ex:context></oma-dd:individual></o-ex:constraint></o-dd:execute><o-dd:export /></o-ex:permission></o-ex:agreement></o-ex:rights> ?><o-ex:rights xmlns:o-ex=\"http://odrl.net/1.1/ODRL-EX\" xmlns:o-dd=\"http://odrl.net/1.1/ODRL-DD\" xmlns:oma-dd=\"http://www.openmobilealliance.com/oma-dd\" xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\" xmlns:xenc=\"http://www.w3.org/2001/04/xmlenc#\" o-ex:id=\"\"><o-ex:context><o-dd:version>2.1</o-dd:version><o-dd:uid>1495659830000</o-dd:uid></o-ex:context><o-ex:agreement><o-ex:asset><o-ex:context><o-dd:uid>"
        private const val KIDDING_MRA_SUFFIX = "</o-dd:uid></o-ex:context><o-ex:digest><ds:DigestMethod Algorithm=\"nop\" /><ds:DigestValue /></o-ex:digest><ds:KeyInfo><xenc:EncryptedKey><xenc:EncryptionMethod Algorithm=\"nop\" /><ds:KeyInfo><ds:RetrievalMethod URI=\"nop\" /></ds:KeyInfo><xenc:CipherData><xenc:CipherValue /></xenc:CipherData></xenc:EncryptedKey></ds:KeyInfo></o-ex:asset><o-ex:permission><o-dd:execute><o-ex:constraint><oma-dd:individual><o-ex:context><o-dd:uid>m-1</o-dd:uid><o-dd:uid>d-1</o-dd:uid></o-ex:context></oma-dd:individual></o-ex:constraint></o-dd:execute><o-dd:export /></o-ex:permission></o-ex:agreement></o-ex:rights >"
        private const val APPLY_ME_SIGNED_MRA_XML = "<o-ex:rights xmlns:o-ex=\"http://odrl.net/1.1/ODRL-EX\" xmlns:o-dd=\"http://odrl.net/1.1/ODRL-DD\" xmlns:oma-dd=\"http://www.openmobilealliance.com/oma-dd\" xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\" xmlns:xenc=\"http://www.w3.org/2001/04/xmlenc#\" o-ex:id=\"559d08fd2ada38bc8cf6c964c322648218529ea37e52ad3c466c07e3e06ecb81a27cff92615cd2c5428784ed44336bf4f51e3352f498eccfae91fac5581ef7a47254ba37a27d316a3a3a801ea3b7e703d23890e07b4ef153852e35a6708d027354a68b7f2f5b39b0fdb3ec3b3ef4ed2934b8b212f56dfe341458dee5b958e5aa\"><o-ex:context><o-dd:version>2.1</o-dd:version><o-dd:uid>1511337415000</o-dd:uid></o-ex:context><o-ex:agreement><o-ex:asset><o-ex:context><o-dd:uid>b85235ec89d4db9c1a61d941d40fe5f5b4755a33:ad3ac1f84d79b075c45ffbd69741939eabb83030,de188f4d2d72f038b912312fdf78b2165e4bb313,0dadcba6a6163c891e0482757d25bce7e93a0b15,d286f1ee1856af0302ff856ecabd74f7517cffe8,2c137834c8c5a2f99bcfbaf73839c28b21523f9e,f2d9fded0326cfaeee9e9679549a3dd07db826e4,fe12ae789533ddbbf37c62f11c9600b06ac74826</o-dd:uid></o-ex:context><o-ex:digest><ds:DigestMethod Algorithm=\"nop\" /><ds:DigestValue /></o-ex:digest><ds:KeyInfo><xenc:EncryptedKey><xenc:EncryptionMethod Algorithm=\"nop\" /><ds:KeyInfo><ds:RetrievalMethod URI=\"nop\" /></ds:KeyInfo><xenc:CipherData><xenc:CipherValue /></xenc:CipherData></xenc:EncryptedKey></ds:KeyInfo></o-ex:asset><o-ex:permission><o-dd:display><o-ex:constraint><o-dd:count>0</o-dd:count></o-ex:constraint></o-dd:display><o-dd:execute><o-ex:constraint><oma-dd:individual><o-ex:context><o-dd:uid>m-1</o-dd:uid><o-dd:uid>d-1</o-dd:uid></o-ex:context></oma-dd:individual></o-ex:constraint></o-dd:execute><o-dd:export /></o-ex:permission></o-ex:agreement></o-ex:rights>"

        private val MTZ_ZIP_LIMITS = ZipLimits(
            maxEntries = 15000,
            maxTotalBytes = 1024L * 1024L * 1024L,
            maxSingleEntryBytes = 500L * 1024L * 1024L
        )
    }
}
