# Kálpe ERP — Guía de Instalación en 4 Plataformas (Android, Windows, macOS e iOS)

Este proyecto ZIP mantiene **intacta** la aplicación nativa de **Android** e incorpora la aplicación compañera **Kálpe Multiplataforma** (`kalpe-multiplatform/`) para **Windows PC, macOS e iOS**, conectada en tiempo real al **mismo Firebase y la misma base de datos Firestore**.

---

## Paso único en Firebase Console (2 minutos)

Para que Windows, Mac e iOS inicien sesión con tu misma cuenta de Google y lean exactamente los mismos proyectos de Android:

1. Entra en [Firebase Console](https://console.firebase.google.com/) y abre tu proyecto `gen-lang-client-0897966859`.
2. Ve a **Configuración del proyecto → Tus apps → Agregar app → Web (`</>`)** y dale un nombre (ej. `Kalpe Web Desktop`).
3. Copia los dos valores que aparecen: **`apiKey`** y **`appId`**.
4. En **Authentication → Settings → Authorized domains**, confirma que `localhost` esté autorizado (viene por defecto) y agrega tu dominio de Firebase Hosting si publicas la PWA.
5. Al abrir Kálpe en PC, Mac o navegador por primera vez, puedes pegar `apiKey` y `appId` directamente en la pantalla inicial **Conexión Firebase** (o colocarlos en `kalpe-multiplatform/.env`).

---

## Opción 1: Generar los 4 instaladores automáticamente en GitHub Actions (sin instalar nada en tu PC)

1. Sube este repositorio a GitHub.
2. En **Settings → Secrets and variables → Actions**, agrega los secretos opcionales:
   - `VITE_FIREBASE_API_KEY` (tu Web API Key)
   - `VITE_FIREBASE_APP_ID` (tu Web App ID)
3. Ve a la pestaña **Actions** y ejecuta:
   - **Build Kalpe APK** → genera el instalador **Android (`.apk`)**.
   - **Build Kalpe Multiplatform (Windows, macOS, Web/iOS PWA)** → genera en paralelo:
     - **Windows PC**: instalador `.exe` + versión portable.
     - **macOS**: instalador `.dmg` (Apple Silicon y Intel).
     - **Web / iOS PWA**: paquete listo para publicar en Firebase Hosting.
     - **iOS Xcode**: proyecto Capacitor listo para abrir y firmar en Xcode.
4. Descarga los instaladores desde **Actions → Artifacts** o desde la sección **Releases** del repositorio.

---

## Opción 2: Generar e instalar localmente desde el ZIP (sin usar GitHub)

Solo necesitas tener instalado **Node.js 20 LTS** ([nodejs.org](https://nodejs.org)).

### Windows PC (`.exe`)
1. Descomprime el ZIP en una carpeta de tu PC.
2. Haz doble clic en **`instalar-kalpe-windows.bat`**.
3. Elige:
   - **`1`** para generar el instalador `.exe` y versión portable en `kalpe-multiplatform/release/`.
   - **`2`** para abrir Kálpe ERP inmediatamente como programa de escritorio.

### macOS (`.dmg`)
1. Descomprime el ZIP en tu Mac.
2. Haz doble clic en **`instalar-kalpe-mac.command`** (si macOS pide permiso la primera vez, ejecuta `chmod +x instalar-kalpe-mac.command` en Terminal).
3. Elige:
   - **`1`** para generar el instalador `.dmg` en `kalpe-multiplatform/release/`.
   - **`2`** para abrir Kálpe ERP inmediatamente como app de escritorio.

### iPhone / iPad (iOS)
Tienes dos caminos:
- **Camino rápido (sin App Store ni Xcode — Recomendado):**
  Publica la PWA en tu mismo proyecto Firebase ejecutando dentro de `kalpe-multiplatform`:
  ```bash
  npm install
  npm run deploy:pwa
  ```
  Abre la URL en **Safari** desde tu iPhone/iPad y toca **Compartir → Agregar a pantalla de inicio**. Kálpe se instala con su ícono propio, pantalla completa y sincronización en vivo.
- **Camino nativo en Xcode (`.ipa`):**
  En una Mac con Xcode, ejecuta `instalar-kalpe-mac.command` y elige la opción **`3`** para generar y abrir el proyecto Capacitor iOS directamente en Xcode.

### Android (`.apk`)
Tu app nativa de Android permanece intacta. Puedes compilarla con el botón **Build Kalpe APK** en GitHub Actions, exportarla desde AI Studio o elegir la opción Android en los scripts locales.
