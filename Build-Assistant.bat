@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"
title DigitalStudio AI 0.8.1 - Build JAR
set "DS_HOME=D:\DigitalStudio"
if not "%~1"=="" set "DS_HOME=%~1"
if not exist "%~dp0Build-Assistant.ps1" (
    echo ERROR: Put this BAT beside Build-Assistant.ps1 in the extracted source folder.
    goto :fail
)
if exist "%~dp0build\DigitalStudio-AI.jar" del /f /q "%~dp0build\DigitalStudio-AI.jar"
if exist "%~dp0build\DigitalStudio-AI.jar" (
    echo ERROR: Cannot remove previous JAR. Close the program using it and retry.
    goto :fail
)
if not exist "%DS_HOME%\lib\openapi.jar" (
    echo DigitalStudio libraries not found in "%DS_HOME%\lib".
    set /p "DS_HOME=Enter DigitalStudio installation folder without quotes: "
)
if not exist "%DS_HOME%\lib\openapi.jar" (
    echo ERROR: openapi.jar not found. Check the installation folder.
    goto :fail
)
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "PATH=%JAVA_HOME%\bin;%PATH%"
where javac.exe >nul 2>&1
if errorlevel 1 (
    echo ERROR: Install JDK 9 or newer ^(JDK 17 recommended^) and set JAVA_HOME or PATH.
    goto :fail
)
echo Building with DigitalStudio: "%DS_HOME%"
javac -version
set "TEST_FLAG="
if /i "%~2"=="--test" set "TEST_FLAG=-RunTests"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Build-Assistant.ps1" -DigitalStudioHome "%DS_HOME%" %TEST_FLAG%
if errorlevel 1 goto :fail
if not exist "%~dp0build\DigitalStudio-AI.jar" goto :fail
echo.
echo BUILD SUCCESS
echo JAR: "%~dp0build\DigitalStudio-AI.jar"
explorer.exe /select,"%~dp0build\DigitalStudio-AI.jar"
pause
exit /b 0
:fail
echo.
echo BUILD FAILED. See the error above.
pause
exit /b 1
