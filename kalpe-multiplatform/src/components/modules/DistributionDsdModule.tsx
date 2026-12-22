import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  CheckCircle2,
  ClipboardList,
  Lock,
  Plus,
  Printer,
  Route,
  ShieldAlert,
  Tag,
  Truck,
} from 'lucide-react';
import { formatUsd, todayIso } from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import type { ErpRole, ErpSnapshot, Product } from '../../lib/types';
import { convertToBaseQty, factorToBase } from '../../types/industrial';
import {
  calculateDsdSettlement,
  calculateLoadWeightKg,
  checkClientCredit,
  resolvePriceForQty,
  SALES_CHANNELS,
  type DispatchLoad,
  type DispatchLoadItem,
  type DispatchLoadType,
  type PriceList,
  type PriceListItem,
  type PromoRule,
  type SalesChannel,
  type SalesOrderItem,
} from '../../types/distribution';
import {
  createDispatchLoadAtomic,
  createSalesOrderRecord,
  printConsolidatedLoadDocument,
  printDsdSettlementDocument,
  savePriceListRecord,
  settleDispatchLoadAtomic,
  updateSalesOrderStatus,
} from '../../services/distributionService';
import { InteractiveRouteWebMap, type MapMarkerPoint } from '../tools/InteractiveMapComponents';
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

