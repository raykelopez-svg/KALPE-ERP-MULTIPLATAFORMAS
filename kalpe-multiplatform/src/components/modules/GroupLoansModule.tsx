import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { CheckCircle2, Plus, RotateCcw, XCircle } from 'lucide-react';
import type { ErpRole, ErpSnapshot, InterCompanyStockRequest, WorkerLoan } from '../../lib/types';
import {
  approveInterCompanyRequest,
  createInterCompanyRequest,
  createWorkerLoan,
  decideWorkerLoan,
  finalizeWorkerLoan,
  rejectInterCompanyRequest,
} from '../../lib/erpService';
import { normalizeSearch, todayIso } from '../../lib/formatters';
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

  // Worker loan form
  const [workerId, setWorkerId] = useState('');
  const [borrowCmpId, setBorrowCmpId] = useState('');
  const [durType, setDurType] = useState<WorkerLoan['durationType']>('TEMPORAL');
  const [targetClient, setTargetClient] = useState('');
  const [startDate, setStartDate] = useState(todayIso());
  const [endDate, setEndDate] = useState('');
  const [loanNotes, setLoanNotes] = useState('');

  // Stock request form
  const [srcCmpId, setSrcCmpId] = useState('');
  const [srcProdId, setSrcProdId] = useState('');
  const [reqQty, setReqQty] = useState('1');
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
    return loans.filter((l) => (statusFilter === 'TODOS' || l.status === statusFilter) && (!q || normalizeSearch(`${l.workerName} ${l.workerCedula} ${l.hiringCompanyName} ${l.borrowingCompanyName}`).includes(q)));
  }, [loans, search, statusFilter]);

  const filteredStock = useMemo(() => {
    const q = normalizeSearch(search);
    return stockReqs.filter((r) => (statusFilter === 'TODOS' || r.status === statusFilter) && (!q || normalizeSearch(`${r.requestCode} ${r.requestingCompanyName} ${r.sourceCompanyName} ${r.notes}`).includes(q)));
  }, [stockReqs, search, statusFilter]);

  const ownActiveWorkers = useMemo(() => snapshot.workers.filter((w) => w.companyId === cid && w.status === 'ACTIVO'), [snapshot.workers, cid]);
  const otherCompanies = useMemo(() => snapshot.companies.filter((c) => c.id !== cid), [snapshot.companies, cid]);
  const srcProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === srcCmpId), [snapshot.products, srcCmpId]);

  const submitLoan = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = ownActiveWorkers.find((x) => x.id === workerId);
    const dst = otherCompanies.find((c) => c.id === borrowCmpId);
    if (!w || !dst) return;
    setBusy(true);
    try {
      await createWorkerLoan(db, wsId, user, role, {
        worker: w, borrowingCompany: dst, durationType: durType,
        targetClientName: targetClient, startDate, endDate, notes: loanNotes,
      });
      onNotify('Préstamo de personal solicitado.');
      setLoanModal(false);
    } finally { setBusy(false); }
  };

  const submitStockReq = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company) return;
    const src = otherCompanies.find((c) => c.id === srcCmpId);
    const prod = srcProducts.find((p) => p.id === srcProdId);
    const qty = parseFloat(reqQty) || 0;
    if (!src || !prod || qty <= 0) return;
    setBusy(true);
    try {
      const code = await createInterCompanyRequest(db, wsId, user, role, {
        requestingCompany: company,
        sourceCompany: src,
        items: [{ productId: prod.id, sku: prod.sku, description: prod.description, uom: prod.uom, quantity: qty, unitCostUsd: prod.averageCostUsd, ivaPercent: prod.ivaPercent }],
        notes: reqNotes,
      });
      onNotify(`Solicitud interempresa ${code} enviada.`);
      setStockModal(false);
    } finally { setBusy(false); }
  };

  const handleApproveStock = async (req: InterCompanyStockRequest) => {
    setBusy(true);
    try {
      await approveInterCompanyRequest(db, wsId, user, role, req, snapshot.products);
      onNotify(`Transferencia ${req.requestCode} aprobada y movida en Kardex.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error transfiriendo stock', 'error');
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Préstamos y Grupo Interempresa"
        subtitle={`Transferencia controlada de personal y stock entre empresas del grupo (${company?.shortName || ''})`}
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
          onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
          tabs={[
            { id: 'workers', label: 'Préstamos de Personal', count: loans.length },
            { id: 'stock', label: 'Stock entre Empresas', count: stockReqs.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar trabajador, empresa o código...">
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option><option value="PENDIENTE">Pendiente</option>
          {tab === 'workers' ? <><option value="ACTIVO">Activo</option><option value="FINALIZADO">Finalizado</option></> : <option value="APROBADA">Aprobada</option>}
          <option value="RECHAZADA">Rechazado</option>
        </select>
      </SearchFilterBar>

      {tab === 'workers' && (
        filteredLoans.length === 0 ? <EmptyState title="Sin préstamos de personal" subtitle="Solicita un préstamo temporal o por servicio hacia otra empresa del grupo." /> : (
          <div className="space-y-2.5">
            {filteredLoans.map((l) => (
              <div key={l.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2"><span className="font-bold">{l.workerName}</span><StatusBadge label={l.status} tone={l.status === 'ACTIVO' ? 'emerald' : l.status === 'PENDIENTE' ? 'amber' : 'neutral'} /><StatusBadge label={l.durationType} tone="primary" /></div>
                  <div className="text-[11px] text-kalpe-inkMuted">{l.hiringCompanyName} → <strong>{l.borrowingCompanyName}</strong> · Inicio {l.startDate}{l.endDate ? ` · Fin ${l.endDate}` : ''}</div>
                  {l.notes && <div className="text-[11px] text-kalpe-inkMuted">{l.notes}</div>}
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {l.status === 'PENDIENTE' && (
                    <>
                      <button type="button" disabled={busy} onClick={() => void decideWorkerLoan(db, wsId, user, role, l, 'ACTIVO').then(() => onNotify('Préstamo aprobado.'))} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Aprobar</button>
                      <button type="button" disabled={busy} onClick={() => void decideWorkerLoan(db, wsId, user, role, l, 'RECHAZADO').then(() => onNotify('Préstamo rechazado.'))} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"><XCircle className="h-3.5 w-3.5" /> Rechazar</button>
                    </>
                  )}
                  {l.status === 'ACTIVO' && (
                    <button type="button" disabled={busy} onClick={() => void finalizeWorkerLoan(db, wsId, user, role, l).then(() => onNotify('Trabajador retornado a su empresa de origen.'))} className="flex items-center gap-1 rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"><RotateCcw className="h-3.5 w-3.5" /> Finalizar retorno</button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'stock' && (
        filteredStock.length === 0 ? <EmptyState title="Sin solicitudes de stock interempresa" subtitle="Pide insumos a otra empresa del grupo con transferencia automática en Kardex." /> : (
          <div className="space-y-2.5">
            {filteredStock.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2"><span className="font-mono font-bold text-kalpe-primary">{r.requestCode}</span><StatusBadge label={r.status} tone={r.status === 'APROBADA' ? 'emerald' : r.status === 'RECHAZADA' ? 'crimson' : 'amber'} /></div>
                  <div className="mt-1 font-bold">{r.sourceCompanyName} → {r.requestingCompanyName}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{r.items.map((i) => `${i.quantity}x ${i.description}`).join(', ')}</div>
                </div>
                {r.status === 'PENDIENTE' && (
                  <div className="flex gap-1.5">
                    <button type="button" disabled={busy} onClick={() => void handleApproveStock(r)} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white">Aprobar y Transferir</button>
                    <button type="button" disabled={busy} onClick={() => void rejectInterCompanyRequest(db, wsId, user, role, r, 'Rechazado por Gerencia').then(() => onNotify('Solicitud rechazada.'))} className="rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white">Rechazar</button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )
      )}

      <ModalDialog open={loanModal} title="Solicitar Préstamo de Personal" size="md" onClose={() => setLoanModal(false)}>
        <form onSubmit={submitLoan} className="space-y-3">
          <Field label="Trabajador activo de origen *"><select required value={workerId} onChange={(e) => setWorkerId(e.target.value)} className={inputCls}>{ownActiveWorkers.map((w) => <option key={w.id} value={w.id}>{w.fullName} ({w.role})</option>)}</select></Field>
          <Field label="Empresa receptora *"><select required value={borrowCmpId} onChange={(e) => setBorrowCmpId(e.target.value)} className={inputCls}>{otherCompanies.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Duración"><select value={durType} onChange={(e) => setDurType(e.target.value as WorkerLoan['durationType'])} className={inputCls}><option value="TEMPORAL">Temporal</option><option value="POR_SERVICIO">Por servicio</option><option value="INDEFINIDO">Indefinido</option></select></Field>
            <Field label="Cliente / Sede destino"><input value={targetClient} onChange={(e) => setTargetClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Inicio"><input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} /></Field>
            {durType !== 'INDEFINIDO' && <Field label="Fin estimado"><input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} /></Field>}
          </div>
          <Field label="Notas"><input value={loanNotes} onChange={(e) => setLoanNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setLoanModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Solicitar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={stockModal} title="Solicitar Stock a Otra Empresa" size="md" onClose={() => setStockModal(false)}>
        <form onSubmit={submitStockReq} className="space-y-3">
          <Field label="Empresa que presta *"><select required value={srcCmpId} onChange={(e) => { setSrcCmpId(e.target.value); setSrcProdId(''); }} className={inputCls}>{otherCompanies.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></Field>
          <Field label="Producto *"><select required value={srcProdId} onChange={(e) => setSrcProdId(e.target.value)} className={inputCls}><option value="">-- Seleccionar --</option>{srcProducts.map((p) => <option key={p.id} value={p.id}>{p.sku} — {p.description} (Disp: {p.currentStock})</option>)}</select></Field>
          <Field label="Cantidad *"><input required type="number" step="0.01" min="0.01" value={reqQty} onChange={(e) => setReqQty(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={reqNotes} onChange={(e) => setReqNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setStockModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Enviar solicitud</button></div>
        </form>
      </ModalDialog>
    </div>
  );
};
