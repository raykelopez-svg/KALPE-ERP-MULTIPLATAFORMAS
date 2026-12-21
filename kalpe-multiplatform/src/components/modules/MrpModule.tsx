import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Calculator,
  CalendarDays,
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
import { exportRowsToCsv, formatBs, formatQty, formatUsd, normalizeSearch, todayIso } from '../../lib/formatters';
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
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

type ValidDotationFrequency =
  | 'MENSUAL'
  | 'BIMESTRAL'
  | 'TRIMESTRAL'
  | 'CUATRIMESTRAL'
  | 'SEMESTRAL'
  | 'ANUAL';

const VALID_FREQUENCIES: Array<{ code: ValidDotationFrequency; label: string; step: number; hint: string }> = [
  { code: 'MENSUAL', label: 'Mensual', step: 1, hint: 'Cada mes (x1)' },
  { code: 'BIMESTRAL', label: 'Bimestral', step: 2, hint: 'Cada 2 meses' },
  { code: 'TRIMESTRAL', label: 'Trimestral', step: 3, hint: 'Cada 3 meses' },
  { code: 'CUATRIMESTRAL', label: 'Cuatrimestral', step: 4, hint: 'Cada 4 meses' },
  { code: 'SEMESTRAL', label: 'Semestral', step: 6, hint: 'Cada 6 meses' },
  { code: 'ANUAL', label: 'Anual', step: 12, hint: 'Cada 12 meses' },
];

