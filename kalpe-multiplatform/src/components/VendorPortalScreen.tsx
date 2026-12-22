import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  collection,
  doc,
  getDoc,
  onSnapshot,
  query,
  where,
  type Firestore,
  type Unsubscribe,
} from 'firebase/firestore';
import * as XLSX from 'xlsx';
import {
  AlertTriangle,
  ArrowLeft,
  Building2,
  CheckCircle2,
  Edit3,
  ExternalLink,
  FileSpreadsheet,
  HelpCircle,
  Link2,
  MapPin,
  Package,
  Plus,
  Search,
  Send,
  ShieldCheck,
  Store,
  ThumbsDown,
  ThumbsUp,
  Trash2,
  Truck,
} from 'lucide-react';
import type {
  MarketConnection,
  MarketListing,
  MarketOrder,
  MarketRfq,
  MarketVendor,
  SharedWorkspace,
} from '../lib/types';
import {
  deleteMarketListing,
  publishMarketListing,
  rateMarketOrderPaymentByVendor,
  registerMarketVendor,
  respondMarketConnection,
  submitMarketRfqQuote,
  updateMarketListing,
  updateMarketOrderStatus,
  updateMarketVendorProfile,
} from '../lib/erpService';
import { convertMarketOrderToDsdOrder } from '../services/distributionService';
import { resolveEnabledModules } from '../types/industrial';
import { formatUsd, getCurrentBrowserPosition, normalizeSearch, todayIso } from '../lib/formatters';
import { formatFirestoreError } from '../lib/permissions';
import { EmptyState, Field, ModalDialog, StatusBadge, inputCls } from './UiPrimitives';
import { LocationPinPickerModal } from './tools/InteractiveMapComponents';

interface VendorPortalScreenProps {
  db: Firestore;
  user: User;
  availableWorkspaces: SharedWorkspace[];
  onBack: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const DEFAULT_CATEGORIES = [
  'Materiales e Insumos',
  'Químicos y Desinfección',
  'EPP y Uniformes',
  'Maquinaria y Repuestos',
  'Papelería y Oficina',
  'Servicios Especiales',
];

export const VendorPortalScreen: React.FC<VendorPortalScreenProps> = ({
  db,
  user,
  availableWorkspaces,
  onBack,
  onNotify,
}) => {
  const [myVendors, setMyVendors] = useState<MarketVendor[]>([]);
  const [activeVendorId, setActiveVendorId] = useState<string>('');
  const [myListings, setMyListings] = useState<MarketListing[]>([]);
  const [vendorRfqs, setVendorRfqs] = useState<MarketRfq[]>([]);
  const [vendorOrders, setVendorOrders] = useState<MarketOrder[]>([]);
  const [vendorConnections, setVendorConnections] = useState<MarketConnection[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [tab, setTab] = useState<'catalog' | 'rfqs' | 'orders' | 'vip' | 'profile'>('catalog');
  const [creatingNew, setCreatingNew] = useState(false);
  const [search, setSearch] = useState('');

  // Listing dialog
  const [listingModal, setListingModal] = useState(false);
  const [editingListing, setEditingListing] = useState<MarketListing | null>(null);
  const [lType, setLType] = useState<MarketListing['itemType']>('PRODUCTO');
  const [lSku, setLSku] = useState('');
  const [lTitle, setLTitle] = useState('');
  const [lDesc, setLDesc] = useState('');
  const [lCat, setLCat] = useState('Materiales e Insumos');
  const [lUom, setLUom] = useState('UND');
  const [lMode, setLMode] = useState<MarketListing['priceMode']>('PRECIO_FIJO');
  const [lPrice, setLPrice] = useState('0');
  const [lIva, setLIva] = useState(true);
  const [lMinQty, setLMinQty] = useState('1');
  const [lAvail, setLAvail] = useState<MarketListing['availability']>('EN_STOCK');
  const [lValidUntil, setLValidUntil] = useState('');
  const [lSalesUom, setLSalesUom] = useState('');
  const [lTiersText, setLTiersText] = useState('');
  const [lReqReturnable, setLReqReturnable] = useState(false);
  const [lReturnableSku, setLReturnableSku] = useState('');
  const [lActive, setLActive] = useState(true);
  const [confirmDeleteListing, setConfirmDeleteListing] = useState<MarketListing | null>(null);
  const [helpTipsOpen, setHelpTipsOpen] = useState(false);

  // RFQ Quote dialog
  const [quotingRfq, setQuotingRfq] = useState<MarketRfq | null>(null);
  const [rfqPrices, setRfqPrices] = useState<Record<number, string>>({});
  const [rfqIvaFlags, setRfqIvaFlags] = useState<Record<number, boolean>>({});
  const [rfqFreight, setRfqFreight] = useState('0');
  const [rfqDays, setRfqDays] = useState('2');
  const [rfqTerms, setRfqTerms] = useState('Contado');
  const [rfqValid, setRfqValid] = useState(todayIso());
  const [rfqNotes, setRfqNotes] = useState('');

  // VIP Config dialog (with per-SKU customPrices)
  const [vipConn, setVipConn] = useState<MarketConnection | null>(null);
  const [vipStatus, setVipStatus] = useState<'VIP_APROBADO' | 'CONECTADO' | 'BLOQUEADO'>('VIP_APROBADO');
  const [vipDiscount, setVipDiscount] = useState('5');
  const [vipCreditDays, setVipCreditDays] = useState('15');
  const [vipCustomPrices, setVipCustomPrices] = useState<Record<string, string>>({});

  // Invoice Order dialog
  const [invoicingOrder, setInvoicingOrder] = useState<MarketOrder | null>(null);
  const [invNum, setInvNum] = useState('');
  const [ctrlNum, setCtrlNum] = useState('');

  const activeVendor = useMemo(
    () => myVendors.find((v) => v.id === activeVendorId) || myVendors[0] || null,
    [myVendors, activeVendorId]
  );

  const linkedDsdWorkspace = useMemo(() => {
    const linkedId = (activeVendor?.linkedWorkspaceId || '').trim();
    if (!linkedId) return null;
    const ws = availableWorkspaces.find((w) => w.id === linkedId) || null;
    if (!ws) return null;
    return resolveEnabledModules(null, ws).has('DISTRIBUCION_DSD') ? ws : null;
  }, [activeVendor, availableWorkspaces]);

  // Live Firestore subscriptions scoped to ownerUid (Open + Direct Invited + Awarded RFQs)
  useEffect(() => {
    const unsubs: Unsubscribe[] = [];
    setLoading(true);

    unsubs.push(
      onSnapshot(
        query(collection(db, 'market_vendors'), where('ownerUid', '==', user.uid)),
        (snap) => {
          const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketVendor, 'id'>) }));
          setMyVendors(list);
          setLoading(false);
        },
        () => setLoading(false)
      )
    );

