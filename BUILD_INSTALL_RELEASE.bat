@echo off
setlocal
cd /d "%~dp0"
set "SCRIPT_PATH=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$l = Get-Content -LiteralPath $env:SCRIPT_PATH -Encoding UTF8; $i = [Array]::IndexOf($l, ':PS_PAYLOAD'); if ($i -lt 0) { Write-Error 'Payload marker not found.'; exit 1 }; Invoke-Expression (($l[($i+1)..($l.Length-1)]) -join [Environment]::NewLine)"
set "EXIT_CODE=%ERRORLEVEL%"
echo.
if %EXIT_CODE% EQU 0 (
    echo [DONE] Process finished.
) else (
    echo [ERROR] Process failed. Check the message above.
)
pause
exit /b %EXIT_CODE%

:PS_PAYLOAD
$ErrorActionPreference = 'Stop'
$startDir = (Get-Location).Path
$appId = 'dev.aether.app'

# 1. Locate Aether project root (works in Aether\ or Aether\Tools\)
function Resolve-ProjectRoot([string]$dir) {
    $candidates = @($dir)
    $parent = Split-Path -Path $dir -Parent
    if ($parent) { $candidates += $parent }
    foreach ($c in $candidates) {
        if (
            (Test-Path -LiteralPath (Join-Path $c 'settings.gradle.kts')) -and
            (Test-Path -LiteralPath (Join-Path $c 'gradlew.bat')) -and
            (Test-Path -LiteralPath (Join-Path $c 'app'))
        ) {
            return $c
        }
    }
    throw "Wrong folder. Place BUILD_INSTALL_RELEASE.bat in the Aether root folder or Aether\Tools\ folder and run it again."
}

function Resolve-JavaHome() {
    if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        return $env:JAVA_HOME
    }
    $candidates = @(
        'C:\Program Files\Android\Android Studio\jbr',
        'C:\Users\mrkyd\.jdks\jbr-21.0.11'
    )
    $jdkRoot = Join-Path $env:USERPROFILE '.jdks'
    if (Test-Path -LiteralPath $jdkRoot) {
        Get-ChildItem -LiteralPath $jdkRoot -Directory -ErrorAction SilentlyContinue | ForEach-Object {
            $candidates += $_.FullName
        }
    }
    foreach ($c in $candidates) {
        if (Test-Path -LiteralPath (Join-Path $c 'bin\java.exe')) {
            $env:JAVA_HOME = $c
            return $c
        }
    }
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) {
        $binDir = Split-Path -Path $javaCmd.Source -Parent
        $homeDir = Split-Path -Path $binDir -Parent
        $env:JAVA_HOME = $homeDir
        return $homeDir
    }
    throw "JDK / JAVA_HOME not found. Install Android Studio or set JAVA_HOME."
}

function Find-AndroidSdk([string]$projectRoot) {
    $candidates = @()
    $localProps = Join-Path $projectRoot 'local.properties'
    if (Test-Path -LiteralPath $localProps) {
        $sdkLine = Get-Content -LiteralPath $localProps | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($sdkLine) {
            $raw = ($sdkLine -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
            $candidates += $raw.Replace('\\', '\').Replace('\:', ':')
        }
    }
    if ($env:ANDROID_HOME) { $candidates += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $candidates += $env:ANDROID_SDK_ROOT }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }

    foreach ($c in $candidates) {
        if ($c -and (Test-Path -LiteralPath $c)) { return $c }
    }
    return $null
}

function Find-AdbPath([string]$sdkDir) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    if ($sdkDir) {
        $p = Join-Path $sdkDir 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $p) { return $p }
    }
    return $null
}

function Find-ApkSigner([string]$sdkDir) {
    if (-not $sdkDir) { return $null }
    $btDir = Join-Path $sdkDir 'build-tools'
    if (-not (Test-Path -LiteralPath $btDir)) { return $null }

    $versions = Get-ChildItem -LiteralPath $btDir -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending
    foreach ($v in $versions) {
        $jar = Join-Path $v.FullName 'lib\apksigner.jar'
        if (Test-Path -LiteralPath $jar) {
            return @{ Kind = 'jar'; Path = $jar; Version = $v.Name }
        }
        $bat = Join-Path $v.FullName 'apksigner.bat'
        if (Test-Path -LiteralPath $bat) {
            return @{ Kind = 'bat'; Path = $bat; Version = $v.Name }
        }
    }
    return $null
}

