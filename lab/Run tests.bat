@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoProfile -File "%~dp0run-tests.ps1" -NoInstall
pause
