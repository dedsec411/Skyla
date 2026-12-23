@echo off
setlocal
cd /d "%~dp0"
set "PYTHON=python"
if exist "%USERPROFILE%\miniconda3\python.exe" set "PYTHON=%USERPROFILE%\miniconda3\python.exe"
"%PYTHON%" phone.py --apk "Skyla-Lab.apk"
pause
