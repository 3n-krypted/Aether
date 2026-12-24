@echo off
setlocal
title Aether OTA Release Publisher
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
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$startDir = (Get-Location).Path
$repoUrl = 'https://github.com/3n-krypted/Aether'
$forbiddenPattern = '(\.keystore$|\.jks$|keystore\.properties$|(^|/)\.env($|\.)|^\.patch_backups/|^output/|^scrcpy/|\.apk$|\.aab$|\.zip$|desktop\.ini$)'

function Invoke-Git {
    param(
        [Parameter(ValueFromRemainingArguments = $true)]
        [string[]]$GitArgs
    )
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $raw = & git @GitArgs 2>&1
    $code = $LASTEXITCODE
    $ErrorActionPreference = $prev
    $lines = @()
    if ($null -ne $raw) {
        $lines = @($raw | ForEach-Object { $_.ToString() })
    }
    return [pscustomobject]@{
        ExitCode = $code
        Lines    = $lines
        Output   = ($lines -join [Environment]::NewLine).Trim()
    }
}

function Resolve-RepoRoot([string]$dir) {
    $candidates = @($dir)
    $parent = Split-Path -Path $dir -Parent
    if ($parent) { $candidates += $parent }
    foreach ($c in $candidates) {
        if (
            (Test-Path -LiteralPath (Join-Path $c 'settings.gradle.kts')) -and
            (Test-Path -LiteralPath (Join-Path $c 'app\build.gradle.kts')) -and
            (Test-Path -LiteralPath (Join-Path $c '.git'))
        ) {
            return $c
        }
    }
    throw "Could not locate Aether repo root. Place PUBLISH_OTA_UPDATE.bat inside Aether\Tools\ or the Aether root folder."
}

function Find-ForbiddenFiles([string[]]$paths) {
    $hits = @()
    foreach ($p in $paths) {
        if ([string]::IsNullOrWhiteSpace($p)) { continue }
        $normalized = $p.Trim().Trim('"').Replace('\', '/')
        if ($normalized -match $forbiddenPattern) {
            $hits += $normalized
        }
    }
    return @($hits | Sort-Object -Unique)
}

function Get-SuggestedPatchVersion([string]$current) {
    $core = ($current.Trim().TrimStart('v', 'V') -split '-')[0]
    $parts = $core.Split('.')
    if ($parts.Length -eq 3 -and ($parts[0] -match '^\d+$') -and ($parts[1] -match '^\d+$') -and ($parts[2] -match '^\d+$')) {
        $nextPatch = [int]$parts[2] + 1
        return "$($parts[0]).$($parts[1]).$nextPatch"
    }
    return $current.Trim()
}

function Get-StatusPaths([string[]]$porcelainLines) {
    $paths = @()
    foreach ($line in $porcelainLines) {
        if ([string]::IsNullOrWhiteSpace($line) -or $line.Length -lt 4) { continue }
        $entry = $line.Substring(3).Trim()
        if ($entry -match ' -> ') {
            $parts = $entry -split ' -> '
            $paths += $parts[-1].Trim().Trim('"')
        } else {
            $paths += $entry.Trim('"')
        }
    }
    return $paths
}

$repoRoot = Resolve-RepoRoot $startDir
Set-Location -LiteralPath $repoRoot

Write-Host '============================================================' -ForegroundColor White
Write-Host '              AETHER OTA RELEASE PUBLISHER                  ' -ForegroundColor White
Write-Host '============================================================' -ForegroundColor White
Write-Host "Repo Root : $repoRoot"
Write-Host "Target    : $repoUrl (main)"
Write-Host ''

# 1. Verify current branch is main
$branchRes = Invoke-Git rev-parse --abbrev-ref HEAD
if ($branchRes.ExitCode -ne 0) {
    throw "Failed to read current git branch: $($branchRes.Output)"
}
$currentBranch = $branchRes.Output.Trim()
if ($currentBranch -ne 'main') {
    throw "Current branch is '$currentBranch'. Switch to 'main' before publishing an OTA release."
}

# 2. Safety audit before staging
$statusRes = Invoke-Git status --porcelain
if ($statusRes.ExitCode -ne 0) {
    throw "git status failed: $($statusRes.Output)"
}
$cachedRes = Invoke-Git diff --cached --name-only
if ($cachedRes.ExitCode -ne 0) {
    throw "git diff --cached failed: $($cachedRes.Output)"
}

$statusPaths = Get-StatusPaths $statusRes.Lines
$allCandidatePaths = @($statusPaths + $cachedRes.Lines)
$forbiddenFound = Find-ForbiddenFiles $allCandidatePaths
if ($forbiddenFound.Count -gt 0) {
    Write-Host '[BLOCKED] Sensitive or ignored artifacts detected in working tree / index:' -ForegroundColor Red
    foreach ($f in $forbiddenFound) {
        Write-Host "  - $f" -ForegroundColor Red
    }
    throw 'Remove/unstage the files above before publishing to the public repo.'
}

$hasUncommitted = ($statusRes.Lines | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }).Count -gt 0
if (-not $hasUncommitted) {
    Write-Host '[INFO] Working tree is clean (no uncommitted changes).' -ForegroundColor Yellow
    $continueClean = Read-Host 'Continue to bump version or tag an already-committed release? [y/N]'
    if ($continueClean -notin @('y', 'Y', 'yes', 'YES')) {
        Write-Host 'Cancelled by user.'
        exit 0
    }
}

