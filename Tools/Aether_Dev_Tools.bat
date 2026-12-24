@echo off
setlocal DisableDelayedExpansion
title Aether Developer Tools

:: Auto-locate Aether project root (works in Aether\ or Aether\tools\)
if exist "%~dp0settings.gradle.kts" (
  cd /d "%~dp0"
) else if exist "%~dp0..\settings.gradle.kts" (
  cd /d "%~dp0.."
) else (
  echo [ERROR] Could not find settings.gradle.kts.
  echo Put Aether-Dev-Tools.bat inside the Aether root folder or Aether\tools\.
  pause
  exit /b 1
)

call :RESOLVE_ENV

:MENU
cls
echo ============================================================
echo                    AETHER DEVELOPER TOOLS
echo ============================================================
echo   Project Root : %CD%
echo   Package ID   : dev.aether.app
echo ------------------------------------------------------------
echo   1.  UI Preview in Browser          (Apple HIG HTML Prototype)
echo   1R. Remote UI Preview              (Cloudflare Tunnel)
echo   1M. Live Phone Mirror              (scrcpy - Real Kotlin App)
echo   2.  Quick Build + ADB Install      (Build -^> Install -^> Launch)
echo   3.  Build Debug APK                (output\Aether-debug.apk + Tunnel)
echo   3R. Build Release APK              (R8 Minified Release APK)
echo   4.  ADB Install ^& Filtered Logcat  (Install existing APK + Logs)
echo   5.  Shizuku ^& Device Test Tools    (Start Shizuku, Push Files, MIUI)
echo   6.  Gradle Compile Check           (All Modules compileDebugKotlin)
echo   D.  Dev Environment Doctor         (JDK, SDK, ADB, Gradle, Shizuku)
echo   C.  Clean Build Cache              (output + build + gradlew clean)
echo   S.  Git Save Point / Rollback      (Local Git Snapshot ^& Restore)
echo   H.  Quick Guide / Cheat Sheet      (Build, Shizuku, Widgets, MTZ)
echo   X.  Shutdown PC (30s Timer)
echo   0.  Exit
echo ============================================================
set "CHOICE="
set /p "CHOICE=Select an option [0-6, 1R, 1M, 3R, D, C, S, H, X]: "

if "%CHOICE%"=="1" goto OPT_BROWSER_PREVIEW
if /i "%CHOICE%"=="1R" goto OPT_REMOTE_PREVIEW
if /i "%CHOICE%"=="1M" goto OPT_SCRCPY
if "%CHOICE%"=="2" goto OPT_QUICK_BUILD_INSTALL
if "%CHOICE%"=="3" goto OPT_APK_DEBUG
if /i "%CHOICE%"=="3R" goto OPT_APK_RELEASE
if "%CHOICE%"=="4" goto OPT_ADB_INSTALL
if "%CHOICE%"=="5" goto OPT_SHIZUKU_TOOLS
if "%CHOICE%"=="6" goto OPT_COMPILE_CHECK
if /i "%CHOICE%"=="D" goto OPT_DEV_DOCTOR
if /i "%CHOICE%"=="C" goto OPT_CLEAN_CACHE
if /i "%CHOICE%"=="S" goto OPT_GIT_SAVEPOINT
if /i "%CHOICE%"=="H" goto OPT_HELP
if /i "%CHOICE%"=="X" goto OPT_SHUTDOWN
if "%CHOICE%"=="0" goto END

echo.
echo Invalid option.
pause
goto MENU

:: ============================================================
:: ENVIRONMENT RESOLUTION (JDK + Android SDK + local.properties)
:: ============================================================
:RESOLVE_ENV
if not defined JAVA_HOME (
  if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" (
    set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
  ) else if exist "C:\Users\mrkyd\.jdks\jbr-21.0.11\bin\java.exe" (
    set "JAVA_HOME=C:\Users\mrkyd\.jdks\jbr-21.0.11"
  ) else (
    for /d %%J in ("%USERPROFILE%\.jdks\*") do (
      if not defined JAVA_HOME if exist "%%~fJ\bin\java.exe" set "JAVA_HOME=%%~fJ"
    )
  )
)