function currentYearMonth(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

function shiftYearMonth(ym: string, deltaMonths: number): string {
  const [y, m] = ym.split('-').map((n) => parseInt(n, 10));
  const dt = new Date(y || new Date().getFullYear(), (m || 1) - 1 + deltaMonths, 1);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}`;
}

function formatYearMonthLabel(ym: string): string {
  const [y, m] = ym.split('-').map((n) => parseInt(n, 10));
  const months = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
  return `${months[((m || 1) - 1 + 12) % 12] || 'Mes'} ${y || ''}`;
}

/** Exact 1:1 mirror of Android APK MrpQuoterCalculator.projectedYearMonths */
function projectedYearMonths(startYm: string, horizonMonths: number): string[] {
  const count = Math.max(1, Math.min(12, Math.round(horizonMonths || 1)));
  const out: string[] = [];
  for (let i = 0; i < count; i++) {
    out.push(shiftYearMonth(startYm, i));
  }
  return out;
}

function frequencyStepMonths(raw?: string): number {
  const f = (raw || 'MENSUAL').trim().toUpperCase();
  const found = VALID_FREQUENCIES.find((x) => x.code === f);
  return found ? found.step : 1;
}

/** Exact 1:1 mirror of Android APK ClientDotationItem.isDueInYearMonth */
function isDotationDueInYearMonth(dot: ClientDotationItem, yearMonth: string): boolean {
  const parts = yearMonth.trim().split('-');
  const targetY = parseInt(parts[0] || '', 10);
  const targetM = parseInt(parts[1] || '', 10);
  if (Number.isNaN(targetY) || Number.isNaN(targetM)) return true;
  const step = frequencyStepMonths(dot.frequency);
  const nextDate = (dot.nextDeliveryDate || '').trim();
  if (step <= 1 && !nextDate) return true;
  if (nextDate.length >= 7) {
    const dp = nextDate.slice(0, 7).split('-');
    const startY = parseInt(dp[0] || '', 10);
    const startM = parseInt(dp[1] || '', 10);
    if (!Number.isNaN(startY) && !Number.isNaN(startM) && startM >= 1 && startM <= 12) {
      const diff = (targetY - startY) * 12 + (targetM - startM);
      return diff >= 0 && diff % step === 0;
    }
  }
  return targetM % step === 0;
}

function effectiveMonthlyRate(dot: ClientDotationItem): number {
  const step = frequencyStepMonths(dot.frequency);
  return Number((dot.monthlyQuantity / step).toFixed(2));
}

export const MrpModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 50;

  const [tab, setTab] = useState<'projection' | 'dotations'>('projection');
  const [search, setSearch] = useState('');
  const [deficitOnly, setDeficitOnly] = useState(true);
  const [baseMonth, setBaseMonth] = useState(currentYearMonth());
  const [horizonMonths, setHorizonMonths] = useState<number>(1);
  const [scope, setScope] = useState<'COMPANY' | 'GROUP'>('COMPANY');
  const [selectionOverrides, setSelectionOverrides] = useState<Record<string, boolean>>({});
  const [customBuyQty, setCustomBuyQty] = useState<Record<string, number>>({});
  const [exportOpen, setExportOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [deleteDotTarget, setDeleteDotTarget] = useState<ClientDotationItem | null>(null);

  // Add/Edit Dotation Modal state
  const [dotModal, setDotModal] = useState(false);
  const [editDot, setEditDot] = useState<ClientDotationItem | null>(null);
  const [clientId, setClientId] = useState('');
  const [clientSearch, setClientSearch] = useState('');
  const [sku, setSku] = useState('');
  const [productSearch, setProductSearch] = useState('');
  const [qty, setQty] = useState('6');
  const [freq, setFreq] = useState<ValidDotationFrequency>('MENSUAL');
  const [nextDate, setNextDate] = useState(todayIso());

  const scopedProducts = useMemo(
    () => (scope === 'GROUP' ? snapshot.products : snapshot.products.filter((p) => p.companyId === cid)),
    [snapshot.products, cid, scope]
  );
  const scopedClients = useMemo(
    () => (scope === 'GROUP' ? snapshot.clients : snapshot.clients.filter((c) => c.companyId === cid)),
    [snapshot.clients, cid, scope]
  );
  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const scopedDotations = useMemo(
    () => (scope === 'GROUP' ? snapshot.clientDotations : snapshot.clientDotations.filter((d) => d.companyId === cid)),
    [snapshot.clientDotations, cid, scope]
  );
  const companyDotations = useMemo(() => snapshot.clientDotations.filter((d) => d.companyId === cid), [snapshot.clientDotations, cid]);

  const monthsList = useMemo(() => projectedYearMonths(baseMonth, horizonMonths), [baseMonth, horizonMonths]);

  // Best supplier price lookup per SKU (exact net base USD parity with APK)
  const bestSupplierBySku = useMemo(() => {
    const map = new Map<string, { supplierId: string; supplierName: string; netPriceUsd: number; includesIva: boolean }>();
    for (const sp of snapshot.supplierPrices) {
      const k = sp.productSku.trim().toUpperCase();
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

  // Exact 1:1 mirror of Android APK MrpQuoterCalculator.computeMrpRows
  const mrpRows = useMemo(() => {
    const firstYm = monthsList[0] || baseMonth;
    const monthsCount = monthsList.length;

    const demandBySku = new Map<
      string,
      { firstMonthDemand: number; totalDemand: number; breakdown: Array<{ clientName: string; qty: number }>; desc: string }
    >();
    const clientsWithStructured = new Set<string>(scopedDotations.map((d) => d.clientId));

    for (const dot of scopedDotations) {
      const k = dot.productSku.trim().toUpperCase();
      if (!k) continue;
      const baseMonthQty = isDotationDueInYearMonth(dot, firstYm) ? dot.monthlyQuantity : 0;
      const totalHorizonQty = monthsList.reduce(
        (sum, ym) => sum + (isDotationDueInYearMonth(dot, ym) ? dot.monthlyQuantity : 0),
        0
      );
      if (totalHorizonQty <= 0) continue;
      const prev = demandBySku.get(k) || {
        firstMonthDemand: 0,
        totalDemand: 0,
        breakdown: [],
        desc: dot.productDescription || k,
      };
      prev.firstMonthDemand += baseMonthQty;
      prev.totalDemand += totalHorizonQty;
      prev.breakdown.push({ clientName: dot.clientName, qty: totalHorizonQty });
      demandBySku.set(k, prev);
    }

    // Legacy fallback: client.dotationSummary ("SKU:qty, ...") for clients without structured dotations
    for (const cli of scopedClients) {
      if (clientsWithStructured.has(cli.id) || !cli.dotationSummary || !cli.dotationSummary.includes(':')) continue;
      for (const token of cli.dotationSummary.split(',')) {
        const parts = token.trim().split(':');
        if (parts.length !== 2) continue;
        const k = parts[0].trim().toUpperCase();
        const q = parseFloat(parts[1].trim());
        if (!k || Number.isNaN(q) || q <= 0) continue;
        const prev = demandBySku.get(k) || { firstMonthDemand: 0, totalDemand: 0, breakdown: [], desc: k };
        prev.firstMonthDemand += q;
        prev.totalDemand += q * monthsCount;
        prev.breakdown.push({ clientName: cli.name, qty: q * monthsCount });
        demandBySku.set(k, prev);
      }
    }

    const stockBySku = new Map<
      string,
      { productId: string; category: string; description: string; uom: string; stock: number; minStock: number; avgCost: number; ivaPercent: 0 | 16 }
    >();
    for (const p of scopedProducts) {
      const k = p.sku.trim().toUpperCase();
      const existing = stockBySku.get(k);
      if (existing) {
        if (scope === 'GROUP') {
          existing.stock += p.currentStock;
          existing.minStock += p.minStock;
        }
        if (existing.avgCost <= 0 && p.averageCostUsd > 0) existing.avgCost = p.averageCostUsd;
      } else {
        stockBySku.set(k, {
          productId: p.id,
          category: p.category || 'General',
          description: p.description,
          uom: p.uom || 'UND',
          stock: p.currentStock,
          minStock: p.minStock,
          avgCost: p.averageCostUsd,
          ivaPercent: p.ivaPercent,
        });
      }
    }

    const allSkus = Array.from(new Set<string>([...Array.from(stockBySku.keys()), ...Array.from(demandBySku.keys())])).sort((a, b) =>
      a.localeCompare(b, 'es', { numeric: true, sensitivity: 'base' })
    );

    return allSkus
      .map((code) => {
        const prod = stockBySku.get(code);
        const dem = demandBySku.get(code);
        const projectedDemand = Number((dem?.totalDemand || 0).toFixed(2));
        const stock = Number((prod?.stock || 0).toFixed(2));
        const minStock = Number((prod?.minStock || 0).toFixed(2));
        // Exact APK formula: targetStock = projectedDemand + minStock, suggestedBuyQty = ceil(max(0, targetStock - stock))
        const targetStock = Number((projectedDemand + minStock).toFixed(2));
        const rawDeficit = Math.max(0, targetStock - stock);
        const suggestedBuyQty = rawDeficit > 0 ? Math.ceil(rawDeficit) : 0;
        if (projectedDemand <= 0 && suggestedBuyQty <= 0) return null;

        const bestSup = bestSupplierBySku.get(code);
        const refUnitCost = bestSup?.netPriceUsd ?? prod?.avgCost ?? 0;
        const estCost = Number((suggestedBuyQty * refUnitCost).toFixed(2));
        return {
          sku: code,
          productId: prod?.productId || `virtual_${code}`,
          category: prod?.category || 'Por Catalogar',
          description: prod?.description || dem?.desc || `Artículo ${code}`,
          uom: prod?.uom || 'UND',
          stock,
          minStock,
          targetStock,
          periodDemand: projectedDemand,
          deficit: suggestedBuyQty,
          unitCost: refUnitCost,
          bestSupplierId: bestSup?.supplierId || '',
          bestSupplierName: bestSup?.supplierName || '',
          estCost,
          breakdown: dem?.breakdown || [],
          clientCount: dem?.breakdown.length || 0,
          ivaPercent: prod?.ivaPercent ?? 16,
        };
      })
      .filter((r): r is NonNullable<typeof r> => r !== null)
      .sort((a, b) => {
        const aHas = a.deficit > 0 ? 1 : 0;
        const bHas = b.deficit > 0 ? 1 : 0;
        if (aHas !== bHas) return bHas - aHas;
        if (b.estCost !== a.estCost) return b.estCost - a.estCost;
        return a.sku.localeCompare(b.sku, 'es', { numeric: true, sensitivity: 'base' });
      });
  }, [scopedDotations, scopedClients, scopedProducts, scope, monthsList, baseMonth, bestSupplierBySku]);

  const filteredProjection = useMemo(() => {
    const q = normalizeSearch(search);
    return mrpRows.filter((r) => {
      if (deficitOnly && r.deficit <= 0) return false;
      if (!q) return true;
      return normalizeSearch(
        `${r.sku} ${r.category} ${r.description} ${r.bestSupplierName} ${r.breakdown.map((b) => b.clientName).join(' ')}`
      ).includes(q);
    });
  }, [mrpRows, search, deficitOnly]);

  const filteredDotations = useMemo(() => {
    const q = normalizeSearch(search);
    return companyDotations.filter(
      (d) => !q || normalizeSearch(`${d.clientName} ${d.productSku} ${d.productDescription} ${d.frequency} ${d.nextDeliveryDate || ''}`).includes(q)
    );
  }, [companyDotations, search]);

  const skuWithDeficit = useMemo(() => mrpRows.filter((r) => r.deficit > 0), [mrpRows]);

  // Exact APK behavior: rows with deficit > 0 are checked by default unless user explicitly unchecked them
  const isRowChecked = (r: { sku: string; deficit: number }) =>
    selectionOverrides[r.sku] !== undefined ? selectionOverrides[r.sku] : r.deficit > 0;

  const activeSelectionRows = useMemo(
    () =>
      filteredProjection.filter((r) => {
        const checked = selectionOverrides[r.sku] !== undefined ? selectionOverrides[r.sku] : r.deficit > 0;
        const buyQty = customBuyQty[r.sku] ?? r.deficit;
        return checked && buyQty > 0;
      }),
    [filteredProjection, selectionOverrides, customBuyQty]
  );

  const totalSelectedUsd = useMemo(
    () => activeSelectionRows.reduce((s, r) => s + (customBuyQty[r.sku] ?? r.deficit) * r.unitCost, 0),
    [activeSelectionRows, customBuyQty]
  );

  const modalFilteredClients = useMemo(() => {
    const q = normalizeSearch(clientSearch);
    return companyClients.filter((c) => !q || normalizeSearch(`${c.name} ${c.address} ${c.assignedLeaderName || ''}`).includes(q));
  }, [companyClients, clientSearch]);

  const modalFilteredProducts = useMemo(() => {
    const q = normalizeSearch(productSearch);
    return companyProducts.filter((p) => !q || normalizeSearch(`${p.sku} ${p.description} ${p.category} ${p.uom}`).includes(q));
  }, [companyProducts, productSearch]);

  const openDotationForm = (dot?: ClientDotationItem) => {
    setEditDot(dot || null);
    setClientId(dot?.clientId || companyClients[0]?.id || '');
    setClientSearch('');
    setSku(dot?.productSku || companyProducts[0]?.sku || '');
    setProductSearch('');
    setQty(String(dot?.monthlyQuantity ?? 6));
    const rawFreq = (dot?.frequency || 'MENSUAL').toUpperCase() as ValidDotationFrequency;
    setFreq(VALID_FREQUENCIES.some((f) => f.code === rawFreq) ? rawFreq : 'MENSUAL');
    setNextDate(dot?.nextDeliveryDate || todayIso());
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
    const parsedQty = parseFloat(qty.replace(',', '.'));
    if (Number.isNaN(parsedQty) || parsedQty <= 0) {
      onNotify('Ingresa una cantidad mayor a cero.', 'error');
      return;
    }
    setBusy(true);
    try {
      const payload = {
        userId: user.uid,
        companyId: cid,
        clientId: cli.id,
        clientName: cli.name.slice(0, 120),
        productSku: prod.sku.slice(0, 40),
        productDescription: prod.description.slice(0, 160),
        monthlyQuantity: parsedQty,
        frequency: freq,
        nextDeliveryDate: nextDate.trim().slice(0, 30),
      };
      if (editDot) {
        await updateGenericWorkspaceRecord(db, wsId, 'client_dotations', editDot.id, payload);
        onNotify('Dotación actualizada correctamente.');
      } else {
        await createGenericWorkspaceRecord(db, wsId, 'client_dotations', 'dot', payload);
        await logAudit(db, wsId, user, cid, role, 'MRP', 'CREAR_DOTACION', prod.sku, `${cli.name}: ${parsedQty} ${prod.uom} (${freq})`);
        onNotify('Dotación registrada para proyección MRP.');
      }
      setDotModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando dotación MRP', 'error');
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
      const endYm = monthsList[monthsList.length - 1] || baseMonth;
      await saveQuoteDraft(db, wsId, user, role, {
        companyId: cid,
        title: `Reposición MRP ${scope === 'GROUP' ? 'GRUPO' : company?.shortName || ''} · ${baseMonth}${horizonMonths > 1 ? ` a ${endYm}` : ''} (${horizonMonths}M · ${items.length} SKUs)`,
        status: 'EN_PROCESO',
        batchMode: 'PROYECCION_MRP',
        observation: `Generado desde Proyección MRP (Mes base ${baseMonth}, horizonte ${horizonMonths} mes(es), alcance ${scope === 'GROUP' ? 'Grupo Total' : company?.shortName || 'Empresa'}).`,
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

  const rangeLabel =
    horizonMonths === 1
      ? formatYearMonthLabel(baseMonth)
      : `${formatYearMonthLabel(monthsList[0])} → ${formatYearMonthLabel(monthsList[monthsList.length - 1])}`;

  const exportHeaders = [
    'SKU',
    'Categoría',
    'Descripción',
    'Sedes',
    `Demanda (${horizonMonths}M)`,
    'Stock Actual',
    'Mínimo',
    'Stock Meta',
    'Sugerido Comprar',
    'Cant. Final',
    'Mejor Proveedor',
    'Precio Ref. USD',
    'Inversión Est. USD',
  ];
  const exportRows = filteredProjection.map((r) => {
    const buyQ = customBuyQty[r.sku] ?? r.deficit;
    return [
      r.sku,
      r.category,
      r.description,
      r.breakdown.map((b) => `${b.clientName} (${formatQty(b.qty)})`).join(' | ') || 'Stock mínimo',
      r.periodDemand,
      r.stock,
      r.minStock,
      r.targetStock,
      r.deficit,
      buyQ,
      r.bestSupplierName || 'Costo maestro',
      r.unitCost.toFixed(2),
      (buyQ * r.unitCost).toFixed(2),
    ];
  });

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Proyección MRP y Dotaciones"
        subtitle={`Demanda proyectada por ciclo real de entrega, horizonte de 1 a 12 meses y mejor proveedor — ${scope === 'GROUP' ? 'Todo el Grupo Corporativo' : company?.name || ''}`}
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
                exportRowsToCsv(`mrp_${company?.shortName || 'kalpe'}_${baseMonth}_${horizonMonths}M.csv`, exportHeaders, exportRows.map((r) => r.map(String)))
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
              <ShoppingCart className="h-3.5 w-3.5" /> Cotizar ({activeSelectionRows.length})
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

      {/* APK MRP Controls Bar: Mes Base + Meses a Proyectar (1–12) + Alcance */}
      <div className="space-y-2.5 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5 text-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1 font-bold text-kalpe-inkMuted">
              <CalendarDays className="h-3.5 w-3.5 text-kalpe-primary" /> Mes Base:
            </span>
            <div className="inline-flex items-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt">
              <button
                type="button"
                onClick={() => setBaseMonth((m) => shiftYearMonth(m, -1))}
                className="p-1.5 hover:text-kalpe-primary"
                aria-label="Mes anterior"
              >
                <ChevronLeft className="h-4 w-4" />
              </button>
              <input
                type="month"
                value={baseMonth}
                onChange={(e) => e.target.value && setBaseMonth(e.target.value)}
                className="bg-transparent px-1.5 py-1 font-mono text-xs font-bold outline-none"
                aria-label="Mes base de proyección"
              />
              <button
                type="button"
                onClick={() => setBaseMonth((m) => shiftYearMonth(m, 1))}
                className="p-1.5 hover:text-kalpe-primary"
                aria-label="Mes siguiente"
              >
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>
            <span className="rounded-lg bg-kalpe-primary/10 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">
              {rangeLabel} (solo entregas que tocan)
            </span>
          </div>

          <div className="flex items-center gap-1.5">
            <span className="font-bold text-kalpe-inkMuted">Alcance:</span>
            <button
              type="button"
              onClick={() => {
                setScope('COMPANY');
                setSelectionOverrides({});
                setCustomBuyQty({});
              }}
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
              onClick={() => {
                setScope('GROUP');
                setSelectionOverrides({});
                setCustomBuyQty({});
              }}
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

        {/* Meses a Proyectar Row */}
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-kalpe-border/60 pt-2.5">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="font-bold text-kalpe-inkMuted">Meses a proyectar:</span>
            {[1, 2, 3, 4, 6, 12].map((h) => (
              <button
                key={h}
                type="button"
                onClick={() => {
                  setHorizonMonths(h);
                  setSelectionOverrides({});
                  setCustomBuyQty({});
                }}
                className={`rounded-xl px-2.5 py-1.5 text-[11px] font-bold transition ${
                  horizonMonths === h
                    ? 'bg-kalpe-primary text-kalpe-primaryInk'
                    : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'
                }`}
              >
                {h} {h === 1 ? 'Mes' : 'Meses'}
              </button>
            ))}
            <label className="ml-1 inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-1 text-[11px] font-semibold">
              <span className="text-kalpe-inkMuted">Personalizado:</span>
              <input
                type="number"
                min={1}
                max={12}
                value={horizonMonths}
                onChange={(e) => {
                  const v = Math.max(1, Math.min(12, parseInt(e.target.value, 10) || 1));
                  setHorizonMonths(v);
                  setSelectionOverrides({});
                  setCustomBuyQty({});
                }}
                className="w-11 rounded bg-kalpe-surface px-1.5 py-0.5 text-center font-mono font-bold outline-none"
              />
              <span className="text-kalpe-inkMuted">m</span>
            </label>
          </div>

          <div className="flex flex-wrap items-center gap-1 text-[10px] text-kalpe-inkMuted">
            <span>Meses incluidos:</span>
            {monthsList.map((ym) => (
              <span key={ym} className="rounded bg-kalpe-surfaceAlt px-1.5 py-0.5 font-mono font-semibold text-kalpe-ink">
                {ym}
              </span>
            ))}
          </div>
        </div>
      </div>

      {/* Summary Action Strip (APK parity: USD + Bs BCV) */}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="SKUs en Déficit" value={String(skuWithDeficit.length)} helper={`De ${mrpRows.length} SKUs con movimiento`} tone={skuWithDeficit.length > 0 ? 'crimson' : 'emerald'} />
        <StatTile
          label={`Estimado a Cotizar (${activeSelectionRows.length})`}
          value={formatUsd(totalSelectedUsd)}
          helper={formatBs(totalSelectedUsd, bcvRate)}
          tone="amber"
        />
        <StatTile label="Dotaciones Config." value={String(scopedDotations.length)} helper={`Horizonte ${horizonMonths} mes(es)`} tone="primary" />
        <StatTile label="Sedes Activas" value={String(scopedClients.filter((c) => c.active !== false).length)} />
      </div>

      <div data-tour-id="mrp_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'projection', label: `Proyección MRP (${skuWithDeficit.length} déficit · ${horizonMonths}M)`, count: mrpRows.length },
            { id: 'dotations', label: 'Dotaciones por Cliente', count: companyDotations.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar SKU, producto, proveedor o cliente...">
        {tab === 'projection' && (
          <div className="flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-semibold">
              <input type="checkbox" checked={deficitOnly} onChange={(e) => setDeficitOnly(e.target.checked)} /> Solo déficit
            </label>
            <button
              type="button"
              onClick={() => {
                const next: Record<string, boolean> = {};
                filteredProjection.forEach((r) => {
                  next[r.sku] = r.deficit > 0;
                });
                setSelectionOverrides(next);
              }}
              className="rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-[11px] font-bold text-kalpe-primary"
            >
              Marcar déficits
            </button>
            <button
              type="button"
              onClick={() => {
                const next: Record<string, boolean> = {};
                filteredProjection.forEach((r) => {
                  next[r.sku] = false;
                });
                setSelectionOverrides(next);
              }}
              className="rounded-xl border border-kalpe-border px-3 py-2 text-[11px] font-semibold text-kalpe-inkMuted"
            >
              Desmarcar todo
            </button>
          </div>
        )}
      </SearchFilterBar>

      {tab === 'projection' &&
        (filteredProjection.length === 0 ? (
          <EmptyState
            title="Sin déficit proyectado"
            subtitle={`Tu inventario actual cubre la demanda proyectada para ${horizonMonths} mes(es) desde ${baseMonth}, o registra dotaciones en la pestaña Dotaciones por Cliente.`}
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
                  <th className="px-3 py-3 text-right">Comprar</th>
                  <th className="px-3 py-3">Mejor Proveedor</th>
                  <th className="px-3 py-3 text-right">Inversión Est.</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredProjection.map((r) => {
                  const checked = isRowChecked(r);
                  const buyVal = customBuyQty[r.sku] ?? r.deficit;
                  return (
                    <tr key={r.sku} className={`hover:bg-kalpe-surfaceAlt/40 ${checked ? 'bg-kalpe-primary-soft/20' : ''}`}>
                      <td className="px-3 py-3 text-center">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={(e) => setSelectionOverrides((prev) => ({ ...prev, [r.sku]: e.target.checked }))}
                          aria-label={`Seleccionar ${r.sku}`}
                        />
                      </td>
                      <td className="px-3 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-mono font-bold text-kalpe-primary">{r.sku}</span>
                          <span className="rounded bg-kalpe-surfaceAlt px-1.5 py-0.5 text-[10px] font-semibold text-kalpe-inkMuted">{r.category}</span>
                        </div>
                        <div className="font-semibold">{r.description}</div>
                        {r.breakdown.length > 0 && (
                          <div
                            className="mt-0.5 max-w-[300px] truncate text-[10px] text-kalpe-inkMuted"
                            title={r.breakdown.map((b) => `${b.clientName} (${formatQty(b.qty)})`).join(' • ')}
                          >
                            Sedes: {r.breakdown.slice(0, 3).map((b) => `${b.clientName} (${formatQty(b.qty)})`).join(' • ')}
                            {r.breakdown.length > 3 ? ` +${r.breakdown.length - 3}` : ''}
                          </div>
                        )}
                      </td>
                      <td className="px-3 py-3 text-right font-mono font-bold">
                        {formatQty(r.periodDemand)} {r.uom}
                      </td>
                      <td className="px-3 py-3 text-right font-mono">
                        <div className={r.stock <= r.minStock ? 'font-bold text-kalpe-crimson' : ''}>{formatQty(r.stock)}</div>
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
                          step="1"
                          value={buyVal}
                          onChange={(e) => {
                            const val = Math.max(0, parseFloat(e.target.value) || 0);
                            setCustomBuyQty((prev) => ({ ...prev, [r.sku]: val }));
                            setSelectionOverrides((prev) => ({ ...prev, [r.sku]: val > 0 }));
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
                          <span className="text-[11px] text-kalpe-amber">Maestro: {formatUsd(r.unitCost)}</span>
                        )}
                      </td>
                      <td className="px-3 py-3 text-right font-mono font-bold">
                        <div>{formatUsd(buyVal * r.unitCost)}</div>
                        <div className="text-[10px] font-normal text-kalpe-inkMuted">{formatBs(buyVal * r.unitCost, bcvRate)}</div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        ))}

      {tab === 'dotations' &&
        (filteredDotations.length === 0 ? (
          <EmptyState title="Sin dotaciones registradas" subtitle="Configura cuánto consume cada cliente por ciclo o importa un Excel de dotaciones." />
        ) : (
          <div className="space-y-2">
            {filteredDotations.map((d) => (
              <div key={d.id} className="flex items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Calculator className="h-3.5 w-3.5 text-kalpe-primary" />
                    <span className="font-bold">{d.clientName}</span>
                    <StatusBadge label={`${formatQty(d.monthlyQuantity)} / ${d.frequency || 'MENSUAL'}`} tone="primary" />
                    {d.nextDeliveryDate ? (
                      <StatusBadge label={`Entrega: ${d.nextDeliveryDate}`} tone="emerald" />
                    ) : (
                      (d.frequency || 'MENSUAL') !== 'MENSUAL' && (
                        <StatusBadge label={`Equiv. ${formatQty(effectiveMonthlyRate(d))}/mes`} tone="neutral" />
                      )
                    )}
                  </div>
                  <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                    <span className="font-mono font-bold text-kalpe-ink">{d.productSku}</span> · {d.productDescription || d.productSku}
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
                    onClick={() => setDeleteDotTarget(d)}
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

      <ModalDialog open={dotModal} title={editDot ? 'Editar Dotación MRP' : 'Nueva Dotación MRP'} size="md" onClose={() => setDotModal(false)}>
        <form onSubmit={handleSaveDotation} className="space-y-3 text-xs">
          <Field label="Cliente / Sede *">
            <div className="space-y-1.5">
              <input
                value={clientSearch}
                onChange={(e) => setClientSearch(e.target.value)}
                placeholder="Filtrar cliente o estructura..."
                className={inputCls}
              />
              <select required value={clientId} onChange={(e) => setClientId(e.target.value)} className={inputCls}>
                {modalFilteredClients.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
          </Field>
          <Field label="Producto (SKU) *">
            <div className="space-y-1.5">
              <input
                value={productSearch}
                onChange={(e) => setProductSearch(e.target.value)}
                placeholder="Filtrar producto o SKU..."
                className={inputCls}
              />
              <select required value={sku} onChange={(e) => setSku(e.target.value)} className={inputCls}>
                {modalFilteredProducts.map((p) => (
                  <option key={p.id} value={p.sku}>
                    {p.sku} — {p.description} ({p.uom})
                  </option>
                ))}
              </select>
            </div>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cantidad por entrega *">
              <input required type="number" step="0.1" min="0.1" value={qty} onChange={(e) => setQty(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Fecha Base / Próxima Entrega">
              <input type="date" value={nextDate} onChange={(e) => setNextDate(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Ciclo / Frecuencia de Entrega">
            <div className="flex flex-wrap gap-1.5">
              {VALID_FREQUENCIES.map((f) => (
                <button
                  key={f.code}
                  type="button"
                  onClick={() => setFreq(f.code)}
                  className={`rounded-xl border px-3 py-1.5 text-[11px] font-bold transition ${
                    freq === f.code
                      ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                  }`}
                >
                  {f.label}
                </button>
              ))}
            </div>
            <p className="mt-1 text-[10px] text-kalpe-inkMuted">
              El MRP proyectará esta dotación solo en los meses donde corresponda su ciclo ({VALID_FREQUENCIES.find((x) => x.code === freq)?.label}).
            </p>
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setDotModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
              Cancelar
            </button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Guardando...' : 'Guardar Dotación'}
            </button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteDotTarget)}
        title="Eliminar dotación"
        message={`¿Eliminar la dotación de ${deleteDotTarget?.productDescription || deleteDotTarget?.productSku || ''} para ${deleteDotTarget?.clientName || ''}?`}
        danger
        busy={busy}
        onCancel={() => setDeleteDotTarget(null)}
        onConfirm={() => {
          if (!deleteDotTarget) return;
          setBusy(true);
          void deleteGenericWorkspaceRecord(db, wsId, 'client_dotations', deleteDotTarget.id)
            .then(() => {
              onNotify('Dotación eliminada.');
              setDeleteDotTarget(null);
            })
            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error eliminando dotación', 'error'))
            .finally(() => setBusy(false));
        }}
      />

      <UniversalExportModal
        open={exportOpen}
        title={`Proyección MRP — ${rangeLabel} (${horizonMonths}M)`}
        subtitle={`Alcance: ${scope === 'GROUP' ? 'Grupo Total' : company?.name || ''} · ${filteredProjection.length} SKUs`}
        company={company}
        fileBaseName={`MRP_${company?.shortName || 'Kalpe'}_${baseMonth}_${horizonMonths}M`}
        headers={exportHeaders}
        rows={exportRows}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />
    </div>
  );
};
