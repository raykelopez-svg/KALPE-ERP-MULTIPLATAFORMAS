import type {
  ClientInvoice,
  Company,
  DeliveryNote,
  EppRecord,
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
  TransportTrip,
  VendorInvoice,
  Worker,
  WorkerLoan,
  WorkspaceAccessRequest,
  WorkspaceInviteCode,
} from './types';
import { NOTE_TEMPLATE_TYPES } from './types';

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

// ---------- GEO & MAPS HELPERS ----------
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
    /@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /[?&](?:q|ll|destination|origin)=(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)/,
    /^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*$/,
  ];
  for (const re of patterns) {
    const m = text.match(re);
    if (m) {
      const lat = Number(m[1]);
      const lng = Number(m[2]);
      if (Number.isFinite(lat) && Number.isFinite(lng) && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180) {
        return { lat, lng };
      }
    }
  }
  return null;
}

export function buildGoogleMapsDirectionsUrl(
  originLat: number,
  originLng: number,
  stops: Array<{ lat: number; lng: number; address?: string; name?: string }>
): string {
  const validStops = stops.filter(
    (s) => Number.isFinite(s.lat) && Number.isFinite(s.lng) && (s.lat !== 0 || s.lng !== 0)
  );
  if (validStops.length === 0) {
    const first = stops[0];
    const query = encodeURIComponent(first?.address || first?.name || 'Caracas, Venezuela');
    return `https://www.google.com/maps/search/?api=1&query=${query}`;
  }
  const dest = validStops[validStops.length - 1];
  const waypoints = validStops.slice(0, -1).map((s) => `${s.lat},${s.lng}`).join('|');
  const origin = `${originLat || 10.4806},${originLng || -66.9036}`;
  const base = `https://www.google.com/maps/dir/?api=1&origin=${origin}&destination=${dest.lat},${dest.lng}&travelmode=driving`;
  return waypoints ? `${base}&waypoints=${encodeURIComponent(waypoints)}` : base;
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

export function downloadTextFile(filename: string, content: string, mime = 'text/plain;charset=utf-8;'): void {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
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
  const logoSrc = company?.customLogoBase64?.startsWith('data:') ? company.customLogoBase64 : '/kalpe-logo-192.png';

  const metaHtml = metaPairs
    .map(([k, v]) => `<div><strong>${k}:</strong> ${v || '—'}</div>`)
    .join('');

  const flexDir = tpl.logoPosition === 'RIGHT' ? 'row-reverse' : 'row';

  return `
    <div style="font-family:'Plus Jakarta Sans',system-ui,sans-serif;color:#111827;font-size:${fontSize}px;">
      <div style="display:flex;justify-content:space-between;align-items:flex-start;border-bottom:3px solid ${primary};padding-bottom:14px;margin-bottom:16px;flex-direction:${flexDir};">
        <div style="display:flex;align-items:center;gap:12px;">
          <img src="${logoSrc}" style="width:${logoSize}px;height:${logoSize}px;object-fit:contain;border-radius:8px;border:1px solid #E5E7EB;padding:2px;" alt="Logo" />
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

function openPrintWindow(title: string, bodyHtml: string): void {
  const win = window.open('', '_blank', 'width=960,height=780');
  if (!win) {
    window.print();
    return;
  }
  win.document.write(`<!doctype html>
  <html lang="es">
  <head>
    <meta charset="utf-8" />
    <title>${title}</title>
    <style>
      body { margin: 0; padding: 26px 32px; background: #fff; }
      table { width:100%; border-collapse:collapse; margin-top:10px; font-size:0.92em; }
      th { background:#1B365D; color:#fff; text-align:left; padding:7px 8px; }
      td { padding:6px 8px; border-bottom:1px solid #D0D5DD; vertical-align:top; }
      .right { text-align:right; font-family:monospace; }
      @media print { body { padding: 10px; } }
    </style>
  </head>
  <body>${bodyHtml}<script>window.onload = () => { window.print(); };</script></body>
  </html>`);
  win.document.close();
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
  const rowsHtml = note.items
    .map(
      (item, idx) => `
      <tr>
        <td>${idx + 1}</td>
        ${tpl.showCodes ? `<td style="font-family:monospace;">${item.sku || '—'}</td>` : ''}
        <td>${item.description}</td>
        <td class="right">${formatQty(item.quantity)} ${item.uom || ''}</td>
        ${tpl.showPrices ? `<td class="right">${formatUsd(item.unitCostUsd)}</td><td class="right">${formatUsd(item.quantity * item.unitCostUsd)}</td>` : ''}
      </tr>`
    )
    .join('');

  const tableHtml = `
    ${note.status === 'ANULADA' ? `<div style="margin-bottom:12px;padding:10px;background:#FBEAEA;color:#B91C1C;border-radius:8px;"><strong>ANULADA:</strong> ${note.voidReason}</div>` : ''}
    <table>
      <thead><tr><th>#</th>${tpl.showCodes ? '<th>SKU</th>' : ''}<th>Descripción</th><th class="right">Cantidad</th>${tpl.showPrices ? '<th class="right">Costo Unit.</th><th class="right">Subtotal</th>' : ''}</tr></thead>
      <tbody>${rowsHtml}</tbody>
    </table>`;

  const totalsHtml = tpl.showPrices
    ? `<div style="margin-top:14px;text-align:right;">
        <div><strong>Total USD:</strong> <span style="font-family:monospace;font-size:1.15em;">${formatUsd(note.totalUsd)}</span></div>
        <div style="color:#4B5563;font-size:0.9em;">Equivalente BCV: ${formatBs(note.totalUsd, note.bcvRateAtIssue || bcvRate)}</div>
      </div>`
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
        ${tpl.showCodes ? `<td style="font-family:monospace;">${i.sku}</td>` : ''}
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