if not defined ANDROID_HOME (
  if defined ANDROID_SDK_ROOT (
    set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
  ) else if exist "%LOCALAPPDATA%\Android\Sdk" (
    set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
  )
)

if defined ANDROID_HOME (
  if not exist "%CD%\local.properties" (
    powershell -NoProfile -Command "$p = $env:ANDROID_HOME -replace '\\','\\' -replace ':','\:'; Set-Content -Encoding ASCII -Path 'local.properties' -Value ('sdk.dir=' + $p)"
  )
  if exist "%ANDROID_HOME%\platform-tools\adb.exe" (
    set "PATH=%ANDROID_HOME%\platform-tools;%PATH%"
  )
)
exit /b 0

:: ============================================================
:: SMART GRADLE RUNNER (Auto-bootstraps Gradle 8.11.1 if needed)
:: ============================================================
:RUN_GRADLE
call :RESOLVE_ENV
if exist "%CD%\gradlew.bat" (
  call "%CD%\gradlew.bat" %*
  exit /b %ERRORLEVEL%
)
where gradle >nul 2>&1
if not errorlevel 1 (
  call gradle %*
  exit /b %ERRORLEVEL%
)
if exist "%CD%\tools\gradle-8.11.1\bin\gradle.bat" (
  call "%CD%\tools\gradle-8.11.1\bin\gradle.bat" %*
  exit /b %ERRORLEVEL%
)

echo.
echo [INFO] gradlew.bat not found yet (Android Studio has not synced this folder^).
set "DL_GRADLE="
set /p "DL_GRADLE=Auto-download Gradle 8.11.1 and generate gradlew.bat now? [Y/n]: "
if /i "%DL_GRADLE%"=="n" exit /b 1

echo Downloading Gradle 8.11.1...
if not exist "%CD%\tools" mkdir "%CD%\tools"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference='Stop';" ^
  "$zip = Join-Path $PWD 'tools\gradle-8.11.1-bin.zip';" ^
  "Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-8.11.1-bin.zip' -OutFile $zip;" ^
  "Expand-Archive -Path $zip -DestinationPath (Join-Path $PWD 'tools') -Force;" ^
  "Remove-Item $zip -Force;"
if errorlevel 1 (
  echo [ERROR] Failed to download Gradle 8.11.1.
  exit /b 1
)
echo Generating Gradle wrapper...
call "%CD%\tools\gradle-8.11.1\bin\gradle.bat" wrapper --gradle-version 8.11.1
if exist "%CD%\gradlew.bat" (
  call "%CD%\gradlew.bat" %*
  exit /b %ERRORLEVEL%
)
call "%CD%\tools\gradle-8.11.1\bin\gradle.bat" %*
exit /b %ERRORLEVEL%

:: ============================================================
:: 1. UI Preview in Browser (Apple HIG HTML Prototype)
:: ============================================================
:OPT_BROWSER_PREVIEW
echo.
echo === 1. UI Preview in Browser ===
call :FIND_PREVIEW_HTML
if not defined PREVIEW_DIR (
  echo [ERROR] aether-preview.html not found!
  echo Save the interactive HTML prototype to:
  echo   %CD%\preview\aether-preview.html
  echo.
  pause
  goto MENU
)

where python >nul 2>&1
if errorlevel 1 (
  echo Python not in PATH; opening HTML directly in browser...
  start "" "%PREVIEW_FILE%"
  pause
  goto MENU
)

echo Serving %PREVIEW_FILE% on http://localhost:5175/aether-preview.html
echo Press Ctrl+C to stop server and return to menu.
echo.
start "" "http://localhost:5175/aether-preview.html"
python -m http.server 5175 --bind 0.0.0.0 --directory "%PREVIEW_DIR%"
echo.
pause
goto MENU

:: ============================================================
:: 1R. Remote UI Preview (Cloudflare Tunnel)
:: ============================================================
:OPT_REMOTE_PREVIEW
echo.
echo === 1R. Remote UI Preview (Cloudflare Tunnel) ===
where cloudflared >nul 2>&1
if errorlevel 1 (
  echo [ERROR] cloudflared not found. Install via:
  echo   winget install Cloudflare.cloudflared
  pause
  goto MENU
)
call :FIND_PREVIEW_HTML
if not defined PREVIEW_DIR (
  echo [ERROR] Put aether-preview.html inside %CD%\preview\ first.
  pause
  goto MENU
)

