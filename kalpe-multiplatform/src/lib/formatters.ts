import * as XLSX from 'xlsx';
import type {
  ClientInvoice,
  Company,
  CustomRoleDefinition,
  DeliveryNote,
  EppRecord,
  ErpModuleId,
  MachineryAsset,
  MachineryMovement,
  MachineryTechnician,
  MaintenanceTask,
  NoteTemplateConfig,
  NoteTemplateType,
  OperationSupervision,
  PayrollRecord,
  Product,
  PurchaseRequest,
  QuoteDraftDocument,
  SalesOpportunity,
  SharedWorkspace,
  SpecialService,
  TransportTrip,
  VendorInvoice,
  Worker,
  WorkerLoan,
  WorkspaceAccessRequest,
  WorkspaceInviteCode,
} from './types';
import { MODULE_CODE_MAP, NOTE_TEMPLATE_TYPES } from './types';

export function escapeHtml(value: unknown): string {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function formatUsd(amount: number): string {
  const safe = Number.isFinite(amount) ? amount : 0;
  return new Intl.NumberFormat('es-VE', {
    style: 'currency',
    currency: 'USD',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(safe);
}

export function formatBs(amountUsd: number, bcvRate: number): string {
  const safe = (Number.isFinite(amountUsd) ? amountUsd : 0) * (bcvRate > 0 ? bcvRate : 1);
  return `Bs. ${new Intl.NumberFormat('es-VE', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(safe)}`;
}

export function formatQty(qty: number): string {
  const safe = Number.isFinite(qty) ? qty : 0;
  return Number.isInteger(safe) ? String(safe) : safe.toFixed(2);
}

export function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

export function nowTimeHm(): string {
  const d = new Date();
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export function makeSafeId(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 10);
  const ts = Date.now().toString(36);
  return `${prefix}_${ts}_${rand}`.replace(/[^a-zA-Z0-9_-]/g, '');
}

export function normalizeSearch(value: unknown): string {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
}

export function formatTimestamp(value: unknown): string {
  if (!value) return '—';
  if (typeof value === 'object' && value !== null && 'toDate' in value) {
    const d = (value as { toDate: () => Date }).toDate();
    return d.toLocaleString('es-VE', {
      dateStyle: 'short',
      timeStyle: 'short',
    });
  }
  return String(value);
}

// ---------- CORPORATE BRANDING & LOGO ENCODER (1:1 ANDROID CompanyBrandHelper) ----------
const BRAND_PALETTE = [
  '#1B365D', // Deep Corporate Navy
  '#0D7A72', // Executive Teal
  '#1D4ED8', // Royal Cobalt
  '#6D28D9', // Deep Indigo
  '#B45309', // Warm Amber Bronze
  '#0F766E', // Ocean Jade
  '#9D174D', // Burgundy Wine
  '#334155', // Slate Graphite
];

export function getCompanyInitials(
  company?: Pick<Company, 'shortName' | 'name'> | null
): string {
  const raw = ((company?.shortName || '').trim() || (company?.name || '').trim())
    .replace(/[^A-Za-z0-9ÁÉÍÓÚÑáéíóúñ\s]/g, ' ')
    .trim();
  if (!raw) return 'EM';
  const stopWords = new Set(['CA', 'SA', 'SRL', 'DE', 'DEL', 'LA', 'EL', 'Y', 'LOS', 'LAS', 'COMPAÑIA', 'COMPANIA']);
  const allTokens = raw.split(/\s+/).map((t) => t.trim().toUpperCase()).filter(Boolean);
  const filtered = allTokens.filter((t) => !stopWords.has(t));
  const tokens = filtered.length > 0 ? filtered : allTokens;
  if (tokens.length >= 3) return `${tokens[0][0]}${tokens[1][0]}${tokens[2][0]}`;
  if (tokens.length === 2) return `${tokens[0][0]}${tokens[1][0]}`;
  const one = tokens[0] || 'EM';
  return one.slice(0, 2).padEnd(2, one[0] || 'M');
}

function javaStringHash(str: string): number {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return Math.abs(h);
}

export function getCompanyBrandColor(
  company?: Pick<Company, 'id' | 'shortName' | 'name'> | null
): string {
  if (!company) return '#1B365D';
  const seed = `${company.id || ''}|${company.shortName || ''}|${company.name || ''}`.toUpperCase();
  return BRAND_PALETTE[javaStringHash(seed) % BRAND_PALETTE.length];
}

export function stripBase64Prefix(raw?: string | null): string {
  const clean = (raw || '').trim();
  if (!clean) return '';
  const commaIdx = clean.indexOf(',');
  if (clean.startsWith('data:') && commaIdx !== -1) {
    return clean.slice(commaIdx + 1).trim();
  }
  return clean;
}

export function resolveCompanyLogoSrc(
  company?: Pick<Company, 'customLogoBase64'> | null
): string | null {
  const raw = (company?.customLogoBase64 || '').trim();
  if (!raw) return null;
  if (raw.startsWith('data:') || raw.startsWith('http://') || raw.startsWith('https://')) {
    return raw;
  }
  // Support raw base64 written by Android CompanyBrandHelper (JPEG / PNG / WEBP)
  if (raw.startsWith('iVBOR')) return `data:image/png;base64,${raw}`;
  if (raw.startsWith('UklGR')) return `data:image/webp;base64,${raw}`;
  return `data:image/jpeg;base64,${raw}`;
}

/**
 * Mirrors Android CompanyBrandHelper.encodeUriToLogoBase64:
 * trims excessive white margins, centers into a crisp 512x512 square white canvas,
 * and returns a raw JPEG Base64 string (NO data: prefix) for 1:1 Android/Web Firestore sync.
 */
export async function encodeImageFileToLogoBase64(file: File, targetSize = 512): Promise<string> {
  const dataUrl = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('No se pudo leer el archivo de imagen.'));
    reader.readAsDataURL(file);
  });

  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = () => reject(new Error('Formato de imagen inválido.'));
    el.src = dataUrl;
  });

  const srcW = Math.max(1, img.naturalWidth || img.width);
  const srcH = Math.max(1, img.naturalHeight || img.height);

  // Sample onto temporary canvas to detect non-white bounding box
  const maxSample = 1024;
  const sampleScale = Math.min(1, maxSample / Math.max(srcW, srcH));
  const tmpW = Math.max(1, Math.round(srcW * sampleScale));
  const tmpH = Math.max(1, Math.round(srcH * sampleScale));
  const tmpCanvas = document.createElement('canvas');
  tmpCanvas.width = tmpW;
  tmpCanvas.height = tmpH;
  const tmpCtx = tmpCanvas.getContext('2d');
  if (!tmpCtx) throw new Error('Canvas no disponible en este navegador.');
  tmpCtx.fillStyle = '#FFFFFF';
  tmpCtx.fillRect(0, 0, tmpW, tmpH);
  tmpCtx.drawImage(img, 0, 0, tmpW, tmpH);

  let cropLeft = 0;
  let cropTop = 0;
  let cropW = tmpW;
  let cropH = tmpH;

  if (tmpW > 4 && tmpH > 4) {
    const pixels = tmpCtx.getImageData(0, 0, tmpW, tmpH).data;
    let top = tmpH;
    let bottom = -1;
    let left = tmpW;
    let right = -1;
    for (let y = 0; y < tmpH; y++) {
      for (let x = 0; x < tmpW; x++) {
        const idx = (y * tmpW + x) * 4;
        const r = pixels[idx];
        const g = pixels[idx + 1];
        const b = pixels[idx + 2];
        const a = pixels[idx + 3];
        if (a > 20 && (r < 245 || g < 245 || b < 245)) {
          if (y < top) top = y;
          if (y > bottom) bottom = y;
          if (x < left) left = x;
          if (x > right) right = x;
        }
      }
    }
    if (bottom > top && right > left) {
      const pad = 4;
      cropLeft = Math.max(0, left - pad);
      cropTop = Math.max(0, top - pad);
      cropW = Math.max(1, Math.min(tmpW - 1, right + pad) - cropLeft + 1);
      cropH = Math.max(1, Math.min(tmpH - 1, bottom + pad) - cropTop + 1);
    }
  }

  const outSize = Math.max(256, Math.min(512, targetSize));
  const innerMax = Math.max(180, outSize - 32);
  const scale = Math.min(innerMax / cropW, innerMax / cropH);
  const drawW = Math.max(1, Math.round(cropW * scale));
  const drawH = Math.max(1, Math.round(cropH * scale));
  const drawLeft = Math.round((outSize - drawW) / 2);
  const drawTop = Math.round((outSize - drawH) / 2);

  const outCanvas = document.createElement('canvas');
  outCanvas.width = outSize;
  outCanvas.height = outSize;
  const outCtx = outCanvas.getContext('2d');
  if (!outCtx) throw new Error('Canvas no disponible.');
  outCtx.fillStyle = '#FFFFFF';
  outCtx.fillRect(0, 0, outSize, outSize);
  outCtx.imageSmoothingEnabled = true;
  outCtx.imageSmoothingQuality = 'high';
  outCtx.drawImage(tmpCanvas, cropLeft, cropTop, cropW, cropH, drawLeft, drawTop, drawW, drawH);

  // Compress strictly below 220,000 raw base64 chars to comply with firestore.rules (250,000 max)
  const sizeSteps = [outSize, 384, 300, 256];
  const qualitySteps = [0.84, 0.72, 0.58];
  for (const dim of sizeSteps) {
    const c = document.createElement('canvas');
    c.width = dim;
    c.height = dim;
    const ctx = c.getContext('2d');
    if (!ctx) continue;
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, dim, dim);
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    const pad = Math.max(8, Math.round(dim * 0.06));
    const maxInner = dim - pad * 2;
    const sc = Math.min(maxInner / cropW, maxInner / cropH);
    const dw = Math.max(1, Math.round(cropW * sc));
    const dh = Math.max(1, Math.round(cropH * sc));
    ctx.drawImage(tmpCanvas, cropLeft, cropTop, cropW, cropH, Math.round((dim - dw) / 2), Math.round((dim - dh) / 2), dw, dh);
    for (const q of qualitySteps) {
      const b64 = stripBase64Prefix(c.toDataURL('image/jpeg', q));
      if (b64.length <= 220_000) return b64;
    }
  }
  const outUrl = outCanvas.toDataURL('image/jpeg', 0.55);
  return stripBase64Prefix(outUrl).slice(0, 220_000);
}

// ---------- SHARED WORKSPACE ROLE & PERMISSIONS HELPERS (MAP OR ARRAY SAFE) ----------
export function resolveCustomRolesList(ws?: SharedWorkspace | null): CustomRoleDefinition[] {
  const raw = ws?.customRoles;
  if (!raw) return [];
  if (Array.isArray(raw)) {
    return raw.filter((r) => r && r.code && r.label);
  }
  if (typeof raw === 'object') {
    return Object.values(raw).filter((r): r is CustomRoleDefinition => Boolean(r && r.code && r.label));
  }
  return [];
}

export function resolveRoleLabel(ws: SharedWorkspace | null | undefined, roleCode: string): string {
  const clean = (roleCode || '').trim().toUpperCase();
  const custom = resolveCustomRolesList(ws).find((r) => r.code.toUpperCase() === clean);
  if (custom?.label) return custom.label;
  const map: Record<string, string> = {
    GERENCIA: 'Gerencia General',
    ADMINISTRACION: 'Administración y Finanzas',
    COMPRAS: 'Compras y Cotizaciones',
    ALMACEN: 'Almacén e Inventario',
    OPERACIONES: 'Operaciones y Líderes',
    MANTENIMIENTO: 'Maquinaria y Mantenimiento',
    TRANSPORTE: 'Transporte y Flota',
    RRHH: 'RRHH, Nómina y Selección',
    VENTAS: 'Ventas y Licitaciones',
    PRODUCCION: 'Producción y Planta',
    CALIDAD: 'Control de Calidad QA',
    CAJERO: 'Cajero / Mostrador POS',
    MESERO: 'Mesero / Comandas Salón',
  };
  return map[clean] || roleCode || 'Almacén';
}

