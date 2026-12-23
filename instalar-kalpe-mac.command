#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_DIR="$SCRIPT_DIR/kalpe-multiplatform"

echo "============================================================"
echo "  KÁLPE ERP — INSTALADOR LOCAL PARA macOS e iOS"
echo "  Mismo Firebase y Firestore que tu app de Android"
echo "============================================================"
echo ""

if ! command -v node >/dev/null 2>&1; then
  echo "[ERROR] No se detectó Node.js instalado en esta Mac."
  echo "Instálalo gratis desde https://nodejs.org (versión LTS 20+)"
  echo "y vuelve a abrir este archivo."
  read -r -p "Pulsa Enter para salir..."
  exit 1
fi

cd "$APP_DIR"

if [ ! -f ".env" ] && [ -f ".env.example" ]; then
  cp .env.example .env
  echo "[INFO] Se creó .env desde .env.example."
  echo "       Puedes editarlo o pegar tu API Key Web y App ID dentro de la app."
  echo ""
fi

echo "Elige una opción:"
echo "  [1] Generar instalador nativo para Mac (.dmg)"
echo "  [2] Abrir Kálpe ERP en ventana de escritorio ahora mismo"
echo "  [3] Preparar y abrir proyecto nativo de iOS en Xcode (iPhone/iPad)"
echo "  [4] Iniciar servidor Web/PWA local (para Safari en Mac o iPhone en Wi-Fi)"
echo "  [5] Compilar APK de Android localmente (requiere JDK 21)"
echo ""
read -r -p "Escribe 1, 2, 3, 4 o 5 y pulsa Enter: " OPCION

if [ "$OPCION" = "5" ]; then
  cd "$SCRIPT_DIR"
  chmod +x ./gradlew
  ./gradlew :app:assembleDebug
  echo ""
  echo "APK generado en: app/build/outputs/apk/debug/app-debug.apk"
  read -r -p "Pulsa Enter para salir..."
  exit 0
fi

if ! command -v npm >/dev/null 2>&1; then
  echo "[ERROR] No se detectó npm en esta Mac."
  read -r -p "Pulsa Enter para salir..."
  exit 1
fi

echo ""
echo "[1/2] Instalando dependencias de Kálpe Multiplataforma..."
if [ -f "package-lock.json" ]; then
  npm ci || npm install
else
  npm install
fi

if [ "$OPCION" = "2" ]; then
  echo "[2/2] Abriendo Kálpe ERP en escritorio..."
  npm run electron:start
  exit 0
fi

if [ "$OPCION" = "3" ]; then
  echo "[2/2] Preparando proyecto iOS con Capacitor..."
  npm run build
  if [ ! -d "ios" ]; then
    npx cap add ios
  fi
  npx cap sync ios
  echo "Abriendo Xcode... Selecciona tu equipo Apple Developer y pulsa Run/Archive."
  npx cap open ios
  read -r -p "Pulsa Enter para salir..."
  exit 0
fi

if [ "$OPCION" = "4" ]; then
  echo "[2/2] Iniciando servidor Web/PWA local..."
  npm run build
  npm run preview
  exit 0
fi

echo "[2/2] Generando instalador macOS (.dmg)..."
npm run build:mac

echo ""
echo "============================================================"
echo "  ¡LISTO! Instalador .dmg generado en:"
echo "  kalpe-multiplatform/release/"
echo "============================================================"
open "$APP_DIR/release"
read -r -p "Pulsa Enter para salir..."
