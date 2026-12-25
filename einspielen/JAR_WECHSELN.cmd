@echo off
rem Ohne Angabe: nur ansehen. Siehe LIESMICH.md
rem Aus einem PowerShell-7-Fenster heraus faende Windows PowerShell sonst seine Befehle nicht
set "PSModulePath="
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0jar_wechseln.ps1" %*
echo.
pause
