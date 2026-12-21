import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  ArrowLeftRight,
  CalendarDays,
  Camera,
  ChevronLeft,
  ChevronRight,
  Download,
  Edit3,
  ExternalLink,
  FileSpreadsheet,
  Layers,
  MapPin,
  Plus,
  Printer,
  QrCode,
  Settings2,
  Trash2,
  UserCog,
  Wand2,
  Wrench,
  X,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  MachineryAsset,
  MachineryServiceConfig,
  MachineryTechnician,
  MaintenanceTask,
} from '../../lib/types';
import {
  clearMaintenanceTasksForMonth,
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  generateMachineryMonthlySchedule,
  registerMachineryMovement,
  saveMachineryTechnician,
  updateGenericWorkspaceRecord,
  updateWorkspaceSettings,
} from '../../lib/erpService';
import { uploadKalpeMediaToStorage } from '../../lib/cloudFunctionsService';
import {
  formatTimestamp,
  normalizeSearch,
  printMachineryMovementDocument,
  printMachineryScheduleDocument,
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
import { QrLabelModal } from '../tools/QrScannerModal';
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

const SYMBOLS = ['●', '▲', '■', '◆', '★', '✚'];
const BASE_MACHINERY_CATEGORIES = [
  'PULIDORA',
  'ABRILLANTADORA',
  'ASPIRADORA',
  'HIDROJET',
  'ROTOVATOR',
  'SOPLADORA',
  'DESMALEZADORA',
  'OTRO',
];
const WEEKDAYS = [
  { id: 1, label: 'Lun' },
  { id: 2, label: 'Mar' },
  { id: 3, label: 'Mié' },
  { id: 4, label: 'Jue' },
  { id: 5, label: 'Vie' },
  { id: 6, label: 'Sáb' },
  { id: 7, label: 'Dom' },
];
const MONTH_NAMES_ES = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre',
];

