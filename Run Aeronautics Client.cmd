@echo off
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Run-Mod.ps1" -Task runAeronauticsClient
if errorlevel 1 pause
