@echo off
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo Java 21 or newer is required. Please install Java and try again.
  pause
  exit /b 1
)
powershell.exe -NoProfile -File "%~dp0scripts\build.ps1"
if errorlevel 1 (
  pause
  exit /b 1
)
java -jar "%~dp0dist\skill-audit.jar"
if errorlevel 1 pause
