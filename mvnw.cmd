@echo off
setlocal
if exist "%~dp0.tools\jdk\bin\java.exe" set "JAVA_HOME=%~dp0.tools\jdk"
if not exist "%~dp0.tools\jdk\bin\java.exe" if exist "C:\Program Files\Java\jdk-26\bin\java.exe" set "JAVA_HOME=C:\Program Files\Java\jdk-26"
if not exist "%~dp0.tools\apache-maven-3.10.0\bin\mvn.cmd" (
  echo Run powershell -ExecutionPolicy Bypass -File scripts\setup.ps1 first.
  exit /b 1
)
call "%~dp0.tools\apache-maven-3.10.0\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%
