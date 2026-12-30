@echo off
setlocal
cd /d "%~dp0"
call mvnw.cmd -B -ntp clean package
set "result=%errorlevel%"
if "%result%"=="0" echo Ready: target\NexItems-1.1.0.jar
if /i not "%~1"=="--no-pause" pause
exit /b %result%
