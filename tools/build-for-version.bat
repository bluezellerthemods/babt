@echo off
setlocal
if not "%~1"=="1.21.11" (
  echo Usage: tools\build-for-version.bat 1.21.11
  echo This source package targets Minecraft Java 1.21.11 only.
  exit /b 2
)
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle is not installed. Install Java 21 and Gradle 9.2, then rerun this script.
  exit /b 127
)
gradle --no-daemon clean build -PmcVersion=1.21.11
if errorlevel 1 exit /b %errorlevel%
echo If successful, the version-specific JAR is in build\libs. Test it in a disposable world first.
