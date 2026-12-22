import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  BarChart3,
  ChevronDown,
  ChevronUp,
  Download,
  Edit3,
  FileSpreadsheet,
  FileText,
  HardHat,
  Plus,
  Printer,
  ShieldCheck,
  Trash2,
  UserCheck,
  UserMinus,
  UserPlus,
  Users,
} from 'lucide-react';
import type {
  EppRecord,
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  Product,
  Worker,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  recordEppDeliveryOrReturn,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  classifyUniformConditionTag,
  formatQty,
  getCompanyScopedWorkers,
  normalizeSearch,
  printEppActaDocument,
  todayIso,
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
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
  embedded?: boolean;
}

interface EppCartLine {
  productId: string;
  itemCode: string;
  itemDescription: string;
  size: string;
  quantity: number;
  maxHeldQty?: number;
}

interface WorkerHeldEppItem {
  itemCode: string;
  itemDescription: string;
  size: string;
  delivered: number;
  returned: number;
  heldQty: number;
  lastDate: string;
  controlNumber: string;
  daysElapsed: number;
}

export const EppModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport, embedded = false }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  // Exact 3 APK tabs in order: Personal -> Notas -> Inventario
  const [tab, setTab] = useState<'workers' | 'actas' | 'stats'>('workers');
  const [search, setSearch] = useState('');
  const [workerFilter, setWorkerFilter] = useState<'ACTIVO' | 'PRESTAMO' | 'RETIRADO' | 'TODOS'>('ACTIVO');
  const [typeFilter, setTypeFilter] = useState<'TODOS' | 'ENTREGA' | 'RETORNO'>('TODOS');
  const [yearFilter, setYearFilter] = useState('');
  const [monthFilter, setMonthFilter] = useState('');
  const [showSiteRules, setShowSiteRules] = useState(false);
  const [busy, setBusy] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);
  const [dossierWorker, setDossierWorker] = useState<Worker | null>(null);
  const [expandedWorkerIds, setExpandedWorkerIds] = useState<Record<string, boolean>>({});

  // Worker CRUD modal (owned strictly by Personal & EPP module, 1:1 APK)
  const [workerModal, setWorkerModal] = useState(false);
  const [editWorker, setEditWorker] = useState<Worker | null>(null);
  const [wCed, setWCed] = useState('');
  const [wName, setWName] = useState('');
  const [wRole, setWRole] = useState('');
  const [wCenter, setWCenter] = useState('');
  const [wHire, setWHire] = useState(todayIso());
  const [wShirt, setWShirt] = useState('');
  const [wPants, setWPants] = useState('');
  const [wBoot, setWBoot] = useState('');
  const [wStart, setWStart] = useState('08:00');
  const [wEnd, setWEnd] = useState('17:00');
  const [wDays, setWDays] = useState('LUN-VIE');
  const [wInter, setWInter] = useState(false);

  // Batch EPP Delivery/Return Modal
  const [eppModal, setEppModal] = useState(false);
  const [epType, setEpType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [epWorkerId, setEpWorkerId] = useState('');
  const [epWorkerQuery, setEpWorkerQuery] = useState('');
  const [epControlNumber, setEpControlNumber] = useState('');
  const [epCondition, setEpCondition] = useState<'NUEVO' | 'USADO'>('NUEVO');
  const [epProductId, setEpProductId] = useState('');
  const [epCode, setEpCode] = useState('EPP');
  const [epDesc, setEpDesc] = useState('');
  const [epSize, setEpSize] = useState('');
  const [epQty, setEpQty] = useState('1');
  const [epReason, setEpReason] = useState('DOTACIÓN REGLAMENTARIA LOPCYMAT');
  const [epNotes, setEpNotes] = useState('');
  const [epCart, setEpCart] = useState<EppCartLine[]>([]);

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyEpp = useMemo(
    () => snapshot.eppRecords.filter((e) => e.companyId === cid),
    [snapshot.eppRecords, cid]
  );
  const eppProducts = useMemo(
    () =>
      snapshot.products.filter(
        (p) =>
          p.companyId === cid &&
          normalizeSearch(`${p.category} ${p.description} ${p.sku}`).match(/epp|unif|bota|guante|camis|pant|casco|lente|segur|cofia|tapa/)
      ),
    [snapshot.products, cid]
  );
  const allCompanyProducts = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );
  const clientsWithEppRules = useMemo(
    () =>
      snapshot.clients.filter(
        (c) => c.companyId === cid && (c.uniformType || c.eppFrequency || c.eppProfileNotes)
      ),
    [snapshot.clients, cid]
  );

  const filteredWorkers = useMemo(() => {
    const q = normalizeSearch(search);
    return scopedWorkers.filter((w) => {
      if (workerFilter === 'ACTIVO' && w.status !== 'ACTIVO') return false;
      if (workerFilter === 'RETIRADO' && w.status !== 'RETIRADO') return false;
      if (workerFilter === 'PRESTAMO' && !w.isLoanedIn) return false;
      if (!q) return true;
      return normalizeSearch(`${w.fullName} ${w.cedula} ${w.role} ${w.workCenter}`).includes(q);
    });
  }, [scopedWorkers, search, workerFilter]);

  const filteredEpp = useMemo(() => {
    const q = normalizeSearch(search);
    return companyEpp.filter((e) => {
      if (typeFilter !== 'TODOS' && e.recordType !== typeFilter) return false;
      const d = e.recordDate || '';
      if (yearFilter && !d.startsWith(yearFilter)) return false;
      if (monthFilter && d.slice(5, 7) !== monthFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${e.controlNumber} ${e.workerName} ${e.workerCedula} ${e.itemCode} ${e.itemDescription} ${e.size} ${e.reason}`).includes(q);
    });
  }, [companyEpp, search, typeFilter, yearFilter, monthFilter]);

  const itemStats = useMemo(() => {
    const map = new Map<string, { item: string; delivered: number; returned: number; sizes: Set<string> }>();
    for (const r of filteredEpp) {
      const key = r.itemDescription.toUpperCase();
      const prev = map.get(key) || { item: r.itemDescription, delivered: 0, returned: 0, sizes: new Set<string>() };
      if (r.recordType === 'ENTREGA') prev.delivered += r.quantity;
      else prev.returned += r.quantity;
      if (r.size) prev.sizes.add(r.size);
      map.set(key, prev);
    }
    return Array.from(map.values()).sort((a, b) => b.delivered - a.delivered);
  }, [filteredEpp]);

  const eppBreakdown = useMemo(() => {
    let deliveredQty = 0;
    let returnedQty = 0;
    let nuevoCount = 0;
    let usadoCount = 0;
    for (const r of companyEpp) {
      if (r.recordType === 'ENTREGA') deliveredQty += r.quantity;
      else returnedQty += r.quantity;
      const txt = normalizeSearch(`${r.notes} ${r.reason} ${r.itemDescription}`);
      if (txt.includes('usado')) usadoCount += r.quantity;
      else nuevoCount += r.quantity;
    }
    return { deliveredQty, returnedQty, nuevoCount, usadoCount };
  }, [companyEpp]);

  const workerLastDeliveryMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const r of companyEpp) {
      if (r.recordType !== 'ENTREGA' || !r.recordDate) continue;
      const key = r.workerId || r.workerCedula.toUpperCase();
      const prev = map.get(key) || '';
      if (r.recordDate > prev) map.set(key, r.recordDate);
    }
    return map;
  }, [companyEpp]);

  // Exact per-worker held EPP balances (1:1 APK — shows what was given to each operator & enables direct return)
  const workerHeldItemsMap = useMemo(() => {
    const byWorker = new Map<string, Map<string, WorkerHeldEppItem>>();
    for (const r of companyEpp) {
      const wKeys = [r.workerId, (r.workerCedula || '').toUpperCase()].filter(Boolean);
      const itemKey = `${(r.itemCode || 'EPP').trim().toUpperCase()}__${r.itemDescription.trim().toUpperCase()}__${(r.size || 'UNICA').trim().toUpperCase()}`;
      for (const wk of wKeys) {
        let itemMap = byWorker.get(wk);
        if (!itemMap) {
          itemMap = new Map<string, WorkerHeldEppItem>();
          byWorker.set(wk, itemMap);
        }
        const prev = itemMap.get(itemKey) || {
          itemCode: (r.itemCode || 'EPP').trim().toUpperCase(),
          itemDescription: r.itemDescription.trim(),
          size: (r.size || 'UNICA').trim().toUpperCase(),
          delivered: 0,
          returned: 0,
          heldQty: 0,
          lastDate: r.recordDate || '',
          controlNumber: r.controlNumber || '',
          daysElapsed: 0,
        };
        if (r.recordType === 'ENTREGA') {
          prev.delivered += r.quantity;
          if ((r.recordDate || '') >= prev.lastDate) {
            prev.lastDate = r.recordDate || prev.lastDate;
            if (r.controlNumber) prev.controlNumber = r.controlNumber;
          }
        } else {
          prev.returned += r.quantity;
        }
        prev.heldQty = Math.max(0, prev.delivered - prev.returned);
        if (prev.lastDate) {
          const parsedMs = new Date(prev.lastDate).getTime();
          prev.daysElapsed = Number.isFinite(parsedMs)
            ? Math.max(0, Math.floor((Date.now() - parsedMs) / 86400000))
            : 0;
        }
        itemMap.set(itemKey, prev);
      }
    }
    const result = new Map<string, WorkerHeldEppItem[]>();
    for (const [wk, itemMap] of byWorker.entries()) {
      result.set(
        wk,
        Array.from(itemMap.values())
          .filter((x) => x.heldQty > 0)
          .sort((a, b) => (b.lastDate || '').localeCompare(a.lastDate || '') || b.heldQty - a.heldQty)
      );
    }
    return result;
  }, [companyEpp]);

  const getHeldItemsForWorker = (w: Worker): WorkerHeldEppItem[] => {
    return workerHeldItemsMap.get(w.id) || workerHeldItemsMap.get(w.cedula.toUpperCase()) || [];
  };

  const selectedModalWorker = useMemo(
    () => scopedWorkers.find((w) => w.id === epWorkerId) || null,
    [scopedWorkers, epWorkerId]
  );

  const selectedWorkerHeldItems = useMemo(
    () => (selectedModalWorker ? getHeldItemsForWorker(selectedModalWorker) : []),
    [selectedModalWorker, workerHeldItemsMap]
  );

  const filteredModalWorkers = useMemo(() => {
    const q = normalizeSearch(epWorkerQuery);
    const base = scopedWorkers.filter((w) => {
      if (!q) return true;
      return normalizeSearch(`${w.fullName} ${w.cedula} ${w.workCenter} ${w.role}`).includes(q);
    });
    if (epType === 'RETORNO') {
      return [...base].sort((a, b) => getHeldItemsForWorker(b).length - getHeldItemsForWorker(a).length);
    }
    return base;
  }, [scopedWorkers, epWorkerQuery, epType, workerHeldItemsMap]);

  const years = useMemo(
    () => Array.from(new Set(companyEpp.map((e) => (e.recordDate || '').slice(0, 4)).filter((y) => y.length === 4))).sort().reverse(),
    [companyEpp]
  );

  const openWorkerForm = (w?: Worker) => {
    setEditWorker(w || null);
    setWCed(w?.cedula || '');
    setWName(w?.fullName || '');
    setWRole(w?.role || '');
    setWCenter(w?.workCenter || '');
    setWHire(w?.hireDate || todayIso());
    setWShirt(w?.shirtSize || '');
    setWPants(w?.pantsSize || '');
    setWBoot(w?.bootSize || '');
    setWStart(w?.workStartTime || '08:00');
    setWEnd(w?.workEndTime || '17:00');
    setWDays(w?.workDaysPattern || 'LUN-VIE');
    setWInter(Boolean(w?.isInterdiario));
    setWorkerModal(true);
  };

  const saveWorker = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    setBusy(true);
    const payload = {
      companyId: editWorker?.companyId || company.id,
      companyName: editWorker?.companyName || company.name,
      cedula: wCed.trim().toUpperCase(),
      fullName: wName.trim().toUpperCase(),
      role: wRole.trim().toUpperCase(),
      workCenter: wCenter.trim(),
      status: editWorker?.status || 'ACTIVO',
      hireDate: wHire,
      exitDate: editWorker?.exitDate || '',
      shirtSize: wShirt.trim().toUpperCase(),
      pantsSize: wPants.trim().toUpperCase(),
      bootSize: wBoot.trim().toUpperCase(),
      workStartTime: wStart.trim(),
      workEndTime: wEnd.trim(),
      workDaysPattern: wDays.trim(),
      isInterdiario: wInter,
    };
    try {
      if (editWorker) await updateGenericWorkspaceRecord(db, wsId, 'workers', editWorker.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'workers', 'wrk', { ...payload, userId: user.uid });
      onNotify('Trabajador guardado.');
      setWorkerModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando trabajador', 'error');
    } finally {
      setBusy(false);
    }
  };

  const toggleWorkerStatus = async (w: Worker) => {
    const next = w.status === 'ACTIVO' ? 'RETIRADO' : 'ACTIVO';
    await updateGenericWorkspaceRecord(db, wsId, 'workers', w.id, {
      status: next,
      exitDate: next === 'RETIRADO' ? todayIso() : '',
    });
    onNotify(`${w.fullName} marcado como ${next}.`);
  };

  const findMatchingProductId = (itemCode: string, itemDescription: string): string => {
    const prod = allCompanyProducts.find(
      (p) =>
        (itemCode && p.sku.toUpperCase() === itemCode.toUpperCase()) ||
        p.description.toUpperCase() === itemDescription.toUpperCase()
    );
    return prod?.id || '';
  };

  const openEppForm = (
    type: 'ENTREGA' | 'RETORNO',
    prefillWorker?: Worker,
    prefillHeldItem?: WorkerHeldEppItem,
    prefillAllHeld?: boolean
  ) => {
    const activeList = scopedWorkers.filter((w) => w.status === 'ACTIVO');
    const workersWithHeld = scopedWorkers.filter((w) => getHeldItemsForWorker(w).length > 0);
    const chosen =
      prefillWorker ||
      (type === 'RETORNO' && workersWithHeld.length > 0 ? workersWithHeld[0] : activeList[0] || scopedWorkers[0]);
    const nextSeq = String(companyEpp.length + 1).padStart(4, '0');
    setEpType(type);
    setEpWorkerId(chosen?.id || '');
    setEpWorkerQuery('');
    setEpControlNumber(`EPP-${company?.shortName || 'KP'}-${nextSeq}`);
    setEpCondition(type === 'RETORNO' ? 'USADO' : 'NUEVO');
    setEpProductId('');
    setEpCode('EPP');
    setEpDesc('');
    setEpSize(chosen?.bootSize || chosen?.shirtSize || 'UNICA');
    setEpQty('1');
    setEpReason(
      type === 'ENTREGA'
        ? 'Dotación Semestral LOPCYMAT'
        : 'Sustitución por Desgaste / Deterioro'
    );
    setEpNotes('');
    if (prefillAllHeld && chosen) {
      const held = getHeldItemsForWorker(chosen);
      setEpCart(
        held.map((h) => ({
          productId: findMatchingProductId(h.itemCode, h.itemDescription),
          itemCode: h.itemCode,
          itemDescription: h.itemDescription,
          size: h.size || 'UNICA',
          quantity: Math.max(1, h.heldQty),
          maxHeldQty: h.heldQty,
        }))
      );
    } else if (prefillHeldItem) {
      setEpCart([
        {
          productId: findMatchingProductId(prefillHeldItem.itemCode, prefillHeldItem.itemDescription),
          itemCode: prefillHeldItem.itemCode,
          itemDescription: prefillHeldItem.itemDescription,
          size: prefillHeldItem.size || 'UNICA',
          quantity: Math.max(1, prefillHeldItem.heldQty),
          maxHeldQty: prefillHeldItem.heldQty,
        },
      ]);
    } else {
      setEpCart([]);
    }
    setEppModal(true);
  };

  const isHeldItemInCart = (held: WorkerHeldEppItem): boolean =>
    epCart.some(
      (c) =>
        c.itemCode.toUpperCase() === held.itemCode.toUpperCase() &&
        c.itemDescription.toUpperCase() === held.itemDescription.toUpperCase() &&
        (c.size || 'UNICA').toUpperCase() === (held.size || 'UNICA').toUpperCase()
    );

  const toggleHeldItemInCart = (held: WorkerHeldEppItem) => {
    if (isHeldItemInCart(held)) {
      setEpCart((prev) =>
        prev.filter(
          (c) =>
            !(
              c.itemCode.toUpperCase() === held.itemCode.toUpperCase() &&
              c.itemDescription.toUpperCase() === held.itemDescription.toUpperCase() &&
              (c.size || 'UNICA').toUpperCase() === (held.size || 'UNICA').toUpperCase()
            )
        )
      );
      return;
    }
    setEpCart((prev) => [
      ...prev,
      {
        productId: findMatchingProductId(held.itemCode, held.itemDescription),
        itemCode: held.itemCode,
        itemDescription: held.itemDescription,
        size: held.size || 'UNICA',
        quantity: Math.max(1, held.heldQty),
        maxHeldQty: held.heldQty,
      },
    ]);
  };

  const addAllHeldItemsToCart = () => {
    if (selectedWorkerHeldItems.length === 0) return;
    setEpCart(
      selectedWorkerHeldItems.map((h) => ({
        productId: findMatchingProductId(h.itemCode, h.itemDescription),
        itemCode: h.itemCode,
        itemDescription: h.itemDescription,
        size: h.size || 'UNICA',
        quantity: Math.max(1, h.heldQty),
        maxHeldQty: h.heldQty,
      }))
    );
  };

  const handleSelectProduct = (prodId: string) => {
    setEpProductId(prodId);
    const prod = allCompanyProducts.find((p) => p.id === prodId);
    if (prod) {
      setEpCode(prod.sku);
      setEpDesc(prod.description);
      const w = scopedWorkers.find((x) => x.id === epWorkerId);
      if (w) {
        const desc = prod.description.toLowerCase();
        if (desc.includes('bota') || desc.includes('zapato') || desc.includes('calzado')) setEpSize(w.bootSize || 'UNICA');
        else if (desc.includes('pantalon') || desc.includes('pantalón')) setEpSize(w.pantsSize || 'UNICA');
        else if (desc.includes('camisa') || desc.includes('chemise') || desc.includes('kimono') || desc.includes('braga')) setEpSize(w.shirtSize || 'UNICA');
      }
    }
  };

  const addCurrentLineToCart = () => {
    if (epType === 'RETORNO') return;
    if (!epDesc.trim()) {
      onNotify('Ingresa la descripción del ítem EPP antes de agregarlo.', 'error');
      return;
    }
    setEpCart((prev) => [
      ...prev,
      {
        productId: epProductId,
        itemCode: (epCode || 'EPP').trim().toUpperCase(),
        itemDescription: epDesc.trim(),
        size: (epSize || 'UNICA').trim().toUpperCase(),
        quantity: Math.max(1, parseFloat(epQty) || 1),
      },
    ]);
    setEpProductId('');
    setEpCode('EPP');
    setEpDesc('');
    setEpQty('1');
  };

  const saveEpp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    const worker = scopedWorkers.find((w) => w.id === epWorkerId);
    if (!worker) {
      onNotify('Selecciona un trabajador válido.', 'error');
      return;
    }
    const itemsToRecord: EppCartLine[] = [...epCart];
    if (epType === 'ENTREGA' && epDesc.trim()) {
      itemsToRecord.push({
        productId: epProductId,
        itemCode: (epCode || 'EPP').trim().toUpperCase(),
        itemDescription: epDesc.trim(),
        size: (epSize || 'UNICA').trim().toUpperCase(),
        quantity: Math.max(1, parseFloat(epQty) || 1),
      });
    }
    if (itemsToRecord.length === 0) {
      onNotify(
        epType === 'RETORNO'
          ? 'Selecciona al menos un artículo entregado previamente al trabajador para retornar.'
          : 'Agrega al menos un artículo EPP o uniforme al acta.',
        'error'
      );
      return;
    }
    if (epType === 'RETORNO') {
      const heldForWorker = getHeldItemsForWorker(worker);
      for (const line of itemsToRecord) {
        const matchHeld = heldForWorker.find(
          (h) =>
            h.itemCode.toUpperCase() === line.itemCode.toUpperCase() &&
            h.itemDescription.toUpperCase() === line.itemDescription.toUpperCase() &&
            (h.size || 'UNICA').toUpperCase() === (line.size || 'UNICA').toUpperCase()
        );
        if (!matchHeld) {
          onNotify(`"${line.itemDescription}" no figura entre los EPP entregados a ${worker.fullName || worker.cedula}.`, 'error');
          return;
        }
        if (line.quantity <= 0 || line.quantity > matchHeld.heldQty + 0.0001) {
          onNotify(`La cantidad a retornar de "${line.itemDescription}" no puede superar lo entregado (${formatQty(matchHeld.heldQty)}).`, 'error');
          return;
        }
      }
    }

    setBusy(true);
    try {
      const sharedControl = epControlNumber.trim() || `EPP-${company.shortName || 'KP'}-${String(Date.now()).slice(-5)}`;
      const taggedNotes = `[${epCondition}] ${epNotes.trim()}`.trim();
      for (const line of itemsToRecord) {
        const product: Product | null = allCompanyProducts.find((p) => p.id === line.productId) || null;
        await recordEppDeliveryOrReturn(db, wsId, user, role, company, {
          recordType: epType,
          worker,
          product,
          itemCode: line.itemCode,
          itemDescription: line.itemDescription,
          size: line.size,
          quantity: line.quantity,
          reason: epReason,
          notes: taggedNotes,
          controlNumber: sharedControl,
        });
      }
      onNotify(`Acta ${sharedControl} (${itemsToRecord.length} ítems · ${epType}) registrada.`);
      setEppModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando EPP', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      {!embedded ? (
        <SectionHeader
          title="Personal, Uniformes y EPP (LOPCYMAT)"
          subtitle={`Directorio maestro de trabajadores, tallas, dotaciones por estructura y actas firmadas para ${company?.name || ''}`}
          actions={
            <div data-tour-id="epp_actions_bar" className="flex flex-wrap items-center gap-2">
              {onOpenImport && (
                <button
                  type="button"
                  onClick={() => onOpenImport('WORKERS')}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
                >
                  <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Personal / Tallas
                </button>
              )}
              <button
                type="button"
                onClick={() => setExportOpen(true)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
              >
                <Download className="h-3.5 w-3.5" /> Exportar Multiset (4 Hojas)
              </button>
              {tab === 'workers' && (
                <button
                  type="button"
                  onClick={() => openWorkerForm()}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
                >
                  <UserPlus className="h-3.5 w-3.5" /> Nuevo Trabajador
                </button>
              )}
              <button
                type="button"
                onClick={() => openEppForm('RETORNO')}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-amber/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-amber"
              >
                + Retorno EPP
              </button>
              <button
                type="button"
                onClick={() => openEppForm('ENTREGA')}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <Plus className="h-3.5 w-3.5" /> Entregar EPP
              </button>
            </div>
          }
        />
      ) : (
        <div data-tour-id="epp_actions_bar" className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3 text-xs">
          <div>
            <div className="font-extrabold">Control de Personal Activo, Uniformes y EPP Asignado</div>
            <div className="text-[11px] text-kalpe-inkMuted">Despliega cualquier operario para ver los artículos EPP en su poder y registrar retornos directos.</div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {onOpenImport && (
              <button type="button" onClick={() => onOpenImport('WORKERS')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 font-bold">
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Personal
              </button>
            )}
            <button type="button" onClick={() => setExportOpen(true)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 font-bold">
              <Download className="h-3.5 w-3.5" /> Exportar 4 Hojas
            </button>
            <button type="button" onClick={() => openWorkerForm()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-1.5 font-bold text-kalpe-primary">
              <UserPlus className="h-3.5 w-3.5" /> Nuevo Trabajador
            </button>
            <button type="button" onClick={() => openEppForm('RETORNO')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-amber/50 bg-kalpe-surface px-3 py-1.5 font-bold text-kalpe-amber">
              + Retorno EPP
            </button>
            <button type="button" onClick={() => openEppForm('ENTREGA')} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primaryInk">
              <Plus className="h-3.5 w-3.5" /> Entregar EPP
            </button>
          </div>
        </div>
      )}

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Personal Activo" value={String(scopedWorkers.filter((w) => w.status === 'ACTIVO').length)} tone="emerald" helper={`${scopedWorkers.filter((w) => w.isLoanedIn).length} en préstamo entrante`} onClick={() => setTab('workers')} />
        <StatTile label="Entregas EPP" value={String(companyEpp.filter((e) => e.recordType === 'ENTREGA').length)} tone="primary" helper={`${formatQty(eppBreakdown.deliveredQty)} unid.`} onClick={() => setTab('actas')} />
        <StatTile label="Retornos EPP" value={String(companyEpp.filter((e) => e.recordType === 'RETORNO').length)} helper={`${formatQty(eppBreakdown.returnedQty)} unid.`} onClick={() => setTab('actas')} />
        <StatTile label="SKUs EPP en Almacén" value={String(eppProducts.length)} helper="Vinculado a Kardex" onClick={() => setTab('stats')} />
      </div>

      {/* Exact 3 APK Tabs: Personal, Notas, Inventario */}
      <div data-tour-id="epp_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'workers', label: 'Personal', count: scopedWorkers.filter((w) => w.status === 'ACTIVO').length, icon: <Users className="h-3.5 w-3.5" /> },
            { id: 'actas', label: 'Notas', count: companyEpp.length, icon: <ShieldCheck className="h-3.5 w-3.5" /> },
            { id: 'stats', label: 'Inventario', count: eppProducts.length, icon: <BarChart3 className="h-3.5 w-3.5" /> },
          ]}
        />
      </div>

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar trabajador, cédula, cargo, sede, ítem EPP, control..."
        resultCount={tab === 'workers' ? filteredWorkers.length : tab === 'actas' ? filteredEpp.length : itemStats.length}
      >
        {tab === 'workers' && (
          <div className="flex flex-wrap gap-1">
            {([
              { id: 'ACTIVO', label: 'Activos' },
              { id: 'PRESTAMO', label: 'Préstamo' },
              { id: 'RETIRADO', label: 'Retirados' },
              { id: 'TODOS', label: 'Todos' },
            ] as const).map((chip) => (
              <button
                key={chip.id}
                type="button"
                onClick={() => setWorkerFilter(chip.id)}
                className={`rounded-lg px-2.5 py-1.5 text-[11px] font-bold ${
                  workerFilter === chip.id ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                }`}
              >
                {chip.label}
              </button>
            ))}
          </div>
        )}
        {tab === 'actas' && (
          <>
            <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value as typeof typeFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Tipo: Todos</option>
              <option value="ENTREGA">Entregas</option>
              <option value="RETORNO">Retornos</option>
            </select>
            <select value={yearFilter} onChange={(e) => setYearFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="">Año: Todos</option>
              {years.map((y) => <option key={y} value={y}>{y}</option>)}
            </select>
            <select value={monthFilter} onChange={(e) => setMonthFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="">Mes: Todos</option>
              {['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'].map((m) => <option key={m} value={m}>{m}</option>)}
            </select>
          </>
        )}
      </SearchFilterBar>

      {tab === 'workers' && (
        <div className="space-y-3">
          {clientsWithEppRules.length > 0 && (
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface text-xs">
              <button
                type="button"
                onClick={() => setShowSiteRules((v) => !v)}
                className="flex w-full items-center justify-between px-4 py-3 font-bold"
              >
                <span>Dotación EPP / Uniformes por Estructura ({clientsWithEppRules.length} sedes)</span>
                {showSiteRules ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
              </button>
              {showSiteRules && (
                <div className="grid gap-2 border-t border-kalpe-border p-3 sm:grid-cols-2 lg:grid-cols-3">
                  {clientsWithEppRules.map((cl) => (
                    <div key={cl.id} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
                      <div className="font-bold">{cl.name}</div>
                      <div className="text-[11px] text-kalpe-primary">{cl.uniformType || 'Uniforme estándar'} · {cl.eppFrequency || 'Mensual'}</div>
                      {cl.eppProfileNotes && <div className="mt-0.5 text-[10px] text-kalpe-inkMuted">{cl.eppProfileNotes}</div>}
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {filteredWorkers.length === 0 ? (
            <EmptyState title="Sin trabajadores en este filtro" subtitle="Crea o importa trabajadores aquí para gestionar sus tallas, estado y dotaciones EPP." />
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="px-4 py-3">Trabajador</th>
                    <th className="px-4 py-3">Sede / Cargo / Horario</th>
                    <th className="px-4 py-3">Tallas (Cam/Pan/Bot)</th>
                    <th className="px-4 py-3">Estado</th>
                    <th className="px-4 py-3 text-right">Acciones y Dotación</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {filteredWorkers.map((w) => {
                    const heldItems = getHeldItemsForWorker(w);
                    const totalHeldQty = heldItems.reduce((acc, x) => acc + x.heldQty, 0);
                    const isExpanded = Boolean(expandedWorkerIds[w.id]);
                    const isBackup =
                      (w.role || '').toUpperCase().includes('BACKUP') ||
                      (w.workCenter || '').toUpperCase().includes('BACKUP');
                    const displayName = (w.fullName || '').trim() || w.cedula || 'Trabajador';
                    return (
                      <React.Fragment key={w.id}>
                        <tr className="hover:bg-kalpe-surfaceAlt/40">
                          <td className="min-w-[200px] px-4 py-2.5">
                            <button
                              type="button"
                              onClick={() => setExpandedWorkerIds((prev) => ({ ...prev, [w.id]: !prev[w.id] }))}
                              className="flex items-center gap-1.5 text-left"
                            >
                              {isExpanded ? <ChevronUp className="h-3.5 w-3.5 shrink-0 text-kalpe-primary" /> : <ChevronDown className="h-3.5 w-3.5 shrink-0 text-kalpe-inkMuted" />}
                              <div>
                                <div className="font-bold text-kalpe-ink">{displayName}</div>
                                <div className="font-mono text-[10px] text-kalpe-inkMuted">
                                  {w.cedula} · {heldItems.length > 0 ? <strong className="text-kalpe-primary">{formatQty(totalHeldQty)} prenda(s)/EPP en posesión</strong> : 'Sin EPP en poder'}
                                </div>
                              </div>
                            </button>
                          </td>
                          <td className="px-4 py-2.5">
                            <div>{w.workCenter || '—'} · <span className="text-kalpe-inkMuted">{w.role}</span></div>
                            {w.workDaysPattern && (
                              <div className="text-[10px] text-kalpe-inkMuted">{w.workDaysPattern} ({w.workStartTime || '08:00'}-{w.workEndTime || '17:00'})</div>
                            )}
                            {w.isLoanedIn && <div className="text-[10px] text-kalpe-primary">Préstamo desde {w.loanOriginCompany}</div>}
                          </td>
                          <td className="px-4 py-2.5 font-mono text-[11px]">
                            {w.shirtSize || '—'} / {w.pantsSize || '—'} / {w.bootSize || '—'}
                          </td>
                          <td className="px-4 py-2.5">
                            <div className="flex flex-wrap items-center gap-1">
                              <StatusBadge label={w.isLoanedIn ? 'PRÉSTAMO' : w.status} tone={w.isLoanedIn ? 'primary' : w.status === 'ACTIVO' ? 'emerald' : 'neutral'} />
                              {isBackup && <StatusBadge label="BACKUP" tone="primary" />}
                              {(() => {
                                const lastDate = workerLastDeliveryMap.get(w.id) || workerLastDeliveryMap.get(w.cedula.toUpperCase());
                                if (!lastDate) return <StatusBadge label="Sin EPP" tone="amber" />;
                                const days = Math.floor((Date.now() - new Date(lastDate).getTime()) / 86400000);
                                if (Number.isFinite(days) && days > 180) return <StatusBadge label={`Renovar (${days}d)`} tone="crimson" />;
                                return <StatusBadge label={`EPP ${lastDate}`} tone="emerald" />;
                              })()}
                            </div>
                          </td>
                          <td className="px-4 py-2.5 text-right">
                            <div className="flex justify-end gap-1.5">
                              <button
                                type="button"
                                onClick={() => setExpandedWorkerIds((prev) => ({ ...prev, [w.id]: !prev[w.id] }))}
                                className="rounded-lg border border-kalpe-primary/50 px-2 py-1 text-[11px] font-bold text-kalpe-primary"
                                title="Ver artículos entregados a este operario"
                              >
                                Dotación ({heldItems.length})
                              </button>
                              <button
                                type="button"
                                onClick={() => openEppForm('ENTREGA', w)}
                                className="inline-flex items-center gap-1 rounded-lg bg-kalpe-primary px-2 py-1 text-[11px] font-bold text-kalpe-primaryInk"
                              >
                                <HardHat className="h-3 w-3" /> Entregar
                              </button>
                              <button
                                type="button"
                                onClick={() => openEppForm('RETORNO', w)}
                                className="rounded-lg border border-kalpe-amber/60 px-2 py-1 text-[11px] font-bold text-kalpe-amber"
                              >
                                Retorno
                              </button>
                              <button
                                type="button"
                                onClick={() => setDossierWorker(w)}
                                className="inline-flex items-center gap-1 rounded-lg border border-kalpe-teal/50 px-2 py-1 text-[11px] font-bold text-kalpe-teal"
                                title="Ver Expediente Individual EPP"
                              >
                                <FileText className="h-3 w-3" /> Expediente
                              </button>
                              <button type="button" onClick={() => openWorkerForm(w)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar trabajador">
                                <Edit3 className="h-3.5 w-3.5" />
                              </button>
                              {!w.isLoanedIn && (
                                <button
                                  type="button"
                                  onClick={() => void toggleWorkerStatus(w)}
                                  className="rounded-lg border border-kalpe-border p-1.5"
                                  title={w.status === 'ACTIVO' ? 'Retirar trabajador' : 'Reingresar trabajador'}
                                >
                                  {w.status === 'ACTIVO' ? <UserMinus className="h-3.5 w-3.5 text-kalpe-crimson" /> : <UserCheck className="h-3.5 w-3.5 text-kalpe-emerald" />}
                                </button>
                              )}
                            </div>
                          </td>
                        </tr>
                        {isExpanded && (
                          <tr className="bg-kalpe-surfaceAlt/35">
                            <td colSpan={5} className="px-6 py-3">
                              <div className="space-y-2">
                                <div className="flex flex-wrap items-center justify-between gap-2">
                                  <div className="text-[11px] font-extrabold text-kalpe-primary">
                                    Artículos EPP y Uniformes actualmente asignados a {w.fullName}
                                  </div>
                                  <button
                                    type="button"
                                    onClick={() => openEppForm('ENTREGA', w)}
                                    className="rounded-lg border border-kalpe-primary/40 bg-kalpe-surface px-2.5 py-1 text-[10px] font-bold text-kalpe-primary"
                                  >
                                    + Entregar otro ítem
                                  </button>
                                </div>
                                {heldItems.length === 0 ? (
                                  <div className="text-[11px] text-kalpe-inkMuted">
                                    Este trabajador no posee artículos pendientes de retorno en este momento.
                                  </div>
                                ) : (
                                  <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                                    {heldItems.map((it) => (
                                      <div
                                        key={`${it.itemCode}_${it.itemDescription}_${it.size}`}
                                        className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2"
                                      >
                                        <div className="min-w-0">
                                          <div className="truncate font-bold">{it.itemDescription}</div>
                                          <div className="font-mono text-[10px] text-kalpe-inkMuted">
                                            {it.itemCode} · Talla {it.size} · En poder: <strong className="text-kalpe-emerald">{formatQty(it.heldQty)}</strong> (Entr: {formatQty(it.delivered)} / Ret: {formatQty(it.returned)})
                                          </div>
                                          {it.lastDate && <div className="text-[10px] text-kalpe-inkMuted">Últ. mov: {it.lastDate}</div>}
                                        </div>
                                        <button
                                          type="button"
                                          onClick={() => openEppForm('RETORNO', w, it)}
                                          className="shrink-0 rounded-lg bg-kalpe-amber px-2.5 py-1.5 text-[10px] font-bold text-white hover:opacity-90"
                                        >
                                          Retornar
                                        </button>
                                      </div>
                                    ))}
                                  </div>
                                )}
                              </div>
                            </td>
                          </tr>
                        )}
                      </React.Fragment>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {tab === 'actas' && (
        filteredEpp.length === 0 ? (
          <EmptyState title="Sin actas EPP registradas" subtitle="Registra entregas o retornos de botas, uniformes y equipos de protección con Acta PDF LOPCYMAT." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Control / Fecha</th>
                  <th className="px-4 py-3">Tipo</th>
                  <th className="px-4 py-3">Trabajador</th>
                  <th className="px-4 py-3">Artículo EPP</th>
                  <th className="px-4 py-3">Talla</th>
                  <th className="px-4 py-3 text-right">Cant.</th>
                  <th className="px-4 py-3 text-right">Acta PDF</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredEpp.map((e) => (
                  <tr key={e.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-2.5">
                      <div className="font-mono font-bold text-kalpe-primary">{e.controlNumber}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{e.recordDate || '—'}</div>
                    </td>
                    <td className="px-4 py-2.5"><StatusBadge label={e.recordType} tone={e.recordType === 'ENTREGA' ? 'primary' : 'amber'} /></td>
                    <td className="px-4 py-2.5">
                      <div className="font-semibold">{e.workerName}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{e.workerCedula} · {e.workCenter}</div>
                    </td>
                    <td className="px-4 py-2.5">
                      <div className="font-semibold">{e.itemDescription}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{e.itemCode} · {e.reason}</div>
                    </td>
                    <td className="px-4 py-2.5 font-mono">{e.size || 'UNICA'}</td>
                    <td className="px-4 py-2.5 text-right font-mono font-bold">{formatQty(e.quantity)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="flex justify-end gap-1">
                        <button
                          type="button"
                          onClick={() => {
                            const grouped = companyEpp.filter((x) => x.controlNumber === e.controlNumber);
                            printEppActaDocument(grouped.length > 0 ? grouped : [e], company, snapshot.noteTemplates);
                          }}
                          className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                        >
                          <Printer className="h-3.5 w-3.5" /> Acta PDF
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'stats' && (
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <StatTile label="Unidades Entregadas" value={formatQty(eppBreakdown.deliveredQty)} tone="emerald" />
            <StatTile label="Unidades Retornadas" value={formatQty(eppBreakdown.returnedQty)} tone="amber" />
            <StatTile label="Dotación Condición Nuevo" value={formatQty(eppBreakdown.nuevoCount)} tone="primary" />
            <StatTile label="Dotación Condición Usado" value={formatQty(eppBreakdown.usadoCount)} />
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <h4 className="mb-3 text-sm font-extrabold">Resumen por Artículo EPP / Uniforme</h4>
              {itemStats.length === 0 ? (
                <p className="text-kalpe-inkMuted">No hay movimientos en el periodo seleccionado.</p>
              ) : (
                <div className="space-y-2">
                  {itemStats.map((st) => (
                    <div key={st.item} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-3 py-2">
                      <div>
                        <div className="font-bold">{st.item}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">Tallas: {Array.from(st.sizes).join(', ') || 'UNICA'}</div>
                      </div>
                      <div className="text-right font-mono">
                        <div className="font-bold text-kalpe-emerald">Entregado: {formatQty(st.delivered)}</div>
                        {st.returned > 0 && <div className="text-[10px] text-kalpe-amber">Retornado: {formatQty(st.returned)}</div>}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <h4 className="mb-3 text-sm font-extrabold">Stock Disponible EPP en Almacén</h4>
              {eppProducts.length === 0 ? (
                <p className="text-kalpe-inkMuted">No se detectaron productos de EPP o Uniformes en el inventario de esta empresa.</p>
              ) : (
                <div className="space-y-2">
                  {eppProducts.map((p) => {
                    const condTag = classifyUniformConditionTag(p);
                    return (
                      <div key={p.id} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-3 py-2">
                        <div>
                          <div className="flex items-center gap-1.5">
                            <span className="font-mono text-[10px] font-bold text-kalpe-primary">{p.sku}</span>
                            {condTag && (
                              <StatusBadge
                                label={condTag === 'UN24' ? 'UN24 Nuevo' : condTag === 'UM24' ? 'UM24 Usado' : condTag}
                                tone={condTag === 'UN24' ? 'emerald' : condTag === 'UM24' ? 'amber' : 'primary'}
                              />
                            )}
                          </div>
                          <div className="font-semibold">{p.description}</div>
                        </div>
                        <StatusBadge label={`${formatQty(p.currentStock)} ${p.uom}`} tone={p.currentStock <= p.minStock ? 'crimson' : 'emerald'} />
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Worker CRUD Modal (1:1 APK Personal Tab) */}
      <ModalDialog open={workerModal} title={editWorker ? 'Editar Trabajador' : 'Nuevo Trabajador'} size="md" onClose={() => setWorkerModal(false)}>
        <form onSubmit={saveWorker} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cédula *"><input required minLength={4} value={wCed} onChange={(e) => setWCed(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha ingreso"><input type="date" value={wHire} onChange={(e) => setWHire(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Nombre completo *"><input required minLength={2} value={wName} onChange={(e) => setWName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cargo *"><input required value={wRole} onChange={(e) => setWRole(e.target.value)} className={inputCls} /></Field>
            <Field label="Centro / Sede"><input value={wCenter} onChange={(e) => setWCenter(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora entrada"><input type="time" value={wStart} onChange={(e) => setWStart(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora salida"><input type="time" value={wEnd} onChange={(e) => setWEnd(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Días Laborales"><input value={wDays} onChange={(e) => setWDays(e.target.value)} className={inputCls} /></Field>
            <Field label="Camisa"><input value={wShirt} onChange={(e) => setWShirt(e.target.value)} className={inputCls} /></Field>
            <Field label="Pantalón"><input value={wPants} onChange={(e) => setWPants(e.target.value)} className={inputCls} /></Field>
            <Field label="Bota"><input value={wBoot} onChange={(e) => setWBoot(e.target.value)} className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={wInter} onChange={(e) => setWInter(e.target.checked)} /> Régimen Interdiario</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setWorkerModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Multi-item Batch Modal Entrega/Retorno (1:1 Mirror with Android APK EppDialogs.kt) */}
      <ModalDialog
        open={eppModal}
        title={epType === 'ENTREGA' ? 'Nueva Acta de Entrega EPP (Multi-Ítem)' : 'Registrar Retorno de EPP / Uniformes'}
        subtitle={
          selectedModalWorker
            ? `${selectedModalWorker.fullName} (${selectedModalWorker.cedula}) · ${selectedModalWorker.workCenter || 'Sin sede'} · Tallas: C:${selectedModalWorker.shirtSize || '-'} P:${selectedModalWorker.pantsSize || '-'} B:${selectedModalWorker.bootSize || '-'}`
            : 'Selecciona el trabajador para gestionar su dotación LOPCYMAT'
        }
        size="lg"
        onClose={() => setEppModal(false)}
      >
        <form onSubmit={saveEpp} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo de Acta">
              <select
                value={epType}
                onChange={(e) => {
                  const next = e.target.value as 'ENTREGA' | 'RETORNO';
                  setEpType(next);
                  setEpCondition(next === 'RETORNO' ? 'USADO' : 'NUEVO');
                  setEpReason(
                    next === 'ENTREGA'
                      ? 'Dotación Semestral LOPCYMAT'
                      : 'Sustitución por Desgaste / Deterioro'
                  );
                  setEpCart([]);
                }}
                className={inputCls}
              >
                <option value="ENTREGA">Entrega de EPP / Uniforme</option>
                <option value="RETORNO">Retorno a Almacén</option>
              </select>
            </Field>
            <Field label="N° Control Acta">
              <input value={epControlNumber} onChange={(e) => setEpControlNumber(e.target.value)} className={`${inputCls} font-mono`} />
            </Field>
            <Field label="Condición">
              <select value={epCondition} onChange={(e) => setEpCondition(e.target.value as 'NUEVO' | 'USADO')} className={inputCls}>
                <option value="NUEVO">Nuevo (UN24)</option>
                <option value="USADO">Usado / Reasignado (UM24)</option>
              </select>
            </Field>
          </div>

          {/* Searchable Worker Selector (1:1 APK) */}
          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="grid gap-2 sm:grid-cols-2">
              <Field label="Buscar trabajador (nombre, cédula o sede)">
                <input
                  value={epWorkerQuery}
                  onChange={(e) => setEpWorkerQuery(e.target.value)}
                  placeholder="Filtrar trabajador..."
                  className={inputCls}
                />
              </Field>
              <Field label="Trabajador seleccionado *">
                <select
                  required
                  value={epWorkerId}
                  onChange={(e) => {
                    setEpWorkerId(e.target.value);
                    if (epType === 'RETORNO') setEpCart([]);
                  }}
                  className={inputCls}
                >
                  {filteredModalWorkers.map((w) => {
                    const heldCount = getHeldItemsForWorker(w).length;
                    return (
                      <option key={w.id} value={w.id}>
                        {(w.fullName || '').trim() || w.cedula} ({w.cedula}){heldCount > 0 ? ` — ${heldCount} en poder` : ''}
                      </option>
                    );
                  })}
                </select>
              </Field>
            </div>
          </div>

          {/* 1:1 APK HELD ITEMS PANEL FOR RETURNS */}
          {epType === 'RETORNO' && (
            <div className="space-y-2 rounded-xl border border-kalpe-amber/40 bg-kalpe-amber/5 p-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <div className="text-xs font-extrabold text-kalpe-ink">
                    Equipos actuales del trabajador (toca para agregar al retorno)
                  </div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Saldo real calculado desde las actas de entrega previas de {selectedModalWorker?.fullName || 'este trabajador'}.
                  </div>
                </div>
                {selectedWorkerHeldItems.length > 0 && (
                  <button
                    type="button"
                    onClick={addAllHeldItemsToCart}
                    className="rounded-xl bg-kalpe-amber px-3 py-1.5 text-[11px] font-bold text-white shadow-sm hover:opacity-95"
                  >
                    Devolver todo lo pendiente ({selectedWorkerHeldItems.length})
                  </button>
                )}
              </div>

              {selectedWorkerHeldItems.length === 0 ? (
                <div className="rounded-lg border border-dashed border-kalpe-crimson/40 bg-kalpe-surface px-3 py-2.5 text-xs text-kalpe-crimson">
                  Este trabajador no tiene artículos EPP entregados pendientes de retorno. Solo se pueden retornar artículos entregados previamente al trabajador (los ajustes manuales de inventario se realizan en Catálogos / Kardex).
                </div>
              ) : (
                <div className="max-h-56 space-y-1.5 overflow-y-auto pr-1">
                  {selectedWorkerHeldItems.map((held) => {
                    const inCart = isHeldItemInCart(held);
                    return (
                      <div
                        key={`${held.itemCode}_${held.itemDescription}_${held.size}`}
                        onClick={() => toggleHeldItemInCart(held)}
                        className={`flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-xl border px-3 py-2 text-xs transition ${
                          inCart
                            ? 'border-kalpe-emerald bg-kalpe-emerald/10'
                            : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary'
                        }`}
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="font-mono text-[10px] font-bold text-kalpe-primary">{held.itemCode}</span>
                            <span className="font-bold text-kalpe-ink">{held.itemDescription}</span>
                            <StatusBadge label={`Talla ${held.size}`} tone="neutral" />
                          </div>
                          <div className="mt-0.5 text-[10px] text-kalpe-inkMuted">
                            {held.controlNumber ? `Control ${held.controlNumber} · ` : ''}
                            Entregado: {held.lastDate || '—'} ({held.daysElapsed} días) · Pendiente: <strong>{formatQty(held.heldQty)}</strong>
                          </div>
                        </div>
                        <span
                          className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                            inCart
                              ? 'bg-kalpe-emerald text-white'
                              : 'border border-kalpe-primary text-kalpe-primary'
                          }`}
                        >
                          {inCart ? '✓ En lote' : `+ Devolver (${formatQty(held.heldQty)})`}
                        </span>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          )}

          {/* Selected Cart Summary (editable quantities, strictly capped at heldQty on RETORNO) */}
          {epCart.length > 0 && (
            <div className="space-y-1.5 rounded-xl border border-kalpe-primary/30 bg-kalpe-primary/5 p-3">
              <div className="flex items-center justify-between">
                <div className="text-[11px] font-extrabold uppercase text-kalpe-primary">
                  Artículos listos en esta acta ({epCart.length})
                </div>
                <button
                  type="button"
                  onClick={() => setEpCart([])}
                  className="text-[10px] font-bold text-kalpe-crimson hover:underline"
                >
                  Vaciar lote
                </button>
              </div>
              {epCart.map((line, idx) => (
                <div key={`${line.itemCode}_${line.size}_${idx}`} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5 text-xs">
                  <span className="min-w-0 flex-1">
                    <strong className="font-mono text-kalpe-primary">{line.itemCode}</strong> · {line.itemDescription} · Talla <strong>{line.size}</strong>
                    {epType === 'RETORNO' && typeof line.maxHeldQty === 'number' && (
                      <span className="ml-1.5 text-[10px] text-kalpe-inkMuted">(Máx: {formatQty(line.maxHeldQty)})</span>
                    )}
                  </span>
                  <div className="flex items-center gap-2">
                    <input
                      type="number"
                      min="1"
                      max={epType === 'RETORNO' && typeof line.maxHeldQty === 'number' ? line.maxHeldQty : undefined}
                      step="1"
                      value={line.quantity}
                      onChange={(e) => {
                        const raw = Math.max(1, parseFloat(e.target.value) || 1);
                        const nextQty =
                          epType === 'RETORNO' && typeof line.maxHeldQty === 'number'
                            ? Math.min(line.maxHeldQty, raw)
                            : raw;
                        setEpCart((prev) => prev.map((it, i) => (i === idx ? { ...it, quantity: nextQty } : it)));
                      }}
                      className="w-16 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs"
                    />
                    <button type="button" onClick={() => setEpCart((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson">
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          {/* Manual / Warehouse Catalog Entry — STRICTLY ENTREGA ONLY (Returns can only pick delivered items above) */}
          {epType === 'ENTREGA' && (
            <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
              <div className="text-[11px] font-bold">Agregar Artículos al Lote del Acta</div>
              <Field label="Vincular producto de Inventario (opcional)">
                <select value={epProductId} onChange={(e) => handleSelectProduct(e.target.value)} className={inputCls}>
                  <option value="">-- Solo acta administrativa (sin mover Kardex) --</option>
                  {(eppProducts.length > 0 ? eppProducts : allCompanyProducts).map((p) => (
                    <option key={p.id} value={p.id}>{p.sku} — {p.description} (Stock: {formatQty(p.currentStock)})</option>
                  ))}
                </select>
              </Field>
              <div className="grid gap-2 sm:grid-cols-4">
                <Field label="Código Ítem"><input value={epCode} onChange={(e) => setEpCode(e.target.value)} className={inputCls} /></Field>
                <Field label="Talla"><input value={epSize} onChange={(e) => setEpSize(e.target.value)} className={inputCls} /></Field>
                <Field label="Cantidad"><input type="number" min="1" step="1" value={epQty} onChange={(e) => setEpQty(e.target.value)} className={inputCls} /></Field>
                <div className="flex items-end">
                  <button type="button" onClick={addCurrentLineToCart} className="w-full rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
                    + Agregar al Lote
                  </button>
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-1">
                <span className="text-[10px] font-bold text-kalpe-inkMuted">Tallas rápidas:</span>
                {['S', 'M', 'L', 'XL', 'XXL', '32', '34', '36', '38', '40', '42', 'UNICA'].map((sz) => (
                  <button
                    key={sz}
                    type="button"
                    onClick={() => setEpSize(sz)}
                    className={`rounded-md border px-2 py-0.5 font-mono text-[10px] font-bold ${
                      epSize.toUpperCase() === sz
                        ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                        : 'border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-primary'
                    }`}
                  >
                    {sz}
                  </button>
                ))}
              </div>
              <Field label="Descripción Artículo EPP / Uniforme"><input value={epDesc} onChange={(e) => setEpDesc(e.target.value)} placeholder="Ej: Botas de seguridad puntera de acero" className={inputCls} /></Field>
            </div>
          )}

          <div className="space-y-1.5">
            <Field label="Motivo (LOPCYMAT) *"><input required minLength={2} value={epReason} onChange={(e) => setEpReason(e.target.value)} className={inputCls} /></Field>
            <div className="flex flex-wrap gap-1">
              {(epType === 'RETORNO'
                ? [
                    'Sustitución por Desgaste / Deterioro',
                    'Retiro / Egreso del Trabajador',
                    'Cambio de Talla',
                    'Daño en Servicio',
                    'Traslado de Sede',
                  ]
                : [
                    'Dotación Semestral LOPCYMAT',
                    'Ingreso de Personal',
                    'Reposición por Desgaste',
                    'Dotación Especial de Servicio',
                  ]
              ).map((chip) => (
                <button
                  key={chip}
                  type="button"
                  onClick={() => setEpReason(chip)}
                  className={`rounded-full border px-2.5 py-0.5 text-[10px] font-semibold ${
                    epReason === chip
                      ? 'border-kalpe-primary bg-kalpe-primary/10 text-kalpe-primary'
                      : 'border-kalpe-border text-kalpe-inkMuted hover:border-kalpe-primary'
                  }`}
                >
                  {chip}
                </button>
              ))}
            </div>
          </div>

          <Field label="Observaciones"><input value={epNotes} onChange={(e) => setEpNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setEppModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button
              type="submit"
              disabled={busy || (epType === 'RETORNO' && epCart.length === 0)}
              className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
            >
              {busy ? 'Registrando...' : `Registrar ${epType === 'RETORNO' ? 'Retorno' : 'Entrega'} y Emitir Acta`}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Expediente Individual EPP Modal */}
      <ModalDialog
        open={Boolean(dossierWorker)}
        title={`Expediente EPP — ${dossierWorker?.fullName || ''}`}
        subtitle={dossierWorker ? `${dossierWorker.cedula} · ${dossierWorker.role} · ${dossierWorker.workCenter || 'Sin sede'}` : ''}
        size="lg"
        onClose={() => setDossierWorker(null)}
      >
        {dossierWorker && (() => {
          const workerRecords = companyEpp
            .filter((r) => r.workerId === dossierWorker.id || r.workerCedula.toUpperCase() === dossierWorker.cedula.toUpperCase())
            .sort((a, b) => (b.recordDate || '').localeCompare(a.recordDate || ''));
          const dossierHeld = getHeldItemsForWorker(dossierWorker);
          return (
            <div className="space-y-3 text-xs">
              <div className="grid gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 sm:grid-cols-4">
                <div><span className="text-kalpe-inkMuted">Camisa:</span> <strong>{dossierWorker.shirtSize || '—'}</strong></div>
                <div><span className="text-kalpe-inkMuted">Pantalón:</span> <strong>{dossierWorker.pantsSize || '—'}</strong></div>
                <div><span className="text-kalpe-inkMuted">Bota:</span> <strong>{dossierWorker.bootSize || '—'}</strong></div>
                <div><span className="text-kalpe-inkMuted">Actas:</span> <strong>{workerRecords.length}</strong></div>
              </div>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const target = dossierWorker;
                    setDossierWorker(null);
                    openEppForm('ENTREGA', target);
                  }}
                  className="rounded-xl bg-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primaryInk"
                >
                  + Entregar Nuevo EPP
                </button>
                {dossierHeld.length > 0 && (
                  <button
                    type="button"
                    onClick={() => {
                      const target = dossierWorker;
                      setDossierWorker(null);
                      openEppForm('RETORNO', target, undefined, true);
                    }}
                    className="rounded-xl bg-kalpe-amber px-3 py-1.5 font-bold text-white"
                  >
                    Retornar Todo ({dossierHeld.length})
                  </button>
                )}
                {workerRecords.length > 0 && (
                  <button
                    type="button"
                    onClick={() => printEppActaDocument(workerRecords, company, snapshot.noteTemplates)}
                    className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-1.5 font-bold hover:border-kalpe-primary"
                  >
                    <Printer className="h-3.5 w-3.5" /> Imprimir Historial PDF
                  </button>
                )}
              </div>

              {dossierHeld.length > 0 && (
                <div className="space-y-1.5 rounded-xl border border-kalpe-amber/30 bg-kalpe-amber/5 p-3">
                  <div className="text-[11px] font-extrabold text-kalpe-ink">
                    Equipos actualmente en poder del trabajador ({dossierHeld.length})
                  </div>
                  {dossierHeld.map((h) => (
                    <div
                      key={`${h.itemCode}_${h.itemDescription}_${h.size}`}
                      className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5"
                    >
                      <div>
                        <span className="font-mono text-[10px] font-bold text-kalpe-primary">{h.itemCode}</span>{' '}
                        <strong>{h.itemDescription}</strong> · Talla {h.size} · Cant. <strong>{formatQty(h.heldQty)}</strong>
                        <span className="ml-2 text-[10px] text-kalpe-inkMuted">({h.daysElapsed}d)</span>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          const target = dossierWorker;
                          setDossierWorker(null);
                          openEppForm('RETORNO', target, h);
                        }}
                        className="rounded-lg border border-kalpe-amber px-2.5 py-1 text-[10px] font-bold text-kalpe-amber hover:bg-kalpe-amber hover:text-white"
                      >
                        Retornar
                      </button>
                    </div>
                  ))}
                </div>
              )}

              {workerRecords.length === 0 ? (
                <EmptyState title="Sin dotaciones registradas" subtitle="Este trabajador aún no tiene entregas ni retornos EPP registrados." />
              ) : (
                <div className="max-h-72 overflow-y-auto rounded-xl border border-kalpe-border">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                      <tr><th className="px-3 py-2">Fecha</th><th className="px-3 py-2">Control</th><th className="px-3 py-2">Tipo</th><th className="px-3 py-2">Ítem</th><th className="px-3 py-2">Talla</th><th className="px-3 py-2 text-right">Cant.</th></tr>
                    </thead>
                    <tbody className="divide-y divide-kalpe-border">
                      {workerRecords.map((r) => (
                        <tr key={r.id}>
                          <td className="px-3 py-2 font-mono">{r.recordDate || '—'}</td>
                          <td className="px-3 py-2 font-mono font-bold text-kalpe-primary">{r.controlNumber}</td>
                          <td className="px-3 py-2"><StatusBadge label={r.recordType} tone={r.recordType === 'ENTREGA' ? 'primary' : 'amber'} /></td>
                          <td className="px-3 py-2">{r.itemDescription}</td>
                          <td className="px-3 py-2 font-mono">{r.size || 'UNICA'}</td>
                          <td className="px-3 py-2 text-right font-mono font-bold">{formatQty(r.quantity)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          );
        })()}
      </ModalDialog>

      {/* Exportador Multiset EPP (4 Datasets 1:1 APK) */}
      <UniversalExportModal
        open={exportOpen}
        onClose={() => setExportOpen(false)}
        title="Exportador Multiset EPP y LOPCYMAT"
        subtitle={`Empresa: ${company?.name || ''} · 4 hojas corporativas`}
        fileBaseName={`epp_multiset_${company?.shortName || 'kalpe'}`}
        company={company}
        headers={
          tab === 'workers'
            ? ['Cédula', 'Nombre', 'Cargo', 'Sede', 'Estado', 'Camisa', 'Pantalón', 'Bota']
            : tab === 'actas'
              ? ['Control', 'Fecha', 'Tipo', 'Cédula', 'Trabajador', 'Sede', 'Código', 'Ítem', 'Talla', 'Cantidad', 'Motivo']
              : ['Artículo EPP', 'Tallas', 'Total Entregado', 'Total Retornado']
        }
        rows={
          tab === 'workers'
            ? filteredWorkers.map((w) => [w.cedula, w.fullName, w.role, w.workCenter, w.isLoanedIn ? 'PRESTAMO' : w.status, w.shirtSize, w.pantsSize, w.bootSize])
            : tab === 'actas'
              ? filteredEpp.map((e) => [e.controlNumber, e.recordDate || '', e.recordType, e.workerCedula, e.workerName, e.workCenter, e.itemCode, e.itemDescription, e.size, e.quantity, e.reason])
              : itemStats.map((st) => [st.item, Array.from(st.sizes).join(', ') || 'UNICA', st.delivered, st.returned])
        }
        multiSheets={[
          {
            name: '1_Personal_Tallas',
            headers: ['Cédula', 'Nombre', 'Cargo', 'Sede', 'Estado', 'Horario', 'Camisa', 'Pantalón', 'Bota'],
            rows: filteredWorkers.map((w) => [w.cedula, w.fullName, w.role, w.workCenter, w.isLoanedIn ? 'PRESTAMO' : w.status, `${w.workStartTime || ''}-${w.workEndTime || ''}`, w.shirtSize, w.pantsSize, w.bootSize]),
          },
          {
            name: '2_Historial_Actas',
            headers: ['Control', 'Fecha', 'Tipo', 'Cédula', 'Trabajador', 'Sede', 'Código', 'Ítem', 'Talla', 'Cantidad', 'Motivo'],
            rows: filteredEpp.map((e) => [e.controlNumber, e.recordDate || '', e.recordType, e.workerCedula, e.workerName, e.workCenter, e.itemCode, e.itemDescription, e.size, e.quantity, e.reason]),
          },
          {
            name: '3_Consumo_Por_Item',
            headers: ['Artículo EPP', 'Tallas Registradas', 'Total Entregado', 'Total Retornado', 'Neto en Campo'],
            rows: itemStats.map((st) => [st.item, Array.from(st.sizes).join(', ') || 'UNICA', st.delivered, st.returned, Math.max(0, st.delivered - st.returned)]),
          },
          {
            name: '4_Matriz_LOPCYMAT',
            headers: ['Cédula', 'Trabajador', 'Sede', 'Cargo', 'Última Entrega', 'Días Transcurridos', 'Estatus Cumplimiento'],
            rows: scopedWorkers.filter((w) => w.status === 'ACTIVO').map((w) => {
              const lastDate = workerLastDeliveryMap.get(w.id) || workerLastDeliveryMap.get(w.cedula.toUpperCase()) || '';
              const days = lastDate ? Math.floor((Date.now() - new Date(lastDate).getTime()) / 86400000) : -1;
              const status = !lastDate ? 'SIN DOTACION' : days > 180 ? 'RENOVAR (>180d)' : 'VIGENTE';
              return [w.cedula, w.fullName, w.workCenter, w.role, lastDate || 'Nunca', days >= 0 ? days : '-', status];
            }),
          },
        ]}
      />
    </div>
  );
};