function shiftYearMonth(ym: string, delta: number): string {
  const [yStr, mStr] = ym.split('-');
  const d = new Date(Number(yStr) || new Date().getFullYear(), ((Number(mStr) || 1) - 1) + delta, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

function formatYearMonthLabel(ym: string): string {
  const [yStr, mStr] = ym.split('-');
  const mIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
  return `${MONTH_NAMES_ES[mIdx]} ${yStr}`;
}

export const MachineryModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'fleet' | 'schedule' | 'locations' | 'movements'>('fleet');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [monthFilter, setMonthFilter] = useState(todayIso().slice(0, 7));
  const [selectedCalDay, setSelectedCalDay] = useState(todayIso());
  const [groupByCategory, setGroupByCategory] = useState(false);
  const [newCategoryName, setNewCategoryName] = useState('');
  const [showCatManager, setShowCatManager] = useState(false);
  const [busy, setBusy] = useState(false);

  const [assetModal, setAssetModal] = useState(false);
  const [editAsset, setEditAsset] = useState<MachineryAsset | null>(null);
  const [moveTarget, setMoveTarget] = useState<MachineryAsset | null>(null);
  const [taskModal, setTaskModal] = useState(false);
  const [editTask, setEditTask] = useState<MaintenanceTask | null>(null);
  const [techModal, setTechModal] = useState(false);
  const [editTech, setEditTech] = useState<MachineryTechnician | null>(null);
  const [batchModal, setBatchModal] = useState(false);
  const [clearMonthOpen, setClearMonthOpen] = useState(false);
  const [ruleModalLoc, setRuleModalLoc] = useState<string | null>(null);
  const [qrAsset, setQrAsset] = useState<MachineryAsset | null>(null);
  const [exportOpen, setExportOpen] = useState(false);
  const [uploadingMedia, setUploadingMedia] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Batch schedule modal
  const [batchMonth, setBatchMonth] = useState(todayIso().slice(0, 7));
  const [batchOverwrite, setBatchOverwrite] = useState(false);

  // Site service rule editor
  const [ruleIncluded, setRuleIncluded] = useState(true);
  const [ruleFreq, setRuleFreq] = useState<'MENSUAL' | 'QUINCENAL' | 'CORRECTIVO'>('MENSUAL');
  const [ruleDay1, setRuleDay1] = useState('10');
  const [ruleShift1, setRuleShift1] = useState<'MAÑANA' | 'TARDE'>('MAÑANA');
  const [ruleTech1, setRuleTech1] = useState('');
  const [ruleDay2, setRuleDay2] = useState('24');
  const [ruleShift2, setRuleShift2] = useState<'MAÑANA' | 'TARDE'>('TARDE');
  const [ruleTech2, setRuleTech2] = useState('');

  // Asset form
  const [mCode, setMCode] = useState('');
  const [mPrev, setMPrev] = useState('');
  const [mCat, setMCat] = useState('PULIDORA');
  const [mDesc, setMDesc] = useState('');
  const [mModel, setMModel] = useState('');
  const [mQty, setMQty] = useState('1');
  const [mLoc, setMLoc] = useState('');
  const [mStatus, setMStatus] = useState<MachineryAsset['status']>('OPERATIVA');
  const [mPhotoUrl, setMPhotoUrl] = useState('');
  const [mObs, setMObs] = useState('');

  // TR/RT form
  const [mvType, setMvType] = useState<'TRASLADO' | 'RETIRO'>('TRASLADO');
  const [mvDest, setMvDest] = useState('');
  const [mvStatus, setMvStatus] = useState<MachineryAsset['status']>('OPERATIVA');
  const [mvTrans, setMvTrans] = useState('');
  const [mvRec, setMvRec] = useState('');
  const [mvReason, setMvReason] = useState('');
  const [mvEvidenceUrl, setMvEvidenceUrl] = useState('');
  const [mvNotes, setMvNotes] = useState('');

  // Task form
  const [tAssetId, setTAssetId] = useState('');
  const [tAssetCode, setTAssetCode] = useState('');
  const [tAssetDesc, setTAssetDesc] = useState('');
  const [tLoc, setTLoc] = useState('');
  const [tTech, setTTech] = useState('');
  const [tFreq, setTFreq] = useState<MaintenanceTask['frequency']>('MENSUAL');
  const [tShift, setTShift] = useState<MaintenanceTask['shift']>('MAÑANA');
  const [tDate, setTDate] = useState(todayIso());
  const [tStatus, setTStatus] = useState<MaintenanceTask['status']>('PENDIENTE');
  const [tNotes, setTNotes] = useState('');

  // Technician form
  const [tcName, setTcName] = useState('');
  const [tcPhone, setTcPhone] = useState('');
  const [tcSpec, setTcSpec] = useState('Mantenimiento Preventivo');
  const [tcSymbol, setTcSymbol] = useState('●');
  const [tcWeekdays, setTcWeekdays] = useState<number[]>([1, 2, 3, 4, 5]);
  const [tcWeekends, setTcWeekends] = useState(false);
  const [tcActive, setTcActive] = useState(true);
  const [tcNotes, setTcNotes] = useState('');

  const customCats = snapshot.settings?.customMachineryCategories || [];
  const allCategories = useMemo(
    () => Array.from(new Set([...BASE_MACHINERY_CATEGORIES, ...customCats])),
    [customCats]
  );
  const savedConfigs = snapshot.settings?.machineryServiceConfigs || [];

  const fleet = useMemo(() => snapshot.machineryAssets.filter((m) => m.companyId === cid), [snapshot.machineryAssets, cid]);
  const movements = useMemo(() => snapshot.machineryMovements.filter((m) => m.companyId === cid), [snapshot.machineryMovements, cid]);
  const tasks = useMemo(() => snapshot.maintenanceTasks.filter((t) => t.companyId === cid), [snapshot.maintenanceTasks, cid]);
  const technicians = useMemo(() => snapshot.machineryTechnicians.filter((t) => t.companyId === cid), [snapshot.machineryTechnicians, cid]);

  const filteredFleet = useMemo(() => {
    const q = normalizeSearch(search);
    return fleet.filter(
      (m) =>
        (statusFilter === 'TODOS' || m.status === statusFilter) &&
        (!q || normalizeSearch(`${m.code} ${m.previousCode} ${m.category} ${m.description} ${m.model} ${m.currentLocation}`).includes(q))
    );
  }, [fleet, search, statusFilter]);

  const fleetGroupedByCategory = useMemo(() => {
    const map = new Map<string, MachineryAsset[]>();
    for (const m of filteredFleet) {
      const cat = (m.category || 'GENERAL').toUpperCase();
      const arr = map.get(cat) || [];
      arr.push(m);
      map.set(cat, arr);
    }
    return Array.from(map.entries()).sort((a, b) => a[0].localeCompare(b[0]));
  }, [filteredFleet]);

  const monthTasks = useMemo(
    () => tasks.filter((t) => !monthFilter || (t.scheduledDate || '').startsWith(monthFilter)),
    [tasks, monthFilter]
  );

  const filteredTasks = useMemo(() => {
    const q = normalizeSearch(search);
    return monthTasks.filter(
      (t) =>
        (statusFilter === 'TODOS' || t.status === statusFilter) &&
        (!q || normalizeSearch(`${t.assetCode} ${t.assetDescription} ${t.location} ${t.technicianName}`).includes(q))
    );
  }, [monthTasks, search, statusFilter]);

  const filteredMoves = useMemo(() => {
    const q = normalizeSearch(search);
    return movements.filter(
      (m) =>
        (statusFilter === 'TODOS' || m.movementType === statusFilter) &&
        (!q || normalizeSearch(`${m.controlNumber} ${m.assetCode} ${m.assetDescription} ${m.originLocation} ${m.destinationLocation}`).includes(q))
    );
  }, [movements, search, statusFilter]);

  const locationGroups = useMemo(() => {
    const map = new Map<string, { location: string; total: number; ok: number; repair: number; down: number }>();
    for (const m of fleet) {
      const loc = (m.currentLocation || 'SIN UBICACIÓN').toUpperCase();
      const prev = map.get(loc) || { location: m.currentLocation || 'SIN UBICACIÓN', total: 0, ok: 0, repair: 0, down: 0 };
      prev.total += 1;
      if (m.status === 'OPERATIVA') prev.ok += 1;
      else if (m.status === 'POR_REPARAR') prev.repair += 1;
      else prev.down += 1;
      map.set(loc, prev);
    }
    return Array.from(map.values()).sort((a, b) => b.total - a.total);
  }, [fleet]);

  const stats = useMemo(
    () => ({
      ok: fleet.filter((m) => m.status === 'OPERATIVA').length,
      repair: fleet.filter((m) => m.status === 'POR_REPARAR').length,
      down: fleet.filter((m) => m.status === 'SIN_REPARACION').length,
      pendingTasks: tasks.filter((t) => t.status === 'PENDIENTE').length,
    }),
    [fleet, tasks]
  );

  const techSymbolMap = useMemo(
    () => new Map(technicians.map((t) => [t.fullName.toUpperCase(), t.printSymbol || '●'])),
    [technicians]
  );

  const scheduleMetrics = useMemo(() => {
    const total = monthTasks.length;
    const executed = monthTasks.filter((t) => t.status === 'EJECUTADA').length;
    const compliancePct = total > 0 ? Math.round((executed / total) * 100) : 0;
    const workloadMap = new Map<string, { name: string; symbol: string; total: number; done: number }>();
    for (const t of monthTasks) {
      const key = (t.technicianName || 'Sin asignar').toUpperCase();
      const prev = workloadMap.get(key) || {
        name: t.technicianName || 'Sin asignar',
        symbol: techSymbolMap.get(key) || '●',
        total: 0,
        done: 0,
      };
      prev.total += 1;
      if (t.status === 'EJECUTADA') prev.done += 1;
      workloadMap.set(key, prev);
    }
    return { total, executed, compliancePct, workload: Array.from(workloadMap.values()) };
  }, [monthTasks, techSymbolMap]);

  const calendarCells = useMemo(() => {
    const [yStr, mStr] = monthFilter.split('-');
    const year = Number(yStr) || new Date().getFullYear();
    const monthIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
    const daysInMonth = new Date(year, monthIdx + 1, 0).getDate();
    const firstJsDow = new Date(year, monthIdx, 1).getDay();
    const leadingBlanks = (firstJsDow + 6) % 7;
    const byDay = new Map<string, MaintenanceTask[]>();
    for (const t of monthTasks) {
      if (!t.scheduledDate) continue;
      const arr = byDay.get(t.scheduledDate) || [];
      arr.push(t);
      byDay.set(t.scheduledDate, arr);
    }
    const cells: Array<{ dayNum: number | null; iso: string; items: MaintenanceTask[] }> = [];
    for (let i = 0; i < leadingBlanks; i++) cells.push({ dayNum: null, iso: `blank-${i}`, items: [] });
    for (let d = 1; d <= daysInMonth; d++) {
      const iso = `${monthFilter}-${String(d).padStart(2, '0')}`;
      cells.push({ dayNum: d, iso, items: byDay.get(iso) || [] });
    }
    return cells;
  }, [monthFilter, monthTasks]);

  const selectedDayTasks = useMemo(
    () => monthTasks.filter((t) => t.scheduledDate === selectedCalDay),
    [monthTasks, selectedCalDay]
  );

  const openAssetForm = (m?: MachineryAsset) => {
    setEditAsset(m || null);
    setMCode(m?.code || '');
    setMPrev(m?.previousCode || '');
    setMCat(m?.category || 'PULIDORA');
    setMDesc(m?.description || '');
    setMModel(m?.model || '');
    setMQty(String(m?.quantity ?? 1));
    setMLoc(m?.currentLocation || company?.warehouseName || 'ALMACEN CENTRAL');
    setMStatus(m?.status || 'OPERATIVA');
    setMPhotoUrl(m?.photoUrl || '');
    setMObs(m?.observations || '');
    setAssetModal(true);
  };

  const openMoveModal = (m: MachineryAsset) => {
    setMoveTarget(m);
    setMvType('TRASLADO');
    setMvDest('');
    setMvStatus(m.status);
    setMvTrans('');
    setMvRec('');
    setMvReason('Traslado operativo a sede');
    setMvEvidenceUrl('');
    setMvNotes('');
  };

  const handleUploadMachineryFile = async (file: File, target: 'asset' | 'movement') => {
    if (!wsId) return;
    setUploadingMedia(true);
    try {
      const url = await uploadKalpeMediaToStorage({
        file,
        scope: 'workspace',
        scopeId: wsId,
        folder: target === 'asset' ? 'machinery_assets' : 'machinery_movements',
      });
      if (target === 'asset') setMPhotoUrl(url);
      else setMvEvidenceUrl(url);
      onNotify('Archivo subido a Firebase Storage.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error subiendo archivo', 'error');
    } finally {
      setUploadingMedia(false);
    }
  };

  const openTaskForm = (t?: MaintenanceTask) => {
    setEditTask(t || null);
    const defAsset = fleet[0];
    setTAssetId(t?.assetId || defAsset?.id || '');
    setTAssetCode(t?.assetCode || defAsset?.code || '');
    setTAssetDesc(t?.assetDescription || defAsset?.description || '');
    setTLoc(t?.location || defAsset?.currentLocation || company?.warehouseName || 'ALMACEN');
    setTTech(t?.technicianName || technicians.find((x) => x.active)?.fullName || '');
    setTFreq(t?.frequency || 'MENSUAL');
    setTShift(t?.shift || 'MAÑANA');
    setTDate(t?.scheduledDate || selectedCalDay || todayIso());
    setTStatus(t?.status || 'PENDIENTE');
    setTNotes(t?.notes || '');
    setTaskModal(true);
  };

  const openTechForm = (tc?: MachineryTechnician) => {
    setEditTech(tc || null);
    setTcName(tc?.fullName || '');
    setTcPhone(tc?.phone || '');
    setTcSpec(tc?.specialty || 'Mantenimiento Preventivo y Correctivo');
    setTcSymbol(tc?.printSymbol || SYMBOLS[technicians.length % SYMBOLS.length]);
    setTcWeekdays(tc?.availableWeekdays?.length ? tc.availableWeekdays : [1, 2, 3, 4, 5]);
    setTcWeekends(Boolean(tc?.allowWeekends));
    setTcActive(tc?.active ?? true);
    setTcNotes(tc?.notes || '');
    setTechModal(true);
  };

  const openRuleModal = (location: string) => {
    const existing = savedConfigs.find((c) => c.location.toUpperCase() === location.toUpperCase());
    const fallbackTech = technicians.find((t) => t.active)?.fullName || '';
    setRuleModalLoc(location);
    setRuleIncluded(existing?.included ?? true);
    setRuleFreq((existing?.frequency as typeof ruleFreq) || 'MENSUAL');
    setRuleDay1(String(existing?.dayV1 ?? 10));
    setRuleShift1((existing?.shiftV1 as typeof ruleShift1) || 'MAÑANA');
    setRuleTech1(existing?.techV1 || fallbackTech);
    setRuleDay2(String(existing?.dayV2 ?? 24));
    setRuleShift2((existing?.shiftV2 as typeof ruleShift2) || 'TARDE');
    setRuleTech2(existing?.techV2 || fallbackTech);
  };

  const saveSiteRule = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !ruleModalLoc) return;
    setBusy(true);
    const nextCfg: MachineryServiceConfig = {
      location: ruleModalLoc,
      included: ruleIncluded,
      frequency: ruleFreq,
      dayV1: Math.max(1, Math.min(31, parseInt(ruleDay1, 10) || 10)),
      shiftV1: ruleShift1,
      techV1: ruleTech1.trim(),
      dayV2: ruleFreq === 'QUINCENAL' ? Math.max(1, Math.min(31, parseInt(ruleDay2, 10) || 24)) : undefined,
      shiftV2: ruleFreq === 'QUINCENAL' ? ruleShift2 : undefined,
      techV2: ruleFreq === 'QUINCENAL' ? ruleTech2.trim() : undefined,
    };
    const nextList = [
      ...savedConfigs.filter((c) => c.location.toUpperCase() !== ruleModalLoc.toUpperCase()),
      nextCfg,
    ];
    try {
      await updateWorkspaceSettings(db, wsId, user, { machineryServiceConfigs: nextList });
      onNotify(`Regla de mantenimiento guardada para ${ruleModalLoc}.`);
      setRuleModalLoc(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando regla de sede', 'error');
    } finally {
      setBusy(false);
    }
  };

  const addCustomCategory = async () => {
    const clean = newCategoryName.trim().toUpperCase();
    if (!clean || !wsId) return;
    if (allCategories.includes(clean)) {
      onNotify('Esa categoría ya existe.', 'error');
      return;
    }
    setBusy(true);
    try {
      await updateWorkspaceSettings(db, wsId, user, {
        customMachineryCategories: [...customCats, clean],
      });
      setNewCategoryName('');
      onNotify(`Categoría ${clean} agregada.`);
    } finally {
      setBusy(false);
    }
  };

  const removeCustomCategory = async (cat: string) => {
    if (!wsId) return;
    setBusy(true);
    try {
      await updateWorkspaceSettings(db, wsId, user, {
        customMachineryCategories: customCats.filter((x) => x !== cat),
      });
      onNotify(`Categoría ${cat} eliminada.`);
    } finally {
      setBusy(false);
    }
  };

  const runBatchMachinery = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    // If no explicit rules saved, auto-build default monthly configs for all locations
    const effectiveConfigs: MachineryServiceConfig[] =
      savedConfigs.length > 0
        ? savedConfigs
        : locationGroups.map((lg, idx) => ({
            location: lg.location,
            included: true,
            frequency: 'MENSUAL',
            dayV1: ((idx * 3) % 20) + 3,
            shiftV1: 'MAÑANA',
            techV1: technicians.find((t) => t.active)?.fullName || 'Técnico Asignado',
          }));
    setBusy(true);
    try {
      const created = await generateMachineryMonthlySchedule(
        db,
        wsId,
        user,
        cid,
        batchMonth,
        fleet,
        effectiveConfigs,
        technicians,
        tasks,
        batchOverwrite
      );
      setMonthFilter(batchMonth);
      onNotify(`Cronograma generado: ${created} tareas creadas para ${formatYearMonthLabel(batchMonth)}.`);
      setBatchModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando cronograma', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveAsset = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      companyId: cid,
      code: mCode.trim().toUpperCase(),
      previousCode: mPrev.trim().toUpperCase(),
      category: mCat.trim().toUpperCase() || 'MAQUINARIA',
      description: mDesc.trim(),
      model: mModel.trim(),
      quantity: Math.max(1, parseInt(mQty, 10) || 1),
      currentLocation: mLoc.trim() || company?.warehouseName || 'ALMACEN',
      status: mStatus,
      photoUrl: mPhotoUrl.trim(),
      observations: mObs.trim(),
    };
    try {
      if (editAsset) await updateGenericWorkspaceRecord(db, wsId, 'machinery_assets', editAsset.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'machinery_assets', 'maq', { ...payload, userId: user.uid });
      onNotify('Equipo guardado.');
      setAssetModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando equipo', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitMove = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !moveTarget) return;
    setBusy(true);
    try {
      const code = await registerMachineryMovement(db, wsId, user, role, company, moveTarget, {
        movementType: mvType,
        destinationLocation: mvDest,
        resultingStatus: mvStatus,
        transportName: mvTrans,
        receiverName: mvRec || 'Almacén / Sede',
        reason: mvReason || 'Traslado de equipo',
        evidenceUrl: mvEvidenceUrl.trim() || undefined,
        notes: mvNotes,
      });
      onNotify(`${mvType} ${code} registrado y ubicación actualizada.`);
      setMoveTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando movimiento', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveTask = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      companyId: cid,
      assetId: tAssetId,
      assetCode: tAssetCode.trim().toUpperCase(),
      assetDescription: tAssetDesc.trim(),
      location: tLoc.trim() || company?.warehouseName || 'ALMACEN',
      technicianName: tTech.trim(),
      frequency: tFreq,
      shift: tShift,
      scheduledDate: tDate || todayIso(),
      status: tStatus,
      notes: tNotes.trim(),
    };
    try {
      if (editTask) await updateGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', editTask.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', 'mnt', { ...payload, userId: user.uid });
      onNotify('Tarea de mantenimiento guardada.');
      setTaskModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando tarea', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveTech = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      await saveMachineryTechnician(db, wsId, user, {
        id: editTech?.id,
        companyId: cid,
        fullName: tcName,
        phone: tcPhone,
        specialty: tcSpec,
        printSymbol: tcSymbol,
        availableWeekdays: tcWeekdays,
        allowWeekends: tcWeekends,
        active: tcActive,
        notes: tcNotes,
      });
      onNotify('Técnico de mantenimiento guardado.');
      setTechModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando técnico', 'error');
    } finally {
      setBusy(false);
    }
  };

  const renderAssetTable = (rows: MachineryAsset[]) => (
    <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
      <table className="w-full text-left text-xs">
        <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
          <tr>
            <th className="px-4 py-3">Código</th>
            <th className="px-4 py-3">Equipo / Categoría</th>
            <th className="px-4 py-3">Ubicación</th>
            <th className="px-4 py-3">Estado</th>
            <th className="px-4 py-3 text-right">Acciones</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-kalpe-border">
          {rows.map((m) => (
            <tr key={m.id} className="hover:bg-kalpe-surfaceAlt/40">
              <td className="px-4 py-3">
                <div className="font-mono font-bold text-kalpe-primary">{m.code}</div>
                {m.previousCode && <div className="font-mono text-[10px] text-kalpe-inkMuted">Ant: {m.previousCode}</div>}
              </td>
              <td className="px-4 py-3">
                <div className="flex items-center gap-2.5">
                  {m.photoUrl && (
                    <a href={m.photoUrl} target="_blank" rel="noreferrer" title="Ver foto del equipo">
                      <img src={m.photoUrl} alt={m.code} className="h-9 w-9 rounded-lg border border-kalpe-border object-cover" />
                    </a>
                  )}
                  <div>
                    <div className="font-semibold">{m.description}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">{m.category} {m.model ? `· ${m.model}` : ''}</div>
                  </div>
                </div>
              </td>
              <td className="px-4 py-3">{m.currentLocation || '—'}</td>
              <td className="px-4 py-3"><StatusBadge label={m.status} tone={m.status === 'OPERATIVA' ? 'emerald' : m.status === 'POR_REPARAR' ? 'amber' : 'crimson'} /></td>
              <td className="px-4 py-3 text-right">
                <div className="flex justify-end gap-1">
                  <button type="button" onClick={() => setQrAsset(m)} className="rounded-lg border border-kalpe-border p-1.5" title="Etiqueta QR"><QrCode className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => openMoveModal(m)} className="rounded-lg border border-kalpe-primary/50 px-2 py-1 text-[10px] font-bold text-kalpe-primary" title="Registrar TR / RT">
                    <ArrowLeftRight className="inline h-3 w-3" /> TR/RT
                  </button>
                  <button type="button" onClick={() => openAssetForm(m)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'machinery_assets', id: m.id, label: m.code })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Maquinaria, Mantenimiento y Traslados TR/RT"
        subtitle={`Flota técnica, calendario mensual con símbolos de técnicos, reglas por sede y notas TR/RT de ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button type="button" onClick={() => onOpenImport('MACHINERY')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Excel
              </button>
            )}
            {tab === 'fleet' && (
              <>
                <button type="button" onClick={() => setShowCatManager((v) => !v)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                  <Settings2 className="h-3.5 w-3.5" /> Categorías
                </button>
                <button type="button" onClick={() => printMachineryScheduleDocument(tasks, technicians, filteredFleet, monthFilter || 'General', company, snapshot.noteTemplates)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                  <Printer className="h-3.5 w-3.5" /> PDF Flota
                </button>
              </>
            )}
            {tab === 'schedule' && (
              <>
                <button type="button" onClick={() => { setBatchMonth(monthFilter); setBatchModal(true); }} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
                  <Wand2 className="h-3.5 w-3.5" /> Generar Mes
                </button>
                <button type="button" onClick={() => openTechForm()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                  <UserCog className="h-3.5 w-3.5" /> + Técnico
                </button>
                <button type="button" onClick={() => printMachineryScheduleDocument(filteredTasks, technicians, fleet, monthFilter || 'General', company, snapshot.noteTemplates)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                  <Printer className="h-3.5 w-3.5" /> PDF Cronograma
                </button>
              </>
            )}
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> Exportar
            </button>
            <button
              type="button"
              data-tour-id="machinery_primary_action_button"
              onClick={() => (tab === 'schedule' ? openTaskForm() : openAssetForm())}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> {tab === 'schedule' ? 'Programar Visita' : 'Nuevo Equipo'}
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Operativas" value={String(stats.ok)} tone="emerald" />
        <StatTile label="Por Reparar" value={String(stats.repair)} tone={stats.repair > 0 ? 'amber' : 'default'} />
        <StatTile label="Sin Reparación" value={String(stats.down)} tone={stats.down > 0 ? 'crimson' : 'default'} />
        <StatTile label="Mant. Pendientes" value={String(stats.pendingTasks)} tone="primary" />
      </div>

      <div data-tour-id="machinery_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
            setStatusFilter('TODOS');
          }}
          tabs={[
            { id: 'fleet', label: 'Flota Equipos', count: fleet.length, icon: <Wrench className="h-3.5 w-3.5" /> },
            { id: 'schedule', label: 'Calendario Mantenimiento', count: tasks.length, icon: <CalendarDays className="h-3.5 w-3.5" /> },
            { id: 'locations', label: 'Por Sede / Ubicación', count: locationGroups.length, icon: <MapPin className="h-3.5 w-3.5" /> },
            { id: 'movements', label: 'Notas TR / RT', count: movements.length, icon: <ArrowLeftRight className="h-3.5 w-3.5" /> },
          ]}
        />
      </div>

      {tab === 'fleet' && showCatManager && (
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-2.5">
          <div className="font-bold">Categorías de Maquinaria (Base y Personalizadas)</div>
          <div className="flex flex-wrap gap-1.5">
            {BASE_MACHINERY_CATEGORIES.map((c) => (
              <span key={c} className="rounded-lg bg-kalpe-surfaceAlt px-2.5 py-1 font-mono text-[10px] font-bold">{c}</span>
            ))}
            {customCats.map((c) => (
              <span key={c} className="inline-flex items-center gap-1 rounded-lg bg-kalpe-primary/15 px-2.5 py-1 font-mono text-[10px] font-bold text-kalpe-primary">
                {c}
                <button type="button" onClick={() => void removeCustomCategory(c)} className="hover:text-kalpe-crimson"><X className="h-3 w-3" /></button>
              </span>
            ))}
          </div>
          <div className="flex gap-2 max-w-sm">
            <input value={newCategoryName} onChange={(e) => setNewCategoryName(e.target.value)} placeholder="Nueva categoría (ej: LAVADORA ALFOMBRAS)" className={inputCls} />
            <button type="button" disabled={busy || !newCategoryName.trim()} onClick={() => void addCustomCategory()} className="rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk">Agregar</button>
          </div>
        </div>
      )}

      {tab !== 'locations' && (
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder="Buscar código, equipo, sede, técnico..."
          resultCount={tab === 'fleet' ? filteredFleet.length : tab === 'schedule' ? filteredTasks.length : filteredMoves.length}
        >
          {tab === 'fleet' && (
            <button
              type="button"
              onClick={() => setGroupByCategory((v) => !v)}
              className={`flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-bold ${
                groupByCategory ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border bg-kalpe-surfaceAlt'
              }`}
            >
              <Layers className="h-3.5 w-3.5" /> {groupByCategory ? 'Agrupado por Categoría' : 'Agrupar Categoría'}
            </button>
          )}
          {tab === 'schedule' && (
            <input type="month" value={monthFilter} onChange={(e) => setMonthFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs" />
          )}
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todos</option>
            {tab === 'fleet' && (
              <>
                <option value="OPERATIVA">Operativa</option>
                <option value="POR_REPARAR">Por reparar</option>
                <option value="SIN_REPARACION">Sin reparación</option>
              </>
            )}
            {tab === 'schedule' && (
              <>
                <option value="PENDIENTE">Pendiente</option>
                <option value="EJECUTADA">Ejecutada</option>
                <option value="REPROGRAMADA">Reprogramada</option>
                <option value="NO_EJECUTADA">No ejecutada</option>
              </>
            )}
            {tab === 'movements' && (
              <>
                <option value="TRASLADO">Traslado (TR)</option>
                <option value="RETIRO">Retiro (RT)</option>
              </>
            )}
          </select>
        </SearchFilterBar>
      )}

      {tab === 'fleet' && (
        filteredFleet.length === 0 ? (
          <EmptyState title="Sin equipos registrados" subtitle="Registra maquinaria o importa tu inventario desde Excel." />
        ) : groupByCategory ? (
          <div className="space-y-4">
            {fleetGroupedByCategory.map(([catName, catItems]) => (
              <div key={catName} className="space-y-2">
                <div className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/60 px-4 py-2 text-xs">
                  <span className="font-extrabold text-kalpe-primary">{catName}</span>
                  <span className="font-mono font-bold text-kalpe-inkMuted">{catItems.length} equipos</span>
                </div>
                {renderAssetTable(catItems)}
              </div>
            ))}
          </div>
        ) : (
          renderAssetTable(filteredFleet)
        )
      )}

      {tab === 'schedule' && (
        <div className="space-y-4">
          {/* Compliance % & Technician Workload Cards */}
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <StatTile
              label="Cumplimiento del Mes"
              value={`${scheduleMetrics.compliancePct}%`}
              helper={`${scheduleMetrics.executed} de ${scheduleMetrics.total} ejecutadas`}
              tone={scheduleMetrics.compliancePct >= 80 ? 'emerald' : 'amber'}
            />
            {scheduleMetrics.workload.slice(0, 3).map((w) => (
              <StatTile
                key={w.name}
                label={`${w.symbol} ${w.name}`}
                value={`${w.done}/${w.total}`}
                helper="Visitas ejecutadas / asignadas"
                tone="primary"
              />
            ))}
          </div>

          {/* 7-column Visual Monthly Calendar Grid */}
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <span className="text-sm font-extrabold">Calendario Mensual de Mantenimiento</span>
              <div className="flex flex-wrap items-center gap-2">
                <button type="button" onClick={() => setMonthFilter(shiftYearMonth(monthFilter, -1))} className="rounded-lg border border-kalpe-border p-1.5"><ChevronLeft className="h-3.5 w-3.5" /></button>
                <span className="min-w-[130px] text-center font-bold">{formatYearMonthLabel(monthFilter)}</span>
                <button type="button" onClick={() => setMonthFilter(shiftYearMonth(monthFilter, 1))} className="rounded-lg border border-kalpe-border p-1.5"><ChevronRight className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => setClearMonthOpen(true)} className="rounded-lg border border-kalpe-crimson/40 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-crimson hover:bg-kalpe-crimson/10">
                  Vaciar Mes
                </button>
              </div>
            </div>

            <div className="grid grid-cols-7 gap-1 text-center text-[10px] font-bold uppercase text-kalpe-inkMuted">
              {WEEKDAYS.map((d) => <div key={d.id} className="py-1">{d.label}</div>)}
            </div>
            <div className="mt-1 grid grid-cols-7 gap-1">
              {calendarCells.map((cell) => {
                if (cell.dayNum === null) return <div key={cell.iso} className="h-14 rounded-xl bg-kalpe-surfaceAlt/20" />;
                const isSelected = cell.iso === selectedCalDay;
                const symbols = Array.from(
                  new Set(cell.items.map((it) => techSymbolMap.get((it.technicianName || '').toUpperCase()) || '●'))
                );
                return (
                  <button
                    key={cell.iso}
                    type="button"
                    onClick={() => setSelectedCalDay(cell.iso)}
                    className={`flex h-14 flex-col justify-between rounded-xl border p-1.5 text-left transition ${
                      isSelected ? 'border-kalpe-primary bg-kalpe-primary/10 ring-1 ring-kalpe-primary' : 'border-kalpe-border bg-kalpe-surfaceAlt/30 hover:border-kalpe-primary/50'
                    }`}
                  >
                    <span className={`font-mono text-[11px] font-bold ${isSelected ? 'text-kalpe-primary' : ''}`}>{cell.dayNum}</span>
                    {cell.items.length > 0 && (
                      <div className="flex items-center justify-between gap-1">
                        <span className="truncate text-[11px] text-kalpe-primary">{symbols.join('')}</span>
                        <span className="rounded bg-kalpe-surface px-1 font-mono text-[9px] font-bold">{cell.items.length}</span>
                      </div>
                    )}
                  </button>
                );
              })}
            </div>

            {selectedDayTasks.length > 0 && (
              <div className="mt-3 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
                <div className="mb-1.5 font-bold">Mantenimientos del {selectedCalDay} ({selectedDayTasks.length})</div>
                <div className="grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
                  {selectedDayTasks.map((t) => (
                    <div key={t.id} className="flex items-center justify-between rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5 text-[11px]">
                      <span className="truncate">
                        <strong className="text-kalpe-primary">{techSymbolMap.get(t.technicianName.toUpperCase()) || '●'} {t.assetCode}</strong> · {t.location}
                      </span>
                      <StatusBadge label={t.status} tone={t.status === 'EJECUTADA' ? 'emerald' : 'amber'} />
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5 text-xs">
            <div className="mb-2 flex items-center justify-between">
              <span className="font-bold">Técnicos Asignados (Leyenda del Cronograma PDF)</span>
              <button type="button" onClick={() => openTechForm()} className="text-[11px] font-bold text-kalpe-primary hover:underline">+ Agregar Técnico</button>
            </div>
            {technicians.length === 0 ? (
              <p className="text-[11px] text-kalpe-inkMuted">Agrega técnicos de mantenimiento con su símbolo identificador (● ▲ ■ ◆ ★ ✚).</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {technicians.map((tc) => (
                  <div key={tc.id} className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-3 py-1.5">
                    <span className="text-sm font-bold text-kalpe-primary">{tc.printSymbol}</span>
                    <div>
                      <div className="font-bold">{tc.fullName}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{tc.specialty}</div>
                    </div>
                    <button type="button" onClick={() => openTechForm(tc)} className="rounded p-1 hover:bg-kalpe-border/40"><Edit3 className="h-3 w-3" /></button>
                    <button type="button" onClick={() => setDeleteTarget({ col: 'machinery_technicians', id: tc.id, label: tc.fullName })} className="rounded p-1 text-kalpe-crimson hover:bg-kalpe-crimson/10"><Trash2 className="h-3 w-3" /></button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {filteredTasks.length === 0 ? (
            <EmptyState title="Sin visitas programadas" subtitle="Usa 'Generar Mes' usando tus reglas por sede o programa visitas individuales." />
          ) : (
            <div className="space-y-2.5">
              {filteredTasks.map((t) => (
                <div key={t.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-bold text-kalpe-primary">{t.assetCode}</span>
                      <StatusBadge label={t.status} tone={t.status === 'EJECUTADA' ? 'emerald' : t.status === 'PENDIENTE' ? 'amber' : 'neutral'} />
                      <StatusBadge label={`${t.frequency} · ${t.shift}`} tone="neutral" />
                    </div>
                    <div className="mt-1 font-bold">{t.assetDescription}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Fecha: {t.scheduledDate} · Sede: {t.location || '—'} · Técnico: {techSymbolMap.get(t.technicianName.toUpperCase()) || '●'} {t.technicianName || '—'}
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {t.status !== 'EJECUTADA' && (
                      <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', t.id, { status: 'EJECUTADA' }).then(() => onNotify('Mantenimiento ejecutado.'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white">Ejecutar</button>
                    )}
                    <button type="button" onClick={() => openTaskForm(t)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                    <button type="button" onClick={() => setDeleteTarget({ col: 'maintenance_tasks', id: t.id, label: t.assetCode })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'locations' && (
        locationGroups.length === 0 ? (
          <EmptyState title="Sin ubicaciones" subtitle="Agrega equipos a tu flota para agruparlos por sede y configurar su frecuencia de mantenimiento." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {locationGroups.map((loc) => {
              const cfg = savedConfigs.find((c) => c.location.toUpperCase() === loc.location.toUpperCase());
              return (
                <div key={loc.location} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs transition hover:border-kalpe-primary/60">
                  <div className="flex items-center justify-between">
                    <button
                      type="button"
                      onClick={() => {
                        setSearch(loc.location);
                        setTab('fleet');
                      }}
                      className="text-left font-bold hover:text-kalpe-primary"
                    >
                      {loc.location}
                    </button>
                    <span className="rounded-full bg-kalpe-primary/15 px-2.5 py-0.5 font-mono font-bold text-kalpe-primary">{loc.total} eq.</span>
                  </div>
                  <div className="mt-2 flex gap-2 text-[11px]">
                    <span className="text-kalpe-emerald">● {loc.ok} Operativas</span>
                    <span className="text-kalpe-amber">● {loc.repair} Reparar</span>
                    <span className="text-kalpe-crimson">● {loc.down} Baja</span>
                  </div>
                  <div className="mt-3 flex items-center justify-between border-t border-kalpe-border pt-2.5">
                    <div className="text-[10px] text-kalpe-inkMuted">
                      {cfg ? (
                        <>
                          {cfg.included ? 'Incluida' : 'Excluida'} · <strong>{cfg.frequency}</strong> Día {cfg.dayV1} ({cfg.techV1 || 'Sin téc.'})
                        </>
                      ) : (
                        'Sin regla personalizada (Mensual por defecto)'
                      )}
                    </div>
                    <button
                      type="button"
                      onClick={() => openRuleModal(loc.location)}
                      className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[10px] font-bold hover:border-kalpe-primary"
                    >
                      Regla Servicio
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {tab === 'movements' && (
        filteredMoves.length === 0 ? (
          <EmptyState title="Sin notas TR / RT" subtitle="Usa el botón TR/RT en Flota Equipos para emitir notas de traslado o retiro con PDF." />
        ) : (
          <div className="space-y-2.5">
            {filteredMoves.map((mv) => (
              <div key={mv.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{mv.controlNumber}</span>
                    <StatusBadge label={mv.movementType} tone={mv.movementType === 'RETIRO' ? 'amber' : 'primary'} />
                    <span className="text-[10px] text-kalpe-inkMuted">{formatTimestamp(mv.createdAt)}</span>
                  </div>
                  <div className="mt-1 font-bold">{mv.assetCode} — {mv.assetDescription}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{mv.originLocation} → <strong>{mv.destinationLocation}</strong> · Estado: {mv.resultingStatus} · Recibe: {mv.receiverName || '—'}</div>
                  {mv.evidenceUrl && (
                    <a href={mv.evidenceUrl} target="_blank" rel="noreferrer" className="mt-1 inline-flex items-center gap-1 text-[11px] font-bold text-kalpe-primary hover:underline">
                      <ExternalLink className="h-3 w-3" /> Ver soporte / evidencia adjunta
                    </a>
                  )}
                </div>
                <button type="button" onClick={() => printMachineryMovementDocument(mv, company, snapshot.noteTemplates)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-3 py-1.5 text-[11px] font-bold hover:border-kalpe-primary">
                  <Printer className="h-3.5 w-3.5" /> Imprimir PDF
                </button>
              </div>
            ))}
          </div>
        )
      )}

      {/* Batch Schedule Modal */}
      <ModalDialog open={batchModal} title="Generar Cronograma Mensual de Maquinaria" size="sm" onClose={() => setBatchModal(false)}>
        <form onSubmit={runBatchMachinery} className="space-y-3 text-xs">
          <Field label="Mes a planificar *">
            <input type="month" required value={batchMonth} onChange={(e) => setBatchMonth(e.target.value)} className={inputCls} />
          </Field>
          <p className="text-[11px] text-kalpe-inkMuted">
            Generará visitas automáticas respetando las reglas configuradas por sede ({savedConfigs.filter((c) => c.included).length} sedes con regla) y los días hábiles de cada técnico.
          </p>
          <label className="flex items-center gap-2 font-semibold">
            <input type="checkbox" checked={batchOverwrite} onChange={(e) => setBatchOverwrite(e.target.checked)} />
            Reemplazar tareas existentes de ese mes
          </label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setBatchModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Generando...' : 'Generar Cronograma'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Site Maintenance Service Rule Modal */}
      <ModalDialog open={Boolean(ruleModalLoc)} title={`Regla de Mantenimiento — ${ruleModalLoc || ''}`} size="md" onClose={() => setRuleModalLoc(null)}>
        <form onSubmit={saveSiteRule} className="space-y-3 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <label className="flex items-center gap-2 font-bold">
              <input type="checkbox" checked={ruleIncluded} onChange={(e) => setRuleIncluded(e.target.checked)} />
              Incluir esta sede en generación mensual automática
            </label>
          </div>
          <Field label="Frecuencia de Visita">
            <select value={ruleFreq} onChange={(e) => setRuleFreq(e.target.value as typeof ruleFreq)} className={inputCls}>
              <option value="MENSUAL">Mensual (1 visita)</option>
              <option value="QUINCENAL">Quincenal (2 visitas)</option>
              <option value="CORRECTIVO">Solo Correctivo</option>
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Día Visita 1 (1-31)"><input type="number" min="1" max="31" value={ruleDay1} onChange={(e) => setRuleDay1(e.target.value)} className={inputCls} /></Field>
            <Field label="Turno Visita 1">
              <select value={ruleShift1} onChange={(e) => setRuleShift1(e.target.value as typeof ruleShift1)} className={inputCls}>
                <option value="MAÑANA">Mañana</option>
                <option value="TARDE">Tarde</option>
              </select>
            </Field>
            <Field label="Técnico Visita 1">
              {technicians.length > 0 ? (
                <select value={ruleTech1} onChange={(e) => setRuleTech1(e.target.value)} className={inputCls}>
                  <option value="">-- Automático --</option>
                  {technicians.map((t) => <option key={t.id} value={t.fullName}>{t.printSymbol} {t.fullName}</option>)}
                </select>
              ) : (
                <input value={ruleTech1} onChange={(e) => setRuleTech1(e.target.value)} className={inputCls} />
              )}
            </Field>
          </div>
          {ruleFreq === 'QUINCENAL' && (
            <div className="grid gap-3 sm:grid-cols-3">
              <Field label="Día Visita 2 (1-31)"><input type="number" min="1" max="31" value={ruleDay2} onChange={(e) => setRuleDay2(e.target.value)} className={inputCls} /></Field>
              <Field label="Turno Visita 2">
                <select value={ruleShift2} onChange={(e) => setRuleShift2(e.target.value as typeof ruleShift2)} className={inputCls}>
                  <option value="MAÑANA">Mañana</option>
                  <option value="TARDE">Tarde</option>
                </select>
              </Field>
              <Field label="Técnico Visita 2">
                {technicians.length > 0 ? (
                  <select value={ruleTech2} onChange={(e) => setRuleTech2(e.target.value)} className={inputCls}>
                    <option value="">-- Igual a Visita 1 --</option>
                    {technicians.map((t) => <option key={t.id} value={t.fullName}>{t.printSymbol} {t.fullName}</option>)}
                  </select>
                ) : (
                  <input value={ruleTech2} onChange={(e) => setRuleTech2(e.target.value)} className={inputCls} />
                )}
              </Field>
            </div>
          )}
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRuleModalLoc(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Regla</button>
          </div>
        </form>
      </ModalDialog>

      {/* Asset Modal */}
      <ModalDialog open={assetModal} title={editAsset ? `Editar ${editAsset.code}` : 'Nuevo Equipo'} size="md" onClose={() => setAssetModal(false)}>
        <form onSubmit={saveAsset} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required minLength={2} value={mCode} onChange={(e) => setMCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Código anterior"><input value={mPrev} onChange={(e) => setMPrev(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría">
              <select value={allCategories.includes(mCat.toUpperCase()) ? mCat.toUpperCase() : 'OTRO'} onChange={(e) => setMCat(e.target.value)} className={inputCls}>
                {allCategories.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </Field>
            <Field label="Modelo"><input value={mModel} onChange={(e) => setMModel(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad"><input type="number" min="1" value={mQty} onChange={(e) => setMQty(e.target.value)} className={inputCls} /></Field>
            <Field label="Estado">
              <select value={mStatus} onChange={(e) => setMStatus(e.target.value as MachineryAsset['status'])} className={inputCls}>
                <option value="OPERATIVA">Operativa</option>
                <option value="POR_REPARAR">Por reparar</option>
                <option value="SIN_REPARACION">Sin reparación</option>
              </select>
            </Field>
          </div>
          <Field label="Descripción *"><input required minLength={2} value={mDesc} onChange={(e) => setMDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Ubicación actual *"><input required minLength={1} value={mLoc} onChange={(e) => setMLoc(e.target.value)} className={inputCls} /></Field>
          <Field label="Foto del Equipo (Firebase Storage)">
            <div className="flex flex-wrap items-center gap-2">
              <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 text-xs font-bold hover:border-kalpe-primary">
                <Camera className="h-3.5 w-3.5" /> {uploadingMedia ? 'Subiendo...' : 'Subir Foto'}
                <input
                  type="file"
                  accept="image/*"
                  disabled={uploadingMedia}
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && void handleUploadMachineryFile(e.target.files[0], 'asset')}
                />
              </label>
              {mPhotoUrl && (
                <div className="flex items-center gap-2">
                  <img src={mPhotoUrl} alt="Equipo" className="h-10 w-10 rounded-lg border border-kalpe-border object-cover" />
                  <button type="button" onClick={() => setMPhotoUrl('')} className="text-[11px] font-bold text-kalpe-crimson hover:underline">Quitar</button>
                </div>
              )}
            </div>
          </Field>
          <Field label="Observaciones"><input value={mObs} onChange={(e) => setMObs(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAssetModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy || uploadingMedia} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* TR/RT Movement Modal */}
      <ModalDialog open={Boolean(moveTarget)} title={`Mover Equipo — ${moveTarget?.code || ''}`} subtitle={`Origen actual: ${moveTarget?.currentLocation || 'Almacén'}`} size="md" onClose={() => setMoveTarget(null)}>
        <form onSubmit={submitMove} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo de nota">
              <select value={mvType} onChange={(e) => setMvType(e.target.value as 'TRASLADO' | 'RETIRO')} className={inputCls}>
                <option value="TRASLADO">Traslado (TR)</option>
                <option value="RETIRO">Retiro a taller/almacén (RT)</option>
              </select>
            </Field>
            <Field label="Estado resultante">
              <select value={mvStatus} onChange={(e) => setMvStatus(e.target.value as MachineryAsset['status'])} className={inputCls}>
                <option value="OPERATIVA">Operativa</option>
                <option value="POR_REPARAR">Por reparar</option>
                <option value="SIN_REPARACION">Sin reparación</option>
              </select>
            </Field>
          </div>
          <Field label="Destino *"><input required minLength={1} value={mvDest} onChange={(e) => setMvDest(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Transporte / Chofer"><input value={mvTrans} onChange={(e) => setMvTrans(e.target.value)} className={inputCls} /></Field>
            <Field label="Persona que recibe *"><input required minLength={1} value={mvRec} onChange={(e) => setMvRec(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Motivo *"><input required minLength={2} value={mvReason} onChange={(e) => setMvReason(e.target.value)} className={inputCls} /></Field>
          <Field label="Evidencia / Acta Firmada (Foto o PDF)">
            <div className="flex flex-wrap items-center gap-2">
              <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5 text-xs font-bold hover:border-kalpe-primary">
                <Camera className="h-3.5 w-3.5" /> {uploadingMedia ? 'Subiendo...' : 'Adjuntar Soporte'}
                <input
                  type="file"
                  accept="image/*,application/pdf"
                  disabled={uploadingMedia}
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && void handleUploadMachineryFile(e.target.files[0], 'movement')}
                />
              </label>
              {mvEvidenceUrl && (
                <div className="flex items-center gap-2 text-xs">
                  <a href={mvEvidenceUrl} target="_blank" rel="noreferrer" className="font-bold text-kalpe-primary hover:underline">Ver archivo</a>
                  <button type="button" onClick={() => setMvEvidenceUrl('')} className="font-bold text-kalpe-crimson hover:underline">Quitar</button>
                </div>
              )}
            </div>
          </Field>
          <Field label="Notas"><input value={mvNotes} onChange={(e) => setMvNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setMoveTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy || uploadingMedia} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar {mvType}</button>
          </div>
        </form>
      </ModalDialog>

      {/* Maintenance Task Modal */}
      <ModalDialog open={taskModal} title={editTask ? 'Editar Visita Mantenimiento' : 'Programar Mantenimiento'} size="md" onClose={() => setTaskModal(false)}>
        <form onSubmit={saveTask} className="space-y-3">
          <Field label="Equipo de Flota">
            <select
              value={tAssetId}
              onChange={(e) => {
                setTAssetId(e.target.value);
                const m = fleet.find((x) => x.id === e.target.value);
                if (m) {
                  setTAssetCode(m.code);
                  setTAssetDesc(m.description);
                  setTLoc(m.currentLocation);
                }
              }}
              className={inputCls}
            >
              <option value="">-- Seleccionar o escribir --</option>
              {fleet.map((m) => <option key={m.id} value={m.id}>{m.code} — {m.description}</option>)}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código equipo *"><input required value={tAssetCode} onChange={(e) => setTAssetCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Ubicación *"><input required minLength={1} value={tLoc} onChange={(e) => setTLoc(e.target.value)} className={inputCls} /></Field>
            <Field label="Técnico *">
              {technicians.length > 0 ? (
                <select required value={tTech} onChange={(e) => setTTech(e.target.value)} className={inputCls}>
                  <option value="">-- Elegir técnico --</option>
                  {technicians.map((tc) => <option key={tc.id} value={tc.fullName}>{tc.printSymbol} {tc.fullName}</option>)}
                </select>
              ) : (
                <input required minLength={2} value={tTech} onChange={(e) => setTTech(e.target.value)} className={inputCls} />
              )}
            </Field>
            <Field label="Fecha programada"><input type="date" value={tDate} onChange={(e) => setTDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Frecuencia">
              <select value={tFreq} onChange={(e) => setTFreq(e.target.value as MaintenanceTask['frequency'])} className={inputCls}>
                <option value="MENSUAL">Mensual</option>
                <option value="QUINCENAL">Quincenal</option>
                <option value="CORRECTIVO">Correctivo</option>
              </select>
            </Field>
            <Field label="Turno">
              <select value={tShift} onChange={(e) => setTShift(e.target.value as MaintenanceTask['shift'])} className={inputCls}>
                <option value="MAÑANA">Mañana</option>
                <option value="TARDE">Tarde</option>
              </select>
            </Field>
          </div>
          <Field label="Descripción equipo *"><input required minLength={2} value={tAssetDesc} onChange={(e) => setTAssetDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Estado">
            <select value={tStatus} onChange={(e) => setTStatus(e.target.value as MaintenanceTask['status'])} className={inputCls}>
              <option value="PENDIENTE">Pendiente</option>
              <option value="EJECUTADA">Ejecutada</option>
              <option value="REPROGRAMADA">Reprogramada</option>
              <option value="NO_EJECUTADA">No ejecutada</option>
            </select>
          </Field>
          <Field label="Notas"><input value={tNotes} onChange={(e) => setTNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setTaskModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Technician Modal */}
      <ModalDialog open={techModal} title={editTech ? 'Editar Técnico' : 'Nuevo Técnico de Mantenimiento'} size="sm" onClose={() => setTechModal(false)}>
        <form onSubmit={saveTech} className="space-y-3">
          <Field label="Nombre Completo *"><input required minLength={2} value={tcName} onChange={(e) => setTcName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Teléfono"><input value={tcPhone} onChange={(e) => setTcPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Símbolo Cronograma">
              <select value={tcSymbol} onChange={(e) => setTcSymbol(e.target.value)} className={inputCls}>
                {SYMBOLS.map((s) => <option key={s} value={s}>{s}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Especialidad"><input value={tcSpec} onChange={(e) => setTcSpec(e.target.value)} className={inputCls} /></Field>
          <Field label="Días hábiles del técnico">
            <div className="flex flex-wrap gap-1">
              {WEEKDAYS.map((d) => {
                const active = tcWeekdays.includes(d.id);
                return (
                  <button
                    key={d.id}
                    type="button"
                    onClick={() => setTcWeekdays((prev) => (prev.includes(d.id) ? prev.filter((x) => x !== d.id) : [...prev, d.id].sort()))}
                    className={`rounded-lg border px-2 py-1 text-[10px] font-bold ${active ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
                  >
                    {d.label}
                  </button>
                );
              })}
            </div>
          </Field>
          <div className="flex flex-wrap gap-3 text-xs">
            <label className="flex items-center gap-1.5"><input type="checkbox" checked={tcWeekends} onChange={(e) => setTcWeekends(e.target.checked)} /> Fines de semana</label>
            <label className="flex items-center gap-1.5"><input type="checkbox" checked={tcActive} onChange={(e) => setTcActive(e.target.checked)} /> Activo</label>
          </div>
          <Field label="Notas"><input value={tcNotes} onChange={(e) => setTcNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setTechModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <QrLabelModal
        open={Boolean(qrAsset)}
        code={qrAsset ? qrAsset.code : ''}
        qrPayload={qrAsset ? `KALPE:MAQ:${qrAsset.code}` : ''}
        title={qrAsset ? `${qrAsset.code} — ${qrAsset.description}` : ''}
        subtitle={qrAsset ? `${qrAsset.category} · Ubicación: ${qrAsset.currentLocation}` : ''}
        onClose={() => setQrAsset(null)}
      />

      <UniversalExportModal
        open={exportOpen}
        title="Exportación Integral de Maquinaria"
        subtitle={`Flota técnica, cronograma mensual, distribución por sede y notas TR/RT de ${company?.name || ''}`}
        company={company}
        fileBaseName={`maquinaria_${company?.shortName || 'kalpe'}`}
        datasets={[
          {
            id: 'flota',
            label: 'Flota Equipos',
            headers: ['Código', 'Cod. Ant.', 'Categoría', 'Descripción', 'Modelo', 'Cant.', 'Ubicación', 'Estado', 'Observaciones'],
            rows: filteredFleet.map((m) => [m.code, m.previousCode || '', m.category, m.description, m.model || '', m.quantity, m.currentLocation || '', m.status, m.observations || '']),
          },
          {
            id: 'mantenimiento',
            label: 'Mantenimiento',
            headers: ['Fecha', 'Código', 'Equipo', 'Sede', 'Técnico', 'Frecuencia', 'Turno', 'Estado', 'Notas'],
            rows: filteredTasks.map((t) => [t.scheduledDate, t.assetCode, t.assetDescription, t.location, t.technicianName, t.frequency, t.shift, t.status, t.notes || '']),
          },
          {
            id: 'sedes',
            label: 'Por Sede',
            headers: ['Sede / Ubicación', 'Total Equipos', 'Operativas', 'Por Reparar', 'Sin Reparación'],
            rows: locationGroups.map((l) => [l.location, l.total, l.ok, l.repair, l.down]),
          },
          {
            id: 'movimientos',
            label: 'Notas TR_RT',
            headers: ['Control', 'Tipo', 'Fecha', 'Código', 'Equipo', 'Origen', 'Destino', 'Estado Final', 'Transporte', 'Recibe', 'Motivo'],
            rows: filteredMoves.map((mv) => [mv.controlNumber, mv.movementType, formatTimestamp(mv.createdAt), mv.assetCode, mv.assetDescription, mv.originLocation, mv.destinationLocation, mv.resultingStatus, mv.transportName || '', mv.receiverName || '', mv.reason || '']),
          },
        ]}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />

      <ConfirmDialog
        open={clearMonthOpen}
        title={`Vaciar ${formatYearMonthLabel(monthFilter)}`}
        message={`¿Eliminar todas las tareas de mantenimiento programadas para ${formatYearMonthLabel(monthFilter)}?`}
        danger
        busy={busy}
        onCancel={() => setClearMonthOpen(false)}
        onConfirm={() => {
          setBusy(true);
          void clearMaintenanceTasksForMonth(db, wsId, tasks, cid, monthFilter)
            .then((n) => {
              onNotify(`Se vaciaron ${n} tareas de ${formatYearMonthLabel(monthFilter)}.`);
              setClearMonthOpen(false);
            })
            .finally(() => setBusy(false));
        }}
      />

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Eliminar registro"
        message={`¿Eliminar "${deleteTarget?.label || ''}"?`}
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id)
            .then(() => {
              onNotify('Eliminado.');
              setDeleteTarget(null);
            })
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
