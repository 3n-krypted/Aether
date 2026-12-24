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

function Find-BuiltReleaseApk([string]$projectRoot) {
    $searchDirs = @()
    if ($env:LOCALAPPDATA) {
        $searchDirs += (Join-Path $env:LOCALAPPDATA 'AetherBuild\app\outputs\apk\release')
    }
    $searchDirs += (Join-Path $projectRoot 'app\build\outputs\apk\release')

    foreach ($dir in $searchDirs) {
        if (-not (Test-Path -LiteralPath $dir)) { continue }
        $unsigned = Join-Path $dir 'app-release-unsigned.apk'
        if (Test-Path -LiteralPath $unsigned) {
            return @{ Path = $unsigned; IsSigned = $false }
        }
        $signed = Join-Path $dir 'app-release.apk'
        if (Test-Path -LiteralPath $signed) {
            return @{ Path = $signed; IsSigned = $true }
        }
        $anyApk = Get-ChildItem -LiteralPath $dir -Filter '*.apk' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1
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
$signedApk = Join-Path $apkOutDir 'Aether-release-local-signed.apk'

# 3. Sign with local debug.keystore so adb install -r upgrades cleanly over existing Debug Aether (no data loss)
$signer = Find-ApkSigner $sdkDir
if (-not $signer) {
    throw "apksigner not found under Android SDK build-tools ($sdkDir\build-tools). Install Android SDK Build-Tools."
}
$keystore = Ensure-DebugKeystore $javaHome

Write-Host ""
Write-Host "[SIGN] Signing Release APK with local debug.keystore (build-tools $($signer.Version))..." -ForegroundColor Cyan
if ($signer.Kind -eq 'jar') {
    $javaExe = Join-Path $javaHome 'bin\java.exe'
    & $javaExe -jar $signer.Path sign --ks $keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $signedApk $apkInfo.Path
} else {
    & $signer.Path sign --ks $keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $signedApk $apkInfo.Path
}
if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $signedApk)) {
    throw "Failed to sign Release APK (exit code $LASTEXITCODE)."
}

$sizeMb = [Math]::Round((Get-Item -LiteralPath $signedApk).Length / 1MB, 2)
Write-Host "[OK] Signed Release APK ready: $signedApk ($sizeMb MB)" -ForegroundColor Green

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
    & $adbPath -s $serial install -r -d $signedApk
    if ($LASTEXITCODE -ne 0) {
        throw "adb install failed on $serial (exit code $LASTEXITCODE). If a different keystore was previously used, uninstall Aether first."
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
Write-Host "[INFO] Test HWUI rendering bars now. To return to Debug later, just run gradlew.bat installDebug." -ForegroundColor Gray
