import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Calculator,
  ChevronLeft,
  ChevronRight,
  Download,
  Edit3,
  Plus,
  Printer,
  ShoppingCart,
  Trash2,
  Upload,
} from 'lucide-react';
import type {
  ClientDotationItem,
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  QuoteDraftItemPayload,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  logAudit,
  saveQuoteDraft,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import { exportRowsToCsv, formatQty, formatUsd, normalizeSearch } from '../../lib/formatters';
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
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

function currentYearMonth(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

function shiftYearMonth(ym: string, deltaMonths: number): string {
  const [y, m] = ym.split('-').map((n) => parseInt(n, 10));
  const dt = new Date(y || 2026, (m || 1) - 1 + deltaMonths, 1);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}`;
}

function formatYearMonthLabel(ym: string): string {
  const [y, m] = ym.split('-').map((n) => parseInt(n, 10));
  const months = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
  return `${months[(m - 1) % 12] || 'Mes'} ${y}`;
}

function horizonMultiplier(freq: string | undefined, horizonMonths: number, baseMonthIdx: number): number {
  const f = (freq || 'MENSUAL').toUpperCase();
  switch (f) {
    case 'SEMANAL':
      return 4 * horizonMonths;
    case 'QUINCENAL':
      return 2 * horizonMonths;
    case 'MENSUAL':
      return horizonMonths;
    case 'BIMESTRAL':
      return Math.ceil(horizonMonths / 2);
    case 'TRIMESTRAL':
      return horizonMonths === 1 ? (baseMonthIdx % 3 === 0 ? 1 : 1 / 3) : Math.ceil(horizonMonths / 3);
    case 'CUATRIMESTRAL':
      return Math.max(1 / 4, horizonMonths / 4);
    case 'SEMESTRAL':
      return Math.max(1 / 6, horizonMonths / 6);
    case 'ANUAL':
      return Math.max(1 / 12, horizonMonths / 12);
    case 'UNICO':
      return 1;
    default:
      return horizonMonths;
  }
}

export const MrpModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'projection' | 'dotations'>('projection');
  const [search, setSearch] = useState('');
  const [deficitOnly, setDeficitOnly] = useState(false);
  const [baseMonth, setBaseMonth] = useState(currentYearMonth());
  const [horizonMonths, setHorizonMonths] = useState<1 | 2 | 3 | 6>(1);
  const [scope, setScope] = useState<'COMPANY' | 'GROUP'>('COMPANY');
  const [selectedSkus, setSelectedSkus] = useState<Record<string, boolean>>({});
  const [customBuyQty, setCustomBuyQty] = useState<Record<string, number>>({});
  const [exportOpen, setExportOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  const [dotModal, setDotModal] = useState(false);
  const [editDot, setEditDot] = useState<ClientDotationItem | null>(null);
  const [clientId, setClientId] = useState('');
  const [sku, setSku] = useState('');
  const [qty, setQty] = useState('1');
  const [freq, setFreq] = useState('MENSUAL');
  const [nextDate, setNextDate] = useState('');

  const scopedProducts = useMemo(
    () => (scope === 'GROUP' ? snapshot.products : snapshot.products.filter((p) => p.companyId === cid)),
    [snapshot.products, cid, scope]
  );
  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const scopedDotations = useMemo(
    () => (scope === 'GROUP' ? snapshot.clientDotations : snapshot.clientDotations.filter((d) => d.companyId === cid)),
    [snapshot.clientDotations, cid, scope]
  );
  const companyDotations = useMemo(() => snapshot.clientDotations.filter((d) => d.companyId === cid), [snapshot.clientDotations, cid]);

  // Best supplier price lookup per SKU
  const bestSupplierBySku = useMemo(() => {
    const map = new Map<string, { supplierId: string; supplierName: string; netPriceUsd: number; includesIva: boolean }>();
    for (const sp of snapshot.supplierPrices) {
      const k = sp.productSku.toUpperCase();
      const net = sp.includesIva ? sp.unitPriceUsd / 1.16 : sp.unitPriceUsd;
      const prev = map.get(k);
      if (!prev || (net > 0 && net < prev.netPriceUsd)) {
        map.set(k, {
          supplierId: sp.supplierId,
          supplierName: sp.supplierName,
          netPriceUsd: Number(net.toFixed(2)),
          includesIva: sp.includesIva,
        });
      }
    }
    return map;
  }, [snapshot.supplierPrices]);

  const mrpRows = useMemo(() => {
    const baseMonthIdx = Math.max(0, (parseInt(baseMonth.split('-')[1] || '1', 10) || 1) - 1);
    const demandBySku = new Map<string, { demand: number; clients: Set<string>; desc: string }>();

    for (const d of scopedDotations) {
      const k = d.productSku.toUpperCase();
      const mult = horizonMultiplier(d.frequency, horizonMonths, baseMonthIdx);
      const prev = demandBySku.get(k) || { demand: 0, clients: new Set<string>(), desc: d.productDescription };
      prev.demand += d.monthlyQuantity * mult;
      prev.clients.add(d.clientName);
      demandBySku.set(k, prev);
    }

    const stockBySku = new Map<
      string,
      { productId: string; description: string; uom: string; stock: number; minStock: number; avgCost: number; ivaPercent: 0 | 16 }
    >();
    for (const p of scopedProducts) {
      const k = p.sku.toUpperCase();
      const existing = stockBySku.get(k);
      if (existing) {
        existing.stock += p.currentStock;
        existing.minStock += p.minStock;
        if (existing.avgCost <= 0 && p.averageCostUsd > 0) existing.avgCost = p.averageCostUsd;
      } else {
        stockBySku.set(k, {
          productId: p.id,
          description: p.description,
          uom: p.uom,
          stock: p.currentStock,
          minStock: p.minStock,
          avgCost: p.averageCostUsd,
          ivaPercent: p.ivaPercent,
        });
      }
    }

    const allSkus = new Set<string>([...Array.from(demandBySku.keys()), ...Array.from(stockBySku.keys())]);

    return Array.from(allSkus)
      .map((code) => {
        const prod = stockBySku.get(code);
        const dem = demandBySku.get(code);
        const periodDemand = Number((dem?.demand || 0).toFixed(2));
        const stock = Number((prod?.stock || 0).toFixed(2));
        const minStock = Number((prod?.minStock || 0).toFixed(2));
        const targetStock = Math.max(periodDemand, minStock);
        const deficit = Number(Math.max(0, targetStock - stock).toFixed(2));
        const bestSup = bestSupplierBySku.get(code);
        const refUnitCost = bestSup?.netPriceUsd || prod?.avgCost || 0;
        const estCost = Number((deficit * refUnitCost).toFixed(2));
        return {
          sku: code,
          productId: prod?.productId || '',
          description: prod?.description || dem?.desc || code,
          uom: prod?.uom || 'UND',
          stock,
          minStock,
          periodDemand,
          deficit,
          unitCost: refUnitCost,
          bestSupplierId: bestSup?.supplierId || '',
          bestSupplierName: bestSup?.supplierName || '',
          estCost,
          clientList: Array.from(dem?.clients || []),
          clientCount: dem?.clients.size || 0,
          ivaPercent: prod?.ivaPercent ?? 16,
        };
      })
      .filter((r) => r.periodDemand > 0 || r.stock <= r.minStock)
      .sort((a, b) => b.deficit - a.deficit);
  }, [scopedDotations, scopedProducts, baseMonth, horizonMonths, bestSupplierBySku]);

  const filteredProjection = useMemo(() => {
    const q = normalizeSearch(search);
    return mrpRows.filter((r) => {
      if (deficitOnly && r.deficit <= 0) return false;
      if (!q) return true;
      return normalizeSearch(`${r.sku} ${r.description} ${r.bestSupplierName} ${r.clientList.join(' ')}`).includes(q);
    });
  }, [mrpRows, search, deficitOnly]);

  const filteredDotations = useMemo(() => {
    const q = normalizeSearch(search);
    return companyDotations.filter(
      (d) => !q || normalizeSearch(`${d.clientName} ${d.productSku} ${d.productDescription} ${d.frequency}`).includes(q)
    );
  }, [companyDotations, search]);

  const skuWithDeficit = useMemo(() => mrpRows.filter((r) => r.deficit > 0), [mrpRows]);

  const activeSelectionRows = useMemo(() => {
    const hasManualChecks = Object.values(selectedSkus).some(Boolean);
    if (hasManualChecks) {
      return mrpRows.filter((r) => selectedSkus[r.sku] && (customBuyQty[r.sku] ?? r.deficit) > 0);
    }
    return skuWithDeficit;
  }, [mrpRows, selectedSkus, customBuyQty, skuWithDeficit]);

  const totalSelectedUsd = useMemo(
    () => activeSelectionRows.reduce((s, r) => s + (customBuyQty[r.sku] ?? r.deficit) * r.unitCost, 0),
    [activeSelectionRows, customBuyQty]
  );

  const openDotationForm = (dot?: ClientDotationItem) => {
    setEditDot(dot || null);
    setClientId(dot?.clientId || companyClients[0]?.id || '');
    setSku(dot?.productSku || companyProducts[0]?.sku || '');
    setQty(String(dot?.monthlyQuantity ?? 1));
    setFreq(dot?.frequency || 'MENSUAL');
    setNextDate(dot?.nextDeliveryDate || '');
    setDotModal(true);
  };

  const handleSaveDotation = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const cli = companyClients.find((c) => c.id === clientId);
    const prod = companyProducts.find((p) => p.sku.toUpperCase() === sku.toUpperCase());
    if (!cli || !prod) {
      onNotify('Selecciona un cliente y un producto SKU válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      const payload = {
        userId: user.uid,
        companyId: cid,
        clientId: cli.id,
        clientName: cli.name,
        productSku: prod.sku,
        productDescription: prod.description,
        uom: prod.uom,
        monthlyQuantity: Math.max(0.1, parseFloat(qty) || 1),
        frequency: freq,
        ...(nextDate ? { nextDeliveryDate: nextDate } : {}),
      };
      if (editDot) {
        await updateGenericWorkspaceRecord(db, wsId, 'client_dotations', editDot.id, payload);
        onNotify('Dotación actualizada.');
      } else {
        await createGenericWorkspaceRecord(db, wsId, 'client_dotations', 'dot', payload);
        await logAudit(db, wsId, user, cid, role, 'MRP', 'CREAR_DOTACION', prod.sku, `${cli.name}: ${qty} ${prod.uom} (${freq})`);
        onNotify('Dotación mensual registrada para proyección MRP.');
      }
      setDotModal(false);
    } finally {
      setBusy(false);
    }
  };

  const handleGeneratePurchaseDraft = async () => {
    if (!wsId || !cid || activeSelectionRows.length === 0) return;
    setBusy(true);
    try {
      const items: QuoteDraftItemPayload[] = activeSelectionRows.map((r) => {
        const buyQuantity = Number((customBuyQty[r.sku] ?? r.deficit).toFixed(2));
        return {
          productId: r.productId || r.sku,
          sku: r.sku,
          description: r.description,
          uom: r.uom,
          quantity: buyQuantity,
          selectedSupplierId: r.bestSupplierId || '',
          selectedSupplierName: r.bestSupplierName || 'Por cotizar en Compras',
          unitBasePriceUsd: r.unitCost,
          ivaPercent: r.ivaPercent,
        };
      });
      const subtotal = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd, 0).toFixed(2));
      const iva = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd * (i.ivaPercent / 100), 0).toFixed(2));
      await saveQuoteDraft(db, wsId, user, role, {
        companyId: cid,
        title: `Reposición MRP ${scope === 'GROUP' ? 'GRUPO' : company?.shortName || ''} · ${formatYearMonthLabel(baseMonth)} (${horizonMonths}M · ${items.length} SKUs)`,
        status: 'EN_PROCESO',
        batchMode: horizonMonths > 1 ? 'TRIMESTRAL' : 'MENSUAL',
        observation: `Generado desde Proyección MRP (${baseMonth}, horizonte ${horizonMonths} mes(es), alcance ${scope}).`,
        items,
        subtotalUsd: subtotal,
        ivaUsd: iva,
        totalUsd: Number((subtotal + iva).toFixed(2)),
      });
      onNotify(`Borrador enviado a Compras y Cotizador con ${items.length} SKUs (${formatUsd(subtotal + iva)}).`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando borrador', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportHeaders = [
    'SKU',
    'Descripción',
    'Sedes',
    `Demanda (${horizonMonths}M)`,
    'Stock Actual',
    'Mínimo',
    'Déficit',
    'Cant. a Comprar',
    'Mejor Proveedor',
    'Precio Ref. USD',
    'Inversión Est. USD',
  ];
  const exportRows = filteredProjection.map((r) => {
    const buyQ = customBuyQty[r.sku] ?? r.deficit;
    return [
      r.sku,
      r.description,
      r.clientCount,
      r.periodDemand,
      r.stock,
      r.minStock,
      r.deficit,
      buyQ,
      r.bestSupplierName || 'Sin cotizar',
      r.unitCost.toFixed(2),
      (buyQ * r.unitCost).toFixed(2),
    ];
  });

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Proyección MRP y Dotaciones"
        subtitle={`Demanda proyectada por mes base, horizonte y mejor proveedor — ${scope === 'GROUP' ? 'Todo el Grupo Corporativo' : company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button
                type="button"
                onClick={() => onOpenImport('CLIENT_DOTATIONS')}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Upload className="h-3.5 w-3.5" /> Importar Dotaciones
              </button>
            )}
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Printer className="h-3.5 w-3.5" /> PDF / Excel
            </button>
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(`mrp_${company?.shortName || 'kalpe'}_${baseMonth}.csv`, exportHeaders, exportRows.map((r) => r.map(String)))
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              disabled={busy || activeSelectionRows.length === 0}
              onClick={() => void handleGeneratePurchaseDraft()}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-3.5 py-2 text-xs font-bold text-white disabled:opacity-50"
            >
              <ShoppingCart className="h-3.5 w-3.5" /> Enviar al Cotizador ({activeSelectionRows.length})
            </button>
            <button
              type="button"
              data-tour-id="add_dotation_fab"
              onClick={() => openDotationForm()}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nueva Dotación
            </button>
          </>
        }
      />

      {/* APK MRP Controls Bar: Mes Base + Horizonte + Alcance */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3 text-xs">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-bold text-kalpe-inkMuted">Mes Base:</span>
          <div className="inline-flex items-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt">
            <button
              type="button"
              onClick={() => setBaseMonth((m) => shiftYearMonth(m, -1))}
              className="p-1.5 hover:text-kalpe-primary"
              aria-label="Mes anterior"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="px-2.5 font-mono font-bold">{formatYearMonthLabel(baseMonth)}</span>
            <button
              type="button"
              onClick={() => setBaseMonth((m) => shiftYearMonth(m, 1))}
              className="p-1.5 hover:text-kalpe-primary"
              aria-label="Mes siguiente"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>

          <span className="ml-2 font-bold text-kalpe-inkMuted">Horizonte:</span>
          <div className="inline-flex gap-1">
            {([1, 2, 3, 6] as const).map((h) => (
              <button
                key={h}
                type="button"
                onClick={() => setHorizonMonths(h)}
                className={`rounded-xl px-2.5 py-1.5 text-[11px] font-bold transition ${
                  horizonMonths === h
                    ? 'bg-kalpe-primary text-kalpe-primaryInk'
                    : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'
                }`}
              >
                {h} {h === 1 ? 'Mes' : 'Meses'}
              </button>
            ))}
          </div>
        </div>

        <div className="flex items-center gap-1.5">
          <span className="font-bold text-kalpe-inkMuted">Alcance:</span>
          <button
            type="button"
            onClick={() => setScope('COMPANY')}
            className={`rounded-xl px-3 py-1.5 text-[11px] font-bold transition ${
              scope === 'COMPANY'
                ? 'bg-kalpe-primary text-kalpe-primaryInk'
                : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
            }`}
          >
            {company?.shortName || 'Empresa Activa'}
          </button>
          <button
            type="button"
            onClick={() => setScope('GROUP')}
            className={`rounded-xl px-3 py-1.5 text-[11px] font-bold transition ${
              scope === 'GROUP'
                ? 'bg-kalpe-primary text-kalpe-primaryInk'
                : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
            }`}
          >
            Grupo Total ({snapshot.companies.length})
          </button>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="SKUs en Déficit" value={String(skuWithDeficit.length)} tone={skuWithDeficit.length > 0 ? 'crimson' : 'emerald'} />
        <StatTile label="Selección a Cotizar" value={formatUsd(totalSelectedUsd)} helper={`${activeSelectionRows.length} SKU(s) seleccionados`} tone="amber" />
        <StatTile label="Dotaciones Config." value={String(scopedDotations.length)} tone="primary" />
        <StatTile label="Clientes Activos" value={String(companyClients.filter((c) => c.active !== false).length)} />
      </div>

      <div data-tour-id="mrp_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'projection', label: `Proyección MRP (${horizonMonths}M)`, count: mrpRows.length },
            { id: 'dotations', label: 'Dotaciones por Cliente', count: companyDotations.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar SKU, producto, proveedor o cliente...">
        {tab === 'projection' && (
          <div className="flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-semibold">
              <input type="checkbox" checked={deficitOnly} onChange={(e) => setDeficitOnly(e.target.checked)} /> Solo con déficit
            </label>
            <button
              type="button"
              onClick={() => {
                const next: Record<string, boolean> = {};
                filteredProjection.filter((r) => r.deficit > 0).forEach((r) => { next[r.sku] = true; });
                setSelectedSkus(next);
              }}
              className="rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-[11px] font-bold text-kalpe-primary"
            >
              Marcar déficits
            </button>
            {Object.values(selectedSkus).some(Boolean) && (
              <button
                type="button"
                onClick={() => setSelectedSkus({})}
                className="rounded-xl border border-kalpe-border px-3 py-2 text-[11px] font-semibold text-kalpe-inkMuted"
              >
                Limpiar selección
              </button>
            )}
          </div>
        )}
      </SearchFilterBar>

      {tab === 'projection' &&
        (filteredProjection.length === 0 ? (
          <EmptyState
            title="Sin déficit ni demanda configurada"
            subtitle="Asigna dotaciones a tus clientes o ajusta stock mínimo en Catálogo."
          />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-3 py-3 text-center">Sel.</th>
                  <th className="px-3 py-3">SKU / Insumo / Sedes</th>
                  <th className="px-3 py-3 text-right">Demanda ({horizonMonths}M)</th>
                  <th className="px-3 py-3 text-right">Stock / Mín</th>
                  <th className="px-3 py-3 text-right">Déficit</th>
                  <th className="px-3 py-3 text-right">A Comprar</th>
                  <th className="px-3 py-3">Mejor Proveedor</th>
                  <th className="px-3 py-3 text-right">Inversión Est.</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredProjection.map((r) => {
                  const isChecked = Boolean(selectedSkus[r.sku]);
                  const buyVal = customBuyQty[r.sku] ?? r.deficit;
                  return (
                    <tr key={r.sku} className={`hover:bg-kalpe-surfaceAlt/40 ${isChecked ? 'bg-kalpe-primary-soft/20' : ''}`}>
                      <td className="px-3 py-3 text-center">
                        <input
                          type="checkbox"
                          checked={isChecked}
                          onChange={(e) => setSelectedSkus((prev) => ({ ...prev, [r.sku]: e.target.checked }))}
                          aria-label={`Seleccionar ${r.sku}`}
                        />
                      </td>
                      <td className="px-3 py-3">
                        <div className="font-mono font-bold text-kalpe-primary">{r.sku}</div>
                        <div className="font-semibold">{r.description}</div>
                        {r.clientList.length > 0 && (
                          <div className="mt-0.5 max-w-[260px] truncate text-[10px] text-kalpe-inkMuted" title={r.clientList.join(', ')}>
                            {r.clientCount} sede(s): {r.clientList.slice(0, 3).join(', ')}{r.clientList.length > 3 ? ` +${r.clientList.length - 3}` : ''}
                          </div>
                        )}
                      </td>
                      <td className="px-3 py-3 text-right font-mono font-bold">
                        {formatQty(r.periodDemand)} {r.uom}
                      </td>
                      <td className="px-3 py-3 text-right font-mono">
                        <div>{formatQty(r.stock)}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">Mín: {formatQty(r.minStock)}</div>
                      </td>
                      <td className="px-3 py-3 text-right">
                        <StatusBadge
                          label={r.deficit > 0 ? `-${formatQty(r.deficit)} ${r.uom}` : 'CUBIERTO'}
                          tone={r.deficit > 0 ? 'crimson' : 'emerald'}
                        />
                      </td>
                      <td className="px-3 py-3 text-right">
                        <input
                          type="number"
                          min="0"
                          step="0.5"
                          value={buyVal}
                          onChange={(e) => {
                            const val = Math.max(0, parseFloat(e.target.value) || 0);
                            setCustomBuyQty((prev) => ({ ...prev, [r.sku]: val }));
                            if (val > 0) setSelectedSkus((prev) => ({ ...prev, [r.sku]: true }));
                          }}
                          className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs font-bold"
                        />
                      </td>
                      <td className="px-3 py-3">
                        {r.bestSupplierName ? (
                          <div>
                            <div className="max-w-[160px] truncate font-semibold text-kalpe-emerald">{r.bestSupplierName}</div>
                            <div className="font-mono text-[10px] text-kalpe-inkMuted">{formatUsd(r.unitCost)} neto</div>
                          </div>
                        ) : (
                          <span className="text-[11px] text-kalpe-inkMuted">Ref. {formatUsd(r.unitCost)}</span>
                        )}
                      </td>
                      <td className="px-3 py-3 text-right font-mono font-bold">{formatUsd(buyVal * r.unitCost)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        ))}

      {tab === 'dotations' &&
        (filteredDotations.length === 0 ? (
          <EmptyState title="Sin dotaciones registradas" subtitle="Configura cuánto consume cada cliente por periodo o importa un Excel de dotaciones." />
        ) : (
          <div className="space-y-2">
            {filteredDotations.map((d) => (
              <div key={d.id} className="flex items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Calculator className="h-3.5 w-3.5 text-kalpe-primary" />
                    <span className="font-bold">{d.clientName}</span>
                    <StatusBadge label={d.frequency || 'MENSUAL'} tone="primary" />
                  </div>
                  <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                    <span className="font-mono font-bold">{d.productSku}</span> · {d.productDescription} · Cant.:{' '}
                    <strong className="text-kalpe-ink">{formatQty(d.monthlyQuantity)}</strong>
                    {d.nextDeliveryDate ? ` · Próx: ${d.nextDeliveryDate}` : ''}
                  </div>
                </div>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => openDotationForm(d)}
                    className="rounded-lg border border-kalpe-border p-2 hover:border-kalpe-primary"
                    title="Editar dotación"
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => void deleteGenericWorkspaceRecord(db, wsId, 'client_dotations', d.id).then(() => onNotify('Dotación eliminada.'))}
                    className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"
                    title="Eliminar dotación"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        ))}

      <ModalDialog open={dotModal} title={editDot ? 'Editar Dotación MRP' : 'Asignar Dotación de Cliente (MRP)'} size="md" onClose={() => setDotModal(false)}>
        <form onSubmit={handleSaveDotation} className="space-y-3">
          <Field label="Cliente / Sede *">
            <select required value={clientId} onChange={(e) => setClientId(e.target.value)} className={inputCls}>
              {companyClients.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Producto (SKU) *">
            <select required value={sku} onChange={(e) => setSku(e.target.value)} className={inputCls}>
              {companyProducts.map((p) => (
                <option key={p.id} value={p.sku}>
                  {p.sku} — {p.description} ({p.uom})
                </option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Cantidad por periodo *">
              <input required type="number" step="0.1" min="0.1" value={qty} onChange={(e) => setQty(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Frecuencia">
              <select value={freq} onChange={(e) => setFreq(e.target.value)} className={inputCls}>
                <option value="SEMANAL">Semanal (x4/mes)</option>
                <option value="QUINCENAL">Quincenal (x2/mes)</option>
                <option value="MENSUAL">Mensual (x1)</option>
                <option value="BIMESTRAL">Bimestral (c/2m)</option>
                <option value="TRIMESTRAL">Trimestral (c/3m)</option>
                <option value="CUATRIMESTRAL">Cuatrimestral (c/4m)</option>
                <option value="SEMESTRAL">Semestral (c/6m)</option>
                <option value="ANUAL">Anual (c/12m)</option>
                <option value="UNICO">Único / Eventual</option>
              </select>
            </Field>
            <Field label="Próxima entrega">
              <input type="date" value={nextDate} onChange={(e) => setNextDate(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setDotModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Dotación</button>
          </div>
        </form>
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        title={`Proyección MRP — ${formatYearMonthLabel(baseMonth)} (${horizonMonths}M)`}
        subtitle={`Alcance: ${scope === 'GROUP' ? 'Grupo Total' : company?.name || ''} · ${filteredProjection.length} SKUs`}
        company={company}
        fileBaseName={`MRP_${company?.shortName || 'Kalpe'}_${baseMonth}`}
        headers={exportHeaders}
        rows={exportRows}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />
    </div>
  );
};
