import { initializeApp, getApps, deleteApp, type FirebaseApp } from 'firebase/app';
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
import { getFunctions, type Functions } from 'firebase/functions';
import { getStorage, type FirebaseStorage } from 'firebase/storage';
import {
  initializeAppCheck,
  ReCaptchaEnterpriseProvider,
  type AppCheck,
} from 'firebase/app-check';

export interface KalpeFirebaseConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  databaseId: string;
  recaptchaSiteKey?: string;
  appCheckDebugToken?: string;
}

const RUNTIME_CONFIG_KEY = 'kalpe_firebase_web_config_v1';
export const KALPE_FUNCTIONS_REGION = 'us-central1';
const ANDROID_RECAPTCHA_SITE_KEY = '6Ld35ksuAAAAADriQeMdKXKASbkUOoXdR8EfqK_w';

const autoCfg =
  typeof __KALPE_AUTO_FIREBASE__ !== 'undefined' && __KALPE_AUTO_FIREBASE__
    ? __KALPE_AUTO_FIREBASE__
    : null;

export const DEFAULT_PROJECT_METADATA = {
  projectId:
    import.meta.env.VITE_FIREBASE_PROJECT_ID ||
    autoCfg?.projectId ||
    'gen-lang-client-0897966859',
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
    autoCfg?.authDomain ||
    'gen-lang-client-0897966859.firebaseapp.com',
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
    autoCfg?.storageBucket ||
    'gen-lang-client-0897966859.firebasestorage.app',
  messagingSenderId:
    import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID ||
    autoCfg?.messagingSenderId ||
    '1037535174419',
  appId:
    import.meta.env.VITE_FIREBASE_APP_ID ||
    (autoCfg?.appId && !autoCfg.appId.includes(':android:') ? autoCfg.appId : '') ||
    '1:1037535174419:web:ad07f193f20a45fcb4c4e6',
  databaseId:
    import.meta.env.VITE_FIREBASE_DATABASE_ID ||
    'ai-studio-android-nexuserp-1d2ce68c-daa9-464b-ae98-4b37525eb777',
  recaptchaSiteKey: (() => {
    const envKey = String(import.meta.env.VITE_FIREBASE_RECAPTCHA_ENTERPRISE_SITE_KEY || '').trim();
    return envKey && envKey !== ANDROID_RECAPTCHA_SITE_KEY ? envKey : '';
  })(),
};

function sanitizeApiKey(candidate?: string | null): string {
  const raw = String(candidate || '').trim();
  if (!raw) return '';
  const match = raw.match(/AIza[0-9A-Za-z_-]{25,60}/);
  return match ? match[0] : '';
}

function sanitizeWebAppId(candidate?: string | null): string {
  const raw = String(candidate || '').trim();
  if (!raw || raw.includes(':android:') || raw.includes(':ios:')) return '';
  const match = raw.match(/1:\d+:web:[0-9a-fA-F]+/);
  return match ? match[0] : '';
}

