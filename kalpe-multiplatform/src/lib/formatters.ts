import type { Company, DeliveryNote, Worker, WorkerLoan, WorkspaceInviteCode } from './types';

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

/**
 * Strict company scoping for invite codes:
 * Matches codes tagged with `[EMP:SHORTNAME]` or whose label/code belongs to the active company.
 */
export function companyCodeTag(company: Company): string {
  const short = company.shortName.trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
  return `[EMP:${short || company.id.slice(0, 6).toUpperCase()}]`;
}

export function belongsToCompanyInviteCode(code: WorkspaceInviteCode, company: Company | null): boolean {
  if (!company) return false;
  const tag = companyCodeTag(company);
  const shortUpper = company.shortName.trim().toUpperCase();
  const nameUpper = company.name.trim().toUpperCase();
  const labelUpper = (code.label || '').toUpperCase();
  const codeUpper = (code.code || '').toUpperCase();
  return (
    labelUpper.includes(tag) ||
    (shortUpper.length >= 2 &&
      (labelUpper.includes(shortUpper) || codeUpper.startsWith(`${shortUpper}-`))) ||
    (nameUpper.length >= 3 && labelUpper.includes(nameUpper))
  );
}

export function exportRowsToCsv(filename: string, headers: string[], rows: Array<Array<string | number>>): void {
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

export function printDeliveryNoteDocument(note: DeliveryNote, company: Company | null, bcvRate: number): void {
  const win = window.open('', '_blank', 'width=900,height=720');
  if (!win) {
    window.print();
    return;
  }
  const rowsHtml = note.items
    .map(
      (item, idx) => `
      <tr>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;">${idx + 1}</td>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;font-family:monospace;">${item.sku || '—'}</td>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;">${item.description}</td>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;text-align:right;">${formatQty(item.quantity)} ${item.uom || ''}</td>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;text-align:right;font-family:monospace;">${formatUsd(item.unitCostUsd)}</td>
        <td style="padding:8px;border-bottom:1px solid #d0d5dd;text-align:right;font-family:monospace;">${formatUsd(item.quantity * item.unitCostUsd)}</td>
      </tr>`
    )
    .join('');

  win.document.write(`<!doctype html>
  <html lang="es">
  <head>
    <meta charset="utf-8" />
    <title>Nota ${note.controlNumber} — ${company?.name || 'Kálpe ERP'}</title>
    <style>
      body { font-family: 'Plus Jakarta Sans', system-ui, sans-serif; color: #111827; padding: 32px; }
      .header { display:flex; justify-content:space-between; border-bottom:2px solid #1B365D; padding-bottom:16px; margin-bottom:20px; }
      .badge { display:inline-block; padding:4px 10px; border-radius:999px; font-size:12px; font-weight:700; background:${note.status === 'ANULADA' ? '#FBEAEA' : '#E0F2EF'}; color:${note.status === 'ANULADA' ? '#B91C1C' : '#0F766E'}; }
      table { width:100%; border-collapse:collapse; margin-top:16px; font-size:13px; }
      th { background:#1B365D; color:#fff; text-align:left; padding:8px; }
      .signs { display:grid; grid-template-columns:repeat(3,1fr); gap:24px; margin-top:64px; text-align:center; font-size:12px; }
      .line { border-top:1px solid #4B5563; padding-top:8px; }
    </style>
  </head>
  <body>
    <div class="header">
      <div>
        <h1 style="margin:0;color:#1B365D;font-size:22px;">${company?.name || 'Kálpe ERP'}</h1>
        <p style="margin:4px 0 0;font-size:12px;color:#4B5563;">RIF: ${company?.rif || '—'} · ${company?.fiscalAddress || ''}</p>
      </div>
      <div style="text-align:right;">
        <div style="font-size:12px;color:#4B5563;">${note.noteType === 'RETORNO' ? 'NOTA DE RETORNO' : 'NOTA DE ENTREGA'}</div>
        <div style="font-size:20px;font-weight:700;font-family:monospace;">${note.controlNumber}</div>
        <span class="badge">${note.status}</span>
      </div>
    </div>
    <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px;font-size:13px;background:#F3F4F6;padding:12px;border-radius:8px;">
      <div><strong>Cliente / Sede:</strong> ${note.clientName}</div>
      <div><strong>Recibe:</strong> ${note.receiverName}</div>
      <div><strong>Despacha:</strong> ${note.dispatcherName}</div>
      <div><strong>Transporte:</strong> ${note.carrierName || 'Retiro en almacén'}</div>
      <div><strong>Tasa BCV:</strong> Bs. ${(note.bcvRateAtIssue || bcvRate).toFixed(2)}</div>
      <div><strong>Observaciones:</strong> ${note.notes || 'Sin observaciones'}</div>
    </div>
    ${note.status === 'ANULADA' ? `<div style="margin-top:12px;padding:10px;background:#FBEAEA;color:#B91C1C;border-radius:8px;font-size:13px;"><strong>ANULADA:</strong> ${note.voidReason}</div>` : ''}
    <table>
      <thead>
        <tr>
          <th>#</th><th>SKU</th><th>Descripción</th><th style="text-align:right;">Cantidad</th><th style="text-align:right;">Costo Unit.</th><th style="text-align:right;">Subtotal</th>
        </tr>
      </thead>
      <tbody>${rowsHtml}</tbody>
    </table>
    <div style="margin-top:16px;text-align:right;font-size:14px;">
      <div><strong>Total USD:</strong> <span style="font-family:monospace;">${formatUsd(note.totalUsd)}</span></div>
      <div style="color:#4B5563;font-size:12px;">Equivalente BCV: ${formatBs(note.totalUsd, note.bcvRateAtIssue || bcvRate)}</div>
    </div>
    <div class="signs">
      <div class="line">Despachado por<br/>${note.dispatcherName}</div>
      <div class="line">Transportado por<br/>${note.carrierName || '—'}</div>
      <div class="line">Recibido conforme<br/>${note.receiverName}</div>
    </div>
    <script>window.onload = () => { window.print(); };</script>
  </body>
  </html>`);
  win.document.close();
}
