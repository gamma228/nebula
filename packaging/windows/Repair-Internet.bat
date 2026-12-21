@echo off
setlocal
rem Use the same ownership checks and process lock as the application.
if not exist "%~dp0Nebula.exe" (
  echo Nebula.exe was not found. Open Windows proxy settings to review your settings.
  pause
  exit /b 1
)
echo Close Nebula before recovery. If its window opens, exit from the tray and retry.
"%~dp0Nebula.exe" --repair-network
if errorlevel 1 (
  echo Could not restore network settings. Check the proxy settings in Windows.
) else (
  echo Recovery request finished.
)
pause
