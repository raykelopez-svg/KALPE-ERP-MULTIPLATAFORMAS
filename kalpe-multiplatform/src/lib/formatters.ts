import type {
  Company,
  DeliveryNote,
  MachineryMovement,
  PayrollRecord,
  Product,
  PurchaseRequest,
  TransportTrip,
  Worker,
  WorkerLoan,
  WorkspaceAccessRequest,
  WorkspaceInviteCode,
} from './types';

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

/**
 * Strict company isolation for workers:
 * Returns ONLY workers belonging to `activeCompanyId` PLUS workers currently
 * loaned INTO `activeCompanyId` via an active `WorkerLoan`.
 */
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

/**
 * Strict company scoping for invite codes matching Android:
 * 1) Explicit `companyId` field stored by Android (highest priority, strict!)
 * 2) `[EMP:SHORTNAME]` tag inside `label`
 * 3) Prefix match `${SHORTNAME}-` or explicit company name/shortName in `label` or `companyName`
 */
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
  const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

function openPrintWindow(title: string, bodyHtml: string): void {
  const win = window.open('', '_blank', 'width=940,height=760');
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
      body { font-family: 'Plus Jakarta Sans', system-ui, sans-serif; color: #111827; padding: 28px 34px; font-size: 13px; }
      .header { display:flex; justify-content:space-between; align-items:flex-start; border-bottom:3px solid #1B365D; padding-bottom:14px; margin-bottom:18px; }
      .brand { display:flex; align-items:center; gap:12px; }
      .logo { width:48px; height:48px; object-fit:contain; border-radius:8px; border:1px solid #E5E7EB; padding:2px; }
      .badge { display:inline-block; padding:3px 10px; border-radius:999px; font-size:11px; font-weight:700; background:#E0F2EF; color:#0F766E; }
      .badge-red { background:#FBEAEA; color:#B91C1C; }
      .meta { display:grid; grid-template-columns:1fr 1fr; gap:8px 20px; background:#F3F4F6; padding:12px 14px; border-radius:10px; margin-bottom:14px; }
      table { width:100%; border-collapse:collapse; margin-top:12px; font-size:12px; }
      th { background:#1B365D; color:#fff; text-align:left; padding:8px; }
      td { padding:7px 8px; border-bottom:1px solid #D0D5DD; vertical-align:top; }
      .right { text-align:right; font-family:monospace; }
      .totals { margin-top:16px; text-align:right; font-size:13px; }
      .signs { display:grid; grid-template-columns:repeat(3,1fr); gap:24px; margin-top:56px; text-align:center; font-size:11px; }
      .line { border-top:1px solid #4B5563; padding-top:8px; }
      .footer { margin-top:32px; border-top:1px solid #E5E7EB; padding-top:10px; font-size:11px; color:#6B7280; text-align:center; }
      @media print { body { padding: 12px; } }
    </style>
  </head>
  <body>${bodyHtml}<script>window.onload = () => { window.print(); };</script></body>
  </html>`);
  win.document.close();
}

export function printDeliveryNoteDocument(
  note: DeliveryNote,
  company: Company | null,
  bcvRate: number
): void {
  const rowsHtml = note.items
    .map(
      (item, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td style="font-family:monospace;">${item.sku || '—'}</td>
        <td>${item.description}</td>
        <td class="right">${formatQty(item.quantity)} ${item.uom || ''}</td>
        <td class="right">${formatUsd(item.unitCostUsd)}</td>
        <td class="right">${formatUsd(item.quantity * item.unitCostUsd)}</td>
      </tr>`
    )
    .join('');

  const typeLabel = note.noteType === 'RETORNO' ? 'NOTA DE RETORNO A ALMACÉN' : 'NOTA DE ENTREGA';
  const badgeCls = note.status === 'ANULADA' ? 'badge badge-red' : 'badge';

  openPrintWindow(
    `${typeLabel} ${note.controlNumber}`,
    `<div class="header">
      <div class="brand">
        <img src="/kalpe-logo-192.png" class="logo" alt="Kalpe" />
        <div>
          <h1 style="margin:0;color:#1B365D;font-size:20px;">${company?.name || 'Kalpe ERP'}</h1>
          <div style="font-size:11px;color:#4B5563;">RIF: ${company?.rif || '—'} · ${company?.fiscalAddress || ''}</div>
        </div>
      </div>
      <div style="text-align:right;">
        <div style="font-size:11px;color:#4B5563;font-weight:700;">${typeLabel}</div>
        <div style="font-size:18px;font-weight:800;font-family:monospace;">${note.controlNumber}</div>
        <span class="${badgeCls}">${note.status}</span>
      </div>
    </div>
    <div class="meta">
      <div><strong>Cliente / Sede:</strong> ${note.clientName}</div>
      <div><strong>Fecha / Emisión:</strong> ${formatTimestamp(note.createdAt)}</div>
      <div><strong>Recibe:</strong> ${note.receiverName}</div>
      <div><strong>Despacha:</strong> ${note.dispatcherName}</div>
      <div><strong>Transporte:</strong> ${note.carrierName || 'Retiro en almacén'}</div>
      <div><strong>Modalidad:</strong> ${note.serviceType || 'FIJO'} · ${note.noteScope || 'MATERIALES'}</div>
      <div><strong>Tasa BCV:</strong> Bs. ${(note.bcvRateAtIssue || bcvRate).toFixed(2)}</div>
      <div><strong>Despacho:</strong> ${note.dispatchStatus || 'SIN_DESPACHO'}</div>
      <div style="grid-column:1 / -1;"><strong>Observaciones:</strong> ${note.notes || 'Sin observaciones'}</div>
    </div>
    ${note.status === 'ANULADA' ? `<div style="margin-bottom:12px;padding:10px;background:#FBEAEA;color:#B91C1C;border-radius:8px;"><strong>ANULADA:</strong> ${note.voidReason}</div>` : ''}
    <table>
      <thead><tr><th>#</th><th>SKU</th><th>Descripción</th><th class="right">Cantidad</th><th class="right">Costo Unit.</th><th class="right">Subtotal</th></tr></thead>
      <tbody>${rowsHtml}</tbody>
    </table>
    <div class="totals">
      <div><strong>Total USD:</strong> <span style="font-family:monospace;font-size:15px;">${formatUsd(note.totalUsd)}</span></div>
      <div style="color:#4B5563;font-size:12px;">Equivalente BCV: ${formatBs(note.totalUsd, note.bcvRateAtIssue || bcvRate)}</div>
    </div>
    <div class="signs">
      <div class="line"><strong>ENTREGADO POR</strong><br/>${note.dispatcherName}</div>
      <div class="line"><strong>TRANSPORTADO POR</strong><br/>${note.carrierName || '—'}</div>
      <div class="line"><strong>RECIBIDO CONFORME</strong><br/>${note.receiverName}</div>
    </div>
    ${company?.pdfFooterNote ? `<div class="footer">${company.pdfFooterNote}</div>` : ''}`
  );
}

export function printPurchaseOrderDocument(
  req: PurchaseRequest,
  company: Company | null,
  bcvRate: number
): void {
  const rowsHtml = req.items
    .map(
      (i, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td style="font-family:monospace;">${i.sku || '—'}</td>
        <td>${i.description}</td>
        <td class="right">${formatQty(i.quantity)} ${i.uom || ''}</td>
        <td class="right">${formatUsd(i.unitCostUsd)}</td>
        <td class="right">${formatUsd(i.quantity * i.unitCostUsd)}</td>
      </tr>`
    )
    .join('');

  openPrintWindow(
    `Orden de Compra ${req.requestCode}`,
    `<div class="header">
      <div class="brand">
        <img src="/kalpe-logo-192.png" class="logo" alt="Kalpe" />
        <div>
          <h1 style="margin:0;color:#1B365D;font-size:20px;">${company?.name || 'Kalpe ERP'}</h1>
          <div style="font-size:11px;color:#4B5563;">RIF: ${company?.rif || '—'}</div>
        </div>
      </div>
      <div style="text-align:right;">
        <div style="font-size:11px;color:#4B5563;font-weight:700;">ORDEN / SOLICITUD DE COMPRA</div>
        <div style="font-size:18px;font-weight:800;font-family:monospace;">${req.requestCode}</div>
        <span class="badge">${req.status}</span>
      </div>
    </div>
    <div class="meta">
      <div><strong>Título:</strong> ${req.title}</div>
      <div><strong>Proveedor:</strong> ${req.supplierName}</div>
      <div><strong>Solicitante:</strong> ${req.requesterName}</div>
      <div><strong>Urgencia:</strong> ${req.urgency}</div>
      <div style="grid-column:1 / -1;"><strong>Justificación:</strong> ${req.justification || '—'}</div>
    </div>
    <table>
      <thead><tr><th>#</th><th>SKU</th><th>Descripción</th><th class="right">Cantidad</th><th class="right">Precio Unit.</th><th class="right">Subtotal</th></tr></thead>
      <tbody>${rowsHtml}</tbody>
    </table>
    <div class="totals">
      <div>Subtotal: <strong>${formatUsd(req.subtotalUsd)}</strong></div>
      <div>IVA: <strong>${formatUsd(req.ivaUsd)}</strong></div>
      <div>Retención IVA: <strong>-${formatUsd(req.withholdingUsd)}</strong></div>
      <div style="font-size:15px;margin-top:4px;">Total Neto: <strong>${formatUsd(req.totalUsd)}</strong></div>
      <div style="font-size:11px;color:#4B5563;">${formatBs(req.totalUsd, bcvRate)}</div>
    </div>
    <div class="signs">
      <div class="line"><strong>SOLICITADO POR</strong><br/>${req.requesterName}</div>
      <div class="line"><strong>APROBADO GERENCIA</strong><br/>${req.approverNotes || 'Firma y Sello'}</div>
      <div class="line"><strong>RECEPCIÓN ALMACÉN</strong><br/>Fecha y Firma</div>
    </div>`
  );
}

export function printPayrollReceiptDocument(
  rec: PayrollRecord,
  company: Company | null
): void {
  openPrintWindow(
    `Recibo Nómina ${rec.workerName} ${rec.periodLabel}`,
    `<div class="header">
      <div class="brand">
        <img src="/kalpe-logo-192.png" class="logo" alt="Kalpe" />
        <div>
          <h1 style="margin:0;color:#1B365D;font-size:20px;">${company?.name || 'Kalpe ERP'}</h1>
          <div style="font-size:11px;color:#4B5563;">RIF: ${company?.rif || '—'}</div>
        </div>
      </div>
      <div style="text-align:right;">
        <div style="font-size:11px;color:#4B5563;font-weight:700;">RECIBO DE PAGO DE NÓMINA</div>
        <div style="font-size:15px;font-weight:800;">${rec.periodLabel}</div>
        <span class="badge">${rec.status}</span>
      </div>
    </div>
    <div class="meta">
      <div><strong>Trabajador:</strong> ${rec.workerName}</div>
      <div><strong>Cédula:</strong> ${rec.workerCedula}</div>
      <div><strong>Cargo:</strong> ${rec.role}</div>
      <div><strong>Centro / Sede:</strong> ${rec.workCenter}</div>
      <div><strong>Motivo:</strong> ${rec.settlementReason || 'REGULAR'}</div>
      <div><strong>Referencia:</strong> ${rec.paymentRef || '—'}</div>
    </div>
    <table>
      <thead><tr><th>Concepto</th><th class="right">Asignación USD</th><th class="right">Deducción USD</th></tr></thead>
      <tbody>
        <tr><td>Salario Base</td><td class="right">${formatUsd(rec.baseSalaryUsd)}</td><td class="right">—</td></tr>
        <tr><td>Cestaticket</td><td class="right">${formatUsd(rec.cestaticketUsd || 0)}</td><td class="right">—</td></tr>
        <tr><td>Bonos / Otros</td><td class="right">${formatUsd((rec.bonusesUsd || 0) + (rec.nonSalaryBonusesUsd || 0))}</td><td class="right">—</td></tr>
        <tr><td>Deducciones</td><td class="right">—</td><td class="right">${formatUsd(rec.deductionsUsd)}</td></tr>
      </tbody>
    </table>
    <div class="totals">
      <div style="font-size:16px;">Neto a Cobrar: <strong>${formatUsd(rec.netPayUsd)}</strong></div>
      <div style="font-size:12px;color:#4B5563;">Equivalente BCV (${(rec.bcvRate || 1).toFixed(2)}): ${formatBs(rec.netPayUsd, rec.bcvRate || 1)}</div>
    </div>
    <div class="signs">
      <div class="line"><strong>EMITIDO POR RRHH</strong></div>
      <div class="line"><strong>APROBADO GERENCIA</strong></div>
      <div class="line"><strong>RECIBÍ CONFORME</strong><br/>${rec.workerName}</div>
    </div>`
  );
}

export function printMachineryMovementDocument(
  mv: MachineryMovement,
  company: Company | null
): void {
  openPrintWindow(
    `${mv.movementType} ${mv.controlNumber}`,
    `<div class="header">
      <div class="brand">
        <img src="/kalpe-logo-192.png" class="logo" alt="Kalpe" />
        <div>
          <h1 style="margin:0;color:#1B365D;font-size:20px;">${company?.name || 'Kalpe ERP'}</h1>
          <div style="font-size:11px;color:#4B5563;">RIF: ${company?.rif || '—'}</div>
        </div>
      </div>
      <div style="text-align:right;">
        <div style="font-size:11px;color:#4B5563;font-weight:700;">${mv.movementType === 'RETIRO' ? 'NOTA DE RETIRO (RT)' : 'NOTA DE TRASLADO (TR)'}</div>
        <div style="font-size:18px;font-weight:800;font-family:monospace;">${mv.controlNumber}</div>
      </div>
    </div>
    <div class="meta">
      <div><strong>Equipo:</strong> ${mv.assetCode} — ${mv.assetDescription}</div>
      <div><strong>Estado resultante:</strong> ${mv.resultingStatus}</div>
      <div><strong>Origen:</strong> ${mv.originLocation}</div>
      <div><strong>Destino:</strong> ${mv.destinationLocation}</div>
      <div><strong>Transporte:</strong> ${mv.transportName || '—'}</div>
      <div><strong>Motivo:</strong> ${mv.reason || '—'}</div>
      <div style="grid-column:1 / -1;"><strong>Observaciones:</strong> ${mv.notes || '—'}</div>
    </div>
    <div class="signs">
      <div class="line"><strong>DESPACHADO POR</strong><br/>${mv.dispatcherName}</div>
      <div class="line"><strong>TRANSPORTADO POR</strong><br/>${mv.transportName || '—'}</div>
      <div class="line"><strong>RECIBIDO POR</strong><br/>${mv.receiverName || '—'}</div>
    </div>`
  );
}

export function printTransportSheetDocument(
  trip: TransportTrip,
  company: Company | null
): void {
  openPrintWindow(
    `Hoja de Ruta ${trip.tripCode}`,
    `<div class="header">
      <div class="brand">
        <img src="/kalpe-logo-192.png" class="logo" alt="Kalpe" />
        <div>
          <h1 style="margin:0;color:#1B365D;font-size:20px;">${company?.name || 'Kalpe ERP'}</h1>
          <div style="font-size:11px;color:#4B5563;">RIF: ${company?.rif || '—'}</div>
        </div>
      </div>
      <div style="text-align:right;">
        <div style="font-size:11px;color:#4B5563;font-weight:700;">HOJA DE RUTA Y DESPACHO</div>
        <div style="font-size:18px;font-weight:800;font-family:monospace;">${trip.tripCode}</div>
        <span class="badge">${trip.status}</span>
      </div>
    </div>
    <div class="meta">
      <div><strong>Chofer:</strong> ${trip.driverName}</div>
      <div><strong>Vehículo / Placa:</strong> ${trip.vehicleName} (${trip.vehiclePlate})</div>
      <div><strong>Origen:</strong> ${trip.originName}</div>
      <div><strong>Destino:</strong> ${trip.destinationName} ${trip.destinationAddress ? '— ' + trip.destinationAddress : ''}</div>
      <div><strong>Fecha:</strong> ${trip.tripDate || '—'}</div>
      <div><strong>Horarios:</strong> Salida ${trip.departureTime || '—'} · Llegada ${trip.arrivalTime || '—'} · Retorno ${trip.returnTime || '—'}</div>
      <div><strong>Distancia:</strong> ${trip.distanceKm || 0} km</div>
      <div><strong>Costos:</strong> Combustible ${formatUsd(trip.fuelCostUsd || 0)} · Peajes ${formatUsd(trip.tollCostUsd || 0)}</div>
      <div style="grid-column:1 / -1;"><strong>Propósito:</strong> ${trip.purpose || '—'}</div>
      <div style="grid-column:1 / -1;"><strong>Notas:</strong> ${trip.notes || '—'}</div>
    </div>
    <div class="signs">
      <div class="line"><strong>CHOFER</strong><br/>${trip.driverName}</div>
      <div class="line"><strong>SEGURIDAD / GARITA</strong></div>
      <div class="line"><strong>RECEPCIÓN DESTINO</strong></div>
    </div>`
  );
}
