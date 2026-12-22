@echo off
setlocal
cd /d "%~dp0"
title Cleanup old spear files

set "J=src\main\java\net\throwndiscs"
set "A=src\main\resources\assets\throwndiscs"
set "D=src\main\resources\data\throwndiscs"

echo [INFO] Deleting old spear files...
del /q "%J%\SpearEvents.java" 2>nul
del /q "%J%\client\ClientEvents.java" 2>nul
del /q "%J%\item\SpearItem.java" 2>nul
del /q "%J%\item\SpearTier.java" 2>nul
del /q "%J%\item\SpearCombat.java" 2>nul
del /q "%J%\item\SpearSounds.java" 2>nul
if exist "%J%\network" rmdir /s /q "%J%\network"

del /q "%A%\models\item\*spear*.json" 2>nul
del /q "%A%\textures\item\*spear*.png" 2>nul
del /q "%D%\recipe\*spear*.json" 2>nul
del /q "%D%\tags\item\spears.json" 2>nul
del /q "%D%\enchantment\lunge.json" 2>nul

echo [OK] Done. Now run push-to-github.bat
pause
endlocal
