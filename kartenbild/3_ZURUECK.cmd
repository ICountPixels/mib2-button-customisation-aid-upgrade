@echo off
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0kartenbild.ps1" -Zurueck %*
pause