netstat -ano | findstr /R /C:":5175 .*LISTENING" >nul 2>&1
if errorlevel 1 (
  echo Starting local preview server on port 5175...
  start "Aether Preview Server" cmd /k "python -m http.server 5175 --bind 0.0.0.0 --directory \"%PREVIEW_DIR%\""
) else (
  echo Reusing existing server on port 5175...
)

echo.
echo Starting Cloudflare Tunnel... Append /aether-preview.html to the URL.
echo Press Ctrl+C to stop.
echo.
cloudflared tunnel --url http://localhost:5175
echo.
pause
goto MENU

:FIND_PREVIEW_HTML
set "PREVIEW_DIR="
set "PREVIEW_FILE="
if exist "%CD%\preview\aether-preview.html" (
  set "PREVIEW_DIR=%CD%\preview"
  set "PREVIEW_FILE=%CD%\preview\aether-preview.html"
) else if exist "%CD%\aether-preview.html" (
  set "PREVIEW_DIR=%CD%"
  set "PREVIEW_FILE=%CD%\aether-preview.html"
) else if exist "%CD%\..\aether-preview.html" (
  set "PREVIEW_DIR=%CD%\.."
  set "PREVIEW_FILE=%CD%\..\aether-preview.html"
)
exit /b 0

:: ============================================================
:: 1M. Live Phone Mirror (scrcpy - Real Native Kotlin App)
:: ============================================================
:OPT_SCRCPY
echo.
echo === 1M. Live Phone Mirror (scrcpy) ===
where scrcpy >nul 2>&1
if errorlevel 1 (
  echo [ERROR] scrcpy is not installed or not in PATH.
  echo Install it in 1 command:
  echo   winget install Genymobile.scrcpy
  echo.
  pause
  goto MENU
)
echo Launching live Android mirror (close window to return)...
start "" scrcpy --window-title "Aether Live Preview" --stay-awake
echo [OK] scrcpy launched.
echo.
pause
goto MENU

:: ============================================================
:: 2. Quick Build + ADB Install + Auto-Launch
:: ============================================================
:OPT_QUICK_BUILD_INSTALL
echo.
echo === 2. Quick Build + ADB Install + Launch ===
echo.
where adb >nul 2>&1
if errorlevel 1 (
  echo [ERROR] adb not found in PATH or ANDROID_HOME\platform-tools.
  pause
  goto MENU
)

echo [1/3] Building Debug APK...
call :RUN_GRADLE :app:assembleDebug
if errorlevel 1 (
  echo.
  echo [ERROR] Gradle build failed. Check output above.
  pause
  goto MENU
)

if not exist "%CD%\output" mkdir "%CD%\output"
if exist "%LOCALAPPDATA%\AetherBuild\app\outputs\apk\debug\app-debug.apk" (
  copy /y "%LOCALAPPDATA%\AetherBuild\app\outputs\apk\debug\app-debug.apk" "%CD%\output\Aether-debug.apk" >nul
) else (
  copy /y "%CD%\app\build\outputs\apk\debug\app-debug.apk" "%CD%\output\Aether-debug.apk" >nul
)

echo.
echo [2/3] Installing output\Aether-debug.apk via ADB...
adb devices
adb install -r "%CD%\output\Aether-debug.apk"
if errorlevel 1 (
  echo [ERROR] ADB install failed. Check USB Debugging / device connection.
  pause
  goto MENU
)

echo.
echo [3/3] Launching Aether on device...
adb shell am start -n dev.aether.app/.MainActivity >nul
echo [OK] Aether installed and launched!
echo.
set "RUN_LOGS="
set /p "RUN_LOGS=Open filtered logcat now? [y/N]: "
if /i "%RUN_LOGS%"=="y" call :STREAM_LOGCAT
echo.
pause
goto MENU

:: ============================================================
:: 3. Build Debug APK (+ Optional Cloudflare Tunnel Download)
:: ============================================================
:OPT_APK_DEBUG
echo.
echo === 3. Build Debug APK ===
echo.
call :RUN_GRADLE :app:assembleDebug
set "APK_ERR=%ERRORLEVEL%"
set "APK_BUILT_OK="
echo.
if not "%APK_ERR%"=="0" (
  echo [ERROR] APK build failed ^(exit code %APK_ERR%^).
  pause
  goto MENU
)