export const BUILTIN_ROLE_DEFAULT_MODULE_CODES: Record<string, string[]> = {
  GERENCIA: Object.values(MODULE_CODE_MAP),
  ADMINISTRACION: ['DASHBOARD', 'FINANCE', 'PURCHASES', 'NOTES', 'CATALOGS', 'HR_PAYROLL', 'SALES', 'NOTE_EDITOR', 'TEAM_AUDIT', 'DISTRIBUTION_DSD', 'RETURNABLES_ASSETS', 'POS_HORECA'],
  COMPRAS: ['DASHBOARD', 'PURCHASES', 'CATALOGS', 'INVENTORY', 'FINANCE', 'WAREHOUSES_BATCHES'],
  ALMACEN: ['DASHBOARD', 'CATALOGS', 'NOTES', 'TRANSPORT', 'GROUP_LOANS', 'INVENTORY', 'PURCHASES', 'WAREHOUSES_BATCHES', 'RETURNABLES_ASSETS'],
  OPERACIONES: ['DASHBOARD', 'OPERATIONS', 'EPP', 'MACHINERY', 'NOTES', 'TRANSPORT', 'RECEPTION', 'DISTRIBUTION_DSD'],
  MANTENIMIENTO: ['DASHBOARD', 'MACHINERY', 'OPERATIONS', 'EPP', 'INVENTORY', 'RETURNABLES_ASSETS'],
  TRANSPORTE: ['DASHBOARD', 'TRANSPORT', 'NOTES', 'MACHINERY', 'DISTRIBUTION_DSD', 'RETURNABLES_ASSETS'],
  RRHH: ['DASHBOARD', 'HR_PAYROLL', 'EPP', 'GROUP_LOANS', 'RECEPTION'],
  VENTAS: ['DASHBOARD', 'SALES', 'NOTES', 'CATALOGS', 'PURCHASES', 'NOTE_EDITOR', 'DISTRIBUTION_DSD', 'RETURNABLES_ASSETS', 'POS_HORECA'],
  PRODUCCION: ['DASHBOARD', 'CATALOGS', 'INVENTORY', 'WAREHOUSES_BATCHES', 'MANUFACTURING', 'MACHINERY', 'PURCHASES'],
  CALIDAD: ['DASHBOARD', 'CATALOGS', 'INVENTORY', 'WAREHOUSES_BATCHES', 'MANUFACTURING', 'OPERATIONS'],
  CAJERO: ['DASHBOARD', 'POS_HORECA'],
  MESERO: ['DASHBOARD', 'POS_HORECA'],
};

export function getAllowedModuleCodesForRole(
  ws: SharedWorkspace | null | undefined,
  roleCode: string
): Set<string> {
  const clean = (roleCode || 'GERENCIA').trim().toUpperCase();
  if (clean === 'GERENCIA') return new Set([...Object.values(MODULE_CODE_MAP), 'DASHBOARD']);
  const custom = resolveCustomRolesList(ws).find((r) => r.code.toUpperCase() === clean);
  if (custom) {
    return new Set([...(custom.allowedModules || []), 'DASHBOARD']);
  }
  const configured = ws?.rolePermissions?.[clean];
  if (Array.isArray(configured) && configured.length > 0) {
    return new Set([...configured, 'DASHBOARD']);
  }
  return new Set([...(BUILTIN_ROLE_DEFAULT_MODULE_CODES[clean] || Object.values(MODULE_CODE_MAP)), 'DASHBOARD']);
}

export function isModuleIdAllowed(
  moduleId: ErpModuleId,
  allowedCodes: Set<string>
): boolean {
  if (moduleId === 'dashboard') return true;
  return allowedCodes.has(MODULE_CODE_MAP[moduleId]);
}

// ---------- SECURITY HELPERS (MATCHING ANDROID ProjectSecurityHelper) ----------
export function normalizeUsername(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9._-]/g, '');
}

export function isValidUsername(raw: string): boolean {
  const trimmed = raw.trim().toLowerCase();
  const normalized = normalizeUsername(raw);
  return normalized.length >= 3 && normalized.length <= 32 && normalized === trimmed;
}

export function generateSaltHex(byteLength = 12): string {
  const arr = new Uint8Array(byteLength);
  if (typeof crypto !== 'undefined' && crypto.getRandomValues) {
    crypto.getRandomValues(arr);
  } else {
    for (let i = 0; i < arr.length; i++) arr[i] = Math.floor(Math.random() * 256);
  }
  return Array.from(arr)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export async function sha256Hex(text: string): Promise<string> {
  const data = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export async function hashMemberPasswordSha256(salt: string, rawPassword: string): Promise<string> {
  const payload = `${salt.trim()}|NEXUSERP_MEMBER_V1|${rawPassword.trim()}`;
  return sha256Hex(payload);
}

export async function hashWorkspacePinSha256(workspaceId: string, rawPin: string): Promise<string> {
  const input = `${workspaceId.trim()}|NEXUSERP_PIN_V3|${rawPin.trim()}`;
  return sha256Hex(input);
}

// ---------- GEO & MAPS HELPERS ----------
function requestGeoOnce(options: PositionOptions): Promise<{ lat: number; lng: number }> {
  return new Promise((resolve, reject) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      reject(new Error('Geolocalización no disponible.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        resolve({
          lat: Number(pos.coords.latitude.toFixed(6)),
          lng: Number(pos.coords.longitude.toFixed(6)),
        });
      },
      (err) => reject(err),
      options
    );
  });
}

async function fetchApproxIpPosition(timeoutMs = 4500): Promise<{ lat: number; lng: number } | null> {
  const endpoints = [
    { url: 'https://ipwho.is/', parse: (d: Record<string, unknown>) => ({ lat: Number(d.latitude), lng: Number(d.longitude) }) },
    { url: 'https://ipapi.co/json/', parse: (d: Record<string, unknown>) => ({ lat: Number(d.latitude), lng: Number(d.longitude) }) },
  ];
  for (const ep of endpoints) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const res = await fetch(ep.url, { signal: controller.signal });
      clearTimeout(timer);
      if (!res.ok) continue;
      const data = (await res.json()) as Record<string, unknown>;
      const parsed = ep.parse(data);
      if (
        Number.isFinite(parsed.lat) &&
        Number.isFinite(parsed.lng) &&
        (parsed.lat !== 0 || parsed.lng !== 0) &&
        parsed.lat >= -90 &&
        parsed.lat <= 90 &&
        parsed.lng >= -180 &&
        parsed.lng <= 180
      ) {
        return {
          lat: Number(parsed.lat.toFixed(6)),
          lng: Number(parsed.lng.toFixed(6)),
        };
      }
    } catch {
      clearTimeout(timer);
    }
  }
  return null;
}

export function openExternalLink(url: string): void {
  const clean = (url || '').trim();
  if (!clean) return;
  if (typeof window !== 'undefined' && window.kalpeDesktop?.openExternal) {
    void window.kalpeDesktop.openExternal(clean);
    return;
  }
  window.open(clean, '_blank', 'noopener,noreferrer');
}

export function sanitizeDialPhone(raw: string): string {
  const cleaned = (raw || '').replace(/[^\d+]/g, '');
  if (!cleaned) return '';
  if (cleaned.startsWith('+')) return cleaned;
  if (cleaned.startsWith('00')) return `+${cleaned.slice(2)}`;
  if (cleaned.startsWith('0') && cleaned.length === 11) return `+58${cleaned.slice(1)}`;
  return cleaned;
}

export function dialPhoneNumber(rawPhone: string): void {
  const phone = sanitizeDialPhone(rawPhone);
  if (!phone) return;
  openExternalLink(`tel:${phone}`);
}

export function sendSmsMessage(rawPhone: string, body = ''): void {
  const phone = sanitizeDialPhone(rawPhone);
  if (!phone) return;
  const suffix = body.trim() ? `?body=${encodeURIComponent(body.trim())}` : '';
  openExternalLink(`sms:${phone}${suffix}`);
}

export function openWhatsAppChat(rawPhone: string, text = ''): void {
  const digits = sanitizeDialPhone(rawPhone).replace(/[^\d]/g, '');
  if (!digits) return;
  const query = text.trim() ? `?text=${encodeURIComponent(text.trim())}` : '';
  openExternalLink(`https://wa.me/${digits}${query}`);
}

export function showNativeNotification(title: string, body: string): void {
  if (typeof window === 'undefined') return;
  if (window.kalpeDesktop?.showNotification) {
    void window.kalpeDesktop.showNotification(title, body);
    return;
  }
  if ('Notification' in window) {
    if (Notification.permission === 'granted') {
      new Notification(title, { body });
    } else if (Notification.permission !== 'denied') {
      void Notification.requestPermission().then((perm) => {
        if (perm === 'granted') new Notification(title, { body });
      });
    }
  }
}

export async function getCurrentBrowserPosition(
  timeoutMs = 7000,
  fallbackCoords?: { lat?: number; lng?: number } | null
): Promise<{ lat: number; lng: number; source?: 'GPS' | 'NETWORK' | 'FALLBACK' }> {
  try {
    const pos = await requestGeoOnce({
      enableHighAccuracy: true,
      timeout: Math.min(timeoutMs, 5500),
      maximumAge: 30000,
    });
    return { ...pos, source: 'GPS' };
  } catch {
    try {
      const pos = await requestGeoOnce({
        enableHighAccuracy: false,
        timeout: 4000,
        maximumAge: 120000,
      });
      return { ...pos, source: 'GPS' };
    } catch {
      if (typeof window !== 'undefined' && window.kalpeDesktop?.getApproxLocation) {
        try {
          const deskPos = await window.kalpeDesktop.getApproxLocation();
          if (deskPos && typeof deskPos.lat === 'number' && typeof deskPos.lng === 'number' && Number.isFinite(deskPos.lat) && Number.isFinite(deskPos.lng)) {
            return { lat: deskPos.lat, lng: deskPos.lng, source: 'NETWORK' };
          }
        } catch {
          // Continue
        }
      }
      const ipPos = await fetchApproxIpPosition(4500);
      if (ipPos) {
        return { ...ipPos, source: 'NETWORK' };
      }
      if (
        fallbackCoords &&
        typeof fallbackCoords.lat === 'number' &&
        typeof fallbackCoords.lng === 'number' &&
        Number.isFinite(fallbackCoords.lat) &&
        Number.isFinite(fallbackCoords.lng) &&
        (fallbackCoords.lat !== 0 || fallbackCoords.lng !== 0)
      ) {
        return {
          lat: Number(fallbackCoords.lat.toFixed(6)),
          lng: Number(fallbackCoords.lng.toFixed(6)),
          source: 'FALLBACK',
        };
      }
      throw new Error(
        'Windows no devolvió señal GPS automática. Verifica Privacidad → Ubicación en Windows, haz clic en el mapa o pega un enlace de Google Maps.'
      );
    }
  }
}

