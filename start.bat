@echo off
chcp 65001 >nul
cd /d "%~dp0"
title FAQ Search - localhost:8080

echo ============================================
echo   FAQ Search  -  starting ...
echo ============================================
echo.

where java >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java not found. Please install JDK 17+ and add it to PATH.
    pause
    exit /b 1
)

rem open browser after 12s, server usually ready by then
start "" cmd /c "timeout /t 12 >nul & start http://localhost:8080"

if exist "target\faq-search-1.0.0.jar" (
    echo [INFO] Running packaged jar ...
    java -Dfile.encoding=UTF-8 -jar "target\faq-search-1.0.0.jar"
) else (
    echo [INFO] Jar not found, using Maven Wrapper ^(first run may take minutes^) ...
    call mvnw.cmd -DskipTests spring-boot:run
)

echo.
echo [INFO] Server stopped.
pause