# 3. Read current versionCode and versionName from app/build.gradle.kts
$gradlePath = Join-Path $repoRoot 'app\build.gradle.kts'
$originalGradleContent = [System.IO.File]::ReadAllText($gradlePath, [System.Text.Encoding]::UTF8)

$vcMatch = [regex]::Match($originalGradleContent, '(?m)^(\s*versionCode\s*=\s*)(\d+)(\s*)$')
$vnMatch = [regex]::Match($originalGradleContent, '(?m)^(\s*versionName\s*=\s*")([^"]+)("\s*)$')
if (-not $vcMatch.Success -or -not $vnMatch.Success) {
    throw 'Could not parse versionCode / versionName in app/build.gradle.kts.'
}

$currentVersionCode = [int]$vcMatch.Groups[2].Value
$currentVersionName = $vnMatch.Groups[2].Value
$suggestedVersion = Get-SuggestedPatchVersion $currentVersionName

Write-Host ''
Write-Host "Current version : v$currentVersionName (versionCode $currentVersionCode)" -ForegroundColor Cyan

# Prompt for next versionName
$inputVersion = Read-Host "Next versionName [Enter = $suggestedVersion]"
if ([string]::IsNullOrWhiteSpace($inputVersion)) {
    $newVersionName = $suggestedVersion
} else {
    $newVersionName = $inputVersion.Trim().TrimStart('v', 'V')
}

if ($newVersionName -notmatch '^\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?$') {
    throw "Invalid semver format '$newVersionName'. Use X.Y.Z (example: 1.0.1 or 1.1.0-beta.1)."
}

$tagName = "v$newVersionName"

# Verify tag does not exist locally or on origin
$localTagRes = Invoke-Git tag -l $tagName
if ($localTagRes.ExitCode -ne 0) {
    throw "Failed to check local tags: $($localTagRes.Output)"
}
if (-not [string]::IsNullOrWhiteSpace($localTagRes.Output)) {
    throw "Tag '$tagName' already exists locally. Pick a higher versionName."
}

$remoteTagRes = Invoke-Git ls-remote --tags origin "refs/tags/$tagName"
if ($remoteTagRes.ExitCode -ne 0) {
    Write-Host "[WARN] Could not query origin tags ($($remoteTagRes.Output)). Continuing with local check only." -ForegroundColor Yellow
} elseif (-not [string]::IsNullOrWhiteSpace($remoteTagRes.Output)) {
    throw "Tag '$tagName' already exists on origin. Pick a higher versionName."
}

