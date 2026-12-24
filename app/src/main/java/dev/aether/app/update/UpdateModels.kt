package dev.aether.app.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type") val contentType: String = ""
)

data class ReleaseInfo(
    val tagName: String,
    val normalizedVersion: String,
    val title: String,
    val changelog: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256Url: String?,
    val htmlUrl: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState

    data class Available(
        val release: ReleaseInfo,
        val errorMessage: String? = null,
        val needsUnknownSourcesPermission: Boolean = false,
        val cachedApkPath: String? = null
    ) : UpdateUiState

    data class Downloading(
        val release: ReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progress: Float
    ) : UpdateUiState

    data class Verifying(
        val release: ReleaseInfo
    ) : UpdateUiState

    data class Installing(
        val release: ReleaseInfo,
        val viaShizuku: Boolean
    ) : UpdateUiState

    data class UpToDate(
        val checkedAtMillis: Long
    ) : UpdateUiState

    data class Error(
        val message: String,
        val release: ReleaseInfo? = null
    ) : UpdateUiState
}

sealed interface UpdateCheckOutcome {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckOutcome
    data object UpToDate : UpdateCheckOutcome
    data object NoReleasesYet : UpdateCheckOutcome
    data class Failed(val message: String) : UpdateCheckOutcome
    data object SkippedCooldown : UpdateCheckOutcome
}

object SemanticVersion {
    private data class Parsed(
        val core: List<Int>,
        val prerelease: List<String>
    )

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').trim()

    fun isNewer(remoteTag: String, currentVersion: String): Boolean =
        compare(remoteTag, currentVersion) > 0

    fun compare(left: String, right: String): Int {
        val a = parse(left)
        val b = parse(right)
        if (a == null && b == null) return 0
        if (a == null) return -1
        if (b == null) return 1

        val maxCore = maxOf(a.core.size, b.core.size)
        for (i in 0 until maxCore) {
            val av = a.core.getOrElse(i) { 0 }
            val bv = b.core.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }

        // Release (no prerelease) takes precedence over prerelease: 1.0.0 > 1.0.0-beta.1
        val aHasPre = a.prerelease.isNotEmpty()
        val bHasPre = b.prerelease.isNotEmpty()
        if (!aHasPre && !bHasPre) return 0
        if (!aHasPre) return 1
        if (!bHasPre) return -1

        val maxPre = maxOf(a.prerelease.size, b.prerelease.size)
        for (i in 0 until maxPre) {
            val ap = a.prerelease.getOrNull(i) ?: return -1
            val bp = b.prerelease.getOrNull(i) ?: return 1
            val ai = ap.toIntOrNull()
            val bi = bp.toIntOrNull()
            val cmp = when {
                ai != null && bi != null -> ai.compareTo(bi)
                ai != null -> -1
                bi != null -> 1
                else -> ap.compareTo(bp, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    private fun parse(raw: String): Parsed? {
        val cleaned = normalize(raw)
        if (cleaned.isEmpty()) return null
        val corePart = cleaned.substringBefore('-')
        val prePart = if ('-' in cleaned) cleaned.substringAfter('-') else ""
        val coreNumbers = corePart.split('.').mapNotNull { seg ->
            val digits = seg.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
        if (coreNumbers.isEmpty()) return null
        val preSegments = if (prePart.isBlank()) {
            emptyList()
        } else {
            prePart.split('.').filter { it.isNotBlank() }
        }
        return Parsed(core = coreNumbers, prerelease = preSegments)
    }
}