export function distanceKmHaversine(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const R = 6371;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLng = ((lng2 - lng1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos((lat1 * Math.PI) / 180) *
      Math.cos((lat2 * Math.PI) / 180) *
      Math.sin(dLng / 2) *
      Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return Number((R * c).toFixed(2));
}

export function resolveGoogleMapsCoordsFromText(raw: string): { lat: number; lng: number } | null {
  const text = (raw || '').trim();
  if (!text) return null;
  const patterns = [
    /!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)/,
    /@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /[?&](?:q|ll|destination|origin|center)=(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /\/search\/(-?\d+(?:\.\d+)?),\+?(-?\d+(?:\.\d+)?)/,
    /^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*$/,
  ];
  for (const re of patterns) {
    const m = text.match(re);
    if (m) {
      const lat = Number(m[1]);
      const lng = Number(m[2]);
      if (Number.isFinite(lat) && Number.isFinite(lng) && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180) {
        return { lat: Number(lat.toFixed(6)), lng: Number(lng.toFixed(6)) };
      }
    }
  }
  return null;
}

export async function resolveGoogleMapsLinkAsync(
  rawInput: string
): Promise<{ lat: number | null; lng: number | null; finalUrl: string; resolvedFromShortLink: boolean }> {
  const input = (rawInput || '').trim();
  if (!input) return { lat: null, lng: null, finalUrl: '', resolvedFromShortLink: false };
  const direct = resolveGoogleMapsCoordsFromText(input);
  if (direct) {
    return { lat: direct.lat, lng: direct.lng, finalUrl: input, resolvedFromShortLink: false };
  }
  if (/^https?:\/\//i.test(input) && typeof window !== 'undefined' && window.kalpeDesktop?.resolveMapsLink) {
    try {
      const res = await window.kalpeDesktop.resolveMapsLink(input);
      if (res && (res.lat !== null || res.finalUrl)) {
        return {
          lat: typeof res.lat === 'number' ? res.lat : null,
          lng: typeof res.lng === 'number' ? res.lng : null,
          finalUrl: res.finalUrl || input,
          resolvedFromShortLink: true,
        };
      }
    } catch {
      // Fallback below
    }
  }
  return { lat: null, lng: null, finalUrl: input, resolvedFromShortLink: false };
}

function cleanMapsTextWaypoint(raw?: string): string {
  const txt = (raw || '').trim();
  if (!txt) return '';
  if (/^https?:\/\//i.test(txt)) {
    const coords = resolveGoogleMapsCoordsFromText(txt);
    return coords ? `${coords.lat},${coords.lng}` : '';
  }
  return txt;
}

export function buildGoogleMapsDirectionsUrl(
  originLat: number,
  originLng: number,
  stops: Array<{ lat: number; lng: number; address?: string; name?: string; mapsUrl?: string }>
): string {
  const hasOrigin =
    Number.isFinite(originLat) &&
    Number.isFinite(originLng) &&
    (originLat !== 0 || originLng !== 0);
  const originParam = hasOrigin ? `${originLat},${originLng}` : 'My+Location';

  const resolvedPoints = stops
    .map((s) => {
      const hasCoords = Number.isFinite(s.lat) && Number.isFinite(s.lng) && (s.lat !== 0 || s.lng !== 0);
      if (hasCoords) return `${s.lat},${s.lng}`;
      if (s.mapsUrl) {
        const fromLink = resolveGoogleMapsCoordsFromText(s.mapsUrl);
        if (fromLink) return `${fromLink.lat},${fromLink.lng}`;
      }
      const cleanAddr = cleanMapsTextWaypoint(s.address);
      if (cleanAddr) return encodeURIComponent(cleanAddr);
      const cleanName = cleanMapsTextWaypoint(s.name);
      if (cleanName) return encodeURIComponent(cleanName);
      return '';
    })
    .filter(Boolean);

  if (resolvedPoints.length === 0) {
    const directLink = stops.find((s) => s.mapsUrl && /^https?:\/\//i.test(s.mapsUrl.trim()))?.mapsUrl?.trim();
    if (directLink) return directLink;
    return 'https://www.google.com/maps/@?api=1&map_action=map';
  }
  const dest = resolvedPoints[resolvedPoints.length - 1];
  const waypoints = resolvedPoints.slice(0, -1).join('|');
  const base = `https://www.google.com/maps/dir/?api=1&origin=${originParam}&destination=${dest}&travelmode=driving`;
  return waypoints ? `${base}&waypoints=${waypoints}` : base;
}

// ---------- RUBRO & ISOLATION HELPERS ----------
export type ProductRubroKey =
  | 'UNIFORMES_EPP'
  | 'PRODUCTOS_LIMPIEZA'
  | 'MATERIALES_LIMPIEZA'
  | 'MAQUINARIA';

export function classifyProductRubro(p: Product): { key: ProductRubroKey; label: string } {
  const hay = normalizeSearch(`${p.category} ${p.sku} ${p.description} ${p.specs}`).toUpperCase();
  if (
    hay.includes('MAQUIN') ||
    hay.includes('PULIDORA') ||
    hay.includes('ASPIRADORA') ||
    hay.includes('HIDROJET') ||
    hay.includes('ABRILLANT') ||
    hay.includes('MAQ-')
  ) {
    return { key: 'MAQUINARIA', label: 'Maquinaria' };
  }
  if (
    hay.includes('UNIF') ||
    hay.includes('EPP') ||
    hay.includes('BOTA') ||
    hay.includes('CAMISA') ||
    hay.includes('PANTALON') ||
    hay.includes('GUANTE') ||
    hay.includes('CASCO') ||
    hay.includes('LENTE') ||
    hay.includes('MASCARI') ||
    hay.includes('CHALECO') ||
    hay.includes('SEGURIDAD')
  ) {
    return { key: 'UNIFORMES_EPP', label: 'Uniformes y EPP' };
  }
  if (
    hay.includes('QUIM') ||
    hay.includes('CLORO') ||
    hay.includes('DESINFEC') ||
    hay.includes('DETERG') ||
    hay.includes('JABON') ||
    hay.includes('CERA') ||
    hay.includes('AMBIENT') ||
    hay.includes('DESENGR') ||
    hay.includes('LIMPIADOR') ||
    hay.includes('QUI-')
  ) {
    return { key: 'PRODUCTOS_LIMPIEZA', label: 'Productos Limpieza' };
  }
  return { key: 'MATERIALES_LIMPIEZA', label: 'Materiales Limpieza' };
}

export function getCompanyScopedWorkers(
  allWorkers: Worker[],
  allLoans: WorkerLoan[],
  activeCompanyId: string
): Array<Worker & { isLoanedIn?: boolean; loanOriginCompany?: string }> {
  if (!activeCompanyId) return [];
  const own = allWorkers.filter((w) => w.companyId === activeCompanyId);
  const ownIds = new Set(own.map((w) => w.id));

  const activeInboundLoans = allLoans.filter(
    (loan) => loan.status === 'ACTIVO' && loan.borrowingCompanyId === activeCompanyId
  );

  const loanedWorkers: Array<Worker & { isLoanedIn?: boolean; loanOriginCompany?: string }> = [];
  for (const loan of activeInboundLoans) {
    if (ownIds.has(loan.workerId)) continue;
    const found = allWorkers.find((w) => w.id === loan.workerId);
    if (found) {
      loanedWorkers.push({
        ...found,
        isLoanedIn: true,
        loanOriginCompany: loan.hiringCompanyName || found.companyName,
      });
    }
  }

  return [...own, ...loanedWorkers];
}

export function companyCodeTag(company: Company): string {
  const short = company.shortName.trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
  return `[EMP:${short || company.id.slice(0, 6).toUpperCase()}]`;
}

export function belongsToCompanyInviteCode(
  code: WorkspaceInviteCode,
  company: Company | null
): boolean {
  if (!company) return false;
  if (code.companyId && code.companyId.trim().length > 0) {
    return code.companyId.trim() === company.id;
  }
  const tag = companyCodeTag(company);
  const shortUpper = company.shortName.trim().toUpperCase();
  const nameUpper = company.name.trim().toUpperCase();
  const labelUpper = (code.label || '').toUpperCase();
  const compNameUpper = (code.companyName || '').toUpperCase();
  const codeUpper = (code.code || '').toUpperCase();

  if (labelUpper.includes(tag)) return true;
  if (compNameUpper && (compNameUpper === nameUpper || compNameUpper === shortUpper)) return true;
  if (
    shortUpper.length >= 3 &&
    (codeUpper.startsWith(`${shortUpper}-`) ||
      new RegExp(`\\b${shortUpper.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\b`).test(labelUpper))
  ) {
    return true;
  }
  if (nameUpper.length >= 5 && labelUpper.includes(nameUpper)) return true;
  return false;
}

export function belongsToCompanyAccessRequest(
  req: WorkspaceAccessRequest,
  company: Company | null,
  inviteCodes: WorkspaceInviteCode[]
): boolean {
  if (!company) return false;
  if (req.companyId && req.companyId.trim().length > 0) {
    return req.companyId.trim() === company.id;
  }
  const matchingCodes = new Set(
    inviteCodes.filter((c) => belongsToCompanyInviteCode(c, company)).map((c) => c.code.toUpperCase())
  );
  if (req.inviteCode && matchingCodes.has(req.inviteCode.toUpperCase())) return true;
  return false;
}

// ---------- CSV & SENIAT EXPORTERS ----------
export function exportRowsToCsv(
  filename: string,
  headers: string[],
  rows: Array<Array<string | number>>
): void {
  const escapeCell = (cell: string | number): string => {
    const str = String(cell ?? '');
    if (str.includes(',') || str.includes('"') || str.includes('\n')) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  };
  const csv = [headers.map(escapeCell).join(','), ...rows.map((r) => r.map(escapeCell).join(','))].join('\n');
  downloadTextFile(filename, '\uFEFF' + csv, 'text/csv;charset=utf-8;');
}

type ExportFeedbackListener = (msg: string, tone: 'success' | 'error') => void;
const exportFeedbackListeners = new Set<ExportFeedbackListener>();

export function subscribeExportFeedback(listener: ExportFeedbackListener): () => void {
  exportFeedbackListeners.add(listener);
  return () => {
    exportFeedbackListeners.delete(listener);
  };
}

function emitExportFeedback(msg: string, tone: 'success' | 'error' = 'success'): void {
  exportFeedbackListeners.forEach((fn) => {
    try {
      fn(msg, tone);
    } catch {
      // ignore listener error
    }
  });
}

function uint8ToBase64(bytes: Uint8Array): string {
  const chunkSize = 0x8000;
  let binary = '';
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const sub = bytes.subarray(i, Math.min(i + chunkSize, bytes.length));
    binary += String.fromCharCode(...sub);
  }
  return btoa(binary);
}

export async function saveBinaryFile(
  filename: string,
  bytes: Uint8Array,
  mime = 'application/octet-stream',
  filterName = 'Archivo'
): Promise<{ ok: boolean; canceled?: boolean; filePath?: string }> {
  const desktopSave = typeof window !== 'undefined' ? window.kalpeDesktop?.saveFile : undefined;
  if (desktopSave) {
    try {
      const ext = filename.includes('.') ? filename.split('.').pop()?.toLowerCase() || '' : '';
      const res = await desktopSave({
        defaultFileName: filename,
        base64Data: uint8ToBase64(bytes),
        filters: ext ? [{ name: filterName, extensions: [ext] }] : undefined,
      });
      if (res?.ok && !res.canceled) {
        emitExportFeedback(`Archivo guardado: ${filename}`, 'success');
        return { ok: true, filePath: res.filePath };
      }
      if (res?.canceled) {
        emitExportFeedback('Guardado cancelado.', 'success');
        return { ok: false, canceled: true };
      }
    } catch {
      // fall through to browser download
    }
  }

  try {
    const copy = new Uint8Array(bytes.byteLength);
    copy.set(bytes);
    const blob = new Blob([copy.buffer], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.rel = 'noopener';
    a.style.position = 'fixed';
    a.style.left = '-9999px';
    a.style.top = '-9999px';
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      try {
        if (a.parentNode) a.parentNode.removeChild(a);
      } catch {
        // ignore
      }
      URL.revokeObjectURL(url);
    }, 10000);
    return { ok: true };
  } catch (err) {
    emitExportFeedback(
      err instanceof Error ? `No se pudo descargar ${filename}: ${err.message}` : `No se pudo descargar ${filename}.`,
      'error'
    );
    return { ok: false };
  }
}

export function downloadTextFile(filename: string, content: string, mime = 'text/plain;charset=utf-8;'): void {
  const bytes = new TextEncoder().encode(content);
  const filterName = filename.toLowerCase().endsWith('.csv')
    ? 'Archivo CSV'
    : filename.toLowerCase().endsWith('.txt')
      ? 'Archivo TXT'
      : 'Documento';
  void saveBinaryFile(filename, bytes, mime, filterName);
}

/**
 * Generates official SENIAT Tab-delimited IVA Withholding TXT file (Providencia 0049)
 */
export function exportSeniatRetencionTxt(
  company: Company | null,
  invoices: VendorInvoice[],
  periodYm: string,
  bcvRate: number
): void {
  const agentRif = (company?.rif || 'J000000000').replace(/[^A-Z0-9]/gi, '').toUpperCase();
  const cleanYm = periodYm.replace(/[^0-9]/g, '').slice(0, 6) || todayIso().slice(0, 7).replace('-', '');
  const lines = invoices
    .filter((i) => i.status !== 'ANULADA' && i.withholdingUsd > 0)
    .map((inv, idx) => {
      const vendorRif = (inv.supplierRif || 'J000000000').replace(/[^A-Z0-9]/gi, '').toUpperCase();
      const rate = inv.bcvRate > 0 ? inv.bcvRate : bcvRate;
      const totalBs = ((inv.subtotalUsd + inv.ivaUsd) * rate).toFixed(2);
      const baseBs = (inv.subtotalUsd * rate).toFixed(2);
      const retBs = (inv.withholdingUsd * rate).toFixed(2);
      const voucher = inv.withholdingVoucherNo || `${cleanYm}${String(idx + 1).padStart(8, '0')}`;
      return [
        agentRif,
        cleanYm,
        inv.issueDate || todayIso(),
        'C',
        '01',
        vendorRif,
        inv.invoiceNumber || '0',
        inv.controlNumber || '00-0',
        totalBs,
        baseBs,
        retBs,
        '0',
        voucher,
        '0.00',
        '16.00',
        '0',
      ].join('\t');
    });

  downloadTextFile(
    `SENIAT_IVA_${company?.shortName || 'KALPE'}_${cleanYm}.txt`,
    lines.join('\r\n')
  );
}

export function exportSeniatBooksCsv(
  type: 'COMPRA' | 'VENTA',
  company: Company | null,
  vendorInvoices: VendorInvoice[],
  clientInvoices: ClientInvoice[],
  bcvRate: number
): void {
  if (type === 'COMPRA') {
    const rows = vendorInvoices
      .filter((i) => i.status !== 'ANULADA')
      .map((i, idx) => {
        const rate = i.bcvRate > 0 ? i.bcvRate : bcvRate;
        return [
          idx + 1,
          i.issueDate,
          i.supplierRif,
          i.supplierName,
          i.invoiceNumber,
          i.controlNumber,
          i.withholdingVoucherNo || '—',
          i.subtotalUsd.toFixed(2),
          i.ivaUsd.toFixed(2),
          i.withholdingUsd.toFixed(2),
          (i.subtotalUsd * rate).toFixed(2),
          (i.ivaUsd * rate).toFixed(2),
          (i.withholdingUsd * rate).toFixed(2),
          i.status,
        ];
      });
    exportRowsToCsv(
      `Libro_Compras_${company?.shortName || 'Kalpe'}_${todayIso()}.csv`,
      [
        'N°',
        'Fecha',
        'RIF Proveedor',
        'Proveedor',
        'Factura',
        'Control',
        'Comprobante Ret.',
        'Base USD',
        'IVA USD',
        'Retenido USD',
        'Base Bs',
        'IVA Bs',
        'Retenido Bs',
        'Estado',
      ],
      rows
    );
  } else {
    const rows = clientInvoices
      .filter((i) => i.status !== 'ANULADA')
      .map((i, idx) => {
        const rate = i.bcvRate > 0 ? i.bcvRate : bcvRate;
        return [
          idx + 1,
          i.issueDate,
          i.clientRif || '—',
          i.clientName,
          i.invoiceNumber,
          i.controlNumber,
          i.subtotalUsd.toFixed(2),
          i.ivaUsd.toFixed(2),
          i.totalUsd.toFixed(2),
          (i.totalUsd * rate).toFixed(2),
          i.status,
        ];
      });
    exportRowsToCsv(
      `Libro_Ventas_${company?.shortName || 'Kalpe'}_${todayIso()}.csv`,
      ['N°', 'Fecha', 'RIF Cliente', 'Cliente', 'Factura', 'Control', 'Base USD', 'IVA USD', 'Total USD', 'Total Bs', 'Estado'],
      rows
    );
  }
}

// ---------- TEMPLATE RESOLUTION & PRINT ENGINE (ALL 12 TYPES) ----------
export function resolveTemplate(
  templates: NoteTemplateConfig[] | undefined,
  company: Company | null,
  type: NoteTemplateType
): NoteTemplateConfig {
  const found = (templates || []).find((t) => t.templateType === type);
  const meta = NOTE_TEMPLATE_TYPES.find((m) => m.code === type)!;
  return {
    id: found?.id || type,
    userId: found?.userId || '',
    companyId: found?.companyId || company?.id || '',
    templateType: type,
    customTitle: found?.customTitle || meta.defaultTitle,
    customSubtitle: found?.customSubtitle || '',
    headerNote: found?.headerNote || company?.pdfHeaderNote || '',
    introText:
      found?.introText ||
      (type === 'NOTA_ENTREGA' ? company?.pdfDeliveryIntro || '' : type === 'MAQUINARIA_TR_RT' ? company?.pdfMachineryIntro || '' : ''),
    legalClause: found?.legalClause || '',
    footerNote: found?.footerNote || company?.pdfFooterNote || '',
    signatureLeftLabel: found?.signatureLeftLabel || 'ENTREGADO POR',
    signatureCenterLabel: found?.signatureCenterLabel || 'TRANSPORTADO / SUPERVISADO POR',
    signatureRightLabel: found?.signatureRightLabel || 'RECIBIDO CONFORME',
    logoPosition: found?.logoPosition || 'LEFT',
    logoScale: found?.logoScale || 1.0,
    fontScale: found?.fontScale || 1.0,
    primaryColorHex: found?.primaryColorHex || '#1B365D',
    accentColorHex: found?.accentColorHex || '#0F766E',
    showPrices: found?.showPrices ?? true,
    showCodes: found?.showCodes ?? true,
    showSignatures: found?.showSignatures ?? true,
  };
}

export function wrapDocumentHtml(
  title: string,
  tpl: NoteTemplateConfig,
  company: Company | null,
  docCode: string,
  statusLabel: string,
  statusTone: 'teal' | 'red' | 'blue',
  metaPairs: Array<[string, string]>,
  bodyContentHtml: string,
  totalsHtml = '',
  signatureNames: [string, string, string] = ['', '', '']
): string {
  const primary = tpl.primaryColorHex || '#1B365D';
  const accent = tpl.accentColorHex || '#0F766E';
  const badgeBg = statusTone === 'red' ? '#FBEAEA' : statusTone === 'blue' ? '#EFF6FF' : '#E0F2EF';
  const badgeColor = statusTone === 'red' ? '#B91C1C' : statusTone === 'blue' ? '#1D4ED8' : accent;
  const logoSize = Math.round(48 * (tpl.logoScale || 1));
  const fontSize = (13 * (tpl.fontScale || 1)).toFixed(1);
  const logoSrc = resolveCompanyLogoSrc(company);
  const companyInitials = getCompanyInitials(company);
  const companyBrandColor = getCompanyBrandColor(company);

  const metaHtml = metaPairs
    .map(([k, v]) => `<div><strong>${k}:</strong> ${v || '—'}</div>`)
    .join('');

  const flexDir = tpl.logoPosition === 'RIGHT' ? 'row-reverse' : 'row';
  const logoBadgeHtml = logoSrc
    ? `<img src="${logoSrc}" style="width:${logoSize}px;height:${logoSize}px;object-fit:contain;border-radius:8px;border:1px solid #E5E7EB;padding:2px;background:#fff;" alt="Logo" />`
    : `<div style="width:${logoSize}px;height:${logoSize}px;border-radius:8px;background:${companyBrandColor};color:#fff;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:${Math.round(logoSize * 0.36)}px;flex-shrink:0;">${companyInitials}</div>`;

  return `
    <div style="font-family:'Plus Jakarta Sans',system-ui,sans-serif;color:#111827;font-size:${fontSize}px;">
      <div style="display:flex;justify-content:space-between;align-items:flex-start;border-bottom:3px solid ${primary};padding-bottom:14px;margin-bottom:16px;flex-direction:${flexDir};">
        <div style="display:flex;align-items:center;gap:12px;">
          ${logoBadgeHtml}
          <div>
            <h1 style="margin:0;color:${primary};font-size:1.45em;">${company?.name || 'Kalpe ERP'}</h1>
            <div style="font-size:0.85em;color:#4B5563;">RIF: ${company?.rif || '—'} · ${company?.fiscalAddress || ''}</div>
            ${tpl.headerNote ? `<div style="font-size:0.82em;color:${accent};font-weight:700;margin-top:2px;">${tpl.headerNote}</div>` : ''}
          </div>
        </div>
        <div style="text-align:${tpl.logoPosition === 'CENTER' ? 'center' : 'right'};">
          <div style="font-size:0.85em;color:${primary};font-weight:800;text-transform:uppercase;">${tpl.customTitle}</div>
          ${tpl.customSubtitle ? `<div style="font-size:0.78em;color:#6B7280;">${tpl.customSubtitle}</div>` : ''}
          ${tpl.showCodes ? `<div style="font-size:1.35em;font-weight:800;font-family:monospace;margin-top:2px;">${docCode}</div>` : ''}
          <span style="display:inline-block;padding:3px 10px;border-radius:999px;font-size:0.82em;font-weight:700;background:${badgeBg};color:${badgeColor};margin-top:4px;">${statusLabel}</span>
        </div>
      </div>
      ${tpl.introText ? `<p style="margin:0 0 12px 0;color:#374151;line-height:1.4;">${tpl.introText}</p>` : ''}
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px 20px;background:#F3F4F6;padding:12px 14px;border-radius:10px;margin-bottom:14px;">
        ${metaHtml}
      </div>
      ${bodyContentHtml}
      ${totalsHtml}
      ${tpl.legalClause ? `<div style="margin-top:14px;padding:10px 12px;border-left:3px solid ${accent};background:#F9FAFB;font-size:0.85em;color:#374151;">${tpl.legalClause}</div>` : ''}
      ${
        tpl.showSignatures
          ? `<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:24px;margin-top:52px;text-align:center;font-size:0.85em;">
              <div style="border-top:1px solid #4B5563;padding-top:8px;"><strong>${tpl.signatureLeftLabel}</strong><br/>${signatureNames[0]}</div>
              <div style="border-top:1px solid #4B5563;padding-top:8px;"><strong>${tpl.signatureCenterLabel}</strong><br/>${signatureNames[1]}</div>
              <div style="border-top:1px solid #4B5563;padding-top:8px;"><strong>${tpl.signatureRightLabel}</strong><br/>${signatureNames[2]}</div>
            </div>`
          : ''
      }
      ${tpl.footerNote ? `<div style="margin-top:26px;border-top:1px solid #E5E7EB;padding-top:10px;font-size:0.82em;color:#6B7280;text-align:center;">${tpl.footerNote}</div>` : ''}
    </div>
  `;
}

export interface PrintPreviewRequest {
  id: number;
  title: string;
  defaultFileName: string;
  fullHtml: string;
  isLandscape: boolean;
}

type PrintPreviewListener = (req: PrintPreviewRequest) => void;
const printPreviewListeners = new Set<PrintPreviewListener>();
let nextPrintPreviewId = 1;

export function subscribePrintPreview(listener: PrintPreviewListener): () => void {
  printPreviewListeners.add(listener);
  return () => {
    printPreviewListeners.delete(listener);
  };
}

function sanitizePdfFileName(title: string): string {
  const base = title
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-zA-Z0-9_-]+/g, '_')
    .replace(/_+/g, '_')
    .replace(/^_|_$/g, '')
    .slice(0, 72);
  return `${base || 'Documento_Kalpe'}_${todayIso().replace(/-/g, '')}.pdf`;
}