export const DistributionDsdModule: React.FC<Props> = ({
  db,
  user,
  role,
  snapshot,
  onNotify,
}) => {
  const wsId = snapshot.workspace?.id || '';
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const today = todayIso();
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const canOverrideCredit = role === 'GERENCIA' || role === 'ADMINISTRACION';

  const [tab, setTab] = useState<'lists' | 'orders' | 'loads' | 'settlement'>('orders');
  const [busy, setBusy] = useState(false);

  const products = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const productsById = useMemo(() => {
    const map: Record<string, Product> = {};
    for (const p of products) map[p.id] = p;
    return map;
  }, [products]);
  const clients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const warehouses = useMemo(() => (snapshot.warehouses || []).filter((w) => w.companyId === cid), [snapshot.warehouses, cid]);
  const batches = useMemo(() => (snapshot.inventoryBatches || []).filter((b) => b.companyId === cid), [snapshot.inventoryBatches, cid]);
  const clientInvoices = useMemo(() => snapshot.clientInvoices.filter((i) => i.companyId === cid), [snapshot.clientInvoices, cid]);

  const priceLists = useMemo(() => (snapshot.priceLists || []).filter((p) => p.companyId === cid), [snapshot.priceLists, cid]);
  const salesOrders = useMemo(() => (snapshot.salesOrders || []).filter((o) => o.companyId === cid), [snapshot.salesOrders, cid]);
  const dispatchLoads = useMemo(() => (snapshot.dispatchLoads || []).filter((l) => l.companyId === cid), [snapshot.dispatchLoads, cid]);
  const returnableAccounts = useMemo(() => (snapshot.returnableContainers || []).filter((a) => a.companyId === cid), [snapshot.returnableContainers, cid]);

  // Price List Modal
  const [plModal, setPlModal] = useState(false);
  const [editPl, setEditPl] = useState<PriceList | null>(null);
  const [plName, setPlName] = useState('');
  const [plChannel, setPlChannel] = useState<SalesChannel>('MAYORISTA');
  const [plCurrency, setPlCurrency] = useState<'USD' | 'VES'>('USD');
  const [plActive, setPlActive] = useState(true);
  const [plItems, setPlItems] = useState<PriceListItem[]>([]);

  // Presale Order Modal
  const [orderModal, setOrderModal] = useState(false);
  const [ordClientId, setOrdClientId] = useState('');
  const [ordListId, setOrdListId] = useState('');
  const [ordMode, setOrdMode] = useState<'PREVENTA' | 'AUTOVENTA'>('PREVENTA');
  const [ordPayType, setOrdPayType] = useState<'CONTADO' | 'CREDITO'>('CONTADO');
  const [ordDeliveryDate, setOrdDeliveryDate] = useState(today);
  const [ordOverride, setOrdOverride] = useState(false);
  const [ordNotes, setOrdNotes] = useState('');
  const [ordLines, setOrdLines] = useState<Array<{ productId: string; qty: string; uom: string }>>([
    { productId: '', qty: '1', uom: 'UND' },
  ]);

  // Dispatch Load Modal
  const [loadModal, setLoadModal] = useState(false);
  const [ldWhId, setLdWhId] = useState('');
  const [ldType, setLdType] = useState<DispatchLoadType>('DESPACHO_PREVENTA');
  const [ldDriver, setLdDriver] = useState('');
  const [ldSeller, setLdSeller] = useState('');
  const [ldVehicle, setLdVehicle] = useState('');
  const [ldPlate, setLdPlate] = useState('');
  const [ldMaxKg, setLdMaxKg] = useState('3500');
  const [ldNotes, setLdNotes] = useState('');
  const [ldOrderIds, setLdOrderIds] = useState<string[]>([]);
  const [ldExtraLines, setLdExtraLines] = useState<Array<{ productId: string; qty: string; uom: string; priceUsd: string }>>([]);

  // Settlement State
  const [selectedSettleLoadId, setSelectedSettleLoadId] = useState('');
  const [settleItems, setSettleItems] = useState<DispatchLoadItem[]>([]);
  const [settleCash, setSettleCash] = useState('0');
  const [settleTransfer, setSettleTransfer] = useState('0');
  const [settlePos, setSettlePos] = useState('0');
  const [settleCredit, setSettleCredit] = useState('0');
  const [settleClientId, setSettleClientId] = useState('');
  const [settleRetSku, setSettleRetSku] = useState('');
  const [settleRetOut, setSettleRetOut] = useState('0');
  const [settleRetIn, setSettleRetIn] = useState('0');
  const [settleNotes, setSettleNotes] = useState('');

  // Map pins for active DSD route stops
  const mapPins = useMemo<MapMarkerPoint[]>(() => {
    const activeClients = clients.filter((c) => typeof c.latitude === 'number' && typeof c.longitude === 'number' && (Math.abs(c.latitude || 0) > 0.0001 || Math.abs(c.longitude || 0) > 0.0001));
    return activeClients.slice(0, 25).map((c, idx) => {
      const hasOpenOrder = salesOrders.some((o) => o.clientId === c.id && (o.status === 'CONFIRMADO' || o.status === 'ASIGNADO_CARGA' || o.status === 'EN_RUTA'));
      return {
        id: c.id,
        label: c.name,
        subLabel: `${c.routeZone || 'Sin zona'} · ${c.assignedSellerName || 'Sin vendedor'}`,
        lat: c.latitude || 0,
        lng: c.longitude || 0,
        tone: hasOpenOrder ? 'active' : 'pending',
        orderNumber: idx + 1,
      };
    });
  }, [clients, salesOrders]);

  // ---------- Price List Handlers ----------
  const openPriceListModal = (pl?: PriceList) => {
    setEditPl(pl || null);
    setPlName(pl?.name || '');
    setPlChannel((pl?.channel as SalesChannel) || 'MAYORISTA');
    setPlCurrency(pl?.currency === 'VES' ? 'VES' : 'USD');
    setPlActive(pl?.active !== false);
    setPlItems(
      pl?.items?.length
        ? pl.items
        : products.slice(0, 1).map((p) => ({
            productId: p.id,
            productSku: p.sku,
            productName: p.description,
            salesUom: p.salesUom || p.uom || 'UND',
            basePriceUsd: Number(p.averageCostUsd || 0) * 1.3,
            promoRules: [],
          }))
    );
    setPlModal(true);
  };

  const addPriceListRow = () => {
    const first = products[0];
    if (!first) return;
    setPlItems((prev) => [
      ...prev,
      {
        productId: first.id,
        productSku: first.sku,
        productName: first.description,
        salesUom: first.salesUom || first.uom || 'UND',
        basePriceUsd: Number((first.averageCostUsd * 1.3).toFixed(2)),
        promoRules: [],
      },
    ]);
  };

  const addPromoRuleToRow = (idx: number) => {
    setPlItems((prev) =>
      prev.map((it, i) =>
        i === idx
          ? {
              ...it,
              promoRules: [...(it.promoRules || []), { minQty: 12, unitPriceUsd: it.basePriceUsd, bonusQty: 1 }],
            }
          : it
      )
    );
  };

  const handleSavePriceList = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid || !plName.trim()) return;
    setBusy(true);
    try {
      await savePriceListRecord(db, wsId, user, cid, {
        id: editPl?.id,
        name: plName,
        channel: plChannel,
        currency: plCurrency,
        items: plItems,
        active: plActive,
      });
      onNotify(editPl ? 'Lista de precios actualizada.' : 'Lista de precios creada.');
      setPlModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando lista'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---------- Order Modal Preview & Submit ----------
  const selectedOrderClient = useMemo(() => clients.find((c) => c.id === ordClientId) || null, [clients, ordClientId]);
  const selectedPriceList = useMemo(
    () => priceLists.find((pl) => pl.id === ordListId) || priceLists.find((pl) => pl.id === selectedOrderClient?.priceListId) || null,
    [priceLists, ordListId, selectedOrderClient]
  );

  const computedOrderItems = useMemo<SalesOrderItem[]>(() => {
    return ordLines
      .map((line) => {
        const prod = productsById[line.productId];
        if (!prod) return null;
        const qty = Math.max(0, parseFloat(line.qty) || 0);
        if (qty <= 0) return null;
        const plItem = selectedPriceList?.items.find((x) => x.productId === prod.id);
        const factor = factorToBase(line.uom, prod);
        const fallbackPrice = Number(prod.averageCostUsd || 0) * factor * 1.3;
        const resolved = resolvePriceForQty(plItem, qty, fallbackPrice);
        const subtotal = qty * resolved.unitPriceUsd;
        const ivaAmt = subtotal * (prod.ivaPercent / 100);
        return {
          productId: prod.id,
          productSku: prod.sku,
          productName: prod.description,
          uom: line.uom || prod.salesUom || prod.uom || 'UND',
          quantity: qty,
          bonusQty: resolved.bonusQty,
          unitPriceUsd: resolved.unitPriceUsd,
          ivaPercent: prod.ivaPercent,
          lineTotalUsd: Number((subtotal + ivaAmt).toFixed(2)),
        } as SalesOrderItem;
      })
      .filter((x): x is SalesOrderItem => x !== null);
  }, [ordLines, productsById, selectedPriceList]);

  const orderTotalUsd = useMemo(
    () => computedOrderItems.reduce((acc, i) => acc + i.lineTotalUsd, 0),
    [computedOrderItems]
  );

  const creditPreview = useMemo(() => {
    if (!selectedOrderClient) return null;
    return checkClientCredit(
      selectedOrderClient,
      clientInvoices,
      orderTotalUsd,
      today,
      ordPayType === 'CONTADO',
      ordOverride && canOverrideCredit
    );
  }, [selectedOrderClient, clientInvoices, orderTotalUsd, today, ordPayType, ordOverride, canOverrideCredit]);

  const openNewOrderModal = () => {
    const firstClient = clients[0];
    setOrdClientId(firstClient?.id || '');
    setOrdListId(firstClient?.priceListId || priceLists[0]?.id || '');
    setOrdMode('PREVENTA');
    setOrdPayType('CONTADO');
    setOrdDeliveryDate(today);
    setOrdOverride(false);
    setOrdNotes('');
    const firstProd = products[0];
    setOrdLines([
      {
        productId: firstProd?.id || '',
        qty: '1',
        uom: firstProd?.salesUom || firstProd?.uom || 'UND',
      },
    ]);
    setOrderModal(true);
  };

  const handleSaveOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid || !selectedOrderClient) {
      onNotify('Selecciona un cliente válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      const code = await createSalesOrderRecord(db, wsId, user, cid, {
        client: selectedOrderClient,
        clientInvoices,
        priceListId: selectedPriceList?.id || '',
        orderMode: ordMode,
        items: computedOrderItems,
        paymentType: ordPayType,
        deliveryDate: ordDeliveryDate,
        notes: ordNotes,
        existingOrdersCount: salesOrders.length,
        role,
        creditOverrideApproved: ordOverride,
      });
      onNotify(`Pedido DSD ${code} registrado.`);
      setOrderModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'No se pudo crear el pedido'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---------- Dispatch Load Creation ----------
  const confirmedOrders = useMemo(
    () => salesOrders.filter((o) => o.status === 'CONFIRMADO'),
    [salesOrders]
  );

  const requestedLoadLines = useMemo<DispatchLoadItem[]>(() => {
    const map: Record<string, DispatchLoadItem> = {};
    for (const o of confirmedOrders) {
      if (!ldOrderIds.includes(o.id)) continue;
      for (const it of o.items || []) {
        const totalQty = Number(it.quantity || 0) + Number(it.bonusQty || 0);
        const key = `${it.productId}::${it.uom}`;
        const prod = productsById[it.productId];
        if (!map[key]) {
          map[key] = {
            productId: it.productId,
            productSku: it.productSku,
            productName: it.productName,
            uom: it.uom,
            loadedQty: totalQty,
            returnedGoodQty: 0,
            damagedQty: 0,
            deliveredQty: totalQty,
            unitWeightKg: Number(prod?.unitWeightKg || 0),
            unitPriceUsd: it.unitPriceUsd,
          };
        } else {
          map[key].loadedQty += totalQty;
          map[key].deliveredQty += totalQty;
        }
      }
    }
    for (const extra of ldExtraLines) {
      const prod = productsById[extra.productId];
      const q = parseFloat(extra.qty) || 0;
      if (!prod || q <= 0) continue;
      const key = `${prod.id}::${extra.uom}`;
      if (!map[key]) {
        map[key] = {
          productId: prod.id,
          productSku: prod.sku,
          productName: prod.description,
          uom: extra.uom,
          loadedQty: q,
          returnedGoodQty: 0,
          damagedQty: 0,
          deliveredQty: q,
          unitWeightKg: Number(prod.unitWeightKg || 0),
          unitPriceUsd: parseFloat(extra.priceUsd) || Number(prod.averageCostUsd * 1.3),
        };
      } else {
        map[key].loadedQty += q;
        map[key].deliveredQty += q;
      }
    }
    return Object.values(map);
  }, [confirmedOrders, ldOrderIds, ldExtraLines, productsById]);

  const loadPreviewKg = useMemo(
    () => calculateLoadWeightKg(requestedLoadLines, productsById),
    [requestedLoadLines, productsById]
  );

  const openLoadModal = () => {
    setLdWhId(warehouses[0]?.id || '');
    setLdType(confirmedOrders.length > 0 ? 'DESPACHO_PREVENTA' : 'AUTOVENTA_LIBRE');
    setLdDriver('');
    setLdSeller('');
    setLdVehicle('Camión DSD');
    setLdPlate('');
    setLdMaxKg('3500');
    setLdNotes('');
    setLdOrderIds(confirmedOrders.map((o) => o.id));
    setLdExtraLines([]);
    setLoadModal(true);
  };

  const handleCreateLoad = async (e: React.FormEvent) => {
    e.preventDefault();
    const wh = warehouses.find((w) => w.id === ldWhId);
    if (!wsId || !cid || !wh) {
      onNotify('Crea o selecciona un almacén origen.', 'error');
      return;
    }
    if (requestedLoadLines.length === 0) {
      onNotify('Selecciona al menos un pedido o línea de autoventa.', 'error');
      return;
    }
    setBusy(true);
    try {
      const selectedOrders = confirmedOrders.filter((o) => ldOrderIds.includes(o.id));
      const code = await createDispatchLoadAtomic(db, wsId, user, cid, {
        sourceWarehouseId: wh.id,
        sourceWarehouseName: wh.name,
        loadType: ldType,
        driverName: ldDriver,
        sellerName: ldSeller,
        vehiclePlate: ldPlate,
        vehicleName: ldVehicle,
        maxCapacityKg: parseFloat(ldMaxKg) || 0,
        selectedOrders,
        requestedLines: requestedLoadLines,
        productsById,
        availableBatches: batches,
        existingLoadsCount: dispatchLoads.length,
        notes: ldNotes,
      });
      onNotify(`Carga ${code} despachada con picking FEFO.`);
      setLoadModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error creando carga de camión'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---------- Settlement ----------
  const selectedSettleLoad = useMemo(
    () => dispatchLoads.find((l) => l.id === selectedSettleLoadId) || dispatchLoads[0] || null,
    [dispatchLoads, selectedSettleLoadId]
  );

  const loadSettlementDraft = (l: DispatchLoad) => {
    setSelectedSettleLoadId(l.id);
    setSettleItems((l.items || []).map((i) => ({ ...i })));
    setSettleCash(String(l.cashCollectedUsd || 0));
    setSettleTransfer(String(l.transferCollectedUsd || 0));
    setSettlePos(String(l.posCollectedUsd || 0));
    setSettleCredit(String(l.creditAssignedUsd || 0));
    setSettleNotes(l.notes || '');
  };

  const activeSettleItems = selectedSettleLoad && settleItems.length > 0 && selectedSettleLoad.id === selectedSettleLoadId
    ? settleItems
    : selectedSettleLoad?.items || [];

  const settlementPreview = useMemo(
    () =>
      calculateDsdSettlement(
        activeSettleItems,
        parseFloat(settleCash) || 0,
        parseFloat(settleTransfer) || 0,
        parseFloat(settlePos) || 0,
        parseFloat(settleCredit) || 0
      ),
    [activeSettleItems, settleCash, settleTransfer, settlePos, settleCredit]
  );

  const handleSettleLoad = async () => {
    if (!wsId || !cid || !selectedSettleLoad) return;
    if (selectedSettleLoad.status === 'LIQUIDADA') {
      onNotify('Esta carga ya está liquidada e inmutable.', 'error');
      return;
    }
    setBusy(true);
    try {
      const creditClient = clients.find((c) => c.id === settleClientId) || null;
      const clientsById = Object.fromEntries(clients.map((c) => [c.id, c]));
      const linkedOrders = salesOrders.filter((o) => (selectedSettleLoad.salesOrderIds || []).includes(o.id));
      await settleDispatchLoadAtomic(db, wsId, user, selectedSettleLoad, {
        settledItems: activeSettleItems,
        linkedOrders,
        clientsById,
        productsById,
        bcvRate,
        cashCollectedUsd: parseFloat(settleCash) || 0,
        transferCollectedUsd: parseFloat(settleTransfer) || 0,
        posCollectedUsd: parseFloat(settlePos) || 0,
        creditAssignedUsd: parseFloat(settleCredit) || 0,
        returnableClient: creditClient,
        returnableSku: settleRetSku || undefined,
        returnableDeliveredQty: parseInt(settleRetOut, 10) || 0,
        returnableCollectedQty: parseInt(settleRetIn, 10) || 0,
        existingAccounts: returnableAccounts,
        existingInvoicesCount: clientInvoices.length,
        notes: settleNotes,
      });
      onNotify(`Ruta ${selectedSettleLoad.loadCode} liquidada exitosamente.`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error liquidando ruta DSD'), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-5">
      <SectionHeader
        title="Distribución y Preventa DSD"
        subtitle="Listas de precios por canal, pedidos con validación de crédito, carga consolidada FEFO por peso y liquidación inmutable."
        actions={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => openPriceListModal()}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
            >
              <Tag className="h-3.5 w-3.5 text-kalpe-primary" /> Lista Precios
            </button>
            <button
              type="button"
              onClick={openNewOrderModal}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Plus className="h-3.5 w-3.5" /> Nuevo Pedido
            </button>
            <button
              type="button"
              onClick={openLoadModal}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Truck className="h-3.5 w-3.5" /> Armar Carga Camión
            </button>
          </div>
        }
      />

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <StatTile label="Listas Activas" value={String(priceLists.filter((p) => p.active).length)} tone="primary" />
        <StatTile label="Pedidos Confirmados" value={String(confirmedOrders.length)} tone="amber" />
        <StatTile
          label="Cargas Abiertas"
          value={String(dispatchLoads.filter((l) => l.status !== 'LIQUIDADA' && l.status !== 'CANCELADA').length)}
          tone="crimson"
        />
        <StatTile
          label="Rutas Liquidadas"
          value={String(dispatchLoads.filter((l) => l.status === 'LIQUIDADA').length)}
          tone="emerald"
        />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'orders', label: 'Preventa / Pedidos', count: salesOrders.length, icon: <ClipboardList className="h-3.5 w-3.5" /> },
          { id: 'loads', label: 'Carga Camión y Mapa', count: dispatchLoads.length, icon: <Truck className="h-3.5 w-3.5" /> },
          { id: 'settlement', label: 'Liquidación de Ruta', icon: <CheckCircle2 className="h-3.5 w-3.5" /> },
          { id: 'lists', label: 'Listas de Precios', count: priceLists.length, icon: <Tag className="h-3.5 w-3.5" /> },
        ]}
      />

      {tab === 'lists' && (
        priceLists.length === 0 ? (
          <EmptyState
            title="Sin listas de precios por canal"
            subtitle="Define tarifas para Mayorista, Detal, Cadenas o Institucional incluyendo promociones de escala (ej. 12+1)."
            action={
              <button
                type="button"
                onClick={() => openPriceListModal()}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                + Crear primera lista
              </button>
            }
          />
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {priceLists.map((pl) => (
              <div key={pl.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-bold">{pl.name}</span>
                      <StatusBadge label={pl.channel} tone="primary" />
                      <StatusBadge label={pl.active ? 'ACTIVA' : 'INACTIVA'} tone={pl.active ? 'emerald' : 'neutral'} />
                    </div>
                    <p className="mt-1 text-kalpe-inkMuted">
                      Moneda: {pl.currency} · {(pl.items || []).length} producto(s) tarifado(s)
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => openPriceListModal(pl)}
                    className="rounded-lg border border-kalpe-border px-2.5 py-1 font-bold hover:border-kalpe-primary"
                  >
                    Editar
                  </button>
                </div>
                <div className="mt-3 space-y-1 border-t border-kalpe-border pt-2">
                  {(pl.items || []).slice(0, 5).map((it, i) => (
                    <div key={i} className="flex justify-between gap-2 text-[11px]">
                      <span className="truncate font-medium">
                        <strong className="font-mono">{it.productSku}</strong> · {it.productName} ({it.salesUom})
                      </span>
                      <span className="shrink-0 font-mono font-bold text-kalpe-emerald">
                        {formatUsd(it.basePriceUsd)}
                        {(it.promoRules || []).length > 0 ? ` · ${it.promoRules.length} promo` : ''}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'orders' && (
        salesOrders.length === 0 ? (
          <EmptyState
            title="Sin pedidos de preventa o autoventa"
            subtitle="Registra pedidos de tus clientes con cálculo automático de bonificaciones y bloqueo de crédito."
            action={
              <button
                type="button"
                onClick={openNewOrderModal}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                + Registrar pedido
              </button>
            }
          />
        ) : (
          <div className="space-y-3">
            {salesOrders.map((o) => (
              <div key={o.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-bold text-kalpe-primary">{o.orderCode}</span>
                      <StatusBadge
                        label={o.orderMode}
                        tone={o.orderMode === 'MARKET_B2B' ? 'amber' : 'primary'}
                      />
                      <StatusBadge
                        label={o.status}
                        tone={
                          o.status === 'ENTREGADO'
                            ? 'emerald'
                            : o.status === 'CANCELADO' || o.status === 'RECHAZADO'
                              ? 'crimson'
                              : 'amber'
                        }
                      />
                      <StatusBadge label={o.paymentType} tone={o.paymentType === 'CREDITO' ? 'amber' : 'emerald'} />
                      {o.creditOverrideApproved && (
                        <StatusBadge label="Excepción Gerencial" tone="crimson" />
                      )}
                    </div>
                    <div className="mt-1 text-sm font-bold">{o.clientName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Zona: {o.routeZone || 'Sin zona'} · Vendedor: {o.sellerName} · Entrega: {o.deliveryDate}
                      {o.sourceMarketOrderId ? ` · Origen Kálpe Market` : ''}
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-base font-extrabold text-kalpe-emerald">
                      {formatUsd(o.totalUsd)}
                    </span>
                    {o.status === 'CONFIRMADO' && (
                      <button
                        type="button"
                        onClick={() =>
                          void updateSalesOrderStatus(db, wsId, o.id, 'CANCELADO')
                            .then(() => onNotify(`Pedido ${o.orderCode} cancelado.`))
                            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                        }
                        className="rounded-lg border border-kalpe-crimson/40 px-2.5 py-1 text-[11px] font-bold text-kalpe-crimson"
                      >
                        Cancelar
                      </button>
                    )}
                  </div>
                </div>
                <div className="mt-2.5 grid gap-1 rounded-xl bg-kalpe-bg/60 p-2.5 text-[11px]">
                  {(o.items || []).map((it, idx) => (
                    <div key={idx} className="flex justify-between gap-2">
                      <span>
                        <strong className="font-mono">{it.productSku}</strong> · {it.productName} ({it.quantity} {it.uom}
                        {it.bonusQty > 0 ? ` + ${it.bonusQty} bonif.` : ''})
                      </span>
                      <span className="font-mono font-bold">{formatUsd(it.lineTotalUsd)}</span>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'loads' && (
        <div className="space-y-4">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
            <div className="mb-2 flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-bold">
                <Route className="h-4 w-4 text-kalpe-primary" />
                Mapa de Clientes y Rutas DSD ({mapPins.length} geocodificados)
              </div>
            </div>
            <InteractiveRouteWebMap
              originLat={company?.latitude || 0}
              originLng={company?.longitude || 0}
              originLabel={company?.shortName || 'Planta / CEDI'}
              points={mapPins}
              heightClass="h-64"
            />
          </div>

          {dispatchLoads.length === 0 ? (
            <EmptyState
              title="Sin cargas de camión creadas"
              subtitle="Agrupa pedidos confirmados o crea un despacho de autoventa controlando capacidad en kg y lotes FEFO."
              action={
                <button
                  type="button"
                  onClick={openLoadModal}
                  className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
                >
                  + Armar carga
                </button>
              }
            />
          ) : (
            <div className="space-y-3">
              {dispatchLoads.map((l) => (
                <div key={l.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-mono font-bold text-kalpe-primary">{l.loadCode}</span>
                        <StatusBadge label={l.loadType} tone="primary" />
                        <StatusBadge
                          label={l.status}
                          tone={l.status === 'LIQUIDADA' ? 'emerald' : l.status === 'CANCELADA' ? 'crimson' : 'amber'}
                        />
                      </div>
                      <div className="mt-1 font-bold">
                        {l.vehicleName} ({l.vehiclePlate}) · Chofer: {l.driverName} · Vendedor: {l.sellerName || '-'}
                      </div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Almacén: {l.sourceWarehouseName} · Peso: {Number(l.totalLoadedKg || 0).toFixed(1)} / {Number(l.maxCapacityKg || 0).toFixed(0)} kg · {(l.items || []).length} línea(s) FEFO
                      </div>
                    </div>
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          printConsolidatedLoadDocument(
                            company,
                            l,
                            salesOrders.filter((o) => (l.salesOrderIds || []).includes(o.id))
                          )
                        }
                        className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary"
                      >
                        <Printer className="h-3.5 w-3.5" /> Picking PDF
                      </button>
                      {l.status !== 'LIQUIDADA' ? (
                        <button
                          type="button"
                          onClick={() => {
                            loadSettlementDraft(l);
                            setTab('settlement');
                          }}
                          className="rounded-lg bg-kalpe-emerald px-3 py-1.5 font-bold text-white"
                        >
                          Ir a Liquidar
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => printDsdSettlementDocument(company, l)}
                          className="flex items-center gap-1 rounded-lg bg-kalpe-emerald-soft px-3 py-1.5 font-bold text-kalpe-emerald"
                        >
                          <Printer className="h-3.5 w-3.5" /> Acta Liquidación
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'settlement' && (
        dispatchLoads.length === 0 ? (
          <EmptyState title="No hay cargas para liquidar" subtitle="Despacha primero una carga de camión en la pestaña anterior." />
        ) : (
          <div className="space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <div className="grid gap-3 md:grid-cols-2">
              <Field label="Seleccionar Carga de Ruta">
                <select
                  value={selectedSettleLoad?.id || ''}
                  onChange={(e) => {
                    const found = dispatchLoads.find((l) => l.id === e.target.value);
                    if (found) loadSettlementDraft(found);
                  }}
                  className={inputCls}
                >
                  {dispatchLoads.map((l) => (
                    <option key={l.id} value={l.id}>
                      {l.loadCode} · {l.driverName} ({l.status})
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Cliente para Crédito / Envases (si aplica)">
                <select value={settleClientId} onChange={(e) => setSettleClientId(e.target.value)} className={inputCls}>
                  <option value="">-- Sin cliente específico --</option>
                  {clients.map((c) => (
                    <option key={c.id} value={c.id}>{c.name}</option>
                  ))}
                </select>
              </Field>
            </div>

            {selectedSettleLoad?.status === 'LIQUIDADA' && (
              <div className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-emerald/40 bg-kalpe-emerald-soft/40 p-3 font-bold text-kalpe-emerald">
                <span className="flex items-center gap-2">
                  <Lock className="h-4 w-4" /> Carga Liquidada e Inmutable el {selectedSettleLoad.settlementDate} por {selectedSettleLoad.settledByName}
                </span>
                <button
                  type="button"
                  onClick={() => printDsdSettlementDocument(company, selectedSettleLoad)}
                  className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-white"
                >
                  <Printer className="h-3.5 w-3.5" /> Imprimir Acta
                </button>
              </div>
            )}

            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-xs">
                <thead>
                  <tr className="border-b border-kalpe-border text-[10px] uppercase text-kalpe-inkMuted">
                    <th className="py-2 pr-2">SKU / Producto</th>
                    <th className="py-2 pr-2">Lote</th>
                    <th className="py-2 pr-2 text-right">Cargado</th>
                    <th className="py-2 pr-2 text-right">Ret. Bueno</th>
                    <th className="py-2 pr-2 text-right">Dañado (Cuarentena)</th>
                    <th className="py-2 pr-2 text-right">Vendido</th>
                    <th className="py-2 text-right">Facturable USD</th>
                  </tr>
                </thead>
                <tbody>
                  {activeSettleItems.map((it, idx) => {
                    const sold = Math.max(0, Number(it.loadedQty) - Number(it.returnedGoodQty) - Number(it.damagedQty));
                    const locked = selectedSettleLoad?.status === 'LIQUIDADA';
                    return (
                      <tr key={idx} className="border-b border-kalpe-border/60">
                        <td className="py-2 pr-2">
                          <span className="font-mono font-bold">{it.productSku}</span> · {it.productName}
                        </td>
                        <td className="py-2 pr-2 font-mono">{it.batchCode || 'GEN'}</td>
                        <td className="py-2 pr-2 text-right font-mono">{it.loadedQty} {it.uom}</td>
                        <td className="py-2 pr-2 text-right">
                          <input
                            type="number"
                            min="0"
                            step="0.01"
                            disabled={locked}
                            value={it.returnedGoodQty}
                            onChange={(e) => {
                              const val = Math.max(0, parseFloat(e.target.value) || 0);
                              setSettleItems((prev) => {
                                const base = prev.length > 0 ? prev : activeSettleItems;
                                return base.map((row, rIdx) => (rIdx === idx ? { ...row, returnedGoodQty: val } : row));
                              });
                            }}
                            className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono"
                          />
                        </td>
                        <td className="py-2 pr-2 text-right">
                          <input
                            type="number"
                            min="0"
                            step="0.01"
                            disabled={locked}
                            value={it.damagedQty}
                            onChange={(e) => {
                              const val = Math.max(0, parseFloat(e.target.value) || 0);
                              setSettleItems((prev) => {
                                const base = prev.length > 0 ? prev : activeSettleItems;
                                return base.map((row, rIdx) => (rIdx === idx ? { ...row, damagedQty: val } : row));
                              });
                            }}
                            className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono"
                          />
                        </td>
                        <td className="py-2 pr-2 text-right font-mono font-bold">{sold.toFixed(2)}</td>
                        <td className="py-2 text-right font-mono font-bold text-kalpe-emerald">
                          {formatUsd(sold * it.unitPriceUsd)}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            <div className="grid gap-3 sm:grid-cols-4">
              <Field label="Efectivo USD">
                <input type="number" step="0.01" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleCash} onChange={(e) => setSettleCash(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Transferencia / Pago Móvil USD">
                <input type="number" step="0.01" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleTransfer} onChange={(e) => setSettleTransfer(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Punto de Venta (POS) USD">
                <input type="number" step="0.01" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settlePos} onChange={(e) => setSettlePos(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Factura a Crédito USD">
                <input type="number" step="0.01" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleCredit} onChange={(e) => setSettleCredit(e.target.value)} className={inputCls} />
              </Field>
            </div>

            <div className="grid gap-3 sm:grid-cols-3">
              <Field label="SKU Envase Retornable (opcional)">
                <input placeholder="Ej: CAJA-24 / BOT-1L" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleRetSku} onChange={(e) => setSettleRetSku(e.target.value.toUpperCase())} className={inputCls} />
              </Field>
              <Field label="Envases Llenos Entregados (ent.)">
                <input type="number" min="0" step="1" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleRetOut} onChange={(e) => setSettleRetOut(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Envases Vacíos Retornados (ent.)">
                <input type="number" min="0" step="1" disabled={selectedSettleLoad?.status === 'LIQUIDADA'} value={settleRetIn} onChange={(e) => setSettleRetIn(e.target.value)} className={inputCls} />
              </Field>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-kalpe-border bg-kalpe-bg/70 p-3">
              <div className="flex flex-wrap gap-4 font-mono">
                <div>Facturable: <strong>{formatUsd(settlementPreview.expectedBillableUsd)}</strong></div>
                <div>Declarado: <strong>{formatUsd(settlementPreview.totalCollectedAndCreditUsd)}</strong></div>
                <div className={settlementPreview.balanced ? 'text-kalpe-emerald' : 'text-kalpe-crimson'}>
                  Diferencia: <strong>{formatUsd(settlementPreview.cashDifferenceUsd)}</strong>
                </div>
              </div>
              {selectedSettleLoad?.status !== 'LIQUIDADA' && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void handleSettleLoad()}
                  className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white disabled:opacity-60"
                >
                  {busy ? 'Liquidando...' : 'Cerrar y Liquidar Ruta'}
                </button>
              )}
            </div>
          </div>
        )
      )}

      {/* Price List Modal */}
      <ModalDialog open={plModal} title={editPl ? 'Editar Lista de Precios' : 'Nueva Lista de Precios'} size="lg" onClose={() => setPlModal(false)}>
        <form onSubmit={handleSavePriceList} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Nombre de Lista *">
              <input required value={plName} onChange={(e) => setPlName(e.target.value)} className={inputCls} placeholder="Ej: Mayorista Q1" />
            </Field>
            <Field label="Canal Comercial">
              <select value={plChannel} onChange={(e) => setPlChannel(e.target.value as SalesChannel)} className={inputCls}>
                {SALES_CHANNELS.map((c) => (
                  <option key={c.code} value={c.code}>{c.label}</option>
                ))}
              </select>
            </Field>
            <Field label="Moneda">
              <select value={plCurrency} onChange={(e) => setPlCurrency(e.target.value as 'USD' | 'VES')} className={inputCls}>
                <option value="USD">USD ($)</option>
                <option value="VES">Bolívares (Bs.)</option>
              </select>
            </Field>
          </div>
          <label className="flex items-center gap-2 font-semibold">
            <input type="checkbox" checked={plActive} onChange={(e) => setPlActive(e.target.checked)} /> Lista activa
          </label>
          <div className="space-y-2 border-t border-kalpe-border pt-2">
            <div className="flex items-center justify-between">
              <span className="font-bold">Productos y Promociones (ej. 12 + 1)</span>
              <button type="button" onClick={addPriceListRow} className="rounded-lg bg-kalpe-primary-soft px-2.5 py-1 font-bold text-kalpe-primary">
                + Producto
              </button>
            </div>
            {plItems.map((it, idx) => (
              <div key={idx} className="space-y-2 rounded-xl border border-kalpe-border p-2.5">
                <div className="grid gap-2 sm:grid-cols-4">
                  <select
                    value={it.productId}
                    onChange={(e) => {
                      const p = productsById[e.target.value];
                      if (!p) return;
                      setPlItems((prev) =>
                        prev.map((row, rIdx) =>
                          rIdx === idx
                            ? { ...row, productId: p.id, productSku: p.sku, productName: p.description, salesUom: p.salesUom || p.uom }
                            : row
                        )
                      );
                    }}
                    className={inputCls}
                  >
                    {products.map((p) => (
                      <option key={p.id} value={p.id}>{p.sku} · {p.description}</option>
                    ))}
                  </select>
                  <input
                    value={it.salesUom}
                    onChange={(e) => setPlItems((prev) => prev.map((r, i) => (i === idx ? { ...r, salesUom: e.target.value.toUpperCase() } : r)))}
                    placeholder="UOM"
                    className={inputCls}
                  />
                  <input
                    type="number"
                    step="0.01"
                    value={it.basePriceUsd}
                    onChange={(e) => setPlItems((prev) => prev.map((r, i) => (i === idx ? { ...r, basePriceUsd: parseFloat(e.target.value) || 0 } : r)))}
                    placeholder="Precio Base"
                    className={inputCls}
                  />
                  <button type="button" onClick={() => addPromoRuleToRow(idx)} className="rounded-lg border border-kalpe-primary px-2 py-1 font-bold text-kalpe-primary">
                    + Escala / Bonif.
                  </button>
                </div>
                {(it.promoRules || []).map((pr: PromoRule, pIdx: number) => (
                  <div key={pIdx} className="grid grid-cols-3 gap-2 rounded-lg bg-kalpe-bg/60 p-2">
                    <Field label="Cant. Mínima">
                      <input
                        type="number"
                        step="1"
                        value={pr.minQty}
                        onChange={(e) =>
                          setPlItems((prev) =>
                            prev.map((r, i) =>
                              i === idx
                                ? { ...r, promoRules: r.promoRules.map((rule, ri) => (ri === pIdx ? { ...rule, minQty: parseFloat(e.target.value) || 0 } : rule)) }
                                : r
                            )
                          )
                        }
                        className={inputCls}
                      />
                    </Field>
                    <Field label="Precio Escala USD">
                      <input
                        type="number"
                        step="0.01"
                        value={pr.unitPriceUsd}
                        onChange={(e) =>
                          setPlItems((prev) =>
                            prev.map((r, i) =>
                              i === idx
                                ? { ...r, promoRules: r.promoRules.map((rule, ri) => (ri === pIdx ? { ...rule, unitPriceUsd: parseFloat(e.target.value) || 0 } : rule)) }
                                : r
                            )
                          )
                        }
                        className={inputCls}
                      />
                    </Field>
                    <Field label="Bonificación (+Und)">
                      <input
                        type="number"
                        step="1"
                        value={pr.bonusQty}
                        onChange={(e) =>
                          setPlItems((prev) =>
                            prev.map((r, i) =>
                              i === idx
                                ? { ...r, promoRules: r.promoRules.map((rule, ri) => (ri === pIdx ? { ...rule, bonusQty: parseFloat(e.target.value) || 0 } : rule)) }
                                : r
                            )
                          )
                        }
                        className={inputCls}
                      />
                    </Field>
                  </div>
                ))}
              </div>
            ))}
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setPlModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Lista</button>
          </div>
        </form>
      </ModalDialog>

      {/* Presale Order Modal */}
      <ModalDialog open={orderModal} title="Nuevo Pedido DSD (Preventa / Autoventa)" size="lg" onClose={() => setOrderModal(false)}>
        <form onSubmit={handleSaveOrder} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente *">
              <select required value={ordClientId} onChange={(e) => setOrdClientId(e.target.value)} className={inputCls}>
                {clients.map((c) => (
                  <option key={c.id} value={c.id}>{c.name} ({c.salesChannel || 'GENERAL'})</option>
                ))}
              </select>
            </Field>
            <Field label="Lista de Precios">
              <select value={ordListId} onChange={(e) => setOrdListId(e.target.value)} className={inputCls}>
                <option value="">Tarifa estándar catálogo</option>
                {priceLists.map((pl) => (
                  <option key={pl.id} value={pl.id}>{pl.name} ({pl.channel})</option>
                ))}
              </select>
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Modalidad">
              <select value={ordMode} onChange={(e) => setOrdMode(e.target.value as 'PREVENTA' | 'AUTOVENTA')} className={inputCls}>
                <option value="PREVENTA">PREVENTA</option>
                <option value="AUTOVENTA">AUTOVENTA</option>
              </select>
            </Field>
            <Field label="Condición Pago">
              <select value={ordPayType} onChange={(e) => setOrdPayType(e.target.value as 'CONTADO' | 'CREDITO')} className={inputCls}>
                <option value="CONTADO">CONTADO</option>
                <option value="CREDITO">CRÉDITO</option>
              </select>
            </Field>
            <Field label="Fecha Entrega">
              <input type="date" value={ordDeliveryDate} onChange={(e) => setOrdDeliveryDate(e.target.value)} className={inputCls} />
            </Field>
          </div>

          {creditPreview && !creditPreview.allowed && (
            <div className="space-y-2 rounded-xl border border-kalpe-crimson/50 bg-kalpe-crimson-soft/40 p-3 text-kalpe-crimson">
              <div className="flex items-center gap-2 font-bold">
                <ShieldAlert className="h-4 w-4 shrink-0" /> {creditPreview.reason}
              </div>
              {canOverrideCredit && (
                <label className="flex items-center gap-2 font-bold text-kalpe-ink">
                  <input type="checkbox" checked={ordOverride} onChange={(e) => setOrdOverride(e.target.checked)} />
                  Autorizar excepción gerencial de crédito (auditable)
                </label>
              )}
            </div>
          )}

          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <span className="font-bold">Líneas del Pedido</span>
              <button
                type="button"
                onClick={() => {
                  const first = products[0];
                  setOrdLines((prev) => [...prev, { productId: first?.id || '', qty: '1', uom: first?.salesUom || first?.uom || 'UND' }]);
                }}
                className="rounded-lg bg-kalpe-primary-soft px-2.5 py-1 font-bold text-kalpe-primary"
              >
                + Línea
              </button>
            </div>
            {ordLines.map((line, idx) => (
              <div key={idx} className="grid gap-2 sm:grid-cols-3">
                <select
                  value={line.productId}
                  onChange={(e) => {
                    const p = productsById[e.target.value];
                    setOrdLines((prev) =>
                      prev.map((row, i) => (i === idx ? { ...row, productId: e.target.value, uom: p?.salesUom || p?.uom || row.uom } : row))
                    );
                  }}
                  className={inputCls}
                >
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>{p.sku} · {p.description}</option>
                  ))}
                </select>
                <input
                  type="number"
                  min="0.01"
                  step="0.01"
                  value={line.qty}
                  onChange={(e) => setOrdLines((prev) => prev.map((r, i) => (i === idx ? { ...r, qty: e.target.value } : r)))}
                  className={inputCls}
                  placeholder="Cantidad"
                />
                <input
                  value={line.uom}
                  onChange={(e) => setOrdLines((prev) => prev.map((r, i) => (i === idx ? { ...r, uom: e.target.value.toUpperCase() } : r)))}
                  className={inputCls}
                  placeholder="UOM"
                />
              </div>
            ))}
          </div>
          <Field label="Observaciones">
            <input value={ordNotes} onChange={(e) => setOrdNotes(e.target.value)} className={inputCls} />
          </Field>
          <div className="flex items-center justify-between border-t border-kalpe-border pt-3">
            <span className="font-mono text-sm font-extrabold text-kalpe-emerald">
              Total c/ IVA: {formatUsd(orderTotalUsd)}
            </span>
            <div className="flex gap-2">
              <button type="button" onClick={() => setOrderModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy || (creditPreview !== null && !creditPreview.allowed)} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk disabled:opacity-50">
                {busy ? 'Guardando...' : 'Confirmar Pedido'}
              </button>
            </div>
          </div>
        </form>
      </ModalDialog>

      {/* Dispatch Load Modal */}
      <ModalDialog open={loadModal} title="Armar Carga Consolidada de Camión DSD" size="lg" onClose={() => setLoadModal(false)}>
        <form onSubmit={handleCreateLoad} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Almacén Origen FEFO *">
              <select required value={ldWhId} onChange={(e) => setLdWhId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>{w.code} · {w.name}</option>
                ))}
              </select>
            </Field>
            <Field label="Tipo de Carga">
              <select value={ldType} onChange={(e) => setLdType(e.target.value as DispatchLoadType)} className={inputCls}>
                <option value="DESPACHO_PREVENTA">Despacho de Preventas</option>
                <option value="AUTOVENTA_LIBRE">Autoventa Libre en Ruta</option>
              </select>
            </Field>
            <Field label="Capacidad Máxima (kg)">
              <input type="number" step="10" value={ldMaxKg} onChange={(e) => setLdMaxKg(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Chofer *"><input required value={ldDriver} onChange={(e) => setLdDriver(e.target.value)} className={inputCls} /></Field>
            <Field label="Vendedor"><input value={ldSeller} onChange={(e) => setLdSeller(e.target.value)} className={inputCls} /></Field>
            <Field label="Vehículo *"><input required value={ldVehicle} onChange={(e) => setLdVehicle(e.target.value)} className={inputCls} /></Field>
            <Field label="Placa *"><input required value={ldPlate} onChange={(e) => setLdPlate(e.target.value.toUpperCase())} className={inputCls} /></Field>
          </div>

          {confirmedOrders.length > 0 && (
            <div className="space-y-1.5 rounded-xl border border-kalpe-border p-3">
              <div className="font-bold">Pedidos Confirmados para Consolidar ({confirmedOrders.length})</div>
              {confirmedOrders.map((o) => {
                const checked = ldOrderIds.includes(o.id);
                return (
                  <label key={o.id} className="flex items-center justify-between gap-2 rounded-lg bg-kalpe-bg/60 px-2.5 py-1.5">
                    <span className="flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={(e) =>
                          setLdOrderIds((prev) => (e.target.checked ? [...prev, o.id] : prev.filter((id) => id !== o.id)))
                        }
                      />
                      <strong className="font-mono">{o.orderCode}</strong> · {o.clientName}
                    </span>
                    <span className="font-mono font-bold text-kalpe-emerald">{formatUsd(o.totalUsd)}</span>
                  </label>
                );
              })}
            </div>
          )}

          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <span className="font-bold">Líneas Adicionales / Autoventa</span>
              <button
                type="button"
                onClick={() => {
                  const first = products[0];
                  setLdExtraLines((prev) => [
                    ...prev,
                    { productId: first?.id || '', qty: '1', uom: first?.salesUom || first?.uom || 'UND', priceUsd: String(Number((first?.averageCostUsd || 0) * 1.3).toFixed(2)) },
                  ]);
                }}
                className="rounded-lg bg-kalpe-primary-soft px-2.5 py-1 font-bold text-kalpe-primary"
              >
                + Producto Autoventa
              </button>
            </div>
            {ldExtraLines.map((ex, idx) => (
              <div key={idx} className="grid gap-2 sm:grid-cols-4">
                <select
                  value={ex.productId}
                  onChange={(e) => {
                    const p = productsById[e.target.value];
                    setLdExtraLines((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, productId: e.target.value, uom: p?.salesUom || p?.uom || r.uom } : r))
                    );
                  }}
                  className={inputCls}
                >
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>{p.sku} · {p.description}</option>
                  ))}
                </select>
                <input type="number" step="0.01" value={ex.qty} onChange={(e) => setLdExtraLines((p) => p.map((r, i) => (i === idx ? { ...r, qty: e.target.value } : r)))} className={inputCls} placeholder="Cant." />
                <input value={ex.uom} onChange={(e) => setLdExtraLines((p) => p.map((r, i) => (i === idx ? { ...r, uom: e.target.value.toUpperCase() } : r)))} className={inputCls} placeholder="UOM" />
                <input type="number" step="0.01" value={ex.priceUsd} onChange={(e) => setLdExtraLines((p) => p.map((r, i) => (i === idx ? { ...r, priceUsd: e.target.value } : r)))} className={inputCls} placeholder="Precio USD" />
              </div>
            ))}
          </div>

          <div className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/70 p-3">
            <span className={`font-mono font-bold ${loadPreviewKg > (parseFloat(ldMaxKg) || 999999) ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>
              {loadPreviewKg > (parseFloat(ldMaxKg) || 999999) && <AlertTriangle className="mr-1 inline h-4 w-4" />}
              Peso Total Carga: {loadPreviewKg.toFixed(1)} kg / {parseFloat(ldMaxKg) || 0} kg
            </span>
            <div className="flex gap-2">
              <button type="button" onClick={() => setLoadModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy || requestedLoadLines.length === 0} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk disabled:opacity-50">
                {busy ? 'Despachando...' : 'Despachar Carga FEFO'}
              </button>
            </div>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