function Ensure-DebugKeystore([string]$javaHome) {
    $androidDir = Join-Path $env:USERPROFILE '.android'
    $ks = Join-Path $androidDir 'debug.keystore'
    if (Test-Path -LiteralPath $ks) { return $ks }

    if (-not (Test-Path -LiteralPath $androidDir)) {
        New-Item -ItemType Directory -Path $androidDir -Force | Out-Null
    }
    $keytool = Join-Path $javaHome 'bin\keytool.exe'
    if (-not (Test-Path -LiteralPath $keytool)) {
        throw "debug.keystore not found at '$ks' and keytool.exe is missing."
    }
    Write-Host "[SIGN] Creating local debug.keystore..." -ForegroundColor Yellow
    & $keytool -genkeypair -v -keystore $ks -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $ks)) {
        throw "Failed to create debug.keystore."
    }
    return $ks
}

function Get-ApkSignerCertInfo($signer, [string]$javaHome, [string]$apkPath) {
    if (-not $signer -or -not (Test-Path -LiteralPath $apkPath)) { return $null }
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        if ($signer.Kind -eq 'jar') {
            $javaExe = Join-Path $javaHome 'bin\java.exe'
            $raw = & $javaExe -jar $signer.Path verify --print-certs $apkPath 2>&1
        } else {
            $raw = & $signer.Path verify --print-certs $apkPath 2>&1
        }
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevPref
    }
    $lines = @($raw | ForEach-Object { "$_" })
    $dnLines = @($lines | Where-Object { $_ -match 'Signer #\d+ certificate DN:' })
    $allDns = @($dnLines | ForEach-Object { ($_ -replace '^.*Signer #\d+ certificate DN:\s*', '').Trim() } | Where-Object { $_ })
    $shaLine = $lines | Where-Object { $_ -match 'Signer #1 certificate SHA-256 digest:' } | Select-Object -First 1
    $dn = if ($allDns.Count -gt 0) { $allDns[0] } else { '' }
    $sha = if ($shaLine) { ($shaLine -replace '^.*Signer #1 certificate SHA-256 digest:\s*', '').Trim() } else { '' }
    $isDebug = (@($allDns | Where-Object { $_ -match '(?i)(?:^|,)\s*CN=Android Debug\s*(?:,|$)' }).Count -gt 0)
    return @{
        Valid   = ($code -eq 0)
        Dn      = $dn
        AllDns  = $allDns
        IsDebug = $isDebug
        Sha256  = $sha
        Raw     = ($lines -join [Environment]::NewLine)
    }
}

function Find-BuiltReleaseApk([string]$projectRoot) {
    $searchDirs = @()
    if ($env:LOCALAPPDATA) {
        $searchDirs += (Join-Path $env:LOCALAPPDATA 'AetherBuild\app\outputs\apk\release')
    }
    $searchDirs += (Join-Path $projectRoot 'app\build\outputs\apk\release')

    foreach ($dir in $searchDirs) {
        if (-not (Test-Path -LiteralPath $dir)) { continue }
        $signed = Join-Path $dir 'app-release.apk'
        $unsigned = Join-Path $dir 'app-release-unsigned.apk'
        $hasSigned = Test-Path -LiteralPath $signed
        $hasUnsigned = Test-Path -LiteralPath $unsigned

        if ($hasSigned -and (-not $hasUnsigned -or (Get-Item -LiteralPath $signed).LastWriteTimeUtc -ge (Get-Item -LiteralPath $unsigned).LastWriteTimeUtc)) {
            return @{ Path = $signed; IsSigned = $true }
        }
        if ($hasUnsigned) {
            return @{ Path = $unsigned; IsSigned = $false }
        }
        $anyApk = Get-ChildItem -LiteralPath $dir -Filter '*.apk' -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -ne 'Aether-release-local-signed.apk' } |
            Sort-Object LastWriteTimeUtc -Descending |
            Select-Object -First 1
        if ($anyApk) {
            return @{ Path = $anyApk.FullName; IsSigned = ($anyApk.Name -notmatch 'unsigned') }
        }
    }
    return $null
}