function sanitizePlainValue(candidate?: string | null): string {
  return String(candidate || '')
    .trim()
    .replace(/^['"`]+|['"`,;]+$/g, '')
    .trim();
}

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

  const resolvedApiKey =
    sanitizeApiKey(import.meta.env.VITE_FIREBASE_API_KEY) ||
    sanitizeApiKey(saved.apiKey) ||
    sanitizeApiKey(autoCfg?.apiKey);

  const resolvedAppId =
    sanitizeWebAppId(import.meta.env.VITE_FIREBASE_APP_ID) ||
    sanitizeWebAppId(saved.appId) ||
    sanitizeWebAppId(autoCfg?.appId) ||
    DEFAULT_PROJECT_METADATA.appId;

  return {
    apiKey: resolvedApiKey,
    authDomain: sanitizePlainValue(saved.authDomain || DEFAULT_PROJECT_METADATA.authDomain),
    projectId: sanitizePlainValue(saved.projectId || DEFAULT_PROJECT_METADATA.projectId),
    storageBucket: sanitizePlainValue(saved.storageBucket || DEFAULT_PROJECT_METADATA.storageBucket),
    messagingSenderId: sanitizePlainValue(
      saved.messagingSenderId || DEFAULT_PROJECT_METADATA.messagingSenderId
    ),
    appId: resolvedAppId,
    databaseId: sanitizePlainValue(saved.databaseId || DEFAULT_PROJECT_METADATA.databaseId),
    recaptchaSiteKey: sanitizePlainValue(
      saved.recaptchaSiteKey || DEFAULT_PROJECT_METADATA.recaptchaSiteKey
    ),
    appCheckDebugToken: sanitizePlainValue(saved.appCheckDebugToken || ''),
  };
}

function resetCachedFirebaseInstances(): void {
  const prevApp = cachedApp;
  cachedApp = null;
  cachedAuth = null;
  cachedDb = null;
  cachedFunctions = null;
  cachedStorage = null;
  cachedAppCheck = null;
  appCheckAttempted = false;
  if (prevApp) {
    void deleteApp(prevApp).catch(() => {});
  }
}

export function saveRuntimeFirebaseConfig(config: Partial<KalpeFirebaseConfig>): void {
  const merged = {
    ...loadFirebaseConfig(),
    ...config,
    apiKey: sanitizeApiKey(config.apiKey) || loadFirebaseConfig().apiKey,
    appId: sanitizeWebAppId(config.appId) || loadFirebaseConfig().appId,
  };
  localStorage.setItem(RUNTIME_CONFIG_KEY, JSON.stringify(merged));
  resetCachedFirebaseInstances();
}

export function clearRuntimeFirebaseConfig(): void {
  localStorage.removeItem(RUNTIME_CONFIG_KEY);
  resetCachedFirebaseInstances();
}

export function isFirebaseConfigured(cfg = loadFirebaseConfig()): boolean {
  return Boolean(sanitizeApiKey(cfg.apiKey) && cfg.projectId && cfg.databaseId);
}

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;
let cachedFunctions: Functions | null = null;
let cachedStorage: FirebaseStorage | null = null;
let cachedAppCheck: AppCheck | null = null;
let appCheckAttempted = false;

export function getKalpeFirebase(): {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  functions: Functions;
  storage: FirebaseStorage;
  appCheck: AppCheck | null;
  config: KalpeFirebaseConfig;
} | null {
  const config = loadFirebaseConfig();
  if (!isFirebaseConfigured(config)) {
    return null;
  }

  try {
    if (!cachedApp) {
      const firebaseOptions: Record<string, string> = {
        apiKey: config.apiKey,
        authDomain: config.authDomain,
        projectId: config.projectId,
        storageBucket: config.storageBucket,
        messagingSenderId: config.messagingSenderId,
      };
      if (config.appId && !config.appId.includes(':android:')) {
        firebaseOptions.appId = config.appId;
      }
      const appName = `kalpe_${config.projectId}_${config.apiKey.slice(-6)}_${config.databaseId.slice(0, 12)}`;
      cachedApp = getApps().find((a) => a.name === appName) || initializeApp(firebaseOptions, appName);
    }

    // Initialize Web Firebase App Check only when a genuine Web reCAPTCHA Enterprise key (not Android's) or Debug Token is set
    if (!appCheckAttempted && typeof window !== 'undefined') {
      appCheckAttempted = true;
      try {
        const runtimeDebugToken = (config.appCheckDebugToken || '').trim();
        const envDebugToken = String(import.meta.env.VITE_FIREBASE_APPCHECK_DEBUG_TOKEN || '').trim();
        const debugToken = runtimeDebugToken || envDebugToken;
        if (debugToken) {
          (self as unknown as Record<string, unknown>).FIREBASE_APPCHECK_DEBUG_TOKEN =
            debugToken === 'true' ? true : debugToken;
        }
        const rawKey = (config.recaptchaSiteKey || '').trim();
        const siteKey = rawKey && rawKey !== ANDROID_RECAPTCHA_SITE_KEY ? rawKey : '';
        if (siteKey) {
          cachedAppCheck = initializeAppCheck(cachedApp, {
            provider: new ReCaptchaEnterpriseProvider(siteKey),
            isTokenAutoRefreshEnabled: true,
          });
        }
      } catch (acErr) {
        console.warn('[Kalpe App Check] Non-fatal init warning:', acErr);
        cachedAppCheck = null;
      }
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
            ignoreUndefinedProperties: true,
            localCache: persistentLocalCache({
              tabManager: persistentMultipleTabManager(),
            }),
          },
          config.databaseId
        );
      } catch {
        try {
          cachedDb = initializeFirestore(
            cachedApp,
            { ignoreUndefinedProperties: true },
            config.databaseId
          );
        } catch {
          cachedDb = getFirestore(cachedApp, config.databaseId);
        }
      }
    }

    if (!cachedFunctions) {
      cachedFunctions = getFunctions(cachedApp, KALPE_FUNCTIONS_REGION);
    }

    if (!cachedStorage) {
      cachedStorage = getStorage(cachedApp);
    }

    return {
      app: cachedApp,
      auth: cachedAuth,
      db: cachedDb,
      functions: cachedFunctions,
      storage: cachedStorage,
      appCheck: cachedAppCheck,
      config,
    };
  } catch (err) {
    console.error('[Kalpe Firebase] Initialization failed:', err);
    cachedApp = null;
    cachedAuth = null;
    cachedDb = null;
    cachedFunctions = null;
    cachedStorage = null;
    return null;
  }
}