# Prompt for changelog summary
$summary = Read-Host 'One-line changelog / commit summary'
if ([string]::IsNullOrWhiteSpace($summary)) {
    $summary = "OTA release $tagName"
}
$summary = $summary.Trim()

$willBump = ($newVersionName -ne $currentVersionName)
$newVersionCode = if ($willBump) { $currentVersionCode + 1 } else { $currentVersionCode }
$gradleModified = $false
$committed = $false

try {
    if ($willBump) {
        $updatedGradle = [regex]::Replace(
            $originalGradleContent,
            '(?m)^(\s*versionCode\s*=\s*)(\d+)(\s*)$',
            ('${1}' + $newVersionCode + '${3}'),
            1
        )
        $updatedGradle = [regex]::Replace(
            $updatedGradle,
            '(?m)^(\s*versionName\s*=\s*")([^"]+)("\s*)$',
            ('${1}' + $newVersionName + '${3}'),
            1
        )
        [System.IO.File]::WriteAllText($gradlePath, $updatedGradle, $utf8NoBom)
        $gradleModified = $true
    }

    # Check local release APK pre-flight status
    $localBuildRoot = if ($env:LOCALAPPDATA) { $env:LOCALAPPDATA } else { [System.IO.Path]::GetTempPath() }
    $localReleaseApk = Join-Path $localBuildRoot 'AetherBuild\app\outputs\apk\release\app-release.apk'
    Write-Host ''
    if (Test-Path -LiteralPath $localReleaseApk) {
        $apkItem = Get-Item -LiteralPath $localReleaseApk
        $ageMins = [math]::Round(((Get-Date) - $apkItem.LastWriteTime).TotalMinutes)
        Write-Host ("[INFO] Local release APK found ({0:N2} MB, built {1} min ago)." -f ($apkItem.Length / 1MB), $ageMins) -ForegroundColor DarkGray
    } else {
        Write-Host '[INFO] No local signed release APK found yet in AetherBuild.' -ForegroundColor Yellow
    }

    $runLocalBuild = Read-Host 'Run local gradlew :app:assembleRelease pre-flight check first? [y/N]'
    if ($runLocalBuild -in @('y', 'Y', 'yes', 'YES')) {
        Write-Host 'Running .\gradlew.bat :app:assembleRelease --no-daemon ...' -ForegroundColor Cyan
        $prev = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        & (Join-Path $repoRoot 'gradlew.bat') ':app:assembleRelease' '--no-daemon'
        $gradleExit = $LASTEXITCODE
        $ErrorActionPreference = $prev
        if ($gradleExit -ne 0) {
            throw "Local assembleRelease failed (exit code $gradleExit). Release aborted."
        }
        Write-Host '[OK] Local assembleRelease succeeded.' -ForegroundColor Green
    }

    # Print final summary before committing
    $finalStatus = Invoke-Git status --short
    Write-Host ''
    Write-Host '------------------------------------------------------------' -ForegroundColor White
    Write-Host '  RELEASE SUMMARY' -ForegroundColor White
    Write-Host '------------------------------------------------------------' -ForegroundColor White
    Write-Host "  Branch      : $currentBranch"
    if ($willBump) {
        Write-Host "  Version     : v$currentVersionName ($currentVersionCode) -> v$newVersionName ($newVersionCode)" -ForegroundColor Green
    } else {
        Write-Host "  Version     : v$currentVersionName ($currentVersionCode) (unchanged)" -ForegroundColor Yellow
    }
    Write-Host "  Tag         : $tagName"
    Write-Host "  Changelog   : $summary"
    Write-Host '  Files       :'
    $nonEmptyStatus = @($finalStatus.Lines | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
    if ($nonEmptyStatus.Count -eq 0) {
        Write-Host '    (none - tagging HEAD commit directly)'
    } else {
        foreach ($line in $nonEmptyStatus) {
            Write-Host "    $line"
        }
    }
    Write-Host '------------------------------------------------------------' -ForegroundColor White
    $confirm = Read-Host "Commit, tag $tagName, and push to origin? [Y/N]"
    if ($confirm -notin @('y', 'Y', 'yes', 'YES')) {
        if ($gradleModified) {
            [System.IO.File]::WriteAllText($gradlePath, $originalGradleContent, $utf8NoBom)
            $gradleModified = $false
            Write-Host '[INFO] Restored app/build.gradle.kts to original version.' -ForegroundColor Yellow
        }
        Write-Host 'Cancelled by user.'
        exit 0
    }

    # Stage & re-audit staged files
    $hasChangesToCommit = $nonEmptyStatus.Count -gt 0
    if ($hasChangesToCommit) {
        $addRes = Invoke-Git add -A
        if ($addRes.ExitCode -ne 0) {
            throw "git add failed: $($addRes.Output)"
        }

        $stagedRes = Invoke-Git diff --cached --name-only
        if ($stagedRes.ExitCode -ne 0) {
            throw "git diff --cached failed: $($stagedRes.Output)"
        }
        $stagedForbidden = Find-ForbiddenFiles $stagedRes.Lines
        if ($stagedForbidden.Count -gt 0) {
            Invoke-Git reset | Out-Null
            Write-Host '[BLOCKED] Forbidden files were staged and have been reset:' -ForegroundColor Red
            foreach ($f in $stagedForbidden) {
                Write-Host "  - $f" -ForegroundColor Red
            }
            throw 'Aborted to protect the public repository.'
        }

        $commitMsg = "Release ${tagName}: $summary"
        $commitRes = Invoke-Git commit -m $commitMsg
        if ($commitRes.ExitCode -ne 0) {
            throw "git commit failed: $($commitRes.Output)"
        }
        $committed = $true
        Write-Host "[OK] Created commit: $commitMsg" -ForegroundColor Green
    }

    # Create annotated tag
    $tagMsg = "Release $tagName`n`n$summary"
    $tagRes = Invoke-Git tag -a $tagName -m $tagMsg
    if ($tagRes.ExitCode -ne 0) {
        throw "git tag failed: $($tagRes.Output)"
    }
    Write-Host "[OK] Created annotated tag: $tagName" -ForegroundColor Green

    # Push main and tag
    Write-Host 'Pushing origin main...' -ForegroundColor Cyan
    $pushMainRes = Invoke-Git push origin main
    if ($pushMainRes.ExitCode -ne 0) {
        throw "git push origin main failed: $($pushMainRes.Output)"
    }
    Write-Host '[OK] Pushed origin main.' -ForegroundColor Green

    Write-Host "Pushing origin $tagName..." -ForegroundColor Cyan
    $pushTagRes = Invoke-Git push origin $tagName
    if ($pushTagRes.ExitCode -ne 0) {
        throw "git push origin $tagName failed: $($pushTagRes.Output)"
    }
    Write-Host "[OK] Pushed origin $tagName." -ForegroundColor Green

    Write-Host ''
    Write-Host 'GitHub Actions will now build, sign, checksum, and publish the OTA APK.' -ForegroundColor Green
    Write-Host "  Actions  : $repoUrl/actions"
    Write-Host "  Releases : $repoUrl/releases"
} catch {
    if ($gradleModified -and -not $committed) {
        try {
            [System.IO.File]::WriteAllText($gradlePath, $originalGradleContent, $utf8NoBom)
        } catch {
            Write-Host "[WARN] Could not restore app/build.gradle.kts: $($_.Exception.Message)" -ForegroundColor Yellow
        }
    }
    throw
}
