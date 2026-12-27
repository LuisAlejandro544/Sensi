@rem Gradle Wrapper para Windows.
@rem Ejecuta Gradle 9.9.4 utilizando gradle\wrapper\gradle-wrapper.jar.
@if "%DEBUG%"=="" @echo off
setlocal

set DIRNAME=%~dp0
if "%DIRNAME%"=="" set DIRNAME=.
set APP_HOME=%DIRNAME%
set CLASSPATH=%APP_HOME%\gradle\wrapper\gradle-wrapper.jar

if defined JAVA_HOME goto findJavaFromJavaHome
set JAVA_EXE=java.exe
%JAVA_EXE% -version >NUL 2>&1
if %ERRORLEVEL% equ 0 goto checkJar
echo ERROR: JAVA_HOME no esta configurado y java.exe no esta en el PATH. 1>&2
exit /b 1

:findJavaFromJavaHome
set JAVA_EXE=%JAVA_HOME%\bin\java.exe
if exist "%JAVA_EXE%" goto checkJar
echo ERROR: JAVA_HOME apunta a una ruta invalida: %JAVA_HOME% 1>&2
exit /b 1

:checkJar
if exist "%CLASSPATH%" goto execute
echo ERROR: No se encontro %CLASSPATH%. 1>&2
echo Ejecuta 'gradle wrapper --gradle-version 9.9.4' o usa GitHub Actions. 1>&2
exit /b 1

:execute
"%JAVA_EXE%" "-Xmx64m" "-Xms64m" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
endlocal