export async function isCurrentUserSuperAdmin(): Promise<boolean> {
  const fb = getKalpeFirebase();
  const user = fb?.auth.currentUser;
  if (!user) return false;
  try {
    const token = await user.getIdTokenResult();
    return token.claims?.kalpeSuperAdmin === true;
  } catch {
    return false;
  }
}

export function isIosStandalonePwa(): boolean {
  const ua = window.navigator.userAgent;
  const isIos = /iPad|iPhone|iPod/.test(ua);
  const isStandalone =
    window.matchMedia('(display-mode: standalone)').matches ||
    Boolean((window.navigator as unknown as { standalone?: boolean }).standalone);
  return isIos && isStandalone;
}

export function formatFirebaseAuthError(err: unknown): string {
  const rawCode = (err as { code?: string })?.code || '';
  const rawMsg = err instanceof Error ? err.message : String(err || '');

  if (rawCode === 'auth/popup-closed-by-user' || rawCode === 'auth/cancelled-popup-request') {
    return 'Se cerró la ventana de Google antes de terminar. Pulsa «Continuar con Google» para intentar de nuevo.';
  }
  if (rawCode === 'auth/network-request-failed') {
    return 'Sin conexión a internet. Verifica tu red e intenta iniciar sesión nuevamente.';
  }
  if (rawCode === 'auth/unauthorized-domain') {
    const host =
      typeof window !== 'undefined' && window.location?.hostname
        ? window.location.hostname
        : 'localhost';
    return `El dominio «${host}» no está autorizado todavía. Agrégalo una sola vez en Firebase Console → Authentication → Settings → Authorized domains → Add domain («${host}»).`;
  }
  if (
    rawCode === 'auth/api-key-not-valid' ||
    rawMsg.includes('API_KEY_HTTP_REFERRER_BLOCKED') ||
    rawMsg.includes('API_KEY_INVALID') ||
    rawMsg.includes('Requests from referer')
  ) {
    return 'La clave de Firebase está restringida solo para Android. Agrega la clave Web (VITE_FIREBASE_API_KEY) en GitHub Secrets.';
  }
  if (rawCode === 'auth/operation-not-allowed') {
    return 'El acceso con Google está desactivado en Firebase Console → Authentication → Sign-in method.';
  }
  if (rawCode === 'auth/user-disabled') {
    return 'Esta cuenta de Google fue deshabilitada por el administrador.';
  }
  return rawMsg || 'No se pudo iniciar sesión con Google.';
}

export async function signInWithGoogleKalpe(): Promise<void> {
  const fb = getKalpeFirebase();
  if (!fb) {
    throw new Error('Falta configurar la conexión de Firebase para este equipo.');
  }
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  if (isIosStandalonePwa()) {
    try {
      await signInWithRedirect(fb.auth, provider);
      return;
    } catch (err: unknown) {
      throw new Error(formatFirebaseAuthError(err));
    }
  }

  try {
    await signInWithPopup(fb.auth, provider);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code || '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      try {
        await signInWithRedirect(fb.auth, provider);
        return;
      } catch (redirectErr: unknown) {
        throw new Error(formatFirebaseAuthError(redirectErr));
      }
    }
    throw new Error(formatFirebaseAuthError(err));
  }
}

export async function signOutKalpe(): Promise<void> {
  const fb = getKalpeFirebase();
  if (!fb) return;
  await firebaseSignOut(fb.auth);
}
