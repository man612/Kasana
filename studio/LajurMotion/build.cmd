@echo off
setlocal
cd /d "%~dp0"
call "..\LajurStudio\gradlew.bat" -p . --console=plain %*
exit /b %ERRORLEVEL%
