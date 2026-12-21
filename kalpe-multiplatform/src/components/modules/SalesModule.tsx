import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Edit3,
  Plus,
  Printer,
  Send,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type { ErpRole, ErpSnapshot, Product, SalesOpportunity } from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  saveQuoteDraft,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  formatUsd,
  normalizeSearch,
  printSalesProposalDocument,
  todayIso,
} from '../../lib/formatters';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

type QuotedLine = NonNullable<SalesOpportunity['quotedItems']>[number];

export const SalesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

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
  const [marginPct, setMarginPct] = useState('30');
  const [manualPrice, setManualPrice] = useState('0');
  const [autoMargin, setAutoMargin] = useState(true);
  const [mrr, setMrr] = useState('0');
  const [prob, setProb] = useState('50');
  const [closeDate, setCloseDate] = useState(todayIso());
  const [desc, setDesc] = useState('');
  const [notes, setNotes] = useState('');
  const [quotedItems, setQuotedItems] = useState<QuotedLine[]>([]);
  const [skuSearch, setSkuSearch] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const opps = useMemo(() => snapshot.salesOpportunities.filter((o) => o.companyId === cid), [snapshot.salesOpportunities, cid]);
  const filteredOpps = useMemo(() => {
    const q = normalizeSearch(search);
    return opps.filter((o) => (stageFilter === 'TODOS' || o.stage === stageFilter) && (!q || normalizeSearch(`${o.proposalCode} ${o.clientName} ${o.contactName} ${o.scopeDescription}`).includes(q)));
  }, [opps, search, stageFilter]);

  const costBase = useMemo(
    () => Number(quotedItems.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0).toFixed(2)),
    [quotedItems]
  );
  const computedEstimatedUsd = useMemo(() => {
    if (!autoMargin) return parseFloat(manualPrice) || 0;
    if (quotedItems.length > 0) {
      return Number(quotedItems.reduce((s, i) => s + i.quantity * i.saleUnitUsd, 0).toFixed(2));
    }
    return parseFloat(manualPrice) || 0;
  }, [autoMargin, manualPrice, quotedItems]);

  const pipelineTotal = opps.filter((o) => o.stage !== 'PERDIDO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const wonTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const mrrTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + (o.monthlyRecurringUsd || 0), 0);

  const openForm = (o?: SalesOpportunity) => {
    setEditing(o || null);
    setCode(o?.proposalCode || `PROP-${String(opps.length + 1).padStart(3, '0')}`);
    setClient(o?.clientName || '');
    setContact(o?.contactName || '');
    setPhone(o?.contactPhone || '');
    setType(o?.opportunityType || 'SERVICIO_FIJO');
    setStage(o?.stage || 'PROSPECTO');
    setMarginPct(String(o?.marginPercent ?? 30));
    setManualPrice(String(o?.estimatedAmountUsd ?? 0));
    setAutoMargin(!o?.quotedItems?.length ? false : true);
    setMrr(String(o?.monthlyRecurringUsd ?? 0));
    setProb(String(o?.probabilityPercent ?? 50));
    setCloseDate(o?.expectedCloseDate || todayIso());
    setDesc(o?.scopeDescription || '');
    setNotes(o?.notes || '');
    setQuotedItems(o?.quotedItems || []);
    setModalOpen(true);
  };

  const addItem = (p: Product) => {
    const m = Math.max(0, parseFloat(marginPct) || 0);
    const saleUnit = Number((p.averageCostUsd * (1 + m / 100)).toFixed(2));
    setAutoMargin(true);
    setQuotedItems((prev) => [
      ...prev,
      { sku: p.sku, description: p.description, uom: p.uom, quantity: 1, unitCostUsd: p.averageCostUsd, saleUnitUsd: saleUnit },
    ]);
  };

  const applyMarginToItems = (nextMarginStr: string) => {
    setMarginPct(nextMarginStr);
    const m = parseFloat(nextMarginStr) || 0;
    setQuotedItems((prev) => prev.map((it) => ({ ...it, saleUnitUsd: Number((it.unitCostUsd * (1 + m / 100)).toFixed(2)) })));
  };

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      userId: user.uid,
      companyId: cid,
      proposalCode: code.toUpperCase(),
      clientName: client.trim(),
      contactName: contact.trim(),
      contactPhone: phone.trim(),
      opportunityType: type,
      stage,
      estimatedAmountUsd: computedEstimatedUsd,
      monthlyRecurringUsd: parseFloat(mrr) || 0,
      probabilityPercent: parseInt(prob, 10) || 50,
      expectedCloseDate: closeDate,
      scopeDescription: desc.trim(),
      costBaseUsd: costBase,
      marginPercent: parseFloat(marginPct) || 0,
      pricingMode: autoMargin && quotedItems.length > 0 ? 'AUTO_MARGIN' : 'MANUAL_PRICE',
      quotedItems,
      notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'sales_opportunities', 'opp', payload);
      onNotify('Propuesta comercial guardada.');
      setModalOpen(false);
    } finally {
      setBusy(false);
    }
  };

  const sendToPurchases = async (o: SalesOpportunity) => {
    if (!wsId || !cid) return;
    const lines = (o.quotedItems || []).map((i) => ({
      productId: i.sku,
      sku: i.sku,
      description: i.description,
      uom: i.uom,
      quantity: i.quantity,
      selectedSupplierId: '',
      selectedSupplierName: 'Por cotizar',
      unitBasePriceUsd: i.unitCostUsd,
      ivaPercent: 16,
    }));
    if (lines.length === 0) {
      onNotify('Esta propuesta no tiene ítems de inventario cargados.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveQuoteDraft(db, wsId, user, role, {
        companyId: cid,
        title: `Requerimiento Ventas ${o.proposalCode} — ${o.clientName}`,
        status: 'EN_PROCESO',
        batchMode: 'PUNTUAL',
        observation: `Enviado desde Ventas (${o.proposalCode})`,
        items: lines,
        subtotalUsd: o.costBaseUsd || 0,
        totalUsd: o.costBaseUsd || 0,
      });
      onNotify(`Requerimiento de ${o.proposalCode} enviado a Compras y Cotizador.`);
    } finally {
      setBusy(false);
    }
  };

  const sendToSpecialService = async (o: SalesOpportunity) => {
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const srvCode = `SE-${String(Date.now()).slice(-5)}`;
      await createGenericWorkspaceRecord(db, wsId, 'special_services', 'srv', {
        userId: user.uid,
        companyId: cid,
        serviceCode: srvCode,
        clientName: o.clientName,
        siteLocation: 'Por definir con cliente',
        serviceDescription: o.scopeDescription || `Servicio derivado de ${o.proposalCode}`,
        scheduledDate: o.expectedCloseDate || todayIso(),
        durationDays: 1,
        supervisorName: user.displayName || 'Operaciones',
        linkedSalesId: o.id,
        linkedSalesCode: o.proposalCode,
        estimatedCostUsd: o.costBaseUsd || 0,
        billedAmountUsd: o.estimatedAmountUsd,
        status: 'PROGRAMADO',
        notes: `Generado desde Ventas ${o.proposalCode}`,
      });
      onNotify(`Servicio Especial ${srvCode} creado en Notas / Operaciones.`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Ventas, Cotizaciones Comerciales y Licitaciones"
        subtitle={`Propuestas con cálculo de costo/margen, contratos recurrentes y coordinación operativa para ${company?.name || ''}`}
        actions={
          <button type="button" onClick={() => openForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-3.5 w-3.5" /> Nueva Propuesta Comercial
          </button>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Embudo Activo" value={formatUsd(pipelineTotal)} tone="primary" />
        <StatTile label="Cerrado Ganado" value={formatUsd(wonTotal)} tone="emerald" />
        <StatTile label="MRR Recurrente" value={formatUsd(mrrTotal)} />
        <StatTile label="Propuestas Activas" value={String(opps.length)} />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar cliente, código, alcance...">
        <select value={stageFilter} onChange={(e) => setStageFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Etapa: Todas</option><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option>
        </select>
      </SearchFilterBar>

      {filteredOpps.length === 0 ? (
        <EmptyState title="Sin propuestas comerciales" subtitle="Registra propuestas, calcula márgenes por ítem y emite PDFs corporativos." />
      ) : (
        <div className="space-y-2.5">
          {filteredOpps.map((o) => (
            <div key={o.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono font-bold text-kalpe-primary">{o.proposalCode}</span>
                  <StatusBadge label={o.stage} tone={o.stage === 'GANADO' ? 'emerald' : o.stage === 'PERDIDO' ? 'crimson' : 'primary'} />
                  <StatusBadge label={o.opportunityType} tone="neutral" />
                </div>
                <div className="mt-1 text-sm font-bold">{o.clientName}</div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  {o.scopeDescription || '—'} · Cierre: {o.expectedCloseDate} · Prob: {o.probabilityPercent}% {o.marginPercent ? `· Margen ${o.marginPercent}%` : ''}
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-1.5">
                <div className="mr-2 text-right font-mono">
                  <div className="text-sm font-bold">{formatUsd(o.estimatedAmountUsd)}</div>
                  {o.monthlyRecurringUsd > 0 && <div className="text-[10px] text-kalpe-emerald">MRR {formatUsd(o.monthlyRecurringUsd)}</div>}
                </div>
                <button type="button" onClick={() => printSalesProposalDocument(o, company, bcvRate, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-1.5" title="PDF Propuesta"><Printer className="h-3.5 w-3.5" /></button>
                {(o.quotedItems?.length || 0) > 0 && (
                  <button type="button" disabled={busy} onClick={() => void sendToPurchases(o)} className="flex items-center gap-1 rounded-lg border border-kalpe-primary px-2 py-1.5 text-[11px] font-bold text-kalpe-primary" title="Enviar a Compras"><Send className="h-3 w-3" /> Compras</button>
                )}
                {o.stage === 'GANADO' && (
                  <button type="button" disabled={busy} onClick={() => void sendToSpecialService(o)} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2 py-1.5 text-[11px] font-bold text-white" title="Crear Servicio Especial"><Sparkles className="h-3 w-3" /> Serv. Especial</button>
                )}
                <button type="button" onClick={() => openForm(o)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => setDeleteTarget(o)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={modalOpen} title={editing ? `Editar ${editing.proposalCode}` : 'Nueva Propuesta Comercial'} size="xl" onClose={() => setModalOpen(false)}>
        <form onSubmit={save} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código *"><input required value={code} onChange={(e) => setCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Cliente *"><input required value={client} onChange={(e) => setClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Contacto"><input value={contact} onChange={(e) => setContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Tipo"><select value={type} onChange={(e) => setType(e.target.value as SalesOpportunity['opportunityType'])} className={inputCls}><option value="SERVICIO_FIJO">Servicio fijo</option><option value="SERVICIO_ESPECIAL">Servicio especial</option><option value="LICITACION">Licitación</option><option value="VENTA_PRODUCTOS">Venta productos</option></select></Field>
            <Field label="Etapa"><select value={stage} onChange={(e) => setStage(e.target.value as SalesOpportunity['stage'])} className={inputCls}><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option></select></Field>
            <Field label="Margen objetivo %"><input type="number" step="1" value={marginPct} onChange={(e) => applyMarginToItems(e.target.value)} className={inputCls} /></Field>
            <Field label="Monto Venta USD"><input type="number" step="0.01" disabled={autoMargin && quotedItems.length > 0} value={autoMargin && quotedItems.length > 0 ? computedEstimatedUsd : manualPrice} onChange={(e) => { setAutoMargin(false); setManualPrice(e.target.value); }} className={inputCls} /></Field>
            <Field label="Recurrente mensual USD"><input type="number" step="0.01" value={mrr} onChange={(e) => setMrr(e.target.value)} className={inputCls} /></Field>
            <Field label="Probabilidad %"><input type="number" min="0" max="100" value={prob} onChange={(e) => setProb(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha cierre"><input type="date" value={closeDate} onChange={(e) => setCloseDate(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 lg:grid-cols-2">
            <div className="space-y-1.5 rounded-xl border border-kalpe-border p-3">
              <div className="font-bold">Agregar Productos / Insumos desde Inventario</div>
              <input value={skuSearch} onChange={(e) => setSkuSearch(e.target.value)} placeholder="Buscar SKU..." className={inputCls} />
              <div className="max-h-40 space-y-1 overflow-y-auto">
                {companyProducts.filter((p) => !skuSearch || normalizeSearch(`${p.sku} ${p.description}`).includes(normalizeSearch(skuSearch))).slice(0, 20).map((p) => (
                  <button key={p.id} type="button" onClick={() => addItem(p)} className="flex w-full justify-between rounded-lg border border-kalpe-border px-2 py-1 text-left hover:border-kalpe-primary">
                    <span className="truncate">{p.sku} — {p.description}</span>
                    <span className="font-mono font-bold text-kalpe-primary">+</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="space-y-1.5 rounded-xl border border-kalpe-border p-3">
              <div className="flex justify-between font-bold">
                <span>Ítems en propuesta ({quotedItems.length})</span>
                <span className="font-mono text-kalpe-inkMuted">Costo base: {formatUsd(costBase)}</span>
              </div>
              <div className="max-h-40 space-y-1.5 overflow-y-auto">
                {quotedItems.map((it, idx) => (
                  <div key={`${it.sku}_${idx}`} className="flex items-center gap-1.5">
                    <span className="min-w-0 flex-1 truncate">{it.description}</span>
                    <input type="number" step="0.1" value={it.quantity} onChange={(e) => setQuotedItems((prev) => prev.map((x, i) => i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x))} className="w-14 rounded border border-kalpe-border bg-kalpe-bg px-1 py-0.5 text-right font-mono" />
                    <input type="number" step="0.01" value={it.saleUnitUsd} onChange={(e) => setQuotedItems((prev) => prev.map((x, i) => i === idx ? { ...x, saleUnitUsd: parseFloat(e.target.value) || 0 } : x))} className="w-16 rounded border border-kalpe-border bg-kalpe-bg px-1 py-0.5 text-right font-mono" />
                    <button type="button" onClick={() => setQuotedItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                ))}
              </div>
            </div>
          </div>

          <Field label="Alcance comercial"><input value={desc} onChange={(e) => setDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Propuesta</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar propuesta" message={`¿Eliminar ${deleteTarget?.proposalCode || ''}?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'sales_opportunities', deleteTarget.id).then(() => { onNotify('Eliminada.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
