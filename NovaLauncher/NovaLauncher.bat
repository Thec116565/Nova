@echo off
cd /d "%~dp0"
if exist "%SystemRoot%\pyw.exe" (
    start "" "%SystemRoot%\pyw.exe" "%~dp0app.py" %*
    exit /b 0
)
where pythonw >nul 2>nul
if %errorlevel%==0 (
    start "" pythonw "%~dp0app.py" %*
    exit /b 0
)
python "%~dp0app.py" %*