export function buildPrintableHtmlDocument(title: string, bodyHtml: string): string {
  const safeTitle = title.replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const trimmed = bodyHtml.trimStart();
  const isFullDoc = /^<!doctype\s+html/i.test(trimmed) || /^<html[\s>]/i.test(trimmed);
  const fullHtml = isFullDoc
    ? bodyHtml
    : `<!doctype html>
  <html lang="es">
  <head>
    <meta charset="utf-8" />
    <title>${safeTitle}</title>
    <style>
      body { margin: 0; padding: 26px 32px; background: #fff; font-family: 'Plus Jakarta Sans', system-ui, sans-serif; color: #111827; }
      table { width:100%; border-collapse:collapse; margin-top:10px; font-size:0.92em; }
      th { background:#1B365D; color:#fff; text-align:left; padding:7px 8px; }
      td { padding:6px 8px; border-bottom:1px solid #D0D5DD; vertical-align:top; }
      .right { text-align:right; font-family:monospace; }
      @media print { body { padding: 10px; } }
    </style>
  </head>
  <body>${bodyHtml}</body>
  </html>`;

  return fullHtml.replace(
    /<script[^>]*>[\s\S]*?window\.print\(\)[\s\S]*?<\/script>/gi,
    ''
  );
}

export async function printHtmlDirect(title: string, cleanFullHtml: string): Promise<{ ok: boolean; reason?: string }> {
  if (typeof window !== 'undefined' && window.kalpeDesktop?.printHtml) {
    try {
      const res = await window.kalpeDesktop.printHtml(title, cleanFullHtml);
      if (res?.ok) return { ok: true };
    } catch {
      // fall through to iframe print
    }
  }
  printViaHiddenIframe(cleanFullHtml);
  return { ok: true };
}

export async function savePdfDocument(
  title: string,
  defaultFileName: string,
  cleanFullHtml: string,
  isLandscape = false
): Promise<{ ok: boolean; canceled?: boolean; usedPrintDialog?: boolean; filePath?: string; reason?: string }> {
  if (typeof window !== 'undefined' && window.kalpeDesktop?.savePdf) {
    try {
      const res = await window.kalpeDesktop.savePdf({
        title,
        defaultFileName,
        html: cleanFullHtml,
        landscape: isLandscape,
      });
      if (res?.ok && !res.canceled) {
        return { ok: true, filePath: res.filePath };
      }
      if (res?.canceled) {
        return { ok: false, canceled: true };
      }
    } catch (err) {
      return { ok: false, reason: err instanceof Error ? err.message : 'Error generando PDF' };
    }
  }
  // Web / PWA / Mobile Safari: trigger clean print-to-PDF sheet
  await printHtmlDirect(title, cleanFullHtml);
  return { ok: true, usedPrintDialog: true };
}

export function printHtmlDocument(title: string, bodyHtml: string): void {
  const cleanFullHtml = buildPrintableHtmlDocument(title, bodyHtml);
  const isLandscape = /@page\s*\{[^}]*size\s*:\s*landscape/i.test(cleanFullHtml);

  if (printPreviewListeners.size > 0) {
    const req: PrintPreviewRequest = {
      id: nextPrintPreviewId++,
      title,
      defaultFileName: sanitizePdfFileName(title),
      fullHtml: cleanFullHtml,
      isLandscape,
    };
    printPreviewListeners.forEach((fn) => {
      try {
        fn(req);
      } catch {
        // ignore
      }
    });
    return;
  }

  void printHtmlDirect(title, cleanFullHtml);
}

