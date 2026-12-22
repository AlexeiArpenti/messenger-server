```bat
@echo off
cd /d "%~dp0"

title ACS Messenger Server

echo Starting ACS Messenger Server...
echo.

set "JAVA_EXE=C:\Users\arpen\.jdks\liberica-full-21.0.13.0.3\bin\java.exe"

if not exist "%JAVA_EXE%" (
    echo ERROR: Java not found!
    pause
    exit /b 1
)

if "%JWT_SECRET%"=="" (
    echo ERROR: JWT_SECRET is not set.
    echo Please configure JWT_SECRET in Windows environment variables.
    pause
    exit /b 1
)

if not exist "ACS-Messenger-Server.jar" (
    echo ERROR: Server JAR not found!
    pause
    exit /b 1
)

if not exist "config\application.yml" (
    echo ERROR: config\application.yml not found!
    pause
    exit /b 1
)

if not exist "uploads" mkdir "uploads"

"%JAVA_EXE%" -jar "ACS-Messenger-Server.jar"

pause
```