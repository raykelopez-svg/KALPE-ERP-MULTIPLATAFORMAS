/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_FIREBASE_API_KEY?: string;
  readonly VITE_FIREBASE_AUTH_DOMAIN?: string;
  readonly VITE_FIREBASE_PROJECT_ID?: string;
  readonly VITE_FIREBASE_STORAGE_BUCKET?: string;
  readonly VITE_FIREBASE_MESSAGING_SENDER_ID?: string;
  readonly VITE_FIREBASE_APP_ID?: string;
  readonly VITE_FIREBASE_DATABASE_ID?: string;
  readonly VITE_FIREBASE_RECAPTCHA_ENTERPRISE_SITE_KEY?: string;
  readonly VITE_FIREBASE_APPCHECK_DEBUG_TOKEN?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}

interface Window {
  kalpeDesktop?: {
    platform: string;
    openExternal: (url: string) => Promise<void>;
    print: () => Promise<boolean>;
    printHtml?: (title: string, html: string) => Promise<{ ok: boolean; reason?: string }>;
    saveFile?: (payload: {
      defaultFileName: string;
      base64Data: string;
      filters?: Array<{ name: string; extensions: string[] }>;
    }) => Promise<{ ok: boolean; canceled?: boolean; filePath?: string; reason?: string }>;
    savePdf?: (payload: {
      title: string;
      defaultFileName: string;
      html: string;
      landscape?: boolean;
    }) => Promise<{ ok: boolean; canceled?: boolean; filePath?: string; reason?: string }>;
    resolveMapsLink?: (url: string) => Promise<{ ok: boolean; finalUrl?: string; lat?: number | null; lng?: number | null }>;
    showNotification?: (title: string, body: string) => Promise<{ ok: boolean }>;
    getApproxLocation?: () => Promise<{ ok: boolean; lat?: number; lng?: number; city?: string; region?: string; country?: string }>;
  };
}

declare const __KALPE_AUTO_FIREBASE__: {
  apiKey: string;
  projectId: string;
  authDomain: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
} | null;