function printViaHiddenIframe(fullHtml: string): void {
  if (typeof document === 'undefined') return;
  const iframe = document.createElement('iframe');
  iframe.style.position = 'fixed';
  iframe.style.right = '0';
  iframe.style.bottom = '0';
  iframe.style.width = '0';
  iframe.style.height = '0';
  iframe.style.border = '0';
  document.body.appendChild(iframe);
  const doc = iframe.contentWindow?.document;
  if (!doc) {
    document.body.removeChild(iframe);
    window.print();
    return;
  }
  doc.open();
  doc.write(fullHtml);
  doc.close();
  setTimeout(() => {
    try {
      iframe.contentWindow?.focus();
      iframe.contentWindow?.print();
    } catch {
      window.print();
    }
    setTimeout(() => {
      if (iframe.parentNode) iframe.parentNode.removeChild(iframe);
    }, 6000);
  }, 120);
}

function openPrintWindow(title: string, bodyHtml: string): void {
  printHtmlDocument(title, bodyHtml);
}

export function printDeliveryNoteDocument(
  note: DeliveryNote,
  company: Company | null,
  bcvRate: number,
  templates?: NoteTemplateConfig[]
): void {
  const typeKey: NoteTemplateType =
    note.noteType === 'RETORNO'
      ? 'NOTA_RETORNO'
      : note.serviceType === 'SERVICIO_ESPECIAL'
      ? 'SERVICIO_ESPECIAL'
      : 'NOTA_ENTREGA';
  const tpl = resolveTemplate(templates, company, typeKey);
  const closedNonReturnUnits = note.items.reduce(
    (sum, item) => sum + (item.closedWithoutReturn ? Number(item.nonReturnedQty || 0) : 0),
    0
  );
  const rowsHtml = note.items
    .map((item, idx) => {
      const isPureClosure = item.quantity <= 0.0001 && Boolean(item.closedWithoutReturn);
      const qtyText = isPureClosure
        ? `0 ${item.uom || ''} (Cierre)`
        : `${formatQty(item.quantity)} ${item.uom || ''}`;
      const closureNote =
        item.closedWithoutReturn && Number(item.nonReturnedQty || 0) > 0.0001
          ? `<div style="margin-top:3px;font-size:0.86em;color:#B45309;font-weight:600;">NO RETORNÓ (${formatQty(Number(item.nonReturnedQty || 0))} ${item.uom || ''} cerradas) — Motivo: ${item.nonReturnReason || 'Cierre definitivo'}</div>`
          : '';
      return `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${item.sku || '—'}</td>` : ''}
        <td>${item.description}${closureNote}</td>
        <td class="right">${qtyText}</td>
        ${tpl.showPrices ? `<td class="right">${formatUsd(item.unitCostUsd)}</td><td class="right">${formatUsd(item.quantity * item.unitCostUsd)}</td>` : ''}
      </tr>`;
    })
    .join('');

  const tableHtml = `
    ${note.status === 'ANULADA' ? `<div style="margin-bottom:12px;padding:10px;background:#FBEAEA;color:#B91C1C;border-radius:8px;"><strong>ANULADA:</strong> ${note.voidReason}</div>` : ''}
    <table>
      <thead><tr><th>#</th>${tpl.showCodes ? '<th>SKU</th>' : ''}<th>Descripción</th><th class="right">Cantidad</th>${tpl.showPrices ? '<th class="right">Costo Unit.</th><th class="right">Subtotal</th>' : ''}</tr></thead>
      <tbody>${rowsHtml}</tbody>
    </table>`;

  const totalsHtml = tpl.showPrices
    ? `<div style="margin-top:14px;text-align:right;">
        ${closedNonReturnUnits > 0.0001 ? `<div style="color:#B45309;font-size:0.9em;font-weight:700;margin-bottom:4px;">CERRADAS SIN RETORNO: ${formatQty(closedNonReturnUnits)}</div>` : ''}
        <div><strong>Total USD:</strong> <span style="font-family:monospace;font-size:1.15em;">${formatUsd(note.totalUsd)}</span></div>
        <div style="color:#4B5563;font-size:0.9em;">Equivalente BCV: ${formatBs(note.totalUsd, note.bcvRateAtIssue || bcvRate)}</div>
      </div>`
    : closedNonReturnUnits > 0.0001
    ? `<div style="margin-top:14px;text-align:right;color:#B45309;font-size:0.9em;font-weight:700;">CERRADAS SIN RETORNO: ${formatQty(closedNonReturnUnits)}</div>`
    : '';

  const html = wrapDocumentHtml(
    `${tpl.customTitle} ${note.controlNumber}`,
    tpl,
    company,
    note.controlNumber,
    note.status,
    note.status === 'ANULADA' ? 'red' : 'teal',
    [
      ['Cliente / Sede', note.clientName],
      ['Fecha Emisión', formatTimestamp(note.createdAt)],
      ['Recibe', note.receiverName],
      ['Despacha', note.dispatcherName],
      ['Transporte', note.carrierName || 'Retiro en almacén'],
      ['Modalidad', `${note.serviceType || 'FIJO'} · ${note.noteScope || 'MATERIALES'}`],
      ['Tasa BCV', `Bs. ${(note.bcvRateAtIssue || bcvRate).toFixed(2)}`],
      ['Despacho / Viaje', `${note.dispatchStatus || 'SIN_DESPACHO'} ${note.transportTripCode ? '· ' + note.transportTripCode : ''}`],
      ['Observaciones', note.notes || 'Sin observaciones'],
      ['Motivo / Ref.', note.returnReason || note.referenceNoteCode || note.specialServiceCode || '—'],
    ],
    tableHtml,
    totalsHtml,
    [note.dispatcherName, note.carrierName || '—', note.receiverName]
  );

  openPrintWindow(`${tpl.customTitle} ${note.controlNumber}`, html);
}

export function printPurchaseOrderDocument(
  req: PurchaseRequest,
  company: Company | null,
  bcvRate: number,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'ORDEN_COMPRA');
  const rowsHtml = req.items
    .map(
      (i, idx) => `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${i.sku || '—'}</td>` : ''}
        <td>${i.description}</td>
        <td class="right">${formatQty(i.quantity)} ${i.uom || ''}</td>
        ${tpl.showPrices ? `<td class="right">${formatUsd(i.unitCostUsd)}</td><td class="right">${formatUsd(i.quantity * i.unitCostUsd)}</td>` : ''}
      </tr>`
    )
    .join('');

  const tableHtml = `<table>
    <thead><tr><th>#</th>${tpl.showCodes ? '<th>SKU</th>' : ''}<th>Descripción</th><th class="right">Cantidad</th>${tpl.showPrices ? '<th class="right">Precio Unit.</th><th class="right">Subtotal</th>' : ''}</tr></thead>
    <tbody>${rowsHtml}</tbody>
  </table>`;

  const totalsHtml = tpl.showPrices
    ? `<div style="margin-top:14px;text-align:right;">
        <div>Subtotal: <strong>${formatUsd(req.subtotalUsd)}</strong></div>
        <div>IVA: <strong>${formatUsd(req.ivaUsd)}</strong></div>
        <div>Retención IVA: <strong>-${formatUsd(req.withholdingUsd)}</strong></div>
        <div style="font-size:1.15em;margin-top:4px;">Total Neto: <strong>${formatUsd(req.totalUsd)}</strong></div>
        <div style="font-size:0.88em;color:#4B5563;">${formatBs(req.totalUsd, bcvRate)}</div>
      </div>`
    : '';

  const html = wrapDocumentHtml(
    `Orden de Compra ${req.requestCode}`,
    tpl,
    company,
    req.requestCode,
    req.status,
    req.status === 'RECHAZADA' ? 'red' : 'teal',
    [
      ['Título', req.title],
      ['Proveedor', req.supplierName],
      ['Solicitante', req.requesterName],
      ['Urgencia', req.urgency],
      ['Justificación', req.justification || '—'],
      ['Decisión Gerencia', req.approverNotes || '—'],
    ],
    tableHtml,
    totalsHtml,
    [req.requesterName, req.approverNotes || 'Firma y Sello', 'Recepción Almacén']
  );

  openPrintWindow(`Orden de Compra ${req.requestCode}`, html);
}

export function printQuoteDraftDocument(
  draft: QuoteDraftDocument,
  company: Company | null,
  bcvRate: number,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'COTIZACION_COMPRA');
  const rowsHtml = draft.items
    .map(
      (i, idx) => `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${i.sku}</td>` : ''}
        <td>${i.description}</td>
        <td>${i.selectedSupplierName || 'Sin asignar'}</td>
        <td class="right">${formatQty(i.quantity)} ${i.uom}</td>
        ${tpl.showPrices ? `<td class="right">${formatUsd(i.unitBasePriceUsd)}</td><td class="right">${formatUsd(i.quantity * i.unitBasePriceUsd)}</td>` : ''}
      </tr>`
    )
    .join('');

  const html = wrapDocumentHtml(
    `Cotización ${draft.quoteCode}`,
    tpl,
    company,
    draft.quoteCode,
    draft.status,
    draft.status === 'RECHAZADA' ? 'red' : 'blue',
    [
      ['Título', draft.title],
      ['Modo Lote', draft.batchMode],
      ['Solicitante', draft.requesterName],
      ['Observación', draft.observation || '—'],
    ],
    `<table><thead><tr><th>#</th>${tpl.showCodes ? '<th>SKU</th>' : ''}<th>Descripción</th><th>Proveedor Adjudicado</th><th class="right">Cant.</th>${tpl.showPrices ? '<th class="right">P. Unit.</th><th class="right">Total</th>' : ''}</tr></thead><tbody>${rowsHtml}</tbody></table>`,
    tpl.showPrices
      ? `<div style="margin-top:14px;text-align:right;">
          <div>Subtotal: <strong>${formatUsd(draft.subtotalUsd)}</strong> · IVA: <strong>${formatUsd(draft.ivaUsd)}</strong></div>
          <div style="font-size:1.15em;">Total Estimado: <strong>${formatUsd(draft.totalUsd)}</strong> (${formatBs(draft.totalUsd, bcvRate)})</div>
        </div>`
      : '',
    [draft.requesterName, draft.approverNotes || 'Gerencia General', 'Compras']
  );

  openPrintWindow(`Cotización ${draft.quoteCode}`, html);
}

export function printPayrollReceiptDocument(
  rec: PayrollRecord,
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'RECIBO_NOMINA');
  const tableHtml = `<table>
    <thead><tr><th>Concepto</th><th class="right">Asignación USD</th><th class="right">Deducción USD</th></tr></thead>
    <tbody>
      <tr><td>Salario Base</td><td class="right">${formatUsd(rec.baseSalaryUsd)}</td><td class="right">—</td></tr>
      <tr><td>Cestaticket</td><td class="right">${formatUsd(rec.cestaticketUsd || 0)}</td><td class="right">—</td></tr>
      <tr><td>Bonos / Fines / Feriados / Vacaciones / Prestaciones</td><td class="right">${formatUsd((rec.bonusesUsd || 0) + (rec.nonSalaryBonusesUsd || 0) + (rec.weekendHolidayBonusUsd ?? rec.weekendHolidayUsd ?? 0) + (rec.vacationPayUsd ?? rec.vacationBonusUsd ?? 0) + (rec.prestacionesUsd ?? rec.severanceUsd ?? 0) + (rec.liquidationUsd ?? 0))}</td><td class="right">—</td></tr>
      <tr><td>Deducciones</td><td class="right">—</td><td class="right">${formatUsd(rec.deductionsUsd)}</td></tr>
    </tbody>
  </table>`;
  const totalsHtml = `<div style="margin-top:14px;text-align:right;">
    <div style="font-size:1.2em;">Neto a Cobrar: <strong>${formatUsd(rec.netPayUsd)}</strong></div>
    <div style="font-size:0.9em;color:#4B5563;">Equivalente BCV (${(rec.bcvRate || 1).toFixed(2)}): ${formatBs(rec.netPayUsd, rec.bcvRate || 1)}</div>
  </div>`;

  const html = wrapDocumentHtml(
    `Recibo Nómina ${rec.workerName}`,
    tpl,
    company,
    rec.periodLabel,
    rec.status,
    rec.status === 'ANULADA' ? 'red' : 'teal',
    [
      ['Trabajador', rec.workerName],
      ['Cédula', rec.workerCedula],
      ['Cargo', rec.role],
      ['Centro / Sede', rec.workCenter],
      ['Concepto / Liquidación', rec.settlementReason || 'REGULAR'],
      ['Referencia Pago', rec.paymentRef || '—'],
    ],
    tableHtml,
    totalsHtml,
    ['RRHH', 'Gerencia General', rec.workerName]
  );

  openPrintWindow(`Recibo Nómina ${rec.workerName}`, html);
}

