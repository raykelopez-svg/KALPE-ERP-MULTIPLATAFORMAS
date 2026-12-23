import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Barcode,
  Lock,
  LockOpen,
  Minus,
  Pencil,
  Plus,
  Printer,
  Receipt,
  Split,
  Trash2,
  UtensilsCrossed,
  XCircle,
} from 'lucide-react';
import { formatBs, formatUsd } from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import type { ClientSite, ErpRole, ErpSnapshot, Product } from '../../lib/types';
import type { BomFormula } from '../../types/industrial';
import {
  POS_BUSINESS_SUBTYPES,
  POS_NON_FISCAL_LEGEND,
  POS_PAYMENT_METHODS,
  POS_TABLE_ZONES,
  type PosKdsItemStatus,
  type PosKdsStation,
  type PosOrder,
  type PosOrderChannel,
  type PosOrderItem,
  type PosPaymentLine,
  type PosPaymentMethod,
  type PosShift,
  type PosTable,
  type PosTableZone,
} from '../../types/pos';
import {
  computeLineNetUsd,
  computeMixedPayments,
  computeOrderTotals,
  computeShiftCloseSummary,
  isBolivarPaymentMethod,
  round2,
  round4,
  splitOrderEqual,
} from '../../utils/posCalculator';
import {
  advanceKdsItemStatus,
  checkoutPosOrderAtomic,
  closePosShiftZ,
  deletePosTable,
  markTablePorCobrar,
  openPosShift,
  printPosCustomerTicket,
  printPosKitchenCommand,
  printPosShiftCloseZ,
  savePosTable,
  sendOrUpdateTableOrder,
  voidPaidPosOrderAtomic,
} from '../../services/posService';
import {
  EmptyState,
  Field,
  ModalDialog,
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

type PosTab = 'caja' | 'mesas_kds' | 'tickets' | 'turno';

const QUICK_MODIFIERS = [
  'Sin hielo',
  'Poco dulce',
  'Extra queso',
  'Para llevar',
  'Sin cebolla',
  'Término medio',
  'Bien cocido',
];

function nextKdsStatus(curr: string): PosKdsItemStatus {
  if (curr === 'PENDIENTE') return 'PREPARANDO';
  if (curr === 'PREPARANDO') return 'LISTO';
  return 'ENTREGADO';
}

function secondsFromTimestamp(ts: unknown): number {
  if (!ts || typeof ts !== 'object') return 0;
  const o = ts as { seconds?: number; toMillis?: () => number };
  if (typeof o.seconds === 'number') return o.seconds;
  if (typeof o.toMillis === 'function') return Math.floor(o.toMillis() / 1000);
  return 0;
}

export const PosHorecaModule: React.FC<Props> = ({
  db,
  user,
  role,
  snapshot,
  onNotify,
}) => {
  const wsId = snapshot.workspace?.id || '';
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const tablesEnabled = Boolean(company?.posEnableTablesAndKds);
  const autoDeductBom = Boolean(company?.posAutoDeductBom);
  const showReturnables = Boolean(company?.enabledModules?.includes('ENVASES_COMODATO'));
  const subtypeMeta = POS_BUSINESS_SUBTYPES.find((s) => s.code === company?.posBusinessSubtype) || POS_BUSINESS_SUBTYPES[3];

  const canCharge = role !== 'MESERO';
  const canVoid = role === 'GERENCIA' || role === 'ADMINISTRACION';
  const canManageTables = role === 'GERENCIA' || role === 'ADMINISTRACION' || role === 'CAJERO';

  const [tab, setTab] = useState<PosTab>('caja');
  const [busy, setBusy] = useState(false);

  const companyProducts = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );
  const productsById = useMemo(() => {
    const m: Record<string, Product> = {};
    companyProducts.forEach((p) => {
      m[p.id] = p;
    });
    return m;
  }, [companyProducts]);
  const bomsByProductId = useMemo(() => {
    const m: Record<string, BomFormula> = {};
    snapshot.bomFormulas
      .filter((b) => b.companyId === cid && b.active)
      .forEach((b) => {
        m[b.outputProductId] = b;
      });
    return m;
  }, [snapshot.bomFormulas, cid]);

  const companyShifts = useMemo(
    () => (snapshot.posShifts || []).filter((s) => s.companyId === cid),
    [snapshot.posShifts, cid]
  );
  const activeShift = useMemo(
    () => companyShifts.find((s) => s.status === 'ABIERTA') || null,
    [companyShifts]
  );
  const companyOrders = useMemo(
    () => (snapshot.posOrders || []).filter((o) => o.companyId === cid),
    [snapshot.posOrders, cid]
  );
  const companyTables = useMemo(
    () => (snapshot.posTables || []).filter((t) => t.companyId === cid),
    [snapshot.posTables, cid]
  );
  const companyBatches = useMemo(
    () => snapshot.inventoryBatches.filter((b) => b.companyId === cid),
    [snapshot.inventoryBatches, cid]
  );
  const companyClients = useMemo(
    () => snapshot.clients.filter((c) => c.companyId === cid),
    [snapshot.clients, cid]
  );

  // PVP resolver from PriceLists (fallback 30% over averageCostUsd, cost never rendered to CAJERO/MESERO)
  const resolvedPrices = useMemo(() => {
    const activeLists = (snapshot.priceLists || []).filter((pl) => pl.companyId === cid && pl.active);
    const preferred =
      activeLists.find((pl) => pl.channel === 'DETAL') ||
      activeLists[0];
    const listMap = new Map<string, number>();
    preferred?.items.forEach((it) => {
      if (it.basePriceUsd > 0) listMap.set(it.productId, it.basePriceUsd);
    });
    const out: Record<string, number> = {};
    companyProducts.forEach((p) => {
      const listed = listMap.get(p.id);
      const fallback = p.averageCostUsd > 0 ? round2(p.averageCostUsd * 1.3) : 1;
      out[p.id] = listed ?? fallback;
    });
    return out;
  }, [companyProducts, snapshot.priceLists, cid]);

  // Cart & active order state
  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('Todas');
  const [cart, setCart] = useState<PosOrderItem[]>([]);
  const [editingOrder, setEditingOrder] = useState<PosOrder | null>(null);
  const [selectedTable, setSelectedTable] = useState<PosTable | null>(null);
  const [channel, setChannel] = useState<PosOrderChannel>('MOSTRADOR');
  const [tipPercent, setTipPercent] = useState(0);
  const [ticketDiscPercent, setTicketDiscPercent] = useState(0);

  // Modals
  const [editingItemIdx, setEditingItemIdx] = useState<number | null>(null);
  const [itemEditDraft, setItemEditDraft] = useState<PosOrderItem | null>(null);
  const [customMod, setCustomMod] = useState('');
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [splitOpen, setSplitOpen] = useState(false);
  const [splitParts, setSplitParts] = useState(2);
  const [openShiftModal, setOpenShiftModal] = useState(false);
  const [closeZTarget, setCloseZTarget] = useState<PosShift | null>(null);
  const [voidTarget, setVoidTarget] = useState<PosOrder | null>(null);
  const [voidReason, setVoidReason] = useState('');

  // Checkout state
  const [custName, setCustName] = useState('Cliente Contado');
  const [custRif, setCustRif] = useState('');
  const [payMethod, setPayMethod] = useState<PosPaymentMethod>('EFECTIVO_USD');
  const [payAmount, setPayAmount] = useState('');
  const [payRef, setPayRef] = useState('');
  const [paymentsList, setPaymentsList] = useState<PosPaymentLine[]>([]);
  const [changeCurrency, setChangeCurrency] = useState<'USD' | 'BS' | 'MIXTO'>('USD');
  const [creditClientId, setCreditClientId] = useState('');

  // Shift open / close state
  const [regName, setRegName] = useState('Caja 1');
  const [openCashUsd, setOpenCashUsd] = useState('0');
  const [openCashBs, setOpenCashBs] = useState('0');
  const [declaredMap, setDeclaredMap] = useState<Record<string, string>>({});
  const [closeNotes, setCloseNotes] = useState('');

  // Tables & KDS state
  const [tablesSubMode, setTablesSubMode] = useState<'tables' | 'kds'>('tables');
  const [zoneFilter, setZoneFilter] = useState<string>('ALL');
  const [stationFilter, setStationFilter] = useState<string>('ALL');
  const [tableModalOpen, setTableModalOpen] = useState(false);
  const [editingTable, setEditingTable] = useState<PosTable | null>(null);
  const [tblCode, setTblCode] = useState('');
  const [tblName, setTblName] = useState('');
  const [tblZone, setTblZone] = useState<PosTableZone>('SALON');
  const [tblCap, setTblCap] = useState('4');

  const addProductToCart = useCallback(
    (prod: Product) => {
      const unitPriceUsd = resolvedPrices[prod.id] ?? 1;
      const defaultStation: PosKdsStation = tablesEnabled ? 'COCINA' : 'CAJA';
      setCart((prev) => {
        const idx = prev.findIndex(
          (it) => it.productId === prod.id && it.modifiers.length === 0 && it.discountPercent === 0
        );
        if (idx >= 0) {
          return prev.map((it, i) => {
            if (i !== idx) return it;
            const nextQty = round2(it.quantity + 1);
            const updated = { ...it, quantity: nextQty };
            return { ...updated, lineTotalUsd: computeLineNetUsd(updated) };
          });
        }
        const nextItem: PosOrderItem = {
          productId: prod.id,
          sku: prod.sku,
          description: prod.description,
          quantity: 1,
          unitPriceUsd,
          ivaPercent: prod.ivaPercent ?? 16,
          discountPercent: 0,
          modifiers: [],
          station: defaultStation,
          kdsStatus: 'PENDIENTE',
          bomId: bomsByProductId[prod.id]?.id || '',
          lineTotalUsd: unitPriceUsd,
        };
        return [...prev, nextItem];
      });
    },
    [resolvedPrices, tablesEnabled, bomsByProductId]
  );

  // Global USB / Bluetooth barcode keyboard-wedge listener on Caja tab
  const wedgeBufferRef = useRef('');
  const wedgeLastTimeRef = useRef(0);
  useEffect(() => {
    if (tab !== 'caja') return;
    const onKeyDown = (e: KeyboardEvent) => {
      const tag = (e.target as HTMLElement | null)?.tagName?.toLowerCase();
      if (tag === 'input' || tag === 'textarea' || tag === 'select') return;
      const now = Date.now();
      if (now - wedgeLastTimeRef.current > 120) {
        wedgeBufferRef.current = '';
      }
      wedgeLastTimeRef.current = now;
      if (e.key === 'Enter') {
        const code = wedgeBufferRef.current.trim();
        wedgeBufferRef.current = '';
        if (code.length >= 2) {
          const match = companyProducts.find((p) => p.sku.toLowerCase() === code.toLowerCase());
          if (match) {
            addProductToCart(match);
            onNotify(`Escaneado: ${match.description}`);
          } else {
            setSearch(code);
          }
        }
      } else if (e.key.length === 1) {
        wedgeBufferRef.current += e.key;
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [tab, companyProducts, addProductToCart, onNotify]);

  const categories = useMemo(
    () => ['Todas', ...Array.from(new Set(companyProducts.map((p) => p.category || 'General'))).sort()],
    [companyProducts]
  );

  const filteredProducts = useMemo(() => {
    const q = search.trim().toLowerCase();
    return companyProducts.filter((p) => {
      const catOk = categoryFilter === 'Todas' || (p.category || 'General') === categoryFilter;
      const qOk =
        !q ||
        p.description.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q);
      return catOk && qOk;
    });
  }, [companyProducts, search, categoryFilter]);

  const totals = useMemo(
    () => computeOrderTotals(cart, ticketDiscPercent, tipPercent, bcvRate),
    [cart, ticketDiscPercent, tipPercent, bcvRate]
  );

  const settlement = useMemo(
    () => computeMixedPayments(totals.totalUsd, bcvRate, paymentsList, changeCurrency),
    [totals.totalUsd, bcvRate, paymentsList, changeCurrency]
  );

  const creditClient: ClientSite | null = useMemo(
    () => companyClients.find((c) => c.id === creditClientId) || null,
    [companyClients, creditClientId]
  );

  const activeKdsOrders = useMemo(
    () =>
      companyOrders
        .filter((o) => o.status === 'ABIERTA' || o.status === 'EN_COCINA')
        .sort((a, b) => secondsFromTimestamp(a.createdAt) - secondsFromTimestamp(b.createdAt)),
    [companyOrders]
  );

  if (!company) {
    return (
      <EmptyState
        title="Sin empresa activa"
        subtitle="Crea o selecciona una empresa con perfil Comercio / HoReCa desde Catálogos."
      />
    );
  }

  const openCheckout = () => {
    if (!activeShift) {
      setOpenShiftModal(true);
      return;
    }
    setCustName(editingOrder?.customerName || selectedTable?.name || 'Cliente Contado');
    setCustRif(editingOrder?.customerRif || '');
    setPaymentsList([]);
    setPayMethod('EFECTIVO_USD');
    setPayAmount(totals.totalUsd.toFixed(2));
    setPayRef('');
    setChangeCurrency('USD');
    setCreditClientId('');
    setCheckoutOpen(true);
  };

  const handleAddPayment = () => {
    const val = parseFloat(payAmount.replace(',', '.')) || 0;
    if (val <= 0) return;
    const isBs = isBolivarPaymentMethod(payMethod);
    const line: PosPaymentLine = isBs
      ? { method: payMethod, amountUsd: round4(val / Math.max(0.01, bcvRate)), amountBs: round2(val), reference: payRef.trim() }
      : { method: payMethod, amountUsd: round2(val), amountBs: 0, reference: payRef.trim() };
    const nextList = [...paymentsList, line];
    setPaymentsList(nextList);
    setPayRef('');
    const nextRem = computeMixedPayments(totals.totalUsd, bcvRate, nextList, changeCurrency).remainingUsd;
    setPayAmount(nextRem > 0.009 ? (isBs ? round2(nextRem * bcvRate).toFixed(2) : nextRem.toFixed(2)) : '0.00');
  };

  const handleConfirmCheckout = async () => {
    if (!activeShift || !wsId) return;
    let finalPayments = settlement.normalizedPayments;
    if (!finalPayments.length) {
      const val = parseFloat(payAmount.replace(',', '.')) || 0;
      if (val > 0) {
        const isBs = isBolivarPaymentMethod(payMethod);
        finalPayments = [
          isBs
            ? { method: payMethod, amountUsd: round4(val / Math.max(0.01, bcvRate)), amountBs: round2(val), reference: payRef.trim() }
            : { method: payMethod, amountUsd: round2(val), amountBs: 0, reference: payRef.trim() },
        ];
      }
    }
    setBusy(true);
    try {
      const paid = await checkoutPosOrderAtomic(db, wsId, user, {
        company,
        shift: activeShift,
        existingOrder: editingOrder,
        table: selectedTable,
        orderChannel: selectedTable ? 'MESA' : channel,
        customerName: custName,
        customerRif: custRif,
        creditClient,
        items: cart,
        ticketDiscountPercent: ticketDiscPercent,
        tipPercent,
        bcvRate,
        payments: finalPayments,
        preferredChangeCurrency: changeCurrency,
        productsById,
        bomsByProductId,
        allBatches: companyBatches,
        returnableActive: showReturnables,
        existingOrdersCount: companyOrders.length,
      });
      setCheckoutOpen(false);
      setCart([]);
      setEditingOrder(null);
      setSelectedTable(null);
      setTipPercent(0);
      setTicketDiscPercent(0);
      onNotify(`Ticket ${paid.ticketCode} cobrado.`);
      printPosCustomerTicket(company, paid, false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Cobro POS'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleSendKdsOrder = async () => {
    if (!activeShift) {
      onNotify('Abre un Turno de Caja primero.', 'error');
      return;
    }
    if (!cart.length) return;
    setBusy(true);
    try {
      const saved = await sendOrUpdateTableOrder(db, wsId, user, {
        existingOrder: editingOrder,
        companyId: cid,
        shiftId: activeShift.id,
        table: selectedTable,
        orderChannel: selectedTable ? 'MESA' : channel,
        customerName: editingOrder?.customerName || selectedTable?.name || 'Cliente Mesa',
        customerRif: editingOrder?.customerRif || '',
        items: cart,
        ticketDiscountPercent: ticketDiscPercent,
        tipPercent,
        bcvRate,
        existingOrdersCount: companyOrders.length,
        sendToKitchen: true,
      });
      setEditingOrder(saved);
      onNotify(`Comanda ${saved.ticketCode} enviada a estación.`);
      printPosKitchenCommand(company, saved);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Comanda POS'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleOpenShift = async () => {
    setBusy(true);
    try {
      const s = await openPosShift(db, wsId, user, {
        companyId: cid,
        registerName: regName,
        bcvRate,
        openingCashUsd: parseFloat(openCashUsd) || 0,
        openingCashBs: parseFloat(openCashBs) || 0,
        existingShiftsCount: companyShifts.length,
      });
      setOpenShiftModal(false);
      onNotify(`Caja ${s.shiftCode} abierta.`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Apertura de caja'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmCloseZ = async () => {
    if (!closeZTarget) return;
    const shiftOrders = companyOrders.filter((o) => o.shiftId === closeZTarget.id);
    const parsed: Record<string, number> = {};
    POS_PAYMENT_METHODS.forEach((m) => {
      parsed[m.code] = Math.max(0, parseFloat(declaredMap[m.code] || '0') || 0);
    });
    setBusy(true);
    try {
      const summary = await closePosShiftZ(
        db,
        wsId,
        user,
        closeZTarget,
        shiftOrders,
        parsed,
        bcvRate,
        closeNotes
      );
      printPosShiftCloseZ(company, closeZTarget, summary);
      setCloseZTarget(null);
      setCloseNotes('');
      setDeclaredMap({});
      onNotify(`Cierre Z ${closeZTarget.shiftCode} registrado.`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Cierre Z'), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title={`POS Mostrador HoReCa — ${subtypeMeta.label}`}
        subtitle={`Tasa BCV ${bcvRate.toFixed(2)} Bs./$ • Papel ${company.posThermalPaperWidthMm || 80}mm${autoDeductBom ? ' • Auto-BOM' : ''} • ${POS_NON_FISCAL_LEGEND}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {activeShift ? (
              <StatusBadge label={`Turno ${activeShift.shiftCode}`} tone="emerald" />
            ) : canCharge ? (
              <button
                type="button"
                onClick={() => setOpenShiftModal(true)}
                className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <LockOpen className="h-3.5 w-3.5" />
                Abrir Turno Caja
              </button>
            ) : (
              <StatusBadge label="Caja Cerrada" tone="amber" />
            )}
          </div>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as PosTab)}
        tabs={[
          { id: 'caja', label: 'Caja Rápida', count: cart.length },
          ...(tablesEnabled ? [{ id: 'mesas_kds', label: 'Mesas y KDS', count: activeKdsOrders.length }] : []),
          { id: 'tickets', label: 'Tickets / Historial', count: companyOrders.length },
          { id: 'turno', label: 'Reporte X / Cierre Z', count: companyShifts.length },
        ]}
      />

      {tab === 'caja' && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
          {/* Catalog grid */}
          <div className="space-y-3 lg:col-span-7">
            <div className="flex flex-wrap items-center gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-2.5">
              <div className="relative min-w-[200px] flex-1">
                <Barcode className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-kalpe-inkMuted" />
                <input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Buscar producto o escanear código de barras USB..."
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt py-2 pl-9 pr-3 text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                />
              </div>
              <div className="flex flex-wrap gap-1.5">
                {categories.map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setCategoryFilter(cat)}
                    className={`rounded-xl px-2.5 py-1.5 text-[11px] font-bold ${
                      categoryFilter === cat
                        ? 'bg-kalpe-primary text-kalpe-primaryInk'
                        : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            {!filteredProducts.length ? (
              <EmptyState title="Sin productos" subtitle="Ajusta tu búsqueda o agrega artículos al catálogo." />
            ) : (
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 xl:grid-cols-4">
                {filteredProducts.map((prod) => {
                  const price = resolvedPrices[prod.id] ?? 1;
                  const hasBom = autoDeductBom && Boolean(bomsByProductId[prod.id]);
                  return (
                    <button
                      key={prod.id}
                      type="button"
                      onClick={() => addProductToCart(prod)}
                      className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-3 text-left transition hover:border-kalpe-primary hover:shadow-md"
                    >
                      <div className="space-y-1">
                        <div className="flex items-center justify-between gap-1 text-[10px]">
                          <span className="font-mono text-kalpe-inkMuted">{prod.sku}</span>
                          <span
                            className={`font-bold ${
                              hasBom ? 'text-kalpe-primary' : prod.currentStock <= 0 ? 'text-kalpe-crimson' : 'text-kalpe-emerald'
                            }`}
                          >
                            {hasBom ? 'Receta BOM' : `${prod.currentStock}`}
                          </span>
                        </div>
                        <div className="line-clamp-2 text-xs font-bold text-kalpe-ink">{prod.description}</div>
                      </div>
                      <div className="mt-2 pt-2 border-t border-kalpe-border/60">
                        <div className="font-mono text-sm font-extrabold text-kalpe-primary">{formatUsd(price)}</div>
                        <div className="font-mono text-[10px] text-kalpe-inkMuted">{formatBs(price, bcvRate)}</div>
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {/* Active cart */}
          <div className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 lg:col-span-5">
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-sm font-bold text-kalpe-ink">
                    {selectedTable
                      ? `Cuenta Mesa: ${selectedTable.name}`
                      : editingOrder
                      ? `Orden: ${editingOrder.ticketCode}`
                      : `Ticket Actual (${cart.length} ítems)`}
                  </div>
                  <div className="text-[10px] font-bold text-kalpe-amber">{POS_NON_FISCAL_LEGEND}</div>
                </div>
                {(cart.length > 0 || selectedTable || editingOrder) && (
                  <button
                    type="button"
                    onClick={() => {
                      setCart([]);
                      setEditingOrder(null);
                      setSelectedTable(null);
                      setTipPercent(0);
                      setTicketDiscPercent(0);
                    }}
                    className="rounded-xl border border-kalpe-border px-2.5 py-1 text-[11px] font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
                  >
                    Limpiar
                  </button>
                )}
              </div>

              <div className="flex flex-wrap gap-1.5">
                {(['MOSTRADOR', 'MESA', 'PARA_LLEVAR', 'DELIVERY'] as PosOrderChannel[]).map((ch) => (
                  <button
                    key={ch}
                    type="button"
                    onClick={() => setChannel(ch)}
                    className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                      channel === ch
                        ? 'bg-kalpe-primary text-kalpe-primaryInk'
                        : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                    }`}
                  >
                    {ch.replace('_', ' ')}
                  </button>
                ))}
              </div>

              <div className="max-h-[320px] space-y-2 overflow-y-auto pr-1">
                {!cart.length ? (
                  <div className="rounded-xl border border-dashed border-kalpe-border p-6 text-center text-xs text-kalpe-inkMuted">
                    Haz clic en los productos o usa tu lector de código de barras.
                  </div>
                ) : (
                  cart.map((item, idx) => (
                    <div
                      key={`${item.productId}-${idx}`}
                      className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/60 p-2.5"
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setEditingItemIdx(idx);
                          setItemEditDraft({ ...item });
                        }}
                        className="min-w-0 flex-1 text-left"
                      >
                        <div className="truncate text-xs font-bold text-kalpe-ink">{item.description}</div>
                        <div className="truncate text-[10px] text-kalpe-inkMuted">
                          {formatUsd(item.unitPriceUsd)} c/u
                          {item.discountPercent > 0 ? ` (-${item.discountPercent}%)` : ''}
                          {item.modifiers.length ? ` • ${item.modifiers.join(', ')}` : ''}
                        </div>
                      </button>
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() =>
                            setCart((prev) =>
                              item.quantity <= 1
                                ? prev.filter((_, i) => i !== idx)
                                : prev.map((it, i) =>
                                    i === idx
                                      ? { ...it, quantity: round2(it.quantity - 1), lineTotalUsd: computeLineNetUsd({ ...it, quantity: round2(it.quantity - 1) }) }
                                      : it
                                  )
                            )
                          }
                          className="flex h-7 w-7 items-center justify-center rounded-lg border border-kalpe-border bg-kalpe-surface"
                          aria-label="Restar"
                        >
                          <Minus className="h-3 w-3" />
                        </button>
                        <span className="w-7 text-center font-mono text-xs font-bold">{item.quantity}</span>
                        <button
                          type="button"
                          onClick={() =>
                            setCart((prev) =>
                              prev.map((it, i) =>
                                i === idx
                                  ? { ...it, quantity: round2(it.quantity + 1), lineTotalUsd: computeLineNetUsd({ ...it, quantity: round2(it.quantity + 1) }) }
                                  : it
                              )
                            )
                          }
                          className="flex h-7 w-7 items-center justify-center rounded-lg border border-kalpe-border bg-kalpe-surface"
                          aria-label="Sumar"
                        >
                          <Plus className="h-3 w-3" />
                        </button>
                      </div>
                      <div className="w-16 text-right font-mono text-xs font-bold text-kalpe-ink">
                        {formatUsd(item.lineTotalUsd)}
                      </div>
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="mt-4 space-y-3 border-t border-kalpe-border pt-3">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                <div className="flex items-center gap-1.5">
                  <span className="font-semibold text-kalpe-inkMuted">Propina:</span>
                  {[0, 5, 10].map((pct) => (
                    <button
                      key={pct}
                      type="button"
                      onClick={() => setTipPercent(pct)}
                      className={`rounded-lg px-2 py-1 text-[11px] font-bold ${
                        tipPercent === pct ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                      }`}
                    >
                      {pct}%
                    </button>
                  ))}
                </div>
                <div className="flex items-center gap-1.5">
                  <span className="font-semibold text-kalpe-inkMuted">Desc %:</span>
                  <input
                    type="number"
                    min={0}
                    max={100}
                    value={ticketDiscPercent}
                    onChange={(e) => setTicketDiscPercent(Math.min(100, Math.max(0, Number(e.target.value) || 0)))}
                    className="w-16 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs"
                  />
                </div>
              </div>

              <div className="space-y-1 rounded-xl bg-kalpe-surfaceAlt p-3 text-xs">
                <div className="flex justify-between text-kalpe-inkMuted">
                  <span>Subtotal + IVA:</span>
                  <span className="font-mono">
                    {formatUsd(totals.subtotalUsd)} + {formatUsd(totals.ivaUsd)}
                  </span>
                </div>
                {totals.tipUsd > 0 && (
                  <div className="flex justify-between text-kalpe-inkMuted">
                    <span>Propina ({tipPercent}%):</span>
                    <span className="font-mono">{formatUsd(totals.tipUsd)}</span>
                  </div>
                )}
                <div className="flex items-baseline justify-between pt-1 border-t border-kalpe-border">
                  <span className="text-sm font-bold">TOTAL:</span>
                  <div className="text-right">
                    <div className="font-mono text-lg font-extrabold text-kalpe-primary">{formatUsd(totals.totalUsd)}</div>
                    <div className="font-mono text-xs font-bold text-kalpe-inkMuted">{formatBs(totals.totalUsd, bcvRate)}</div>
                  </div>
                </div>
              </div>

              <div className="flex flex-wrap gap-2">
                {cart.length > 0 && (
                  <button
                    type="button"
                    onClick={() => setSplitOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2.5 text-xs font-bold hover:bg-kalpe-surfaceAlt"
                  >
                    <Split className="h-3.5 w-3.5" />
                    Dividir
                  </button>
                )}
                {(tablesEnabled || selectedTable) && (
                  <button
                    type="button"
                    disabled={busy || !cart.length}
                    onClick={() => void handleSendKdsOrder()}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-primary px-3 py-2.5 text-xs font-bold text-kalpe-primary hover:bg-kalpe-primary-soft disabled:opacity-50"
                  >
                    <UtensilsCrossed className="h-3.5 w-3.5" />
                    Comanda KDS
                  </button>
                )}
                {canCharge && (
                  <button
                    type="button"
                    disabled={busy || !cart.length}
                    onClick={openCheckout}
                    className="flex-1 inline-flex items-center justify-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2.5 text-xs font-extrabold text-kalpe-primaryInk disabled:opacity-50"
                  >
                    <Receipt className="h-4 w-4" />
                    {activeShift ? 'Cobrar Venta' : 'Abrir Caja y Cobrar'}
                  </button>
                )}
              </div>
            </div>
          </div>
        </div>
      )}

      {tab === 'mesas_kds' && tablesEnabled && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => setTablesSubMode('tables')}
                className={`rounded-xl px-3.5 py-2 text-xs font-bold ${
                  tablesSubMode === 'tables' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                }`}
              >
                Mapa de Mesas ({companyTables.length})
              </button>
              <button
                type="button"
                onClick={() => setTablesSubMode('kds')}
                className={`rounded-xl px-3.5 py-2 text-xs font-bold ${
                  tablesSubMode === 'kds' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                }`}
              >
                Monitor KDS Cocina/Barra ({activeKdsOrders.length})
              </button>
            </div>
            {tablesSubMode === 'tables' && canManageTables && (
              <button
                type="button"
                onClick={() => {
                  setEditingTable(null);
                  setTblCode('');
                  setTblName('');
                  setTblZone('SALON');
                  setTblCap('4');
                  setTableModalOpen(true);
                }}
                className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <Plus className="h-3.5 w-3.5" /> Nueva Mesa
              </button>
            )}
          </div>

          {tablesSubMode === 'tables' ? (
            <>
              <div className="flex flex-wrap gap-1.5">
                <button
                  type="button"
                  onClick={() => setZoneFilter('ALL')}
                  className={`rounded-xl px-3 py-1.5 text-xs font-bold ${zoneFilter === 'ALL' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'}`}
                >
                  Todas
                </button>
                {POS_TABLE_ZONES.map((z) => (
                  <button
                    key={z.code}
                    type="button"
                    onClick={() => setZoneFilter(z.code)}
                    className={`rounded-xl px-3 py-1.5 text-xs font-bold ${zoneFilter === z.code ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'}`}
                  >
                    {z.label}
                  </button>
                ))}
              </div>

              {!companyTables.length ? (
                <EmptyState title="Sin mesas creadas" subtitle="Crea tus mesas por zona para tomar pedidos y enviar comandas." />
              ) : (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
                  {companyTables
                    .filter((t) => zoneFilter === 'ALL' || t.zone === zoneFilter)
                    .map((tbl) => {
                      const ord = companyOrders.find((o) => o.id === tbl.activeOrderId) || null;
                      const tone =
                        tbl.status === 'LIBRE'
                          ? 'emerald'
                          : tbl.status === 'POR_COBRAR'
                          ? 'crimson'
                          : tbl.status === 'OCUPADA'
                          ? 'amber'
                          : 'primary';
                      return (
                        <div key={tbl.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-2.5">
                          <div className="flex items-start justify-between">
                            <div>
                              <div className="text-sm font-bold text-kalpe-ink">{tbl.name}</div>
                              <div className="text-[11px] text-kalpe-inkMuted">
                                {tbl.tableCode} • {tbl.zone} • {tbl.capacity}p
                              </div>
                            </div>
                            <StatusBadge label={tbl.status} tone={tone} />
                          </div>
                          {ord && (
                            <div className="font-mono text-xs font-bold text-kalpe-primary">
                              {formatUsd(ord.totalUsd)} ({formatBs(ord.totalUsd, bcvRate)})
                            </div>
                          )}
                          <div className="flex flex-wrap gap-1.5 pt-1">
                            <button
                              type="button"
                              onClick={() => {
                                setSelectedTable(tbl);
                                setEditingOrder(ord);
                                setChannel('MESA');
                                setCart(ord ? ord.items : []);
                                setTab('caja');
                              }}
                              className="flex-1 rounded-xl bg-kalpe-primary-soft px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"
                            >
                              {ord ? 'Abrir Cuenta' : 'Tomar Pedido'}
                            </button>
                            {ord && (
                              <button
                                type="button"
                                onClick={() => printPosCustomerTicket(company, ord, true)}
                                className="rounded-xl border border-kalpe-border px-2.5 py-1.5 text-[11px] font-semibold"
                              >
                                Precuenta
                              </button>
                            )}
                            {ord && tbl.status === 'OCUPADA' && canCharge && (
                              <button
                                type="button"
                                onClick={() => void markTablePorCobrar(db, wsId, tbl.id)}
                                className="rounded-xl border border-kalpe-amber px-2.5 py-1.5 text-[11px] font-bold text-kalpe-amber"
                              >
                                Por Cobrar
                              </button>
                            )}
                            {canManageTables && (
                              <button
                                type="button"
                                title="Editar mesa"
                                aria-label={`Editar ${tbl.name}`}
                                onClick={() => {
                                  setEditingTable(tbl);
                                  setTblCode(tbl.tableCode);
                                  setTblName(tbl.name);
                                  setTblZone(
                                    (POS_TABLE_ZONES.some((z) => z.code === tbl.zone)
                                      ? tbl.zone
                                      : 'SALON') as PosTableZone
                                  );
                                  setTblCap(String(tbl.capacity));
                                  setTableModalOpen(true);
                                }}
                                className="rounded-xl border border-kalpe-border p-1.5 text-kalpe-inkMuted hover:text-kalpe-ink"
                              >
                                <Pencil className="h-3.5 w-3.5" />
                              </button>
                            )}
                          </div>
                        </div>
                      );
                    })}
                </div>
              )}
            </>
          ) : (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-1.5">
                {(['ALL', 'COCINA', 'BARRA', 'CAJA'] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setStationFilter(st)}
                    className={`rounded-xl px-3 py-1.5 text-xs font-bold ${stationFilter === st ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'}`}
                  >
                    {st === 'ALL' ? 'Todas Estaciones' : st}
                  </button>
                ))}
              </div>
              {!activeKdsOrders.length ? (
                <EmptyState title="Sin comandas activas" subtitle="Las órdenes enviadas a Cocina/Barra aparecerán aquí." />
              ) : (
                <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                  {activeKdsOrders.map((ord) => {
                    const sec = secondsFromTimestamp(ord.createdAt);
                    const elapsedMin = sec > 0 ? Math.max(0, Math.floor((Date.now() / 1000 - sec) / 60)) : 0;
                    const visibleItems = ord.items
                      .map((it, idx) => ({ it, idx }))
                      .filter(({ it }) => stationFilter === 'ALL' || it.station === stationFilter);
                    if (!visibleItems.length) return null;
                    return (
                      <div key={ord.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-2.5">
                        <div className="flex items-center justify-between">
                          <div>
                            <div className="text-sm font-bold">
                              {ord.ticketCode} • {ord.tableName || ord.orderChannel}
                            </div>
                            <div className="text-[11px] text-kalpe-inkMuted">Atiende: {ord.waiterName || ord.cashierName}</div>
                          </div>
                          <div className="flex items-center gap-2">
                            <StatusBadge
                              label={`${elapsedMin}m`}
                              tone={elapsedMin >= 25 ? 'crimson' : elapsedMin >= 15 ? 'amber' : 'emerald'}
                            />
                            <button
                              type="button"
                              onClick={() => printPosKitchenCommand(company, ord, stationFilter === 'ALL' ? undefined : (stationFilter as PosKdsStation))}
                              className="rounded-lg border border-kalpe-border p-1.5"
                              aria-label="Imprimir comanda"
                            >
                              <Printer className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        </div>
                        <div className="space-y-1.5 border-t border-kalpe-border pt-2">
                          {visibleItems.map(({ it, idx }) => (
                            <div key={idx} className="flex items-center justify-between gap-2 text-xs">
                              <div>
                                <div className="font-bold">
                                  {it.quantity}x {it.description}
                                </div>
                                {it.modifiers.length > 0 && (
                                  <div className="text-[11px] font-semibold text-kalpe-crimson">
                                    &gt;&gt; {it.modifiers.join(' | ')}
                                  </div>
                                )}
                              </div>
                              <button
                                type="button"
                                disabled={it.kdsStatus === 'ENTREGADO'}
                                onClick={() => void advanceKdsItemStatus(db, wsId, ord, idx, nextKdsStatus(it.kdsStatus))}
                                className="rounded-xl border border-kalpe-border px-2.5 py-1 text-[11px] font-bold hover:bg-kalpe-surfaceAlt disabled:opacity-50"
                              >
                                {it.kdsStatus} {it.kdsStatus !== 'ENTREGADO' ? '→' : ''}
                              </button>
                            </div>
                          ))}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {tab === 'tickets' && (
        <div className="space-y-2.5">
          {!companyOrders.length ? (
            <EmptyState title="Sin tickets" subtitle="Los cobros y comandas registradas se listarán aquí." />
          ) : (
            companyOrders.map((ord) => (
              <div
                key={ord.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-sm font-bold">{ord.ticketCode}</span>
                    <StatusBadge
                      label={ord.status}
                      tone={ord.status === 'COBRADA' ? 'emerald' : ord.status === 'ANULADA' ? 'crimson' : 'amber'}
                    />
                  </div>
                  <div className="text-xs text-kalpe-inkMuted">
                    {ord.customerName} • {ord.tableName || ord.orderChannel} • Cajero: {ord.cashierName}
                  </div>
                </div>
                <div className="flex items-center gap-3">
                  <div className="text-right font-mono">
                    <div className="text-sm font-extrabold text-kalpe-primary">{formatUsd(ord.totalUsd)}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{formatBs(ord.totalUsd, ord.bcvRate)}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => printPosCustomerTicket(company, ord, ord.status !== 'COBRADA')}
                    className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold hover:bg-kalpe-surfaceAlt"
                  >
                    <Printer className="h-3.5 w-3.5" /> Ticket
                  </button>
                  {canVoid && ord.status === 'COBRADA' && (
                    <button
                      type="button"
                      onClick={() => {
                        setVoidTarget(ord);
                        setVoidReason('');
                      }}
                      className="inline-flex items-center gap-1 rounded-xl border border-kalpe-crimson px-3 py-2 text-xs font-bold text-kalpe-crimson"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Anular
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {tab === 'turno' && (
        <div className="space-y-4">
          {activeShift ? (
            (() => {
              const sOrders = companyOrders.filter((o) => o.shiftId === activeShift.id);
              const live = computeShiftCloseSummary(activeShift, sOrders, {});
              return (
                <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <h3 className="text-base font-bold">Reporte X en Curso • {activeShift.shiftCode}</h3>
                      <p className="text-xs text-kalpe-inkMuted">
                        {activeShift.registerName} • Cajero: {activeShift.cashierName} • Tasa apertura {activeShift.bcvRateAtOpen.toFixed(2)}
                      </p>
                    </div>
                    {canCharge && (
                      <button
                        type="button"
                        onClick={() => {
                          setDeclaredMap({});
                          setCloseNotes('');
                          setCloseZTarget(activeShift);
                        }}
                        className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
                      >
                        <Lock className="h-3.5 w-3.5" /> Ejecutar Cierre Z
                      </button>
                    )}
                  </div>
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                    <StatTile label="Ventas Brutas" value={formatUsd(live.grossSalesUsd)} tone="primary" />
                    <StatTile label="Tickets Cobrados" value={String(live.ticketsCount)} tone="emerald" />
                    <StatTile label="Efectivo USD Gaveta" value={formatUsd(live.expectedCashUsdDrawer)} />
                    <StatTile label="Efectivo Bs. Gaveta" value={`Bs.${live.expectedCashBsDrawer.toFixed(2)}`} />
                  </div>
                </div>
              );
            })()
          ) : (
            <EmptyState
              title="No hay turno abierto"
              subtitle="Abre una caja indicando tu fondo inicial en USD y Bs."
              action={
                canCharge ? (
                  <button
                    type="button"
                    onClick={() => setOpenShiftModal(true)}
                    className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
                  >
                    Abrir Turno de Caja
                  </button>
                ) : undefined
              }
            />
          )}

          {companyShifts.filter((s) => s.status === 'CERRADA').length > 0 && (
            <div className="space-y-2">
              <h4 className="text-xs font-bold uppercase tracking-wider text-kalpe-inkMuted">Historial de Cierres Z</h4>
              {companyShifts
                .filter((s) => s.status === 'CERRADA')
                .map((sh) => {
                  const sOrders = companyOrders.filter((o) => o.shiftId === sh.id);
                  const summary = computeShiftCloseSummary(sh, sOrders, sh.declaredTotals || {});
                  return (
                    <div
                      key={sh.id}
                      className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5"
                    >
                      <div>
                        <div className="text-xs font-bold">
                          {sh.shiftCode} • {sh.registerName}
                        </div>
                        <div className="text-[11px] text-kalpe-inkMuted">
                          Cajero: {sh.cashierName} • Tickets: {sh.ticketsCount} • Ventas: {formatUsd(summary.grossSalesUsd)} • Dif: {formatUsd(sh.differenceUsd)} / Bs.{sh.differenceBs.toFixed(2)}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => printPosShiftCloseZ(company, sh, summary)}
                        className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-1.5 text-xs font-bold"
                      >
                        <Printer className="h-3.5 w-3.5" /> Reimprimir Z
                      </button>
                    </div>
                  );
                })}
            </div>
          )}
        </div>
      )}

      {/* Checkout Modal */}
      <ModalDialog
        open={checkoutOpen}
        title="Cobro Bimoneda POS"
        subtitle={`Total: ${formatUsd(totals.totalUsd)} • ${formatBs(totals.totalUsd, bcvRate)}`}
        size="lg"
        onClose={() => setCheckoutOpen(false)}
      >
        <div className="space-y-4">
          <div className="rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft px-3 py-2 text-[11px] font-bold text-kalpe-amber">
            {POS_NON_FISCAL_LEGEND}
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Nombre del Cliente">
              <input value={custName} onChange={(e) => setCustName(e.target.value)} className={inputCls} />
            </Field>
            <Field label="CI / RIF (Opcional)">
              <input value={custRif} onChange={(e) => setCustRif(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="flex flex-wrap gap-1.5">
            {POS_PAYMENT_METHODS.map((m) => (
              <button
                key={m.code}
                type="button"
                onClick={() => {
                  setPayMethod(m.code);
                  const rem = settlement.remainingUsd > 0.009 ? settlement.remainingUsd : totals.totalUsd;
                  setPayAmount(m.isBolivarMethod ? round2(rem * bcvRate).toFixed(2) : rem.toFixed(2));
                }}
                className={`rounded-xl px-3 py-1.5 text-xs font-bold ${
                  payMethod === m.code ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                }`}
              >
                {m.label}
              </button>
            ))}
          </div>
          <div className="flex flex-wrap items-end gap-2">
            <div className="min-w-[140px] flex-1">
              <Field label={isBolivarPaymentMethod(payMethod) ? 'Monto Bs.' : 'Monto USD'}>
                <input
                  type="number"
                  step="0.01"
                  value={payAmount}
                  onChange={(e) => setPayAmount(e.target.value)}
                  className={inputCls}
                />
              </Field>
            </div>
            {POS_PAYMENT_METHODS.find((m) => m.code === payMethod)?.requiresReference && (
              <div className="min-w-[140px] flex-1">
                <Field label="Referencia / Lote">
                  <input value={payRef} onChange={(e) => setPayRef(e.target.value)} className={inputCls} />
                </Field>
              </div>
            )}
            <button
              type="button"
              onClick={handleAddPayment}
              className="rounded-xl border border-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primary"
            >
              + Agregar Abono
            </button>
          </div>

          {paymentsList.length > 0 && (
            <div className="space-y-1.5">
              {paymentsList.map((p, i) => (
                <div key={i} className="flex items-center justify-between rounded-xl bg-kalpe-surfaceAlt px-3 py-2 text-xs">
                  <span>
                    <b>{p.method}</b> {p.reference ? `#${p.reference}` : ''}
                  </span>
                  <div className="flex items-center gap-3 font-mono font-bold">
                    <span>{isBolivarPaymentMethod(p.method) ? `Bs.${p.amountBs.toFixed(2)} (${formatUsd(p.amountUsd)})` : formatUsd(p.amountUsd)}</span>
                    <button
                      type="button"
                      onClick={() => setPaymentsList((prev) => prev.filter((_, idx) => idx !== i))}
                      className="text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          {(payMethod === 'CREDITO' || settlement.creditAmountUsd > 0.009) && (
            <Field label="Cliente para Crédito en Cuenta Corriente">
              <select
                value={creditClientId}
                onChange={(e) => {
                  setCreditClientId(e.target.value);
                  const found = companyClients.find((c) => c.id === e.target.value);
                  if (found) {
                    setCustName(found.name);
                    setCustRif(found.rif || '');
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Seleccionar cliente --</option>
                {companyClients.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name} (Saldo: {formatUsd(c.currentBalanceUsd || 0)} / Límite: {formatUsd(c.creditLimitUsd || 0)})
                  </option>
                ))}
              </select>
            </Field>
          )}

          <div className="rounded-xl bg-kalpe-surfaceAlt p-3 space-y-1.5 text-xs">
            <div className="flex justify-between font-mono">
              <span>Pagado acumulado:</span>
              <b>
                {formatUsd(settlement.paidUsd)} / Bs.{settlement.paidBs.toFixed(2)}
              </b>
            </div>
            {settlement.remainingUsd > 0.009 ? (
              <div className="flex justify-between font-mono font-bold text-kalpe-crimson">
                <span>Faltante:</span>
                <span>
                  {formatUsd(settlement.remainingUsd)} / Bs.{settlement.remainingBs.toFixed(2)}
                </span>
              </div>
            ) : (
              <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                <span className="font-mono font-bold text-kalpe-emerald">
                  Vuelto: {settlement.changeUsd > 0 ? `$${settlement.changeUsd.toFixed(2)} ` : ''}
                  {settlement.changeBs > 0 ? `Bs.${settlement.changeBs.toFixed(2)}` : settlement.changeUsd === 0 ? '$0.00' : ''}
                </span>
                <div className="flex gap-1">
                  {(['USD', 'BS', 'MIXTO'] as const).map((cur) => (
                    <button
                      key={cur}
                      type="button"
                      onClick={() => setChangeCurrency(cur)}
                      className={`rounded-lg px-2 py-1 text-[10px] font-bold ${
                        changeCurrency === cur ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                      }`}
                    >
                      Vuelto {cur}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCheckoutOpen(false)}
              className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold"
            >
              Cancelar
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => void handleConfirmCheckout()}
              className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-extrabold text-kalpe-primaryInk disabled:opacity-60"
            >
              {busy ? 'Procesando...' : 'Confirmar Cobro'}
            </button>
          </div>
        </div>
      </ModalDialog>

      {/* Cart item modifier / discount modal */}
      <ModalDialog
        open={editingItemIdx !== null && itemEditDraft !== null}
        title={itemEditDraft?.description || 'Editar ítem'}
        size="md"
        onClose={() => {
          setEditingItemIdx(null);
          setItemEditDraft(null);
        }}
      >
        {itemEditDraft && (
          <div className="space-y-3">
            <div className="grid grid-cols-2 gap-3">
              <Field label="Cantidad">
                <input
                  type="number"
                  step="0.01"
                  value={itemEditDraft.quantity}
                  onChange={(e) => setItemEditDraft({ ...itemEditDraft, quantity: Math.max(0.01, Number(e.target.value) || 1) })}
                  className={inputCls}
                />
              </Field>
              <Field label="Descuento %">
                <input
                  type="number"
                  min={0}
                  max={100}
                  value={itemEditDraft.discountPercent}
                  onChange={(e) => setItemEditDraft({ ...itemEditDraft, discountPercent: Math.min(100, Math.max(0, Number(e.target.value) || 0)) })}
                  className={inputCls}
                />
              </Field>
            </div>
            {canVoid && (
              <Field label="Precio Unitario USD (Gerencia/Admin)">
                <input
                  type="number"
                  step="0.01"
                  value={itemEditDraft.unitPriceUsd}
                  onChange={(e) => setItemEditDraft({ ...itemEditDraft, unitPriceUsd: Math.max(0, Number(e.target.value) || 0) })}
                  className={inputCls}
                />
              </Field>
            )}
            <Field label="Estación KDS">
              <div className="flex gap-2">
                {(['CAJA', 'COCINA', 'BARRA'] as PosKdsStation[]).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setItemEditDraft({ ...itemEditDraft, station: st })}
                    className={`rounded-xl px-3 py-1.5 text-xs font-bold ${
                      itemEditDraft.station === st ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                    }`}
                  >
                    {st}
                  </button>
                ))}
              </div>
            </Field>
            <Field label="Modificadores Gastronómicos">
              <div className="flex flex-wrap gap-1.5">
                {QUICK_MODIFIERS.map((m) => {
                  const active = itemEditDraft.modifiers.includes(m);
                  return (
                    <button
                      key={m}
                      type="button"
                      onClick={() =>
                        setItemEditDraft({
                          ...itemEditDraft,
                          modifiers: active ? itemEditDraft.modifiers.filter((x) => x !== m) : [...itemEditDraft.modifiers, m],
                        })
                      }
                      className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                        active ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                      }`}
                    >
                      {m}
                    </button>
                  );
                })}
              </div>
              <div className="mt-2 flex gap-2">
                <input
                  value={customMod}
                  onChange={(e) => setCustomMod(e.target.value)}
                  placeholder="Nota personalizada..."
                  className={inputCls}
                />
                <button
                  type="button"
                  onClick={() => {
                    if (customMod.trim()) {
                      setItemEditDraft({ ...itemEditDraft, modifiers: [...itemEditDraft.modifiers, customMod.trim()] });
                      setCustomMod('');
                    }
                  }}
                  className="rounded-xl border border-kalpe-border px-3 py-1 text-xs font-bold"
                >
                  +
                </button>
              </div>
            </Field>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => {
                  if (editingItemIdx !== null) {
                    const updated = { ...itemEditDraft, lineTotalUsd: computeLineNetUsd(itemEditDraft) };
                    setCart((prev) => prev.map((it, idx) => (idx === editingItemIdx ? updated : it)));
                  }
                  setEditingItemIdx(null);
                  setItemEditDraft(null);
                }}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                Aplicar
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Split Bill Modal */}
      <ModalDialog open={splitOpen} title="Dividir Cuenta" size="sm" onClose={() => setSplitOpen(false)}>
        <div className="space-y-3">
          <div className="flex flex-wrap gap-1.5">
            {[2, 3, 4, 5, 6].map((n) => (
              <button
                key={n}
                type="button"
                onClick={() => setSplitParts(n)}
                className={`rounded-xl px-3 py-1.5 text-xs font-bold ${
                  splitParts === n ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'
                }`}
              >
                {n} personas
              </button>
            ))}
          </div>
          {splitOrderEqual(
            {
              id: '',
              userId: '',
              companyId: cid,
              shiftId: '',
              ticketCode: '',
              orderChannel: channel,
              tableId: '',
              tableName: '',
              cashierName: '',
              waiterName: '',
              customerName: '',
              customerRif: '',
              items: cart,
              subtotalUsd: totals.subtotalUsd,
              ivaUsd: totals.ivaUsd,
              tipUsd: totals.tipUsd,
              totalUsd: totals.totalUsd,
              bcvRate,
              payments: [],
              changeUsd: 0,
              changeBs: 0,
              status: 'ABIERTA',
              voidReason: '',
              isNonFiscalNotice: true,
              notes: '',
            },
            splitParts
          ).map((part) => (
            <div key={part.label} className="flex justify-between rounded-xl bg-kalpe-surfaceAlt px-3 py-2 text-xs font-bold">
              <span>{part.label}</span>
              <span className="font-mono">
                {formatUsd(part.totalUsd)} • {formatBs(part.totalUsd, bcvRate)}
              </span>
            </div>
          ))}
        </div>
      </ModalDialog>

      {/* Open Shift Modal */}
      <ModalDialog open={openShiftModal} title="Apertura de Turno de Caja" size="sm" onClose={() => setOpenShiftModal(false)}>
        <div className="space-y-3">
          <Field label="Caja / Terminal">
            <input value={regName} onChange={(e) => setRegName(e.target.value)} className={inputCls} />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Fondo Inicial USD">
              <input type="number" step="0.01" value={openCashUsd} onChange={(e) => setOpenCashUsd(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Fondo Inicial Bs.">
              <input type="number" step="0.01" value={openCashBs} onChange={(e) => setOpenCashBs(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpenShiftModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
              Cancelar
            </button>
            <button type="button" disabled={busy} onClick={() => void handleOpenShift()} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Abriendo...' : 'Abrir Caja'}
            </button>
          </div>
        </div>
      </ModalDialog>

      {/* Close Z Modal */}
      <ModalDialog
        open={closeZTarget !== null}
        title={`Cierre Z — ${closeZTarget?.shiftCode || ''}`}
        size="md"
        onClose={() => setCloseZTarget(null)}
      >
        {closeZTarget && (() => {
          const sOrders = companyOrders.filter((o) => o.shiftId === closeZTarget.id);
          const parsedDecl: Record<string, number> = {};
          POS_PAYMENT_METHODS.forEach((m) => {
            parsedDecl[m.code] = Math.max(0, parseFloat(declaredMap[m.code] || '0') || 0);
          });
          const preview = computeShiftCloseSummary(closeZTarget, sOrders, parsedDecl);
          return (
            <div className="space-y-3">
              <div className="rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft px-3 py-2 text-[11px] font-bold text-kalpe-amber">
                {POS_NON_FISCAL_LEGEND}
              </div>
              {POS_PAYMENT_METHODS.map((m) => (
                <div key={m.code} className="grid grid-cols-2 items-center gap-3">
                  <div className="text-xs">
                    <div className="font-bold">{m.label}</div>
                    <div className="font-mono text-[11px] text-kalpe-inkMuted">
                      Esperado: {m.isBolivarMethod ? 'Bs.' : '$'}
                      {(preview.expectedTotals[m.code] || 0).toFixed(2)}
                    </div>
                  </div>
                  <input
                    type="number"
                    step="0.01"
                    placeholder="Contado"
                    value={declaredMap[m.code] || ''}
                    onChange={(e) => setDeclaredMap({ ...declaredMap, [m.code]: e.target.value })}
                    className={inputCls}
                  />
                </div>
              ))}
              <div className="rounded-xl bg-kalpe-surfaceAlt p-3 font-mono text-xs font-bold space-y-1">
                <div>Diferencia USD: {formatUsd(preview.differenceUsd)}</div>
                <div>Diferencia Bs.: Bs.{preview.differenceBs.toFixed(2)}</div>
              </div>
              <Field label="Observaciones">
                <input value={closeNotes} onChange={(e) => setCloseNotes(e.target.value)} className={inputCls} />
              </Field>
              <div className="flex justify-end gap-2">
                <button type="button" onClick={() => setCloseZTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
                  Cancelar
                </button>
                <button type="button" disabled={busy} onClick={() => void handleConfirmCloseZ()} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
                  {busy ? 'Cerrando...' : 'Confirmar Cierre Z'}
                </button>
              </div>
            </div>
          );
        })()}
      </ModalDialog>

      {/* Void Order Modal */}
      <ModalDialog
        open={voidTarget !== null}
        title={`Anular Ticket ${voidTarget?.ticketCode || ''}`}
        size="sm"
        onClose={() => setVoidTarget(null)}
      >
        {voidTarget && (
          <div className="space-y-3">
            <p className="text-xs text-kalpe-inkMuted">
              Se anulará el ticket por <b>{formatUsd(voidTarget.totalUsd)}</b> y se revertirá el inventario mediante movimiento <b>REVERSO_POS</b>.
            </p>
            <Field label="Motivo de anulación *">
              <textarea
                rows={3}
                value={voidReason}
                onChange={(e) => setVoidReason(e.target.value)}
                className={inputCls}
                placeholder="Error de digitación / devolución..."
              />
            </Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setVoidTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
                Cancelar
              </button>
              <button
                type="button"
                disabled={busy || voidReason.trim().length < 3}
                onClick={async () => {
                  setBusy(true);
                  try {
                    await voidPaidPosOrderAtomic(db, wsId, user, company, voidTarget, voidReason, productsById, bomsByProductId);
                    setVoidTarget(null);
                    onNotify(`Ticket ${voidTarget.ticketCode} anulado y stock reversado.`);
                  } catch (err) {
                    onNotify(formatFirestoreError(err, 'Anulación POS'), 'error');
                  } finally {
                    setBusy(false);
                  }
                }}
                className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white disabled:opacity-50"
              >
                Anular y Reversar
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Table CRUD Modal */}
      <ModalDialog
        open={tableModalOpen}
        title={editingTable ? `Editar ${editingTable.name}` : 'Nueva Mesa'}
        size="sm"
        onClose={() => setTableModalOpen(false)}
      >
        <div className="space-y-3">
          <div className="grid grid-cols-2 gap-3">
            <Field label="Código *">
              <input value={tblCode} onChange={(e) => setTblCode(e.target.value)} placeholder="M-01" className={inputCls} />
            </Field>
            <Field label="Puestos">
              <input type="number" min={1} max={50} value={tblCap} onChange={(e) => setTblCap(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Nombre visible *">
            <input value={tblName} onChange={(e) => setTblName(e.target.value)} placeholder="Mesa 1 - Salón" className={inputCls} />
          </Field>
          <Field label="Zona">
            <select value={tblZone} onChange={(e) => setTblZone(e.target.value as PosTableZone)} className={inputCls}>
              {POS_TABLE_ZONES.map((z) => (
                <option key={z.code} value={z.code}>
                  {z.label}
                </option>
              ))}
            </select>
          </Field>
          <div className="flex justify-between gap-2 pt-2">
            {editingTable && editingTable.status === 'LIBRE' ? (
              <button
                type="button"
                onClick={async () => {
                  await deletePosTable(db, wsId, editingTable);
                  setTableModalOpen(false);
                  onNotify('Mesa eliminada.');
                }}
                className="rounded-xl border border-kalpe-crimson px-3 py-2 text-xs font-bold text-kalpe-crimson"
              >
                Eliminar
              </button>
            ) : (
              <span />
            )}
            <div className="flex gap-2">
              <button type="button" onClick={() => setTableModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
                Cancelar
              </button>
              <button
                type="button"
                disabled={!tblCode.trim() || !tblName.trim()}
                onClick={async () => {
                  await savePosTable(db, wsId, user, cid, {
                    id: editingTable?.id,
                    tableCode: tblCode,
                    name: tblName,
                    zone: tblZone,
                    capacity: parseInt(tblCap, 10) || 4,
                  });
                  setTableModalOpen(false);
                  onNotify('Mesa guardada.');
                }}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
              >
                Guardar
              </button>
            </div>
          </div>
        </div>
      </ModalDialog>
    </div>
  );
};
