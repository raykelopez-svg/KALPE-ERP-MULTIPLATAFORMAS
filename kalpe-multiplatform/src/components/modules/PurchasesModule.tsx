import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CheckCircle2,
  Download,
  Edit3,
  Eye,
  PackageCheck,
  Plus,
  Printer,
  Trash2,
  XCircle,
} from 'lucide-react';
import type {
  DocumentLineItem,
  ErpRole,
  ErpSnapshot,
  Product,
  PurchaseRequest,
  SupplierPriceEntry,
} from '../../lib/types';
import {
  createOrUpdateSupplierPrice,
  createPurchaseRequest,
  decidePurchaseRequest,
  deletePurchaseRequest,
  deleteSupplierPrice,
  receivePurchaseRequest,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatQty,
  formatUsd,
  normalizeSearch,
  printPurchaseOrderDocument,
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
}

export const PurchasesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'requests' | 'quoter' | 'mrp' | 'prices'>('requests');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [urgencyFilter, setUrgencyFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  const [createOpen, setCreateOpen] = useState(false);
  const [detailReq, setDetailReq] = useState<PurchaseRequest | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<PurchaseRequest | null>(null);
  const [priceModalOpen, setPriceModalOpen] = useState(false);
  const [editingPrice, setEditingPrice] = useState<SupplierPriceEntry | null>(null);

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

  const filteredRequests = useMemo(() => {
    const q = normalizeSearch(search);
    return companyRequests.filter((r) => {
      if (statusFilter !== 'TODOS' && r.status !== statusFilter) return false;
      if (urgencyFilter !== 'TODOS' && r.urgency !== urgencyFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${r.requestCode} ${r.title} ${r.supplierName} ${r.requesterName} ${r.justification}`).includes(q);
    });
  }, [companyRequests, search, statusFilter, urgencyFilter]);

  const mrpSuggestions = useMemo(
    () =>
      companyProducts
        .filter((p) => p.currentStock <= p.minStock)
        .map((p) => {
          const suggestedQty = Math.max(1, Math.ceil((p.minStock * 2) - p.currentStock));
          const bestPrice = snapshot.supplierPrices
            .filter((sp) => sp.productSku.toUpperCase() === p.sku.toUpperCase())
            .sort((a, b) => a.unitPriceUsd - b.unitPriceUsd)[0];
          return { product: p, suggestedQty, bestPrice };
        }),
    [companyProducts, snapshot.supplierPrices]
  );

  const groupedQuotes = useMemo(() => {
    const q = normalizeSearch(search);
    const map = new Map<string, SupplierPriceEntry[]>();
    for (const sp of snapshot.supplierPrices) {
      if (q && !normalizeSearch(`${sp.productSku} ${sp.productDescription} ${sp.supplierName}`).includes(q)) continue;
      const key = sp.productSku.toUpperCase();
      const arr = map.get(key) || [];
      arr.push(sp);
      map.set(key, arr);
    }
    return Array.from(map.entries()).map(([sku, offers]) => ({
      sku,
      description: offers[0]?.productDescription || sku,
      offers: offers.sort((a, b) => a.unitPriceUsd - b.unitPriceUsd),
    }));
  }, [snapshot.supplierPrices, search]);

  const filteredPrices = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.supplierPrices.filter(
      (sp) => !q || normalizeSearch(`${sp.productSku} ${sp.productDescription} ${sp.supplierName}`).includes(q)
    );
  }, [snapshot.supplierPrices, search]);

  const openQuickOc = (title: string, supId: string, item: DocumentLineItem) => {
    setOcTitle(title);
    setOcSupplierId(supId);
    setOcUrgency('ALTA');
    setOcJust('Generada desde comparador / proyección MRP');
    setOcItems([item]);
    setCreateOpen(true);
  };

  const addProductToOc = (p: Product) => {
    setOcItems((prev) => [
      ...prev,
      {
        productId: p.id,
        sku: p.sku,
        description: p.description,
        uom: p.uom,
        quantity: 1,
        unitCostUsd: p.averageCostUsd,
        ivaPercent: p.ivaPercent,
      },
    ]);
  };

  const submitOc = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    if (ocItems.length === 0) {
      onNotify('Agrega al menos un ítem a la OC.', 'error');
      return;
    }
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
    if (!sup) {
      onNotify('Selecciona un proveedor.', 'error');
      return;
    }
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
      onNotify('Precio de proveedor guardado.');
      setPriceModalOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando precio', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCsv = () => {
    exportRowsToCsv(
      `compras_oc_${company?.shortName || 'kalpe'}.csv`,
      ['Código', 'Título', 'Proveedor', 'Urgencia', 'Estado', 'Subtotal', 'IVA', 'Retención', 'Total USD'],
      filteredRequests.map((r) => [
        r.requestCode, r.title, r.supplierName, r.urgency, r.status,
        r.subtotalUsd.toFixed(2), r.ivaUsd.toFixed(2), r.withholdingUsd.toFixed(2), r.totalUsd.toFixed(2),
      ])
    );
  };

  const pendingCount = companyRequests.filter((r) => r.status === 'PENDIENTE').length;
  const approvedCount = companyRequests.filter((r) => r.status === 'APROBADA').length;
  const receivedCount = companyRequests.filter((r) => r.status === 'RECIBIDA').length;
  const totalCommitted = companyRequests.filter((r) => r.status !== 'RECHAZADA').reduce((s, r) => s + r.totalUsd, 0);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Compras, Cotizador y MRP"
        subtitle={`Órdenes de compra, comparativa de precios y reposición para ${company?.name || ''}`}
        actions={
          <>
            <button type="button" onClick={exportCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button type="button" onClick={() => openPriceModal()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
              <Plus className="h-3.5 w-3.5" /> Precio Proveedor
            </button>
            <button type="button" onClick={() => { setOcItems([]); setCreateOpen(true); }} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
              <Plus className="h-3.5 w-3.5" /> Nueva OC
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Pendientes Aprobación" value={String(pendingCount)} tone={pendingCount > 0 ? 'amber' : 'emerald'} />
        <StatTile label="Aprobadas por Recibir" value={String(approvedCount)} tone="primary" />
        <StatTile label="Recibidas en Almacén" value={String(receivedCount)} tone="emerald" />
        <StatTile label="Monto Comprometido" value={formatUsd(totalCommitted)} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); }}
        tabs={[
          { id: 'requests', label: 'Solicitudes OC', count: companyRequests.length },
          { id: 'quoter', label: 'Cotizador Comparativo', count: groupedQuotes.length },
          { id: 'mrp', label: 'Proyección MRP', count: mrpSuggestions.length },
          { id: 'prices', label: 'Precios Proveedores', count: snapshot.supplierPrices.length },
        ]}
      />

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder={tab === 'requests' ? 'Buscar OC, título, proveedor...' : 'Buscar SKU, producto o proveedor...'}
        resultCount={tab === 'requests' ? filteredRequests.length : tab === 'mrp' ? mrpSuggestions.length : tab === 'quoter' ? groupedQuotes.length : filteredPrices.length}
      >
        {tab === 'requests' && (
          <>
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Estado: Todos</option>
              <option value="PENDIENTE">Pendiente</option>
              <option value="APROBADA">Aprobada</option>
              <option value="RECIBIDA">Recibida</option>
              <option value="RECHAZADA">Rechazada</option>
            </select>
            <select value={urgencyFilter} onChange={(e) => setUrgencyFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Urgencia: Todas</option>
              <option value="CRITICA">Crítica</option>
              <option value="ALTA">Alta</option>
              <option value="MEDIA">Media</option>
              <option value="BAJA">Baja</option>
            </select>
          </>
        )}
      </SearchFilterBar>

      {tab === 'requests' && (
        filteredRequests.length === 0 ? (
          <EmptyState title="Sin solicitudes de compra" subtitle="Crea una nueva orden de compra o ajusta los filtros." />
        ) : (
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
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Proveedor: <strong>{r.supplierName}</strong> · Solicita: {r.requesterName} · {r.items.length} ítem(s)
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="mr-2 text-right">
                    <div className="font-mono text-sm font-bold">{formatUsd(r.totalUsd)}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">IVA {formatUsd(r.ivaUsd)}</div>
                  </div>
                  <button type="button" onClick={() => setDetailReq(r)} className="rounded-lg border border-kalpe-border p-2 hover:border-kalpe-primary" title="Ver detalle"><Eye className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => printPurchaseOrderDocument(r, company, bcvRate)} className="rounded-lg border border-kalpe-border p-2 hover:border-kalpe-primary" title="Imprimir OC"><Printer className="h-3.5 w-3.5" /></button>
                  {r.status === 'PENDIENTE' && (
                    <>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'APROBADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Aprobar</button>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'RECHAZADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"><XCircle className="h-3.5 w-3.5" /> Rechazar</button>
                    </>
                  )}
                  {r.status === 'APROBADA' && (
                    <button type="button" disabled={busy} onClick={() => void handleReceive(r)} className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"><PackageCheck className="h-3.5 w-3.5" /> Recibir Stock</button>
                  )}
                  <button type="button" onClick={() => setDeleteTarget(r)} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson hover:bg-kalpe-crimson-soft" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'quoter' && (
        groupedQuotes.length === 0 ? (
          <EmptyState title="Sin cotizaciones comparables" subtitle="Agrega precios de proveedores en la pestaña Precios Proveedores para comparar lado a lado." />
        ) : (
          <div className="space-y-3">
            {groupedQuotes.map((g) => (
              <div key={g.sku} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
                <div className="mb-2 flex items-center justify-between">
                  <div>
                    <div className="font-mono text-xs font-bold text-kalpe-primary">{g.sku}</div>
                    <div className="text-sm font-bold">{g.description}</div>
                  </div>
                  <StatusBadge label={`${g.offers.length} oferta(s)`} tone="primary" />
                </div>
                <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                  {g.offers.map((offer, idx) => {
                    const sup = snapshot.suppliers.find((s) => s.id === offer.supplierId);
                    const unitNet = offer.includesIva ? offer.unitPriceUsd : offer.unitPriceUsd * 1.16;
                    return (
                      <div key={offer.id} className={`rounded-xl border p-3 text-xs ${idx === 0 ? 'border-kalpe-emerald bg-kalpe-emerald-soft/40' : 'border-kalpe-border bg-kalpe-bg/40'}`}>
                        <div className="flex items-center justify-between gap-2">
                          <span className="truncate font-bold">{offer.supplierName}</span>
                          {idx === 0 && <StatusBadge label="MEJOR" tone="emerald" />}
                        </div>
                        <div className="mt-1 font-mono text-base font-bold">{formatUsd(offer.unitPriceUsd)}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">
                          {offer.includesIva ? 'Incluye IVA' : `Con IVA: ${formatUsd(unitNet)}`} · {sup?.logisticsMode || '—'}
                        </div>
                        <button
                          type="button"
                          onClick={() => openQuickOc(`Reposición ${offer.productDescription}`, offer.supplierId, {
                            productId: companyProducts.find((p) => p.sku.toUpperCase() === offer.productSku.toUpperCase())?.id || '',
                            sku: offer.productSku,
                            description: offer.productDescription,
                            uom: 'UND',
                            quantity: 10,
                            unitCostUsd: offer.unitPriceUsd,
                            ivaPercent: 16,
                          })}
                          className="mt-2 w-full rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                        >
                          Crear OC en 1 clic
                        </button>
                      </div>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'mrp' && (
        mrpSuggestions.length === 0 ? (
          <EmptyState title="Stock saludable" subtitle="Todos los productos superan su stock mínimo configurado." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Producto</th>
                  <th className="px-4 py-3 text-right">Stock Actual</th>
                  <th className="px-4 py-3 text-right">Mínimo</th>
                  <th className="px-4 py-3 text-right">Sugerido</th>
                  <th className="px-4 py-3">Mejor Proveedor</th>
                  <th className="px-4 py-3 text-right">Acción</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {mrpSuggestions.map(({ product, suggestedQty, bestPrice }) => (
                  <tr key={product.id}>
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-kalpe-crimson">{product.sku}</div>
                      <div className="font-semibold">{product.description}</div>
                    </td>
                    <td className="px-4 py-3 text-right font-mono font-bold text-kalpe-crimson">{formatQty(product.currentStock)}</td>
                    <td className="px-4 py-3 text-right font-mono">{formatQty(product.minStock)}</td>
                    <td className="px-4 py-3 text-right font-mono font-bold text-kalpe-emerald">{suggestedQty} {product.uom}</td>
                    <td className="px-4 py-3">{bestPrice ? `${bestPrice.supplierName} (${formatUsd(bestPrice.unitPriceUsd)})` : 'Sin precio registrado'}</td>
                    <td className="px-4 py-3 text-right">
                      <button
                        type="button"
                        onClick={() => openQuickOc(`MRP ${product.description}`, bestPrice?.supplierId || '', {
                          productId: product.id,
                          sku: product.sku,
                          description: product.description,
                          uom: product.uom,
                          quantity: suggestedQty,
                          unitCostUsd: bestPrice?.unitPriceUsd || product.averageCostUsd,
                          ivaPercent: product.ivaPercent,
                        })}
                        className="rounded-lg bg-kalpe-primary px-3 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                      >
                        Generar OC
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'prices' && (
        filteredPrices.length === 0 ? (
          <EmptyState title="Sin precios de proveedores" subtitle="Registra listas de precios para habilitar el cotizador comparativo y MRP." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Producto</th>
                  <th className="px-4 py-3">Proveedor</th>
                  <th className="px-4 py-3">Presentación</th>
                  <th className="px-4 py-3 text-right">Precio USD</th>
                  <th className="px-4 py-3">IVA</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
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
        )
      )}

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
            <div className="flex justify-end gap-4 font-mono text-xs">
              <span>Sub: {formatUsd(detailReq.subtotalUsd)}</span>
              <span>IVA: {formatUsd(detailReq.ivaUsd)}</span>
              <span>Ret: -{formatUsd(detailReq.withholdingUsd)}</span>
              <span className="font-bold text-kalpe-primary">Neto: {formatUsd(detailReq.totalUsd)}</span>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Create OC Modal */}
      <ModalDialog open={createOpen} title="Nueva Solicitud / Orden de Compra" size="xl" onClose={() => setCreateOpen(false)}>
        <form onSubmit={submitOc} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Título de la compra *">
              <input required value={ocTitle} onChange={(e) => setOcTitle(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Proveedor">
              <select value={ocSupplierId} onChange={(e) => setOcSupplierId(e.target.value)} className={inputCls}>
                <option value="">-- Por definir --</option>
                {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
            <Field label="Urgencia">
              <select value={ocUrgency} onChange={(e) => setOcUrgency(e.target.value as typeof ocUrgency)} className={inputCls}>
                <option value="BAJA">Baja</option>
                <option value="MEDIA">Media</option>
                <option value="ALTA">Alta</option>
                <option value="CRITICA">Crítica</option>
              </select>
            </Field>
          </div>
          <Field label="Justificación">
            <input value={ocJust} onChange={(e) => setOcJust(e.target.value)} className={inputCls} />
          </Field>
          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <input value={pickerSku} onChange={(e) => setPickerSku(e.target.value)} placeholder="Buscar SKU para agregar..." className={inputCls} />
              <div className="max-h-48 space-y-1 overflow-y-auto">
                {companyProducts
                  .filter((p) => !pickerSku || normalizeSearch(`${p.sku} ${p.description}`).includes(normalizeSearch(pickerSku)))
                  .slice(0, 25)
                  .map((p) => (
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
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Creando...' : 'Crear Solicitud OC'}
            </button>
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
          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={pIncludesIva} onChange={(e) => setPIncludesIva(e.target.checked)} />
            El precio ya incluye IVA (16%)
          </label>
          <Field label="Notas"><input value={pNotes} onChange={(e) => setPNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setPriceModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title={`Eliminar ${deleteTarget?.requestCode || ''}`}
        message="Esta acción eliminará la solicitud de compra de forma permanente."
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deletePurchaseRequest(db, wsId, user, role, deleteTarget)
            .then(() => { onNotify('OC eliminada.'); setDeleteTarget(null); })
            .catch((err) => onNotify(err.message, 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