export function printEppActaDocument(
  records: EppRecord[],
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const first = records[0];
  if (!first) return;
  const tpl = resolveTemplate(templates, company, 'ACTA_EPP');
  const rowsHtml = records
    .map(
      (r, idx) => `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${r.itemCode}</td>` : ''}
        <td>${r.itemDescription}</td>
        <td class="right">${r.size}</td>
        <td class="right">${formatQty(r.quantity)}</td>
        <td>${r.reason}</td>
      </tr>`
    )
    .join('');

  const html = wrapDocumentHtml(
    `Acta EPP ${first.controlNumber}`,
    tpl,
    company,
    first.controlNumber,
    first.recordType,
    first.recordType === 'RETORNO' ? 'blue' : 'teal',
    [
      ['Trabajador', `${first.workerName} (${first.workerCedula})`],
      ['Cargo / Sede', `${first.workerRole} · ${first.workCenter}`],
      ['Fecha', first.recordDate || todayIso()],
      ['Entregado por', first.deliveredBy],
    ],
    `<table><thead><tr><th>#</th>${tpl.showCodes ? '<th>Código</th>' : ''}<th>Artículo EPP / Uniforme</th><th class="right">Talla</th><th class="right">Cant.</th><th>Motivo</th></tr></thead><tbody>${rowsHtml}</tbody></table>`,
    '',
    [first.deliveredBy, 'Seguridad Industrial / SSL', first.workerName]
  );

  openPrintWindow(`Acta EPP ${first.controlNumber}`, html);
}

export function printMachineryMovementDocument(
  mv: MachineryMovement,
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'MAQUINARIA_TR_RT');
  const html = wrapDocumentHtml(
    `${mv.movementType} ${mv.controlNumber}`,
    tpl,
    company,
    mv.controlNumber,
    mv.movementType === 'RETIRO' ? 'NOTA DE RETIRO (RT)' : 'NOTA DE TRASLADO (TR)',
    'blue',
    [
      ['Equipo', `${mv.assetCode} — ${mv.assetDescription}`],
      ['Estado Resultante', mv.resultingStatus],
      ['Origen', mv.originLocation],
      ['Destino', mv.destinationLocation],
      ['Transporte', mv.transportName || '—'],
      ['Motivo', mv.reason || '—'],
      ['Observaciones', mv.notes || '—'],
    ],
    '',
    '',
    [mv.dispatcherName, mv.transportName || '—', mv.receiverName || '—']
  );
  openPrintWindow(`${mv.movementType} ${mv.controlNumber}`, html);
}

export function printMachineryScheduleDocument(
  tasks: MaintenanceTask[],
  technicians: MachineryTechnician[],
  assets: MachineryAsset[],
  monthLabel: string,
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'CRONOGRAMA_MAQUINARIA');
  const symMap = new Map(technicians.map((t) => [t.fullName.toUpperCase(), t.printSymbol || '●']));
  const rowsHtml = tasks
    .map(
      (t, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td>${t.scheduledDate}</td>
        <td style="font-family:monospace;">${t.assetCode}</td>
        <td>${t.assetDescription}</td>
        <td>${t.location}</td>
        <td>${symMap.get(t.technicianName.toUpperCase()) || '●'} ${t.technicianName}</td>
        <td>${t.frequency} (${t.shift})</td>
        <td>${t.status}</td>
      </tr>`
    )
    .join('');

  const legend = technicians
    .filter((t) => t.active)
    .map((t) => `${t.printSymbol || '●'} ${t.fullName} (${t.specialty})`)
    .join(' · ');

  const html = wrapDocumentHtml(
    `Cronograma Maquinaria ${monthLabel}`,
    tpl,
    company,
    monthLabel,
    `${tasks.length} Visitas / ${assets.length} Equipos`,
    'teal',
    [
      ['Mes / Periodo', monthLabel],
      ['Técnicos Activos', legend || 'Sin técnicos registrados'],
    ],
    `<table><thead><tr><th>#</th><th>Fecha</th><th>Código</th><th>Equipo</th><th>Sede</th><th>Técnico</th><th>Frec.</th><th>Estado</th></tr></thead><tbody>${rowsHtml}</tbody></table>`,
    '',
    ['Mantenimiento', 'Operaciones', 'Gerencia']
  );

  openPrintWindow(`Cronograma Maquinaria ${monthLabel}`, html);
}

export function printSalesProposalDocument(
  opp: SalesOpportunity,
  company: Company | null,
  bcvRate: number,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'PROPUESTA_VENTAS');
  const rowsHtml = (opp.quotedItems || [])
    .map(
      (i, idx) => `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${!i.sku || i.sku === 'SIN_CODIFICAR' ? '—' : i.sku}</td>` : ''}
        <td>${i.description}</td>
        <td class="right">${formatQty(i.quantity)} ${i.uom}</td>
        ${tpl.showPrices ? `<td class="right">${formatUsd(i.saleUnitUsd)}</td><td class="right">${formatUsd(i.quantity * i.saleUnitUsd)}</td>` : ''}
      </tr>`
    )
    .join('');

  const body = `
    <div style="margin-bottom:10px;"><strong>Alcance Comercial:</strong><br/>${opp.scopeDescription || '—'}</div>
    ${
      rowsHtml
        ? `<table><thead><tr><th>#</th>${tpl.showCodes ? '<th>SKU</th>' : ''}<th>Concepto</th><th class="right">Cant.</th>${tpl.showPrices ? '<th class="right">Precio Unit.</th><th class="right">Total</th>' : ''}</tr></thead><tbody>${rowsHtml}</tbody></table>`
        : ''
    }`;

  const totalsHtml = tpl.showPrices
    ? `<div style="margin-top:14px;text-align:right;">
        <div>Monto Estimado Total: <strong>${formatUsd(opp.estimatedAmountUsd)}</strong></div>
        <div>Recurrente Mensual: <strong>${formatUsd(opp.monthlyRecurringUsd)}/mes</strong></div>
        <div style="font-size:0.88em;color:#4B5563;">${formatBs(opp.estimatedAmountUsd, bcvRate)}</div>
      </div>`
    : '';

  const html = wrapDocumentHtml(
    `Propuesta ${opp.proposalCode}`,
    tpl,
    company,
    opp.proposalCode,
    opp.stage,
    'blue',
    [
      ['Cliente', opp.clientName],
      ['Contacto', `${opp.contactName} (${opp.contactPhone})`],
      ['Modalidad', opp.opportunityType],
      ['Cierre Estimado', opp.expectedCloseDate || '—'],
    ],
    body,
    totalsHtml,
    ['Comercial / Ventas', 'Gerencia General', opp.clientName]
  );

  openPrintWindow(`Propuesta ${opp.proposalCode}`, html);
}

export function printOperationsScheduleDocument(
  supervisions: OperationSupervision[],
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'CRONOGRAMA_OPERACIONES');
  const rowsHtml = supervisions
    .map(
      (s, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td>${s.reportDate}</td>
        <td>${s.clientName}</td>
        <td>${s.leaderName}</td>
        <td class="right">${s.presentOperators}/${s.assignedOperators}</td>
        <td>${s.serviceStatus}</td>
        <td>${s.checklistSummary || s.incidents || '—'}</td>
      </tr>`
    )
    .join('');

  const html = wrapDocumentHtml(
    'Cronograma Operaciones y Supervisión',
    tpl,
    company,
    todayIso(),
    `${supervisions.length} Supervisiones`,
    'teal',
    [
      ['Empresa', company?.name || 'Kalpe ERP'],
      ['Fecha Emisión', todayIso()],
    ],
    `<table><thead><tr><th>#</th><th>Fecha</th><th>Cliente / Sede</th><th>Líder</th><th class="right">Asist.</th><th>Estado</th><th>Novedades</th></tr></thead><tbody>${rowsHtml}</tbody></table>`,
    '',
    ['Líder Operaciones', 'Coordinación', 'Gerencia']
  );

  openPrintWindow('Cronograma Operaciones', html);
}

export function printCleaningScheduleDocument(
  schedules: import('./types').CleaningScheduleItem[],
  monthLabel: string,
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'CRONOGRAMA_OPERACIONES');
  tpl.customTitle = `CRONOGRAMA MENSUAL DE LIMPIEZA Y VISITAS (${monthLabel})`;
  const rowsHtml = schedules
    .map(
      (c, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td>${c.scheduledVisitDate || '—'}</td>
        <td>${c.clientName}</td>
        <td>${c.leaderName || '—'}</td>
        <td>${c.activityType || c.areaName}</td>
        <td>${c.frequency} (${c.scheduledTimeRange || c.shift})</td>
        <td>${c.coverageStatus}</td>
        <td>${c.status}</td>
      </tr>`
    )
    .join('');

  const html = wrapDocumentHtml(
    `Cronograma Mensual ${monthLabel}`,
    tpl,
    company,
    monthLabel,
    `${schedules.length} Visitas`,
    'teal',
    [
      ['Empresa', company?.name || 'Kalpe ERP'],
      ['Mes Planificado', monthLabel],
    ],
    `<table><thead><tr><th>#</th><th>Fecha</th><th>Cliente / Sede</th><th>Líder</th><th>Actividad / Área</th><th>Frecuencia / Horario</th><th>Cobertura</th><th>Estado</th></tr></thead><tbody>${rowsHtml}</tbody></table>`,
    '',
    ['Líder Operaciones', 'Coordinación', 'Gerencia']
  );

  openPrintWindow(`Cronograma Limpieza ${monthLabel}`, html);
}

export function printTransportSheetDocument(
  trip: TransportTrip,
  company: Company | null,
  templates?: NoteTemplateConfig[]
): void {
  const tpl = resolveTemplate(templates, company, 'HOJA_RUTA_TRANSPORTE');
  const stops = trip.stops || [];
  const stopsTable =
    stops.length > 0
      ? `<table><thead><tr><th>#</th><th>Parada / Cliente</th><th>Dirección</th><th>Nota Entrega</th><th>Estado</th><th>Hora</th></tr></thead><tbody>${stops
          .map(
            (s) => `
          <tr>
            <td>${s.order}</td>
            <td><strong>${s.destinationName}</strong><br/><span style="font-size:0.85em;color:#6B7280;">${s.destinationType}</span></td>
            <td>${s.address || '—'}</td>
            <td style="font-family:monospace;">${s.linkedDeliveryNoteCode || '—'}</td>
            <td>${s.status}</td>
            <td>${s.arrivalTime || '—'}</td>
          </tr>`
          )
          .join('')}</tbody></table>`
      : '';

  const html = wrapDocumentHtml(
    `Hoja de Ruta ${trip.tripCode}`,
    tpl,
    company,
    trip.tripCode,
    trip.status,
    trip.status === 'CANCELADO' ? 'red' : 'blue',
    [
      ['Chofer', trip.driverName],
      ['Vehículo / Placa', `${trip.vehicleName} (${trip.vehiclePlate})`],
      ['Origen', `${trip.originName} ${trip.originAddress ? '— ' + trip.originAddress : ''}`],
      ['Destino Principal', `${trip.destinationName} ${trip.destinationAddress ? '— ' + trip.destinationAddress : ''}`],
      ['Fecha / Horarios', `${trip.tripDate || '—'} · Salida ${trip.departureTime || '—'} · Llegada ${trip.arrivalTime || '—'} · Retorno ${trip.returnTime || '—'}`],
      ['Distancia / Costos', `${trip.distanceKm || 0} km · Combustible ${formatUsd(trip.fuelCostUsd || 0)} · Peajes ${formatUsd(trip.tollCostUsd || 0)}`],
      ['Propósito', trip.purpose || '—'],
      ['Notas', trip.notes || '—'],
    ],
    stopsTable,
    '',
    [trip.driverName, 'Seguridad / Garita', 'Recepción Destino']
  );
  openPrintWindow(`Hoja de Ruta ${trip.tripCode}`, html);
}

