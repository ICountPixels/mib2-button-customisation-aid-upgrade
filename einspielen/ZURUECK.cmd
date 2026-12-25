@echo off
rem Original-Jar zurueck ins Auto. Doppelklick genuegt, wartet bis zu 10 Minuten auf das Auto.
rem Aus einem PowerShell-7-Fenster heraus faende Windows PowerShell sonst seine Befehle nicht
set "PSModulePath="
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0jar_wechseln.ps1" -Zurueck %*
echo.
pause
