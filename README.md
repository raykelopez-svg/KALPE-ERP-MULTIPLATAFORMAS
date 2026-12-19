# Kálpe — ERP Multiempresa SaaS & Marketplace B2B

**Kálpe** integra en una sola plataforma Android (Kotlin, Jetpack Compose, Material 3 y Firebase):

- **Kálpe ERP**: gestión multiempresa (inventarios por compañía, kardex atómico, cotizador, aprobaciones de compras, órdenes de compra, notas de entrega, despachos y transporte con mapa interactivo, servicios especiales con inventario retornable, EPP y uniformes, nómina, préstamos, maquinaria y mantenimiento, contabilidad y reportes PDF).
- **Kálpe Market**: capa B2B federada ERP-a-ERP para descubrir proveedores verificados, publicar catálogos sin exponer costos internos ni stock privado, ejecutar licitaciones (RFQ), emitir órdenes B2B con doble confirmación y calcular el **Kálpe Trust Score**.

## Arquitectura y Seguridad

- **Paquete comercial**: `com.kalpe.app`
- **Aislamiento multi-tenant**: workspaces compartidos (`/workspaces/{workspaceId}`) y modo personal (`/users/{uid}`) con permisos granulares por rol, lista de bloqueo consistente y PIN almacenado de forma privada en `/workspaces/{workspaceId}/private_security/pin`.
- **IA sin claves expuestas**: Firebase AI Logic (`Firebase.ai`) protegido por Firebase App Check.
- **Almacenamiento multimedia**: Firebase Storage (`storage.rules`) con compresión cliente previa a la subida en `MediaStorageRepository` (máx. 1600 px y <= 600 KB).
- **Reglas e índices**: `firestore.rules` (< 140 KB), `firestore.indexes.json` y suite automatizada `firestore.test.js`.

## Entornos (`dev` vs `prod`)

Se recomienda mantener dos proyectos Firebase independientes (`kalpe-dev` y `kalpe-prod`):
1. Registra el paquete `com.kalpe.app` junto con las huellas SHA-1 y SHA-256 de depuración y de **Play App Signing** en Firebase Console.
2. Descarga `app/google-services.json` correspondiente al entorno objetivo.
3. Despliega reglas e índices con Firebase CLI:
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes,storage
   ```
4. Ejecuta la suite de pruebas de reglas contra el emulador local:
   ```bash
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```