export function previewNoteTemplateSample(
  tpl: NoteTemplateConfig,
  company: Company | null,
  bcvRate: number
): void {
  const sampleHtml = wrapDocumentHtml(
    `Vista Previa — ${tpl.templateType}`,
    tpl,
    company,
    'MUESTRA-0001',
    'VISTA PREVIA',
    'teal',
    [
      ['Empresa', company?.name || 'KALPE DEMO'],
      ['RIF', company?.rif || 'J-00000000-0'],
      ['Cliente / Destinatario', 'SEDE CORPORATIVA DEMO'],
      ['Fecha / Tasa BCV', `${todayIso()} · Bs. ${bcvRate.toFixed(2)}`],
    ],
    `<table><thead><tr><th>#</th>${tpl.showCodes ? '<th>Código</th>' : ''}<th>Descripción de Muestra</th><th class="right">Cantidad</th>${tpl.showPrices ? '<th class="right">Precio Unit.</th><th class="right">Subtotal</th>' : ''}</tr></thead><tbody>
      <tr><td>1</td>${tpl.showCodes ? '<td style="font-family:monospace;">SKU-DEMO-01</td>' : ''}<td>Ítem de prueba para validar márgenes, escala y pie de firma</td><td class="right">10 UND</td>${tpl.showPrices ? '<td class="right">$12.50</td><td class="right">$125.00</td>' : ''}</tr>
    </tbody></table>`,
    tpl.showPrices
      ? `<div style="margin-top:12px;text-align:right;"><strong>Total Muestra: $125.00</strong> (${formatBs(125, bcvRate)})</div>`
      : '',
    ['Usuario Emisor', 'Transporte / Supervisor', 'Receptor Final']
  );
  openPrintWindow(`Vista Previa ${tpl.templateType}`, sampleHtml);
}

export function printSeniatWithholdingVoucherPdf(
  inv: VendorInvoice,
  company: Company | null,
  bcvRate: number
): void {
  const rate = inv.bcvRate > 0 ? inv.bcvRate : bcvRate;
  const voucher = inv.withholdingVoucherNo || `RET-${(inv.issueDate || todayIso()).replace(/-/g, '').slice(0, 6)}-${inv.invoiceNumber}`;
  const totalBs = (inv.subtotalUsd + inv.ivaUsd) * rate;
  const baseBs = inv.subtotalUsd * rate;
  const ivaBs = inv.ivaUsd * rate;
  const retBs = inv.withholdingUsd * rate;
  const tpl = resolveTemplate(undefined, company, 'ORDEN_COMPRA');
  tpl.customTitle = 'COMPROBANTE DE RETENCIÓN DE IVA (SENIAT · ART. 11 PROVIDENCIA 0049)';
  tpl.customSubtitle = `Agente de Retención: ${company?.name || ''} · RIF: ${company?.rif || ''}`;
  const tableHtml = `
    <table>
      <thead>
        <tr>
          <th>Fecha Factura</th>
          <th>N° Factura</th>
          <th>N° Control</th>
          <th class="right">Total Factura Bs.</th>
          <th class="right">Base Imponible Bs.</th>
          <th class="right">% Alíc.</th>
          <th class="right">Impuesto IVA Bs.</th>
          <th class="right">% Ret.</th>
          <th class="right">IVA Retenido Bs.</th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <td>${inv.issueDate}</td>
          <td style="font-family:monospace;">${inv.invoiceNumber}</td>
          <td style="font-family:monospace;">${inv.controlNumber || '00-0'}</td>
          <td class="right">${totalBs.toFixed(2)}</td>
          <td class="right">${baseBs.toFixed(2)}</td>
          <td class="right">16.00%</td>
          <td class="right">${ivaBs.toFixed(2)}</td>
          <td class="right">${inv.withholdingPercent}%</td>
          <td class="right"><strong>${retBs.toFixed(2)}</strong></td>
        </tr>
      </tbody>
    </table>
    <div style="margin-top:14px;text-align:right;font-size:0.95em;">
      <div>Equivalente USD Retenido: <strong>${formatUsd(inv.withholdingUsd)}</strong> · Tasa BCV aplicada: <strong>Bs. ${rate.toFixed(2)}</strong></div>
      <div>Neto Pagado al Proveedor: <strong>${formatUsd(inv.netPayableUsd)}</strong></div>
    </div>`;

  const html = wrapDocumentHtml(
    `Comprobante Retención IVA ${voucher}`,
    tpl,
    company,
    voucher,
    `RETENCIÓN ${inv.withholdingPercent}%`,
    'teal',
    [
      ['Agente de Retención', company?.name || '—'],
      ['RIF Agente', company?.rif || '—'],
      ['Sujeto Retenido (Proveedor)', inv.supplierName],
      ['RIF Proveedor', inv.supplierRif],
      ['Período Fiscal', (inv.issueDate || todayIso()).slice(0, 7)],
      ['N° Comprobante', voucher],
    ],
    tableHtml,
    '',
    ['Agente de Retención (Sello y Firma)', 'Contabilidad / SENIAT', `Recibido por ${inv.supplierName}`]
  );
  openPrintWindow(`Comprobante Retención IVA ${voucher}`, html);
}

export function printExecutiveSummaryPdf(
  company: Company | null,
  bcvRate: number,
  kpis: {
    inventoryValUsd: number;
    lowStockCount: number;
    activeWorkers: number;
    pendingPurchases: number;
    openPayablesUsd: number;
    openReceivablesUsd: number;
    machineryOperative: number;
    machineryTotal: number;
    activeTrips: number;
    pipelineUsd: number;
  }
): void {
  const tpl = resolveTemplate(undefined, company, 'COTIZACION_COMPRA');
  tpl.customTitle = 'RESUMEN EJECUTIVO GERENCIAL';
  tpl.customSubtitle = `Corte al ${todayIso()} · Tasa BCV Bs. ${bcvRate.toFixed(2)}`;
  const body = `
    <table>
      <thead><tr><th>Área / Indicador</th><th class="right">Valor Principal</th><th class="right">Detalle / Referencia</th></tr></thead>
      <tbody>
        <tr><td>Valorización de Inventario</td><td class="right">${formatUsd(kpis.inventoryValUsd)}</td><td class="right">${kpis.lowStockCount} productos en stock mínimo</td></tr>
        <tr><td>Cuentas por Pagar (CxP Abiertas)</td><td class="right">${formatUsd(kpis.openPayablesUsd)}</td><td class="right">${formatBs(kpis.openPayablesUsd, bcvRate)}</td></tr>
        <tr><td>Cuentas por Cobrar (CxC Abiertas)</td><td class="right">${formatUsd(kpis.openReceivablesUsd)}</td><td class="right">${formatBs(kpis.openReceivablesUsd, bcvRate)}</td></tr>
        <tr><td>Embudo Comercial (Ventas)</td><td class="right">${formatUsd(kpis.pipelineUsd)}</td><td class="right">Pipeline ponderado</td></tr>
        <tr><td>Talento Humano Activo</td><td class="right">${kpis.activeWorkers} trab.</td><td class="right">Nomina aislada por empresa</td></tr>
        <tr><td>Flota de Maquinarias</td><td class="right">${kpis.machineryOperative}/${kpis.machineryTotal} operativas</td><td class="right">Disponibilidad de equipos</td></tr>
        <tr><td>Compras Pendientes / Viajes Activos</td><td class="right">${kpis.pendingPurchases} OC · ${kpis.activeTrips} viajes</td><td class="right">Operación en curso</td></tr>
      </tbody>
    </table>`;
  const html = wrapDocumentHtml(
    `Resumen Ejecutivo — ${company?.shortName || 'Kalpe'}`,
    tpl,
    company,
    `EXEC-${todayIso()}`,
    'CORTE GERENCIAL',
    'teal',
    [
      ['Empresa', company?.name || 'Kalpe ERP'],
      ['RIF', company?.rif || '—'],
      ['Fecha Corte', todayIso()],
      ['Tasa BCV', `Bs. ${bcvRate.toFixed(2)}`],
    ],
    body,
    '',
    ['Gerencia General', 'Administración', 'Operaciones']
  );
  openPrintWindow(`Resumen Ejecutivo ${company?.shortName || ''}`, html);
}

export function printClientInvoiceDocument(
  inv: ClientInvoice,
  company: Company | null,
  bcvRate: number,
  templates?: NoteTemplateConfig[]
): void {
  const rate = inv.bcvRate > 0 ? inv.bcvRate : bcvRate;
  const tpl = resolveTemplate(templates, company, 'PROPUESTA_VENTAS');
  tpl.customTitle = 'FACTURA COMERCIAL / CUENTA POR COBRAR';
  tpl.customSubtitle = `Control ${inv.controlNumber || 'S/N'} · Tasa BCV Bs. ${rate.toFixed(2)}`;
  const items = Array.isArray(inv.items) ? inv.items : [];
  const rowsHtml = items.length
    ? items
        .map((it, idx) => {
          const desc = String(it.description || it.concept || `Concepto ${idx + 1}`);
          const qty = Number(it.quantity ?? 1);
          const uom = String(it.uom || 'SERV');
          const price = Number(it.unitPriceUsd ?? it.unitCostUsd ?? 0);
          return `<tr>
            <td>${idx + 1}</td>
            <td>${desc}</td>
            <td class="right">${formatQty(qty)} ${uom}</td>
            <td class="right">${formatUsd(price)}</td>
            <td class="right">${formatUsd(qty * price)}</td>
          </tr>`;
        })
        .join('')
    : `<tr><td>1</td><td>${inv.notes || 'Servicios corporativos / Suministro facturado'}</td><td class="right">1 SERV</td><td class="right">${formatUsd(inv.subtotalUsd)}</td><td class="right">${formatUsd(inv.subtotalUsd)}</td></tr>`;

  const totalsHtml = `<div style="margin-top:14px;text-align:right;">
    <div>Subtotal: <strong>${formatUsd(inv.subtotalUsd)}</strong></div>
    <div>IVA (${inv.ivaPercent}%): <strong>${formatUsd(inv.ivaUsd)}</strong></div>
    <div style="font-size:1.15em;margin-top:4px;">Total Factura: <strong>${formatUsd(inv.totalUsd)}</strong></div>
    <div>Cobrado: <strong style="color:#0F766E;">${formatUsd(inv.collectedUsd)}</strong> · Saldo Pendiente: <strong>${formatUsd(Math.max(0, inv.totalUsd - inv.collectedUsd))}</strong></div>
    <div style="font-size:0.88em;color:#4B5563;">Equivalente BCV: ${formatBs(inv.totalUsd, rate)}</div>
  </div>`;

  const html = wrapDocumentHtml(
    `Factura ${inv.invoiceNumber}`,
    tpl,
    company,
    inv.invoiceNumber,
    inv.status,
    inv.status === 'ANULADA' ? 'red' : inv.status === 'COBRADA' ? 'teal' : 'blue',
    [
      ['Cliente', inv.clientName],
      ['RIF Cliente', inv.clientRif || '—'],
      ['Fecha Emisión', inv.issueDate],
      ['Vencimiento', inv.dueDate || '—'],
      ['Ref. Propuesta / Venta', inv.salesProposalCode || '—'],
      ['Forma / Ref. Cobro', `${inv.paymentMethod || '—'} ${inv.paymentRef ? '· ' + inv.paymentRef : ''}`],
    ],
    `<table><thead><tr><th>#</th><th>Descripción</th><th class="right">Cant.</th><th class="right">Precio Unit.</th><th class="right">Total</th></tr></thead><tbody>${rowsHtml}</tbody></table>`,
    totalsHtml,
    ['Facturación / Administración', 'Gerencia General', inv.clientName]
  );
  openPrintWindow(`Factura Cliente ${inv.invoiceNumber}`, html);
}

// ---------- MULTI-SHEET EXCEL (.XLSX) EXPORT ENGINE (1:1 ANDROID InventoryExcelExporter) ----------
export type InventoryExportGroup =
  | 'ALL_SEPARATED'
  | 'QUIMICOS_LIMPIEZA'
  | 'EPP_UNIFORMES'
  | 'MATERIALES_REPUESTOS'
  | 'UNIFORMES_UN24'
  | 'UNIFORMES_UM24'
  | 'OFICINA'
  | 'MAQUINARIAS'
  | 'SERVICIOS_ESPECIALES';

