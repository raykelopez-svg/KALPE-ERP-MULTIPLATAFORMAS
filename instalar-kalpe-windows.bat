@echo off
chcp 65001 >nul
title Kalpe ERP - Instalador Local para Windows PC

echo ============================================================
echo   KALPE ERP - GENERADOR E INSTALADOR LOCAL (WINDOWS PC)
echo   Mismo Firebase y Firestore que tu app de Android
echo ============================================================
echo.

where node >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] No se detecto Node.js instalado en esta PC.
    echo Descargalo gratis en: https://nodejs.org (version LTS 20+)
    echo Luego vuelve a ejecutar este archivo con doble clic.
    pause
    exit /b 1
)

if not exist "kalpe-multiplatform\package.json" (
    echo [ERROR] Ejecuta este archivo desde la carpeta raiz descomprimida del ZIP.
    pause
    exit /b 1
)

cd /d "%~dp0kalpe-multiplatform"

if not exist ".env" (
    if exist ".env.example" (
        copy ".env.example" ".env" >nul
        echo [INFO] Se creo .env desde .env.example.
        echo        Puedes editar .env o ingresar tus datos Web de Firebase al abrir la app.
        echo.
    )
)

echo Elige una opcion:
echo   [1] Generar instalador de Windows (.exe) y version portable
echo   [2] Abrir Kalpe ERP en ventana de escritorio ahora mismo
echo   [3] Iniciar servidor Web/PWA local (para navegador o iPhone en red Wi-Fi)
echo   [4] Compilar APK de Android localmente (requiere JDK 21)
echo.
set /p OPCION="Escribe 1, 2, 3 o 4 y pulsa Enter: "

if "%OPCION%"=="4" (
    cd /d "%~dp0"
    call gradlew.bat :app:assembleDebug
    if %errorlevel% neq 0 (
        echo [ERROR] Fallo la compilacion del APK. Verifica JDK 21 y Android SDK.
        pause
        exit /b 1
    )
    echo.
    echo APK generado en: app\build\outputs\apk\debug\app-debug.apk
    pause
    exit /b 0
)

where npm >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] No se detecto npm en el PATH de Windows.
    pause
    exit /b 1
)

echo.
echo [1/2] Instalando dependencias de Kalpe Multiplataforma...
if exist "package-lock.json" (
    call npm ci || call npm install
) else (
    call npm install
)
if %errorlevel% neq 0 (
    echo [ERROR] Fallo la instalacion de dependencias. Verifica tu conexion a Internet.
    pause
    exit /b 1
)

if "%OPCION%"=="2" (
    echo [2/2] Abriendo Kalpe ERP en escritorio...
    call npm run electron:start
    if %errorlevel% neq 0 (
        echo [ERROR] No se pudo iniciar Kalpe ERP en escritorio.
    )
    pause
    exit /b 0
)

if "%OPCION%"=="3" (
    echo [2/2] Iniciando servidor Web/PWA local en tu red...
    call npm run build
    if %errorlevel% neq 0 (
        echo [ERROR] Fallo la compilacion Web/PWA.
        pause
        exit /b 1
    )
    call npm run preview
    pause
    exit /b 0
)

echo [2/2] Compilando e empaquetando instalador Windows (.exe)...
call npm run build:win
if %errorlevel% neq 0 (
    echo [ERROR] Ocurrio un error al generar el instalador .exe.
    pause
    exit /b 1
)

echo.
echo ============================================================
echo   LISTO! Instalador generado en:
echo   kalpe-multiplatform\release\
echo ============================================================
explorer "%~dp0kalpe-multiplatform\release"
pause
