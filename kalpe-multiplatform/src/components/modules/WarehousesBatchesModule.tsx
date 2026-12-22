import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  ArrowLeftRight,
  Boxes,
  CheckCircle2,
  FileText,
  FlaskConical,
  Layers,
  Plus,
  Printer,
  Snowflake,
  Warehouse as WarehouseIcon,
  XCircle,
} from 'lucide-react';
import { formatQty, formatUsd, todayIso } from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import type { ErpRole, ErpSnapshot, Product } from '../../lib/types';
import {
  convertFromBaseQty,
  convertToBaseQty,
  evaluateBatchSemaphore,
  HAZARD_COMPATIBILITY_LABELS,
  sortBatchesFefo,
  WAREHOUSE_TYPE_LABELS,
  type BatchQaStatus,
  type BatchSourceType,
  type HazardCompatibility,
  type Warehouse,
  type WarehouseType,
} from '../../types/industrial';
import {
  cancelWarehouseTransferAtomic,
  completeWarehouseTransferAtomic,
  createWarehouseTransferAtomic,
  printFefoPickingDocument,
  registerInventoryBatchAtomic,
  saveWarehouseRecord,
  uploadIndustrialPdf,
} from '../../services/industrialService';
import {
  EmptyState,
  Field,
  ModalDialog,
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
}

