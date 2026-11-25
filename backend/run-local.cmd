@echo off
rem CollegeOrder backend launcher (Windows CMD).
rem This file MUST stay ASCII-only and use CRLF line endings:
rem   - CMD reads .cmd in the active code page (GBK on zh-CN), UTF-8 Chinese garbles;
rem   - "call :label" silently fails in an LF-only batch file.
setlocal EnableExtensions
cd /d "%~dp0"

if not exist ".env" (
  echo [ERROR] backend\.env not found. Copy .env.example to .env and fill in values.
  goto :fail
)

rem ---------------------------------------------------------------------------
rem Load .env into the environment.
rem Do NOT use for /f "eol=#": eol truncates the *value* at any '#', so a
rem password such as "p#ss" would be silently cut to "p" and only surface as a
rem confusing login failure later. findstr drops whole comment lines instead.
rem Quoted values are unquoted by %%~b so DB_PASSWORD="p#ss" also works.
rem ---------------------------------------------------------------------------
set "ENV_TMP=%TEMP%\collegeorder-env-%RANDOM%%RANDOM%.tmp"
findstr /v /b "#" ".env" > "%ENV_TMP%" 2>nul
for /f "usebackq tokens=1,* delims==" %%a in ("%ENV_TMP%") do (
  if not "%%a"=="" if not "%%b"=="" set "%%a=%%~b"
)
del "%ENV_TMP%" 2>nul

call :resolve_java
if not defined JAVA_EXE goto :no_java

if not exist "target\college-order-backend-1.0.0.jar" (
  echo [ERROR] target\college-order-backend-1.0.0.jar not found. Run: mvn -DskipTests package
  goto :fail
)

set "PORT=%SERVER_PORT%"
if not defined PORT set "PORT=8080"

echo [INFO] java=%JAVA_EXE%
"%JAVA_EXE%" -version 2>&1 | findstr /i "version"
echo [INFO] port=%PORT% db=%DB_HOST%:%DB_PORT%/%DB_NAME% user=%DB_USERNAME% seed=%SEED_ENABLED%
call :check_port %PORT%
echo [INFO] api  http://localhost:%PORT%/api
echo [INFO] stop with Ctrl+C
echo.

"%JAVA_EXE%" -jar target\college-order-backend-1.0.0.jar
rem Capture the code BEFORE any other command: %ERRORLEVEL% inside a block is
rem expanded when the block is parsed, not when the line runs.
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
  echo.
  echo [ERROR] process exited with code %RC%. See the log above.
  goto :fail
)
goto :eof

rem ---------------------------------------------------------------------------
rem Locate a java executable. Order: JAVA_HOME -> PATH -> %USERPROFILE%\.jdks\*
rem JAVA_EXE always holds an absolute path: cmd does NOT look up PATH for a
rem quoted command name, so the old fallback of bare "java" failed with
rem '"java"' is not recognized as an internal or external command.
rem ---------------------------------------------------------------------------
:resolve_java
set "JAVA_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if defined JAVA_EXE goto :eof

for /f "delims=" %%j in ('where java 2^>nul') do (
  if not defined JAVA_EXE set "JAVA_EXE=%%j"
)
if defined JAVA_EXE goto :eof

rem Last resort: IntelliJ IDEA downloads JDKs into %USERPROFILE%\.jdks.
rem /o-d picks the most recently installed one: directory names are not
rem version-sortable ("openjdk-9" sorts above "openjdk-27"), so date beats name.
for /f "delims=" %%d in ('dir /b /ad /o-d "%USERPROFILE%\.jdks" 2^>nul') do (
  if not defined JAVA_EXE if exist "%USERPROFILE%\.jdks\%%d\bin\java.exe" set "JAVA_EXE=%USERPROFILE%\.jdks\%%d\bin\java.exe"
)
goto :eof

rem ---------------------------------------------------------------------------
rem Warn (do not abort) when the port is already listening: the JVM would fail
rem two seconds later with a much less obvious "Port already in use" trace.
rem ---------------------------------------------------------------------------
:check_port
netstat -ano 2>nul | findstr /r /c:":%~1 .*LISTENING" >nul 2>&1
if not errorlevel 1 echo [WARN] port %~1 is already in use. Stop the other process or change SERVER_PORT.
goto :eof

:no_java
echo [ERROR] No JDK found. Tried JAVA_HOME, PATH and "%USERPROFILE%\.jdks".
echo         Install a JDK 17+ first, then either set JAVA_HOME:
echo           setx JAVA_HOME "C:\Users\%USERNAME%\.jdks\openjdk-27.0.1.1"
echo         or drop the JDK into "%USERPROFILE%\.jdks" so it is found automatically.
goto :fail

:fail
echo.
echo Press any key to close this window...
pause >nul
exit /b 1
