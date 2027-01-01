@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul

if "%JAVA_HOME%"=="" (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%D"
)
if "%ANDROID_HOME%"=="" (
    if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
)

if not "%JAVA_HOME%"=="" set "PATH=%JAVA_HOME%\bin;%PATH%"

cd /d "%~dp0"
echo 正在运行单元测试并编译精简 Release APK...
call gradlew.bat testDebugUnitTest assembleRelease --no-daemon
if errorlevel 1 (
    echo 编译失败，请确认已安装 JDK 17 与 Android SDK。
    pause
    exit /b 1
)

copy /y "app\build\outputs\apk\release\app-release.apk" "FocusGate-release.apk" >nul
echo.
echo 编译成功！安装包已输出至：%~dp0FocusGate-release.apk
pause
