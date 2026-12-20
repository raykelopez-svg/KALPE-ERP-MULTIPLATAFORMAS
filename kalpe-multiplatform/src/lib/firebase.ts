import { initializeApp, getApps, type FirebaseApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  setPersistence,
  browserLocalPersistence,
  signInWithPopup,
  signInWithRedirect,
  signOut as firebaseSignOut,
  type Auth,
} from 'firebase/auth';
import {
  initializeFirestore,
  getFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  type Firestore,
} from 'firebase/firestore';

export interface KalpeFirebaseConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  databaseId: string;
}

const RUNTIME_CONFIG_KEY = 'kalpe_firebase_web_config_v1';

export const DEFAULT_PROJECT_METADATA = {
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID || 'gen-lang-client-0897966859',
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || 'gen-lang-client-0897966859.firebaseapp.com',
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET || 'gen-lang-client-0897966859.firebasestorage.app',
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || '1037535174419',
  databaseId:
    import.meta.env.VITE_FIREBASE_DATABASE_ID ||
    'ai-studio-android-nexuserp-1d2ce68c-daa9-464b-ae98-4b37525eb777',
};

export function loadFirebaseConfig(): KalpeFirebaseConfig {
  let saved: Partial<KalpeFirebaseConfig> = {};
  try {
    const raw = localStorage.getItem(RUNTIME_CONFIG_KEY);
    if (raw) {
      saved = JSON.parse(raw) as Partial<KalpeFirebaseConfig>;
    }
  } catch {
    // Ignore storage read issues
  }

  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY || saved.apiKey || '').trim(),
    authDomain: (saved.authDomain || DEFAULT_PROJECT_METADATA.authDomain).trim(),
    projectId: (saved.projectId || DEFAULT_PROJECT_METADATA.projectId).trim(),
    storageBucket: (saved.storageBucket || DEFAULT_PROJECT_METADATA.storageBucket).trim(),
    messagingSenderId: (
      saved.messagingSenderId || DEFAULT_PROJECT_METADATA.messagingSenderId
    ).trim(),
    appId: (import.meta.env.VITE_FIREBASE_APP_ID || saved.appId || '').trim(),
    databaseId: (saved.databaseId || DEFAULT_PROJECT_METADATA.databaseId).trim(),
  };
}

export function saveRuntimeFirebaseConfig(config: Partial<KalpeFirebaseConfig>): void {
  const merged = {
    ...loadFirebaseConfig(),
    ...config,
  };
  localStorage.setItem(RUNTIME_CONFIG_KEY, JSON.stringify(merged));
}

export function clearRuntimeFirebaseConfig(): void {
  localStorage.removeItem(RUNTIME_CONFIG_KEY);
}

export function isFirebaseConfigured(cfg = loadFirebaseConfig()): boolean {
  return Boolean(cfg.apiKey && cfg.projectId && cfg.appId && cfg.databaseId);
}

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;

export function getKalpeFirebase(): {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  config: KalpeFirebaseConfig;
} | null {
  const config = loadFirebaseConfig();
  if (!isFirebaseConfigured(config)) {
    return null;
  }

  if (!cachedApp) {
    cachedApp =
      getApps().length > 0
        ? getApps()[0]
        : initializeApp({
            apiKey: config.apiKey,
            authDomain: config.authDomain,
            projectId: config.projectId,
            storageBucket: config.storageBucket,
            messagingSenderId: config.messagingSenderId,
            appId: config.appId,
          });
  }

  if (!cachedAuth) {
    cachedAuth = getAuth(cachedApp);
    void setPersistence(cachedAuth, browserLocalPersistence).catch(() => {});
  }

  if (!cachedDb) {
    try {
      cachedDb = initializeFirestore(
        cachedApp,
        {
          localCache: persistentLocalCache({
            tabManager: persistentMultipleTabManager(),
          }),
        },
        config.databaseId
      );
    } catch {
      // Fallback when already initialized (HMR / reload)
      cachedDb = getFirestore(cachedApp, config.databaseId);
    }
  }

  return { app: cachedApp, auth: cachedAuth, db: cachedDb, config };
}

export function isIosStandalonePwa(): boolean {
  const ua = window.navigator.userAgent;
  const isIos = /iPad|iPhone|iPod/.test(ua);
  const isStandalone =
    window.matchMedia('(display-mode: standalone)').matches ||
    Boolean((window.navigator as unknown as { standalone?: boolean }).standalone);
  return isIos && isStandalone;
}

export async function signInWithGoogleKalpe(): Promise<void> {
  const fb = getKalpeFirebase();
  if (!fb) {
    throw new Error('Primero configura tu conexión Web de Firebase.');
  }
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  // On iOS standalone PWA, redirect is more reliable than popups
  if (isIosStandalonePwa()) {
    await signInWithRedirect(fb.auth, provider);
    return;
  }

  try {
    await signInWithPopup(fb.auth, provider);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code || '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      await signInWithRedirect(fb.auth, provider);
      return;
    }
    throw err;
  }
}

export async function signOutKalpe(): Promise<void> {
  const fb = getKalpeFirebase();
  if (!fb) return;
  await firebaseSignOut(fb.auth);
}
