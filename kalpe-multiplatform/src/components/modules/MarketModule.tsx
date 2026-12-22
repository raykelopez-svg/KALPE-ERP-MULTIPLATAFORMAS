import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Award,
  Building2,
  CheckCircle2,
  ExternalLink,
  Globe2,
  MapPin,
  Package,
  Plus,
  RefreshCw,
  Scale,
  ShoppingBag,
  Sparkles,
  Star,
  Store,
  Trash2,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  MarketListing,
  MarketOrder,
  MarketRfq,
  MarketRfqQuote,
  MarketVendor,
} from '../../lib/types';
import {
  awardMarketRfqQuote,
  createMarketConnection,
  createMarketOrderFromListing,
  createMarketRfq,
  fetchMarketRfqQuotes,
  publishMarketListing,
  rateMarketOrderByBuyer,
  registerMarketVendor,
  syncMarketVendorPricesToErp,
  updateMarketOrderStatus,
} from '../../lib/erpService';
import { formatUsd, normalizeSearch, todayIso } from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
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
import { LocationPinPickerModal } from '../tools/InteractiveMapComponents';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenVendorPortal?: () => void;
}

interface RfqDraftLine {
  sku: string;
  description: string;
  uom: string;
  quantity: number;
}

export const MarketModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenVendorPortal }) => {
  const company = snapshot.activeCompany;
  const wsId = snapshot.workspace?.id || '';
  const cid = company?.id || '';

  const [tab, setTab] = useState<'catalog' | 'vendors' | 'rfqs' | 'orders' | 'portal'>('catalog');
  const [search, setSearch] = useState('');
  const [busy, setBusy] = useState(false);

  // Order modal from listing
  const [buyListing, setBuyListing] = useState<MarketListing | null>(null);
  const [buyQty, setBuyQty] = useState('1');
  const [buyAddr, setBuyAddr] = useState(company?.fiscalAddress || '');

  // Multi-item RFQ Modal
  const [rfqModal, setRfqModal] = useState(false);
  const [rTitle, setRTitle] = useState('');
  const [rCat, setRCat] = useState('LIMPIEZA Y MANTENIMIENTO');
  const [rZone, setRZone] = useState('Caracas / Miranda');
  const [rDate, setRDate] = useState(todayIso());
  const [rNotes, setRNotes] = useState('');
  const [rOpenMarket, setROpenMarket] = useState(true);
  const [rInvitedVendorIds, setRInvitedVendorIds] = useState<string[]>([]);
  const [rItems, setRItems] = useState<RfqDraftLine[]>([{ sku: 'INS-001', description: '', uom: 'UND', quantity: 10 }]);
  const [rErpPickSku, setRErpPickSku] = useState('');

  // RFQ Comparison Matrix & Award Modal
  const [compareRfq, setCompareRfq] = useState<MarketRfq | null>(null);
  const [compareQuotes, setCompareQuotes] = useState<MarketRfqQuote[]>([]);
  const [compareLoading, setCompareLoading] = useState(false);

  // Buyer Confirm Delivery + 1-5 Star Rating Dialog
  const [rateOrderTarget, setRateOrderTarget] = useState<MarketOrder | null>(null);
  const [rateStars, setRateStars] = useState(5);
  const [rateNotes, setRateNotes] = useState('');

  // Portal Vendor Registration
  const [vName, setVName] = useState('');
  const [vRif, setVRif] = useState('');
  const [vType, setVType] = useState<MarketVendor['vendorType']>('PRODUCTOS');
  const [vDesc, setVDesc] = useState('');
  const [vPhone, setVPhone] = useState('');
  const [vZones, setVZones] = useState('Caracas, Valencia, Maracay');
  const [vAddr, setVAddr] = useState('');
  const [vMaps, setVMaps] = useState('');
  const [vLat, setVLat] = useState(0);
  const [vLng, setVLng] = useState(0);
  const [vPinOpen, setVPinOpen] = useState(false);

  // Portal Publish Listing
  const [listModal, setListModal] = useState(false);
  const [lType, setLType] = useState<MarketListing['itemType']>('PRODUCTO');
  const [lSku, setLSku] = useState('');
  const [lTitle, setLTitle] = useState('');
  const [lDesc, setLDesc] = useState('');
  const [lCat, setLCat] = useState('QUIMICOS');
  const [lUom, setLUom] = useState('UND');
  const [lMode, setLMode] = useState<MarketListing['priceMode']>('PRECIO_FIJO');
  const [lPrice, setLPrice] = useState('0');
  const [lIva, setLIva] = useState(true);
  const [lMin, setLMin] = useState('1');
  const [lAvail, setLAvail] = useState<MarketListing['availability']>('EN_STOCK');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);

  const myVendorProfile = useMemo(
    () => snapshot.marketVendors.find((v) => v.ownerUid === user.uid),
    [snapshot.marketVendors, user.uid]
  );

  const connectedVendors = useMemo(() => {
    const ids = new Set(snapshot.marketConnections.map((c) => c.vendorId));
    return snapshot.marketVendors.filter((v) => ids.has(v.id));
  }, [snapshot.marketConnections, snapshot.marketVendors]);

  const getEffectiveListingPrice = (m: MarketListing): { unitUsd: number; isVip: boolean; vipLabel: string } => {
    const conn = snapshot.marketConnections.find((c) => c.vendorId === m.vendorId);
    if (!conn || conn.status !== 'VIP_APROBADO') {
      return { unitUsd: m.publicPriceUsd, isVip: false, vipLabel: '' };
    }
    const custom = conn.customPrices?.[m.sku] ?? conn.customPrices?.[m.id];
    if (custom !== undefined && custom > 0) {
      return { unitUsd: Number(custom.toFixed(4)), isVip: true, vipLabel: 'Precio VIP SKU' };
    }
    const pct = Number(conn.vipDiscountPercent || 0);
    if (pct > 0) {
      return {
        unitUsd: Number((m.publicPriceUsd * (1 - pct / 100)).toFixed(4)),
        isVip: true,
        vipLabel: `VIP -${pct}%`,
      };
    }
    return { unitUsd: m.publicPriceUsd, isVip: true, vipLabel: 'Cliente VIP' };
  };

  const filteredListings = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.marketListings.filter(
      (m) => m.active !== false && (!q || normalizeSearch(`${m.sku} ${m.title} ${m.vendorName} ${m.category} ${m.description}`).includes(q))
    );
  }, [snapshot.marketListings, search]);

  const filteredVendors = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.marketVendors.filter(
      (v) => v.active && (!q || normalizeSearch(`${v.companyName} ${v.rif} ${v.vendorType} ${v.coverageZones.join(' ')}`).includes(q))
    );
  }, [snapshot.marketVendors, search]);

  const filteredRfqs = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.marketRfqs.filter(
      (r) => !q || normalizeSearch(`${r.rfqCode || r.id} ${r.title} ${r.buyerName} ${r.category} ${r.deliveryZone}`).includes(q)
    );
  }, [snapshot.marketRfqs, search]);

  const filteredOrders = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.marketOrders.filter(
      (o) => !q || normalizeSearch(`${o.orderCode || o.id} ${o.buyerName} ${o.vendorName} ${o.status}`).includes(q)
    );
  }, [snapshot.marketOrders, search]);

  const handleOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!buyListing || !company || !wsId) return;
    const qty = Math.max(buyListing.minQty || 1, parseFloat(buyQty) || 1);
    const vendor = snapshot.marketVendors.find((v) => v.id === buyListing.vendorId);
    const pricing = getEffectiveListingPrice(buyListing);
    setBusy(true);
    try {
      const code = await createMarketOrderFromListing(
        db,
        wsId,
        company,
        buyListing,
        vendor,
        qty,
        buyAddr,
        pricing.isVip ? pricing.unitUsd : undefined
      );
      onNotify(`Orden B2B ${code} enviada a ${buyListing.vendorName}${pricing.isVip ? ` (${pricing.vipLabel})` : ''}.`);
      setBuyListing(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error creando orden B2B', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateRfq = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !company) return;
    const validLines = rItems.filter((it) => it.description.trim() && it.quantity > 0);
    if (validLines.length === 0) {
      onNotify('Agrega al menos un ítem válido a la licitación.', 'error');
      return;
    }
    const invitedOwners = snapshot.marketVendors
      .filter((v) => rInvitedVendorIds.includes(v.id))
      .map((v) => v.ownerUid)
      .filter(Boolean);
    setBusy(true);
    try {
      const code = await createMarketRfq(db, user, wsId, company.name, {
        title: rTitle,
        category: rCat,
        deliveryZone: rZone,
        requiredDate: rDate,
        notes: rNotes,
        sourceModule: 'COMPRAS',
        isOpenMarket: rOpenMarket,
        invitedVendorIds: rOpenMarket ? [] : rInvitedVendorIds,
        invitedVendorOwnerUids: rOpenMarket ? [] : invitedOwners,
        items: validLines.map((it) => ({
          sku: it.sku.trim().toUpperCase() || 'GEN',
          description: it.description.trim(),
          uom: it.uom.trim().toUpperCase() || 'UND',
          quantity: it.quantity,
        })),
      });
      onNotify(`Licitación RFQ ${code} publicada (${validLines.length} ítems · ${rOpenMarket ? 'Mercado Abierto' : `${rInvitedVendorIds.length} invitados`}).`);
      setRfqModal(false);
      setRTitle('');
      setRNotes('');
      setRItems([{ sku: 'INS-001', description: '', uom: 'UND', quantity: 10 }]);
      setRInvitedVendorIds([]);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error publicando RFQ', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openRfqComparison = async (rfq: MarketRfq) => {
    setCompareRfq(rfq);
    setCompareQuotes([]);
    setCompareLoading(true);
    try {
      const quotes = await fetchMarketRfqQuotes(db, rfq.id);
      setCompareQuotes(quotes.sort((a, b) => (a.totalUsd || 0) - (b.totalUsd || 0)));
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error cargando ofertas RFQ', 'error');
    } finally {
      setCompareLoading(false);
    }
  };

  const handleAwardQuote = async (quote: MarketRfqQuote) => {
    if (!compareRfq || !company || !wsId) return;
    setBusy(true);
    try {
      const res = await awardMarketRfqQuote(db, wsId, user, role, company, compareRfq, quote);
      onNotify(`Licitación adjudicada a ${quote.vendorName}. Orden ${res.orderCode} y OC ${res.ocCode} creadas.`);
      setCompareRfq(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error adjudicando oferta', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleSyncVendorPrices = async (v: MarketVendor) => {
    if (!wsId) return;
    const conn = snapshot.marketConnections.find((c) => c.vendorId === v.id);
    setBusy(true);
    try {
      const res = await syncMarketVendorPricesToErp(
        db,
        wsId,
        user,
        v,
        snapshot.marketListings,
        conn,
        snapshot.suppliers,
        snapshot.supplierPrices
      );
      onNotify(`Sincronizadas ${res.syncedCount} tarifas de ${res.supplierName} al ERP${conn?.status === 'VIP_APROBADO' ? ' con beneficios VIP' : ''}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error sincronizando precios al ERP', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmDeliveryWithRating = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!rateOrderTarget) return;
    setBusy(true);
    try {
      await rateMarketOrderByBuyer(db, rateOrderTarget, rateStars, rateNotes);
      onNotify(`Recepción confirmada (${rateStars} ★) para orden ${rateOrderTarget.orderCode || rateOrderTarget.id}.`);
      setRateOrderTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error confirmando entrega', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleRegisterVendor = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await registerMarketVendor(db, user, {
        linkedWorkspaceId: wsId,
        companyName: vName.trim(),
        rif: vRif.trim().toUpperCase(),
        vendorType: vType,
        categories: [vType],
        description: vDesc.trim(),
        phone: vPhone.trim(),
        emails: user.email ? [user.email] : [],
        address: vAddr.trim(),
        mapsUrl: vMaps,
        latitude: vLat,
        longitude: vLng,
        coverageZones: vZones.split(',').map((s) => s.trim()).filter(Boolean),
        logisticsMode: 'DELIVERY_GRATIS',
        minOrderUsd: 0,
        fixedFreightUsd: 0,
        paymentTerms: 'CONTADO',
      });
      onNotify('Perfil de proveedor B2B registrado en Kalpe Market.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando proveedor B2B', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handlePublishListing = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!myVendorProfile) return;
    setBusy(true);
    try {
      await publishMarketListing(db, user, myVendorProfile, {
        itemType: lType,
        sku: lSku,
        title: lTitle,
        description: lDesc,
        category: lCat,
        uom: lUom,
        priceMode: lMode,
        publicPriceUsd: parseFloat(lPrice) || 0,
        includesIva: lIva,
        minQty: parseFloat(lMin) || 1,
        availability: lAvail,
      });
      onNotify('Publicación agregada a la vitrina Kalpe Market.');
      setListModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error publicando producto', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Kálpe Market B2B y Portal de Proveedores"
        subtitle="Vitrina corporativa con tarifas VIP, red de proveedores verificados, licitaciones RFQ con matriz comparativa y adjudicación a OC"
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {onOpenVendorPortal && (
              <button
                type="button"
                onClick={onOpenVendorPortal}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-teal bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-teal hover:bg-kalpe-teal/10"
              >
                <ExternalLink className="h-3.5 w-3.5" /> Abrir Portal Proveedor Completo
              </button>
            )}
            <button
              type="button"
              onClick={() => setRfqModal(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Sparkles className="h-3.5 w-3.5" /> Publicar Licitación RFQ
            </button>
            {myVendorProfile && (
              <button
                type="button"
                onClick={() => setListModal(true)}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <Plus className="h-3.5 w-3.5" /> Publicar en Vitrina
              </button>
            )}
          </div>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Productos en Vitrina" value={String(snapshot.marketListings.length)} tone="primary" />
        <StatTile label="Proveedores B2B" value={String(snapshot.marketVendors.length)} tone="emerald" />
        <StatTile label="Conexiones Activas" value={String(snapshot.marketConnections.length)} />
        <StatTile label="RFQs & Órdenes" value={`${snapshot.marketRfqs.length} / ${snapshot.marketOrders.length}`} tone="amber" />
      </div>

      <div data-tour-id="market_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => { setTab(id as typeof tab); setSearch(''); }}
          tabs={[
            { id: 'catalog', label: 'Explorar Catálogo B2B', count: snapshot.marketListings.length },
            { id: 'vendors', label: 'Proveedores y VIP', count: snapshot.marketVendors.length },
            { id: 'rfqs', label: 'Licitaciones (RFQ)', count: snapshot.marketRfqs.length },
            { id: 'orders', label: 'Órdenes B2B', count: snapshot.marketOrders.length },
            { id: 'portal', label: 'Mi Portal Proveedor' },
          ]}
        />
      </div>

      {tab !== 'portal' && (
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar producto, proveedor, SKU, licitación o zona..." />
      )}

      {/* 1. CATALOG */}
      {tab === 'catalog' && (
        filteredListings.length === 0 ? (
          <EmptyState title="Vitrina B2B vacía" subtitle="Publica productos desde tu Portal Proveedor o espera catálogos de la red." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredListings.map((m) => {
              const pricing = getEffectiveListingPrice(m);
              return (
                <div key={m.id} className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div>
                    <div className="flex items-start justify-between gap-2">
                      <span className="font-mono text-[11px] font-bold text-kalpe-primary">{m.sku}</span>
                      <div className="flex items-center gap-1">
                        {pricing.isVip && <StatusBadge label={pricing.vipLabel} tone="amber" />}
                        <StatusBadge label={m.availability} tone={m.availability === 'EN_STOCK' ? 'emerald' : m.availability === 'BAJO_PEDIDO' ? 'amber' : 'crimson'} />
                      </div>
                    </div>
                    <div className="mt-1 text-sm font-bold">{m.title}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{m.vendorName} {m.vendorVerified ? '✓ Verificado' : ''} · {m.category}</div>
                    {m.description && <p className="mt-1.5 text-[11px] text-kalpe-inkMuted">{m.description}</p>}
                  </div>
                  <div className="mt-3 flex items-center justify-between border-t border-kalpe-border pt-2.5">
                    <div>
                      <div className="flex items-baseline gap-1.5 font-mono">
                        <span className="text-base font-extrabold text-kalpe-emerald">
                          {m.priceMode === 'SOLO_COTIZAR' ? 'Solo Cotizar' : formatUsd(pricing.unitUsd)}
                        </span>
                        {pricing.isVip && pricing.unitUsd < m.publicPriceUsd && (
                          <span className="text-[10px] text-kalpe-inkMuted line-through">{formatUsd(m.publicPriceUsd)}</span>
                        )}
                      </div>
                      <div className="text-[10px] text-kalpe-inkMuted">Mín: {m.minQty || 1} {m.uom} · {m.includesIva ? 'Incl. IVA' : '+ IVA'}</div>
                    </div>
                    <button
                      type="button"
                      onClick={() => { setBuyListing(m); setBuyQty(String(m.minQty || 1)); setBuyAddr(company?.fiscalAddress || ''); }}
                      className="flex items-center gap-1 rounded-xl bg-kalpe-primary px-3 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                    >
                      <ShoppingBag className="h-3.5 w-3.5" /> Ordenar
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 2. VENDORS & CONNECTIONS */}
      {tab === 'vendors' && (
        filteredVendors.length === 0 ? (
          <EmptyState title="Sin proveedores B2B registrados" subtitle="Registra tu empresa en Mi Portal Proveedor para aparecer en la red." />
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {filteredVendors.map((v) => {
              const conn = snapshot.marketConnections.find((c) => c.vendorId === v.id);
              const vendorListingsCount = snapshot.marketListings.filter((l) => l.vendorId === v.id && l.active !== false).length;
              return (
                <div key={v.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <Building2 className="h-4 w-4 text-kalpe-primary" />
                        <span className="text-sm font-bold">{v.companyName}</span>
                      </div>
                      <div className="font-mono text-[11px] text-kalpe-inkMuted">RIF {v.rif} · {v.vendorType} · Score {v.trustScore} · {vendorListingsCount} SKUs</div>
                    </div>
                    <StatusBadge label={v.verifiedStatus} tone={v.verifiedStatus === 'VERIFICADO' ? 'emerald' : 'amber'} />
                  </div>
                  <div className="mt-2 text-[11px] text-kalpe-inkMuted">
                    <div>Zonas: {v.coverageZones.join(', ') || 'Nacional'} · Logística: {v.logisticsMode}</div>
                    <div>Condiciones: {v.paymentTerms} · Tel: {v.phone || '—'}</div>
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-kalpe-border/60 pt-2.5">
                    {conn ? (
                      <>
                        <StatusBadge
                          label={`${conn.status}${conn.vipDiscountPercent > 0 ? ` (-${conn.vipDiscountPercent}% VIP)` : ''}`}
                          tone={conn.status === 'VIP_APROBADO' ? 'amber' : 'emerald'}
                        />
                        <button
                          type="button"
                          disabled={busy || vendorListingsCount === 0}
                          onClick={() => void handleSyncVendorPrices(v)}
                          className="flex items-center gap-1 rounded-lg border border-kalpe-primary bg-kalpe-primary-soft px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary disabled:opacity-50"
                        >
                          <RefreshCw className="h-3.5 w-3.5" /> Sincronizar Precios al ERP
                        </button>
                      </>
                    ) : getRoleCapabilities(snapshot.workspace, user.uid, role).canManageMarketConnections ? (
                      <div className="flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => void createMarketConnection(db, wsId, company?.name || '', v, false).then(() => onNotify('Proveedor conectado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg border border-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">Conectar</button>
                        <button type="button" disabled={busy} onClick={() => void createMarketConnection(db, wsId, company?.name || '', v, true).then(() => onNotify('Solicitud VIP enviada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg bg-kalpe-amber px-2.5 py-1 text-[11px] font-bold text-slate-950">Solicitar VIP</button>
                      </div>
                    ) : null}
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 3. RFQs WITH COMPARISON MATRIX */}
      {tab === 'rfqs' && (
        filteredRfqs.length === 0 ? (
          <EmptyState title="Sin licitaciones RFQ" subtitle="Publica una solicitud abierta o dirigida para comparar ofertas lado a lado y adjudicar automáticamente a OC." />
        ) : (
          <div className="space-y-2.5">
            {filteredRfqs.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{r.rfqCode || r.id}</span>
                    <StatusBadge label={r.status || 'ABIERTA'} tone={r.status === 'ADJUDICADA' ? 'emerald' : 'primary'} />
                    <StatusBadge label={r.isOpenMarket === false ? 'Invitación Directa' : 'Mercado Abierto'} tone="neutral" />
                    <StatusBadge label={r.sourceModule || 'COMPRAS'} tone="neutral" />
                  </div>
                  <div className="text-sm font-bold">{r.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    {r.buyerName} · Zona: {r.deliveryZone || '—'} · Requerida: {r.requiredDate || '—'} · {r.items?.length || 0} ítem(s)
                    {r.awardedVendorName ? ` · Adjudicada a: ${r.awardedVendorName}` : ''}
                  </div>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <button
                    type="button"
                    onClick={() => void openRfqComparison(r)}
                    className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-[11px] font-bold text-kalpe-primaryInk"
                  >
                    <Scale className="h-3.5 w-3.5" /> Ver Ofertas y Adjudicar
                  </button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* 4. ORDERS */}
      {tab === 'orders' && (
        filteredOrders.length === 0 ? (
          <EmptyState title="Sin órdenes B2B" subtitle="Envía una orden desde el Catálogo B2B o adjudica una licitación RFQ." />
        ) : (
          <div className="space-y-2.5">
            {filteredOrders.map((o: MarketOrder) => {
              const isVendorOwner = o.vendorOwnerUid === user.uid;
              return (
                <div key={o.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-bold text-kalpe-primary">{o.orderCode || o.id}</span>
                      <StatusBadge label={o.status || 'ENVIADA'} tone={o.status === 'ENTREGADA' || o.status === 'FACTURADA' ? 'emerald' : o.status === 'CANCELADA' || o.status === 'RECHAZADA_PROVEEDOR' ? 'crimson' : 'amber'} />
                      {o.buyerRating ? <StatusBadge label={`Calificación ${o.buyerRating} ★`} tone="amber" /> : null}
                    </div>
                    <div className="font-bold">{o.buyerName} → {o.vendorName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      {o.deliveryAddress || 'Sin dirección'} · {o.paymentTerms || 'CONTADO'}
                      {o.buyerRatingNotes ? ` · "${o.buyerRatingNotes}"` : ''}
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="mr-2 font-mono text-sm font-bold text-kalpe-emerald">{formatUsd(o.totalUsd || 0)}</div>
                    {isVendorOwner && o.status === 'ENVIADA' && (
                      <button type="button" onClick={() => void updateMarketOrderStatus(db, o, 'ACEPTADA_PROVEEDOR').then(() => onNotify('Orden aceptada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white">Aceptar Pedido</button>
                    )}
                    {isVendorOwner && o.status === 'ACEPTADA_PROVEEDOR' && (
                      <button type="button" onClick={() => void updateMarketOrderStatus(db, o, 'EN_DESPACHO').then(() => onNotify('En despacho.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 font-bold text-kalpe-primaryInk">Despachar</button>
                    )}
                    {o.buyerWorkspaceId === wsId && (o.status === 'EN_DESPACHO' || o.status === 'FACTURADA') && getRoleCapabilities(snapshot.workspace, user.uid, role).canUpdateMarketOrdersAsBuyer && (
                      <button
                        type="button"
                        onClick={() => { setRateOrderTarget(o); setRateStars(5); setRateNotes(''); }}
                        className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Confirmar Entrega y Calificar
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 5. VENDOR PORTAL */}
      {tab === 'portal' && (
        !myVendorProfile ? (
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-sm font-bold"><Store className="h-4 w-4 text-kalpe-primary" /> Registrar Mi Empresa como Proveedor B2B en Kálpe Market</div>
              {onOpenVendorPortal && (
                <button type="button" onClick={onOpenVendorPortal} className="flex items-center gap-1 rounded-xl border border-kalpe-teal px-3 py-1.5 text-xs font-bold text-kalpe-teal">
                  <ExternalLink className="h-3.5 w-3.5" /> Ir al Portal Independiente
                </button>
              )}
            </div>
            <form onSubmit={handleRegisterVendor} className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-3">
                <Field label="Razón Social *"><input required value={vName} onChange={(e) => setVName(e.target.value)} className={inputCls} /></Field>
                <Field label="RIF *"><input required value={vRif} onChange={(e) => setVRif(e.target.value)} className={inputCls} /></Field>
                <Field label="Tipo de oferta">
                  <select value={vType} onChange={(e) => setVType(e.target.value as MarketVendor['vendorType'])} className={inputCls}>
                    <option value="PRODUCTOS">Productos / Insumos</option><option value="SERVICIOS">Servicios</option><option value="MAQUINARIA">Maquinaria / Equipos</option><option value="MIXTO">Mixto</option>
                  </select>
                </Field>
                <Field label="Teléfono"><input value={vPhone} onChange={(e) => setVPhone(e.target.value)} className={inputCls} /></Field>
                <Field label="Zonas cobertura (coma)"><input value={vZones} onChange={(e) => setVZones(e.target.value)} className={inputCls} /></Field>
              </div>
              <div className="flex gap-2">
                <div className="flex-1"><Field label="Dirección comercial"><input value={vAddr} onChange={(e) => setVAddr(e.target.value)} className={inputCls} /></Field></div>
                <button type="button" onClick={() => setVPinOpen(true)} className="mt-5 flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primary"><MapPin className="h-3.5 w-3.5" /> Pin Mapa</button>
              </div>
              <Field label="Descripción comercial"><textarea rows={2} value={vDesc} onChange={(e) => setVDesc(e.target.value)} className={inputCls} /></Field>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2.5 text-xs font-bold text-kalpe-primaryInk">Activar Mi Portal Proveedor</button>
            </form>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-primary/60 bg-kalpe-surface p-5 sm:flex-row sm:items-center">
              <div>
                <div className="flex items-center gap-2"><Globe2 className="h-4 w-4 text-kalpe-primary" /><span className="text-base font-extrabold">{myVendorProfile.companyName}</span><StatusBadge label={myVendorProfile.verifiedStatus} tone="primary" /></div>
                <div className="mt-1 text-xs text-kalpe-inkMuted">RIF {myVendorProfile.rif} · TrustScore {myVendorProfile.trustScore} · {myVendorProfile.coverageZones.join(', ')}</div>
              </div>
              <div className="flex flex-wrap gap-2">
                {onOpenVendorPortal && (
                  <button type="button" onClick={onOpenVendorPortal} className="flex items-center gap-1.5 rounded-xl border border-kalpe-teal px-3.5 py-2 text-xs font-bold text-kalpe-teal">
                    <ExternalLink className="h-3.5 w-3.5" /> Portal Proveedor Completo
                  </button>
                )}
                <button type="button" onClick={() => setListModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"><Package className="h-3.5 w-3.5" /> Nueva Publicación</button>
              </div>
            </div>
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {snapshot.marketListings.filter((l) => l.vendorId === myVendorProfile.id).map((l) => (
                <div key={l.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="font-mono font-bold text-kalpe-primary">{l.sku}</div>
                  <div className="text-sm font-bold">{l.title}</div>
                  <div className="mt-1 font-mono font-bold text-kalpe-emerald">{formatUsd(l.publicPriceUsd)} ({l.uom})</div>
                </div>
              ))}
            </div>
          </div>
        )
      )}

      {/* Order Modal */}
      <ModalDialog open={Boolean(buyListing)} title={`Orden B2B — ${buyListing?.title || ''}`} size="sm" onClose={() => setBuyListing(null)}>
        {buyListing && (() => {
          const pricing = getEffectiveListingPrice(buyListing);
          const qtyNum = Math.max(buyListing.minQty || 1, parseFloat(buyQty) || 1);
          return (
            <form onSubmit={handleOrder} className="space-y-3 text-xs">
              <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-2.5">
                <div>Proveedor: <strong>{buyListing.vendorName}</strong></div>
                <div>
                  Precio unit: <strong className="text-kalpe-emerald">{formatUsd(pricing.unitUsd)}</strong>
                  {pricing.isVip && <span className="ml-1.5 rounded bg-kalpe-amber-soft px-1.5 py-0.5 text-[10px] font-bold text-kalpe-amber">{pricing.vipLabel}</span>}
                </div>
                <div className="mt-1 font-mono font-bold">Est. Subtotal: {formatUsd(pricing.unitUsd * qtyNum)}</div>
              </div>
              <Field label="Cantidad *"><input required type="number" min={buyListing.minQty || 1} value={buyQty} onChange={(e) => setBuyQty(e.target.value)} className={inputCls} /></Field>
              <Field label="Dirección de entrega *"><input required value={buyAddr} onChange={(e) => setBuyAddr(e.target.value)} className={inputCls} /></Field>
              <div className="flex justify-end gap-2">
                <button type="button" onClick={() => setBuyListing(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
                <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Enviar Orden B2B</button>
              </div>
            </form>
          );
        })()}
      </ModalDialog>

      {/* Multi-Item RFQ Modal */}
      <ModalDialog open={rfqModal} title="Publicar Licitación Corporativa (RFQ Multi-Ítem)" size="xl" onClose={() => setRfqModal(false)}>
        <form onSubmit={handleCreateRfq} className="space-y-3 text-xs">
          <Field label="Título licitación *"><input required value={rTitle} onChange={(e) => setRTitle(e.target.value)} placeholder="Ej: Dotación Mensual Químicos e Insumos Mayo" className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Categoría"><input value={rCat} onChange={(e) => setRCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Zona entrega"><input value={rZone} onChange={(e) => setRZone(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha requerida"><input type="date" value={rDate} onChange={(e) => setRDate(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 space-y-2">
            <div className="font-bold">Alcance de la Licitación</div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setROpenMarket(true)}
                className={`rounded-lg border px-3 py-1.5 font-bold ${rOpenMarket ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
              >
                Mercado Abierto (Todos los proveedores B2B)
              </button>
              <button
                type="button"
                onClick={() => setROpenMarket(false)}
                className={`rounded-lg border px-3 py-1.5 font-bold ${!rOpenMarket ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
              >
                Invitación Directa ({rInvitedVendorIds.length} seleccionados)
              </button>
            </div>
            {!rOpenMarket && (
              <div className="flex flex-wrap gap-1.5 pt-1">
                {connectedVendors.length === 0 ? (
                  <span className="text-[11px] text-kalpe-amber">Conecta al menos un proveedor en la pestaña Proveedores para invitación directa.</span>
                ) : (
                  connectedVendors.map((v) => {
                    const checked = rInvitedVendorIds.includes(v.id);
                    return (
                      <button
                        key={v.id}
                        type="button"
                        onClick={() => setRInvitedVendorIds((prev) => checked ? prev.filter((id) => id !== v.id) : [...prev, v.id])}
                        className={`rounded-lg border px-2.5 py-1 text-[11px] font-semibold ${checked ? 'border-kalpe-emerald bg-kalpe-emerald text-white' : 'border-kalpe-border bg-kalpe-surface'}`}
                      >
                        {checked ? '✓ ' : '+ '}{v.companyName}
                      </button>
                    );
                  })
                )}
              </div>
            )}
          </div>

          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-bold">Ítems Solicitados ({rItems.length})</span>
              <div className="flex items-center gap-2">
                <select
                  value={rErpPickSku}
                  onChange={(e) => {
                    const p = companyProducts.find((x) => x.sku === e.target.value);
                    if (p) {
                      setRItems((prev) => [...prev, { sku: p.sku, description: p.description, uom: p.uom || 'UND', quantity: Math.max(1, p.minStock || 10) }]);
                    }
                    setRErpPickSku('');
                  }}
                  className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2 py-1 text-[11px]"
                >
                  <option value="">+ Agregar desde Inventario ERP</option>
                  {companyProducts.map((p) => <option key={p.id} value={p.sku}>{p.sku} — {p.description}</option>)}
                </select>
                <button
                  type="button"
                  onClick={() => setRItems((prev) => [...prev, { sku: `ITEM-${prev.length + 1}`, description: '', uom: 'UND', quantity: 1 }])}
                  className="rounded-lg border border-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primary"
                >
                  + Línea Manual
                </button>
              </div>
            </div>
            <div className="space-y-2">
              {rItems.map((it, idx) => (
                <div key={idx} className="grid items-center gap-2 sm:grid-cols-12">
                  <input value={it.sku} onChange={(e) => setRItems((prev) => prev.map((x, i) => (i === idx ? { ...x, sku: e.target.value } : x)))} placeholder="SKU" className={`${inputCls} font-mono sm:col-span-2`} />
                  <input required value={it.description} onChange={(e) => setRItems((prev) => prev.map((x, i) => (i === idx ? { ...x, description: e.target.value } : x)))} placeholder="Descripción del producto o servicio *" className={`${inputCls} sm:col-span-6`} />
                  <input value={it.uom} onChange={(e) => setRItems((prev) => prev.map((x, i) => (i === idx ? { ...x, uom: e.target.value } : x)))} placeholder="UND" className={`${inputCls} sm:col-span-2`} />
                  <input type="number" min="1" value={it.quantity} onChange={(e) => setRItems((prev) => prev.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x)))} className={`${inputCls} text-right font-mono sm:col-span-1`} />
                  <button type="button" onClick={() => setRItems((prev) => prev.filter((_, i) => i !== idx))} className="justify-self-end text-kalpe-crimson sm:col-span-1"><Trash2 className="h-4 w-4" /></button>
                </div>
              ))}
            </div>
          </div>

          <Field label="Notas / Especificaciones técnicas"><input value={rNotes} onChange={(e) => setRNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRfqModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Publicar RFQ</button>
          </div>
        </form>
      </ModalDialog>

      {/* RFQ Comparison Matrix & Adjudication Dialog */}
      <ModalDialog
        open={Boolean(compareRfq)}
        title={`Matriz Comparativa de Ofertas — ${compareRfq?.rfqCode || ''}`}
        subtitle={compareRfq?.title}
        size="xl"
        onClose={() => setCompareRfq(null)}
      >
        {compareRfq && (
          <div className="space-y-4 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
              <div>
                <strong>{compareRfq.items?.length || 0} ítem(s)</strong> · Zona: {compareRfq.deliveryZone || '—'} · Requerida: {compareRfq.requiredDate || '—'}
              </div>
              <StatusBadge label={compareRfq.status || 'ABIERTA'} tone={compareRfq.status === 'ADJUDICADA' ? 'emerald' : 'primary'} />
            </div>

            {compareLoading ? (
              <div className="py-10 text-center text-kalpe-inkMuted">Cargando cotizaciones de proveedores...</div>
            ) : compareQuotes.length === 0 ? (
              <EmptyState title="Aún sin ofertas recibidas" subtitle="Los proveedores B2B pueden responder esta licitación desde su Portal de Proveedores." />
            ) : (
              <div className="overflow-x-auto rounded-xl border border-kalpe-border">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                    <tr>
                      <th className="px-3 py-2.5">Proveedor</th>
                      <th className="px-3 py-2.5">Entrega</th>
                      <th className="px-3 py-2.5">Condición</th>
                      <th className="px-3 py-2.5 text-right">Subtotal</th>
                      <th className="px-3 py-2.5 text-right">IVA</th>
                      <th className="px-3 py-2.5 text-right">Flete</th>
                      <th className="px-3 py-2.5 text-right">Total USD</th>
                      <th className="px-3 py-2.5 text-right">Adjudicación</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-kalpe-border">
                    {compareQuotes.map((q, idx) => {
                      const isBest = idx === 0;
                      const isWinner = compareRfq.awardedVendorId === q.vendorId || q.status === 'ADJUDICADA';
                      return (
                        <tr key={q.id} className={isBest ? 'bg-kalpe-emerald-soft/20' : ''}>
                          <td className="px-3 py-2.5">
                            <div className="flex items-center gap-1.5 font-bold">
                              {q.vendorName}
                              {isBest && <StatusBadge label="MEJOR PRECIO" tone="emerald" />}
                              {isWinner && <StatusBadge label="ADJUDICADA" tone="primary" />}
                            </div>
                            {q.notes && <div className="text-[10px] text-kalpe-inkMuted">{q.notes}</div>}
                          </td>
                          <td className="px-3 py-2.5">{q.deliveryDays} día(s)</td>
                          <td className="px-3 py-2.5">{q.paymentTerms || 'CONTADO'}</td>
                          <td className="px-3 py-2.5 text-right font-mono">{formatUsd(q.subtotalUsd)}</td>
                          <td className="px-3 py-2.5 text-right font-mono">{formatUsd(q.ivaUsd)}</td>
                          <td className="px-3 py-2.5 text-right font-mono">{formatUsd(q.freightUsd)}</td>
                          <td className="px-3 py-2.5 text-right font-mono font-extrabold text-kalpe-primary">{formatUsd(q.totalUsd)}</td>
                          <td className="px-3 py-2.5 text-right">
                            {compareRfq.status !== 'ADJUDICADA' ? (
                              <button
                                type="button"
                                disabled={busy}
                                onClick={() => void handleAwardQuote(q)}
                                className="inline-flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"
                              >
                                <Award className="h-3.5 w-3.5" /> Adjudicar y Generar OC
                              </button>
                            ) : (
                              <span className="text-[11px] text-kalpe-inkMuted">{isWinner ? 'Ganadora' : 'Cerrada'}</span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}
      </ModalDialog>

      {/* Buyer Confirm Delivery + 1-5 Star Rating Dialog */}
      <ModalDialog open={Boolean(rateOrderTarget)} title={`Confirmar Entrega — ${rateOrderTarget?.orderCode || ''}`} size="sm" onClose={() => setRateOrderTarget(null)}>
        {rateOrderTarget && (
          <form onSubmit={handleConfirmDeliveryWithRating} className="space-y-4 text-xs">
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
              Proveedor: <strong>{rateOrderTarget.vendorName}</strong> · Monto: <strong>{formatUsd(rateOrderTarget.totalUsd || 0)}</strong>
            </div>
            <Field label="Calificación del servicio y puntualidad">
              <div className="flex items-center gap-1.5 py-1">
                {[1, 2, 3, 4, 5].map((n) => (
                  <button
                    key={n}
                    type="button"
                    onClick={() => setRateStars(n)}
                    className={`rounded-lg border p-2 ${n <= rateStars ? 'border-kalpe-amber bg-kalpe-amber-soft text-kalpe-amber' : 'border-kalpe-border text-kalpe-inkMuted'}`}
                  >
                    <Star className={`h-4 w-4 ${n <= rateStars ? 'fill-current' : ''}`} />
                  </button>
                ))}
                <span className="ml-2 font-bold">{rateStars} / 5</span>
              </div>
            </Field>
            <Field label="Comentario de recepción (opcional)">
              <textarea rows={2} value={rateNotes} onChange={(e) => setRateNotes(e.target.value)} placeholder="Mercancía recibida conforme y a tiempo..." className={inputCls} />
            </Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setRateOrderTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">Confirmar y Calificar</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* Publish Listing Modal */}
      <ModalDialog open={listModal} title="Publicar en Vitrina Kálpe Market" size="md" onClose={() => setListModal(false)}>
        <form onSubmit={handlePublishListing} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo"><select value={lType} onChange={(e) => setLType(e.target.value as MarketListing['itemType'])} className={inputCls}><option value="PRODUCTO">Producto</option><option value="SERVICIO">Servicio</option><option value="ALQUILER_MAQUINARIA">Alquiler Maquinaria</option></select></Field>
            <Field label="SKU *"><input required value={lSku} onChange={(e) => setLSku(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Título publicación *"><input required value={lTitle} onChange={(e) => setLTitle(e.target.value)} className={inputCls} /></Field>
          <Field label="Descripción"><input value={lDesc} onChange={(e) => setLDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Categoría"><input value={lCat} onChange={(e) => setLCat(e.target.value)} className={inputCls} /></Field>
            <Field label="UOM"><input value={lUom} onChange={(e) => setLUom(e.target.value)} className={inputCls} /></Field>
            <Field label="Precio USD"><input type="number" step="0.01" value={lPrice} onChange={(e) => setLPrice(e.target.value)} className={inputCls} /></Field>
            <Field label="Cant. Mín."><input type="number" min="1" value={lMin} onChange={(e) => setLMin(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Modalidad"><select value={lMode} onChange={(e) => setLMode(e.target.value as MarketListing['priceMode'])} className={inputCls}><option value="PRECIO_FIJO">Precio Fijo</option><option value="SOLO_COTIZAR">Solo Cotizar</option></select></Field>
            <Field label="Disponibilidad"><select value={lAvail} onChange={(e) => setLAvail(e.target.value as MarketListing['availability'])} className={inputCls}><option value="EN_STOCK">En Stock</option><option value="BAJO_PEDIDO">Bajo Pedido</option><option value="AGOTADO">Agotado</option></select></Field>
          </div>
          <label className="flex items-center gap-2"><input type="checkbox" checked={lIva} onChange={(e) => setLIva(e.target.checked)} /> Precio incluye IVA</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setListModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Publicar</button>
          </div>
        </form>
      </ModalDialog>

      <LocationPinPickerModal
        open={vPinOpen}
        title="Ubicación Proveedor Kálpe Market"
        initialLat={vLat}
        initialLng={vLng}
        initialAddress={vAddr}
        onClose={() => setVPinOpen(false)}
        onSelect={(loc) => { setVLat(loc.lat); setVLng(loc.lng); setVAddr(loc.address); setVMaps(loc.mapsUrl); setVPinOpen(false); }}
      />
    </div>
  );
};
