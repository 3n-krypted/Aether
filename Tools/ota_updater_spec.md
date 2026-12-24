Implement a lightweight, zero-extra-dependency GitHub Releases OTA updater for Aether (`dev.aether.app`):

1. **Architecture & Dependencies:**
   - Use built-in `HttpURLConnection`, existing `kotlinx.serialization`, existing `FileProvider`, and existing `ShizukuBridge` — do NOT add Retrofit, OkHttp, or third-party updater SDKs.
   - Check `https://api.github.com/repos/<my-owner>/<my-repo>/releases/latest` with ETag (`If-None-Match`) caching and a 12-hour auto-check cooldown (plus a manual "Check for Updates" trigger).

2. **Download & Install Flow:**
   - Download the matching release `.apk` into `context.cacheDir/updates/` with streaming progress, and auto-clean old APKs after install.
   - Support two install paths:
     - Standard Android `PackageInstaller` / `FileProvider` install (`REQUEST_INSTALL_PACKAGES`).
     - Optional silent update via existing `ShizukuBridge` when connected.

3. **UI (Strict Monochrome M3 Expressive):**
   - Match `core/designsystem` (`AetherColors`, `IosModalSheet`, `IosGroupedSection`, `IosPillButton`, `ExpressiveSlider`/progress bar, `#E1E0DC` accent + `#0B0B0D` ink).
   - Show an "Update Available" sheet with version tag, changelog, download progress, and Update / Later buttons.

4. **CI/CD & Release Signing:**
   - Add a `.github/workflows/release.yml` triggered on `v*` tags that builds a signed release APK (`assembleRelease`), generates a `.sha256` checksum, and publishes both to GitHub Releases.
   - Configure `app/build.gradle.kts` to read signing credentials from environment variables (CI) or an ignored `keystore.properties` (local).
   - Ensure `*.jks`, `*.keystore`, and `keystore.properties` are in `.gitignore`.