if not exist "%CD%\output" mkdir "%CD%\output"
if exist "%LOCALAPPDATA%\AetherBuild\app\outputs\apk\debug\app-debug.apk" (
  copy /y "%LOCALAPPDATA%\AetherBuild\app\outputs\apk\debug\app-debug.apk" "%CD%\output\Aether-debug.apk" >nul
  echo [OK] Debug APK ready: %CD%\output\Aether-debug.apk
  set "APK_BUILT_OK=1"
) else if exist "%CD%\app\build\outputs\apk\debug\app-debug.apk" (
  copy /y "%CD%\app\build\outputs\apk\debug\app-debug.apk" "%CD%\output\Aether-debug.apk" >nul
  echo [OK] Debug APK ready: %CD%\output\Aether-debug.apk
  set "APK_BUILT_OK=1"
) else (
  echo [WARNING] Build finished, but app-debug.apk was not found.
)

if "%APK_BUILT_OK%"=="1" (
  echo.
  set "SHARE_APK="
  set /p "SHARE_APK=Start Cloudflare Tunnel download link for this APK? [y/N]: "
)
if /i "%SHARE_APK%"=="y" call :SERVE_APK_TUNNEL "%CD%\output\Aether-debug.apk" "Aether-debug.apk"
set "APK_BUILT_OK="
set "SHARE_APK="
echo.
pause
goto MENU

:: ============================================================
:: 3R. Build Release APK (R8 Minified)
:: ============================================================
:OPT_APK_RELEASE
echo.
echo === 3R. Build Release APK (R8 Minified) ===
echo.
call :RUN_GRADLE :app:assembleRelease
if errorlevel 1 (
  echo.
  echo [ERROR] Release APK build failed.
  pause
  goto MENU
)
if not exist "%CD%\output" mkdir "%CD%\output"
set "REL_PICK="
for /f "usebackq delims=" %%L in (`powershell -NoProfile -Command "$dirs=@(); if($env:LOCALAPPDATA){$dirs+=(Join-Path $env:LOCALAPPDATA 'AetherBuild\app\outputs\apk\release')}; $dirs+=(Join-Path (Get-Location).Path 'app\build\outputs\apk\release'); foreach($d in $dirs){ if(-not(Test-Path -LiteralPath $d)){continue}; $s=Join-Path $d 'app-release.apk'; $u=Join-Path $d 'app-release-unsigned.apk'; $hs=Test-Path -LiteralPath $s; $hu=Test-Path -LiteralPath $u; if($hs -and (-not $hu -or (Get-Item -LiteralPath $s).LastWriteTimeUtc -ge (Get-Item -LiteralPath $u).LastWriteTimeUtc)){ 'SIGNED|' + $s; break }; if($hu){ 'UNSIGNED|' + $u; break } }"`) do set "REL_PICK=%%L"
if defined REL_PICK (
  for /f "tokens=1,* delims=|" %%A in ("%REL_PICK%") do (
    if "%%A"=="SIGNED" (
      copy /y "%%B" "%CD%\output\Aether-release.apk" >nul
      if exist "%CD%\output\Aether-release-unsigned.apk" del /f /q "%CD%\output\Aether-release-unsigned.apk" >nul
      echo [OK] Signed Release APK ready: %CD%\output\Aether-release.apk
    ) else (
      copy /y "%%B" "%CD%\output\Aether-release-unsigned.apk" >nul
      if exist "%CD%\output\Aether-release.apk" del /f /q "%CD%\output\Aether-release.apk" >nul
      echo [OK] Release APK ready: %CD%\output\Aether-release-unsigned.apk
      echo [INFO] Note: Sign with a keystore before installing release builds on Android.
    )
  )
) else (
  echo [WARNING] Build finished, but no release APK was found.
)
set "REL_PICK="
echo.
pause
goto MENU

:: Helper: Serve APK over HTTP + Cloudflare Tunnel using Python
:SERVE_APK_TUNNEL
set "SRV_APK_PATH=%~1"
set "SRV_APK_NAME=%~2"
where cloudflared >nul 2>&1
if errorlevel 1 (
  echo [ERROR] cloudflared not found. Install via: winget install Cloudflare.cloudflared
  exit /b 1
)
where python >nul 2>&1
if errorlevel 1 (
  echo [ERROR] python not found in PATH.
  exit /b 1
)

