import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import fs from 'node:fs';
import path from 'node:path';

function loadAutoFirebaseFromGoogleServices() {
  try {
    const gsPath = path.resolve(__dirname, '../app/google-services.json');
    if (!fs.existsSync(gsPath)) return null;
    const raw = JSON.parse(fs.readFileSync(gsPath, 'utf8'));
    const info = raw?.project_info || {};
    const clients = Array.isArray(raw?.client) ? raw.client : [];
    const kalpeClient =
      clients.find((c: { client_info?: { android_client_info?: { package_name?: string } } }) =>
        c?.client_info?.android_client_info?.package_name === 'com.kalpe.app'
      ) || clients[0];
    const apiKey = kalpeClient?.api_key?.[0]?.current_key || '';
    const projectId = info.project_id || '';
    if (!apiKey || !projectId) return null;
    return {
      apiKey,
      projectId,
      authDomain: `${projectId}.firebaseapp.com`,
      storageBucket: info.storage_bucket || `${projectId}.firebasestorage.app`,
      messagingSenderId: info.project_number || '',
      appId: '',
    };
  } catch {
    return null;
  }
}

const autoFirebaseConfig = loadAutoFirebaseFromGoogleServices();

export default defineConfig({
  define: {
    __KALPE_AUTO_FIREBASE__: JSON.stringify(autoFirebaseConfig),
  },
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['favicon.png', 'kalpe-logo-180.png', 'kalpe-logo-192.png', 'kalpe-logo-512.png'],
      manifest: {
        name: 'Kalpe ERP — Gestión Corporativa',
        short_name: 'Kalpe ERP',
        description:
          'ERP multiempresa para inventario, compras, entregas, finanzas, RRHH, transporte, operaciones y auditoría sincronizado en tiempo real.',
        theme_color: '#111318',
        background_color: '#111318',
        display: 'standalone',
        orientation: 'any',
        start_url: '/',
        icons: [
          {
            src: '/kalpe-logo-192.png',
            sizes: '192x192',
            type: 'image/png',
            purpose: 'any maskable',
          },
          {
            src: '/kalpe-logo-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'any maskable',
          },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,png,woff2}'],
        maximumFileSizeToCacheInBytes: 5 * 1024 * 1024,
      },
    }),
  ],
  server: {
    port: 5173,
    strictPort: false,
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
});