    unsubs.push(
      onSnapshot(
        query(collection(db, 'market_orders'), where('vendorOwnerUid', '==', user.uid)),
        (snap) => setVendorOrders(snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketOrder, 'id'>) }))),
        () => {}
      )
    );

    unsubs.push(
      onSnapshot(
        query(collection(db, 'market_connections'), where('vendorOwnerUid', '==', user.uid)),
        (snap) => setVendorConnections(snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketConnection, 'id'>) }))),
        () => {}
      )
    );

    let openList: MarketRfq[] = [];
    let invitedList: MarketRfq[] = [];
    const mergeRfqs = () => {
      const map = new Map<string, MarketRfq>();
      for (const r of invitedList) map.set(r.id, r);
      for (const r of openList) map.set(r.id, r);
      setVendorRfqs(Array.from(map.values()));
    };

    unsubs.push(
      onSnapshot(
        query(collection(db, 'market_rfqs'), where('isOpenMarket', '==', true), where('status', '==', 'ABIERTA')),
        (snap) => {
          openList = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketRfq, 'id'>) }));
          mergeRfqs();
        },
        () => {}
      )
    );

    unsubs.push(
      onSnapshot(
        query(collection(db, 'market_rfqs'), where('invitedVendorOwnerUids', 'array-contains', user.uid)),
        (snap) => {
          invitedList = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketRfq, 'id'>) }));
          mergeRfqs();
        },
        () => {}
      )
    );

    return () => unsubs.forEach((u) => u());
  }, [db, user.uid]);

  useEffect(() => {
    if (!activeVendor) {
      setMyListings([]);
      return;
    }
    const u = onSnapshot(
      query(collection(db, 'market_listings'), where('vendorId', '==', activeVendor.id)),
      (snap) => setMyListings(snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketListing, 'id'>) }))),
      () => {}
    );
    return () => u();
  }, [db, activeVendor]);

  const scopedOrders = useMemo(
    () => (activeVendor ? vendorOrders.filter((o) => !o.vendorId || o.vendorId === activeVendor.id) : vendorOrders),
    [vendorOrders, activeVendor]
  );

  const scopedConnections = useMemo(
    () => (activeVendor ? vendorConnections.filter((c) => !c.vendorId || c.vendorId === activeVendor.id) : vendorConnections),
    [vendorConnections, activeVendor]
  );

  const openListingEditor = (item: MarketListing | null) => {
    setEditingListing(item);
    setLType(item?.itemType || 'PRODUCTO');
    setLSku(item?.sku || '');
    setLTitle(item?.title || '');
    setLDesc(item?.description || '');
    setLCat(item?.category || activeVendor?.categories?.[0] || 'Materiales e Insumos');
    setLUom(item?.uom || 'UND');
    setLMode(item?.priceMode || 'PRECIO_FIJO');
    setLPrice(String(item?.publicPriceUsd ?? 0));
    setLIva(item?.includesIva ?? true);
    setLMinQty(String(item?.minQty ?? 1));
    setLAvail(item?.availability || 'EN_STOCK');
    setLValidUntil(item?.priceValidUntil || '');
    setLSalesUom(item?.salesUom || '');
    setLTiersText(
      Array.isArray(item?.tierPricing)
        ? item!.tierPricing!.map((t) => `${t.minQty}:${t.unitPriceUsd}`).join(', ')
        : ''
    );
    setLReqReturnable(Boolean(item?.requiresReturnableContainer));
    setLReturnableSku(item?.returnableContainerSku || '');
    setLActive(item?.active ?? true);
    setListingModal(true);
  };

  const handleSaveListing = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeVendor) return;
    setBusy(true);
    try {
      const parsedTiers = lTiersText
        .split(/[,;]/)
        .map((chunk) => {
          const [mq, up] = chunk.split(':').map((s) => Number(s.trim()));
          return mq >= 1 && up > 0 ? { minQty: mq, unitPriceUsd: up } : null;
        })
        .filter((x): x is { minQty: number; unitPriceUsd: number } => Boolean(x));

      const payload = {
        itemType: lType,
        sku: lSku,
        title: lTitle,
        description: lDesc,
        category: lCat,
        uom: lUom,
        priceMode: lMode,
        publicPriceUsd: parseFloat(lPrice) || 0,
        includesIva: lIva,
        minQty: parseFloat(lMinQty) || 1,
        availability: lAvail,
        priceValidUntil: lValidUntil,
        salesUom: lSalesUom,
        tierPricing: parsedTiers,
        requiresReturnableContainer: lReqReturnable,
        returnableContainerSku: lReturnableSku,
        active: lActive,
      };
      if (editingListing) {
        await updateMarketListing(db, activeVendor, editingListing.id, payload);
        onNotify('Publicación actualizada en Kálpe Market.');
      } else {
        await publishMarketListing(db, user, activeVendor, payload);
        onNotify('Publicación creada en Kálpe Market.');
      }
      setListingModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando ítem', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleImportListingsFile = async (file: File) => {
    if (!activeVendor) return;
    setBusy(true);
    try {
      const buf = await file.arrayBuffer();
      const wb = XLSX.read(buf);
      const sheet = wb.Sheets[wb.SheetNames[0]];
      const rows = XLSX.utils.sheet_to_json<Record<string, unknown>>(sheet);
      let count = 0;
      for (const r of rows) {
        const sku = String(r.SKU ?? r.sku ?? r.Codigo ?? r.CODIGO ?? '').trim();
        const title = String(r.Titulo ?? r.TITULO ?? r.Descripcion ?? r.DESCRIPCION ?? r.Producto ?? '').trim();
        if (!sku && !title) continue;
        const price = Number(r.Precio ?? r.PRECIO ?? r.PrecioUsd ?? r.UnitPrice ?? 0) || 0;
        const uom = String(r.UOM ?? r.Unidad ?? r.UNIDAD ?? 'UND').trim();
        const cat = String(r.Categoria ?? r.CATEGORIA ?? activeVendor.categories?.[0] ?? 'Materiales e Insumos').trim();
        await publishMarketListing(db, user, activeVendor, {
          itemType: 'PRODUCTO',
          sku: sku || `MK-${count + 1}`,
          title: title || sku,
          description: String(r.Detalle ?? r.Notas ?? '').trim(),
          category: cat,
          uom,
          priceMode: price > 0 ? 'PRECIO_FIJO' : 'SOLO_COTIZAR',
          publicPriceUsd: price,
          includesIva: true,
          minQty: Number(r.Minimo ?? 1) || 1,
          availability: 'EN_STOCK',
        });
        count += 1;
      }
      onNotify(`Importados ${count} ítem(s) al catálogo del Portal Proveedor.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error leyendo archivo Excel/CSV', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openRfqQuoter = async (rfq: MarketRfq) => {
    if (!activeVendor) return;
    const initPrices: Record<number, string> = {};
    const initIva: Record<number, boolean> = {};
    (rfq.items || []).forEach((_, idx) => {
      initPrices[idx] = '0';
      initIva[idx] = false;
    });
    setRfqFreight(String(activeVendor.fixedFreightUsd || 0));
    setRfqDays('2');
    setRfqTerms(activeVendor.paymentTerms || 'Contado');
    setRfqValid(todayIso());
    setRfqNotes('');
    // Pre-load previous quote if vendor already submitted one
    try {
      const prevSnap = await getDoc(doc(db, 'market_rfqs', rfq.id, 'quotes', activeVendor.id));
      if (prevSnap.exists()) {
        const prev = prevSnap.data();
        const prevItems = Array.isArray(prev.items) ? prev.items : [];
        prevItems.forEach((pi: { unitPriceUsd?: number; includesIva?: boolean }, idx: number) => {
          initPrices[idx] = String(pi.unitPriceUsd ?? 0);
          initIva[idx] = Boolean(pi.includesIva);
        });
        setRfqFreight(String(prev.freightUsd ?? 0));
        setRfqDays(String(prev.deliveryDays ?? 2));
        setRfqTerms(String(prev.paymentTerms || activeVendor.paymentTerms || 'Contado'));
        setRfqValid(String(prev.validUntil || todayIso()));
        setRfqNotes(String(prev.notes || ''));
      }
    } catch {
      // No prior quote
    }
    setRfqPrices(initPrices);
    setRfqIvaFlags(initIva);
    setQuotingRfq(rfq);
  };

  const rfqPreviewTotals = useMemo(() => {
    if (!quotingRfq) return { subtotal: 0, iva: 0, freight: 0, total: 0 };
    let subtotal = 0;
    let iva = 0;
    (quotingRfq.items || []).forEach((it, idx) => {
      const qty = Number(it.quantity || 1) || 1;
      const up = Math.max(0, parseFloat(rfqPrices[idx] || '0') || 0);
      const line = qty * up;
      if (rfqIvaFlags[idx]) {
        const base = line / 1.16;
        subtotal += base;
        iva += line - base;
      } else {
        subtotal += line;
        iva += line * 0.16;
      }
    });
    const freight = Math.max(0, parseFloat(rfqFreight) || 0);
    return {
      subtotal: Number(subtotal.toFixed(2)),
      iva: Number(iva.toFixed(2)),
      freight: Number(freight.toFixed(2)),
      total: Number((subtotal + iva + freight).toFixed(2)),
    };
  }, [quotingRfq, rfqPrices, rfqIvaFlags, rfqFreight]);

  const handleSubmitRfqQuote = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!quotingRfq || !activeVendor) return;
    setBusy(true);
    try {
      const items = (quotingRfq.items || []).map((it, idx) => ({
        sku: String(it.sku || `ITEM-${idx + 1}`),
        description: String(it.description || 'Ítem solicitado'),
        uom: String(it.uom || 'UND'),
        quantity: Number(it.quantity || 1) || 1,
        unitPriceUsd: Math.max(0, parseFloat(rfqPrices[idx] || '0') || 0),
        includesIva: Boolean(rfqIvaFlags[idx]),
      }));
      await submitMarketRfqQuote(db, user, quotingRfq, activeVendor, {
        items,
        freightUsd: parseFloat(rfqFreight) || 0,
        deliveryDays: parseInt(rfqDays, 10) || 1,
        paymentTerms: rfqTerms,
        validUntil: rfqValid,
        notes: rfqNotes,
      });
      onNotify('Cotización a ciegas guardada y enviada al comprador.');
      setQuotingRfq(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error enviando cotización', 'error');
    } finally {
      setBusy(false);
    }
  };

  const filteredListings = useMemo(() => {
    const q = normalizeSearch(search);
    return myListings.filter(
      (l) => !q || normalizeSearch(`${l.sku} ${l.title} ${l.category} ${l.description}`).includes(q)
    );
  }, [myListings, search]);

  return (
    <div className="safe-top safe-bottom min-h-screen bg-kalpe-bg text-kalpe-ink">
      <header className="sticky top-0 z-20 border-b border-kalpe-border bg-kalpe-surface/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3.5 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={onBack}
              className="flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-ink hover:border-kalpe-primary"
              aria-label="Volver al Hub"
            >
              <ArrowLeft className="h-4 w-4" />
            </button>
            <div>
              <h1 className="text-base font-extrabold">Portal de Proveedores — Kálpe Market B2B</h1>
              <p className="text-xs text-kalpe-inkMuted">
                Perfil comercial gratuito independiente · {user.email}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setHelpTipsOpen(true)}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 text-xs font-bold text-kalpe-primary"
            >
              <HelpCircle className="h-4 w-4" />
              <span className="hidden sm:inline">Guía Proveedor</span>
            </button>
            {activeVendor && !creatingNew && (
              <button
                type="button"
                onClick={() => setCreatingNew(true)}
                className="rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3 py-2 text-xs font-bold text-kalpe-primary"
              >
                + Otra Razón Social
              </button>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl space-y-5 p-4 sm:p-6">
        {loading ? (
          <div className="h-40 animate-pulse rounded-2xl border border-kalpe-border bg-kalpe-surface" />
        ) : !activeVendor || creatingNew ? (
          <VendorProfileEditor
            user={user}
            availableWorkspaces={availableWorkspaces}
            canCancel={Boolean(activeVendor)}
            busy={busy}
            onCancel={() => setCreatingNew(false)}
            onSave={async (form) => {
              setBusy(true);
              try {
                const id = await registerMarketVendor(db, user, form);
                setActiveVendorId(id);
                setCreatingNew(false);
                setTab('catalog');
                onNotify('Perfil gratuito de Proveedor B2B activado en Kálpe Market.');
              } catch (err) {
                onNotify(err instanceof Error ? err.message : 'Error creando perfil de proveedor', 'error');
              } finally {
                setBusy(false);
              }
            }}
          />
        ) : (
          <>
            {/* Hero Summary */}
            <div className="rounded-2xl border border-kalpe-border bg-gradient-to-br from-slate-900 via-[#152942] to-[#1D3B5E] p-5 text-white shadow-xl">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="flex items-center gap-3">
                  <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white/10">
                    <Store className="h-6 w-6 text-cyan-300" />
                  </div>
                  <div>
                    <div className="flex items-center gap-2">
                      <h2 className="text-lg font-extrabold">{activeVendor.companyName}</h2>
                      {activeVendor.verifiedStatus === 'VERIFICADO' && (
                        <ShieldCheck className="h-4 w-4 text-emerald-400" />
                      )}
                    </div>
                    <div className="font-mono text-xs text-slate-300">
                      {activeVendor.rif} · {activeVendor.vendorType} · {activeVendor.coverageZones.join(', ')}
                    </div>
                  </div>
                </div>
                <div className="flex flex-wrap gap-2 text-[11px] font-bold">
                  <span className="rounded-full bg-white/15 px-3 py-1">Trust {activeVendor.trustScore}/1000</span>
                  <span className="rounded-full bg-white/15 px-3 py-1">{myListings.length} ítem(s)</span>
                  <span className="rounded-full bg-emerald-500/25 px-3 py-1 text-emerald-200">
                    {activeVendor.onTimeRatePercent}% puntualidad
                  </span>
                  <span className="rounded-full bg-cyan-500/25 px-3 py-1 text-cyan-200">
                    Plan {activeVendor.planTier}
                  </span>
                </div>
              </div>

              {myVendors.length > 1 && (
                <div className="mt-4 flex flex-wrap gap-2">
                  {myVendors.map((v) => (
                    <button
                      key={v.id}
                      type="button"
                      onClick={() => setActiveVendorId(v.id)}
                      className={`rounded-xl px-3 py-1.5 text-xs font-bold ${
                        v.id === activeVendor.id
                          ? 'bg-white text-slate-900'
                          : 'bg-white/10 text-slate-200 hover:bg-white/20'
                      }`}
                    >
                      {v.companyName}
                    </button>
                  ))}
                </div>
              )}
            </div>

            {/* Navigation Tabs */}
            <div className="flex flex-wrap gap-2">
              {[
                { id: 'catalog', label: `Mi Catálogo (${myListings.length})` },
                { id: 'rfqs', label: `Solicitudes RFQ (${vendorRfqs.length})` },
                { id: 'orders', label: `Pedidos B2B (${scopedOrders.length})` },
                { id: 'vip', label: `Clientes VIP (${scopedConnections.length})` },
                { id: 'profile', label: 'Perfil Comercial' },
              ].map((t) => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setTab(t.id as typeof tab)}
                  className={`rounded-xl px-4 py-2 text-xs font-bold transition ${
                    tab === t.id
                      ? 'bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:text-kalpe-ink'
                  }`}
                >
                  {t.label}
                </button>
              ))}
            </div>

            {tab === 'catalog' && (
              <div className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="relative min-w-[240px] flex-1">
                    <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-kalpe-inkMuted" />
                    <input
                      value={search}
                      onChange={(e) => setSearch(e.target.value)}
                      placeholder="Buscar por SKU, título o categoría..."
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surface py-2.5 pl-10 pr-4 text-xs outline-none focus:border-kalpe-primary"
                    />
                  </div>
                  <div className="flex gap-2">
                    <label className="flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2.5 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary">
                      <FileSpreadsheet className="h-4 w-4 text-kalpe-emerald" />
                      Importar Excel/CSV
                      <input
                        type="file"
                        accept=".xlsx,.xls,.csv"
                        className="hidden"
                        onChange={(e) => e.target.files?.[0] && void handleImportListingsFile(e.target.files[0])}
                      />
                    </label>
                    <button
                      type="button"
                      onClick={() => openListingEditor(null)}
                      className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2.5 text-xs font-bold text-kalpe-primaryInk"
                    >
                      <Plus className="h-4 w-4" /> Publicar Ítem
                    </button>
                  </div>
                </div>

                {filteredListings.length === 0 ? (
                  <EmptyState
                    title="Aún no tienes ítems publicados"
                    subtitle="Publica productos, servicios o maquinaria manualmente o carga tu lista de precios en Excel/CSV."
                  />
                ) : (
                  <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                    {filteredListings.map((l) => {
                      const updatedMs =
                        typeof (l.updatedAt as { toMillis?: () => number } | undefined)?.toMillis === 'function'
                          ? (l.updatedAt as { toMillis: () => number }).toMillis()
                          : 0;
                      const isStale15d = updatedMs > 0 && Date.now() - updatedMs > 15 * 86400 * 1000;
                      return (
                        <div key={l.id} className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                          <div>
                            <div className="flex items-start justify-between gap-2">
                              <div className="flex flex-wrap items-center gap-1.5">
                                <span className="font-mono font-bold text-kalpe-primary">{l.sku}</span>
                                {l.linkedProductId && (
                                  <span className="inline-flex items-center gap-0.5 rounded-full bg-kalpe-primary-soft px-2 py-0.5 text-[10px] font-bold text-kalpe-primary">
                                    <Link2 className="h-2.5 w-2.5" /> Vinculado ERP
                                  </span>
                                )}
                              </div>
                              <div className="flex gap-1">
                                <button
                                  type="button"
                                  onClick={() => openListingEditor(l)}
                                  className="rounded-lg p-1.5 text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
                                  aria-label="Editar publicación"
                                >
                                  <Edit3 className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  type="button"
                                  onClick={() => setConfirmDeleteListing(l)}
                                  className="rounded-lg p-1.5 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                                  aria-label="Eliminar publicación"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            </div>
                            <div className="mt-1 text-sm font-bold">{l.title}</div>
                            <div className="text-[11px] text-kalpe-inkMuted">
                              {l.category} · {l.itemType}
                            </div>
                            {l.description && <p className="mt-1.5 text-[11px] text-kalpe-inkMuted">{l.description}</p>}
                            {(l.salesUom || (l.tierPricing && l.tierPricing.length > 0) || l.requiresReturnableContainer) && (
                              <div className="mt-2 flex flex-wrap gap-1">
                                {l.salesUom && <StatusBadge label={`Venta ${l.salesUom}`} tone="primary" />}
                                {l.tierPricing && l.tierPricing.length > 0 && (
                                  <StatusBadge label={`${l.tierPricing.length} escala(s)`} tone="emerald" />
                                )}
                                {l.requiresReturnableContainer && (
                                  <StatusBadge label={`Envase ${l.returnableContainerSku || 'Retornable'}`} tone="amber" />
                                )}
                              </div>
                            )}
                            {isStale15d && (
                              <div className="mt-2 inline-flex items-center gap-1 rounded-lg bg-kalpe-amber-soft px-2 py-1 text-[10px] font-bold text-kalpe-amber">
                                <AlertTriangle className="h-3 w-3" /> Precio &gt; 15 días — Actualizar
                              </div>
                            )}
                          </div>
                          <div className="mt-3 flex items-center justify-between border-t border-kalpe-border pt-2.5">
                            <div>
                              <div className="font-mono text-sm font-extrabold text-kalpe-emerald">
                                {l.priceMode === 'SOLO_COTIZAR' ? 'Solo Cotizar' : `${formatUsd(l.publicPriceUsd)} / ${l.uom}`}
                              </div>
                              <div className="text-[10px] text-kalpe-inkMuted">
                                Mínimo: {l.minQty || 1} {l.uom}
                                {l.priceValidUntil ? ` · Vigente hasta ${l.priceValidUntil}` : ''}
                              </div>
                            </div>
                            <StatusBadge
                              label={l.active === false ? 'PAUSADO' : l.availability}
                              tone={l.active === false ? 'crimson' : l.availability === 'EN_STOCK' ? 'emerald' : 'amber'}
                            />
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            )}

            {tab === 'rfqs' && (
              vendorRfqs.length === 0 ? (
                <EmptyState title="No hay licitaciones RFQ abiertas" subtitle="Cuando empresas publiquen solicitudes abiertas o te inviten directamente aparecerán aquí para que cotices." />
              ) : (
                <div className="space-y-3">
                  {vendorRfqs.map((rfq) => {
                    const isDirect = Boolean(rfq.invitedVendorOwnerUids?.includes(user.uid));
                    const isWon = rfq.status === 'ADJUDICADA' && rfq.awardedVendorId === activeVendor.id;
                    return (
                      <div key={rfq.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-mono font-bold text-kalpe-primary">{rfq.rfqCode || rfq.id}</span>
                            <StatusBadge label={rfq.category || 'GENERAL'} tone="primary" />
                            {isDirect && <StatusBadge label="Invitación Directa" tone="amber" />}
                            {isWon && <StatusBadge label="Ganada / Adjudicada" tone="emerald" />}
                          </div>
                          <div className="mt-1 text-sm font-bold">{rfq.title}</div>
                          <div className="text-[11px] text-kalpe-inkMuted">
                            {rfq.buyerName} · Zona: {rfq.deliveryZone || 'Por definir'} · Requerida: {rfq.requiredDate || 'Pronto'} · {rfq.items?.length || 0} ítem(s)
                          </div>
                        </div>
                        <button
                          type="button"
                          disabled={rfq.status === 'ADJUDICADA' || rfq.status === 'CERRADA'}
                          onClick={() => void openRfqQuoter(rfq)}
                          className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
                        >
                          <Send className="h-3.5 w-3.5" />
                          {isWon ? 'Adjudicada' : 'Cotizar / Editar Oferta'}
                        </button>
                      </div>
                    );
                  })}
                </div>
              )
            )}

            {tab === 'orders' && (
              scopedOrders.length === 0 ? (
                <EmptyState title="Sin pedidos B2B recibidos" subtitle="Los pedidos directos desde Kálpe Market para esta razón social aparecerán aquí." />
              ) : (
                <div className="space-y-3">
                  {scopedOrders.map((o) => {
                    const mapHref =
                      o.deliveryMapsUrl ||
                      (o.deliveryAddress
                        ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(o.deliveryAddress)}`
                        : '');
                    return (
                      <div key={o.id} className="space-y-2.5 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                        <div className="flex flex-col justify-between gap-3 lg:flex-row lg:items-center">
                          <div>
                            <div className="flex flex-wrap items-center gap-2">
                              <span className="font-mono font-bold text-kalpe-primary">{o.orderCode || o.id}</span>
                              <StatusBadge label={o.status || 'ENVIADA'} tone={o.status === 'ENTREGADA' || o.status === 'FACTURADA' ? 'emerald' : 'amber'} />
                              {o.vendorInvoiceNumber && (
                                <StatusBadge label={`Fac. ${o.vendorInvoiceNumber}`} tone="primary" />
                              )}
                            </div>
                            <div className="mt-1 font-bold">{o.buyerName}</div>
                            <div className="text-[11px] text-kalpe-inkMuted">{o.deliveryAddress} · {o.paymentTerms}</div>
                          </div>
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="mr-1 font-mono text-sm font-extrabold text-kalpe-emerald">
                              {formatUsd(o.totalUsd || 0)}
                            </span>
                            {mapHref && (
                              <a
                                href={mapHref}
                                target="_blank"
                                rel="noreferrer"
                                className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold text-kalpe-ink hover:border-kalpe-primary"
                              >
                                <MapPin className="h-3.5 w-3.5 text-kalpe-primary" /> Mapa <ExternalLink className="h-3 w-3" />
                              </a>
                            )}
                            {linkedDsdWorkspace && (o.status === 'ENVIADA' || o.status === 'ACEPTADA_PROVEEDOR') && (
                              <button
                                type="button"
                                disabled={busy}
                                onClick={() => {
                                  setBusy(true);
                                  void convertMarketOrderToDsdOrder(db, user, linkedDsdWorkspace, o)
                                    .then((code) => onNotify(`Pedido B2B convertido a Preventa DSD ${code}.`))
                                    .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                                    .finally(() => setBusy(false));
                                }}
                                className="flex items-center gap-1 rounded-lg border border-kalpe-primary bg-kalpe-primary-soft px-3 py-1.5 font-bold text-kalpe-primary disabled:opacity-50"
                              >
                                <Truck className="h-3.5 w-3.5" /> Convertir a Pedido DSD
                              </button>
                            )}
                            {o.status === 'ENVIADA' && (
                              <>
                                <button
                                  type="button"
                                  onClick={() => void updateMarketOrderStatus(db, o, 'ACEPTADA_PROVEEDOR').then(() => onNotify('Pedido aceptado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                                  className="rounded-lg bg-kalpe-emerald px-3 py-1.5 font-bold text-white"
                                >
                                  Aceptar
                                </button>
                                <button
                                  type="button"
                                  onClick={() => void updateMarketOrderStatus(db, o, 'RECHAZADA_PROVEEDOR').then(() => onNotify('Pedido rechazado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                                  className="rounded-lg bg-kalpe-crimson px-3 py-1.5 font-bold text-white"
                                >
                                  Rechazar
                                </button>
                              </>
                            )}
                            {o.status === 'ACEPTADA_PROVEEDOR' && (
                              <button
                                type="button"
                                onClick={() => void updateMarketOrderStatus(db, o, 'EN_DESPACHO').then(() => onNotify('Pedido en despacho.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                                className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primaryInk"
                              >
                                <Truck className="h-3.5 w-3.5" /> Despachar
                              </button>
                            )}
                            {(o.status === 'EN_DESPACHO' || o.status === 'ACEPTADA_PROVEEDOR' || o.status === 'ENTREGADA') && (
                              <button
                                type="button"
                                onClick={() => {
                                  setInvoicingOrder(o);
                                  setInvNum(o.vendorInvoiceNumber || '');
                                  setCtrlNum(o.vendorControlNumber || '');
                                }}
                                className="rounded-lg border border-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primary"
                              >
                                Cargar Factura
                              </button>
                            )}
                            {(o.status === 'ENTREGADA' || o.status === 'FACTURADA') && (
                              <div className="flex items-center gap-1">
                                <button
                                  type="button"
                                  onClick={() =>
                                    void rateMarketOrderPaymentByVendor(db, o, 'A_TIEMPO')
                                      .then(() => onNotify('Comprador calificado: Pagó a Tiempo.'))
                                      .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                                  }
                                  className={`inline-flex items-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-bold ${
                                    o.vendorPaymentRating === 'A_TIEMPO'
                                      ? 'border-kalpe-emerald bg-kalpe-emerald text-white'
                                      : 'border-kalpe-border text-kalpe-emerald'
                                  }`}
                                >
                                  <ThumbsUp className="h-3 w-3" /> Pagó a Tiempo
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    void rateMarketOrderPaymentByVendor(db, o, 'TARDE')
                                      .then(() => onNotify('Comprador calificado: Pago Tarde.'))
                                      .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                                  }
                                  className={`inline-flex items-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-bold ${
                                    o.vendorPaymentRating === 'TARDE'
                                      ? 'border-kalpe-amber bg-kalpe-amber text-white'
                                      : 'border-kalpe-border text-kalpe-amber'
                                  }`}
                                >
                                  <ThumbsDown className="h-3 w-3" /> Pago Tarde
                                </button>
                              </div>
                            )}
                          </div>
                        </div>
                        {Array.isArray(o.items) && o.items.length > 0 && (
                          <div className="rounded-xl bg-kalpe-bg/60 p-2.5 text-[11px] text-kalpe-inkMuted">
                            {o.items.map((it, idx) => (
                              <div key={idx} className="flex justify-between gap-2 py-0.5">
                                <span className="truncate">
                                  <strong className="font-mono text-kalpe-ink">{it.sku}</strong> · {it.description} ({it.quantity} {it.uom})
                                </span>
                                <span className="shrink-0 font-mono font-bold text-kalpe-ink">
                                  {formatUsd((it.quantity || 1) * (it.unitPriceUsd || 0))}
                                </span>
                              </div>
                            ))}
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              )
            )}

            {tab === 'vip' && (
              scopedConnections.length === 0 ? (
                <EmptyState title="Sin clientes conectados" subtitle="Las empresas que soliciten conexión VIP contigo aparecerán aquí." />
              ) : (
                <div className="space-y-3">
                  {scopedConnections.map((c) => {
                    const customCount = Object.keys(c.customPrices || {}).length;
                    return (
                      <div key={c.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                        <div>
                          <div className="flex items-center gap-2">
                            <Building2 className="h-4 w-4 text-kalpe-primary" />
                            <span className="text-sm font-bold">{c.buyerName}</span>
                            <StatusBadge label={c.status} tone={c.status === 'VIP_APROBADO' ? 'emerald' : c.status === 'BLOQUEADO' ? 'crimson' : 'amber'} />
                          </div>
                          <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                            Descuento VIP: {c.vipDiscountPercent}% · Crédito aprobado: {c.approvedCreditDays} días
                            {customCount > 0 ? ` · ${customCount} precio(s) especial(es) por SKU` : ''}
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            setVipConn(c);
                            setVipStatus(c.status === 'BLOQUEADO' ? 'BLOQUEADO' : 'VIP_APROBADO');
                            setVipDiscount(String(c.vipDiscountPercent || 0));
                            setVipCreditDays(String(c.approvedCreditDays || 0));
                            const cp: Record<string, string> = {};
                            Object.entries(c.customPrices || {}).forEach(([k, v]) => {
                              cp[k] = String(v);
                            });
                            setVipCustomPrices(cp);
                          }}
                          className="rounded-xl bg-kalpe-primary px-3.5 py-2 font-bold text-kalpe-primaryInk"
                        >
                          Configurar VIP / Precios SKU
                        </button>
                      </div>
                    );
                  })}
                </div>
              )
            )}

            {tab === 'profile' && (
              <VendorProfileEditor
                user={user}
                existing={activeVendor}
                availableWorkspaces={availableWorkspaces}
                canCancel={false}
                busy={busy}
                onCancel={() => {}}
                onSave={async (form) => {
                  setBusy(true);
                  try {
                    await updateMarketVendorProfile(db, activeVendor, form);
                    onNotify('Perfil comercial actualizado.');
                  } catch (err) {
                    onNotify(err instanceof Error ? err.message : 'Error actualizando perfil', 'error');
                  } finally {
                    setBusy(false);
                  }
                }}
              />
            )}
          </>
        )}
      </main>

      {/* Listing Modal */}
      <ModalDialog open={listingModal} title={editingListing ? 'Editar Ítem Publicado' : 'Publicar Ítem en Kálpe Market'} size="md" onClose={() => setListingModal(false)}>
        <form onSubmit={handleSaveListing} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo de oferta">
              <select value={lType} onChange={(e) => setLType(e.target.value as MarketListing['itemType'])} className={inputCls}>
                <option value="PRODUCTO">Producto / Insumo</option>
                <option value="SERVICIO">Servicio Especial</option>
                <option value="ALQUILER_MAQUINARIA">Alquiler de Maquinaria</option>
              </select>
            </Field>
            <Field label="SKU / Código *"><input required value={lSku} onChange={(e) => setLSku(e.target.value.toUpperCase())} className={inputCls} /></Field>
          </div>
          <Field label="Título comercial *"><input required value={lTitle} onChange={(e) => setLTitle(e.target.value)} className={inputCls} /></Field>
          <Field label="Descripción / Especificaciones"><textarea rows={2} value={lDesc} onChange={(e) => setLDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Categoría"><input value={lCat} onChange={(e) => setLCat(e.target.value)} className={inputCls} /></Field>
            <Field label="UOM"><input value={lUom} onChange={(e) => setLUom(e.target.value.toUpperCase())} className={inputCls} /></Field>
            <Field label="Precio USD"><input type="number" step="0.01" value={lPrice} onChange={(e) => setLPrice(e.target.value)} className={inputCls} /></Field>
            <Field label="Cant. Mín."><input type="number" min="1" value={lMinQty} onChange={(e) => setLMinQty(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Modalidad de precio">
              <select value={lMode} onChange={(e) => setLMode(e.target.value as MarketListing['priceMode'])} className={inputCls}>
                <option value="PRECIO_FIJO">Precio Fijo Publicado</option>
                <option value="SOLO_COTIZAR">Solo Cotizar (Ocultar Precio)</option>
              </select>
            </Field>
            <Field label="Disponibilidad">
              <select value={lAvail} onChange={(e) => setLAvail(e.target.value as MarketListing['availability'])} className={inputCls}>
                <option value="EN_STOCK">En Stock</option>
                <option value="BAJO_PEDIDO">Bajo Pedido</option>
                <option value="AGOTADO">Agotado</option>
              </select>
            </Field>
            <Field label="Vigencia del precio (opcional)">
              <input type="date" value={lValidUntil} onChange={(e) => setLValidUntil(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="UOM de Venta Mayorista (opcional)">
              <input value={lSalesUom} onChange={(e) => setLSalesUom(e.target.value.toUpperCase())} placeholder="CAJA / BULTO / TAMBOR" className={inputCls} />
            </Field>
            <Field label="Escalas por Volumen (min:precioUSD)">
              <input value={lTiersText} onChange={(e) => setLTiersText(e.target.value)} placeholder="10:42.5, 50:39" className={inputCls} />
            </Field>
          </div>
          <div className="flex flex-wrap items-center gap-4">
            <label className="flex items-center gap-2 font-semibold"><input type="checkbox" checked={lReqReturnable} onChange={(e) => setLReqReturnable(e.target.checked)} /> Requiere envase retornable</label>
            {lReqReturnable && (
              <input
                value={lReturnableSku}
                onChange={(e) => setLReturnableSku(e.target.value.toUpperCase())}
                placeholder="SKU Envase (ej. ENV-19L)"
                className={`${inputCls} max-w-[200px]`}
              />
            )}
          </div>
          <div className="flex flex-wrap gap-4">
            <label className="flex items-center gap-2 font-semibold"><input type="checkbox" checked={lIva} onChange={(e) => setLIva(e.target.checked)} /> Precio incluye IVA (16%)</label>
            <label className="flex items-center gap-2 font-semibold"><input type="checkbox" checked={lActive} onChange={(e) => setLActive(e.target.checked)} /> Publicación activa en vitrina</label>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setListingModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Ítem</button>
          </div>
        </form>
      </ModalDialog>

      {/* Delete Listing Confirmation Modal */}
      <ModalDialog open={Boolean(confirmDeleteListing)} title="Confirmar eliminación" size="sm" onClose={() => setConfirmDeleteListing(null)}>
        {confirmDeleteListing && (
          <div className="space-y-4 text-xs">
            <p className="text-kalpe-inkMuted">
              ¿Seguro que deseas retirar <strong className="text-kalpe-ink">{confirmDeleteListing.title}</strong> ({confirmDeleteListing.sku}) de tu catálogo en Kálpe Market?
            </p>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setConfirmDeleteListing(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button
                type="button"
                onClick={async () => {
                  await deleteMarketListing(db, confirmDeleteListing.id);
                  onNotify('Publicación eliminada del catálogo.');
                  setConfirmDeleteListing(null);
                }}
                className="rounded-xl bg-kalpe-crimson px-4 py-2 font-bold text-white"
              >
                Sí, eliminar
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* RFQ Blind Quote Modal with per-line IVA switch & Live Totals */}
      <ModalDialog open={Boolean(quotingRfq)} title={`Cotizar ${quotingRfq?.rfqCode || 'RFQ'}`} size="md" onClose={() => setQuotingRfq(null)}>
        {quotingRfq && (
          <form onSubmit={handleSubmitRfqQuote} className="space-y-3 text-xs">
            <div className="rounded-xl bg-kalpe-bg/70 p-3">
              <div className="font-bold">{quotingRfq.title}</div>
              <div className="text-kalpe-inkMuted">{quotingRfq.buyerName} · {quotingRfq.deliveryZone}</div>
            </div>
            <div className="max-h-60 space-y-2 overflow-y-auto pr-1">
              {(quotingRfq.items || []).map((it, idx) => (
                <div key={idx} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border p-2.5">
                  <div className="min-w-[160px] flex-1">
                    <div className="font-mono font-bold text-kalpe-primary">{String(it.sku || `ITEM-${idx + 1}`)}</div>
                    <div className="truncate font-semibold">{String(it.description || '')}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">Solicitado: {String(it.quantity || 1)} {String(it.uom || 'UND')}</div>
                  </div>
                  <div className="flex items-end gap-2">
                    <div className="w-28">
                      <Field label="Precio Unit USD">
                        <input type="number" step="0.01" required value={rfqPrices[idx] || ''} onChange={(e) => setRfqPrices((p) => ({ ...p, [idx]: e.target.value }))} className={inputCls} />
                      </Field>
                    </div>
                    <button
                      type="button"
                      onClick={() => setRfqIvaFlags((f) => ({ ...f, [idx]: !f[idx] }))}
                      className={`h-9 rounded-xl border px-2.5 text-[11px] font-bold ${
                        rfqIvaFlags[idx]
                          ? 'border-kalpe-emerald bg-kalpe-emerald-soft text-kalpe-emerald'
                          : 'border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                      }`}
                    >
                      {rfqIvaFlags[idx] ? 'Inc. IVA' : '+ IVA 16%'}
                    </button>
                  </div>
                </div>
              ))}
            </div>
            <div className="grid gap-3 sm:grid-cols-3">
              <Field label="Flete USD"><input type="number" step="0.01" value={rfqFreight} onChange={(e) => setRfqFreight(e.target.value)} className={inputCls} /></Field>
              <Field label="Días entrega"><input type="number" min="0" value={rfqDays} onChange={(e) => setRfqDays(e.target.value)} className={inputCls} /></Field>
              <Field label="Válida hasta"><input type="date" value={rfqValid} onChange={(e) => setRfqValid(e.target.value)} className={inputCls} /></Field>
            </div>
            <div className="grid grid-cols-4 gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/70 p-3 text-center font-mono">
              <div><div className="text-[10px] text-kalpe-inkMuted">Subtotal</div><div className="font-bold">{formatUsd(rfqPreviewTotals.subtotal)}</div></div>
              <div><div className="text-[10px] text-kalpe-inkMuted">IVA 16%</div><div className="font-bold">{formatUsd(rfqPreviewTotals.iva)}</div></div>
              <div><div className="text-[10px] text-kalpe-inkMuted">Flete</div><div className="font-bold">{formatUsd(rfqPreviewTotals.freight)}</div></div>
              <div><div className="text-[10px] text-kalpe-inkMuted">Total Oferta</div><div className="font-extrabold text-kalpe-emerald">{formatUsd(rfqPreviewTotals.total)}</div></div>
            </div>
            <Field label="Condiciones de pago"><input value={rfqTerms} onChange={(e) => setRfqTerms(e.target.value)} className={inputCls} /></Field>
            <Field label="Notas comerciales"><input value={rfqNotes} onChange={(e) => setRfqNotes(e.target.value)} className={inputCls} /></Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setQuotingRfq(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Enviar Cotización</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* VIP Configuration Modal with Per-SKU Custom Prices */}
      <ModalDialog open={Boolean(vipConn)} title={`Cliente VIP — ${vipConn?.buyerName || ''}`} size="md" onClose={() => setVipConn(null)}>
        {vipConn && (
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              if (!activeVendor) return;
              setBusy(true);
              try {
                const parsedCustom: Record<string, number> = {};
                Object.entries(vipCustomPrices).forEach(([sku, val]) => {
                  const num = parseFloat(val);
                  if (Number.isFinite(num) && num > 0) parsedCustom[sku] = num;
                });
                await respondMarketConnection(
                  db,
                  vipConn.id,
                  activeVendor.companyName,
                  vipStatus,
                  parseFloat(vipDiscount) || 0,
                  parseInt(vipCreditDays, 10) || 0,
                  parsedCustom
                );
                onNotify('Condiciones VIP y precios especiales por SKU guardados.');
                setVipConn(null);
              } finally {
                setBusy(false);
              }
            }}
            className="space-y-3 text-xs"
          >
            <Field label="Estado de relación">
              <select value={vipStatus} onChange={(e) => setVipStatus(e.target.value as typeof vipStatus)} className={inputCls}>
                <option value="VIP_APROBADO">VIP Aprobado</option>
                <option value="CONECTADO">Conectado Estándar</option>
                <option value="BLOQUEADO">Bloqueado</option>
              </select>
            </Field>
            <div className="grid grid-cols-2 gap-3">
              <Field label="Descuento VIP Global (%)"><input type="number" min="0" max="90" step="0.5" value={vipDiscount} onChange={(e) => setVipDiscount(e.target.value)} className={inputCls} /></Field>
              <Field label="Días Crédito"><input type="number" min="0" max="180" value={vipCreditDays} onChange={(e) => setVipCreditDays(e.target.value)} className={inputCls} /></Field>
            </div>
            {myListings.length > 0 && (
              <div className="space-y-2 border-t border-kalpe-border pt-3">
                <div className="font-bold text-kalpe-ink">Precios Especiales por SKU (anulan el descuento global)</div>
                <div className="max-h-48 space-y-1.5 overflow-y-auto pr-1">
                  {myListings.map((l) => (
                    <div key={l.id} className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/50 px-3 py-1.5">
                      <div className="min-w-0 flex-1">
                        <div className="truncate font-bold">{l.title}</div>
                        <div className="font-mono text-[10px] text-kalpe-inkMuted">{l.sku} · Público: {formatUsd(l.publicPriceUsd)}</div>
                      </div>
                      <input
                        type="number"
                        step="0.01"
                        placeholder="Automático"
                        value={vipCustomPrices[l.sku] ?? ''}
                        onChange={(e) => setVipCustomPrices((prev) => ({ ...prev, [l.sku]: e.target.value }))}
                        className="w-28 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5 font-mono text-xs outline-none focus:border-kalpe-primary"
                      />
                    </div>
                  ))}
                </div>
              </div>
            )}
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setVipConn(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Condiciones</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* Invoice Order Modal */}
      <ModalDialog open={Boolean(invoicingOrder)} title={`Facturar Orden ${invoicingOrder?.orderCode || ''}`} size="sm" onClose={() => setInvoicingOrder(null)}>
        {invoicingOrder && (
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              setBusy(true);
              try {
                await updateMarketOrderStatus(db, invoicingOrder, 'FACTURADA', {
                  vendorInvoiceNumber: invNum,
                  vendorControlNumber: ctrlNum,
                });
                onNotify('Orden marcada como facturada.');
                setInvoicingOrder(null);
              } finally {
                setBusy(false);
              }
            }}
            className="space-y-3 text-xs"
          >
            <Field label="Número de Factura *"><input required value={invNum} onChange={(e) => setInvNum(e.target.value)} placeholder="FAC-000123" className={inputCls} /></Field>
            <Field label="Número de Control"><input value={ctrlNum} onChange={(e) => setCtrlNum(e.target.value)} placeholder="00-000123" className={inputCls} /></Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setInvoicingOrder(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">Registrar Factura</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* Vendor Portal Guide Modal */}
      <ModalDialog open={helpTipsOpen} title="Guía del Portal de Proveedores B2B" size="sm" onClose={() => setHelpTipsOpen(false)}>
        <div className="space-y-2.5 text-xs text-kalpe-inkMuted">
          <p><strong className="text-kalpe-ink">1. Mi Catálogo:</strong> Publica SKUs o importa tu Excel/CSV. Mantén tus precios actualizados cada 15 días para mejorar tu visibilidad.</p>
          <p><strong className="text-kalpe-ink">2. Solicitudes RFQ:</strong> Recibes tanto licitaciones abiertas del mercado como invitaciones directas. Tus cotizaciones son a ciegas y puedes editarlas antes del cierre.</p>
          <p><strong className="text-kalpe-ink">3. Pedidos B2B:</strong> Acepta, abre el mapa de entrega, despacha, carga tu factura y califica la puntualidad de pago del comprador.</p>
          <p><strong className="text-kalpe-ink">4. Clientes VIP:</strong> Aprueba descuentos globales, días de crédito y precios netos exclusivos por SKU que se sincronizan directo al ERP de tus compradores.</p>
        </div>
      </ModalDialog>
    </div>
  );
};

interface VendorProfileEditorProps {
  user: User;
  existing?: MarketVendor;
  availableWorkspaces: SharedWorkspace[];
  canCancel: boolean;
  busy: boolean;
  onCancel: () => void;
  onSave: (data: {
    linkedWorkspaceId?: string;
    companyName: string;
    rif: string;
    vendorType: MarketVendor['vendorType'];
    categories: string[];
    description: string;
    phone: string;
    emails: string[];
    address: string;
    mapsUrl: string;
    latitude: number;
    longitude: number;
    coverageZones: string[];
    logisticsMode: MarketVendor['logisticsMode'];
    minOrderUsd: number;
    fixedFreightUsd: number;
    paymentTerms: string;
    active?: boolean;
  }) => Promise<void>;
}

const VendorProfileEditor: React.FC<VendorProfileEditorProps> = ({
  user,
  existing,
  availableWorkspaces,
  canCancel,
  busy,
  onCancel,
  onSave,
}) => {
  const [companyName, setCompanyName] = useState(existing?.companyName || '');
  const [rif, setRif] = useState(existing?.rif || '');
  const [vendorType, setVendorType] = useState<MarketVendor['vendorType']>(existing?.vendorType || 'PRODUCTOS');
  const [categories, setCategories] = useState<string[]>(existing?.categories?.length ? existing.categories : ['Materiales e Insumos']);
  const [description, setDescription] = useState(existing?.description || '');
  const [phone, setPhone] = useState(existing?.phone || '');
  const [emailsText, setEmailsText] = useState(existing?.emails?.join(', ') || user.email || '');
  const [address, setAddress] = useState(existing?.address || '');
  const [mapsUrl, setMapsUrl] = useState(existing?.mapsUrl || '');
  const [lat, setLat] = useState<number>(existing?.latitude || 0);
  const [lng, setLng] = useState<number>(existing?.longitude || 0);
  const [zonesText, setZonesText] = useState(existing?.coverageZones?.join(', ') || '');
  const [logisticsMode, setLogisticsMode] = useState<MarketVendor['logisticsMode']>(existing?.logisticsMode || 'DELIVERY_GRATIS');
  const [minOrderUsd, setMinOrderUsd] = useState(String(existing?.minOrderUsd || 0));
  const [fixedFreightUsd, setFixedFreightUsd] = useState(String(existing?.fixedFreightUsd || 0));
  const [paymentTerms, setPaymentTerms] = useState(existing?.paymentTerms || 'Contado');
  const [linkedWorkspaceId, setLinkedWorkspaceId] = useState(existing?.linkedWorkspaceId || '');
  const [termsAccepted, setTermsAccepted] = useState(Boolean(existing));
  const [pinOpen, setPinOpen] = useState(false);

  const handleUseMyGps = async () => {
    try {
      const pos = await getCurrentBrowserPosition();
      setLat(pos.lat);
      setLng(pos.lng);
      setMapsUrl(`https://www.google.com/maps/search/?api=1&query=${pos.lat},${pos.lng}`);
    } catch {
      // Ignore silent GPS failure; user can open Map Picker
    }
  };

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        if (!termsAccepted) return;
        void onSave({
          linkedWorkspaceId: linkedWorkspaceId || undefined,
          companyName,
          rif,
          vendorType,
          categories,
          description,
          phone,
          emails: emailsText.split(',').map((s) => s.trim()).filter(Boolean),
          address,
          mapsUrl,
          latitude: lat,
          longitude: lng,
          coverageZones: zonesText.split(',').map((s) => s.trim()).filter(Boolean),
          logisticsMode,
          minOrderUsd: parseFloat(minOrderUsd) || 0,
          fixedFreightUsd: parseFloat(fixedFreightUsd) || 0,
          paymentTerms,
          active: true,
        });
      }}
      className="space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 text-xs shadow-sm"
    >
      {!existing && (
        <div className="rounded-xl border border-kalpe-primary/30 bg-kalpe-primary-soft/40 p-4">
          <div className="flex items-center gap-2 text-sm font-extrabold text-kalpe-primary">
            <Package className="h-4 w-4" />
            Activa tu Perfil de Proveedor B2B Gratuito
          </div>
          <p className="mt-1 text-kalpe-inkMuted">
            Publica productos, servicios o alquiler de maquinaria para que empresas en Kálpe te encuentren,
            sincronicen tus precios y te envíen solicitudes de cotización sin necesidad de crear un ERP completo.
          </p>
        </div>
      )}

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Razón Social / Nombre Comercial *">
          <input required value={companyName} onChange={(e) => setCompanyName(e.target.value)} className={inputCls} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="RIF / ID Fiscal *">
            <input required value={rif} onChange={(e) => setRif(e.target.value.toUpperCase())} placeholder="J-12345678-9" className={inputCls} />
          </Field>
          <Field label="Teléfono / WhatsApp">
            <input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} />
          </Field>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Tipo de Proveedor">
          <select value={vendorType} onChange={(e) => setVendorType(e.target.value as MarketVendor['vendorType'])} className={inputCls}>
            <option value="PRODUCTOS">Productos e Insumos</option>
            <option value="SERVICIOS">Servicios Corporativos</option>
            <option value="MAQUINARIA">Alquiler / Venta Maquinaria</option>
            <option value="MIXTO">Mixto</option>
          </select>
        </Field>
        <Field label="Modalidad Logística">
          <select value={logisticsMode} onChange={(e) => setLogisticsMode(e.target.value as MarketVendor['logisticsMode'])} className={inputCls}>
            <option value="DELIVERY_GRATIS">Delivery Gratis</option>
            <option value="RETIRO_PROPIO">Retiro en Tienda / Almacén</option>
            <option value="FLETE_FIJO">Flete Fijo</option>
            <option value="A_CONVENIR">A Convenir</option>
          </select>
        </Field>
      </div>

      <div>
        <div className="mb-1.5 font-semibold text-kalpe-inkMuted">Categorías B2B</div>
        <div className="flex flex-wrap gap-1.5">
          {DEFAULT_CATEGORIES.map((cat) => {
            const picked = categories.includes(cat);
            return (
              <button
                key={cat}
                type="button"
                onClick={() =>
                  setCategories((prev) =>
                    picked ? (prev.length > 1 ? prev.filter((c) => c !== cat) : prev) : [...prev, cat]
                  )
                }
                className={`rounded-full px-3 py-1 text-[11px] font-bold ${
                  picked
                    ? 'bg-kalpe-primary text-kalpe-primaryInk'
                    : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                }`}
              >
                {cat}
              </button>
            );
          })}
        </div>
      </div>

      <Field label="Descripción comercial">
        <textarea rows={2} value={description} onChange={(e) => setDescription(e.target.value)} className={inputCls} />
      </Field>

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Correos de pedidos y retenciones (coma)">
          <input value={emailsText} onChange={(e) => setEmailsText(e.target.value)} className={inputCls} />
        </Field>
        <Field label="Zonas de cobertura (coma)">
          <input value={zonesText} onChange={(e) => setZonesText(e.target.value)} placeholder="Ej. Área Metropolitana, Miranda, Carabobo" className={inputCls} />
        </Field>
      </div>

      <div className="flex flex-wrap items-end gap-2">
        <div className="min-w-[240px] flex-1">
          <Field label="Dirección de despacho">
            <input value={address} onChange={(e) => setAddress(e.target.value)} className={inputCls} />
          </Field>
        </div>
        <button
          type="button"
          onClick={() => void handleUseMyGps()}
          className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2.5 font-bold text-kalpe-ink hover:border-kalpe-primary"
        >
          Mi GPS Actual
        </button>
        <button
          type="button"
          onClick={() => setPinOpen(true)}
          className="flex items-center gap-1 rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2.5 font-bold text-kalpe-primary"
        >
          <MapPin className="h-3.5 w-3.5" /> Ubicar en Mapa
        </button>
      </div>
      {lat !== 0 && lng !== 0 && (
        <div className="font-mono text-[11px] text-kalpe-emerald">
          <CheckCircle2 className="mr-1 inline h-3.5 w-3.5" />
          Coordenadas fijadas: {lat.toFixed(5)}, {lng.toFixed(5)}
        </div>
      )}

      <div className="grid gap-3 sm:grid-cols-3">
        <Field label="Pedido Mínimo USD"><input type="number" step="0.01" value={minOrderUsd} onChange={(e) => setMinOrderUsd(e.target.value)} className={inputCls} /></Field>
        <Field label="Flete Fijo USD"><input type="number" step="0.01" value={fixedFreightUsd} onChange={(e) => setFixedFreightUsd(e.target.value)} className={inputCls} /></Field>
        <Field label="Condiciones de pago"><input value={paymentTerms} onChange={(e) => setPaymentTerms(e.target.value)} className={inputCls} /></Field>
      </div>

      {availableWorkspaces.length > 0 && (
        <Field label="Vincular opcionalmente a uno de tus espacios ERP">
          <select value={linkedWorkspaceId} onChange={(e) => setLinkedWorkspaceId(e.target.value)} className={inputCls}>
            <option value="">Perfil de proveedor independiente (Sin ERP)</option>
            {availableWorkspaces.map((w) => (
              <option key={w.id} value={w.id}>{w.name}</option>
            ))}
          </select>
        </Field>
      )}

      <label className="flex items-center gap-2 font-semibold text-kalpe-ink">
        <input type="checkbox" required checked={termsAccepted} onChange={(e) => setTermsAccepted(e.target.checked)} />
        Acepto publicar precios reales y mantener inventario veraz en Kálpe Market B2B.
      </label>

      <div className="flex justify-end gap-2">
        {canCancel && (
          <button type="button" onClick={onCancel} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold text-kalpe-inkMuted">
            Cancelar
          </button>
        )}
        <button type="submit" disabled={busy || !termsAccepted} className="rounded-xl bg-kalpe-primary px-5 py-2.5 font-bold text-kalpe-primaryInk disabled:opacity-50">
          {busy ? 'Guardando...' : existing ? 'Guardar Cambios' : 'Crear Perfil de Proveedor Gratuito'}
        </button>
      </div>

      <LocationPinPickerModal
        open={pinOpen}
        title="Ubicación Comercial del Proveedor"
        initialLat={lat || undefined}
        initialLng={lng || undefined}
        initialAddress={address}
        onClose={() => setPinOpen(false)}
        onSelect={(loc) => {
          setLat(loc.lat);
          setLng(loc.lng);
          if (loc.address) setAddress(loc.address);
          setMapsUrl(loc.mapsUrl);
          setPinOpen(false);
        }}
      />
    </form>
  );
};