set "SRV_SCRIPT=%TEMP%\aether_apk_server.py"
> "%SRV_SCRIPT%" echo import http.server, os, sys
>> "%SRV_SCRIPT%" echo apk_path, apk_name = sys.argv[1], sys.argv[2]
>> "%SRV_SCRIPT%" echo class H(http.server.BaseHTTPRequestHandler):
>> "%SRV_SCRIPT%" echo     def do_GET(self):
>> "%SRV_SCRIPT%" echo         if self.path in ("/", "/" + apk_name):
>> "%SRV_SCRIPT%" echo             sz = os.path.getsize(apk_path)
>> "%SRV_SCRIPT%" echo             self.send_response(200)
>> "%SRV_SCRIPT%" echo             self.send_header("Content-Type", "application/vnd.android.package-archive")
>> "%SRV_SCRIPT%" echo             self.send_header("Content-Length", str(sz))
>> "%SRV_SCRIPT%" echo             self.send_header("Content-Disposition", f"attachment; filename={apk_name}")
>> "%SRV_SCRIPT%" echo             self.end_headers()
>> "%SRV_SCRIPT%" echo             with open(apk_path, "rb") as f: self.wfile.write(f.read())
>> "%SRV_SCRIPT%" echo         else: self.send_error(404)
>> "%SRV_SCRIPT%" echo print("Serving", apk_name, "on port 8765...")
>> "%SRV_SCRIPT%" echo http.server.ThreadingHTTPServer(("0.0.0.0", 8765), H).serve_forever()

echo Starting local APK server on port 8765...
start "Aether APK Server" cmd /k "python \"%SRV_SCRIPT%\" \"%SRV_APK_PATH%\" \"%SRV_APK_NAME%\""
echo Starting Cloudflare Tunnel... Open the generated https://...trycloudflare.com URL on your phone!
echo Press Ctrl+C to stop tunnel.
echo.
cloudflared tunnel --url http://localhost:8765
exit /b 0

:: ============================================================
:: 4. Direct ADB Install & Filtered Logcat
:: ============================================================
:OPT_ADB_INSTALL
echo.
echo === 4. ADB Install ^& Filtered Logcat ===
where adb >nul 2>&1
if errorlevel 1 (
  echo [ERROR] adb is not installed or not in PATH.
  pause
  goto MENU
)
if not exist "%CD%\output\Aether-debug.apk" (
  echo [ERROR] output\Aether-debug.apk not found. Run Option 2 or 3 first.
  pause
  goto MENU
)
echo Connected ADB devices:
adb devices
echo.
echo Installing output\Aether-debug.apk...
adb install -r "%CD%\output\Aether-debug.apk"
if errorlevel 1 (
  echo [ERROR] adb install failed.
  pause
  goto MENU
)
adb shell am start -n dev.aether.app/.MainActivity >nul
echo [OK] Installed and launched Aether.
echo.
set "RUN_LOGCAT="
set /p "RUN_LOGCAT=Start filtered logcat now? [Y/n]: "
if /i not "%RUN_LOGCAT%"=="n" call :STREAM_LOGCAT
echo.
pause
goto MENU

:STREAM_LOGCAT
set "APP_PID="
for /f "delims=" %%P in ('adb shell pidof -s dev.aether.app 2^>nul') do set "APP_PID=%%P"
echo Press Ctrl+C to stop logcat and return to menu.
if defined APP_PID (
  echo Filtering logcat by PID %APP_PID%...
  adb logcat -v time --pid=%APP_PID%
) else (
  echo App PID not found; filtering crash ^& Aether/Shizuku/Media3 tags...
  adb logcat -v time AndroidRuntime:E Shizuku:V ExoPlayerImpl:W Aether:V *:S
)
exit /b 0

