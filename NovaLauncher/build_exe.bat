@echo off
title NovaLauncher Standalone Builder
cd /d "%~dp0"
python build_launcher.py %*
if errorlevel 1 (
    echo.
    echo [ERROR] Build failed! Review log above.
    pause
    exit /b 1
)
echo.
echo NovaLauncher.exe built and deployed to Desktop successfully.
