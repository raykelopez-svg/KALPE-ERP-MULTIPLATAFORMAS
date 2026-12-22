import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  ArrowLeftRight,
  BarChart3,
  CalendarClock,
  CalendarDays,
  Camera,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Download,
  Edit3,
  ExternalLink,
  FileSpreadsheet,
  Layers,
  List,
  MapPin,
  Plus,
  Printer,
  QrCode,
  Settings2,
  Trash2,
  UserCheck,
  UserCog,
  Wand2,
  Wrench,
  X,
  XCircle,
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
  updateMaintenanceTaskOutcome,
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
  getRoleCapabilities,
  loadLocalMachineryServiceConfigs,
  saveLocalMachineryServiceConfig,
} from '../../lib/permissions';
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

const OUTCOME_OPTIONS: Record<'EJECUTADA' | 'NO_EJECUTADA' | 'REPROGRAMADA', string[]> = {
  EJECUTADA: [
    'EJECUTADO - EQUIPO OPERATIVO SIN NOVEDAD',
    'EJECUTADO - LIMPIEZA, LUBRICACIÓN Y AJUSTE GENERAL',
    'EJECUTADO - CON CAMBIO DE REPUESTOS / AJUSTES',
    'EJECUTADO - REQUIERE REPUESTO / RETIRO A TALLER',
    'EJECUTADO - REALIZADO EN OTRA FECHA',
  ],
  NO_EJECUTADA: [
    'NO EJECUTADO - CLIENTE NO AUTORIZÓ ACCESO',
    'NO EJECUTADO - EQUIPO EN USO OPERATIVO CONTINUO',
    'NO EJECUTADO - EQUIPO EN TALLER / FUERA DE SERVICIO',
    'NO EJECUTADO - FALTA DE REPUESTOS / INSUMOS',
    'NO EJECUTADO - SEDE CERRADA / SIN PERSONAL',
    'NO EJECUTADO - MOTIVO OPERATIVO / OTRO',
  ],
  REPROGRAMADA: [
    'REPROGRAMADO - A SOLICITUD DEL CLIENTE',
    'REPROGRAMADO - DISPONIBILIDAD DEL TÉCNICO',
    'REPROGRAMADO - SE REALIZARÁ EN OTRA FECHA',
    'REPROGRAMADO - PENDIENTE REPUESTO',
  ],
};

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

function isoWeekday(isoDate: string): number | null {
  const parts = isoDate.split('-').map(Number);
  if (parts.length !== 3 || parts.some((n) => !Number.isFinite(n))) return null;
  const dt = new Date(parts[0], parts[1] - 1, parts[2]);
  const jsDow = dt.getDay(); // 0=Sun..6=Sat
  return jsDow === 0 ? 7 : jsDow; // 1=Mon..7=Sun
}

function formatTechWeekdays(tech?: MachineryTechnician | null): string {
  if (!tech) return '';
  const days = (tech.availableWeekdays?.length ? tech.availableWeekdays : [1, 2, 3, 4, 5])
    .filter((d) => tech.allowWeekends || (d !== 6 && d !== 7))
    .map((d) => WEEKDAYS.find((w) => w.id === d)?.label || '')
    .filter(Boolean);
  return days.length ? days.join(', ') : 'Sin días habilitados';
}

function isDateAllowedForTech(isoDate: string, tech?: MachineryTechnician | null): boolean {
  if (!tech || !isoDate) return true;
  const dow = isoWeekday(isoDate);
  if (!dow) return true;
  if ((dow === 6 || dow === 7) && !tech.allowWeekends) return false;
  const allowed = tech.availableWeekdays?.length ? tech.availableWeekdays : [1, 2, 3, 4, 5];
  return allowed.includes(dow);
}

function taskStatusTone(status: MaintenanceTask['status']): 'emerald' | 'amber' | 'primary' | 'crimson' {
  if (status === 'EJECUTADA') return 'emerald';
  if (status === 'PENDIENTE') return 'amber';
  if (status === 'REPROGRAMADA') return 'primary';
  return 'crimson';
}

function taskStatusLabel(status: MaintenanceTask['status']): string {
  if (status === 'EJECUTADA') return 'Ejecutada';
  if (status === 'PENDIENTE') return 'Pendiente';
  if (status === 'REPROGRAMADA') return 'Reprogramada';
  return 'No ejecutada';
}