:: ============================================================
:: 5. Shizuku & Device Test Tools (Aether-Specific)
:: ============================================================
:OPT_SHIZUKU_TOOLS
cls
echo ============================================================
echo              5. SHIZUKU ^& DEVICE TEST TOOLS
echo ============================================================
echo   1. Start Shizuku Server via ADB      (No Wireless Debug needed)
echo   2. Run Aether Self-Setup via ADB     (Battery Whitelist + AppOps)
echo   3. Push Test File to Phone           (.mp4 / .zip / .mtz)
echo   4. Open Live Wallpaper Picker        (AetherWallpaperService)
echo   5. Trigger Widget Refresh Broadcast  (Force RemoteViews update)
echo   6. Inspect HyperOS/MIUI Theme Path   (/sdcard/MIUI/theme/.data)
echo   0. Back to Main Menu
echo ============================================================
set "ST_CHOICE="
set /p "ST_CHOICE=Select an option [0-6]: "

if "%ST_CHOICE%"=="1" goto ST_START_SHIZUKU
if "%ST_CHOICE%"=="2" goto ST_SELF_SETUP
if "%ST_CHOICE%"=="3" goto ST_PUSH_FILE
if "%ST_CHOICE%"=="4" goto ST_LIVE_WALLPAPER
if "%ST_CHOICE%"=="5" goto ST_REFRESH_WIDGETS
if "%ST_CHOICE%"=="6" goto ST_INSPECT_MIUI
if "%ST_CHOICE%"=="0" goto MENU
goto OPT_SHIZUKU_TOOLS

:ST_START_SHIZUKU
echo.
echo Starting Shizuku via ADB...
adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh
echo.
pause
goto OPT_SHIZUKU_TOOLS

:ST_SELF_SETUP
echo.
echo Running Aether self-setup via ADB...
adb shell dumpsys deviceidle whitelist +dev.aether.app
adb shell cmd appops set dev.aether.app RUN_ANY_IN_BACKGROUND allow
adb shell cmd appops set dev.aether.app MANAGE_EXTERNAL_STORAGE allow
echo [OK] Self-setup commands sent.
echo.
pause
goto OPT_SHIZUKU_TOOLS

:ST_PUSH_FILE
echo.
echo Drag and drop a .mp4, .webm, .jpg, .png, .zip, or .mtz file, then press Enter:
set "PUSH_SRC="
set /p "PUSH_SRC=File path: "
if not defined PUSH_SRC goto OPT_SHIZUKU_TOOLS
set "PUSH_SRC=%PUSH_SRC:"=%"
if not exist "%PUSH_SRC%" (
  echo [ERROR] File not found: "%PUSH_SRC%"
  pause
  goto OPT_SHIZUKU_TOOLS
)
adb shell mkdir -p /sdcard/Download/AetherTest
adb push "%PUSH_SRC%" /sdcard/Download/AetherTest/
echo [OK] Pushed to /sdcard/Download/AetherTest/
echo.
pause
goto OPT_SHIZUKU_TOOLS

:ST_LIVE_WALLPAPER
echo.
echo Launching system live wallpaper picker for Aether...
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT dev.aether.app/dev.aether.feature.wallpapers.service.AetherWallpaperService
echo.
pause
goto OPT_SHIZUKU_TOOLS

:ST_REFRESH_WIDGETS
echo.
echo Sending widget refresh broadcast...
adb shell am broadcast -n dev.aether.app/dev.aether.feature.widgets.provider.WidgetActionReceiver -a dev.aether.widget.ACTION_REFRESH
echo.
pause
goto OPT_SHIZUKU_TOOLS

:ST_INSPECT_MIUI
echo.
echo Listing /sdcard/MIUI/theme/.data/ ...
adb shell ls -la /sdcard/MIUI/theme/.data/
echo.
pause
goto OPT_SHIZUKU_TOOLS

:: ============================================================
:: 6. Gradle Compile Check (Fast Kotlin Verification)
:: ============================================================
:OPT_COMPILE_CHECK
echo.
echo === 6. Gradle Compile Check (All Modules) ===
echo.
call :RUN_GRADLE compileDebugKotlin
echo.
pause
goto MENU

