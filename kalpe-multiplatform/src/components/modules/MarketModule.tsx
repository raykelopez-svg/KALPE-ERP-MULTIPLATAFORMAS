import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Building2,
  CheckCircle2,
  Globe2,
  MapPin,
  Package,
  Plus,
  ShoppingBag,
  Sparkles,
  Store,
} from 'lucide-react';
import type { ErpRole, ErpSnapshot, MarketListing, MarketOrder, MarketVendor } from '../../lib/types';
import {
  createMarketConnection,
  createMarketOrderFromListing,
  createMarketRfq,
  publishMarketListing,
  registerMarketVendor,
  updateMarketOrderStatus,
} from '../../lib/erpService';
import { formatUsd, normalizeSearch, todayIso } from '../../lib/formatters';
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
}

export const MarketModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'catalog' | 'vendors' | 'rfqs' | 'orders' | 'portal'>('catalog');
  const [search, setSearch] = useState('');
  const [busy, setBusy] = useState(false);

  // Order modal from listing
  const [buyListing, setBuyListing] = useState<MarketListing | null>(null);
  const [buyQty, setBuyQty] = useState('1');
  const [buyAddr, setBuyAddr] = useState(company?.fiscalAddress || '');

  // RFQ Modal
  const [rfqModal, setRfqModal] = useState(false);
  const [rTitle, setRTitle] = useState('');
  const [rCat, setRCat] = useState('LIMPIEZA Y MANTENIMIENTO');
  const [rZone, setRZone] = useState('Caracas / Miranda');
  const [rDate, setRDate] = useState(todayIso());
  const [rNotes, setRNotes] = useState('');
  const [rItemDesc, setRItemDesc] = useState('');
  const [rItemSku, setRItemSku] = useState('INS-001');
  const [rItemQty, setRItemQty] = useState('10');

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

  const myVendorProfile = useMemo(
    () => snapshot.marketVendors.find((v) => v.ownerUid === user.uid),
    [snapshot.marketVendors, user.uid]
  );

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

  const handleOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!buyListing || !company || !wsId) return;
    const qty = Math.max(buyListing.minQty || 1, parseFloat(buyQty) || 1);
    const vendor = snapshot.marketVendors.find((v) => v.id === buyListing.vendorId);
    setBusy(true);
    try {
      const code = await createMarketOrderFromListing(db, wsId, company, buyListing, vendor, qty, buyAddr);
      onNotify(`Orden B2B ${code} enviada a ${buyListing.vendorName}.`);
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
    setBusy(true);
    try {
      const code = await createMarketRfq(db, user, wsId, company.name, {
        title: rTitle,
        category: rCat,
        deliveryZone: rZone,
        requiredDate: rDate,
        notes: rNotes,
        sourceModule: 'COMPRAS',
        items: [{ sku: rItemSku.toUpperCase(), description: rItemDesc, uom: 'UND', quantity: parseFloat(rItemQty) || 1 }],
      });
      onNotify(`Licitación RFQ ${code} publicada en Kalpe Market.`);
      setRfqModal(false);
      setRTitle('');
      setRItemDesc('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error publicando RFQ', 'error');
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
        title="Kalpe Market B2B y Portal de Proveedores"
        subtitle="Vitrina corporativa, red de proveedores verificados, licitaciones RFQ y portal de ventas B2B"
        actions={
          <>
            <button type="button" onClick={() => setRfqModal(true)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
              <Sparkles className="h-3.5 w-3.5" /> Publicar Licitación RFQ
            </button>
            {myVendorProfile && (
              <button type="button" onClick={() => setListModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                <Plus className="h-3.5 w-3.5" /> Publicar en Vitrina
              </button>
            )}
          </>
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
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar producto, proveedor, SKU o zona..." />
      )}

      {/* 1. CATALOG */}
      {tab === 'catalog' && (
        filteredListings.length === 0 ? (
          <EmptyState title="Vitrina B2B vacía" subtitle="Publica productos desde tu Portal Proveedor o espera catálogos de la red." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredListings.map((m) => (
              <div key={m.id} className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <span className="font-mono text-[11px] font-bold text-kalpe-primary">{m.sku}</span>
                    <StatusBadge label={m.availability} tone={m.availability === 'EN_STOCK' ? 'emerald' : m.availability === 'BAJO_PEDIDO' ? 'amber' : 'crimson'} />
                  </div>
                  <div className="mt-1 text-sm font-bold">{m.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{m.vendorName} {m.vendorVerified ? '✓ Verificado' : ''} · {m.category}</div>
                  {m.description && <p className="mt-1.5 text-[11px] text-kalpe-inkMuted">{m.description}</p>}
                </div>
                <div className="mt-3 flex items-center justify-between border-t border-kalpe-border pt-2.5">
                  <div>
                    <div className="font-mono text-base font-extrabold text-kalpe-emerald">
                      {m.priceMode === 'SOLO_COTIZAR' ? 'Solo Cotizar' : formatUsd(m.publicPriceUsd)}
                    </div>
                    <div className="text-[10px] text-kalpe-inkMuted">Mín: {m.minQty || 1} {m.uom}</div>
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
            ))}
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
              return (
                <div key={v.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <Building2 className="h-4 w-4 text-kalpe-primary" />
                        <span className="text-sm font-bold">{v.companyName}</span>
                      </div>
                      <div className="font-mono text-[11px] text-kalpe-inkMuted">RIF {v.rif} · {v.vendorType} · Score {v.trustScore}</div>
                    </div>
                    <StatusBadge label={v.verifiedStatus} tone={v.verifiedStatus === 'VERIFICADO' ? 'emerald' : 'amber'} />
                  </div>
                  <div className="mt-2 text-[11px] text-kalpe-inkMuted">
                    <div>Zonas: {v.coverageZones.join(', ') || 'Nacional'} · Logística: {v.logisticsMode}</div>
                    <div>Condiciones: {v.paymentTerms} · Tel: {v.phone || '—'}</div>
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
                    {conn ? (
                      <StatusBadge label={`Estado: ${conn.status}${conn.vipDiscountPercent > 0 ? ` (-${conn.vipDiscountPercent}%)` : ''}`} tone="emerald" />
                    ) : (
                      <div className="flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => void createMarketConnection(db, wsId, company?.name || '', v, false).then(() => onNotify('Proveedor conectado.'))} className="rounded-lg border border-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">Conectar</button>
                        <button type="button" disabled={busy} onClick={() => void createMarketConnection(db, wsId, company?.name || '', v, true).then(() => onNotify('Solicitud VIP enviada.'))} className="rounded-lg bg-kalpe-amber px-2.5 py-1 text-[11px] font-bold text-slate-950">Solicitar VIP</button>
                      </div>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 3. RFQs */}
      {tab === 'rfqs' && (
        snapshot.marketRfqs.length === 0 ? (
          <EmptyState title="Sin licitaciones RFQ" subtitle="Publica una solicitud abierta para recibir cotizaciones de múltiples proveedores B2B." />
        ) : (
          <div className="space-y-2.5">
            {snapshot.marketRfqs.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{r.rfqCode || r.id}</span>
                    <StatusBadge label={r.status || 'ABIERTA'} tone={r.status === 'ADJUDICADA' ? 'emerald' : 'primary'} />
                    <StatusBadge label={r.sourceModule || 'COMPRAS'} tone="neutral" />
                  </div>
                  <div className="mt-1 text-sm font-bold">{r.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{r.buyerName} · Zona: {r.deliveryZone || '—'} · Requerida: {r.requiredDate || '—'}</div>
                </div>
                <div className="text-right text-[11px] text-kalpe-inkMuted">{r.items?.length || 0} ítem(s)</div>
              </div>
            ))}
          </div>
        )
      )}

      {/* 4. ORDERS */}
      {tab === 'orders' && (
        snapshot.marketOrders.length === 0 ? (
          <EmptyState title="Sin órdenes B2B" subtitle="Envía una orden desde el Catálogo B2B o gestiona las órdenes recibidas en tu Portal." />
        ) : (
          <div className="space-y-2.5">
            {snapshot.marketOrders.map((o: MarketOrder) => {
              const isVendorOwner = o.vendorOwnerUid === user.uid;
              return (
                <div key={o.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono font-bold text-kalpe-primary">{o.orderCode || o.id}</span>
                      <StatusBadge label={o.status || 'ENVIADA'} tone={o.status === 'ENTREGADA' || o.status === 'FACTURADA' ? 'emerald' : o.status === 'CANCELADA' || o.status === 'RECHAZADA_PROVEEDOR' ? 'crimson' : 'amber'} />
                    </div>
                    <div className="mt-1 font-bold">{o.buyerName} → {o.vendorName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{o.deliveryAddress || 'Sin dirección'} · {o.paymentTerms || 'CONTADO'}</div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="mr-2 font-mono text-sm font-bold text-kalpe-emerald">{formatUsd(o.totalUsd || 0)}</div>
                    {isVendorOwner && o.status === 'ENVIADA' && (
                      <button type="button" onClick={() => void updateMarketOrderStatus(db, o, 'ACEPTADA_PROVEEDOR').then(() => onNotify('Orden aceptada.'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white">Aceptar Pedido</button>
                    )}
                    {isVendorOwner && o.status === 'ACEPTADA_PROVEEDOR' && (
                      <button type="button" onClick={() => void updateMarketOrderStatus(db, o, 'EN_DESPACHO').then(() => onNotify('En despacho.'))} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 font-bold text-kalpe-primaryInk">Despachar</button>
                    )}
                    {o.buyerWorkspaceId === wsId && (o.status === 'EN_DESPACHO' || o.status === 'FACTURADA') && (
                      <button type="button" onClick={() => void updateMarketOrderStatus(db, o, 'ENTREGADA').then(() => onNotify('Recepción confirmada.'))} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Confirmar Entrega</button>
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
            <div className="mb-3 flex items-center gap-2 text-sm font-bold"><Store className="h-4 w-4 text-kalpe-primary" /> Registrar Mi Empresa como Proveedor B2B en Kalpe Market</div>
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
              <button type="button" onClick={() => setListModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"><Package className="h-3.5 w-3.5" /> Nueva Publicación</button>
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
        {buyListing && (
          <form onSubmit={handleOrder} className="space-y-3 text-xs">
            <div>Proveedor: <strong>{buyListing.vendorName}</strong> · Precio unit: <strong>{formatUsd(buyListing.publicPriceUsd)}</strong></div>
            <Field label="Cantidad *"><input required type="number" min={buyListing.minQty || 1} value={buyQty} onChange={(e) => setBuyQty(e.target.value)} className={inputCls} /></Field>
            <Field label="Dirección de entrega *"><input required value={buyAddr} onChange={(e) => setBuyAddr(e.target.value)} className={inputCls} /></Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setBuyListing(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Enviar Orden B2B</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* RFQ Modal */}
      <ModalDialog open={rfqModal} title="Publicar Licitación Abierta (RFQ)" size="md" onClose={() => setRfqModal(false)}>
        <form onSubmit={handleCreateRfq} className="space-y-3 text-xs">
          <Field label="Título licitación *"><input required value={rTitle} onChange={(e) => setRTitle(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Categoría"><input value={rCat} onChange={(e) => setRCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Zona entrega"><input value={rZone} onChange={(e) => setRZone(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha requerida"><input type="date" value={rDate} onChange={(e) => setRDate(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="SKU / Ref"><input required value={rItemSku} onChange={(e) => setRItemSku(e.target.value)} className={inputCls} /></Field>
            <Field label="Ítem principal *"><input required value={rItemDesc} onChange={(e) => setRItemDesc(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad"><input type="number" min="1" value={rItemQty} onChange={(e) => setRItemQty(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Notas / Especificaciones"><input value={rNotes} onChange={(e) => setRNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRfqModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Publicar RFQ</button>
          </div>
        </form>
      </ModalDialog>

      {/* Publish Listing Modal */}
      <ModalDialog open={listModal} title="Publicar en Vitrina Kalpe Market" size="md" onClose={() => setListModal(false)}>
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
        title="Ubicación Proveedor Kalpe Market"
        initialLat={vLat}
        initialLng={vLng}
        initialAddress={vAddr}
        onClose={() => setVPinOpen(false)}
        onSelect={(loc) => { setVLat(loc.lat); setVLng(loc.lng); setVAddr(loc.address); setVMaps(loc.mapsUrl); setVPinOpen(false); }}
      />
    </div>
  );
};
