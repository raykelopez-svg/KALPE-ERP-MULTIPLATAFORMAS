import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import {
  ArrowLeftRight,
  Download,
  Edit3,
  ExternalLink,
  History,
  Plus,
  QrCode,
  Trash2,
} from 'lucide-react';
import type {
  ClientSite,
  Company,
  ErpRole,
  ErpSnapshot,
  Product,
  Supplier,
} from '../../lib/types';
import {
  adjustProductStock,
  createClientSite,
  createCompany,
  createProduct,
  createSupplier,
  deleteClientSite,
  deleteProduct,
  deleteSupplier,
  updateClientSite,
  updateCompany,
  updateProduct,
  updateSupplier,
} from '../../lib/erpService';
import {
  belongsToCompanyInviteCode,
  classifyProductRubro,
  exportRowsToCsv,
  formatQty,
  formatTimestamp,
  formatUsd,
  normalizeSearch,
} from '../../lib/formatters';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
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
  onRequestSwitchCompany?: (company: Company) => Promise<void>;
}

export const CatalogsModule: React.FC<Props> = ({
  db,
  user,
  role,
  snapshot,
  onNotify,
  onRequestSwitchCompany,
}) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'inventory' | 'companies' | 'clients' | 'suppliers' | 'kardex'>('inventory');
  const [search, setSearch] = useState('');
  const [rubroFilter, setRubroFilter] = useState('TODOS');
  const [lowOnly, setLowOnly] = useState(false);
  const [clientActiveFilter, setClientActiveFilter] = useState<'TODOS' | 'ACTIVOS' | 'INACTIVOS'>('TODOS');
  const [kardexTypeFilter, setKardexTypeFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  // Modals
  const [prodModal, setProdModal] = useState(false);
  const [editProd, setEditProd] = useState<Product | null>(null);
  const [adjustProd, setAdjustProd] = useState<Product | null>(null);
  const [kardexProd, setKardexProd] = useState<Product | null>(null);
  const [delProd, setDelProd] = useState<Product | null>(null);

  const [cmpModal, setCmpModal] = useState(false);
  const [editCmp, setEditCmp] = useState<Company | null>(null);
  const [qrCmp, setQrCmp] = useState<Company | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState('');

  const [cliModal, setCliModal] = useState(false);
  const [editCli, setEditCli] = useState<ClientSite | null>(null);
  const [delCli, setDelCli] = useState<ClientSite | null>(null);

  const [supModal, setSupModal] = useState(false);
  const [editSup, setEditSup] = useState<Supplier | null>(null);
  const [delSup, setDelSup] = useState<Supplier | null>(null);

  // Product form
  const [pSku, setPSku] = useState('');
  const [pCat, setPCat] = useState('GENERAL');
  const [pDesc, setPDesc] = useState('');
  const [pUom, setPUom] = useState('UND');
  const [pIva, setPIva] = useState<0 | 16>(16);
  const [pCost, setPCost] = useState('0');
  const [pMin, setPMin] = useState('0');
  const [pStock, setPStock] = useState('0');
  const [pSpecs, setPSpecs] = useState('');
  const [adjDelta, setAdjDelta] = useState('0');
  const [adjReason, setAdjReason] = useState('');

  // Company form
  const [cName, setCName] = useState('');
  const [cShort, setCShort] = useState('');
  const [cRif, setCRif] = useState('');
  const [cAddr, setCAddr] = useState('');
  const [cWh, setCWh] = useState('Almacén Principal');
  const [cWhPct, setCWhPct] = useState<0 | 75 | 100>(75);
  const [cPreNe, setCPreNe] = useState('NE');
  const [cPreOc, setCPreOc] = useState('OC');
  const [cFooter, setCFooter] = useState('');

  // Client form
  const [clName, setClName] = useState('');
  const [clAddr, setClAddr] = useState('');
  const [clContact, setClContact] = useState('');
  const [clPhone, setClPhone] = useState('');
  const [clMaps, setClMaps] = useState('');
  const [clLeader, setClLeader] = useState('');
  const [clOps, setClOps] = useState('0');
  const [clDot, setClDot] = useState('');
  const [clActive, setClActive] = useState(true);

  // Supplier form
  const [sName, setSName] = useState('');
  const [sRif, setSRif] = useState('');
  const [sTerms, setSTerms] = useState('CONTADO');
  const [sIva, setSIva] = useState(false);
  const [sMin, setSMin] = useState('0');
  const [sLog, setSLog] = useState<Supplier['logisticsMode']>('DELIVERY_GRATIS');
  const [sFreight, setSFreight] = useState('0');
  const [sCorr, setSCorr] = useState('');
  const [sPhone, setSPhone] = useState('');
  const [sWa, setSWa] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyKardex = useMemo(() => snapshot.kardex.filter((k) => k.companyId === cid), [snapshot.kardex, cid]);

  const filteredProducts = useMemo(() => {
    const q = normalizeSearch(search);
    return companyProducts.filter((p) => {
      if (lowOnly && p.currentStock > p.minStock) return false;
      if (rubroFilter !== 'TODOS' && classifyProductRubro(p).key !== rubroFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${p.sku} ${p.description} ${p.category} ${p.specs}`).includes(q);
    });
  }, [companyProducts, search, rubroFilter, lowOnly]);

  const filteredClients = useMemo(() => {
    const q = normalizeSearch(search);
    return companyClients.filter((c) => {
      if (clientActiveFilter === 'ACTIVOS' && c.active === false) return false;
      if (clientActiveFilter === 'INACTIVOS' && c.active !== false) return false;
      if (!q) return true;
      return normalizeSearch(`${c.name} ${c.address} ${c.contactName} ${c.assignedLeaderName}`).includes(q);
    });
  }, [companyClients, search, clientActiveFilter]);

  const filteredSuppliers = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.suppliers.filter(
      (s) => !q || normalizeSearch(`${s.name} ${s.rif} ${s.corridor} ${s.phone} ${s.category}`).includes(q)
    );
  }, [snapshot.suppliers, search]);

  const filteredKardex = useMemo(() => {
    const q = normalizeSearch(search);
    return companyKardex.filter((k) => {
      if (kardexTypeFilter !== 'TODOS' && k.movementType !== kardexTypeFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${k.productSku} ${k.productName} ${k.documentRef} ${k.notes} ${k.actorName}`).includes(q);
    });
  }, [companyKardex, search, kardexTypeFilter]);

  const activeCompanyCodes = useMemo(
    () => (c: Company | null) =>
      snapshot.inviteCodes.filter((code) => code.active && belongsToCompanyInviteCode(code, c)),
    [snapshot.inviteCodes]
  );

  useEffect(() => {
    if (!qrCmp) {
      setQrDataUrl('');
      return;
    }
    const primaryCode = activeCompanyCodes(qrCmp)[0];
    if (!primaryCode) {
      setQrDataUrl('');
      return;
    }
    void QRCode.toDataURL(primaryCode.code, { width: 220, margin: 2 }).then(setQrDataUrl).catch(() => setQrDataUrl(''));
  }, [qrCmp, activeCompanyCodes]);

  const openProductForm = (p?: Product) => {
    setEditProd(p || null);
    setPSku(p?.sku || '');
    setPCat(p?.category || 'GENERAL');
    setPDesc(p?.description || '');
    setPUom(p?.uom || 'UND');
    setPIva(p?.ivaPercent ?? 16);
    setPCost(String(p?.averageCostUsd ?? 0));
    setPMin(String(p?.minStock ?? 0));
    setPStock(String(p?.currentStock ?? 0));
    setPSpecs(p?.specs || '');
    setProdModal(true);
  };

  const saveProduct = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      if (editProd) {
        await updateProduct(db, wsId, user, role, editProd, {
          sku: pSku,
          category: pCat,
          description: pDesc,
          uom: pUom,
          ivaPercent: pIva,
          averageCostUsd: parseFloat(pCost) || 0,
          minStock: parseFloat(pMin) || 0,
          specs: pSpecs,
        });
        onNotify('Producto actualizado.');
      } else {
        await createProduct(db, wsId, user, cid, role, {
          sku: pSku,
          category: pCat,
          description: pDesc,
          uom: pUom,
          ivaPercent: pIva,
          averageCostUsd: parseFloat(pCost) || 0,
          minStock: parseFloat(pMin) || 0,
          currentStock: parseFloat(pStock) || 0,
          specs: pSpecs,
        });
        onNotify('Producto agregado al catálogo.');
      }
      setProdModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando producto', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!adjustProd || !wsId) return;
    const delta = parseFloat(adjDelta);
    if (!Number.isFinite(delta) || delta === 0) return;
    setBusy(true);
    try {
      await adjustProductStock(db, wsId, user, role, adjustProd, delta, adjReason);
      onNotify('Ajuste registrado en Kardex.');
      setAdjustProd(null);
      setAdjDelta('0');
      setAdjReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error en ajuste', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openCompanyForm = (c?: Company) => {
    setEditCmp(c || null);
    setCName(c?.name || '');
    setCShort(c?.shortName || '');
    setCRif(c?.rif || '');
    setCAddr(c?.fiscalAddress || '');
    setCWh(c?.warehouseName || 'Almacén Principal');
    setCWhPct(c?.withholdingPercent ?? 75);
    setCPreNe(c?.prefixNe || 'NE');
    setCPreOc(c?.prefixOc || 'OC');
    setCFooter(c?.pdfFooterNote || '');
    setCmpModal(true);
  };

  const saveCompany = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    setBusy(true);
    try {
      if (editCmp) {
        await updateCompany(db, wsId, user, role, editCmp.id, {
          name: cName,
          shortName: cShort.toUpperCase(),
          rif: cRif.toUpperCase(),
          fiscalAddress: cAddr,
          warehouseName: cWh,
          withholdingPercent: cWhPct,
          prefixNe: cPreNe.toUpperCase(),
          prefixOc: cPreOc.toUpperCase(),
          pdfFooterNote: cFooter,
        });
        onNotify('Datos fiscales de la empresa actualizados.');
      } else {
        await createCompany(db, wsId, user, role, {
          name: cName,
          shortName: cShort,
          rif: cRif,
          fiscalAddress: cAddr,
          warehouseName: cWh,
          withholdingPercent: cWhPct,
          prefixNe: cPreNe,
          prefixOc: cPreOc,
          pdfFooterNote: cFooter,
        });
        onNotify('Nueva empresa creada.');
      }
      setCmpModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando empresa', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openClientForm = (cl?: ClientSite) => {
    setEditCli(cl || null);
    setClName(cl?.name || '');
    setClAddr(cl?.address || '');
    setClContact(cl?.contactName || '');
    setClPhone(cl?.contactPhone || '');
    setClMaps(cl?.mapsUrl || '');
    setClLeader(cl?.assignedLeaderName || '');
    setClOps(String(cl?.operatorCount ?? 0));
    setClDot(cl?.dotationSummary || '');
    setClActive(cl?.active !== false);
    setCliModal(true);
  };

  const saveClient = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const payload = {
        name: clName,
        address: clAddr,
        contactName: clContact,
        contactPhone: clPhone,
        mapsUrl: clMaps,
        assignedLeaderName: clLeader,
        operatorCount: parseInt(clOps, 10) || 0,
        dotationSummary: clDot,
        active: clActive,
      };
      if (editCli) {
        await updateClientSite(db, wsId, editCli.id, payload);
        onNotify('Cliente actualizado.');
      } else {
        await createClientSite(db, wsId, user, cid, payload);
        onNotify('Cliente / Sede creado.');
      }
      setCliModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando cliente', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openSupplierForm = (s?: Supplier) => {
    setEditSup(s || null);
    setSName(s?.name || '');
    setSRif(s?.rif || '');
    setSTerms(s?.paymentTerms || 'CONTADO');
    setSIva(Boolean(s?.pricesIncludeIva));
    setSMin(String(s?.minOrderUsd ?? 0));
    setSLog(s?.logisticsMode || 'DELIVERY_GRATIS');
    setSFreight(String(s?.fixedFreightUsd ?? 0));
    setSCorr(s?.corridor || '');
    setSPhone(s?.phone || '');
    setSWa(s?.whatsapp || '');
    setSupModal(true);
  };

  const saveSupplier = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    setBusy(true);
    try {
      const payload = {
        name: sName,
        rif: sRif,
        paymentTerms: sTerms,
        pricesIncludeIva: sIva,
        minOrderUsd: parseFloat(sMin) || 0,
        logisticsMode: sLog,
        fixedFreightUsd: parseFloat(sFreight) || 0,
        corridor: sCorr,
        phone: sPhone,
        whatsapp: sWa,
      };
      if (editSup) {
        await updateSupplier(db, wsId, editSup.id, payload);
        onNotify('Proveedor actualizado.');
      } else {
        await createSupplier(db, wsId, user, payload);
        onNotify('Proveedor agregado.');
      }
      setSupModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando proveedor', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCurrentCsv = () => {
    if (tab === 'inventory') {
      exportRowsToCsv(`inventario_${company?.shortName}.csv`, ['SKU', 'Rubro', 'Categoría', 'Descripción', 'UOM', 'Stock', 'Mínimo', 'Costo USD'], filteredProducts.map((p) => [p.sku, classifyProductRubro(p).label, p.category, p.description, p.uom, p.currentStock, p.minStock, p.averageCostUsd.toFixed(2)]));
    } else if (tab === 'clients') {
      exportRowsToCsv(`clientes_${company?.shortName}.csv`, ['Nombre', 'Dirección', 'Contacto', 'Teléfono', 'Líder', 'Operarios', 'Estado'], filteredClients.map((c) => [c.name, c.address, c.contactName, c.contactPhone, c.assignedLeaderName || '', c.operatorCount || 0, c.active === false ? 'INACTIVO' : 'ACTIVO']));
    } else if (tab === 'suppliers') {
      exportRowsToCsv('proveedores.csv', ['Nombre', 'RIF', 'Condiciones', 'Logística', 'Flete USD', 'Corredor', 'Teléfono'], filteredSuppliers.map((s) => [s.name, s.rif, s.paymentTerms, s.logisticsMode, s.fixedFreightUsd, s.corridor, s.phone]));
    } else if (tab === 'kardex') {
      exportRowsToCsv(`kardex_${company?.shortName}.csv`, ['SKU', 'Producto', 'Tipo', 'Documento', 'Cantidad', 'Stock Final', 'Actor', 'Notas'], filteredKardex.map((k) => [k.productSku, k.productName, k.movementType, k.documentRef, k.quantity, k.resultingStock, k.actorName, k.notes]));
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Catálogos, Empresas y Kardex"
        subtitle={`Aislamiento estricto para ${company?.name || ''}`}
        actions={
          <>
            {tab !== 'companies' && (
              <button type="button" onClick={exportCurrentCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <Download className="h-3.5 w-3.5" /> CSV
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                if (tab === 'inventory') openProductForm();
                else if (tab === 'companies') openCompanyForm();
                else if (tab === 'clients') openClientForm();
                else if (tab === 'suppliers') openSupplierForm();
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nuevo registro
            </button>
          </>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); }}
        tabs={[
          { id: 'inventory', label: 'Inventario', count: companyProducts.length },
          { id: 'companies', label: 'Empresas', count: snapshot.companies.length },
          { id: 'clients', label: 'Clientes / Sedes', count: companyClients.length },
          { id: 'suppliers', label: 'Proveedores', count: snapshot.suppliers.length },
          { id: 'kardex', label: 'Kardex', count: companyKardex.length },
        ]}
      />

      {tab !== 'companies' && (
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder="Buscar registros..."
          resultCount={tab === 'inventory' ? filteredProducts.length : tab === 'clients' ? filteredClients.length : tab === 'suppliers' ? filteredSuppliers.length : filteredKardex.length}
        >
          {tab === 'inventory' && (
            <>
              <select value={rubroFilter} onChange={(e) => setRubroFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Rubro: Todos</option>
                <option value="UNIFORMES_EPP">Uniformes y EPP</option>
                <option value="PRODUCTOS_LIMPIEZA">Productos Limpieza</option>
                <option value="MATERIALES_LIMPIEZA">Materiales Limpieza</option>
                <option value="MAQUINARIA">Maquinaria</option>
              </select>
              <label className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <input type="checkbox" checked={lowOnly} onChange={(e) => setLowOnly(e.target.checked)} /> Solo bajo mínimo
              </label>
            </>
          )}
          {tab === 'clients' && (
            <select value={clientActiveFilter} onChange={(e) => setClientActiveFilter(e.target.value as typeof clientActiveFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Todos</option>
              <option value="ACTIVOS">Activos</option>
              <option value="INACTIVOS">Inactivos</option>
            </select>
          )}
          {tab === 'kardex' && (
            <select value={kardexTypeFilter} onChange={(e) => setKardexTypeFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Movimiento: Todos</option>
              <option value="ENTRADA_COMPRA">Entrada compra</option>
              <option value="SALIDA_ENTREGA">Salida entrega</option>
              <option value="RETORNO">Retorno</option>
              <option value="AJUSTE_POSITIVO">Ajuste +</option>
              <option value="AJUSTE_NEGATIVO">Ajuste -</option>
              <option value="REVERSO_ANULACION">Reverso anulación</option>
            </select>
          )}
        </SearchFilterBar>
      )}

      {/* INVENTORY */}
      {tab === 'inventory' && (
        filteredProducts.length === 0 ? (
          <EmptyState title="Sin productos" subtitle="Agrega productos o ajusta los filtros de búsqueda." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Producto</th>
                  <th className="px-4 py-3">Rubro</th>
                  <th className="px-4 py-3 text-right">Stock</th>
                  <th className="px-4 py-3 text-right">Mín.</th>
                  <th className="px-4 py-3 text-right">Costo Unit.</th>
                  <th className="px-4 py-3 text-right">Valor Total</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredProducts.map((p) => {
                  const low = p.currentStock <= p.minStock;
                  const rubro = classifyProductRubro(p);
                  return (
                    <tr key={p.id} className="hover:bg-kalpe-surfaceAlt/40">
                      <td className="px-4 py-3">
                        <div className="font-mono font-bold text-kalpe-primary">{p.sku}</div>
                        <div className="font-semibold">{p.description}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">{p.category} · {p.uom}</div>
                      </td>
                      <td className="px-4 py-3"><StatusBadge label={rubro.label} tone="neutral" /></td>
                      <td className={`px-4 py-3 text-right font-mono font-bold ${low ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>{formatQty(p.currentStock)}</td>
                      <td className="px-4 py-3 text-right font-mono text-kalpe-inkMuted">{formatQty(p.minStock)}</td>
                      <td className="px-4 py-3 text-right font-mono">{formatUsd(p.averageCostUsd)}</td>
                      <td className="px-4 py-3 text-right font-mono font-bold">{formatUsd(p.currentStock * p.averageCostUsd)}</td>
                      <td className="px-4 py-3 text-right">
                        <div className="flex justify-end gap-1">
                          <button type="button" onClick={() => setAdjustProd(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Ajustar stock"><ArrowLeftRight className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setKardexProd(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Historial Kardex"><History className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => openProductForm(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setDelProd(p)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )
      )}

      {/* COMPANIES */}
      {tab === 'companies' && (
        <div className="space-y-4">
          {company && (
            <div className="rounded-2xl border border-kalpe-primary/60 bg-kalpe-surface p-5">
              <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
                <div className="space-y-1">
                  <StatusBadge label="EMPRESA ACTIVA" tone="primary" />
                  <h3 className="text-lg font-extrabold">{company.name}</h3>
                  <div className="text-xs text-kalpe-inkMuted">
                    RIF {company.rif} · {company.warehouseName} · Retención IVA: {company.withholdingPercent}% · Prefijos: {company.prefixNe}/{company.prefixOc}
                  </div>
                  <div className="text-xs">
                    Códigos exclusivos activos:{' '}
                    {activeCompanyCodes(company).length > 0 ? (
                      <span className="font-mono font-bold text-kalpe-emerald">
                        {activeCompanyCodes(company).map((c) => c.code).join(', ')}
                      </span>
                    ) : (
                      <span className="font-semibold text-kalpe-amber">Sin código activo (créalo en Equipo)</span>
                    )}
                  </div>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button type="button" onClick={() => openCompanyForm(company)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold hover:border-kalpe-primary">
                    <Edit3 className="h-3.5 w-3.5" /> Editar datos fiscales
                  </button>
                  <button type="button" onClick={() => setQrCmp(company)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primaryInk">
                    <QrCode className="h-3.5 w-3.5" /> Código y QR
                  </button>
                </div>
              </div>
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            {snapshot.companies.filter((c) => c.id !== company?.id).map((c) => (
              <div key={c.id} className="flex items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
                <div className="min-w-0">
                  <div className="truncate text-sm font-bold">{c.name}</div>
                  <div className="font-mono text-[11px] text-kalpe-inkMuted">{c.rif} · {activeCompanyCodes(c).length} código(s)</div>
                </div>
                <div className="flex shrink-0 items-center gap-1.5">
                  <button type="button" onClick={() => openCompanyForm(c)} className="rounded-xl border border-kalpe-border p-2" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setQrCmp(c)} className="rounded-xl border border-kalpe-border p-2" title="QR"><QrCode className="h-3.5 w-3.5" /></button>
                  {onRequestSwitchCompany && (
                    <button type="button" onClick={() => void onRequestSwitchCompany(c)} className="rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold hover:border-kalpe-primary">
                      Cambiar aquí
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* CLIENTS */}
      {tab === 'clients' && (
        filteredClients.length === 0 ? (
          <EmptyState title="Sin clientes / sedes" subtitle="Registra sedes para emitir notas y planificar operaciones." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredClients.map((c) => (
              <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold">{c.name}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{c.address || 'Sin dirección'}</div>
                  </div>
                  <StatusBadge label={c.active === false ? 'INACTIVO' : 'ACTIVO'} tone={c.active === false ? 'neutral' : 'emerald'} />
                </div>
                <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                  <div>Contacto: <strong className="text-kalpe-ink">{c.contactName || '—'}</strong> {c.contactPhone}</div>
                  {c.assignedLeaderName && <div>Líder: {c.assignedLeaderName} · Operarios: {c.operatorCount || 0}</div>}
                  {c.dotationSummary && <div className="truncate">Dotación: {c.dotationSummary}</div>}
                </div>
                <div className="mt-3 flex items-center justify-end gap-1.5">
                  {c.mapsUrl && (
                    <a href={c.mapsUrl} target="_blank" rel="noreferrer" className="rounded-lg border border-kalpe-border p-1.5" title="Abrir Maps"><ExternalLink className="h-3.5 w-3.5" /></a>
                  )}
                  <button type="button" onClick={() => openClientForm(c)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDelCli(c)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* SUPPLIERS */}
      {tab === 'suppliers' && (
        filteredSuppliers.length === 0 ? (
          <EmptyState title="Sin proveedores" subtitle="Registra proveedores compartidos del grupo." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredSuppliers.map((s) => (
              <div key={s.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold">{s.name}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">{s.rif || 'Sin RIF'}</div>
                  </div>
                  <StatusBadge label={s.logisticsMode} tone="primary" />
                </div>
                <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                  <div>Condiciones: {s.paymentTerms} · {s.pricesIncludeIva ? 'Incl. IVA' : '+ IVA'}</div>
                  <div>Corredor: {s.corridor || '—'} · Tel: {s.phone || '—'}</div>
                  {s.fixedFreightUsd > 0 && <div>Flete fijo: {formatUsd(s.fixedFreightUsd)}</div>}
                </div>
                <div className="mt-3 flex items-center justify-end gap-1.5">
                  {s.mapsUrl && (
                    <a href={s.mapsUrl} target="_blank" rel="noreferrer" className="rounded-lg border border-kalpe-border p-1.5"><ExternalLink className="h-3.5 w-3.5" /></a>
                  )}
                  <button type="button" onClick={() => openSupplierForm(s)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDelSup(s)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* KARDEX */}
      {tab === 'kardex' && (
        <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
              <tr>
                <th className="px-4 py-3">Fecha</th>
                <th className="px-4 py-3">SKU / Producto</th>
                <th className="px-4 py-3">Movimiento</th>
                <th className="px-4 py-3">Ref.</th>
                <th className="px-4 py-3 text-right">Cant.</th>
                <th className="px-4 py-3 text-right">Stock Final</th>
                <th className="px-4 py-3">Actor / Notas</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-kalpe-border">
              {filteredKardex.slice(0, 150).map((k) => (
                <tr key={k.id}>
                  <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{formatTimestamp(k.createdAt)}</td>
                  <td className="px-4 py-2.5"><span className="font-mono font-bold">{k.productSku}</span> {k.productName}</td>
                  <td className="px-4 py-2.5"><StatusBadge label={k.movementType} tone={k.movementType.includes('SALIDA') || k.movementType.includes('NEGATIVO') ? 'crimson' : 'emerald'} /></td>
                  <td className="px-4 py-2.5 font-mono">{k.documentRef}</td>
                  <td className="px-4 py-2.5 text-right font-mono font-bold">{formatQty(k.quantity)}</td>
                  <td className="px-4 py-2.5 text-right font-mono">{formatQty(k.resultingStock)}</td>
                  <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{k.actorName} · {k.notes}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Product Modal */}
      <ModalDialog open={prodModal} title={editProd ? `Editar ${editProd.sku}` : 'Nuevo Producto'} size="md" onClose={() => setProdModal(false)}>
        <form onSubmit={saveProduct} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="SKU *"><input required value={pSku} onChange={(e) => setPSku(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={pCat} onChange={(e) => setPCat(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Descripción *"><input required value={pDesc} onChange={(e) => setPDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Unidad"><input value={pUom} onChange={(e) => setPUom(e.target.value)} className={inputCls} /></Field>
            <Field label="IVA %">
              <select value={pIva} onChange={(e) => setPIva(Number(e.target.value) as 0 | 16)} className={inputCls}>
                <option value={16}>16%</option><option value={0}>Exento (0%)</option>
              </select>
            </Field>
            <Field label="Costo USD"><input type="number" step="0.01" value={pCost} onChange={(e) => setPCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Stock mínimo"><input type="number" step="0.01" value={pMin} onChange={(e) => setPMin(e.target.value)} className={inputCls} /></Field>
            {!editProd && <Field label="Stock inicial"><input type="number" step="0.01" value={pStock} onChange={(e) => setPStock(e.target.value)} className={inputCls} /></Field>}
          </div>
          <Field label="Especificaciones"><input value={pSpecs} onChange={(e) => setPSpecs(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setProdModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Adjust Stock Modal */}
      <ModalDialog open={Boolean(adjustProd)} title={`Ajustar stock — ${adjustProd?.sku || ''}`} size="sm" onClose={() => setAdjustProd(null)}>
        <form onSubmit={submitAdjust} className="space-y-3">
          <p className="text-xs text-kalpe-inkMuted">Actual: <strong>{formatQty(adjustProd?.currentStock || 0)} {adjustProd?.uom}</strong>. Usa positivo para sumar o negativo para restar.</p>
          <Field label="Cantidad (+/-) *"><input required type="number" step="0.01" value={adjDelta} onChange={(e) => setAdjDelta(e.target.value)} className={inputCls} /></Field>
          <Field label="Motivo *"><input required value={adjReason} onChange={(e) => setAdjReason(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjustProd(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar ajuste</button>
          </div>
        </form>
      </ModalDialog>

      {/* Product Kardex Modal */}
      <ModalDialog open={Boolean(kardexProd)} title={`Kardex — ${kardexProd?.sku || ''}`} subtitle={kardexProd?.description} size="lg" onClose={() => setKardexProd(null)}>
        {kardexProd && (
          <div className="space-y-2 text-xs">
            {companyKardex.filter((k) => k.productId === kardexProd.id || k.productSku === kardexProd.sku).map((k) => (
              <div key={k.id} className="flex items-center justify-between rounded-xl border border-kalpe-border p-2.5">
                <div><div className="font-bold">{k.movementType} · {k.documentRef}</div><div className="text-[11px] text-kalpe-inkMuted">{k.notes} · {k.actorName}</div></div>
                <div className="text-right font-mono"><div className="font-bold">{formatQty(k.quantity)}</div><div className="text-[10px] text-kalpe-inkMuted">Final: {formatQty(k.resultingStock)}</div></div>
              </div>
            ))}
            {companyKardex.filter((k) => k.productId === kardexProd.id || k.productSku === kardexProd.sku).length === 0 && (
              <p className="py-6 text-center text-kalpe-inkMuted">Sin movimientos registrados para este SKU.</p>
            )}
          </div>
        )}
      </ModalDialog>

      {/* Company Modal */}
      <ModalDialog open={cmpModal} title={editCmp ? `Editar ${editCmp.shortName}` : 'Nueva Empresa'} size="md" onClose={() => setCmpModal(false)}>
        <form onSubmit={saveCompany} className="space-y-3">
          <Field label="Razón Social *"><input required value={cName} onChange={(e) => setCName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre corto *"><input required value={cShort} onChange={(e) => setCShort(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF *"><input required value={cRif} onChange={(e) => setCRif(e.target.value)} className={inputCls} /></Field>
            <Field label="Almacén"><input value={cWh} onChange={(e) => setCWh(e.target.value)} className={inputCls} /></Field>
            <Field label="Retención IVA">
              <select value={cWhPct} onChange={(e) => setCWhPct(Number(e.target.value) as 0 | 75 | 100)} className={inputCls}>
                <option value={0}>0% (No agente)</option><option value={75}>75%</option><option value={100}>100%</option>
              </select>
            </Field>
            <Field label="Prefijo NE"><input value={cPreNe} onChange={(e) => setCPreNe(e.target.value)} className={inputCls} /></Field>
            <Field label="Prefijo OC"><input value={cPreOc} onChange={(e) => setCPreOc(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Dirección Fiscal"><input value={cAddr} onChange={(e) => setCAddr(e.target.value)} className={inputCls} /></Field>
          <Field label="Pie de página PDF"><input value={cFooter} onChange={(e) => setCFooter(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCmpModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* QR Modal */}
      <ModalDialog open={Boolean(qrCmp)} title={`Códigos y QR — ${qrCmp?.shortName || ''}`} size="sm" onClose={() => setQrCmp(null)}>
        {qrCmp && (
          <div className="space-y-3 text-center text-xs">
            {activeCompanyCodes(qrCmp).length === 0 ? (
              <p className="text-kalpe-inkMuted">No hay códigos activos asignados a {qrCmp.name}. Créalo desde el módulo Equipo.</p>
            ) : (
              <>
                {qrDataUrl && <img src={qrDataUrl} alt="QR de empresa" className="mx-auto rounded-xl bg-white p-2 shadow" />}
                <div className="space-y-1.5 text-left">
                  {activeCompanyCodes(qrCmp).map((code) => (
                    <div key={code.id} className="flex items-center justify-between rounded-xl border border-kalpe-border p-2.5">
                      <div><div className="font-mono font-bold text-kalpe-primary">{code.code}</div><div className="text-[10px] text-kalpe-inkMuted">{code.assignedRole} · {code.usedCount}/{code.maxUses} usos</div></div>
                      <button type="button" onClick={() => { void navigator.clipboard.writeText(code.code); onNotify(`Código ${code.code} copiado.`); }} className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold">Copiar</button>
                    </div>
                  ))}
                </div>
              </>
            )}
          </div>
        )}
      </ModalDialog>

      {/* Client Modal */}
      <ModalDialog open={cliModal} title={editCli ? 'Editar Cliente / Sede' : 'Nuevo Cliente / Sede'} size="md" onClose={() => setCliModal(false)}>
        <form onSubmit={saveClient} className="space-y-3">
          <Field label="Nombre de sede / cliente *"><input required value={clName} onChange={(e) => setClName(e.target.value)} className={inputCls} /></Field>
          <Field label="Dirección"><input value={clAddr} onChange={(e) => setClAddr(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Contacto"><input value={clContact} onChange={(e) => setClContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={clPhone} onChange={(e) => setClPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder asignado"><input value={clLeader} onChange={(e) => setClLeader(e.target.value)} className={inputCls} /></Field>
            <Field label="Cant. operarios"><input type="number" value={clOps} onChange={(e) => setClOps(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Link Google Maps"><input value={clMaps} onChange={(e) => setClMaps(e.target.value)} className={inputCls} /></Field>
          <Field label="Resumen dotación"><input value={clDot} onChange={(e) => setClDot(e.target.value)} className={inputCls} /></Field>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={clActive} onChange={(e) => setClActive(e.target.checked)} /> Sede activa</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCliModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Supplier Modal */}
      <ModalDialog open={supModal} title={editSup ? 'Editar Proveedor' : 'Nuevo Proveedor'} size="md" onClose={() => setSupModal(false)}>
        <form onSubmit={saveSupplier} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre *"><input required value={sName} onChange={(e) => setSName(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF"><input value={sRif} onChange={(e) => setSRif(e.target.value)} className={inputCls} /></Field>
            <Field label="Condiciones pago"><input value={sTerms} onChange={(e) => setSTerms(e.target.value)} className={inputCls} /></Field>
            <Field label="Logística">
              <select value={sLog} onChange={(e) => setSLog(e.target.value as Supplier['logisticsMode'])} className={inputCls}>
                <option value="DELIVERY_GRATIS">Delivery gratis</option><option value="RETIRO_PROPIO">Retiro propio</option><option value="FLETE_FIJO">Flete fijo</option>
              </select>
            </Field>
            <Field label="Pedido mín. USD"><input type="number" step="0.01" value={sMin} onChange={(e) => setSMin(e.target.value)} className={inputCls} /></Field>
            <Field label="Flete fijo USD"><input type="number" step="0.01" value={sFreight} onChange={(e) => setSFreight(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={sPhone} onChange={(e) => setSPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="WhatsApp"><input value={sWa} onChange={(e) => setSWa(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Corredor / Zona"><input value={sCorr} onChange={(e) => setSCorr(e.target.value)} className={inputCls} /></Field>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={sIva} onChange={(e) => setSIva(e.target.checked)} /> Precios incluyen IVA</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSupModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(delProd)} title={`Eliminar ${delProd?.sku || ''}`} message="¿Eliminar este producto del catálogo?" danger busy={busy} onCancel={() => setDelProd(null)} onConfirm={() => { if (!delProd) return; setBusy(true); void deleteProduct(db, wsId, user, role, delProd).then(() => { onNotify('Producto eliminado.'); setDelProd(null); }).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delCli)} title="Eliminar cliente / sede" message={`¿Eliminar ${delCli?.name || ''}?`} danger busy={busy} onCancel={() => setDelCli(null)} onConfirm={() => { if (!delCli) return; setBusy(true); void deleteClientSite(db, wsId, delCli.id).then(() => { onNotify('Cliente eliminado.'); setDelCli(null); }).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delSup)} title="Eliminar proveedor" message={`¿Eliminar ${delSup?.name || ''}?`} danger busy={busy} onCancel={() => setDelSup(null)} onConfirm={() => { if (!delSup) return; setBusy(true); void deleteSupplier(db, wsId, delSup.id).then(() => { onNotify('Proveedor eliminado.'); setDelSup(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
