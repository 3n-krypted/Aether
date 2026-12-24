@echo off
setlocal
cd /d "%~dp0"
set "SCRIPT_PATH=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$l = Get-Content -LiteralPath $env:SCRIPT_PATH; $i = [Array]::IndexOf($l, ':PS_PAYLOAD'); if ($i -lt 0) { Write-Error 'Payload marker not found.'; exit 1 }; Invoke-Expression (($l[($i+1)..($l.Length-1)]) -join [Environment]::NewLine)"
set "EXIT_CODE=%ERRORLEVEL%"
if %EXIT_CODE% NEQ 0 (
    echo.
    echo [ERROR] Quick-zip failed. Check the message above.
    pause
)
exit /b %EXIT_CODE%

:PS_PAYLOAD
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = (Get-Location).Path
$projectName = Split-Path -Path $root -Leaf

# 1. Verify we are inside the Android/Gradle project root
$hasGradleSettings = (Test-Path -LiteralPath (Join-Path $root 'settings.gradle.kts')) -or (Test-Path -LiteralPath (Join-Path $root 'settings.gradle'))
$hasAppDir = Test-Path -LiteralPath (Join-Path $root 'app')
if (-not ($hasGradleSettings -and $hasAppDir)) {
    throw "Wrong folder. Ilagay ang quickzip_for_debug.bat sa loob ng project root (hal. Aether folder na may 'app' at 'settings.gradle.kts') tapos i-run ulit."
}

# 2. Inclusion & exclusion rules
$rootFilesToInclude = @(
    'build.gradle.kts',
    'build.gradle',
    'settings.gradle.kts',
    'settings.gradle',
    'gradle.properties',
    'gradlew',
    'gradlew.bat',
    '.gitignore'
)

$alwaysIncludeDirs = @('app', 'core', 'feature', 'gradle', 'Tools')

$excludedDirNames = @(
    '.gradle',
    '.idea',
    '.kotlin',
    '.git',
    '.cxx',
    '.patch_backups',
    'build',
    'captures',
    'node_modules',
    '__pycache__'
)

$excludedFilePatterns = @(
    'local.properties',
    '*.keystore',
    '*.jks',
    '*.apk',
    '*.aab',
    '*.iml',
    '*.hprof',
    '*.log',
    '*_debug_*.zip',
    'quickzip_for_debug*.bat',
    'quickzip_for_debug*.zip',
    'fix_*.bat',
    'fix_*.zip'
)

function Test-ExcludedFile([string]$fileName) {
    foreach ($pattern in $excludedFilePatterns) {
        if ($fileName -like $pattern) { return $true }
    }
    return $false
}

function Get-ProjectFiles([string]$dirPath) {
    $items = Get-ChildItem -LiteralPath $dirPath -Force -ErrorAction SilentlyContinue
    foreach ($item in $items) {
        if ($item.PSIsContainer) {
            if ($excludedDirNames -contains $item.Name) {
                continue
            }
            Get-ProjectFiles -dirPath $item.FullName
        } else {
            if (-not (Test-ExcludedFile $item.Name)) {
                $item
            }
        }
    }
}

Write-Host "Zipping $projectName..." -ForegroundColor Cyan

# 3. Collect target root files and folders
$filesToZip = New-Object System.Collections.Generic.List[System.IO.FileInfo]

foreach ($rf in $rootFilesToInclude) {
    $full = Join-Path $root $rf
    if (Test-Path -LiteralPath $full -PathType Leaf) {
        $filesToZip.Add((Get-Item -LiteralPath $full -Force))
    }
}

# Include known folders + any additional Gradle module subfolders
$rootDirs = Get-ChildItem -LiteralPath $root -Directory -Force
foreach ($dir in $rootDirs) {
    if ($excludedDirNames -contains $dir.Name) { continue }
    $isModule = (Test-Path -LiteralPath (Join-Path $dir.FullName 'build.gradle.kts')) -or (Test-Path -LiteralPath (Join-Path $dir.FullName 'build.gradle'))
    if (($alwaysIncludeDirs -contains $dir.Name) -or $isModule) {
        foreach ($f in (Get-ProjectFiles -dirPath $dir.FullName)) {
            $filesToZip.Add($f)
        }
    }
}

if ($filesToZip.Count -eq 0) {
    throw "Walang nakitang source files na i-z-zip."
}

# 4. Create timestamped zip directly (no Explorer popup, auto-exit on success)
$timestamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$zipName = "${projectName}_debug_${timestamp}.zip"
$zipPath = Join-Path $root $zipName

if (Test-Path -LiteralPath $zipPath) {
    Remove-Item -LiteralPath $zipPath -Force
}

$rootPrefix = $root.TrimEnd('\') + '\'
$addedCount = 0

$zipArchive = [System.IO.Compression.ZipFile]::Open($zipPath, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in $filesToZip) {
        $relPath = $file.FullName.Substring($rootPrefix.Length).Replace('\', '/')
        try {
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $zipArchive,
                $file.FullName,
                $relPath,
                [System.IO.Compression.CompressionLevel]::Optimal
            ) | Out-Null
            $addedCount++
        } catch {
            Write-Host "[SKIP] Locked/unreadable: $relPath" -ForegroundColor Yellow
        }
    }
} finally {
    $zipArchive.Dispose()
}

Write-Host "[OK] Created $zipName ($addedCount files)" -ForegroundColor Green