export const INVENTORY_EXPORT_GROUPS: Array<{
  code: InventoryExportGroup;
  label: string;
  subtitle: string;
  fileSlug: string;
}> = [
  {
    code: 'ALL_SEPARATED',
    label: 'Todos Separados (Libro Multi-Hoja)',
    subtitle: '1 archivo Excel con hojas separadas: Resumen, Químicos/Limpieza, EPP/Uniformes, Productos y Materiales, Maquinarias y Servicios Especiales.',
    fileSlug: 'Inventarios_Separados',
  },
  {
    code: 'QUIMICOS_LIMPIEZA',
    label: 'Solo Químicos y Limpieza',
    subtitle: 'Insumos de limpieza, químicos, desinfectantes, detergentes, bolsas y consumibles.',
    fileSlug: 'Inventario_Quimicos_Limpieza',
  },
  {
    code: 'EPP_UNIFORMES',
    label: 'Solo EPP y Uniformes',
    subtitle: 'Equipos de protección personal, botas, guantes, camisas, pantalones y dotación laboral.',
    fileSlug: 'Inventario_EPP_Uniformes',
  },
  {
    code: 'MATERIALES_REPUESTOS',
    label: 'Solo Productos y Materiales',
    subtitle: 'Productos, materiales generales, herramientas, ferretería, repuestos y otros insumos técnicos.',
    fileSlug: 'Inventario_Productos_y_Materiales',
  },
  {
    code: 'UNIFORMES_UN24',
    label: 'Solo Uniformes Nuevos',
    subtitle: 'Dotación de uniformes nuevos con talla y existencias.',
    fileSlug: 'Inventario_Uniformes_Nuevos',
  },
  {
    code: 'UNIFORMES_UM24',
    label: 'Solo Uniformes Usados',
    subtitle: 'Dotación de uniformes usados o recuperados con talla, estado y existencias.',
    fileSlug: 'Inventario_Uniformes_Usados',
  },
  {
    code: 'OFICINA',
    label: 'Solo Artículos de Oficina',
    subtitle: 'Papelería, consumibles administrativos, tóner, carpetas y suministros de oficina.',
    fileSlug: 'Inventario_Oficina',
  },
  {
    code: 'MAQUINARIAS',
    label: 'Solo Maquinarias y Equipos',
    subtitle: 'Inventario de flota de maquinarias con código, ubicación actual y estado operativo.',
    fileSlug: 'Inventario_Maquinarias',
  },
  {
    code: 'SERVICIOS_ESPECIALES',
    label: 'Solo Servicios Especiales',
    subtitle: 'Trabajos eventuales/no fijos, notas de entrega/retorno vinculadas y rentabilidad.',
    fileSlug: 'Servicios_Especiales',
  },
];

export interface ExportPreviewSheet {
  sheetName: string;
  headers: string[];
  rows: string[][];
}

function classifyApkStockBucket(p: Product): 'QUIMICOS_LIMPIEZA' | 'EPP_UNIFORMES' | 'MATERIALES_REPUESTOS' {
  const text = `${p.category} ${p.sku} ${p.description} ${p.specs}`.toLowerCase();
  const eppKw = ['epp', 'uniforme', 'bota', 'guante', 'camisa', 'pantalon', 'pantalón', 'chemise', 'franel', 'casco', 'lente', 'gafa', 'mascarilla', 'tapaboca', 'chaleco', 'braga', 'delantal', 'gorra', 'protector', 'arnes', 'arnés', 'kimono', 'bata', 'zapato', 'calzado', 'seguridad'];
  if (eppKw.some((k) => text.includes(k))) return 'EPP_UNIFORMES';
  const chemKw = ['quim', 'quím', 'limpi', 'cloro', 'desinf', 'deterg', 'jabon', 'jabón', 'cera', 'aromat', 'bolsa', 'mopa', 'escoba', 'coleto', 'cepillo', 'toalla', 'papel', 'higien', 'sanit', 'desengras', 'acido', 'ácido', 'shampoo', 'lavaplat', 'esponja', 'paño', 'microfibra', 'trapo', 'ambientador'];
  if (chemKw.some((k) => text.includes(k))) return 'QUIMICOS_LIMPIEZA';
  return 'MATERIALES_REPUESTOS';
}

export function classifyUniformConditionTag(p: Product): 'UN24' | 'UM24' | 'EPP' | 'OFICINA' | 'MATERIALES' {
  const cat = (p.category || '').toLowerCase();
  const sku = (p.sku || '').toLowerCase();
  const specs = (p.specs || '').toLowerCase();
  const desc = (p.description || '').toLowerCase();
  if (cat.includes('um24') || cat.includes('unifu') || sku.startsWith('um24') || sku.startsWith('unifu') || specs.includes('um24') || specs.includes('unifu') || (cat.includes('uniforme') && cat.includes('usad'))) {
    return 'UM24';
  }
  if (cat.includes('un24') || cat.includes('unifn') || sku.startsWith('un24') || sku.startsWith('unifn') || specs.includes('un24') || specs.includes('unifn') || (cat.includes('uniforme') && !cat.includes('usad'))) {
    return 'UN24';
  }
  if (cat.includes('oficina') || cat.includes('papeler') || sku.startsWith('ofi-') || desc.includes('resma') || desc.includes('toner')) {
    return 'OFICINA';
  }
  if (cat.includes('epp') || sku.startsWith('epp-') || cat.includes('protecc')) return 'EPP';
  return 'MATERIALES';
}

export function buildInventoryPreviewSheets(
  company: Company | null,
  bcvRate: number,
  products: Product[],
  machineryAssets: MachineryAsset[],
  specialServices: import('./types').SpecialService[],
  group: InventoryExportGroup = 'ALL_SEPARATED'
): ExportPreviewSheet[] {
  const rate = bcvRate > 0 ? bcvRate : 45;
  const quimicos = products.filter((p) => classifyApkStockBucket(p) === 'QUIMICOS_LIMPIEZA').sort((a, b) => a.sku.localeCompare(b.sku));
  const epp = products.filter((p) => classifyApkStockBucket(p) === 'EPP_UNIFORMES').sort((a, b) => a.sku.localeCompare(b.sku));
  const materiales = products.filter((p) => classifyApkStockBucket(p) === 'MATERIALES_REPUESTOS').sort((a, b) => a.sku.localeCompare(b.sku));
  const nuevos = products.filter((p) => classifyUniformConditionTag(p) === 'UN24').sort((a, b) => a.sku.localeCompare(b.sku));
  const usados = products.filter((p) => classifyUniformConditionTag(p) === 'UM24').sort((a, b) => a.sku.localeCompare(b.sku));
  const oficina = products.filter((p) => classifyUniformConditionTag(p) === 'OFICINA').sort((a, b) => a.sku.localeCompare(b.sku));

  const prodHeaders = ['Código SKU', 'Rubro / Categoría', 'Descripción', 'UDM', 'Stock Actual', 'Stock Mínimo', 'Estado Stock', 'Costo Unit. USD', 'IVA %', 'Valor Total USD', 'Valor Total Bs.', 'Especificaciones'];
  const toProdRows = (list: Product[]): string[][] =>
    list.map((p) => {
      const val = p.currentStock * p.averageCostUsd;
      return [
        p.sku,
        p.category,
        p.description,
        p.uom,
        formatQty(p.currentStock),
        formatQty(p.minStock),
        p.currentStock <= p.minStock ? 'CRÍTICO' : 'ÓPTIMO',
        p.averageCostUsd.toFixed(2),
        String(p.ivaPercent),
        val.toFixed(2),
        (val * rate).toFixed(2),
        p.specs || '',
      ];
    });

  const sheets: ExportPreviewSheet[] = [];
  if (group === 'ALL_SEPARATED') {
    const sumRow = (label: string, list: Product[]) => {
      const val = list.reduce((s, p) => s + p.currentStock * p.averageCostUsd, 0);
      return [label, String(list.length), formatQty(list.reduce((s, p) => s + p.currentStock, 0)), String(list.filter((p) => p.currentStock <= p.minStock).length), val.toFixed(2), (val * rate).toFixed(2)];
    };
    sheets.push({
      sheetName: 'Resumen_Inventarios',
      headers: ['Inventario / Hoja', 'Artículos / Equipos', 'Unidades Totales', 'En Stock Crítico', 'Valoración USD', 'Valoración Bs. (BCV)'],
      rows: [
        sumRow('1. Químicos y Limpieza', quimicos),
        sumRow('2. EPP y Uniformes', epp),
        sumRow('3. Productos y Materiales', materiales),
        ['4. Maquinarias y Equipos', String(machineryAssets.length), formatQty(machineryAssets.reduce((s, m) => s + m.quantity, 0)), String(machineryAssets.filter((m) => m.status !== 'OPERATIVA').length), 'Ver hoja', `Operativas: ${machineryAssets.filter((m) => m.status === 'OPERATIVA').length}`],
        ['5. Servicios Especiales', String(specialServices.length), String(specialServices.filter((s) => s.status === 'EN_EJECUCION' || s.status === 'PROGRAMADO').length), '0', specialServices.reduce((s, x) => s + (x.billedAmountUsd || 0), 0).toFixed(2), (specialServices.reduce((s, x) => s + (x.billedAmountUsd || 0), 0) * rate).toFixed(2)],
      ],
    });
  }
  if (group === 'ALL_SEPARATED' || group === 'QUIMICOS_LIMPIEZA') {
    sheets.push({ sheetName: 'Quimicos_y_Limpieza', headers: prodHeaders, rows: toProdRows(quimicos) });
  }
  if (group === 'ALL_SEPARATED' || group === 'EPP_UNIFORMES') {
    sheets.push({ sheetName: 'EPP_y_Uniformes', headers: prodHeaders, rows: toProdRows(epp) });
  }
  if (group === 'ALL_SEPARATED' || group === 'MATERIALES_REPUESTOS') {
    sheets.push({ sheetName: 'Productos_y_Materiales', headers: prodHeaders, rows: toProdRows(materiales) });
  }
  if (group === 'UNIFORMES_UN24' || (group === 'ALL_SEPARATED' && nuevos.length > 0)) {
    sheets.push({ sheetName: 'Uniformes_Nuevos', headers: prodHeaders, rows: toProdRows(nuevos) });
  }
  if (group === 'UNIFORMES_UM24' || (group === 'ALL_SEPARATED' && usados.length > 0)) {
    sheets.push({ sheetName: 'Uniformes_Usados', headers: prodHeaders, rows: toProdRows(usados) });
  }
  if (group === 'OFICINA' || (group === 'ALL_SEPARATED' && oficina.length > 0)) {
    sheets.push({ sheetName: 'Oficina', headers: prodHeaders, rows: toProdRows(oficina) });
  }
  if (group === 'ALL_SEPARATED' || group === 'MAQUINARIAS') {
    sheets.push({
      sheetName: 'Maquinarias_y_Equipos',
      headers: ['Código Activo', 'Cód. Anterior', 'Categoría', 'Descripción', 'Modelo / Marca', 'Cantidad', 'Ubicación Actual', 'Estado', 'Observaciones'],
      rows: machineryAssets.map((m) => [m.code, m.previousCode || '', m.category, m.description, m.model || '', formatQty(m.quantity), m.currentLocation, m.status, m.observations || '']),
    });
  }
  if (group === 'ALL_SEPARATED' || group === 'SERVICIOS_ESPECIALES') {
    sheets.push({
      sheetName: 'Servicios_Especiales',
      headers: ['Código', 'Cliente', 'Ubicación', 'Fecha', 'Supervisor', 'Costo Est. USD', 'Facturado USD', 'Estado', 'Notas'],
      rows: specialServices.map((s) => [s.serviceCode, s.clientName, s.siteLocation, s.scheduledDate, s.supervisorName || '', (s.estimatedCostUsd || 0).toFixed(2), (s.billedAmountUsd || 0).toFixed(2), s.status, s.notes || '']),
    });
  }
  if (sheets.length === 0) {
    sheets.push({ sheetName: company?.shortName || 'Inventario', headers: prodHeaders, rows: [] });
  }
  return sheets;
}

export function exportMultiSheetXlsx(filename: string, sheets: ExportPreviewSheet[]): void {
  const wb = XLSX.utils.book_new();
  for (const s of sheets) {
    const aoa = [s.headers, ...s.rows];
    const ws = XLSX.utils.aoa_to_sheet(aoa);
    const safeName = s.sheetName.replace(/[:\\/?*\[\]]/g, '_').slice(0, 31) || 'Hoja';
    XLSX.utils.book_append_sheet(wb, ws, safeName);
  }
  const outName = filename.endsWith('.xlsx') ? filename : `${filename}.xlsx`;
  const ab = XLSX.write(wb, { bookType: 'xlsx', type: 'array' }) as ArrayBuffer;
  void saveBinaryFile(
    outName,
    new Uint8Array(ab),
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    'Libro Excel'
  );
}

export function exportInventoryXlsx(
  company: Company | null,
  bcvRate: number,
  products: Product[],
  machineryAssets: MachineryAsset[],
  specialServices: import('./types').SpecialService[],
  group: InventoryExportGroup = 'ALL_SEPARATED'
): string {
  const meta = INVENTORY_EXPORT_GROUPS.find((g) => g.code === group) || INVENTORY_EXPORT_GROUPS[0];
  const slug = (company?.shortName || 'Empresa').replace(/[^A-Za-z0-9]/g, '_');
  const filename = `${meta.fileSlug}_${slug}_${todayIso().replace(/-/g, '')}.xlsx`;
  const sheets = buildInventoryPreviewSheets(company, bcvRate, products, machineryAssets, specialServices, group);
  exportMultiSheetXlsx(filename, sheets);
  return filename;
}