$projectRoot = Resolve-ProjectRoot $startDir
$javaHome = Resolve-JavaHome
$sdkDir = Find-AndroidSdk $projectRoot
$gradlew = Join-Path $projectRoot 'gradlew.bat'

Write-Host "[ROOT] Project: $projectRoot" -ForegroundColor Gray
Write-Host "[JDK]  $javaHome" -ForegroundColor Gray

# 2. Build R8-optimized Release APK
Write-Host ""
Write-Host "[BUILD] Running gradlew.bat :app:assembleRelease (R8 + Resource Shrinking)..." -ForegroundColor Cyan
Push-Location -LiteralPath $projectRoot
try {
    & $gradlew ':app:assembleRelease'
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle :app:assembleRelease failed (exit code $LASTEXITCODE). Review the build error above."
    }
} finally {
    Pop-Location
}

$apkInfo = Find-BuiltReleaseApk $projectRoot
if (-not $apkInfo) {
    throw "Could not find built Release APK in %LOCALAPPDATA%\AetherBuild\app\outputs\apk\release or app\build\outputs\apk\release."
}

$apkOutDir = Split-Path -Path $apkInfo.Path -Parent
$staleLocalSigned = Join-Path $apkOutDir 'Aether-release-local-signed.apk'
$signer = Find-ApkSigner $sdkDir
$installApk = $apkInfo.Path
$installIsDebugSigned = $false

# 3. Preserve Gradle's release keystore signature when present (required for GitHub OTA updates).
#    Only fall back to local debug.keystore when app/build.gradle.kts produced an unsigned APK.
Write-Host ""
if ($apkInfo.IsSigned) {
    if ($signer) {
        $certInfo = Get-ApkSignerCertInfo $signer $javaHome $apkInfo.Path
        if (-not $certInfo -or -not $certInfo.Valid) {
            $rawOut = if ($certInfo) { $certInfo.Raw } else { 'apksigner returned no result.' }
            throw "Built Release APK failed signature verification:`n$rawOut"
        }
        Write-Host "[SIGN] Keeping Gradle-signed Release APK (build-tools $($signer.Version))." -ForegroundColor Green
        if ($certInfo.Dn) { Write-Host "[CERT] DN: $($certInfo.Dn)" -ForegroundColor Gray }
        if ($certInfo.Sha256) { Write-Host "[CERT] SHA-256: $($certInfo.Sha256)" -ForegroundColor Gray }
        if ($certInfo.IsDebug) {
            $installIsDebugSigned = $true
            Write-Host "[WARN] This APK is signed with Android Debug key - GitHub OTA updates will NOT install over it." -ForegroundColor Yellow
        }
    } else {
        Write-Host "[SIGN] Keeping Gradle-signed Release APK (apksigner not found to print cert)." -ForegroundColor Green
    }
    if (Test-Path -LiteralPath $staleLocalSigned) {
        Remove-Item -LiteralPath $staleLocalSigned -Force -ErrorAction SilentlyContinue
    }
} else {
    if (-not $signer) {
        throw "apksigner not found under Android SDK build-tools ($sdkDir\build-tools). Install Android SDK Build-Tools."
    }
    $keystore = Ensure-DebugKeystore $javaHome
    $installIsDebugSigned = $true
    Write-Host "[WARN] No local release keystore configured - Gradle built an unsigned APK." -ForegroundColor Yellow
    Write-Host "[WARN] Fallback debug.keystore signing breaks GitHub OTA updates (signature mismatch)." -ForegroundColor Yellow
    Write-Host "[SIGN] Signing unsigned Release APK with local debug.keystore (build-tools $($signer.Version))..." -ForegroundColor Cyan
    $prevSignPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    if ($signer.Kind -eq 'jar') {
        $javaExe = Join-Path $javaHome 'bin\java.exe'
        & $javaExe -jar $signer.Path sign --ks $keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $staleLocalSigned $apkInfo.Path
    } else {
        & $signer.Path sign --ks $keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $staleLocalSigned $apkInfo.Path
    }
    $signExit = $LASTEXITCODE
    $ErrorActionPreference = $prevSignPref
    if ($signExit -ne 0 -or -not (Test-Path -LiteralPath $staleLocalSigned)) {
        throw "Failed to sign Release APK (exit code $signExit)."
    }
    $installApk = $staleLocalSigned
}

