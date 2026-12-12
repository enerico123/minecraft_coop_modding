@echo off
title Coop Modding
if not exist "%~dp0installer.ps1" (
  echo Fichier installer.ps1 introuvable.
  echo Fais d abord un clic droit sur le zip, puis "Extraire tout".
  pause
  exit /b 1
)
start "" powershell.exe -NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File "%~dp0installer.ps1"