export const MachineryModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'fleet' | 'schedule' | 'locations' | 'movements'>('fleet');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [shiftFilter, setShiftFilter] = useState<'TODOS' | 'MAÑANA' | 'TARDE'>('TODOS');
  const [techFilter, setTechFilter] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [monthFilter, setMonthFilter] = useState(todayIso().slice(0, 7));
  const [selectedCalDay, setSelectedCalDay] = useState<string>('');
  const [scheduleView, setScheduleView] = useState<'calendar' | 'list'>('calendar');
  const [groupByCategory, setGroupByCategory] = useState(false);
  const [showControlBoard, setShowControlBoard] = useState(true);
  const [newCategoryName, setNewCategoryName] = useState('');
  const [showCatManager, setShowCatManager] = useState(false);
  const [busy, setBusy] = useState(false);

  const [assetModal, setAssetModal] = useState(false);
  const [editAsset, setEditAsset] = useState<MachineryAsset | null>(null);
  const [moveTarget, setMoveTarget] = useState<MachineryAsset | null>(null);
  const [taskModal, setTaskModal] = useState(false);
  const [editTask, setEditTask] = useState<MaintenanceTask | null>(null);
  const [outcomeTask, setOutcomeTask] = useState<MaintenanceTask | null>(null);
  const [outcomeStatus, setOutcomeStatus] = useState<'EJECUTADA' | 'NO_EJECUTADA' | 'REPROGRAMADA'>('EJECUTADA');
  const [outcomeOption, setOutcomeOption] = useState(OUTCOME_OPTIONS.EJECUTADA[0]);
  const [outcomeDate, setOutcomeDate] = useState(todayIso());
  const [outcomeExtra, setOutcomeExtra] = useState('');

  const [techModal, setTechModal] = useState(false);
  const [editTech, setEditTech] = useState<MachineryTechnician | null>(null);
  const [techSourceMode, setTechSourceMode] = useState<'worker' | 'manual'>('manual');
  const [workerSearch, setWorkerSearch] = useState('');
  const [selectedWorkerId, setSelectedWorkerId] = useState('');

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

  const roleCaps = useMemo(
    () => getRoleCapabilities(snapshot.workspace, user.uid, role),
    [snapshot.workspace, user.uid, role]
  );
  const customCats = snapshot.settings?.customMachineryCategories || [];
  const allCategories = useMemo(
    () => Array.from(new Set([...BASE_MACHINERY_CATEGORIES, ...customCats])),
    [customCats]
  );
  const [localServiceConfigMap, setLocalServiceConfigMap] = useState<Record<string, MachineryServiceConfig>>(() => {
    const legacy: Record<string, MachineryServiceConfig> = {};
    for (const cfg of snapshot.settings?.machineryServiceConfigs || []) {
      if (cfg?.location) legacy[cfg.location.toUpperCase()] = cfg;
    }
    return loadLocalMachineryServiceConfigs(wsId, cid, legacy);
  });

  useEffect(() => {
    const legacy: Record<string, MachineryServiceConfig> = {};
    for (const cfg of snapshot.settings?.machineryServiceConfigs || []) {
      if (cfg?.location) legacy[cfg.location.toUpperCase()] = cfg;
    }
    setLocalServiceConfigMap(loadLocalMachineryServiceConfigs(wsId, cid, legacy));
  }, [wsId, cid, snapshot.settings?.machineryServiceConfigs]);

  const savedConfigs = useMemo(() => Object.values(localServiceConfigMap), [localServiceConfigMap]);

  const fleet = useMemo(() => snapshot.machineryAssets.filter((m) => m.companyId === cid), [snapshot.machineryAssets, cid]);
  const movements = useMemo(() => snapshot.machineryMovements.filter((m) => m.companyId === cid), [snapshot.machineryMovements, cid]);
  const tasks = useMemo(() => snapshot.maintenanceTasks.filter((t) => t.companyId === cid), [snapshot.maintenanceTasks, cid]);
  const technicians = useMemo(() => snapshot.machineryTechnicians.filter((t) => t.companyId === cid), [snapshot.machineryTechnicians, cid]);
  const activeWorkers = useMemo(
    () => snapshot.workers.filter((w) => w.companyId === cid && w.status === 'ACTIVO'),
    [snapshot.workers, cid]
  );

  const filteredWorkers = useMemo(() => {
    const q = normalizeSearch(workerSearch);
    if (!q) return activeWorkers;
    return activeWorkers.filter((w) => normalizeSearch(`${w.fullName} ${w.cedula} ${w.role} ${w.workCenter}`).includes(q));
  }, [activeWorkers, workerSearch]);

  const categoryBoard = useMemo(() => {
    const map = new Map<string, { category: string; ok: number; repair: number; down: number; total: number }>();
    for (const m of fleet) {
      const cat = (m.category || 'GENERAL').toUpperCase();
      const qty = Math.max(1, Number(m.quantity) || 1);
      const prev = map.get(cat) || { category: cat, ok: 0, repair: 0, down: 0, total: 0 };
      prev.total += qty;
      if (m.status === 'OPERATIVA') prev.ok += qty;
      else if (m.status === 'POR_REPARAR') prev.repair += qty;
      else prev.down += qty;
      map.set(cat, prev);
    }
    return Array.from(map.values()).sort((a, b) => b.total - a.total || a.category.localeCompare(b.category, 'es', { numeric: true }));
  }, [fleet]);

  const filteredFleet = useMemo(() => {
    const q = normalizeSearch(search);
    return fleet.filter(
      (m) =>
        (statusFilter === 'TODOS' || m.status === statusFilter) &&
        (!categoryFilter || (m.category || 'GENERAL').toUpperCase() === categoryFilter) &&
        (!q || normalizeSearch(`${m.code} ${m.previousCode} ${m.category} ${m.description} ${m.model} ${m.currentLocation}`).includes(q))
    );
  }, [fleet, search, statusFilter, categoryFilter]);

  const fleetGroupedByCategory = useMemo(() => {
    const map = new Map<string, MachineryAsset[]>();
    for (const m of filteredFleet) {
      const cat = (m.category || 'GENERAL').toUpperCase();
      const arr = map.get(cat) || [];
      arr.push(m);
      map.set(cat, arr);
    }
    return Array.from(map.entries()).sort((a, b) => a[0].localeCompare(b[0], 'es', { numeric: true }));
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
        (shiftFilter === 'TODOS' || t.shift === shiftFilter) &&
        (!techFilter || (t.technicianName || '').toUpperCase() === techFilter.toUpperCase()) &&
        (!selectedCalDay || scheduleView !== 'calendar' || t.scheduledDate === selectedCalDay) &&
        (!q || normalizeSearch(`${t.assetCode} ${t.assetDescription} ${t.location} ${t.technicianName} ${t.notes}`).includes(q))
    );
  }, [monthTasks, search, statusFilter, shiftFilter, techFilter, selectedCalDay, scheduleView]);

  const filteredMoves = useMemo(() => {
    const q = normalizeSearch(search);
    return movements.filter(
      (m) =>
        (statusFilter === 'TODOS' || m.movementType === statusFilter) &&
        (!q || normalizeSearch(`${m.controlNumber} ${m.assetCode} ${m.assetDescription} ${m.originLocation} ${m.destinationLocation} ${m.receiverName}`).includes(q))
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
    const list = Array.from(map.values());
    const cfgMap = new Map(savedConfigs.map((c) => [c.location.toUpperCase(), c]));
    return list.sort((a, b) => {
      const incA = cfgMap.get(a.location.toUpperCase())?.included ?? true;
      const incB = cfgMap.get(b.location.toUpperCase())?.included ?? true;
      if (incA !== incB) return incA ? -1 : 1;
      if (b.total !== a.total) return b.total - a.total;
      return a.location.localeCompare(b.location, 'es', { numeric: true });
    });
  }, [fleet, savedConfigs]);

  const stats = useMemo(
    () => ({
      ok: fleet.filter((m) => m.status === 'OPERATIVA').length,
      repair: fleet.filter((m) => m.status === 'POR_REPARAR').length,
      down: fleet.filter((m) => m.status === 'SIN_REPARACION').length,
      pendingTasks: monthTasks.filter((t) => t.status === 'PENDIENTE' || t.status === 'REPROGRAMADA').length,
    }),
    [fleet, monthTasks]
  );

  const techByNameMap = useMemo(
    () => new Map(technicians.map((t) => [t.fullName.toUpperCase(), t])),
    [technicians]
  );

  const techSymbolMap = useMemo(
    () => new Map(technicians.map((t) => [t.fullName.toUpperCase(), t.printSymbol || '●'])),
    [technicians]
  );

  const scheduleMetrics = useMemo(() => {
    const total = monthTasks.length;
    const executed = monthTasks.filter((t) => t.status === 'EJECUTADA').length;
    const pending = monthTasks.filter((t) => t.status === 'PENDIENTE').length;
    const rescheduled = monthTasks.filter((t) => t.status === 'REPROGRAMADA').length;
    const notExecuted = monthTasks.filter((t) => t.status === 'NO_EJECUTADA').length;
    const compliancePct = total > 0 ? Math.round((executed / total) * 100) : 0;
    const workloadMap = new Map<string, { name: string; symbol: string; total: number; done: number; weekdays: string }>();
    for (const t of monthTasks) {
      const key = (t.technicianName || 'Sin asignar').toUpperCase();
      const techRec = techByNameMap.get(key);
      const prev = workloadMap.get(key) || {
        name: t.technicianName || 'Sin asignar',
        symbol: techRec?.printSymbol || '●',
        total: 0,
        done: 0,
        weekdays: formatTechWeekdays(techRec),
      };
      prev.total += 1;
      if (t.status === 'EJECUTADA') prev.done += 1;
      workloadMap.set(key, prev);
    }
    return {
      total,
      executed,
      pending,
      rescheduled,
      notExecuted,
      compliancePct,
      workload: Array.from(workloadMap.values()).sort((a, b) => b.total - a.total || a.name.localeCompare(b.name, 'es')),
    };
  }, [monthTasks, techByNameMap]);

  const calendarCells = useMemo(() => {
    const [yStr, mStr] = monthFilter.split('-');
    const year = Number(yStr) || new Date().getFullYear();
    const monthIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
    const daysInMonth = new Date(year, monthIdx + 1, 0).getDate();
    const firstJsDow = new Date(year, monthIdx, 1).getDay();
    const leadingBlanks = (firstJsDow + 6) % 7;
    const byDay = new Map<string, MaintenanceTask[]>();
    for (const t of monthTasks) {
      if (techFilter && (t.technicianName || '').toUpperCase() !== techFilter.toUpperCase()) continue;
      if (shiftFilter !== 'TODOS' && t.shift !== shiftFilter) continue;
      if (statusFilter !== 'TODOS' && t.status !== statusFilter) continue;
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
  }, [monthFilter, monthTasks, techFilter, shiftFilter, statusFilter]);

  const selectedDayTasks = useMemo(
    () =>
      selectedCalDay
        ? monthTasks.filter(
            (t) =>
              t.scheduledDate === selectedCalDay &&
              (!techFilter || (t.technicianName || '').toUpperCase() === techFilter.toUpperCase()) &&
              (shiftFilter === 'TODOS' || t.shift === shiftFilter)
          )
        : [],
    [monthTasks, selectedCalDay, techFilter, shiftFilter]
  );

  const selectedTaskTech = useMemo(
    () => techByNameMap.get(tTech.trim().toUpperCase()) || null,
    [techByNameMap, tTech]
  );
  const taskDateWarning = useMemo(() => {
    if (!selectedTaskTech || !tDate) return '';
    if (isDateAllowedForTech(tDate, selectedTaskTech)) return '';
    return `Atención: ${selectedTaskTech.fullName} trabaja solo (${formatTechWeekdays(selectedTaskTech)}). La fecha ${tDate} cae fuera de sus días hábiles.`;
  }, [selectedTaskTech, tDate]);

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

  const openMoveModal = (m: MachineryAsset, presetType: 'TRASLADO' | 'RETIRO' = 'TRASLADO') => {
    setMoveTarget(m);
    setMvType(presetType);
    setMvDest(presetType === 'RETIRO' ? (company?.warehouseName || 'TALLER / ALMACÉN CENTRAL') : '');
    setMvStatus(presetType === 'RETIRO' ? 'POR_REPARAR' : m.status);
    setMvTrans('');
    setMvRec('');
    setMvReason(presetType === 'RETIRO' ? 'Retiro a taller para revisión / mantenimiento' : 'Traslado operativo a sede');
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

  const openOutcomeModal = (t: MaintenanceTask, target: 'EJECUTADA' | 'NO_EJECUTADA' | 'REPROGRAMADA') => {
    setOutcomeTask(t);
    setOutcomeStatus(target);
    setOutcomeOption(OUTCOME_OPTIONS[target][0]);
    setOutcomeDate(target === 'REPROGRAMADA' ? todayIso() : (t.scheduledDate || todayIso()));
    setOutcomeExtra('');
  };

  const submitOutcome = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !outcomeTask) return;
    if (outcomeStatus === 'REPROGRAMADA' && !outcomeDate.trim()) {
      onNotify('Indica la nueva fecha programada.', 'error');
      return;
    }
    setBusy(true);
    try {
      const extraClean = outcomeExtra.trim();
      const dateChangedOnExecute =
        outcomeStatus === 'EJECUTADA' &&
        Boolean(outcomeDate) &&
        outcomeDate !== outcomeTask.scheduledDate;

      let chosenOption = outcomeOption;
      if (dateChangedOnExecute && chosenOption === OUTCOME_OPTIONS.EJECUTADA[0]) {
        chosenOption = 'EJECUTADO - REALIZADO EN OTRA FECHA';
      }

      const parts = [chosenOption];
      if (dateChangedOnExecute) {
        parts.push(`Fecha real: ${outcomeDate} (Prog.: ${outcomeTask.scheduledDate})`);
      } else if (outcomeStatus === 'REPROGRAMADA' && outcomeDate !== outcomeTask.scheduledDate) {
        parts.push(`Nueva fecha: ${outcomeDate}`);
      }
      if (extraClean) parts.push(extraClean);
      const finalNotes = parts.join(' • ').slice(0, 300);

      const finalScheduledDate =
        outcomeStatus === 'REPROGRAMADA' || dateChangedOnExecute
          ? outcomeDate
          : null;

      await updateMaintenanceTaskOutcome(
        db,
        wsId,
        user,
        role,
        outcomeTask,
        outcomeStatus,
        finalNotes,
        finalScheduledDate
      );
      onNotify(
        outcomeStatus === 'EJECUTADA'
          ? `Mantenimiento ${outcomeTask.assetCode} registrado como EJECUTADO.`
          : outcomeStatus === 'REPROGRAMADA'
            ? `Mantenimiento ${outcomeTask.assetCode} reprogramado para ${outcomeDate}.`
            : `Mantenimiento ${outcomeTask.assetCode} marcado como NO EJECUTADO.`
      );
      setOutcomeTask(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error actualizando estado de mantenimiento', 'error');
    } finally {
      setBusy(false);
    }
  };

  const quickReassignTechnician = async (task: MaintenanceTask, newTechName: string) => {
    const clean = newTechName.trim();
    if (!wsId || clean.length < 2 || clean === task.technicianName) return;
    setBusy(true);
    try {
      await updateGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', task.id, {
        technicianName: clean.slice(0, 120),
      });
      onNotify(`Técnico de ${task.assetCode} cambiado a ${clean}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error reasignando técnico', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openTechForm = (tc?: MachineryTechnician) => {
    setEditTech(tc || null);
    setTechSourceMode(!tc && activeWorkers.length > 0 ? 'worker' : 'manual');
    setWorkerSearch('');
    setSelectedWorkerId('');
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
    setRuleDay1(String(existing?.dayV1 || 10));
    setRuleShift1((existing?.shiftV1 as typeof ruleShift1) || 'MAÑANA');
    setRuleTech1(existing?.techV1 || fallbackTech);
    setRuleDay2(String(existing?.dayV2 && existing.dayV2 > 0 ? existing.dayV2 : 24));
    setRuleShift2(((existing?.shiftV2 === 'MAÑANA' || existing?.shiftV2 === 'TARDE') ? existing.shiftV2 : 'TARDE'));
    setRuleTech2(existing?.techV2 || fallbackTech);
  };

  const toggleSiteIncluded = async (location: string, nextIncluded: boolean) => {
    if (!wsId) return;
    const key = location.trim().toUpperCase();
    const existing = savedConfigs.find((c) => c.location.toUpperCase() === key);
    const fallbackTech = technicians.find((t) => t.active)?.fullName || '';
    const nextCfg: MachineryServiceConfig = {
      location,
      included: nextIncluded,
      frequency: existing?.frequency || 'MENSUAL',
      dayV1: existing?.dayV1 || 10,
      shiftV1: existing?.shiftV1 || 'MAÑANA',
      techV1: existing?.techV1 ?? fallbackTech,
      dayV2: existing?.frequency === 'QUINCENAL' ? (existing?.dayV2 || 24) : 0,
      shiftV2: existing?.frequency === 'QUINCENAL' ? (existing?.shiftV2 || 'TARDE') : '',
      techV2: existing?.frequency === 'QUINCENAL' ? (existing?.techV2 || fallbackTech) : '',
    };
    const nextMap = saveLocalMachineryServiceConfig(wsId, cid, key, nextCfg);
    setLocalServiceConfigMap(nextMap);
    onNotify(`${location} ${nextIncluded ? 'incluida en' : 'excluida de'} la generación mensual.`);
  };

  const saveSiteRule = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !ruleModalLoc) return;
    const key = ruleModalLoc.trim().toUpperCase();
    const isBiweekly = ruleFreq === 'QUINCENAL';
    const nextCfg: MachineryServiceConfig = {
      location: ruleModalLoc,
      included: ruleIncluded,
      frequency: ruleFreq,
      dayV1: Math.max(1, Math.min(31, parseInt(ruleDay1, 10) || 10)),
      shiftV1: ruleShift1,
      techV1: ruleTech1.trim(),
      dayV2: isBiweekly ? Math.max(1, Math.min(31, parseInt(ruleDay2, 10) || 24)) : 0,
      shiftV2: isBiweekly ? ruleShift2 : '',
      techV2: isBiweekly ? ruleTech2.trim() : '',
    };
    const nextMap = saveLocalMachineryServiceConfig(wsId, cid, key, nextCfg);
    setLocalServiceConfigMap(nextMap);
    onNotify(`Regla de mantenimiento guardada para ${ruleModalLoc}.`);
    setRuleModalLoc(null);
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
        settingsDocId: snapshot.settings?.id,
      });
      setNewCategoryName('');
      onNotify(`Categoría ${clean} agregada.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error agregando categoría', 'error');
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
        settingsDocId: snapshot.settings?.id,
      });
      onNotify(`Categoría ${cat} eliminada.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error eliminando categoría', 'error');
    } finally {
      setBusy(false);
    }
  };

  const runBatchMachinery = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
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
            dayV2: 0,
            shiftV2: '',
            techV2: '',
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
      setSelectedCalDay('');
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
      code: mCode.trim().toUpperCase().slice(0, 60),
      previousCode: mPrev.trim().toUpperCase().slice(0, 60),
      category: (mCat.trim().toUpperCase() || 'MAQUINARIA').slice(0, 80),
      description: mDesc.trim().slice(0, 200),
      model: mModel.trim().slice(0, 120),
      quantity: Math.max(1, parseInt(mQty, 10) || 1),
      currentLocation: (mLoc.trim() || company?.warehouseName || 'ALMACEN').slice(0, 150),
      status: mStatus,
      photoUrl: mPhotoUrl.trim(),
      observations: mObs.trim().slice(0, 300),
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
    const cleanTech = tTech.trim();
    if (cleanTech.length < 2) {
      onNotify('Selecciona o escribe un técnico válido (mínimo 2 caracteres).', 'error');
      return;
    }
    setBusy(true);
    const payload = {
      companyId: cid,
      assetId: tAssetId,
      assetCode: tAssetCode.trim().toUpperCase().slice(0, 60),
      assetDescription: tAssetDesc.trim().slice(0, 200),
      location: (tLoc.trim() || company?.warehouseName || 'ALMACEN').slice(0, 150),
      technicianName: cleanTech.slice(0, 120),
      frequency: tFreq,
      shift: tShift,
      scheduledDate: (tDate || todayIso()).slice(0, 30),
      status: tStatus,
      notes: tNotes.trim().slice(0, 300),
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
    if (tcName.trim().length < 2) {
      onNotify('Ingresa el nombre completo del técnico.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveMachineryTechnician(db, wsId, user, {
        id: editTech?.id,
        companyId: cid,
        fullName: tcName.trim(),
        phone: tcPhone.trim(),
        specialty: tcSpec.trim() || 'Mantenimiento Preventivo',
        printSymbol: tcSymbol,
        availableWeekdays: tcWeekdays.length > 0 ? tcWeekdays : [1, 2, 3, 4, 5],
        allowWeekends: tcWeekends,
        active: tcActive,
        notes: tcNotes.trim(),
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
                    <div className="text-[10px] text-kalpe-inkMuted">
                      {m.category} {m.model ? `· ${m.model}` : ''}{m.quantity > 1 ? ` · Cant: ${m.quantity}` : ''}
                    </div>
                  </div>
                </div>
              </td>
              <td className="px-4 py-3">{m.currentLocation || '—'}</td>
              <td className="px-4 py-3">
                <StatusBadge
                  label={m.status === 'OPERATIVA' ? 'Operativa' : m.status === 'POR_REPARAR' ? 'Por reparar' : 'Sin reparación'}
                  tone={m.status === 'OPERATIVA' ? 'emerald' : m.status === 'POR_REPARAR' ? 'amber' : 'crimson'}
                />
              </td>
              <td className="px-4 py-3 text-right">
                <div className="flex justify-end gap-1">
                  <button type="button" onClick={() => setQrAsset(m)} className="rounded-lg border border-kalpe-border p-1.5" title="Etiqueta QR">
                    <QrCode className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => openMoveModal(m, 'TRASLADO')}
                    className="rounded-lg border border-kalpe-primary/50 px-2 py-1 text-[10px] font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                    title="Nota de Traslado (TR)"
                  >
                    TR
                  </button>
                  <button
                    type="button"
                    onClick={() => openMoveModal(m, 'RETIRO')}
                    className="rounded-lg border border-kalpe-amber/60 px-2 py-1 text-[10px] font-bold text-kalpe-amber hover:bg-kalpe-amber/10"
                    title="Nota de Retiro a Taller/Almacén (RT)"
                  >
                    RT
                  </button>
                  <button type="button" onClick={() => openAssetForm(m)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar equipo">
                    <Edit3 className="h-3.5 w-3.5" />
                  </button>
                  {roleCaps.canDeleteMachinery && (
                    <button
                      type="button"
                      onClick={() => setDeleteTarget({ col: 'machinery_assets', id: m.id, label: m.code })}
                      className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                      title="Eliminar equipo"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  )}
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
        subtitle={`Flota técnica, calendario mensual con símbolos de técnicos, control de ejecución/novedades, reglas por sede y notas TR/RT de ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button type="button" onClick={() => onOpenImport('MACHINERY')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Excel
              </button>
            )}
            {tab === 'fleet' && (
              <>
                <button type="button" onClick={() => setShowControlBoard((v) => !v)} className={`flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-bold ${showControlBoard ? 'border-kalpe-primary/60 bg-kalpe-primary/10 text-kalpe-primary' : 'border-kalpe-border bg-kalpe-surface'}`}>
                  <BarChart3 className="h-3.5 w-3.5" /> Tablero Flota
                </button>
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
                {roleCaps.canManageTechnicians && (
                  <button type="button" onClick={() => openTechForm()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                    <UserCog className="h-3.5 w-3.5" /> + Técnico
                  </button>
                )}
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
        <StatTile label="Mant. Pendientes (Mes)" value={String(stats.pendingTasks)} tone="primary" />
      </div>

      <div data-tour-id="machinery_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
            setStatusFilter('TODOS');
            setShiftFilter('TODOS');
            setTechFilter('');
            setCategoryFilter('');
          }}
          tabs={[
            { id: 'fleet', label: 'Flota Equipos', count: fleet.length, icon: <Wrench className="h-3.5 w-3.5" /> },
            { id: 'schedule', label: 'Calendario Mantenimiento', count: monthTasks.length, icon: <CalendarDays className="h-3.5 w-3.5" /> },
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

      {tab === 'fleet' && showControlBoard && categoryBoard.length > 0 && (
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
          <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
            <div>
              <div className="font-extrabold">Tablero de Control por Categoría (Flota Consolidada)</div>
              <div className="text-[11px] text-kalpe-inkMuted">Haz clic en cualquier categoría para filtrar los equipos abajo.</div>
            </div>
            {categoryFilter && (
              <button
                type="button"
                onClick={() => setCategoryFilter('')}
                className="inline-flex items-center gap-1 rounded-lg bg-kalpe-primary/15 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary"
              >
                Categoría: {categoryFilter} <X className="h-3 w-3" />
              </button>
            )}
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-[11px]">
              <thead className="border-b border-kalpe-border text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="py-1.5 pr-3">Categoría</th>
                  <th className="px-2 py-1.5 text-right text-kalpe-emerald">Op.</th>
                  <th className="px-2 py-1.5 text-right text-kalpe-amber">Rep.</th>
                  <th className="px-2 py-1.5 text-right text-kalpe-crimson">Baja</th>
                  <th className="pl-2 py-1.5 text-right">Tot.</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border/60">
                {categoryBoard.map((row) => {
                  const active = categoryFilter === row.category;
                  return (
                    <tr
                      key={row.category}
                      onClick={() => setCategoryFilter(active ? '' : row.category)}
                      className={`cursor-pointer transition ${active ? 'bg-kalpe-primary/10 font-bold' : 'hover:bg-kalpe-surfaceAlt/50'}`}
                    >
                      <td className="py-1.5 pr-3 font-semibold">{row.category}</td>
                      <td className="px-2 py-1.5 text-right font-mono font-bold text-kalpe-emerald">{row.ok}</td>
                      <td className="px-2 py-1.5 text-right font-mono font-bold text-kalpe-amber">{row.repair}</td>
                      <td className="px-2 py-1.5 text-right font-mono font-bold text-kalpe-crimson">{row.down}</td>
                      <td className="pl-2 py-1.5 text-right font-mono font-extrabold text-kalpe-primary">{row.total}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab !== 'locations' && (
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder="Buscar código, equipo, sede, técnico o novedad..."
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
            <>
              <div className="inline-flex rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt p-0.5 text-[11px] font-bold">
                <button
                  type="button"
                  onClick={() => setScheduleView('calendar')}
                  className={`flex items-center gap-1 rounded-lg px-2.5 py-1.5 ${scheduleView === 'calendar' ? 'bg-kalpe-primary text-kalpe-primaryInk' : ''}`}
                >
                  <CalendarDays className="h-3.5 w-3.5" /> Calendario
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setScheduleView('list');
                    setSelectedCalDay('');
                  }}
                  className={`flex items-center gap-1 rounded-lg px-2.5 py-1.5 ${scheduleView === 'list' ? 'bg-kalpe-primary text-kalpe-primaryInk' : ''}`}
                >
                  <List className="h-3.5 w-3.5" /> Lista
                </button>
              </div>
              <input
                type="month"
                value={monthFilter}
                onChange={(e) => {
                  setMonthFilter(e.target.value);
                  setSelectedCalDay('');
                }}
                className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
              />
              <select
                value={shiftFilter}
                onChange={(e) => setShiftFilter(e.target.value as typeof shiftFilter)}
                className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
              >
                <option value="TODOS">Todos los turnos</option>
                <option value="MAÑANA">Turno Mañana</option>
                <option value="TARDE">Turno Tarde</option>
              </select>
            </>
          )}
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todos los estados</option>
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
          {/* Compliance Header + Clickable Technician Workload Cards */}
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="flex items-center justify-between">
                <span className="font-bold text-kalpe-inkMuted">Cumplimiento del Mes</span>
                <span className={`font-mono text-lg font-extrabold ${scheduleMetrics.compliancePct >= 80 ? 'text-kalpe-emerald' : 'text-kalpe-amber'}`}>
                  {scheduleMetrics.compliancePct}%
                </span>
              </div>
              <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-kalpe-surfaceAlt">
                <div
                  className={`h-full rounded-full ${scheduleMetrics.compliancePct >= 80 ? 'bg-kalpe-emerald' : 'bg-kalpe-amber'}`}
                  style={{ width: `${scheduleMetrics.compliancePct}%` }}
                />
              </div>
              <div className="mt-2 flex flex-wrap gap-x-2.5 gap-y-1 text-[10px] font-semibold">
                <span className="text-kalpe-emerald">● {scheduleMetrics.executed} Ejec.</span>
                <span className="text-kalpe-amber">● {scheduleMetrics.pending} Pend.</span>
                <span className="text-kalpe-primary">● {scheduleMetrics.rescheduled} Reprog.</span>
                <span className="text-kalpe-crimson">● {scheduleMetrics.notExecuted} No Ejec.</span>
              </div>
            </div>
            {scheduleMetrics.workload.slice(0, 3).map((w) => {
              const active = techFilter.toUpperCase() === w.name.toUpperCase();
              const pct = w.total > 0 ? Math.round((w.done / w.total) * 100) : 0;
              return (
                <button
                  key={w.name}
                  type="button"
                  onClick={() => setTechFilter(active ? '' : w.name)}
                  className={`rounded-2xl border p-4 text-left text-xs transition ${
                    active ? 'border-kalpe-primary bg-kalpe-primary/10 ring-1 ring-kalpe-primary' : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary/50'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate font-bold">
                      <span className="text-kalpe-primary">{w.symbol}</span> {w.name}
                    </span>
                    <span className="font-mono text-sm font-extrabold text-kalpe-primary">{w.done}/{w.total}</span>
                  </div>
                  <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-kalpe-surfaceAlt">
                    <div className="h-full rounded-full bg-kalpe-primary" style={{ width: `${pct}%` }} />
                  </div>
                  <div className="mt-1.5 truncate text-[10px] text-kalpe-inkMuted">
                    {w.weekdays ? `Días: ${w.weekdays}` : 'Clic para filtrar sus visitas'}
                  </div>
                </button>
              );
            })}
          </div>

          {(techFilter || selectedCalDay) && (
            <div className="flex flex-wrap items-center gap-2 text-xs">
              {techFilter && (
                <button
                  type="button"
                  onClick={() => setTechFilter('')}
                  className="inline-flex items-center gap-1 rounded-full bg-kalpe-primary/15 px-3 py-1 font-bold text-kalpe-primary"
                >
                  Técnico: {techFilter} <X className="h-3 w-3" />
                </button>
              )}
              {selectedCalDay && (
                <button
                  type="button"
                  onClick={() => setSelectedCalDay('')}
                  className="inline-flex items-center gap-1 rounded-full bg-kalpe-primary/15 px-3 py-1 font-bold text-kalpe-primary"
                >
                  Día: {selectedCalDay} — Ver todo el mes <X className="h-3 w-3" />
                </button>
              )}
            </div>
          )}

          {/* 7-column Visual Monthly Calendar Grid */}
          {scheduleView === 'calendar' && (
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="text-sm font-extrabold">Calendario Mensual de Mantenimiento</span>
                  <div className="mt-0.5 flex flex-wrap items-center gap-3 text-[10px] text-kalpe-inkMuted">
                    <span className="inline-flex items-center gap-1"><span className="h-2 w-2 rounded-full bg-kalpe-emerald" /> Ejecutada</span>
                    <span className="inline-flex items-center gap-1"><span className="h-2 w-2 rounded-full bg-kalpe-amber" /> Pendiente</span>
                    <span className="inline-flex items-center gap-1"><span className="h-2 w-2 rounded-full bg-kalpe-primary" /> Reprogramada</span>
                    <span className="inline-flex items-center gap-1"><span className="h-2 w-2 rounded-full bg-kalpe-crimson" /> No ejecutada</span>
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      setMonthFilter(shiftYearMonth(monthFilter, -1));
                      setSelectedCalDay('');
                    }}
                    className="rounded-lg border border-kalpe-border p-1.5"
                    title="Mes anterior"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" />
                  </button>
                  <span className="min-w-[130px] text-center font-bold">{formatYearMonthLabel(monthFilter)}</span>
                  <button
                    type="button"
                    onClick={() => {
                      setMonthFilter(shiftYearMonth(monthFilter, 1));
                      setSelectedCalDay('');
                    }}
                    className="rounded-lg border border-kalpe-border p-1.5"
                    title="Mes siguiente"
                  >
                    <ChevronRight className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setClearMonthOpen(true)}
                    className="rounded-lg border border-kalpe-crimson/40 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-crimson hover:bg-kalpe-crimson/10"
                  >
                    Vaciar Mes
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-7 gap-1 text-center text-[10px] font-bold uppercase text-kalpe-inkMuted">
                {WEEKDAYS.map((d) => <div key={d.id} className="py-1">{d.label}</div>)}
              </div>
              <div className="mt-1 grid grid-cols-7 gap-1">
                {calendarCells.map((cell) => {
                  if (cell.dayNum === null) return <div key={cell.iso} className="h-16 rounded-xl bg-kalpe-surfaceAlt/20" />;
                  const isSelected = cell.iso === selectedCalDay;
                  const isToday = cell.iso === todayIso();
                  const symbols = Array.from(
                    new Set(cell.items.map((it) => techSymbolMap.get((it.technicianName || '').toUpperCase()) || '●'))
                  );
                  const hasExec = cell.items.some((i) => i.status === 'EJECUTADA');
                  const hasPend = cell.items.some((i) => i.status === 'PENDIENTE');
                  const hasReprog = cell.items.some((i) => i.status === 'REPROGRAMADA');
                  const hasNotExec = cell.items.some((i) => i.status === 'NO_EJECUTADA');
                  return (
                    <button
                      key={cell.iso}
                      type="button"
                      onClick={() => setSelectedCalDay(isSelected ? '' : cell.iso)}
                      className={`flex h-16 flex-col justify-between rounded-xl border p-1.5 text-left transition ${
                        isSelected
                          ? 'border-kalpe-primary bg-kalpe-primary/10 ring-1 ring-kalpe-primary'
                          : isToday
                            ? 'border-kalpe-primary/50 bg-kalpe-surfaceAlt/50'
                            : 'border-kalpe-border bg-kalpe-surfaceAlt/30 hover:border-kalpe-primary/50'
                      }`}
                    >
                      <div className="flex items-center justify-between">
                        <span className={`font-mono text-[11px] font-bold ${isSelected || isToday ? 'text-kalpe-primary' : ''}`}>
                          {cell.dayNum}
                        </span>
                        {cell.items.length > 0 && (
                          <div className="flex items-center gap-0.5">
                            {hasExec && <span className="h-1.5 w-1.5 rounded-full bg-kalpe-emerald" />}
                            {hasPend && <span className="h-1.5 w-1.5 rounded-full bg-kalpe-amber" />}
                            {hasReprog && <span className="h-1.5 w-1.5 rounded-full bg-kalpe-primary" />}
                            {hasNotExec && <span className="h-1.5 w-1.5 rounded-full bg-kalpe-crimson" />}
                          </div>
                        )}
                      </div>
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

              {selectedCalDay && (
                <div className="mt-3 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
                  <div className="mb-2 flex items-center justify-between">
                    <span className="font-bold">Mantenimientos del {selectedCalDay} ({selectedDayTasks.length})</span>
                    <button
                      type="button"
                      onClick={() => setSelectedCalDay('')}
                      className="text-[11px] font-bold text-kalpe-primary hover:underline"
                    >
                      Ver todo el mes
                    </button>
                  </div>
                  {selectedDayTasks.length === 0 ? (
                    <div className="text-[11px] text-kalpe-inkMuted">No hay visitas programadas este día.</div>
                  ) : (
                    <div className="grid gap-2 sm:grid-cols-2">
                      {selectedDayTasks.map((t) => (
                        <div key={t.id} className="flex flex-col justify-between gap-2 rounded-lg border border-kalpe-border bg-kalpe-surface p-2.5 text-[11px]">
                          <div className="flex items-center justify-between gap-2">
                            <span className="truncate">
                              <strong className="text-kalpe-primary">{techSymbolMap.get((t.technicianName || '').toUpperCase()) || '●'} {t.assetCode}</strong> · {t.location}
                            </span>
                            <StatusBadge label={taskStatusLabel(t.status)} tone={taskStatusTone(t.status)} />
                          </div>
                          {t.notes && <div className="truncate text-[10px] text-kalpe-inkMuted">{t.notes}</div>}
                          <div className="flex flex-wrap gap-1">
                            {t.status !== 'EJECUTADA' ? (
                              <>
                                <button
                                  type="button"
                                  onClick={() => openOutcomeModal(t, 'EJECUTADA')}
                                  className="rounded bg-kalpe-emerald px-2 py-1 text-[10px] font-bold text-white"
                                >
                                  Ejecutar
                                </button>
                                <button
                                  type="button"
                                  onClick={() => openOutcomeModal(t, 'REPROGRAMADA')}
                                  className="rounded border border-kalpe-primary/50 px-2 py-1 text-[10px] font-bold text-kalpe-primary"
                                >
                                  Reprogramar
                                </button>
                                <button
                                  type="button"
                                  onClick={() => openOutcomeModal(t, 'NO_EJECUTADA')}
                                  className="rounded border border-kalpe-crimson/50 px-2 py-1 text-[10px] font-bold text-kalpe-crimson"
                                >
                                  No Ejecut.
                                </button>
                              </>
                            ) : (
                              <button
                                type="button"
                                onClick={() => openOutcomeModal(t, 'EJECUTADA')}
                                className="rounded border border-kalpe-emerald/50 px-2 py-1 text-[10px] font-bold text-kalpe-emerald"
                              >
                                Actualizar Resultado
                              </button>
                            )}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          )}

          {/* Technicians Legend & Quick Manager */}
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5 text-xs">
            <div className="mb-2 flex items-center justify-between">
              <span className="font-bold">Técnicos Asignados (Leyenda del Cronograma PDF)</span>
              {roleCaps.canManageTechnicians && (
                <button type="button" onClick={() => openTechForm()} className="text-[11px] font-bold text-kalpe-primary hover:underline">+ Agregar Técnico</button>
              )}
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
                      <div className="text-[10px] text-kalpe-inkMuted">{tc.specialty} · {formatTechWeekdays(tc)}</div>
                    </div>
                    {roleCaps.canManageTechnicians && (
                      <button type="button" onClick={() => openTechForm(tc)} className="rounded p-1 hover:bg-kalpe-border/40" title="Editar técnico"><Edit3 className="h-3 w-3" /></button>
                    )}
                    {roleCaps.canDeleteTechnicians && (
                      <button type="button" onClick={() => setDeleteTarget({ col: 'machinery_technicians', id: tc.id, label: tc.fullName })} className="rounded p-1 text-kalpe-crimson hover:bg-kalpe-crimson/10" title="Eliminar técnico"><Trash2 className="h-3 w-3" /></button>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Maintenance Tasks List */}
          {filteredTasks.length === 0 ? (
            <EmptyState
              title="Sin visitas programadas"
              subtitle={selectedCalDay ? 'No hay visitas en el día seleccionado. Haz clic en "Ver todo el mes".' : 'Usa "Generar Mes" usando tus reglas por sede o programa visitas individuales.'}
            />
          ) : (
            <div className="space-y-2.5">
              {filteredTasks.map((t) => (
                <div key={t.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-bold text-kalpe-primary">{t.assetCode}</span>
                      <StatusBadge label={taskStatusLabel(t.status)} tone={taskStatusTone(t.status)} />
                      <StatusBadge label={`${t.frequency} · ${t.shift}`} tone="neutral" />
                      <span className="font-mono text-[11px] font-bold text-kalpe-inkMuted">{t.scheduledDate}</span>
                    </div>
                    <div className="font-bold">{t.assetDescription}</div>
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-kalpe-inkMuted">
                      <span>Sede: <strong className="text-kalpe-ink">{t.location || '—'}</strong></span>
                      <span className="inline-flex items-center gap-1">
                        Técnico:
                        {technicians.length > 0 ? (
                          <select
                            aria-label={`Reasignar técnico de ${t.assetCode}`}
                            value={t.technicianName}
                            disabled={busy}
                            onChange={(e) => void quickReassignTechnician(t, e.target.value)}
                            className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-1.5 py-0.5 text-[11px] font-bold text-kalpe-ink"
                          >
                            {!technicians.some((x) => x.fullName === t.technicianName) && (
                              <option value={t.technicianName}>● {t.technicianName || 'Sin asignar'}</option>
                            )}
                            {technicians.map((tc) => (
                              <option key={tc.id} value={tc.fullName}>
                                {tc.printSymbol} {tc.fullName}
                              </option>
                            ))}
                          </select>
                        ) : (
                          <strong className="text-kalpe-ink">{t.technicianName || '—'}</strong>
                        )}
                      </span>
                    </div>
                    {t.notes && (
                      <div className="mt-1.5 rounded-lg border border-kalpe-border/70 bg-kalpe-surfaceAlt/50 px-2.5 py-1.5 text-[11px] text-kalpe-ink">
                        <span className="font-bold text-kalpe-inkMuted">Resultado / Nota: </span>
                        {t.notes}
                      </div>
                    )}
                  </div>
                  <div className="flex flex-wrap items-center gap-1.5">
                    {t.status !== 'EJECUTADA' ? (
                      <>
                        <button
                          type="button"
                          onClick={() => openOutcomeModal(t, 'EJECUTADA')}
                          className="inline-flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white hover:opacity-90"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" /> Ejecutar
                        </button>
                        <button
                          type="button"
                          onClick={() => openOutcomeModal(t, 'REPROGRAMADA')}
                          className="inline-flex items-center gap-1 rounded-lg border border-kalpe-primary/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                        >
                          <CalendarClock className="h-3.5 w-3.5" /> Reprogramar
                        </button>
                        <button
                          type="button"
                          onClick={() => openOutcomeModal(t, 'NO_EJECUTADA')}
                          className="inline-flex items-center gap-1 rounded-lg border border-kalpe-crimson/50 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-crimson hover:bg-kalpe-crimson/10"
                        >
                          <XCircle className="h-3.5 w-3.5" /> No Ejecut.
                        </button>
                      </>
                    ) : (
                      <button
                        type="button"
                        onClick={() => openOutcomeModal(t, 'EJECUTADA')}
                        className="inline-flex items-center gap-1 rounded-lg border border-kalpe-emerald/50 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-emerald hover:bg-kalpe-emerald/10"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Actualizar Resultado
                      </button>
                    )}
                    <button type="button" onClick={() => openTaskForm(t)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar visita">
                      <Edit3 className="h-3.5 w-3.5" />
                    </button>
                    {roleCaps.canDeleteMachinery && (
                      <button
                        type="button"
                        onClick={() => setDeleteTarget({ col: 'maintenance_tasks', id: t.id, label: t.assetCode })}
                        className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                        title="Eliminar visita"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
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
              const isIncluded = cfg ? cfg.included : true;
              return (
                <div
                  key={loc.location}
                  className={`rounded-2xl border bg-kalpe-surface p-4 text-xs transition hover:border-kalpe-primary/60 ${
                    isIncluded ? 'border-kalpe-border' : 'border-kalpe-border/60 opacity-75'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        setSearch(loc.location);
                        setTab('fleet');
                      }}
                      className="truncate text-left font-bold hover:text-kalpe-primary"
                    >
                      {loc.location}
                    </button>
                    <span className="shrink-0 rounded-full bg-kalpe-primary/15 px-2.5 py-0.5 font-mono font-bold text-kalpe-primary">{loc.total} eq.</span>
                  </div>
                  <div className="mt-2 flex gap-2 text-[11px]">
                    <span className="text-kalpe-emerald">● {loc.ok} Operativas</span>
                    <span className="text-kalpe-amber">● {loc.repair} Reparar</span>
                    <span className="text-kalpe-crimson">● {loc.down} Baja</span>
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-kalpe-border pt-2.5">
                    <label className="inline-flex cursor-pointer items-center gap-1.5 text-[11px] font-bold">
                      <input
                        type="checkbox"
                        checked={isIncluded}
                        disabled={busy}
                        onChange={(e) => void toggleSiteIncluded(loc.location, e.target.checked)}
                      />
                      {isIncluded ? 'Incluida en plan' : 'Excluida'}
                    </label>
                    <button
                      type="button"
                      onClick={() => openRuleModal(loc.location)}
                      className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[10px] font-bold hover:border-kalpe-primary"
                    >
                      Regla Servicio
                    </button>
                  </div>
                  <div className="mt-1.5 text-[10px] text-kalpe-inkMuted">
                    {cfg ? (
                      <>
                        <strong>{cfg.frequency}</strong> · V1: Día {cfg.dayV1} ({cfg.shiftV1} · {cfg.techV1 || 'Automático'})
                        {cfg.frequency === 'QUINCENAL' && cfg.dayV2 ? ` · V2: Día ${cfg.dayV2} (${cfg.shiftV2 || 'TARDE'})` : ''}
                      </>
                    ) : (
                      'Sin regla personalizada (Mensual por defecto)'
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {tab === 'movements' && (
        filteredMoves.length === 0 ? (
          <EmptyState title="Sin notas TR / RT" subtitle="Usa los botones TR o RT en Flota Equipos para emitir notas de traslado o retiro con PDF." />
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

      {/* Maintenance Outcome / Execution / Non-Execution / Reschedule Modal (1:1 APK) */}
      <ModalDialog
        open={Boolean(outcomeTask)}
        title={`Registrar Resultado — ${outcomeTask?.assetCode || ''}`}
        subtitle={outcomeTask ? `${outcomeTask.assetDescription} · Sede: ${outcomeTask.location} · Prog.: ${outcomeTask.scheduledDate}` : ''}
        size="md"
        onClose={() => setOutcomeTask(null)}
      >
        <form onSubmit={submitOutcome} className="space-y-3.5 text-xs">
          <Field label="Tipo de resultado / gestión *">
            <div className="grid grid-cols-3 gap-2">
              {([
                { id: 'EJECUTADA', label: 'Ejecutada', activeCls: 'border-kalpe-emerald bg-kalpe-emerald text-white' },
                { id: 'REPROGRAMADA', label: 'Reprogramar', activeCls: 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' },
                { id: 'NO_EJECUTADA', label: 'No Ejecutada', activeCls: 'border-kalpe-crimson bg-kalpe-crimson text-white' },
              ] as const).map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => {
                    setOutcomeStatus(opt.id);
                    setOutcomeOption(OUTCOME_OPTIONS[opt.id][0]);
                    if (opt.id === 'REPROGRAMADA' && outcomeTask) {
                      setOutcomeDate(todayIso());
                    } else if (outcomeTask) {
                      setOutcomeDate(outcomeTask.scheduledDate || todayIso());
                    }
                  }}
                  className={`rounded-xl border px-3 py-2 text-xs font-bold transition ${
                    outcomeStatus === opt.id ? opt.activeCls : 'border-kalpe-border bg-kalpe-surfaceAlt hover:border-kalpe-primary/50'
                  }`}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </Field>

          <Field
            label={
              outcomeStatus === 'EJECUTADA'
                ? 'Resultado técnico de la ejecución *'
                : outcomeStatus === 'NO_EJECUTADA'
                  ? 'Motivo por el cual NO se ejecutó *'
                  : 'Motivo de la reprogramación *'
            }
          >
            <select
              value={outcomeOption}
              onChange={(e) => setOutcomeOption(e.target.value)}
              className={inputCls}
            >
              {OUTCOME_OPTIONS[outcomeStatus].map((opt) => (
                <option key={opt} value={opt}>{opt}</option>
              ))}
            </select>
          </Field>

          {(outcomeStatus === 'REPROGRAMADA' || outcomeStatus === 'EJECUTADA') && (
            <Field
              label={
                outcomeStatus === 'REPROGRAMADA'
                  ? 'Nueva fecha programada *'
                  : 'Fecha real de ejecución (cámbiala si se hizo en otra fecha)'
              }
            >
              <div className="flex items-center gap-2">
                <input
                  type="date"
                  required={outcomeStatus === 'REPROGRAMADA'}
                  value={outcomeDate}
                  onChange={(e) => setOutcomeDate(e.target.value)}
                  className={inputCls}
                />
                <button
                  type="button"
                  onClick={() => setOutcomeDate(todayIso())}
                  className="shrink-0 rounded-xl border border-kalpe-border px-3 py-2 text-[11px] font-bold hover:border-kalpe-primary"
                >
                  Hoy
                </button>
              </div>
              {outcomeStatus === 'EJECUTADA' && outcomeTask && outcomeDate && outcomeDate !== outcomeTask.scheduledDate && (
                <div className="mt-1 text-[11px] font-semibold text-kalpe-primary">
                  Se actualizará la fecha al {outcomeDate} dejando constancia de la fecha programada original ({outcomeTask.scheduledDate}).
                </div>
              )}
            </Field>
          )}

          <Field label="Detalle adicional / Observación / Repuestos usados">
            <textarea
              rows={3}
              maxLength={220}
              value={outcomeExtra}
              onChange={(e) => setOutcomeExtra(e.target.value)}
              placeholder={
                outcomeStatus === 'NO_EJECUTADA'
                  ? 'Explica con detalle por qué no se pudo ejecutar (quién atendió, área ocupada, falla, etc.)...'
                  : outcomeStatus === 'REPROGRAMADA'
                    ? 'Indica acuerdo con cliente o motivo del cambio de fecha...'
                    : 'Repuestos sustituidos, estado final del equipo, persona que recibió conforme...'
              }
              className={inputCls}
            />
          </Field>

          <div className="flex justify-end gap-2 pt-1">
            <button type="button" onClick={() => setOutcomeTask(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button
              type="submit"
              disabled={busy}
              className={`rounded-xl px-4 py-2 font-bold text-white ${
                outcomeStatus === 'EJECUTADA'
                  ? 'bg-kalpe-emerald'
                  : outcomeStatus === 'NO_EJECUTADA'
                    ? 'bg-kalpe-crimson'
                    : 'bg-kalpe-primary text-kalpe-primaryInk'
              }`}
            >
              {busy ? 'Guardando...' : outcomeStatus === 'EJECUTADA' ? 'Confirmar Ejecución' : outcomeStatus === 'REPROGRAMADA' ? 'Guardar Reprogramación' : 'Registrar No Ejecutada'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Batch Schedule Modal */}
      <ModalDialog open={batchModal} title="Generar Cronograma Mensual de Maquinaria" size="sm" onClose={() => setBatchModal(false)}>
        <form onSubmit={runBatchMachinery} className="space-y-3 text-xs">
          <Field label="Mes a planificar *">
            <input type="month" required value={batchMonth} onChange={(e) => setBatchMonth(e.target.value)} className={inputCls} />
          </Field>
          <p className="text-[11px] text-kalpe-inkMuted">
            Generará visitas automáticas solo para equipos <strong>OPERATIVOS</strong> respetando las reglas por sede ({savedConfigs.filter((c) => c.included).length} sedes incluidas) y los días hábiles de cada técnico.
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
          {ruleTech1 && techByNameMap.get(ruleTech1.toUpperCase()) && (
            <div className="text-[11px] text-kalpe-inkMuted">
              Días hábiles de {ruleTech1}: <strong>{formatTechWeekdays(techByNameMap.get(ruleTech1.toUpperCase()))}</strong>
            </div>
          )}
          {ruleFreq === 'QUINCENAL' && (
            <>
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
              {ruleTech2 && techByNameMap.get(ruleTech2.toUpperCase()) && (
                <div className="text-[11px] text-kalpe-inkMuted">
                  Días hábiles de {ruleTech2}: <strong>{formatTechWeekdays(techByNameMap.get(ruleTech2.toUpperCase()))}</strong>
                </div>
              )}
            </>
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
          {taskDateWarning && (
            <div className="flex items-start gap-2 rounded-xl border border-kalpe-amber/50 bg-kalpe-amber/10 p-2.5 text-[11px] text-kalpe-amber">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{taskDateWarning}</span>
            </div>
          )}
          <Field label="Descripción equipo *"><input required minLength={2} value={tAssetDesc} onChange={(e) => setTAssetDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Estado">
            <select value={tStatus} onChange={(e) => setTStatus(e.target.value as MaintenanceTask['status'])} className={inputCls}>
              <option value="PENDIENTE">Pendiente</option>
              <option value="EJECUTADA">Ejecutada</option>
              <option value="REPROGRAMADA">Reprogramada</option>
              <option value="NO_EJECUTADA">No ejecutada</option>
            </select>
          </Field>
          <Field label="Notas / Resultado"><input maxLength={300} value={tNotes} onChange={(e) => setTNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setTaskModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Technician Modal (1:1 APK: From Worker Payroll or Manual External) */}
      <ModalDialog open={techModal} title={editTech ? 'Editar Técnico' : 'Nuevo Técnico de Mantenimiento'} size="sm" onClose={() => setTechModal(false)}>
        <form onSubmit={saveTech} className="space-y-3 text-xs">
          {!editTech && activeWorkers.length > 0 && (
            <div className="grid grid-cols-2 gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt p-1">
              <button
                type="button"
                onClick={() => setTechSourceMode('worker')}
                className={`flex items-center justify-center gap-1 rounded-lg py-1.5 font-bold ${techSourceMode === 'worker' ? 'bg-kalpe-primary text-kalpe-primaryInk' : ''}`}
              >
                <UserCheck className="h-3.5 w-3.5" /> Desde Nómina
              </button>
              <button
                type="button"
                onClick={() => setTechSourceMode('manual')}
                className={`rounded-lg py-1.5 font-bold ${techSourceMode === 'manual' ? 'bg-kalpe-primary text-kalpe-primaryInk' : ''}`}
              >
                Externo / Manual
              </button>
            </div>
          )}

          {!editTech && techSourceMode === 'worker' && activeWorkers.length > 0 && (
            <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
              <input
                value={workerSearch}
                onChange={(e) => setWorkerSearch(e.target.value)}
                placeholder="Buscar trabajador activo por nombre o cédula..."
                className={inputCls}
              />
              <select
                value={selectedWorkerId}
                onChange={(e) => {
                  setSelectedWorkerId(e.target.value);
                  const w = activeWorkers.find((x) => x.id === e.target.value);
                  if (w) {
                    setTcName(w.fullName);
                    setTcSpec(w.role || 'Mantenimiento Preventivo');
                    setTcNotes(w.workCenter ? `Centro: ${w.workCenter} · CI: ${w.cedula}` : `CI: ${w.cedula}`);
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Elegir trabajador de nómina ({filteredWorkers.length}) --</option>
                {filteredWorkers.map((w) => (
                  <option key={w.id} value={w.id}>{w.fullName} — {w.role || 'Operario'} ({w.cedula})</option>
                ))}
              </select>
            </div>
          )}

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
            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error vaciando mes', 'error'))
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
            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error eliminando registro', 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
