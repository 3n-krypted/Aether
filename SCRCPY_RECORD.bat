@echo off
setlocal
cd /d "%~dp0"
set "SCRIPT_PATH=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$l = Get-Content -LiteralPath $env:SCRIPT_PATH -Encoding UTF8; $i = [Array]::IndexOf($l, ':PS_PAYLOAD'); if ($i -lt 0) { Write-Error 'Payload marker not found.'; exit 1 }; Invoke-Expression (($l[($i+1)..($l.Length-1)]) -join [Environment]::NewLine)"
set "EXIT_CODE=%ERRORLEVEL%"
if %EXIT_CODE% NEQ 0 (
    echo.
    echo [ERROR] scrcpy recording failed. Check the message above.
    pause
)
exit /b %EXIT_CODE%

:PS_PAYLOAD
$ErrorActionPreference = 'Stop'
$root = (Get-Location).Path

# Helper for clean Ctrl+C fallback signal if CloseMainWindow is not enough
Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
public static class ConsoleSignalHelper {
    [DllImport("kernel32.dll", SetLastError = true)]
    public static extern bool SetConsoleCtrlHandler(IntPtr HandlerRoutine, bool Add);

    [DllImport("kernel32.dll", SetLastError = true)]
    public static extern bool GenerateConsoleCtrlEvent(uint dwCtrlEvent, uint dwProcessGroupId);

    public static void SendCtrlCToChildren() {
        SetConsoleCtrlHandler(IntPtr.Zero, true);
        try {
            GenerateConsoleCtrlEvent(0, 0);
        } finally {
            System.Threading.Thread.Sleep(250);
            SetConsoleCtrlHandler(IntPtr.Zero, false);
        }
    }
}
"@ -ErrorAction SilentlyContinue

