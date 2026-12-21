import { httpsCallable } from 'firebase/functions';
import { doc, getDoc, type Firestore } from 'firebase/firestore';
import { getDownloadURL, ref, uploadBytes } from 'firebase/storage';
import { getKalpeFirebase } from './firebase';

export type AtomicCorrelativeDocType =
  | 'DELIVERY_NOTE'
  | 'RETURN_NOTE'
  | 'PURCHASE_REQUEST'
  | 'VENDOR_INVOICE'
  | 'CLIENT_INVOICE'
  | 'MARKET_RFQ'
  | 'MARKET_ORDER'
  | 'TRANSPORT_TRIP';

export interface PlatformOverviewVendor {
  id: string;
  companyName: string;
  rif: string;
  verifiedStatus: string;
  trustScore: number;
  planTier: string;
  completedOrdersCount: number;
}

export interface PlatformOverviewWorkspace {
  id: string;
  name: string;
  ownerName: string;
  memberCount: number;
  planTier: string;
  active: boolean;
}

export interface PlatformOverviewData {
  totalVendors: number;
  pendingVendors: number;
  verifiedVendors: number;
  totalWorkspaces: number;
  totalMarketOrders: number;
  bcvRate: number;
  bcvUpdatedDate: string;
  vendors: PlatformOverviewVendor[];
  workspaces: PlatformOverviewWorkspace[];
}

export interface OfficialBcvRateResult {
  rate: number;
  effectiveDate: string;
  source: string;
}

/**
 * Calls server-side atomic correlative generator (`getNextAtomicCorrelative` Cloud Function Gen 2)
 * so PC/Web/iOS and Android APK never collide on document numbers.
 */
export async function getNextAtomicCorrelativeCloud(
  workspaceId: string,
  docType: AtomicCorrelativeDocType,
  prefix?: string
): Promise<{ seq: number; code: string; docType: string } | null> {
  const fb = getKalpeFirebase();
  if (!fb) return null;
  try {
    const fn = httpsCallable<
      { workspaceId: string; docType: string; prefix?: string },
      { seq: number; code: string; docType: string }
    >(fb.functions, 'getNextAtomicCorrelative');
    const res = await fn({
      workspaceId,
      docType,
      prefix: (prefix || '').replace(/[^A-Za-z0-9]/g, '').toUpperCase().slice(0, 8),
    });
    if (res.data?.code) return res.data;
    return null;
  } catch {
    return null;
  }
}

export async function adminGetPlatformOverviewCloud(): Promise<PlatformOverviewData> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const fn = httpsCallable<Record<string, never>, PlatformOverviewData>(
    fb.functions,
    'adminGetPlatformOverview'
  );
  const res = await fn({});
  return res.data;
}

export async function adminVerifyVendorCloud(
  vendorId: string,
  status: 'PENDIENTE' | 'VERIFICADO' | 'SUSPENDIDO',
  reason = ''
): Promise<{ ok: boolean; verifiedStatus: string; trustScore: number }> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const fn = httpsCallable<
    { vendorId: string; status: string; reason: string },
    { ok: boolean; verifiedStatus: string; trustScore: number }
  >(fb.functions, 'adminVerifyVendor');
  const res = await fn({ vendorId, status, reason });
  return res.data;
}

export async function adminSetWorkspacePlanCloud(
  targetId: string,
  targetType: 'WORKSPACE' | 'VENDOR',
  planTier: 'FREE' | 'PRO' | 'ENTERPRISE',
  notes = ''
): Promise<{ ok: boolean; planTier: string }> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const fn = httpsCallable<
    { targetId: string; targetType: string; planTier: string; notes: string },
    { ok: boolean; planTier: string }
  >(fb.functions, 'adminSetWorkspacePlan');
  const res = await fn({ targetId, targetType, planTier, notes });
  return res.data;
}

export async function deleteUserAccountDataCloud(
  confirmation: string
): Promise<{ ok: boolean; purgedDocs: number }> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const fn = httpsCallable<{ confirmation: string }, { ok: boolean; purgedDocs: number }>(
    fb.functions,
    'deleteUserAccountData'
  );
  const res = await fn({ confirmation: confirmation.trim().toUpperCase() });
  return res.data;
}