export const WarehousesBatchesModule: React.FC<Props> = ({
  db,
  user,
  snapshot,
  onNotify,
}) => {
  const wsId = snapshot.workspace?.id || '';
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const today = todayIso();

  const [tab, setTab] = useState<'warehouses' | 'batches' | 'transfers' | 'uom'>('warehouses');
  const [busy, setBusy] = useState(false);

  // Scoped company data
  const warehouses = useMemo(
    () => (snapshot.warehouses || []).filter((w) => w.companyId === cid),
    [snapshot.warehouses, cid]
  );
  const batches = useMemo(
    () => (snapshot.inventoryBatches || []).filter((b) => b.companyId === cid),
    [snapshot.inventoryBatches, cid]
  );
  const transfers = useMemo(
    () => (snapshot.warehouseTransfers || []).filter((t) => t.companyId === cid),
    [snapshot.warehouseTransfers, cid]
  );
  const products = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );
  const productsById = useMemo(() => {
    const map: Record<string, Product> = {};
    for (const p of products) map[p.id] = p;
    return map;
  }, [products]);

  // Filters
  const [selectedWarehouseId, setSelectedWarehouseId] = useState<string>('TODOS');
  const [batchSearch, setBatchSearch] = useState('');

  // Warehouse modal
  const [whModal, setWhModal] = useState(false);
  const [editWh, setEditWh] = useState<Warehouse | null>(null);
  const [whCode, setWhCode] = useState('');
  const [whName, setWhName] = useState('');
  const [whType, setWhType] = useState<WarehouseType>('CEDI');
  const [whHazard, setWhHazard] = useState<HazardCompatibility>('GENERAL');
  const [whTempCtrl, setWhTempCtrl] = useState(false);
  const [whMinTemp, setWhMinTemp] = useState('2');
  const [whMaxTemp, setWhMaxTemp] = useState('8');
  const [whAddress, setWhAddress] = useState('');

  // Batch modal
  const [batchModal, setBatchModal] = useState(false);
  const [bProdId, setBProdId] = useState('');
  const [bWhId, setBWhId] = useState('');
  const [bCode, setBCode] = useState('');
  const [bSupCode, setBSupCode] = useState('');
  const [bSource, setBSource] = useState<BatchSourceType>('COMPRA');
  const [bDocRef, setBDocRef] = useState('');
  const [bMfgDate, setBMfgDate] = useState(today);
  const [bExpDate, setBExpDate] = useState('');
  const [bQty, setBQty] = useState('1');
  const [bUom, setBUom] = useState('UND');
  const [bCost, setBCost] = useState('0');
  const [bQa, setBQa] = useState<BatchQaStatus>('APROBADO');
  const [bTemp, setBTemp] = useState('');
  const [bCoaUrl, setBCoaUrl] = useState('');
  const [bNotes, setBNotes] = useState('');
  const [coaUploading, setCoaUploading] = useState(false);

  // Transfer modal
  const [trModal, setTrModal] = useState(false);
  const [trFromId, setTrFromId] = useState('');
  const [trToId, setTrToId] = useState('');
  const [trNotes, setTrNotes] = useState('');
  const [trLines, setTrLines] = useState<Array<{ productId: string; qty: string; uom: string }>>([
    { productId: '', qty: '1', uom: 'UND' },
  ]);

  // UOM converter
  const [uomProdId, setUomProdId] = useState('');
  const [uomQty, setUomQty] = useState('1');
  const [uomFrom, setUomFrom] = useState('');
  const [uomTo, setUomTo] = useState('');

  const filteredBatches = useMemo(() => {
    const q = batchSearch.trim().toLowerCase();
    return batches
      .filter((b) => selectedWarehouseId === 'TODOS' || b.warehouseId === selectedWarehouseId)
      .filter(
        (b) =>
          !q ||
          b.batchCode.toLowerCase().includes(q) ||
          b.productSku.toLowerCase().includes(q) ||
          b.productName.toLowerCase().includes(q)
      )
      .sort((a, b) => (a.expirationDate || '9999-12-31').localeCompare(b.expirationDate || '9999-12-31'));
  }, [batches, selectedWarehouseId, batchSearch]);

  const openWhForm = (w?: Warehouse) => {
    setEditWh(w || null);
    setWhCode(w?.code || `ALM-${String(warehouses.length + 1).padStart(2, '0')}`);
    setWhName(w?.name || '');
    setWhType((w?.warehouseType as WarehouseType) || 'CEDI');
    setWhHazard((w?.hazardCompatibility as HazardCompatibility) || 'GENERAL');
    setWhTempCtrl(Boolean(w?.temperatureControl));
    setWhMinTemp(w?.minTempC != null ? String(w.minTempC) : '2');
    setWhMaxTemp(w?.maxTempC != null ? String(w.maxTempC) : '8');
    setWhAddress(w?.address || '');
    setWhModal(true);
  };

  const handleSaveWh = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      await saveWarehouseRecord(db, wsId, user, cid, {
        id: editWh?.id,
        code: whCode,
        name: whName,
        warehouseType: whType,
        hazardCompatibility: whHazard,
        temperatureControl: whTempCtrl,
        minTempC: whTempCtrl ? parseFloat(whMinTemp) || 0 : undefined,
        maxTempC: whTempCtrl ? parseFloat(whMaxTemp) || 0 : undefined,
        address: whAddress,
        active: true,
      });
      onNotify(editWh ? 'Almacén actualizado.' : 'Almacén creado.');
      setWhModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando almacén'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const openBatchForm = () => {
    const firstProd = products[0];
    setBProdId(firstProd?.id || '');
    setBWhId(warehouses[0]?.id || '');
    setBCode(`LOT-${today.replace(/-/g, '')}-${String(batches.length + 1).padStart(3, '0')}`);
    setBSupCode('');
    setBSource('COMPRA');
    setBDocRef('');
    setBMfgDate(today);
    setBExpDate('');
    setBQty('1');
    setBUom(firstProd?.baseUom || firstProd?.uom || 'UND');
    setBCost(String(firstProd?.averageCostUsd ?? 0));
    setBQa('APROBADO');
    setBTemp('');
    setBCoaUrl('');
    setBNotes('');
    setBatchModal(true);
  };

  const handleBatchProductChange = (prodId: string) => {
    setBProdId(prodId);
    const p = productsById[prodId];
    if (p) {
      setBUom(p.baseUom || p.uom || 'UND');
      setBCost(String(p.averageCostUsd || 0));
    }
  };

  const handleCoaPdfPick = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !wsId || !cid) return;
    setCoaUploading(true);
    try {
      const url = await uploadIndustrialPdf(wsId, cid, 'coa', bCode || 'batch', file);
      setBCoaUrl(url);
      onNotify('Certificado COA PDF subido a Firebase Storage.');
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error subiendo PDF'), 'error');
    } finally {
      setCoaUploading(false);
    }
  };

  const handleSaveBatch = async (e: React.FormEvent) => {
    e.preventDefault();
    const prod = productsById[bProdId];
    const wh = warehouses.find((w) => w.id === bWhId);
    if (!prod || !wh || !wsId || !cid) {
      onNotify('Selecciona producto y almacén válidos.', 'error');
      return;
    }
    setBusy(true);
    try {
      await registerInventoryBatchAtomic(
        db,
        wsId,
        user,
        cid,
        {
          productId: prod.id,
          warehouse: wh,
          batchCode: bCode,
          supplierBatchCode: bSupCode,
          sourceType: bSource,
          sourceDocRef: bDocRef,
          manufactureDate: bMfgDate,
          expirationDate: bExpDate,
          qtyInSelectedUom: parseFloat(bQty) || 0,
          selectedUom: bUom,
          unitCostUsdInSelectedUom: parseFloat(bCost) || 0,
          qaStatus: bQa,
          coaUrl: bCoaUrl,
          storageTempC: bTemp.trim() ? parseFloat(bTemp) : null,
          notes: bNotes,
        },
        prod
      );
      onNotify(`Lote ${bCode} registrado en ${wh.name}.`);
      setBatchModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error registrando lote'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const openTransferForm = () => {
    setTrFromId(warehouses[0]?.id || '');
    setTrToId(warehouses[1]?.id || warehouses[0]?.id || '');
    setTrNotes('');
    const p0 = products[0];
    setTrLines([{ productId: p0?.id || '', qty: '1', uom: p0?.baseUom || p0?.uom || 'UND' }]);
    setTrModal(true);
  };

  const handleCreateTransfer = async (e: React.FormEvent) => {
    e.preventDefault();
    const fromW = warehouses.find((w) => w.id === trFromId);
    const toW = warehouses.find((w) => w.id === trToId);
    if (!fromW || !toW || !wsId || !cid) return;
    const lines = trLines
      .map((l) => {
        const prod = productsById[l.productId];
        return prod ? { product: prod, qtyInUom: parseFloat(l.qty) || 0, uom: l.uom } : null;
      })
      .filter((x): x is { product: Product; qtyInUom: number; uom: string } => Boolean(x && x.qtyInUom > 0));
    setBusy(true);
    try {
      await createWarehouseTransferAtomic(db, wsId, user, cid, {
        fromWarehouse: fromW,
        toWarehouse: toW,
        lines,
        notes: trNotes,
        existingBatches: batches,
        existingTransfersCount: transfers.length,
      });
      onNotify(`Traslado emitido desde ${fromW.name} hacia ${toW.name}.`);
      setTrModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error creando traslado'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const activeUomProd = productsById[uomProdId] || products[0];
  const uomOptions = useMemo(() => {
    if (!activeUomProd) return ['UND'];
    const set = new Set<string>(
      [
        activeUomProd.baseUom || activeUomProd.uom || 'UND',
        activeUomProd.purchaseUom || '',
        activeUomProd.salesUom || '',
        'KG',
        'G',
        'L',
        'ML',
      ]
        .map((x) => x.trim().toUpperCase())
        .filter(Boolean)
    );
    return Array.from(set);
  }, [activeUomProd]);

  const uomConvertedValue = useMemo(() => {
    if (!activeUomProd) return 0;
    const from = uomFrom || uomOptions[0] || 'UND';
    const to = uomTo || uomOptions[0] || 'UND';
    const base = convertToBaseQty(parseFloat(uomQty) || 0, from, activeUomProd);
    return convertFromBaseQty(base, to, activeUomProd);
  }, [activeUomProd, uomFrom, uomTo, uomQty, uomOptions]);

  const criticalExpiringCount = useMemo(
    () =>
      batches.filter((b) => {
        if (b.availableQty <= 0) return false;
        const sem = evaluateBatchSemaphore(b.expirationDate, today);
        return sem === 'VENCIDO' || sem === 'CRITICO_30D';
      }).length,
    [batches, today]
  );

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Multialmacén, Conversión UOM y Lotes FEFO"
        subtitle={`Control físico de depósitos, compatibilidad química, cadena de frío y trazabilidad FEFO (${company?.shortName || ''})`}
        actions={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => openWhForm()}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
            >
              <Plus className="h-3.5 w-3.5 text-kalpe-primary" /> Almacén
            </button>
            <button
              type="button"
              onClick={openBatchForm}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Registrar Lote
            </button>
            <button
              type="button"
              onClick={openTransferForm}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-amber/50 bg-kalpe-amber-soft px-3 py-2 text-xs font-bold text-kalpe-amber"
            >
              <ArrowLeftRight className="h-3.5 w-3.5" /> Traslado
            </button>
          </div>
        }
      />

      {/* KPI Cards */}
      <div className="grid gap-3 sm:grid-cols-4">
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
          <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Almacenes Activos</div>
          <div className="mt-1 font-mono text-2xl font-extrabold text-kalpe-primary">{warehouses.length}</div>
        </div>
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
          <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Lotes con Saldo</div>
          <div className="mt-1 font-mono text-2xl font-extrabold text-kalpe-emerald">
            {batches.filter((b) => b.availableQty > 0).length}
          </div>
        </div>
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
          <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Vencidos / &le;30 días</div>
          <div className={`mt-1 font-mono text-2xl font-extrabold ${criticalExpiringCount > 0 ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>
            {criticalExpiringCount}
          </div>
        </div>
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
          <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Traslados en Tránsito</div>
          <div className="mt-1 font-mono text-2xl font-extrabold text-kalpe-amber">
            {transfers.filter((t) => t.status === 'EN_TRANSITO').length}
          </div>
        </div>
      </div>

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as 'warehouses' | 'batches' | 'transfers' | 'uom')}
        tabs={[
          { id: 'warehouses', label: 'Almacenes', count: warehouses.length },
          { id: 'batches', label: 'Lotes FEFO', count: batches.length },
          { id: 'transfers', label: 'Traslados', count: transfers.length },
          { id: 'uom', label: 'Conversor UOM' },
        ]}
      />

      {/* TAB 1: WAREHOUSES */}
      {tab === 'warehouses' && (
        warehouses.length === 0 ? (
          <EmptyState
            title="Sin almacenes configurados"
            subtitle="Crea tus almacenes (Planta, CEDI, Cuarentena, Camión Móvil) con reglas de compatibilidad química y temperatura."
          />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {warehouses.map((w) => {
              const whBatches = batches.filter((b) => b.warehouseId === w.id && b.availableQty > 0);
              return (
                <div key={w.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-1.5 font-mono text-[11px] font-bold text-kalpe-primary">
                        <WarehouseIcon className="h-3.5 w-3.5" /> {w.code}
                      </div>
                      <h4 className="text-sm font-extrabold">{w.name}</h4>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        {WAREHOUSE_TYPE_LABELS[w.warehouseType as WarehouseType] || w.warehouseType}
                      </div>
                    </div>
                    <StatusBadge
                      label={HAZARD_COMPATIBILITY_LABELS[w.hazardCompatibility as HazardCompatibility] || w.hazardCompatibility}
                      tone={w.hazardCompatibility === 'ACIDOS' || w.hazardCompatibility === 'INFLAMABLES' ? 'amber' : 'neutral'}
                    />
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {w.temperatureControl && (
                      <span className="inline-flex items-center gap-1 rounded-full bg-sky-500/10 px-2 py-0.5 text-[10px] font-bold text-sky-500">
                        <Snowflake className="h-3 w-3" /> Frío {w.minTempC ?? 2}°C .. {w.maxTempC ?? 8}°C
                      </span>
                    )}
                    <span className="rounded-full bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-semibold text-kalpe-inkMuted">
                      {whBatches.length} lote(s) activos
                    </span>
                  </div>
                  {w.address && <p className="text-[11px] text-kalpe-inkMuted truncate">{w.address}</p>}
                  <div className="flex justify-end gap-2 pt-1">
                    <button
                      type="button"
                      onClick={() => openWhForm(w)}
                      className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                    >
                      Editar
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* TAB 2: FEFO BATCHES */}
      {tab === 'batches' && (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3">
            <div className="flex flex-wrap items-center gap-2">
              <input
                value={batchSearch}
                onChange={(e) => setBatchSearch(e.target.value)}
                placeholder="Buscar lote, SKU o producto..."
                className="w-56 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 text-xs outline-none focus:border-kalpe-primary"
              />
              <select
                value={selectedWarehouseId}
                onChange={(e) => setSelectedWarehouseId(e.target.value)}
                className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 text-xs"
              >
                <option value="TODOS">Todos los almacenes</option>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>{w.name}</option>
                ))}
              </select>
            </div>
            <button
              type="button"
              onClick={() => {
                const whName = warehouses.find((w) => w.id === selectedWarehouseId)?.name || 'Todos los Almacenes';
                const fefoReady = selectedWarehouseId === 'TODOS'
                  ? filteredBatches.filter((b) => b.availableQty > 0)
                  : products.flatMap((p) => sortBatchesFefo(batches, p.id, selectedWarehouseId, today));
                printFefoPickingDocument(company, whName, fefoReady.length ? fefoReady : filteredBatches);
              }}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/50 bg-kalpe-primary-soft px-3 py-1.5 text-xs font-bold text-kalpe-primary"
            >
              <Printer className="h-3.5 w-3.5" /> Vista Previa Picking FEFO
            </button>
          </div>

          {filteredBatches.length === 0 ? (
            <EmptyState title="Sin lotes registrados" subtitle="Registra el primer lote de compra, producción o ajuste con vencimiento FEFO." />
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="px-3 py-2.5">Lote</th>
                    <th className="px-3 py-2.5">SKU / Producto</th>
                    <th className="px-3 py-2.5">Almacén</th>
                    <th className="px-3 py-2.5">Vencimiento</th>
                    <th className="px-3 py-2.5 text-right">Saldo Base</th>
                    <th className="px-3 py-2.5 text-right">Costo Unit.</th>
                    <th className="px-3 py-2.5">QA / COA</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {filteredBatches.map((b) => {
                    const sem = evaluateBatchSemaphore(b.expirationDate, today);
                    const semTone =
                      sem === 'VENCIDO' || sem === 'CRITICO_30D'
                        ? 'crimson'
                        : sem === 'PREVENTIVO_90D'
                          ? 'amber'
                          : 'emerald';
                    return (
                      <tr key={b.id} className="hover:bg-kalpe-surfaceAlt/40">
                        <td className="px-3 py-2.5">
                          <div className="font-mono font-bold text-kalpe-primary">{b.batchCode}</div>
                          {b.supplierBatchCode && (
                            <div className="text-[10px] text-kalpe-inkMuted">Prov: {b.supplierBatchCode}</div>
                          )}
                        </td>
                        <td className="px-3 py-2.5">
                          <div className="font-mono text-[11px] font-bold">{b.productSku}</div>
                          <div>{b.productName}</div>
                        </td>
                        <td className="px-3 py-2.5">{b.warehouseName}</td>
                        <td className="px-3 py-2.5">
                          <div className="font-mono">{b.expirationDate || 'N/A'}</div>
                          <StatusBadge label={sem} tone={semTone} />
                        </td>
                        <td className="px-3 py-2.5 text-right font-mono font-bold">
                          {formatQty(b.availableQty)} <span className="text-[10px] text-kalpe-inkMuted">/ {formatQty(b.initialQty)}</span>
                        </td>
                        <td className="px-3 py-2.5 text-right font-mono">{formatUsd(b.unitCostUsd)}</td>
                        <td className="px-3 py-2.5">
                          <div className="flex items-center gap-1.5">
                            <StatusBadge
                              label={b.qaStatus}
                              tone={
                                b.qaStatus === 'APROBADO'
                                  ? 'emerald'
                                  : b.qaStatus === 'RECHAZADO' || b.qaStatus === 'VENCIDO'
                                    ? 'crimson'
                                    : 'amber'
                              }
                            />
                            {b.coaUrl && (
                              <a
                                href={b.coaUrl}
                                target="_blank"
                                rel="noreferrer"
                                className="rounded border border-kalpe-border px-1.5 py-0.5 text-[10px] font-bold text-kalpe-primary"
                              >
                                COA
                              </a>
                            )}
                          </div>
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

      {/* TAB 3: TRANSFERS */}
      {tab === 'transfers' && (
        transfers.length === 0 ? (
          <EmptyState title="Sin traslados registrados" subtitle="Transfiere lotes liberados entre almacenes con descuento FEFO atómico." />
        ) : (
          <div className="space-y-3">
            {transfers.map((tr) => (
              <div key={tr.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="font-mono font-extrabold text-kalpe-primary">{tr.transferCode}</span>
                    <span className="mx-2 text-kalpe-inkMuted">·</span>
                    <span className="font-bold">{tr.fromWarehouseName} → {tr.toWarehouseName}</span>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Fecha: {tr.transferDate} · Por: {tr.actorName} {tr.notes ? `· ${tr.notes}` : ''}
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge
                      label={tr.status}
                      tone={tr.status === 'RECIBIDO' ? 'emerald' : tr.status === 'CANCELADO' ? 'crimson' : 'amber'}
                    />
                    {tr.status === 'EN_TRANSITO' && (
                      <>
                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => {
                            setBusy(true);
                            void completeWarehouseTransferAtomic(db, wsId, user, tr, batches)
                              .then(() => onNotify(`Traslado ${tr.transferCode} recibido en destino.`))
                              .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                              .finally(() => setBusy(false));
                          }}
                          className="flex items-center gap-1 rounded-xl bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" /> Confirmar Recepción
                        </button>
                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => {
                            setBusy(true);
                            void cancelWarehouseTransferAtomic(db, wsId, user, tr)
                              .then(() => onNotify(`Traslado ${tr.transferCode} cancelado y devuelto.`))
                              .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                              .finally(() => setBusy(false));
                          }}
                          className="flex items-center gap-1 rounded-xl border border-kalpe-crimson/40 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-crimson"
                        >
                          <XCircle className="h-3.5 w-3.5" /> Anular
                        </button>
                      </>
                    )}
                  </div>
                </div>
                <div className="flex flex-wrap gap-2">
                  {(tr.items || []).map((item, idx) => (
                    <span key={idx} className="rounded-lg bg-kalpe-surfaceAlt px-2.5 py-1 font-mono text-[11px]">
                      {item.productSku} ({item.batchCode}): <strong>{formatQty(item.baseQuantity)}</strong> {item.uom}
                    </span>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* TAB 4: UOM CONVERTER */}
      {tab === 'uom' && (
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-4">
          <div className="flex items-center gap-2">
            <FlaskConical className="h-4 w-4 text-kalpe-primary" />
            <h4 className="text-sm font-extrabold">Calculadora de Conversión de Unidades (Compra / Base / Venta)</h4>
          </div>
          {products.length === 0 ? (
            <EmptyState title="Sin productos" subtitle="Agrega productos en Catálogos para calcular conversiones de UOM." />
          ) : (
            <div className="grid gap-3 sm:grid-cols-4">
              <Field label="Producto">
                <select
                  value={activeUomProd?.id || ''}
                  onChange={(e) => {
                    setUomProdId(e.target.value);
                    const p = productsById[e.target.value];
                    if (p) {
                      setUomFrom(p.purchaseUom || p.baseUom || p.uom);
                      setUomTo(p.baseUom || p.uom);
                    }
                  }}
                  className={inputCls}
                >
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>
                      [{p.sku}] {p.description}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Cantidad">
                <input
                  type="number"
                  step="0.01"
                  value={uomQty}
                  onChange={(e) => setUomQty(e.target.value)}
                  className={inputCls}
                />
              </Field>
              <Field label="Desde UOM">
                <select value={uomFrom || uomOptions[0]} onChange={(e) => setUomFrom(e.target.value)} className={inputCls}>
                  {uomOptions.map((u) => <option key={u} value={u}>{u}</option>)}
                </select>
              </Field>
              <Field label="Hacia UOM">
                <select value={uomTo || uomOptions[0]} onChange={(e) => setUomTo(e.target.value)} className={inputCls}>
                  {uomOptions.map((u) => <option key={u} value={u}>{u}</option>)}
                </select>
              </Field>
            </div>
          )}
          {activeUomProd && (
            <div className="rounded-xl border border-kalpe-primary/30 bg-kalpe-primary-soft p-3 flex flex-wrap items-center justify-between gap-2">
              <div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  Base: <strong>{activeUomProd.baseUom || activeUomProd.uom}</strong> · Compra: <strong>{activeUomProd.purchaseUom || '—'}</strong> (×{activeUomProd.purchaseToBaseFactor || 1}) · Venta: <strong>{activeUomProd.salesUom || '—'}</strong> (×{activeUomProd.salesToBaseFactor || 1})
                </div>
              </div>
              <div className="font-mono text-base font-extrabold text-kalpe-primary">
                Resultado: {formatQty(uomConvertedValue)} {uomTo || uomOptions[0]}
              </div>
            </div>
          )}
        </div>
      )}

      {/* WAREHOUSE MODAL */}
      <ModalDialog open={whModal} title={editWh ? `Editar ${editWh.code}` : 'Nuevo Almacén'} size="md" onClose={() => setWhModal(false)}>
        <form onSubmit={handleSaveWh} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={whCode} onChange={(e) => setWhCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Tipo de Almacén">
              <select value={whType} onChange={(e) => setWhType(e.target.value as WarehouseType)} className={inputCls}>
                {Object.entries(WAREHOUSE_TYPE_LABELS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Nombre del Almacén *"><input required value={whName} onChange={(e) => setWhName(e.target.value)} className={inputCls} /></Field>
          <Field label="Compatibilidad Química / Inocuidad">
            <select value={whHazard} onChange={(e) => setWhHazard(e.target.value as HazardCompatibility)} className={inputCls}>
              {Object.entries(HAZARD_COMPATIBILITY_LABELS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
            </select>
          </Field>
          <label className="flex items-center gap-2 text-xs font-semibold">
            <input type="checkbox" checked={whTempCtrl} onChange={(e) => setWhTempCtrl(e.target.checked)} /> Control de Cadena de Frío (°C)
          </label>
          {whTempCtrl && (
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Temp. Mínima (°C)"><input type="number" step="0.1" value={whMinTemp} onChange={(e) => setWhMinTemp(e.target.value)} className={inputCls} /></Field>
              <Field label="Temp. Máxima (°C)"><input type="number" step="0.1" value={whMaxTemp} onChange={(e) => setWhMaxTemp(e.target.value)} className={inputCls} /></Field>
            </div>
          )}
          <Field label="Ubicación / Dirección"><input value={whAddress} onChange={(e) => setWhAddress(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setWhModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* REGISTER BATCH MODAL */}
      <ModalDialog open={batchModal} title="Registrar Lote FEFO" size="lg" onClose={() => setBatchModal(false)}>
        <form onSubmit={handleSaveBatch} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Producto *">
              <select required value={bProdId} onChange={(e) => handleBatchProductChange(e.target.value)} className={inputCls}>
                {products.map((p) => <option key={p.id} value={p.id}>[{p.sku}] {p.description}</option>)}
              </select>
            </Field>
            <Field label="Almacén *">
              <select required value={bWhId} onChange={(e) => setBWhId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => <option key={w.id} value={w.id}>{w.name}</option>)}
              </select>
            </Field>
            <Field label="Código de Lote *"><input required value={bCode} onChange={(e) => setBCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Lote Proveedor (opc.)"><input value={bSupCode} onChange={(e) => setBSupCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Origen">
              <select value={bSource} onChange={(e) => setBSource(e.target.value as BatchSourceType)} className={inputCls}>
                <option value="COMPRA">COMPRA</option>
                <option value="PRODUCCION">PRODUCCION</option>
                <option value="AJUSTE">AJUSTE</option>
              </select>
            </Field>
            <Field label="Estado QA Inicial">
              <select value={bQa} onChange={(e) => setBQa(e.target.value as BatchQaStatus)} className={inputCls}>
                <option value="APROBADO">APROBADO (Disponible)</option>
                <option value="CUARENTENA">CUARENTENA (Requiere QA)</option>
              </select>
            </Field>
            <Field label="Fecha Fabricación"><input type="date" value={bMfgDate} onChange={(e) => setBMfgDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha Vencimiento (FEFO)"><input type="date" value={bExpDate} onChange={(e) => setBExpDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad *"><input required type="number" step="0.01" min="0.01" value={bQty} onChange={(e) => setBQty(e.target.value)} className={inputCls} /></Field>
            <Field label="UOM"><input value={bUom} onChange={(e) => setBUom(e.target.value)} className={inputCls} /></Field>
            <Field label="Costo Unit. USD (en UOM)"><input type="number" step="0.0001" min="0" value={bCost} onChange={(e) => setBCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Temp. Recepción (°C opc.)"><input type="number" step="0.1" value={bTemp} onChange={(e) => setBTemp(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 text-xs">
            <span>{bCoaUrl ? 'Certificado COA cargado correctamente.' : 'Adjuntar Certificado de Análisis (COA PDF opcional)'}</span>
            <label className="cursor-pointer rounded-xl border border-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primary">
              {coaUploading ? 'Subiendo...' : 'Subir COA PDF'}
              <input type="file" accept="application/pdf" className="hidden" onChange={handleCoaPdfPick} disabled={coaUploading} />
            </label>
          </div>
          <Field label="Notas / Documento Ref."><input value={bNotes} onChange={(e) => setBNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setBatchModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy || coaUploading} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar Lote</button>
          </div>
        </form>
      </ModalDialog>

      {/* TRANSFER MODAL */}
      <ModalDialog open={trModal} title="Nuevo Traslado entre Almacenes (FEFO)" size="lg" onClose={() => setTrModal(false)}>
        <form onSubmit={handleCreateTransfer} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Desde Almacén *">
              <select required value={trFromId} onChange={(e) => setTrFromId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => <option key={w.id} value={w.id}>{w.name}</option>)}
              </select>
            </Field>
            <Field label="Hacia Almacén *">
              <select required value={trToId} onChange={(e) => setTrToId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => <option key={w.id} value={w.id}>{w.name}</option>)}
              </select>
            </Field>
          </div>
          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs font-bold">
              <span>Productos a trasladar</span>
              <button
                type="button"
                onClick={() =>
                  setTrLines((prev) => [
                    ...prev,
                    { productId: products[0]?.id || '', qty: '1', uom: products[0]?.baseUom || 'UND' },
                  ])
                }
                className="text-kalpe-primary"
              >
                + Añadir línea
              </button>
            </div>
            {trLines.map((line, idx) => (
              <div key={idx} className="grid gap-2 sm:grid-cols-12">
                <div className="sm:col-span-6">
                  <select
                    value={line.productId}
                    onChange={(e) => {
                      const p = productsById[e.target.value];
                      setTrLines((prev) =>
                        prev.map((x, i) =>
                          i === idx ? { ...x, productId: e.target.value, uom: p?.baseUom || p?.uom || 'UND' } : x
                        )
                      );
                    }}
                    className={inputCls}
                  >
                    {products.map((p) => <option key={p.id} value={p.id}>[{p.sku}] {p.description}</option>)}
                  </select>
                </div>
                <div className="sm:col-span-3">
                  <input
                    type="number"
                    step="0.01"
                    min="0.01"
                    value={line.qty}
                    onChange={(e) =>
                      setTrLines((prev) => prev.map((x, i) => (i === idx ? { ...x, qty: e.target.value } : x)))
                    }
                    className={inputCls}
                  />
                </div>
                <div className="sm:col-span-3">
                  <input
                    value={line.uom}
                    onChange={(e) =>
                      setTrLines((prev) => prev.map((x, i) => (i === idx ? { ...x, uom: e.target.value } : x)))
                    }
                    className={inputCls}
                  />
                </div>
              </div>
            ))}
          </div>
          <Field label="Observaciones"><input value={trNotes} onChange={(e) => setTrNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setTrModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Despachar Traslado</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
