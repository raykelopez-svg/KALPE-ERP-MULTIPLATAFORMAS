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
  | 'TRANSPORT_TRIP'
  | 'WAREHOUSE_TRANSFER'
  | 'PRODUCTION_ORDER'
  | 'SALES_ORDER'
  | 'DISPATCH_LOAD'
  | 'POS_SHIFT'
  | 'POS_ORDER';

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

const ALLOWED_IMAGE_MIME_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp']);

/**
 * Validates allowed image MIME (rejecting SVG/HTML/arbitrary binaries) and resizes/compresses
 * images > 1600px or above maxBytes via HTML5 Canvas before Storage upload.
 */
export async function prepareUploadImage(
  file: File,
  maxBytes: number = 5 * 1024 * 1024
): Promise<{ blob: Blob; contentType: string }> {
  const mime = (file.type || '').toLowerCase();
  if (!ALLOWED_IMAGE_MIME_TYPES.has(mime)) {
    throw new Error('Formato de imagen no permitido. Usa JPG, PNG o WebP (SVG bloqueado por seguridad).');
  }
  if (typeof document === 'undefined' || typeof Image === 'undefined') {
    if (file.size > maxBytes) {
      throw new Error(`La imagen supera el límite permitido (${Math.round(maxBytes / (1024 * 1024))} MB).`);
    }
    return { blob: file, contentType: mime };
  }

  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('No se pudo procesar la imagen seleccionada.'));
      el.src = objectUrl;
    });

    const maxDim = 1600;
    const needsResize = img.width > maxDim || img.height > maxDim;
    if (!needsResize && file.size <= maxBytes) {
      return { blob: file, contentType: mime };
    }

    const scale = needsResize ? Math.min(maxDim / img.width, maxDim / img.height) : 1;
    const targetW = Math.max(1, Math.round(img.width * scale));
    const targetH = Math.max(1, Math.round(img.height * scale));
    const canvas = document.createElement('canvas');
    canvas.width = targetW;
    canvas.height = targetH;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      if (file.size > maxBytes) {
        throw new Error(`La imagen supera el límite permitido (${Math.round(maxBytes / (1024 * 1024))} MB).`);
      }
      return { blob: file, contentType: mime };
    }
    ctx.drawImage(img, 0, 0, targetW, targetH);

    const outType = mime === 'image/webp' ? 'image/webp' : 'image/jpeg';
    const encode = (quality: number) =>
      new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, outType, quality));

    let outBlob = await encode(0.84);
    if (outBlob && outBlob.size > maxBytes) {
      outBlob = await encode(0.68);
    }
    if (!outBlob) {
      throw new Error('Error al comprimir la imagen.');
    }
    if (outBlob.size > maxBytes) {
      throw new Error(`La imagen comprimida aún supera el límite de ${Math.round(maxBytes / (1024 * 1024))} MB.`);
    }
    return { blob: outBlob, contentType: outType };
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

/**
 * Uploads image (JPEG/PNG/WebP, auto-resized <= 1600px) or PDF (<= 5 MB) to Firebase Storage matching `storage.rules`:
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
  const mime = (params.file.type || '').toLowerCase();
  const isPdf = mime === 'application/pdf' || (!mime && params.file.name.toLowerCase().endsWith('.pdf'));

  let uploadBody: Blob = params.file;
  let contentType = mime;

  if (isPdf) {
    if (params.scope === 'market') {
      throw new Error('Las imágenes de Kálpe Market solo aceptan JPG, PNG o WebP.');
    }
    if (params.file.size > maxBytes) {
      throw new Error('El PDF supera el límite permitido (5 MB).');
    }
    contentType = 'application/pdf';
  } else {
    const prepared = await prepareUploadImage(params.file, maxBytes);
    uploadBody = prepared.blob;
    contentType = prepared.contentType;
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
  await uploadBytes(storageRef, uploadBody, { contentType });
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
