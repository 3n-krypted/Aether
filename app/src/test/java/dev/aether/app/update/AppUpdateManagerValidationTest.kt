package dev.aether.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerValidationTest {

    @Test
    fun pinnedHostConstantsMatchExpectedGitHubHosts() {
        assertEquals("api.github.com", AppUpdateManager.ALLOWED_API_HOST)
        assertEquals("github.com", AppUpdateManager.ALLOWED_GITHUB_HOST)
        assertEquals(
            setOf(
                "github.com",
                "objects.githubusercontent.com",
                "release-assets.githubusercontent.com",
                "github-releases.githubusercontent.com"
            ),
            AppUpdateManager.ALLOWED_DOWNLOAD_REDIRECT_HOSTS
        )
    }

    @Test
    fun isAllowedGitHubApiUrlEnforcesHttpsHostRepoAndSafePath() {
        assertTrue(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether/releases/latest"
            )
        )
        assertTrue(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com:443/repos/3n-krypted/Aether/releases/latest"
            )
        )

        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "http://api.github.com/repos/3n-krypted/Aether/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://evil.example/repos/3n-krypted/Aether/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/other/Aether/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://user:pass@api.github.com/repos/3n-krypted/Aether/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com:8443/repos/3n-krypted/Aether/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether/../other/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether/%2e%2e/other/releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether/releases%2flatest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether\\releases/latest"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedGitHubApiUrl(
                "https://api.github.com/repos/3n-krypted/Aether/releases/latest\nX-Injected: 1"
            )
        )
        assertFalse(AppUpdateManager.isAllowedGitHubApiUrl(""))
    }

    @Test
    fun isAllowedReleaseAssetAndPageUrlsRejectWrongHostsAndSchemes() {
        assertTrue(
            AppUpdateManager.isAllowedReleaseAssetUrl(
                "https://github.com/3n-krypted/Aether/releases/download/v1.0.19/Aether-v1.0.19.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedReleaseAssetUrl(
                "http://github.com/3n-krypted/Aether/releases/download/v1.0.19/Aether-v1.0.19.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedReleaseAssetUrl(
                "https://github.com/3n-krypted/Aether/archive/refs/tags/v1.0.19.zip"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedReleaseAssetUrl(
                "https://objects.githubusercontent.com/some/asset.apk"
            )
        )

        assertTrue(
            AppUpdateManager.isAllowedReleasePageUrl(
                "https://github.com/3n-krypted/Aether/releases/tag/v1.0.19"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedReleasePageUrl(
                "https://github.com/other/Aether/releases/tag/v1.0.19"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedReleasePageUrl(
                "http://github.com/3n-krypted/Aether/releases/tag/v1.0.19"
            )
        )
    }

    @Test
    fun isAllowedDownloadRedirectUrlPinsOnlyGitHubReleaseCdnHosts() {
        assertTrue(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://github.com/3n-krypted/Aether/releases/download/v1.0.19/Aether.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/asset.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://release-assets.githubusercontent.com/github-production-release-asset/asset.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://github-releases.githubusercontent.com/12345/asset.apk"
            )
        )

        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://github.com/other/repo/releases/download/v1.0.19/evil.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://raw.githubusercontent.com/3n-krypted/Aether/main/Aether.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://evil-objects.githubusercontent.com/asset.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://s3.amazonaws.com/bucket/Aether.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "http://objects.githubusercontent.com/github-production-release-asset/asset.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadRedirectUrl(
                "https://objects.githubusercontent.com/../escape.apk"
            )
        )
    }

    @Test
    fun sha256ValidationAndExtractionRespectWordBoundaries() {
        val validLower = "a".repeat(64)
        val validUpper = "0123456789ABCDEF".repeat(4)
        assertTrue(AppUpdateManager.isValidSha256Hex(validLower))
        assertTrue(AppUpdateManager.isValidSha256Hex("  $validUpper  "))
        assertFalse(AppUpdateManager.isValidSha256Hex("a".repeat(63)))
        assertFalse(AppUpdateManager.isValidSha256Hex("a".repeat(65)))
        assertFalse(AppUpdateManager.isValidSha256Hex("g".repeat(64)))

        assertEquals(
            validUpper.lowercase(),
            AppUpdateManager.extractSha256Hex("$validUpper  Aether-v1.0.19.apk")
        )
        assertNull(AppUpdateManager.extractSha256Hex("a".repeat(65)))
        assertNull(AppUpdateManager.extractSha256Hex("checksum missing"))
    }

    @Test
    fun sanitizeApkFileNameAndVersionWrapperBehaveSafely() {
        assertEquals("Aether-v1.0.19.apk", AppUpdateManager.sanitizeApkFileName("Aether-v1.0.19.apk", "v1.0.19"))
        assertEquals("evil_payload.apk", AppUpdateManager.sanitizeApkFileName("..evil/payload", "v1.0.19"))
        assertEquals("Aether-v1.0.19.apk", AppUpdateManager.sanitizeApkFileName("", "v1.0.19"))
        assertEquals("Aether-_v1_0_19.apk", AppUpdateManager.sanitizeApkFileName("...", "../v1/0/19"))

        assertTrue(AppUpdateManager.isUpdateVersionNewer("v1.0.19", "1.0.18"))
        assertFalse(AppUpdateManager.isUpdateVersionNewer("v1.0.18", "1.0.18"))
    }

    @Test
    fun summarizeShizukuInstallErrorExtractsConciseReason() {
        assertEquals(
            "Failure [INSTALL_FAILED_VERSION_DOWNGRADE]",
            AppUpdateManager.summarizeShizukuInstallError(
                exitCode = 1,
                rawOutput = "Performing Streamed Install\nFailure [INSTALL_FAILED_VERSION_DOWNGRADE]"
            )
        )
        assertEquals(
            "Caller (uid 10671, pid 14877) is not an attached client",
            AppUpdateManager.summarizeShizukuInstallError(
                exitCode = -1,
                rawOutput = "warning\nCaller (uid 10671, pid 14877) is not an attached client"
            )
        )
        assertEquals(
            "exit code 255",
            AppUpdateManager.summarizeShizukuInstallError(exitCode = 255, rawOutput = "   \n ")
        )
    }
}
