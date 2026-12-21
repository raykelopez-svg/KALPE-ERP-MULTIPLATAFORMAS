import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { Edit3, Plus, Trash2 } from 'lucide-react';
import type { ErpRole, ErpSnapshot, SalesOpportunity } from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import { formatUsd, normalizeSearch, todayIso } from '../../lib/formatters';
import {
  ConfirmDialog,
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

export const SalesModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'pipeline' | 'market' | 'rfqs'>('pipeline');
  const [search, setSearch] = useState('');
  const [stageFilter, setStageFilter] = useState('TODOS');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<SalesOpportunity | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<SalesOpportunity | null>(null);
  const [busy, setBusy] = useState(false);

  const [code, setCode] = useState('');
  const [client, setClient] = useState('');
  const [contact, setContact] = useState('');
  const [phone, setPhone] = useState('');
  const [type, setType] = useState<SalesOpportunity['opportunityType']>('SERVICIO_FIJO');
  const [stage, setStage] = useState<SalesOpportunity['stage']>('PROSPECTO');
  const [amount, setAmount] = useState('0');
  const [mrr, setMrr] = useState('0');
  const [prob, setProb] = useState('50');
  const [closeDate, setCloseDate] = useState(todayIso());
  const [desc, setDesc] = useState('');
  const [notes, setNotes] = useState('');

  const opps = useMemo(() => snapshot.salesOpportunities.filter((o) => o.companyId === cid), [snapshot.salesOpportunities, cid]);
  const filteredOpps = useMemo(() => {
    const q = normalizeSearch(search);
    return opps.filter((o) => (stageFilter === 'TODOS' || o.stage === stageFilter) && (!q || normalizeSearch(`${o.proposalCode} ${o.clientName} ${o.contactName} ${o.scopeDescription}`).includes(q)));
  }, [opps, search, stageFilter]);
  const filteredMarket = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.marketListings.filter((m) => !q || normalizeSearch(`${m.title} ${m.vendorName} ${m.category} ${m.sku}`).includes(q));
  }, [snapshot.marketListings, search]);

  const pipelineTotal = opps.filter((o) => o.stage !== 'PERDIDO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const wonTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const mrrTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + (o.monthlyRecurringUsd || 0), 0);

  const openForm = (o?: SalesOpportunity) => {
    setEditing(o || null);
    setCode(o?.proposalCode || `PROP-${String(opps.length + 1).padStart(3, '0')}`);
    setClient(o?.clientName || ''); setContact(o?.contactName || ''); setPhone(o?.contactPhone || '');
    setType(o?.opportunityType || 'SERVICIO_FIJO'); setStage(o?.stage || 'PROSPECTO');
    setAmount(String(o?.estimatedAmountUsd ?? 0)); setMrr(String(o?.monthlyRecurringUsd ?? 0));
    setProb(String(o?.probabilityPercent ?? 50)); setCloseDate(o?.expectedCloseDate || todayIso());
    setDesc(o?.scopeDescription || ''); setNotes(o?.notes || '');
    setModalOpen(true);
  };

  const save = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = {
      userId: user.uid, companyId: cid, proposalCode: code.toUpperCase(),
      clientName: client.trim(), contactName: contact.trim(), contactPhone: phone.trim(),
      opportunityType: type, stage, estimatedAmountUsd: parseFloat(amount) || 0,
      monthlyRecurringUsd: parseFloat(mrr) || 0, probabilityPercent: parseInt(prob, 10) || 50,
      expectedCloseDate: closeDate, scopeDescription: desc.trim(), notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'sales_opportunities', 'opp', payload);
      onNotify('Oportunidad guardada.'); setModalOpen(false);
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Ventas, Embudo Comercial y Market B2B"
        subtitle={`Propuestas, contratos recurrentes y vitrina B2B para ${company?.name || ''}`}
        actions={
          <button type="button" onClick={() => openForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Nueva Oportunidad</button>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Embudo Activo" value={formatUsd(pipelineTotal)} tone="primary" />
        <StatTile label="Cerrado Ganado" value={formatUsd(wonTotal)} tone="emerald" />
        <StatTile label="MRR Recurrente" value={formatUsd(mrrTotal)} />
        <StatTile label="Catálogo B2B" value={String(snapshot.marketListings.length)} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); }}
        tabs={[
          { id: 'pipeline', label: 'Embudo Comercial', count: opps.length },
          { id: 'market', label: 'Market B2B', count: snapshot.marketListings.length },
          { id: 'rfqs', label: 'RFQs y Órdenes', count: snapshot.marketRfqs.length + snapshot.marketOrders.length },
        ]}
      />

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar cliente, código, producto...">
        {tab === 'pipeline' && (
          <select value={stageFilter} onChange={(e) => setStageFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Etapa: Todas</option><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option>
          </select>
        )}
      </SearchFilterBar>

      {tab === 'pipeline' && (
        filteredOpps.length === 0 ? <EmptyState title="Sin oportunidades comerciales" subtitle="Registra propuestas y licitaciones para dar seguimiento al cierre." /> : (
          <div className="space-y-2.5">
            {filteredOpps.map((o) => (
              <div key={o.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2"><span className="font-mono font-bold text-kalpe-primary">{o.proposalCode}</span><StatusBadge label={o.stage} tone={o.stage === 'GANADO' ? 'emerald' : o.stage === 'PERDIDO' ? 'crimson' : 'primary'} /><StatusBadge label={o.opportunityType} tone="neutral" /></div>
                  <div className="mt-1 text-sm font-bold">{o.clientName}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{o.scopeDescription || '—'} · Cierre: {o.expectedCloseDate} · Prob: {o.probabilityPercent}%</div>
                </div>
                <div className="flex items-center gap-2">
                  <div className="mr-2 text-right font-mono"><div className="font-bold">{formatUsd(o.estimatedAmountUsd)}</div>{o.monthlyRecurringUsd > 0 && <div className="text-[10px] text-kalpe-emerald">MRR {formatUsd(o.monthlyRecurringUsd)}</div>}</div>
                  <button type="button" onClick={() => openForm(o)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget(o)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'market' && (
        filteredMarket.length === 0 ? <EmptyState title="Vitrina B2B vacía" subtitle="Aquí aparecen las publicaciones de productos y servicios B2B." /> : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredMarket.map((m) => (
              <div key={m.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2"><span className="font-mono text-[10px] text-kalpe-primary">{m.sku}</span><StatusBadge label={m.availability} tone={m.availability === 'EN_STOCK' ? 'emerald' : 'amber'} /></div>
                <div className="mt-1 text-sm font-bold">{m.title}</div>
                <div className="text-[11px] text-kalpe-inkMuted">{m.vendorName} · {m.category}</div>
                <div className="mt-2 font-mono text-base font-bold text-kalpe-emerald">{m.priceMode === 'SOLO_COTIZAR' ? 'Solo cotizar' : formatUsd(m.publicPriceUsd)}</div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'rfqs' && (
        <div className="grid gap-4 lg:grid-cols-2">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <h3 className="mb-2 text-sm font-bold">RFQs ({snapshot.marketRfqs.length})</h3>
            {snapshot.marketRfqs.length === 0 ? <p className="text-kalpe-inkMuted">Sin solicitudes RFQ registradas.</p> : snapshot.marketRfqs.map((r) => (
              <div key={r.id} className="flex items-center justify-between border-b border-kalpe-border py-2">
                <div><div className="font-bold">{r.rfqCode || r.id}</div><div className="text-kalpe-inkMuted">{r.title || r.buyerName}</div></div>
                <StatusBadge label={r.status || 'ABIERTA'} tone="primary" />
              </div>
            ))}
          </div>
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <h3 className="mb-2 text-sm font-bold">Órdenes B2B ({snapshot.marketOrders.length})</h3>
            {snapshot.marketOrders.length === 0 ? <p className="text-kalpe-inkMuted">Sin órdenes B2B registradas.</p> : snapshot.marketOrders.map((o) => (
              <div key={o.id} className="flex items-center justify-between border-b border-kalpe-border py-2">
                <div><div className="font-bold">{o.orderCode || o.id}</div><div className="text-kalpe-inkMuted">{o.vendorName}</div></div>
                <div className="font-mono font-bold">{formatUsd(o.totalUsd || 0)}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      <ModalDialog open={modalOpen} title={editing ? `Editar ${editing.proposalCode}` : 'Nueva Oportunidad'} size="md" onClose={() => setModalOpen(false)}>
        <form onSubmit={save} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={code} onChange={(e) => setCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Cliente *"><input required value={client} onChange={(e) => setClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Contacto"><input value={contact} onChange={(e) => setContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Tipo"><select value={type} onChange={(e) => setType(e.target.value as SalesOpportunity['opportunityType'])} className={inputCls}><option value="SERVICIO_FIJO">Servicio fijo</option><option value="SERVICIO_ESPECIAL">Servicio especial</option><option value="LICITACION">Licitación</option><option value="VENTA_PRODUCTOS">Venta productos</option></select></Field>
            <Field label="Etapa"><select value={stage} onChange={(e) => setStage(e.target.value as SalesOpportunity['stage'])} className={inputCls}><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option></select></Field>
            <Field label="Monto estimado USD"><input type="number" step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} className={inputCls} /></Field>
            <Field label="Recurrente mensual USD"><input type="number" step="0.01" value={mrr} onChange={(e) => setMrr(e.target.value)} className={inputCls} /></Field>
            <Field label="Probabilidad %"><input type="number" min="0" max="100" value={prob} onChange={(e) => setProb(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha cierre"><input type="date" value={closeDate} onChange={(e) => setCloseDate(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Alcance"><input value={desc} onChange={(e) => setDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar oportunidad" message={`¿Eliminar ${deleteTarget?.proposalCode || ''}?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'sales_opportunities', deleteTarget.id).then(() => { onNotify('Eliminada.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