:: ============================================================
:: D. Dev Environment Doctor
:: ============================================================
:OPT_DEV_DOCTOR
echo.
echo === D. Dev Environment Doctor ===
echo.
echo [JAVA_HOME]     %JAVA_HOME%
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" (
  "%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /i "version"
) else (
  echo   [MISSING] JDK 17/21 not detected!
)
echo.
echo [ANDROID_HOME]  %ANDROID_HOME%
if exist "%CD%\local.properties" (
  echo   [OK] local.properties exists
) else (
  echo   [WARN] local.properties missing ^(will auto-create if ANDROID_HOME is set^)
)
echo.
if exist "%CD%\gradlew.bat" (
  echo [Gradle]        [OK] gradlew.bat present
) else (
  echo [Gradle]        [INFO] gradlew.bat not yet generated ^(Option 2/3 will auto-bootstrap^)
)
echo.
where adb >nul 2>&1 && (echo [ADB]           [OK] & adb devices) || (echo [ADB]           [MISSING])
where python >nul 2>&1 && (echo [Python]        [OK]) || (echo [Python]        [MISSING])
where cloudflared >nul 2>&1 && (echo [cloudflared]   [OK]) || (echo [cloudflared]   [OPTIONAL - winget install Cloudflare.cloudflared])
where scrcpy >nul 2>&1 && (echo [scrcpy]        [OK]) || (echo [scrcpy]        [OPTIONAL - winget install Genymobile.scrcpy])
where git >nul 2>&1 && (echo [Git]           [OK]) || (echo [Git]           [MISSING])
echo.
pause
goto MENU

:: ============================================================
:: C. Clean Build Cache
:: ============================================================
:OPT_CLEAN_CACHE
echo.
echo === C. Clean Build Cache ===
echo This will delete output\ and run Gradle clean across all modules.
set "C_CONFIRM="
set /p "C_CONFIRM=Proceed? (Y/N): "
if /i not "%C_CONFIRM%"=="Y" (
  echo Cancelled.
  pause
  goto MENU
)
if exist "%CD%\output" rmdir /s /q "%CD%\output"
if exist "%LOCALAPPDATA%\AetherBuild" rmdir /s /q "%LOCALAPPDATA%\AetherBuild"
call :RUN_GRADLE clean
echo.
echo [OK] Build caches cleaned.
echo.
pause
goto MENU

:: ============================================================
:: S. Git Save Point / Rollback (Local)
:: ============================================================
:OPT_GIT_SAVEPOINT
where git >nul 2>&1
if errorlevel 1 (
  echo [ERROR] Git is not installed or not in PATH.
  pause
  goto MENU
)

if not exist ".git" (
  echo [INFO] Initializing local Git repository...
  git init
  if errorlevel 1 (
    echo [ERROR] Failed to initialize Git.
    pause
    goto MENU
  )
)

git config user.name >nul 2>&1
if errorlevel 1 git config user.name "Aether Developer"
git config user.email >nul 2>&1
if errorlevel 1 git config user.email "dev@aether.local"

:GIT_SP_MENU
cls
echo ============================================================
echo             GIT SAVE POINT / ROLLBACK (LOCAL)
echo ============================================================
echo   Repo: %CD%
echo ------------------------------------------------------------
echo   1. Create Save Point                (Timestamped Local Commit)
echo   2. View Last 5 Save Points ^& Rollback
echo   3. View Working Tree Status         (git status -s)
echo   0. Back to Main Menu
echo ============================================================
set "SP_CHOICE="
set /p "SP_CHOICE=Select an option [0-3]: "

if "%SP_CHOICE%"=="1" goto GIT_SP_CREATE
if "%SP_CHOICE%"=="2" goto GIT_SP_ROLLBACK
if "%SP_CHOICE%"=="3" goto GIT_SP_STATUS
if "%SP_CHOICE%"=="0" goto MENU
goto GIT_SP_MENU

:GIT_SP_CREATE
echo.
set "SP_HAS_CHANGES="
for /f "delims=" %%S in ('git status --porcelain') do set "SP_HAS_CHANGES=1"
if not defined SP_HAS_CHANGES (
  echo Working tree is clean. No changes to commit.
  pause
  goto GIT_SP_MENU
)
git status -s
echo.
set "SP_LABEL="
set /p "SP_LABEL=Optional label (press Enter for timestamp only): "
for /f "delims=" %%T in ('powershell -NoProfile -Command "Get-Date -Format 'yyyy-MM-dd HH:mm'"') do set "SP_TS=%%T"
if defined SP_LABEL (
  set "SP_MSG=Save Point %SP_TS% - %SP_LABEL%"
) else (
  set "SP_MSG=Save Point %SP_TS%"
)
git add -A
git commit -m "%SP_MSG%"
git log -n 1 --oneline
echo.
pause
goto GIT_SP_MENU