$sizeMb = [Math]::Round((Get-Item -LiteralPath $installApk).Length / 1MB, 2)
Write-Host "[OK] Ready to install: $installApk ($sizeMb MB)" -ForegroundColor Green

# 4. Zero-prompt ADB install, ART AOT speed compilation, and launch
$adbPath = Find-AdbPath $sdkDir
if (-not $adbPath) {
    Write-Host "[STOP] adb.exe not found. Signed Release APK is built; skipping install." -ForegroundColor Yellow
    return
}

$prevPref = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
$adbOut = & $adbPath devices 2>&1
$ErrorActionPreference = $prevPref

$onlineDevices = @($adbOut | ForEach-Object { "$_" } | Where-Object { $_ -match '^\S+\s+device(\s|$)' })
if ($onlineDevices.Count -eq 0) {
    Write-Host "[STOP] No connected Android phone detected via ADB. Signed Release APK is ready; skipping install." -ForegroundColor Yellow
    return
}

foreach ($line in $onlineDevices) {
    $serial = ($line -split '\s+')[0]
    Write-Host ""
    Write-Host "[INSTALL] Installing R8 Release APK on $serial (keeping app data)..." -ForegroundColor Cyan
    $prevInstallPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $installOut = & $adbPath -s $serial install -r -d $installApk 2>&1
    $installExit = $LASTEXITCODE
    $ErrorActionPreference = $prevInstallPref
    $installOut | ForEach-Object { Write-Host "$_" }
    if ($installExit -ne 0) {
        $joinedInstall = ($installOut | ForEach-Object { "$_" }) -join "`n"
        if ($joinedInstall -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
            if ($installIsDebugSigned) {
                throw "Signature mismatch on $serial - this APK is signed with Android Debug key, while installed Aether uses a different signing key (likely an official release build). Do NOT uninstall an official release build just to install this fallback APK. Configure keystore.properties for release signing or install the official GitHub Release APK."
            }
            throw "Signature mismatch on $serial - installed Aether uses a different signing key (e.g. a Debug build or an older BUILD_INSTALL_RELEASE.bat build signed with debug.keystore). Back up your data if needed, uninstall Aether ONCE ('adb uninstall $appId' or from phone Settings), then re-run BUILD_INSTALL_RELEASE.bat or install the official GitHub Release APK so future OTA updates work."
        }
        throw "adb install failed on $serial (exit code $installExit)."
    }

    Write-Host "[AOT] Pre-compiling ART bytecode (speed) for true Play Store release speed..." -ForegroundColor Cyan
    $prevAot = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & $adbPath -s $serial shell cmd package compile -m speed -f $appId 2>&1 | Out-Null
    $ErrorActionPreference = $prevAot

    Write-Host "[LAUNCH] Starting $appId on $serial..." -ForegroundColor Cyan
    & $adbPath -s $serial shell am force-stop $appId | Out-Null
    & $adbPath -s $serial shell am start -n "$appId/.MainActivity" | Out-Null
}

Write-Host ""
Write-Host "[OK] R8 Release build installed, AOT-compiled, and launched on phone." -ForegroundColor Green
if ($installIsDebugSigned) {
    Write-Host "[WARN] Installed APK is signed with Android Debug key - GitHub OTA updates will NOT install over it. Configure keystore.properties or install the official GitHub Release APK for OTA updates." -ForegroundColor Yellow
} else {
    Write-Host "[INFO] Test HWUI rendering bars now. Release-signed builds match GitHub OTA updates (switching to/from Debug requires uninstalling once due to different signing keys)." -ForegroundColor Gray
}
