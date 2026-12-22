import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { CheckCircle2, Plus, Printer, RotateCcw, Trash2, XCircle } from 'lucide-react';
import type { DocumentLineItem, ErpRole, ErpSnapshot, InterCompanyStockRequest, WorkerLoan } from '../../lib/types';
import {
  approveInterCompanyRequest,
  createMultiItemInterCompanyRequest,
  createWorkerLoan,
  decideWorkerLoan,
  finalizeWorkerLoan,
  rejectInterCompanyRequest,
} from '../../lib/erpService';
import { formatQty, formatUsd, normalizeSearch, printHtmlDocument, resolveCompanyLogoSrc, todayIso } from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  TabPills,
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const GroupLoansModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'workers' | 'stock'>('workers');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  const [loanModal, setLoanModal] = useState(false);
  const [stockModal, setStockModal] = useState(false);

  // Rejection modal with custom reason
  const [rejectTarget, setRejectTarget] = useState<InterCompanyStockRequest | null>(null);
  const [rejectReason, setRejectReason] = useState('');

  // Worker loan form
  const [workerId, setWorkerId] = useState('');
  const [borrowCmpId, setBorrowCmpId] = useState('');
  const [durType, setDurType] = useState<WorkerLoan['durationType']>('TEMPORAL');
  const [targetClient, setTargetClient] = useState('');
  const [startDate, setStartDate] = useState(todayIso());
  const [endDate, setEndDate] = useState('');
  const [loanNotes, setLoanNotes] = useState('');

  // Multi-item Stock request form
  const [srcCmpId, setSrcCmpId] = useState('');
  const [srcProdId, setSrcProdId] = useState('');
  const [reqQty, setReqQty] = useState('1');
  const [stockCart, setStockCart] = useState<DocumentLineItem[]>([]);
  const [reqNotes, setReqNotes] = useState('');

  const loans = useMemo(
    () => snapshot.workerLoans.filter((l) => l.hiringCompanyId === cid || l.borrowingCompanyId === cid),
    [snapshot.workerLoans, cid]
  );
  const stockReqs = useMemo(
    () => snapshot.interCompanyRequests.filter((r) => r.sourceCompanyId === cid || r.requestingCompanyId === cid),
    [snapshot.interCompanyRequests, cid]
  );

  const filteredLoans = useMemo(() => {
    const q = normalizeSearch(search);
    return loans.filter(
      (l) =>
        (statusFilter === 'TODOS' || l.status === statusFilter) &&
        (!q || normalizeSearch(`${l.workerName} ${l.workerCedula} ${l.hiringCompanyName} ${l.borrowingCompanyName}`).includes(q))
    );
  }, [loans, search, statusFilter]);

  const filteredStock = useMemo(() => {
    const q = normalizeSearch(search);
    return stockReqs.filter(
      (r) =>
        (statusFilter === 'TODOS' || r.status === statusFilter) &&
        (!q || normalizeSearch(`${r.requestCode} ${r.requestingCompanyName} ${r.sourceCompanyName} ${r.notes}`).includes(q))
    );
  }, [stockReqs, search, statusFilter]);

  const ownActiveWorkers = useMemo(() => snapshot.workers.filter((w) => w.companyId === cid && w.status === 'ACTIVO'), [snapshot.workers, cid]);
  const otherCompanies = useMemo(() => snapshot.companies.filter((c) => c.id !== cid), [snapshot.companies, cid]);
  const srcProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === srcCmpId), [snapshot.products, srcCmpId]);

  const addItemToStockCart = () => {
    const prod = srcProducts.find((p) => p.id === srcProdId);
    const qty = parseFloat(reqQty) || 0;
    if (!prod || qty <= 0) {
      onNotify('Selecciona un producto y una cantidad mayor a 0.', 'error');
      return;
    }
    setStockCart((prev) => {
      const idx = prev.findIndex((i) => i.productId === prod.id);
      if (idx >= 0) {
        return prev.map((it, i) => (i === idx ? { ...it, quantity: Number((it.quantity + qty).toFixed(2)) } : it));
      }
      return [
        ...prev,
        {
          productId: prod.id,
          sku: prod.sku,
          description: prod.description,
          uom: prod.uom,
          quantity: qty,
          unitCostUsd: prod.averageCostUsd,
          ivaPercent: prod.ivaPercent,
        },
      ];
    });
    setReqQty('1');
  };

  const submitLoan = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = ownActiveWorkers.find((x) => x.id === workerId);
    const dst = otherCompanies.find((c) => c.id === borrowCmpId);
    if (!w || !dst) return;
    setBusy(true);
    try {
      await createWorkerLoan(db, wsId, user, role, {
        worker: w,
        borrowingCompany: dst,
        durationType: durType,
        targetClientName: targetClient,
        startDate,
        endDate,
        notes: loanNotes,
      });
      onNotify('Préstamo de personal solicitado.');
      setLoanModal(false);
    } finally {
      setBusy(false);
    }
  };

  const submitStockReq = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company) return;
    const src = otherCompanies.find((c) => c.id === srcCmpId);
    if (!src) return;

    let finalItems = stockCart;
    if (finalItems.length === 0 && srcProdId) {
      const prod = srcProducts.find((p) => p.id === srcProdId);
      const qty = parseFloat(reqQty) || 0;
      if (prod && qty > 0) {
        finalItems = [
          {
            productId: prod.id,
            sku: prod.sku,
            description: prod.description,
            uom: prod.uom,
            quantity: qty,
            unitCostUsd: prod.averageCostUsd,
            ivaPercent: prod.ivaPercent,
          },
        ];
      }
    }
    if (finalItems.length === 0) {
      onNotify('Agrega al menos un ítem al carrito de transferencia.', 'error');
      return;
    }

    setBusy(true);
    try {
      const mappedItems = finalItems
        .map((it) => {
          const product = srcProducts.find((p) => p.id === it.productId);
          return product ? { product, quantity: it.quantity } : null;
        })
        .filter((x): x is { product: typeof srcProducts[number]; quantity: number } => Boolean(x));
      if (mappedItems.length === 0) {
        onNotify('No se encontraron los productos seleccionados en la empresa origen.', 'error');
        return;
      }
      const createdCount = await createMultiItemInterCompanyRequest(
        db,
        wsId,
        user,
        src,
        company,
        mappedItems,
        reqNotes
      );
      onNotify(`Solicitud interempresa enviada (${createdCount} ítems).`);
      setStockCart([]);
      setReqNotes('');
      setStockModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error enviando solicitud', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleApproveStock = async (req: InterCompanyStockRequest) => {
    setBusy(true);
    try {
      await approveInterCompanyRequest(db, wsId, user, role, req, snapshot.products);
      onNotify(`Transferencia ${req.requestCode} aprobada y movida en Kardex.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error transfiriendo stock', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmRejectStock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!rejectTarget) return;
    setBusy(true);
    try {
      await rejectInterCompanyRequest(
        db,
        wsId,
        user,
        role,
        rejectTarget,
        rejectReason.trim() || 'Rechazado por Gerencia'
      );
      onNotify(`Solicitud ${rejectTarget.requestCode} rechazada.`);
      setRejectTarget(null);
      setRejectReason('');
    } finally {
      setBusy(false);
    }
  };

  const printInternalTransferNote = (req: InterCompanyStockRequest) => {
    const logoSrc = company ? resolveCompanyLogoSrc(company) : '';
    const totalUsd = req.items.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0);
    const rowsHtml = req.items
      .map(
        (it) =>
          `<tr><td>${it.sku}</td><td>${it.description}</td><td style="text-align:right">${formatQty(it.quantity)} ${it.uom}</td><td style="text-align:right">${formatUsd(it.unitCostUsd)}</td><td style="text-align:right">${formatUsd(it.quantity * it.unitCostUsd)}</td></tr>`
      )
      .join('');
    const html = `<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>Nota Interna ${req.requestCode}</title>
      <style>body{font-family:'Plus Jakarta Sans',system-ui,sans-serif;padding:28px;color:#0F172A;} .hdr{display:flex;justify-content:space-between;align-items:center;border-bottom:2px solid #1B365D;padding-bottom:10px;margin-bottom:16px;} table{width:100%;border-collapse:collapse;font-size:12px;margin-top:14px;} th{background:#1B365D;color:#fff;padding:7px;text-align:left;} td{padding:7px;border-bottom:1px solid #e2e8f0;} .sigs{display:grid;grid-template-columns:1fr 1fr 1fr;gap:24px;margin-top:48px;text-align:center;font-size:11px;} .sigline{border-top:1px solid #334155;padding-top:6px;}</style></head>
      <body><div class="hdr"><div style="display:flex;align-items:center;gap:12px;">${logoSrc ? `<img src="${logoSrc}" style="height:44px;object-fit:contain;"/>` : ''}<div><div style="font-weight:800;font-size:16px;">NOTA INTERNA DE TRANSFERENCIA INTEREMPRESA</div><div style="font-size:11px;color:#475569;">Grupo Corporativo Kalpe · Fecha: ${todayIso()}</div></div></div><div style="text-align:right;"><div style="font-size:15px;font-weight:800;color:#1B365D;">${req.requestCode}</div><div style="font-size:11px;font-weight:700;">${req.status}</div></div></div>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px;background:#f8fafc;padding:12px;border-radius:10px;font-size:12px;">
        <div><strong>Empresa Origen (Entrega):</strong><br/>${req.sourceCompanyName}</div>
        <div><strong>Empresa Receptora (Recibe):</strong><br/>${req.requestingCompanyName}</div>
      </div>
      ${req.notes ? `<p style="font-size:12px;margin-top:10px;"><strong>Observaciones:</strong> ${req.notes}</p>` : ''}
      <table><thead><tr><th>SKU</th><th>Descripción</th><th style="text-align:right">Cantidad</th><th style="text-align:right">Costo Unit.</th><th style="text-align:right">Subtotal</th></tr></thead><tbody>${rowsHtml}</tbody></table>
      <div style="text-align:right;margin-top:12px;font-size:14px;font-weight:800;">Total Valor Transferido: ${formatUsd(totalUsd)}</div>
      <div class="sigs"><div class="sigline">Entregado por (${req.sourceCompanyName})</div><div class="sigline">Aprobado por Gerencia</div><div class="sigline">Recibido por (${req.requestingCompanyName})</div></div>
      <script>window.onload=()=>window.print();</script></body></html>`;
    printHtmlDocument(`Nota Interna ${req.requestCode}`, html);
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Préstamos y Grupo Interempresa"
        subtitle={`Transferencia controlada de personal y stock multi-ítem entre empresas del grupo (${company?.shortName || ''})`}
        actions={
          <button
            type="button"
            onClick={() => {
              if (tab === 'workers') {
                setWorkerId(ownActiveWorkers[0]?.id || '');
                setBorrowCmpId(otherCompanies[0]?.id || '');
                setLoanModal(true);
              } else {
                const first = otherCompanies[0]?.id || '';
                setSrcCmpId(first);
                setSrcProdId('');
                setStockCart([]);
                setStockModal(true);
              }
            }}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            <Plus className="h-3.5 w-3.5" /> {tab === 'workers' ? 'Prestar personal' : 'Solicitar stock'}
          </button>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Préstamos Activos" value={String(loans.filter((l) => l.status === 'ACTIVO').length)} tone="emerald" />
        <StatTile label="Préstamos Pendientes" value={String(loans.filter((l) => l.status === 'PENDIENTE').length)} tone="amber" />
        <StatTile label="Stock Inter. Pend." value={String(stockReqs.filter((r) => r.status === 'PENDIENTE').length)} tone="primary" />
        <StatTile label="Empresas en Grupo" value={String(snapshot.companies.length)} />
      </div>

      <div data-tour-id="grouploans_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
            setStatusFilter('TODOS');
          }}
          tabs={[
            { id: 'workers', label: 'Préstamos de Personal', count: loans.length },
            { id: 'stock', label: 'Stock entre Empresas', count: stockReqs.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar trabajador, empresa o código...">
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          <option value="PENDIENTE">Pendiente</option>
          {tab === 'workers' ? (
            <>
              <option value="ACTIVO">Activo</option>
              <option value="FINALIZADO">Finalizado</option>
            </>
          ) : (
            <option value="APROBADA">Aprobada</option>
          )}
          <option value="RECHAZADA">Rechazado</option>
        </select>
      </SearchFilterBar>

      {tab === 'workers' &&
        (filteredLoans.length === 0 ? (
          <EmptyState title="Sin préstamos de personal" subtitle="Solicita un préstamo temporal o por servicio hacia otra empresa del grupo." />
        ) : (
          <div className="space-y-2.5">
            {filteredLoans.map((l) => (
              <div key={l.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold">{l.workerName}</span>
                    <StatusBadge label={l.status} tone={l.status === 'ACTIVO' ? 'emerald' : l.status === 'PENDIENTE' ? 'amber' : 'neutral'} />
                    <StatusBadge label={l.durationType} tone="primary" />
                  </div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    {l.hiringCompanyName} → <strong>{l.borrowingCompanyName}</strong> · Inicio {l.startDate}
                    {l.endDate ? ` · Fin ${l.endDate}` : ''}
                  </div>
                  {l.notes && <div className="text-[11px] text-kalpe-inkMuted">{l.notes}</div>}
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {l.status === 'PENDIENTE' && getRoleCapabilities(snapshot.workspace, user.uid, role).canManageWorkerLoans && (
                    <>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void decideWorkerLoan(db, wsId, user, role, l, 'ACTIVO').then(() => onNotify('Préstamo aprobado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                        className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Aprobar
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void decideWorkerLoan(db, wsId, user, role, l, 'RECHAZADO').then(() => onNotify('Préstamo rechazado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                        className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Rechazar
                      </button>
                    </>
                  )}
                  {l.status === 'ACTIVO' && getRoleCapabilities(snapshot.workspace, user.uid, role).canManageWorkerLoans && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void finalizeWorkerLoan(db, wsId, user, role, l).then(() => onNotify('Trabajador retornado a su empresa de origen.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"
                    >
                      <RotateCcw className="h-3.5 w-3.5" /> Finalizar retorno
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'stock' &&
        (filteredStock.length === 0 ? (
          <EmptyState title="Sin solicitudes de stock interempresa" subtitle="Pide insumos a otra empresa del grupo con transferencia automática en Kardex." />
        ) : (
          <div className="space-y-2.5">
            {filteredStock.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{r.requestCode}</span>
                    <StatusBadge label={r.status} tone={r.status === 'APROBADA' ? 'emerald' : r.status === 'RECHAZADA' ? 'crimson' : 'amber'} />
                    <StatusBadge label={`${r.items.length} ítem(s)`} tone="neutral" />
                  </div>
                  <div className="mt-1 font-bold">
                    {r.sourceCompanyName} → {r.requestingCompanyName}
                  </div>
                  <div className="text-[11px] text-kalpe-inkMuted">{r.items.map((i) => `${formatQty(i.quantity)}x ${i.description}`).join(', ')}</div>
                  {r.notes && <div className="text-[11px] text-kalpe-inkMuted">Obs: {r.notes}</div>}
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {r.status === 'APROBADA' && (
                    <button
                      type="button"
                      onClick={() => printInternalTransferNote(r)}
                      className="inline-flex items-center gap-1 rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"
                    >
                      <Printer className="h-3.5 w-3.5" /> Nota Interna PDF
                    </button>
                  )}
                  {r.status === 'PENDIENTE' && (
                    <>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleApproveStock(r)}
                        className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Aprobar y Transferir
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => {
                          setRejectTarget(r);
                          setRejectReason('');
                        }}
                        className="rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Rechazar
                      </button>
                    </>
                  )}
                </div>
              </div>
            ))}
          </div>
        ))}

      <ModalDialog open={loanModal} title="Solicitar Préstamo de Personal" size="md" onClose={() => setLoanModal(false)}>
        <form onSubmit={submitLoan} className="space-y-3">
          <Field label="Trabajador activo de origen *">
            <select required value={workerId} onChange={(e) => setWorkerId(e.target.value)} className={inputCls}>
              {ownActiveWorkers.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.fullName} ({w.role})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Empresa receptora *">
            <select required value={borrowCmpId} onChange={(e) => setBorrowCmpId(e.target.value)} className={inputCls}>
              {otherCompanies.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Duración">
              <select value={durType} onChange={(e) => setDurType(e.target.value as WorkerLoan['durationType'])} className={inputCls}>
                <option value="TEMPORAL">Temporal</option>
                <option value="POR_SERVICIO">Por servicio</option>
                <option value="INDEFINIDO">Indefinido</option>
              </select>
            </Field>
            <Field label="Cliente / Sede destino">
              <input value={targetClient} onChange={(e) => setTargetClient(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Inicio">
              <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} />
            </Field>
            {durType !== 'INDEFINIDO' && (
              <Field label="Fin estimado">
                <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} />
              </Field>
            )}
          </div>
          <Field label="Notas">
            <input value={loanNotes} onChange={(e) => setLoanNotes(e.target.value)} className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setLoanModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Solicitar</button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog open={stockModal} title="Solicitar Stock Multi-Ítem a Otra Empresa" size="lg" onClose={() => setStockModal(false)}>
        <form onSubmit={submitStockReq} className="space-y-3">
          <Field label="Empresa que presta *">
            <select
              required
              value={srcCmpId}
              onChange={(e) => {
                setSrcCmpId(e.target.value);
                setSrcProdId('');
                setStockCart([]);
              }}
              className={inputCls}
            >
              {otherCompanies.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </Field>
          <div className="grid gap-2 sm:grid-cols-12">
            <div className="sm:col-span-7">
              <Field label="Producto del almacén origen">
                <select value={srcProdId} onChange={(e) => setSrcProdId(e.target.value)} className={inputCls}>
                  <option value="">-- Seleccionar producto --</option>
                  {srcProducts.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.sku} — {p.description} (Disp: {formatQty(p.currentStock)} {p.uom})
                    </option>
                  ))}
                </select>
              </Field>
            </div>
            <div className="sm:col-span-3">
              <Field label="Cantidad">
                <input type="number" step="0.01" min="0.01" value={reqQty} onChange={(e) => setReqQty(e.target.value)} className={inputCls} />
              </Field>
            </div>
            <div className="flex items-end sm:col-span-2">
              <button
                type="button"
                onClick={addItemToStockCart}
                className="w-full rounded-xl bg-kalpe-primary/15 px-3 py-2 text-xs font-bold text-kalpe-primary hover:bg-kalpe-primary/25"
              >
                + Añadir
              </button>
            </div>
          </div>

          {stockCart.length > 0 && (
            <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3 text-xs">
              <div className="font-bold">Ítems en la transferencia ({stockCart.length})</div>
              {stockCart.map((it, idx) => (
                <div key={it.productId} className="flex items-center justify-between gap-2 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5">
                  <div className="min-w-0 flex-1 truncate">
                    <span className="font-mono font-bold text-kalpe-primary">{it.sku}</span> {it.description}
                  </div>
                  <div className="flex items-center gap-2 font-mono">
                    <strong>
                      {formatQty(it.quantity)} {it.uom}
                    </strong>
                    <button
                      type="button"
                      onClick={() => setStockCart((prev) => prev.filter((_, i) => i !== idx))}
                      className="text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          <Field label="Motivo / Observaciones">
            <input value={reqNotes} onChange={(e) => setReqNotes(e.target.value)} placeholder="Reposición urgente de sede..." className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setStockModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
              Enviar solicitud ({stockCart.length || (srcProdId ? 1 : 0)} ítems)
            </button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog
        open={Boolean(rejectTarget)}
        title={`Rechazar Solicitud ${rejectTarget?.requestCode || ''}`}
        size="sm"
        onClose={() => setRejectTarget(null)}
      >
        <form onSubmit={confirmRejectStock} className="space-y-3">
          <Field label="Motivo del rechazo *">
            <input
              required
              minLength={3}
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              placeholder="Ej: Stock comprometido en otro cliente"
              className={inputCls}
            />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRejectTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">Confirmar Rechazo</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
