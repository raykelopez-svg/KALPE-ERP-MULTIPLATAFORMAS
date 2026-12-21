import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CheckCircle2,
  Download,
  Edit3,
  Eye,
  FileSpreadsheet,
  PackageCheck,
  Plus,
  Printer,
  Send,
  Trash2,
  Upload,
  XCircle,
} from 'lucide-react';
import type {
  DocumentLineItem,
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  Product,
  PurchaseRequest,
  QuoteDraftDocument,
  QuoteDraftItemPayload,
  SupplierPriceEntry,
} from '../../lib/types';
import {
  createOrUpdateSupplierPrice,
  createPurchaseRequest,
  decidePurchaseRequest,
  deleteGenericWorkspaceRecord,
  deletePurchaseRequest,
  deleteSupplierPrice,
  receivePurchaseRequest,
  saveQuoteDraft,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatQty,
  formatUsd,
  normalizeSearch,
  printPurchaseOrderDocument,
  printQuoteDraftDocument,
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
  TabPills,
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

export const PurchasesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'requests' | 'quote_drafts' | 'prices'>('requests');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [urgencyFilter, setUrgencyFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  const [createOpen, setCreateOpen] = useState(false);
  const [detailReq, setDetailReq] = useState<PurchaseRequest | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<PurchaseRequest | null>(null);
  const [priceModalOpen, setPriceModalOpen] = useState(false);
  const [editingPrice, setEditingPrice] = useState<SupplierPriceEntry | null>(null);

  // Quote Draft builder modal
  const [draftModal, setDraftModal] = useState(false);
  const [editDraft, setEditDraft] = useState<QuoteDraftDocument | null>(null);
  const [dTitle, setDTitle] = useState('');
  const [dMode, setDMode] = useState('PUNTUAL');
  const [dObs, setDObs] = useState('');
  const [dProxWeight, setDProxWeight] = useState('0.3');
  const [dRespectMin, setDRespectMin] = useState(true);
  const [dItems, setDItems] = useState<QuoteDraftItemPayload[]>([]);
  const [dSkuSearch, setDSkuSearch] = useState('');

  // Create OC state
  const [ocTitle, setOcTitle] = useState('');
  const [ocSupplierId, setOcSupplierId] = useState('');
  const [ocUrgency, setOcUrgency] = useState<'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA'>('MEDIA');
  const [ocJust, setOcJust] = useState('');
  const [ocItems, setOcItems] = useState<DocumentLineItem[]>([]);
  const [pickerSku, setPickerSku] = useState('');

  // Price CRUD state
  const [pSku, setPSku] = useState('');
  const [pDesc, setPDesc] = useState('');
  const [pSupId, setPSupId] = useState('');
  const [pPrice, setPPrice] = useState('0');
  const [pIncludesIva, setPIncludesIva] = useState(false);
  const [pPres, setPPres] = useState('');
  const [pNotes, setPNotes] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyRequests = useMemo(() => snapshot.purchaseRequests.filter((r) => r.companyId === cid), [snapshot.purchaseRequests, cid]);
  const companyDrafts = useMemo(() => snapshot.quoteDrafts.filter((d) => d.companyId === cid), [snapshot.quoteDrafts, cid]);

  const filteredRequests = useMemo(() => {
    const q = normalizeSearch(search);
    return companyRequests.filter((r) => {
      if (statusFilter !== 'TODOS' && r.status !== statusFilter) return false;
      if (urgencyFilter !== 'TODOS' && r.urgency !== urgencyFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${r.requestCode} ${r.title} ${r.supplierName} ${r.requesterName} ${r.justification}`).includes(q);
    });
  }, [companyRequests, search, statusFilter, urgencyFilter]);

  const filteredDrafts = useMemo(() => {
    const q = normalizeSearch(search);
    return companyDrafts.filter(
      (d) => (statusFilter === 'TODOS' || d.status === statusFilter) && (!q || normalizeSearch(`${d.quoteCode} ${d.title} ${d.requesterName} ${d.observation}`).includes(q))
    );
  }, [companyDrafts, search, statusFilter]);

  const filteredPrices = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.supplierPrices.filter((sp) => !q || normalizeSearch(`${sp.productSku} ${sp.productDescription} ${sp.supplierName}`).includes(q));
  }, [snapshot.supplierPrices, search]);

  const offerCandidatesForSku = (sku: string) => {
    return snapshot.supplierPrices
      .filter((sp) => sp.productSku.toUpperCase() === sku.toUpperCase())
      .map((sp) => {
        const sup = snapshot.suppliers.find((s) => s.id === sp.supplierId);
        const netUnit = sp.includesIva ? sp.unitPriceUsd : sp.unitPriceUsd * 1.16;
        const freight = sup?.logisticsMode === 'FLETE_FIJO' ? sup.fixedFreightUsd : 0;
        const distPenalty = (sup?.distanceKm || 0) * (parseFloat(dProxWeight) || 0.3);
        const scoreCost = netUnit + freight * 0.05 + distPenalty * 0.1;
        return { sp, sup, netUnit, scoreCost };
      })
      .sort((a, b) => a.scoreCost - b.scoreCost);
  };

  const openDraftModal = (draft?: QuoteDraftDocument) => {
    setEditDraft(draft || null);
    setDTitle(draft?.title || `Cotización ${company?.shortName || ''} ${new Date().toLocaleDateString('es-VE')}`);
    setDMode(draft?.batchMode || 'PUNTUAL');
    setDObs(draft?.observation || '');
    setDProxWeight(String(draft?.proximityWeight ?? 0.3));
    setDRespectMin(draft?.respectMinOrder ?? true);
    setDItems(draft?.items ? [...draft.items] : []);
    setDraftModal(true);
  };

  const addProductToDraft = (p: Product) => {
    const best = offerCandidatesForSku(p.sku)[0];
    setDItems((prev) => [
      ...prev,
      {
        productId: p.id,
        sku: p.sku,
        description: p.description,
        uom: p.uom,
        quantity: 1,
        selectedSupplierId: best?.sp.supplierId || '',
        selectedSupplierName: best?.sp.supplierName || 'Sin oferta',
        unitBasePriceUsd: best ? (best.sp.includesIva ? Number((best.sp.unitPriceUsd / 1.16).toFixed(2)) : best.sp.unitPriceUsd) : p.averageCostUsd,
        ivaPercent: p.ivaPercent,
      },
    ]);
  };

  const computeDraftTotals = (items: QuoteDraftItemPayload[]) => {
    const sub = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd, 0).toFixed(2));
    const iva = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd * ((i.ivaPercent ?? 16) / 100), 0).toFixed(2));
    const wh = company?.withholdingAgent ? Number((iva * (company.withholdingPercent / 100)).toFixed(2)) : 0;
    return { subtotalUsd: sub, ivaUsd: iva, withholdingUsd: wh, totalUsd: Number((sub + iva - wh).toFixed(2)) };
  };

  const handleSaveDraft = async (nextStatus: QuoteDraftDocument['status']) => {
    if (!wsId || !cid || dItems.length === 0) {
      onNotify('Agrega al menos un producto a la cotización.', 'error');
      return;
    }
    setBusy(true);
    const totals = computeDraftTotals(dItems);
    try {
      await saveQuoteDraft(db, wsId, user, role, {
        ...(editDraft ? { id: editDraft.id, quoteCode: editDraft.quoteCode } : {}),
        companyId: cid,
        title: dTitle,
        status: nextStatus,
        batchMode: dMode,
        observation: dObs,
        items: dItems,
        respectMinOrder: dRespectMin,
        proximityWeight: parseFloat(dProxWeight) || 0.3,
        ...totals,
      });
      onNotify(nextStatus === 'POR_APROBACION' ? 'Cotización enviada a aprobación gerencial.' : 'Borrador de cotización guardado.');
      setDraftModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando cotización', 'error');
    } finally {
      setBusy(false);
    }
  };

  const convertDraftToOcs = async (draft: QuoteDraftDocument) => {
    if (!company || !wsId) return;
    setBusy(true);
    try {
      const bySup = new Map<string, { supName: string; items: DocumentLineItem[] }>();
      for (const it of draft.items) {
        const sid = it.selectedSupplierId || 'SIN_PROVEEDOR';
        const sname = it.selectedSupplierName || 'Por definir';
        const grp = bySup.get(sid) || { supName: sname, items: [] };
        grp.items.push({
          productId: it.productId,
          sku: it.sku,
          description: it.description,
          uom: it.uom,
          quantity: it.quantity,
          unitCostUsd: it.unitBasePriceUsd,
          ivaPercent: it.ivaPercent,
        });
        bySup.set(sid, grp);
      }
      const createdCodes: string[] = [];
      for (const [sid, grp] of bySup.entries()) {
        const code = await createPurchaseRequest(db, wsId, user, role, company, {
          title: `${draft.title} (${grp.supName})`,
          supplierId: sid === 'SIN_PROVEEDOR' ? '' : sid,
          supplierName: grp.supName,
          urgency: 'ALTA',
          justification: `Generada desde Cotización ${draft.quoteCode}`,
          items: grp.items,
          autoApprove: draft.status === 'APROBADA',
        });
        createdCodes.push(code);
      }
      await saveQuoteDraft(db, wsId, user, role, {
        ...draft,
        status: 'APROBADA',
        linkedPurchaseCodes: [...(draft.linkedPurchaseCodes || []), ...createdCodes],
      });
      onNotify(`OC generadas: ${createdCodes.join(', ')}`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando OCs', 'error');
    } finally {
      setBusy(false);
    }
  };

  const addProductToOc = (p: Product) => {
    setOcItems((prev) => [
      ...prev,
      { productId: p.id, sku: p.sku, description: p.description, uom: p.uom, quantity: 1, unitCostUsd: p.averageCostUsd, ivaPercent: p.ivaPercent },
    ]);
  };

  const submitOc = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId || ocItems.length === 0) return;
    const sup = snapshot.suppliers.find((s) => s.id === ocSupplierId);
    setBusy(true);
    try {
      const code = await createPurchaseRequest(db, wsId, user, role, company, {
        title: ocTitle,
        supplierId: sup?.id || '',
        supplierName: sup?.name || 'Por definir',
        urgency: ocUrgency,
        justification: ocJust,
        items: ocItems,
      });
      onNotify(`Solicitud ${code} creada.`);
      setCreateOpen(false);
      setOcTitle('');
      setOcJust('');
      setOcItems([]);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error creando OC', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleDecide = async (req: PurchaseRequest, decision: 'APROBADA' | 'RECHAZADA') => {
    if (!wsId) return;
    setBusy(true);
    try {
      await decidePurchaseRequest(db, wsId, user, role, req, decision, decision === 'APROBADA' ? 'Aprobada desde escritorio' : 'Rechazada por Gerencia');
      onNotify(`OC ${req.requestCode} marcada como ${decision}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error actualizando OC', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleReceive = async (req: PurchaseRequest) => {
    if (!wsId) return;
    setBusy(true);
    try {
      await receivePurchaseRequest(db, wsId, user, role, req, companyProducts);
      onNotify(`OC ${req.requestCode} recibida e ingresada a Kardex.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error recibiendo OC', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openPriceModal = (existing?: SupplierPriceEntry) => {
    setEditingPrice(existing || null);
    setPSku(existing?.productSku || '');
    setPDesc(existing?.productDescription || '');
    setPSupId(existing?.supplierId || snapshot.suppliers[0]?.id || '');
    setPPrice(String(existing?.unitPriceUsd ?? 0));
    setPIncludesIva(Boolean(existing?.includesIva));
    setPPres(existing?.presentation || '');
    setPNotes(existing?.notes || '');
    setPriceModalOpen(true);
  };

  const savePrice = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    const sup = snapshot.suppliers.find((s) => s.id === pSupId);
    if (!sup) return;
    setBusy(true);
    try {
      await createOrUpdateSupplierPrice(db, wsId, user, {
        id: editingPrice?.id,
        productSku: pSku,
        productDescription: pDesc,
        supplierId: sup.id,
        supplierName: sup.name,
        unitPriceUsd: parseFloat(pPrice) || 0,
        includesIva: pIncludesIva,
        presentation: pPres,
        notes: pNotes,
      });
      onNotify('Precio guardado.');
      setPriceModalOpen(false);
    } finally {
      setBusy(false);
    }
  };

  const pendingCount = companyRequests.filter((r) => r.status === 'PENDIENTE').length;
  const approvedCount = companyRequests.filter((r) => r.status === 'APROBADA').length;
  const draftsPending = companyDrafts.filter((d) => d.status === 'EN_PROCESO' || d.status === 'POR_APROBACION').length;
  const totalCommitted = companyRequests.filter((r) => r.status !== 'RECHAZADA').reduce((s, r) => s + r.totalUsd, 0);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Compras y Cotizador Inteligente"
        subtitle={`Órdenes de compra, borradores multi-proveedor con análisis de flete/distancia y precios para ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && tab === 'prices' && (
              <button type="button" onClick={() => onOpenImport('SUPPLIER_PRICES')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <Upload className="h-3.5 w-3.5" /> Importar Precios
              </button>
            )}
            <button
              type="button"
              onClick={() => exportRowsToCsv(`compras_${company?.shortName}.csv`, ['Código', 'Título', 'Proveedor', 'Estado', 'Total USD'], filteredRequests.map((r) => [r.requestCode, r.title, r.supplierName, r.status, r.totalUsd.toFixed(2)]))}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button type="button" onClick={() => openDraftModal()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
              <FileSpreadsheet className="h-3.5 w-3.5" /> Nuevo Borrador Cotización
            </button>
            <button type="button" onClick={() => { setOcItems([]); setCreateOpen(true); }} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
              <Plus className="h-3.5 w-3.5" /> Nueva OC
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="OC Pendientes" value={String(pendingCount)} tone={pendingCount > 0 ? 'amber' : 'emerald'} />
        <StatTile label="OC por Recibir" value={String(approvedCount)} tone="primary" />
        <StatTile label="Cotizaciones Activas" value={String(draftsPending)} tone="amber" />
        <StatTile label="Monto Comprometido" value={formatUsd(totalCommitted)} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
        tabs={[
          { id: 'requests', label: 'Órdenes de Compra (OC)', count: companyRequests.length },
          { id: 'quote_drafts', label: 'Cotizador y Borradores', count: companyDrafts.length },
          { id: 'prices', label: 'Lista Precios Proveedores', count: snapshot.supplierPrices.length },
        ]}
      />

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar código, título, proveedor, SKU...">
        {tab === 'requests' && (
          <>
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Estado: Todos</option><option value="PENDIENTE">Pendiente</option><option value="APROBADA">Aprobada</option><option value="RECIBIDA">Recibida</option><option value="RECHAZADA">Rechazada</option>
            </select>
            <select value={urgencyFilter} onChange={(e) => setUrgencyFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Urgencia: Todas</option><option value="CRITICA">Crítica</option><option value="ALTA">Alta</option><option value="MEDIA">Media</option><option value="BAJA">Baja</option>
            </select>
          </>
        )}
      </SearchFilterBar>

      {/* TAB 1: OC REQUESTS */}
      {tab === 'requests' && (
        filteredRequests.length === 0 ? <EmptyState title="Sin órdenes de compra" subtitle="Crea una OC manual o genera una desde Cotizador / MRP." /> : (
          <div className="space-y-2.5">
            {filteredRequests.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 lg:flex-row lg:items-center">
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-kalpe-primary">{r.requestCode}</span>
                    <StatusBadge label={r.status} tone={r.status === 'APROBADA' || r.status === 'RECIBIDA' ? 'emerald' : r.status === 'RECHAZADA' ? 'crimson' : 'amber'} />
                    <StatusBadge label={r.urgency} tone={r.urgency === 'CRITICA' ? 'crimson' : r.urgency === 'ALTA' ? 'amber' : 'neutral'} />
                  </div>
                  <div className="truncate text-sm font-bold">{r.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">Proveedor: <strong>{r.supplierName}</strong> · Solicita: {r.requesterName} · {r.items.length} ítem(s)</div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="mr-2 text-right font-mono">
                    <div className="text-sm font-bold">{formatUsd(r.totalUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">IVA {formatUsd(r.ivaUsd)}</div>
                  </div>
                  <button type="button" onClick={() => setDetailReq(r)} className="rounded-lg border border-kalpe-border p-2"><Eye className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => printPurchaseOrderDocument(r, company, bcvRate, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-2" title="Imprimir OC"><Printer className="h-3.5 w-3.5" /></button>
                  {r.status === 'PENDIENTE' && (
                    <>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'APROBADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Aprobar</button>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'RECHAZADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"><XCircle className="h-3.5 w-3.5" /> Rechazar</button>
                    </>
                  )}
                  {r.status === 'APROBADA' && (
                    <button type="button" disabled={busy} onClick={() => void handleReceive(r)} className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"><PackageCheck className="h-3.5 w-3.5" /> Recibir Stock</button>
                  )}
                  <button type="button" onClick={() => setDeleteTarget(r)} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* TAB 2: QUOTE DRAFTS */}
      {tab === 'quote_drafts' && (
        filteredDrafts.length === 0 ? (
          <EmptyState title="Sin borradores de cotización" subtitle="Crea un borrador para comparar precios de proveedores por SKU, IVA, flete y distancia antes de emitir OCs." />
        ) : (
          <div className="space-y-2.5">
            {filteredDrafts.map((d) => (
              <div key={d.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 lg:flex-row lg:items-center">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-kalpe-primary">{d.quoteCode}</span>
                    <StatusBadge label={d.status} tone={d.status === 'APROBADA' ? 'emerald' : d.status === 'POR_APROBACION' ? 'amber' : d.status === 'RECHAZADA' ? 'crimson' : 'primary'} />
                    <StatusBadge label={d.batchMode} tone="neutral" />
                  </div>
                  <div className="text-sm font-bold">{d.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{d.items.length} línea(s) · {d.requesterName} {d.linkedPurchaseCodes?.length ? `· OCs: ${d.linkedPurchaseCodes.join(', ')}` : ''}</div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="mr-2 text-right font-mono">
                    <div className="text-sm font-bold text-kalpe-emerald">{formatUsd(d.totalUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">Sub {formatUsd(d.subtotalUsd)}</div>
                  </div>
                  <button type="button" onClick={() => printQuoteDraftDocument(d, company, bcvRate, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-2" title="PDF Cotización"><Printer className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => openDraftModal(d)} className="rounded-lg border border-kalpe-border p-2" title="Editar borrador"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" disabled={busy} onClick={() => void convertDraftToOcs(d)} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"><Send className="h-3.5 w-3.5" /> Convertir a OC(s)</button>
                  <button type="button" onClick={() => void deleteGenericWorkspaceRecord(db, wsId, 'quote_drafts', d.id).then(() => onNotify('Borrador eliminado.'))} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* TAB 3: SUPPLIER PRICES */}
      {tab === 'prices' && (
        <div className="space-y-3">
          <div className="flex justify-end">
            <button type="button" onClick={() => openPriceModal()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Agregar Precio Proveedor</button>
          </div>
          {filteredPrices.length === 0 ? <EmptyState title="Sin precios de proveedores" subtitle="Registra listas de precios para habilitar el comparador inteligente." /> : (
            <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr><th className="px-4 py-3">SKU / Producto</th><th className="px-4 py-3">Proveedor</th><th className="px-4 py-3">Presentación</th><th className="px-4 py-3 text-right">Precio USD</th><th className="px-4 py-3">IVA</th><th className="px-4 py-3 text-right">Acciones</th></tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {filteredPrices.map((sp) => (
                    <tr key={sp.id}>
                      <td className="px-4 py-3"><div className="font-mono font-bold">{sp.productSku}</div><div>{sp.productDescription}</div></td>
                      <td className="px-4 py-3 font-semibold">{sp.supplierName}</td>
                      <td className="px-4 py-3 text-kalpe-inkMuted">{sp.presentation || '—'}</td>
                      <td className="px-4 py-3 text-right font-mono font-bold">{formatUsd(sp.unitPriceUsd)}</td>
                      <td className="px-4 py-3"><StatusBadge label={sp.includesIva ? 'INCLUIDO' : '+ IVA'} tone={sp.includesIva ? 'emerald' : 'amber'} /></td>
                      <td className="px-4 py-3 text-right">
                        <div className="flex justify-end gap-1.5">
                          <button type="button" onClick={() => openPriceModal(sp)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => void deleteSupplierPrice(db, wsId, sp.id).then(() => onNotify('Precio eliminado.'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {/* Quote Draft Builder Modal */}
      <ModalDialog open={draftModal} title={editDraft ? `Cotizador — ${editDraft.quoteCode}` : 'Cotizador Comparativo Multi-Proveedor'} size="xl" onClose={() => setDraftModal(false)}>
        <div className="space-y-4 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Título cotización *"><input value={dTitle} onChange={(e) => setDTitle(e.target.value)} className={inputCls} /></Field>
            <Field label="Modalidad lote">
              <select value={dMode} onChange={(e) => setDMode(e.target.value)} className={inputCls}>
                <option value="PUNTUAL">Compra Puntual</option><option value="MENSUAL">Reposición Mensual</option><option value="URGENTE">Urgente</option>
              </select>
            </Field>
            <Field label="Peso Cercanía (0 - 1)"><input type="number" step="0.1" min="0" max="1" value={dProxWeight} onChange={(e) => setDProxWeight(e.target.value)} className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2"><input type="checkbox" checked={dRespectMin} onChange={(e) => setDRespectMin(e.target.checked)} /> Respetar pedido mínimo por proveedor</label>

          <div className="grid gap-4 lg:grid-cols-3">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="font-bold">Agregar SKUs</div>
              <input value={dSkuSearch} onChange={(e) => setDSkuSearch(e.target.value)} placeholder="Buscar SKU..." className={inputCls} />
              <div className="max-h-56 space-y-1 overflow-y-auto">
                {companyProducts.filter((p) => !dSkuSearch || normalizeSearch(`${p.sku} ${p.description}`).includes(normalizeSearch(dSkuSearch))).slice(0, 25).map((p) => (
                  <button key={p.id} type="button" onClick={() => addProductToDraft(p)} className="flex w-full justify-between rounded-lg border border-kalpe-border px-2.5 py-1.5 text-left hover:border-kalpe-primary">
                    <span className="truncate">{p.sku} — {p.description}</span>
                    <span className="font-bold text-kalpe-primary">+</span>
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2 rounded-xl border border-kalpe-border p-3 lg:col-span-2">
              <div className="flex items-center justify-between font-bold">
                <span>Líneas en cotización ({dItems.length})</span>
                <span className="font-mono text-kalpe-emerald">Total Est: {formatUsd(computeDraftTotals(dItems).totalUsd)}</span>
              </div>
              <div className="max-h-60 space-y-2 overflow-y-auto">
                {dItems.map((it, idx) => {
                  const offers = offerCandidatesForSku(it.sku);
                  return (
                    <div key={`${it.sku}_${idx}`} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <div className="min-w-0 flex-1 font-semibold">{it.sku} · {it.description}</div>
                        <input type="number" step="0.1" min="0.1" value={it.quantity} onChange={(e) => setDItems((prev) => prev.map((x, i) => i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x))} className="w-16 rounded-lg border border-kalpe-border bg-kalpe-bg px-1.5 py-1 text-right font-mono" />
                        <button type="button" onClick={() => setDItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                      <div className="mt-1.5 flex flex-wrap items-center gap-2">
                        <select
                          value={it.selectedSupplierId}
                          onChange={(e) => {
                            const selSup = snapshot.suppliers.find((s) => s.id === e.target.value);
                            const matchOffer = offers.find((o) => o.sp.supplierId === e.target.value);
                            setDItems((prev) => prev.map((x, i) => i === idx ? {
                              ...x,
                              selectedSupplierId: e.target.value,
                              selectedSupplierName: selSup?.name || 'Por definir',
                              unitBasePriceUsd: matchOffer ? matchOffer.sp.unitPriceUsd : x.unitBasePriceUsd,
                              manualSelection: true,
                            } : x));
                          }}
                          className="flex-1 rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-[11px]"
                        >
                          <option value="">-- Proveedor recomendado / manual --</option>
                          {offers.map((o, oi) => (
                            <option key={o.sp.id} value={o.sp.supplierId}>
                              {oi === 0 ? '★ MEJOR · ' : ''}{o.sp.supplierName} — {formatUsd(o.netUnit)} c/IVA ({o.sup?.distanceKm || 0}km)
                            </option>
                          ))}
                          {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                        </select>
                        <input type="number" step="0.01" value={it.unitBasePriceUsd} onChange={(e) => setDItems((prev) => prev.map((x, i) => i === idx ? { ...x, unitBasePriceUsd: parseFloat(e.target.value) || 0 } : x))} className="w-20 rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-right font-mono" />
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>

          <Field label="Observaciones"><input value={dObs} onChange={(e) => setDObs(e.target.value)} className={inputCls} /></Field>
          <div className="flex flex-wrap justify-end gap-2">
            <button type="button" onClick={() => setDraftModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
            <button type="button" disabled={busy} onClick={() => void handleSaveDraft('EN_PROCESO')} className="rounded-xl border border-kalpe-primary px-4 py-2 font-bold text-kalpe-primary">Guardar Borrador</button>
            <button type="button" disabled={busy} onClick={() => void handleSaveDraft('POR_APROBACION')} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Enviar a Aprobación Gerencial</button>
          </div>
        </div>
      </ModalDialog>

      {/* Detail OC Modal */}
      <ModalDialog open={Boolean(detailReq)} title={`Detalle ${detailReq?.requestCode || ''}`} subtitle={detailReq?.title} size="lg" onClose={() => setDetailReq(null)}>
        {detailReq && (
          <div className="space-y-3 text-xs">
            <div className="grid gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3 sm:grid-cols-3">
              <div><span className="text-kalpe-inkMuted">Proveedor:</span> <strong>{detailReq.supplierName}</strong></div>
              <div><span className="text-kalpe-inkMuted">Urgencia:</span> <strong>{detailReq.urgency}</strong></div>
              <div><span className="text-kalpe-inkMuted">Estado:</span> <StatusBadge label={detailReq.status} tone="primary" /></div>
              <div className="sm:col-span-3"><span className="text-kalpe-inkMuted">Justificación:</span> {detailReq.justification || '—'}</div>
            </div>
            <div className="overflow-x-auto rounded-xl border border-kalpe-border">
              <table className="w-full text-left text-xs">
                <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr><th className="px-3 py-2">SKU</th><th className="px-3 py-2">Descripción</th><th className="px-3 py-2 text-right">Cant.</th><th className="px-3 py-2 text-right">Costo</th><th className="px-3 py-2 text-right">Total</th></tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {detailReq.items.map((it, idx) => (
                    <tr key={`${it.sku}_${idx}`}>
                      <td className="px-3 py-2 font-mono">{it.sku}</td>
                      <td className="px-3 py-2">{it.description}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatQty(it.quantity)} {it.uom}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatUsd(it.unitCostUsd)}</td>
                      <td className="px-3 py-2 text-right font-mono font-bold">{formatUsd(it.quantity * it.unitCostUsd)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex items-center justify-between">
              <button type="button" onClick={() => printPurchaseOrderDocument(detailReq, company, bcvRate, snapshot.noteTemplates)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk"><Printer className="h-3.5 w-3.5" /> Imprimir OC</button>
              <div className="flex gap-4 font-mono">
                <span>Sub: {formatUsd(detailReq.subtotalUsd)}</span>
                <span>IVA: {formatUsd(detailReq.ivaUsd)}</span>
                <span>Ret: -{formatUsd(detailReq.withholdingUsd)}</span>
                <span className="font-bold text-kalpe-primary">Neto: {formatUsd(detailReq.totalUsd)}</span>
              </div>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Create OC Modal */}
      <ModalDialog open={createOpen} title="Nueva Solicitud / Orden de Compra" size="xl" onClose={() => setCreateOpen(false)}>
        <form onSubmit={submitOc} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Título de la compra *"><input required value={ocTitle} onChange={(e) => setOcTitle(e.target.value)} className={inputCls} /></Field>
            <Field label="Proveedor">
              <select value={ocSupplierId} onChange={(e) => setOcSupplierId(e.target.value)} className={inputCls}>
                <option value="">-- Por definir --</option>
                {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
            <Field label="Urgencia">
              <select value={ocUrgency} onChange={(e) => setOcUrgency(e.target.value as typeof ocUrgency)} className={inputCls}>
                <option value="BAJA">Baja</option><option value="MEDIA">Media</option><option value="ALTA">Alta</option><option value="CRITICA">Crítica</option>
              </select>
            </Field>
          </div>
          <Field label="Justificación"><input value={ocJust} onChange={(e) => setOcJust(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <input value={pickerSku} onChange={(e) => setPickerSku(e.target.value)} placeholder="Buscar SKU para agregar..." className={inputCls} />
              <div className="max-h-48 space-y-1 overflow-y-auto">
                {companyProducts.filter((p) => !pickerSku || normalizeSearch(`${p.sku} ${p.description}`).includes(normalizeSearch(pickerSku))).slice(0, 25).map((p) => (
                  <button key={p.id} type="button" onClick={() => addProductToOc(p)} className="flex w-full justify-between rounded-lg border border-kalpe-border px-2.5 py-1.5 text-left text-[11px] hover:border-kalpe-primary">
                    <span className="truncate">{p.sku} — {p.description}</span>
                    <span className="font-mono font-bold text-kalpe-primary">+</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="text-xs font-bold">Ítems ({ocItems.length})</div>
              <div className="max-h-48 space-y-2 overflow-y-auto">
                {ocItems.map((it, idx) => (
                  <div key={`${it.sku}_${idx}`} className="flex items-center gap-2 text-xs">
                    <span className="min-w-0 flex-1 truncate">{it.description}</span>
                    <input type="number" step="0.01" value={it.quantity} onChange={(e) => setOcItems((prev) => prev.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x)))} className="w-16 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-1.5 py-1 text-right font-mono text-xs" />
                    <input type="number" step="0.01" value={it.unitCostUsd} onChange={(e) => setOcItems((prev) => prev.map((x, i) => (i === idx ? { ...x, unitCostUsd: parseFloat(e.target.value) || 0 } : x)))} className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-1.5 py-1 text-right font-mono text-xs" />
                    <button type="button" onClick={() => setOcItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                ))}
              </div>
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">{busy ? 'Creando...' : 'Crear Solicitud OC'}</button>
          </div>
        </form>
      </ModalDialog>

      {/* Supplier Price Modal */}
      <ModalDialog open={priceModalOpen} title={editingPrice ? 'Editar Precio de Proveedor' : 'Nuevo Precio de Proveedor'} size="md" onClose={() => setPriceModalOpen(false)}>
        <form onSubmit={savePrice} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="SKU *"><input required value={pSku} onChange={(e) => setPSku(e.target.value)} className={inputCls} /></Field>
            <Field label="Proveedor *">
              <select required value={pSupId} onChange={(e) => setPSupId(e.target.value)} className={inputCls}>
                {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Descripción del producto *"><input required value={pDesc} onChange={(e) => setPDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Precio USD *"><input required type="number" step="0.01" value={pPrice} onChange={(e) => setPPrice(e.target.value)} className={inputCls} /></Field>
            <Field label="Presentación"><input value={pPres} onChange={(e) => setPPres(e.target.value)} placeholder="Ej: Galón 4L" className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={pIncludesIva} onChange={(e) => setPIncludesIva(e.target.checked)} /> El precio ya incluye IVA (16%)</label>
          <Field label="Notas"><input value={pNotes} onChange={(e) => setPNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setPriceModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title={`Eliminar ${deleteTarget?.requestCode || ''}`} message="Esta acción eliminará la solicitud de compra de forma permanente." danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deletePurchaseRequest(db, wsId, user, role, deleteTarget).then(() => { onNotify('OC eliminada.'); setDeleteTarget(null); }).catch((err) => onNotify(err.message, 'error')).finally(() => setBusy(false)); }} />
    </div>
  );
};