/**
 * Uploads image or PDF (<= 5 MB) to Firebase Storage matching `storage.rules`:
 * - Workspace media: `workspaces/{workspaceId}/{folder}/{ts}_{name}`
 * - Personal media: `users/{uid}/{folder}/{ts}_{name}`
 * - Market media: `market/{vendorId}/{folder}/{ts}_{name}` (<= 3 MB, images only)
 */
export async function uploadKalpeMediaToStorage(params: {
  file: File;
  scope: 'workspace' | 'user' | 'market';
  scopeId: string;
  folder: string;
}): Promise<string> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase Storage no disponible.');
  const maxBytes = params.scope === 'market' ? 3 * 1024 * 1024 : 5 * 1024 * 1024;
  if (params.file.size > maxBytes) {
    throw new Error(
      `El archivo supera el límite permitido (${params.scope === 'market' ? '3 MB' : '5 MB'}).`
    );
  }
  const safeName = params.file.name.replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 60);
  const prefix =
    params.scope === 'workspace'
      ? `workspaces/${params.scopeId}`
      : params.scope === 'market'
        ? `market/${params.scopeId}`
        : `users/${params.scopeId}`;
  const path = `${prefix}/${params.folder}/${Date.now()}_${safeName}`;
  const storageRef = ref(fb.storage, path);
  await uploadBytes(storageRef, params.file, {
    contentType: params.file.type || 'application/octet-stream',
  });
  return getDownloadURL(storageRef);
}

/**
 * Fetches official BCV exchange rate mirroring Android `BcvRateSyncService`:
 * 1) Firestore `platform_config/bcv_rate` (populated by `syncDailyBcvRate` Cloud Function)
 * 2) Direct fallback `ve.dolarapi.com`
 * 3) Secondary fallback `pydolarve.org`
 */
export async function fetchOfficialBcvRate(db: Firestore): Promise<OfficialBcvRateResult> {
  // 1. Try Firestore platform_config/bcv_rate first
  try {
    const snap = await getDoc(doc(db, 'platform_config', 'bcv_rate'));
    if (snap.exists()) {
      const rate = Number(snap.get('rate') ?? 0);
      if (Number.isFinite(rate) && rate >= 1 && rate <= 100000) {
        return {
          rate: Math.round(rate * 10000) / 10000,
          effectiveDate: String(snap.get('effectiveDate') ?? new Date().toISOString().slice(0, 10)),
          source: `BCV Cloud (${String(snap.get('source') ?? 'oficial')})`,
        };
      }
    }
  } catch {
    // Fallback to public APIs
  }

  // 2. Primary public BCV endpoint
  try {
    const res = await fetch('https://ve.dolarapi.com/v1/dolares/oficial');
    if (res.ok) {
      const json = (await res.json()) as { promedio?: number; fechaActualizacion?: string };
      if (typeof json.promedio === 'number' && json.promedio >= 1 && json.promedio <= 100000) {
        return {
          rate: Math.round(json.promedio * 10000) / 10000,
          effectiveDate: (json.fechaActualizacion || new Date().toISOString()).slice(0, 10),
          source: 'BCV Oficial (DolarAPI)',
        };
      }
    }
  } catch {
    // Try secondary fallback
  }

  // 3. Secondary public BCV endpoint
  try {
    const res = await fetch('https://pydolarve.org/api/v1/dollar?page=bcv');
    if (res.ok) {
      const json = (await res.json()) as { monitors?: { usd?: { price?: number; last_update?: string } } };
      const price = json.monitors?.usd?.price;
      if (typeof price === 'number' && price >= 1 && price <= 100000) {
        return {
          rate: Math.round(price * 10000) / 10000,
          effectiveDate: new Date().toISOString().slice(0, 10),
          source: 'BCV Oficial (PyDolarVE)',
        };
      }
    }
  } catch {
    // Handled below
  }

  throw new Error('No se pudo consultar la tasa oficial BCV en este momento. Puedes ingresarla manualmente.');
}
