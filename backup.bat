@echo off
chcp 65001 >nul
cd /d "%~dp0"

set "GIT=git"
where git >nul 2>nul
if errorlevel 1 set "GIT=C:\Program Files\Git\cmd\git.exe"

if not exist "%GIT%" (
    echo [备份失败] 找不到 git.exe
    pause
    exit /b 1
)

"%GIT%" add -A
"%GIT%" commit -m "backup: %date% %time%"
"%GIT%" log --oneline -n 3

echo.
echo 备份完成。按任意键关闭。
pause >nul
