@echo off
chcp 65001 >nul
title Mindstate Test Client
cd /d "%~dp0mindstate"
set "JAVA_HOME=C:\Program Files\Java\jdk-21.0.11"
call gradlew.bat runClient
