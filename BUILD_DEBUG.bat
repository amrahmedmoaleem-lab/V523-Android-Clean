@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle is not installed or not available in PATH.
  echo Open this project in Android Studio and sync Gradle first.
  pause
  exit /b 1
)
gradle assembleDebug
if errorlevel 1 exit /b 1
echo APK output: app\build\outputs\apk\debug\app-debug.apk
pause
