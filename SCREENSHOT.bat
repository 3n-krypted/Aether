@echo off
setlocal
cd /d "%~dp0"
set "SCRIPT_PATH=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$l = Get-Content -LiteralPath $env:SCRIPT_PATH; $i = [Array]::IndexOf($l, ':PS_PAYLOAD'); if ($i -lt 0) { Write-Error 'Payload marker not found.'; exit 1 }; Invoke-Expression (($l[($i+1)..($l.Length-1)]) -join [Environment]::NewLine)"
set "EXIT_CODE=%ERRORLEVEL%"
if %EXIT_CODE% NEQ 0 (
    echo.
    echo [ERROR] Screenshot failed. Check the message above.
    pause
)
exit /b %EXIT_CODE%

:PS_PAYLOAD
$ErrorActionPreference = 'Stop'
$root = (Get-Location).Path

function Find-AdbPath([string]$projectRoot) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    $localProps = Join-Path $projectRoot 'local.properties'
    if (Test-Path -LiteralPath $localProps) {
        $sdkLine = Get-Content -LiteralPath $localProps | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($sdkLine) {
            $raw = ($sdkLine -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
            $sdkDir = $raw.Replace('\\', '\').Replace('\:', ':')
            $candidates += (Join-Path $sdkDir 'platform-tools\adb.exe')
        }
    }
    if ($env:ANDROID_HOME) { $candidates += (Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe') }
    if ($env:ANDROID_SDK_ROOT) { $candidates += (Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe') }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe') }

    foreach ($c in $candidates) {
        if (Test-Path -LiteralPath $c) { return $c }
    }
    return $null
}

function Test-PngHeader([string]$filePath) {
    if (-not (Test-Path -LiteralPath $filePath)) { return $false }
    $info = Get-Item -LiteralPath $filePath
    if ($info.Length -lt 64) { return $false }
    $bytes = New-Object byte[] 4
    $fs = [System.IO.File]::OpenRead($filePath)
    try {
        $read = $fs.Read($bytes, 0, 4)
        return ($read -eq 4 -and $bytes[0] -eq 0x89 -and $bytes[1] -eq 0x50 -and $bytes[2] -eq 0x4E -and $bytes[3] -eq 0x47)
    } finally {
        $fs.Dispose()
    }
}

$adbPath = Find-AdbPath $root
if (-not $adbPath) {
    throw "adb.exe not found. Ilagay ang take_phone_screenshot.bat sa loob ng Aether root folder (katabi ng local.properties) o idagdag ang platform-tools sa PATH."
}

$adbOut = & $adbPath devices 2>&1
$onlineDevices = @($adbOut | Where-Object { $_ -match '^\S+\s+device(\s|$)' })
if ($onlineDevices.Count -eq 0) {
    throw "Walang nakakonektang Android phone sa ADB. Ikonekta muna ang phone (USB/Wireless Debugging) tapos i-run ulit."
}

$serial = ($onlineDevices[0] -split '\s+')[0]
$timestamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$outName = "phone_screenshot_${timestamp}.png"
$outPath = Join-Path $root $outName

Write-Host "[CAP] Capturing screenshot from $serial..." -ForegroundColor Cyan

# Fast binary-safe capture via adb exec-out screencap -p
$captured = $false
try {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $adbPath
    $psi.Arguments = "-s $serial exec-out screencap -p"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true

    $proc = [System.Diagnostics.Process]::Start($psi)
    $stderrTask = $proc.StandardError.ReadToEndAsync()

    $fs = [System.IO.File]::Create($outPath)
    try {
        $proc.StandardOutput.BaseStream.CopyTo($fs)
    } finally {
        $fs.Dispose()
    }

    $proc.WaitForExit()
    $null = $stderrTask.GetAwaiter().GetResult()
    if ($proc.ExitCode -eq 0 -and (Test-PngHeader $outPath)) {
        $captured = $true
    }
} catch {
    $captured = $false
}

# Fallback via /data/local/tmp + adb pull if exec-out failed
if (-not $captured) {
    if (Test-Path -LiteralPath $outPath) { Remove-Item -LiteralPath $outPath -Force -ErrorAction SilentlyContinue }
    $remoteTmp = "/data/local/tmp/aether_sc_${timestamp}.png"
    & $adbPath -s $serial shell screencap -p $remoteTmp
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to capture screenshot on device $serial."
    }
    & $adbPath -s $serial pull $remoteTmp $outPath | Out-Null
    & $adbPath -s $serial shell rm -f $remoteTmp | Out-Null
    if (-not (Test-PngHeader $outPath)) {
        throw "Captured file is not a valid PNG screenshot."
    }
}

Write-Host "[OK] Saved: $outName" -ForegroundColor Green