function Find-AdbPath([string]$startDir) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    $searchDirs = @($startDir)
    $parentDir = Split-Path -Path $startDir -Parent
    if ($parentDir) { $searchDirs += $parentDir }

    foreach ($dir in $searchDirs) {
        $localProps = Join-Path $dir 'local.properties'
        if (Test-Path -LiteralPath $localProps) {
            $sdkLine = Get-Content -LiteralPath $localProps | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
            if ($sdkLine) {
                $raw = ($sdkLine -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
                $sdkDir = $raw.Replace('\\', '\').Replace('\:', ':')
                $candidates += (Join-Path $sdkDir 'platform-tools\adb.exe')
            }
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

function Find-ScrcpyPath([string]$startDir) {
    $cmd = Get-Command scrcpy -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    $searchDirs = @($startDir)
    $parentDir = Split-Path -Path $startDir -Parent
    if ($parentDir) { $searchDirs += $parentDir }

    foreach ($dir in $searchDirs) {
        $candidates += (Join-Path $dir 'scrcpy.exe')
        $candidates += (Join-Path $dir 'scrcpy\scrcpy.exe')
        $win64Dirs = Get-ChildItem -LiteralPath $dir -Directory -Filter 'scrcpy-win64*' -ErrorAction SilentlyContinue
        foreach ($d in $win64Dirs) {
            $candidates += (Join-Path $d.FullName 'scrcpy.exe')
        }
    }

    $candidates += 'C:\scrcpy\scrcpy.exe'
    $candidates += 'C:\Program Files\scrcpy\scrcpy.exe'
    if ($env:USERPROFILE) {
        $candidates += (Join-Path $env:USERPROFILE 'scoop\shims\scrcpy.exe')
        $candidates += (Join-Path $env:USERPROFILE 'scoop\apps\scrcpy\current\scrcpy.exe')
    }
    if ($env:LOCALAPPDATA) {
        $wingetPkgs = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages'
        if (Test-Path -LiteralPath $wingetPkgs) {
            $hits = Get-ChildItem -LiteralPath $wingetPkgs -Directory -Filter 'Genymobile.scrcpy*' -ErrorAction SilentlyContinue
            foreach ($h in $hits) {
                $exe = Get-ChildItem -LiteralPath $h.FullName -Recurse -Filter 'scrcpy.exe' -ErrorAction SilentlyContinue | Select-Object -First 1
                if ($exe) { $candidates += $exe.FullName }
            }
        }
    }

    foreach ($c in $candidates) {
        if (Test-Path -LiteralPath $c) { return $c }
    }
    return $null
}

function Install-PortableScrcpy([string]$targetRoot) {
    Write-Host "[SETUP] scrcpy.exe not found. Downloading latest portable scrcpy (win64)..." -ForegroundColor Yellow
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

    $headers = @{ 'User-Agent' = 'Aether-Scrcpy-Recorder/1.0' }
    $release = Invoke-RestMethod -Uri 'https://api.github.com/repos/Genymobile/scrcpy/releases/latest' -Headers $headers -TimeoutSec 25
    $asset = $release.assets | Where-Object { $_.name -match '^scrcpy-win64-.*\.zip$' } | Select-Object -First 1
    if (-not $asset) {
        throw "Could not find scrcpy-win64 zip asset in latest GitHub release."
    }

    $scrcpyDir = Join-Path $targetRoot 'scrcpy'
    $tmpZip = Join-Path $targetRoot 'scrcpy_download.tmp.zip'
    $tmpExtract = Join-Path $targetRoot 'scrcpy_extract_tmp'

    try {
        Write-Host "[SETUP] Downloading $($asset.name)..." -ForegroundColor Cyan
        Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $tmpZip -Headers $headers -UseBasicParsing -TimeoutSec 120

        if (Test-Path -LiteralPath $tmpExtract) { Remove-Item -LiteralPath $tmpExtract -Recurse -Force }
        Expand-Archive -LiteralPath $tmpZip -DestinationPath $tmpExtract -Force

        $foundExe = Get-ChildItem -LiteralPath $tmpExtract -Recurse -Filter 'scrcpy.exe' | Select-Object -First 1
        if (-not $foundExe) {
            throw "Downloaded archive does not contain scrcpy.exe."
        }

        if (Test-Path -LiteralPath $scrcpyDir) { Remove-Item -LiteralPath $scrcpyDir -Recurse -Force }
        Move-Item -LiteralPath $foundExe.Directory.FullName -Destination $scrcpyDir -Force

        $installedExe = Join-Path $scrcpyDir 'scrcpy.exe'
        if (-not (Test-Path -LiteralPath $installedExe)) {
            throw "Failed to finalize portable scrcpy installation."
        }
        Write-Host "[SETUP] Installed portable scrcpy to: $scrcpyDir" -ForegroundColor Green
        return $installedExe
    } finally {
        if (Test-Path -LiteralPath $tmpZip) { Remove-Item -LiteralPath $tmpZip -Force -ErrorAction SilentlyContinue }
        if (Test-Path -LiteralPath $tmpExtract) { Remove-Item -LiteralPath $tmpExtract -Recurse -Force -ErrorAction SilentlyContinue }
    }
}

function Test-Mp4Header([string]$filePath) {
    if (-not (Test-Path -LiteralPath $filePath)) { return $false }
    $info = Get-Item -LiteralPath $filePath
    if ($info.Length -lt 1024) { return $false }
    $bytes = New-Object byte[] 12
    $fs = [System.IO.File]::OpenRead($filePath)
    try {
        $read = $fs.Read($bytes, 0, 12)
        if ($read -lt 8) { return $false }
        return ($bytes[4] -eq 0x66 -and $bytes[5] -eq 0x74 -and $bytes[6] -eq 0x79 -and $bytes[7] -eq 0x70)
    } finally {
        $fs.Dispose()
    }
}

function Start-ScrcpyRecord([string]$scrcpyExe, [string]$devSerial, [string]$codec, [string]$bitrate, [int]$fps, [string]$destFile) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $scrcpyExe
    $psi.WorkingDirectory = Split-Path -Path $scrcpyExe -Parent
    $psi.Arguments = "-s $devSerial --video-codec=$codec --video-bit-rate=$bitrate --max-fps=$fps --no-audio --window-width=340 --window-title `"Aether ${fps}fps Recorder`" --record `"$destFile`""
    $psi.UseShellExecute = $false
    # Redirect stdin so scrcpy NEVER steals Enter/Spacebar from the console window
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $false

    $p = [System.Diagnostics.Process]::Start($psi)
    return @{
        Process = $p
        StdoutTask = $p.StandardOutput.ReadToEndAsync()
        StderrTask = $p.StandardError.ReadToEndAsync()
    }
}

$scrcpyPath = Find-ScrcpyPath $root
if (-not $scrcpyPath) {
    $scrcpyPath = Install-PortableScrcpy $root
}

# Reuse existing SDK adb.exe if available so Wireless Debugging / USB ADB daemon never restarts
$adbPath = Find-AdbPath $root
if ($adbPath) {
    $env:ADB = $adbPath
} else {
    $bundledAdb = Join-Path (Split-Path -Path $scrcpyPath -Parent) 'adb.exe'
    if (Test-Path -LiteralPath $bundledAdb) {
        $adbPath = $bundledAdb
        $env:ADB = $adbPath
    }
}

if (-not $adbPath) {
    throw "adb.exe not found. Ikonekta ang phone at siguraduhing nasa PATH o nasa scrcpy folder ang adb.exe."
}

$prevPref = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
$adbOut = & $adbPath devices 2>&1
$ErrorActionPreference = $prevPref

$onlineDevices = @($adbOut | ForEach-Object { "$_" } | Where-Object { $_ -match '^\S+\s+device(\s|$)' })
if ($onlineDevices.Count -eq 0) {
    throw "Walang nakakonektang Android phone sa ADB. Ikonekta muna ang phone (USB/Wireless Debugging) tapos i-run ulit."
}

$serial = ($onlineDevices[0] -split '\s+')[0]
$timestamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$outName = "scrcpy_recording_${timestamp}.mp4"
$outPath = Join-Path $root $outName

$profiles = @(
    @{ Codec = 'h265'; Bitrate = '24M'; Fps = 120; Label = 'H.265 120fps @ 24 Mbps' },
    @{ Codec = 'h264'; Bitrate = '20M'; Fps = 120; Label = 'H.264 120fps @ 20 Mbps' },
    @{ Codec = 'h264'; Bitrate = '16M'; Fps = 90;  Label = 'H.264 90fps @ 16 Mbps' }
)

$rec = $null
$activeLabel = ''
$lastErr = ''

foreach ($prof in $profiles) {
    if (Test-Path -LiteralPath $outPath) {
        Remove-Item -LiteralPath $outPath -Force -ErrorAction SilentlyContinue
    }
    Write-Host "[REC] Starting scrcpy ($($prof.Label)) on $serial..." -ForegroundColor Cyan
    $attempt = Start-ScrcpyRecord $scrcpyPath $serial $prof.Codec $prof.Bitrate $prof.Fps $outPath
    Start-Sleep -Milliseconds 1400

    if (-not $attempt.Process.HasExited) {
        $rec = $attempt
        $activeLabel = $prof.Label
        break
    }

    $outTxt = $attempt.StdoutTask.GetAwaiter().GetResult()
    $errTxt = $attempt.StderrTask.GetAwaiter().GetResult()
    $lastErr = ($errTxt + " " + $outTxt).Trim()
    Write-Host "[WARN] $($prof.Label) failed. Trying fallback..." -ForegroundColor Yellow
}

if (-not $rec) {
    throw "Could not start scrcpy recording on $serial. Details: $lastErr"
}

# Flush stale keys before entering timer loop
try {
    while ([Console]::KeyAvailable) { $null = [Console]::ReadKey($true) }
} catch {}

Write-Host "[REC] LIVE ($activeLabel)! Press [ENTER] / [SPACE] or close preview window to save." -ForegroundColor Green

$sw = [System.Diagnostics.Stopwatch]::StartNew()
$prevTreatCtrlC = [Console]::TreatControlCAsInput
try { [Console]::TreatControlCAsInput = $true } catch {}

try {
    while (-not $rec.Process.HasExited) {
        $elapsed = $sw.Elapsed
        $timerStr = "{0:00}:{1:00}" -f [int]$elapsed.TotalMinutes, $elapsed.Seconds
        Write-Host -NoNewline "`r      Elapsed: $timerStr  (ENTER / SPACE or close window to stop)   " -ForegroundColor Gray

        $stopRequested = $false
        try {
            if ([Console]::KeyAvailable) {
                $key = [Console]::ReadKey($true)
                $kName = $key.Key.ToString()
                $kChar = $key.KeyChar
                if (
                    $kName -eq 'Enter' -or
                    $kName -eq 'Spacebar' -or
                    $kName -eq 'Escape' -or
                    $kName -eq 'Q' -or
                    $kChar -eq "`r" -or
                    $kChar -eq "`n" -or
                    $kChar -eq ' ' -or
                    [int]$kChar -eq 3
                ) {
                    $stopRequested = $true
                }
            }
        } catch {
            if ($Host.UI.RawUI.KeyAvailable) {
                $null = $Host.UI.RawUI.ReadKey('NoEcho,IncludeKeyDown')
                $stopRequested = $true
            }
        }

        if ($stopRequested) {
            Write-Host ""
            Write-Host "[STOP] Finalizing MP4 cleanly..." -ForegroundColor Cyan
            try { $null = $rec.Process.CloseMainWindow() } catch {}
            if (-not $rec.Process.WaitForExit(4500)) {
                try { [ConsoleSignalHelper]::SendCtrlCToChildren() } catch {}
                $null = $rec.Process.WaitForExit(3500)
            }
            break
        }
        Start-Sleep -Milliseconds 50
    }

    if ($rec.Process.HasExited) {
        Write-Host ""
    } else {
        Write-Host "[WARN] scrcpy did not exit cleanly; forcing termination..." -ForegroundColor Yellow
        try { $rec.Process.Kill() } catch {}
        $null = $rec.Process.WaitForExit(2000)
    }

    Start-Sleep -Milliseconds 300

    if (-not (Test-Mp4Header $outPath)) {
        $errOut = ($rec.StderrTask.GetAwaiter().GetResult() + " " + $rec.StdoutTask.GetAwaiter().GetResult()).Trim()
        throw "MP4 recording was not finalized properly. scrcpy output: $errOut"
    }

    $sizeMb = [Math]::Round((Get-Item -LiteralPath $outPath).Length / 1MB, 2)
    Write-Host "[OK] Saved directly to PC: $outName ($sizeMb MB)" -ForegroundColor Green
    Start-Sleep -Milliseconds 1300
} finally {
    try { [Console]::TreatControlCAsInput = $prevTreatCtrlC } catch {}
    try {
        if ($rec -and $rec.Process -and -not $rec.Process.HasExited) {
            $null = $rec.Process.CloseMainWindow()
            if (-not $rec.Process.WaitForExit(2000)) { $rec.Process.Kill() }
        }
    } catch {}
}
