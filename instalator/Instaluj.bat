@echo off
title Supla Wear - instalator
cd /d "%~dp0"
if not exist "%~dp0instaluj.ps1" (
  echo Najpierw rozpakuj caly plik ZIP, a potem uruchom Instaluj.bat z rozpakowanego folderu.
  pause
  exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0instaluj.ps1" %*
set WYNIK=%ERRORLEVEL%
echo.
pause
exit /b %WYNIK%