:GIT_SP_ROLLBACK
echo.
git rev-parse --verify HEAD >nul 2>&1
if errorlevel 1 (
  echo No Save Points yet.
  pause
  goto GIT_SP_MENU
)
set /a SP_COUNT=0
for /f "tokens=1,*" %%H in ('git log -n 5 --oneline') do call :ConsiderSavePoint "%%H" "%%I"
echo.
echo   0. Cancel
set "SP_PICK="
set /p "SP_PICK=Select Save Point [1-%SP_COUNT%, 0 to cancel]: "
if "%SP_PICK%"=="0" goto GIT_SP_MENU
if not defined SP_PICK goto GIT_SP_MENU
set /a SP_PICK_NUM=%SP_PICK% 2>nul
if %SP_PICK_NUM% LSS 1 goto GIT_SP_MENU
if %SP_PICK_NUM% GTR %SP_COUNT% goto GIT_SP_MENU
call set "SP_TARGET_HASH=%%SP_HASH_%SP_PICK_NUM%%%"
call set "SP_TARGET_DESC=%%SP_DESC_%SP_PICK_NUM%%%"
echo.
echo [WARNING] Restore tracked files to %SP_TARGET_HASH% - %SP_TARGET_DESC%?
set "SP_CONFIRM="
set /p "SP_CONFIRM=Proceed? (Y/N): "
if /i not "%SP_CONFIRM%"=="Y" goto GIT_SP_MENU
git reset --hard %SP_TARGET_HASH%
echo [OK] Restored to %SP_TARGET_HASH%.
pause
goto GIT_SP_MENU

:ConsiderSavePoint
set /a SP_COUNT+=1
call set "SP_HASH_%SP_COUNT%=%~1"
call set "SP_DESC_%SP_COUNT%=%~2"
echo   %SP_COUNT%. [%~1] %~2
exit /b 0

:GIT_SP_STATUS
echo.
git status -s
echo.
pause
goto GIT_SP_MENU

:: ============================================================
:: H. Quick Guide / Cheat Sheet
:: ============================================================
:OPT_HELP
cls
echo ============================================================
echo                AETHER QUICK GUIDE / CHEAT SHEET
echo ============================================================
echo.
echo [FASTEST DEV LOOP]
echo   - Press 2  : Builds APK -^> ADB installs -^> Launches on phone.
echo   - Press 1M : Mirrors real Kotlin app live on PC via scrcpy.
echo   - Press 1  : Opens Apple HIG HTML UI prototype in browser.
echo   - Press 3  : Builds output\Aether-debug.apk + optional Tunnel link.
echo.
echo [SHIZUKU ^& TESTING]
echo   - Press 5 -^> 1 : Start Shizuku over USB ADB.
echo   - Press 5 -^> 2 : Whitelist battery optimization ^& grant AppOps.
echo   - Press 5 -^> 3 : Drag-and-drop .mp4 / .zip / .mtz to phone.
echo.
echo [WIDGETS ^& THEMES NOTES]
echo   - Widgets: Tap top-right sliders in Widgets tab -^> Import Sample (.zip^).
echo   - Themes : Tap top-right terminal icon in Themes tab for HyperOS path
echo              config ^& Dry Run / live Shizuku console.
echo   - Offline: Applied wallpapers ^& placed widgets survive reboot without Shizuku.
echo ============================================================
echo.
pause
goto MENU

:: ============================================================
:: X. Shutdown PC (30s Timer)
:: ============================================================
:OPT_SHUTDOWN
echo.
set "SHUTDOWN_CONFIRM="
set /p "SHUTDOWN_CONFIRM=Shut down PC in 30 seconds? (Y/N): "
if /i not "%SHUTDOWN_CONFIRM%"=="Y" goto MENU
shutdown /s /t 30 /c "Aether Dev Tools: Shutdown in 30 seconds"
echo Run "shutdown /a" within 30s to cancel.
pause
goto END

:END
endlocal
exit /b 0