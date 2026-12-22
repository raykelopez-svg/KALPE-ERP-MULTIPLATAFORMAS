import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CalendarClock,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  ClipboardCheck,
  Download,
  Edit3,
  ExternalLink,
  MapPin,
  Plus,
  Printer,
  Route,
  Sparkles,
  Trash2,
  UserCheck,
  Users,
  Wand2,
} from 'lucide-react';
import type {
  CleaningScheduleItem,
  ErpRole,
  ErpSnapshot,
  OperationSupervision,
  ServiceCleaningPlan,
  WorkerAttendanceEntry,
} from '../../lib/types';
import {
  clearCleaningSchedulesForMonth,
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  deleteServiceCleaningPlan,
  generateLeaderMonthlyCleaningBatch,
  recordWorkerAttendance,
  saveServiceCleaningPlan,
  updateClientSite,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  buildGoogleMapsDirectionsUrl,
  getCompanyScopedWorkers,
  normalizeSearch,
  nowTimeHm,
  openExternalLink,
  printCleaningScheduleDocument,
  printOperationsScheduleDocument,
  todayIso,
} from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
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
import { InteractiveRouteWebMap, type MapMarkerPoint } from '../tools/InteractiveMapComponents';
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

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

export const OperationsModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const roleCaps = useMemo(() => getRoleCapabilities(snapshot.workspace, user.uid, role), [snapshot.workspace, user.uid, role]);
  const isOpsManager = roleCaps.canAssignLeaders;
  const isScopedLeader = !isOpsManager;

  const [tab, setTab] = useState<'supervision' | 'attendance' | 'cleaning' | 'service_plan'>('supervision');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [dateFilter, setDateFilter] = useState('');
  const [servicePlanClientFilter, setServicePlanClientFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  // Visual Calendar State (Cleaning tab 1:1 APK)
  const [calendarMonth, setCalendarMonth] = useState(todayIso().slice(0, 7));
  const [selectedCalDay, setSelectedCalDay] = useState(todayIso());
  const [filterBySelectedDay, setFilterBySelectedDay] = useState(false);
  const [clearMonthOpen, setClearMonthOpen] = useState(false);
  const [batchModal, setBatchModal] = useState(false);
  const [dailyRouteModal, setDailyRouteModal] = useState(false);
  const [assignLeadersModal, setAssignLeadersModal] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);

  // Modals
  const [supModal, setSupModal] = useState(false);
  const [editSup, setEditSup] = useState<OperationSupervision | null>(null);
  const [attModal, setAttModal] = useState(false);
  const [editAtt, setEditAtt] = useState<WorkerAttendanceEntry | null>(null);
  const [clnModal, setClnModal] = useState(false);
  const [editCln, setEditCln] = useState<CleaningScheduleItem | null>(null);
  const [spModal, setSpModal] = useState(false);
  const [editSp, setEditSp] = useState<ServiceCleaningPlan | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Service Cleaning Plan form (Cronograma de Limpieza por Servicio)
  const [spClientId, setSpClientId] = useState('');
  const [spClientName, setSpClientName] = useState('');
  const [spArea, setSpArea] = useState('');
  const [spTask, setSpTask] = useState('');
  const [spChecklist, setSpChecklist] = useState('');
  const [spFreq, setSpFreq] = useState<ServiceCleaningPlan['frequency']>('DIARIA');
  const [spDays, setSpDays] = useState('LUN-VIE');
  const [spShift, setSpShift] = useState('DIURNO');
  const [spWorkers, setSpWorkers] = useState('');
  const [spSupplies, setSpSupplies] = useState('');
  const [spStatus, setSpStatus] = useState<ServiceCleaningPlan['status']>('PENDIENTE');
  const [spVerifiedDate, setSpVerifiedDate] = useState('');
  const [spNotes, setSpNotes] = useState('');

  // Supervision form
  const [suLeader, setSuLeader] = useState('');
  const [suPhone, setSuPhone] = useState('');
  const [suClientId, setSuClientId] = useState('');
  const [suClient, setSuClient] = useState('');
  const [suDate, setSuDate] = useState(todayIso());
  const [suShift, setSuShift] = useState('DIURNO');
  const [suAssigned, setSuAssigned] = useState('1');
  const [suPresent, setSuPresent] = useState('1');
  const [suStatus, setSuStatus] = useState<OperationSupervision['serviceStatus']>('CONFORME');
  const [suChecklist, setSuChecklist] = useState('');
  const [suIncidents, setSuIncidents] = useState('');
  const [suActions, setSuActions] = useState('');

  // Attendance form
  const [atWorkerId, setAtWorkerId] = useState('');
  const [atWorkerName, setAtWorkerName] = useState('');
  const [atWorkerCedula, setAtWorkerCedula] = useState('');
  const [atWorkerCompany, setAtWorkerCompany] = useState('');
  const [atIsBackup, setAtIsBackup] = useState(false);
  const [atClientId, setAtClientId] = useState('');
  const [atClientName, setAtClientName] = useState('');
  const [atLeaderName, setAtLeaderName] = useState('');
  const [atDate, setAtDate] = useState(todayIso());
  const [atCheckIn, setAtCheckIn] = useState(nowTimeHm());
  const [atCheckOut, setAtCheckOut] = useState('');
  const [atStatus, setAtStatus] = useState<WorkerAttendanceEntry['status']>('PRESENTE');
  const [atNotes, setAtNotes] = useState('');

  // Cleaning & Visits schedule form
  const [clClientId, setClClientId] = useState('');
  const [clClient, setClClient] = useState('');
  const [clLeader, setClLeader] = useState('');
  const [clArea, setClArea] = useState('');
  const [clTask, setClTask] = useState('');
  const [clActivityType, setClActivityType] = useState<'INSPECCION' | 'SEGUIMIENTO' | 'ENTREGA_PRODUCTOS' | 'ADMINISTRATIVO'>('INSPECCION');
  const [clFreq, setClFreq] = useState<CleaningScheduleItem['frequency']>('DIARIA');
  const [clWeekdays, setClWeekdays] = useState<number[]>([1, 2, 3, 4, 5]);
  const [clWeeklyCount, setClWeeklyCount] = useState('5');
  const [clMonthlyCount, setClMonthlyCount] = useState('20');
  const [clShift, setClShift] = useState('DIURNO');
  const [clOps, setClOps] = useState('');
  const [clCov, setClCov] = useState<CleaningScheduleItem['coverageStatus']>('ASIGNADO');
  const [clBackupName, setClBackupName] = useState('');
  const [clWorkWeekends, setClWorkWeekends] = useState(false);
  const [clWorkHolidays, setClWorkHolidays] = useState(false);
  const [clVisitMode, setClVisitMode] = useState<'TRANSPORTE_PUBLICO' | 'CHOFER_ASIGNADO'>('TRANSPORTE_PUBLICO');
  const [clDriverName, setClDriverName] = useState('');
  const [clVisitDate, setClVisitDate] = useState(todayIso());
  const [clTimeRange, setClTimeRange] = useState('08:00 - 10:00');
  const [clTransitMin, setClTransitMin] = useState('30');
  const [clStatus, setClStatus] = useState<CleaningScheduleItem['status']>('PENDIENTE');
  const [clNotes, setClNotes] = useState('');

  // Batch generator form (1:1 APK Leader Monthly Generator)
  const [bgYearMonth, setBgYearMonth] = useState(todayIso().slice(0, 7));
  const [bgLeaderName, setBgLeaderName] = useState(user.displayName || 'Líder de Operaciones');
  const [bgClientIds, setBgClientIds] = useState<string[]>([]);
  const [bgActivities, setBgActivities] = useState<string[]>(['INSPECCION', 'SEGUIMIENTO', 'ENTREGA_PRODUCTOS']);
  const [bgWeekdays, setBgWeekdays] = useState<number[]>([1, 2, 3, 4, 5]);
  const [bgFrequency, setBgFrequency] = useState<CleaningScheduleItem['frequency']>('SEMANAL');
  const [bgVisitsPerWeek, setBgVisitsPerWeek] = useState('2');
  const [bgVisitsPerMonth, setBgVisitsPerMonth] = useState('4');
  const [bgIncludeAdmin, setBgIncludeAdmin] = useState(true);
  const [bgAdminWeekdays, setBgAdminWeekdays] = useState<number[]>([5]);
  const [bgTransportMode, setBgTransportMode] = useState<'TRANSPORTE_PUBLICO' | 'CHOFER_ASIGNADO'>('TRANSPORTE_PUBLICO');
  const [bgDriverName, setBgDriverName] = useState('');
  const [bgWorkWeekends, setBgWorkWeekends] = useState(false);
  const [bgShiftStart, setBgShiftStart] = useState('07:00');
  const [bgShiftEnd, setBgShiftEnd] = useState('16:00');

  const allCompanyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const workspaceUsers = useMemo(() => {
    const ws = snapshot.workspace;
    if (!ws) return [];
    return (ws.memberUids || []).map((uid) => ({
      uid,
      name: ws.memberNames?.[uid] || (uid === ws.ownerUid ? ws.ownerName || 'Propietario' : uid.slice(0, 8)),
      role: ws.memberRoles?.[uid] || (uid === ws.ownerUid ? 'GERENCIA' : 'LECTURA'),
      title: ws.memberCustomTitles?.[uid] || '',
    }));
  }, [snapshot.workspace]);

  const clients = useMemo(() => {
    if (!isScopedLeader) return allCompanyClients;
    const myNormName = normalizeSearch(user.displayName || snapshot.workspace?.memberNames?.[user.uid] || '');
    return allCompanyClients.filter(
      (c) =>
        (c.assignedLeaderUid && c.assignedLeaderUid === user.uid) ||
        (myNormName && c.assignedLeaderName && normalizeSearch(c.assignedLeaderName) === myNormName)
    );
  }, [allCompanyClients, isScopedLeader, user.uid, user.displayName, snapshot.workspace?.memberNames]);

  const allowedClientIds = useMemo(() => new Set(clients.map((c) => c.id)), [clients]);
  const allowedClientNames = useMemo(() => new Set(clients.map((c) => normalizeSearch(c.name))), [clients]);

  const matchesScopedService = (clientId?: string, clientName?: string, assignedLeaderUid?: string): boolean => {
    if (!isScopedLeader) return true;
    if (assignedLeaderUid && assignedLeaderUid === user.uid) return true;
    if (clientId && allowedClientIds.has(clientId)) return true;
    if (clientName && allowedClientNames.has(normalizeSearch(clientName))) return true;
    return false;
  };

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid).filter((w) => w.status === 'ACTIVO'),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const supervisions = useMemo(
    () => snapshot.supervisions.filter((s) => s.companyId === cid && matchesScopedService(s.clientId, s.clientName, s.assignedLeaderUid)),
    [snapshot.supervisions, cid, isScopedLeader, allowedClientIds, allowedClientNames, user.uid]
  );
  const attendance = useMemo(
    () => snapshot.workerAttendance.filter((a) => a.companyId === cid && matchesScopedService(a.clientId, a.clientName, a.assignedLeaderUid)),
    [snapshot.workerAttendance, cid, isScopedLeader, allowedClientIds, allowedClientNames, user.uid]
  );
  const schedules = useMemo(
    () => snapshot.cleaningSchedules.filter((s) => s.companyId === cid && matchesScopedService(s.clientId, s.clientName, s.assignedLeaderUid)),
    [snapshot.cleaningSchedules, cid, isScopedLeader, allowedClientIds, allowedClientNames, user.uid]
  );
  const servicePlans = useMemo(
    () => snapshot.serviceCleaningPlans.filter((p) => p.companyId === cid && matchesScopedService(p.clientId, p.clientName, p.assignedLeaderUid)),
    [snapshot.serviceCleaningPlans, cid, isScopedLeader, allowedClientIds, allowedClientNames, user.uid]
  );

  const filteredServicePlans = useMemo(() => {
    const q = normalizeSearch(search);
    return servicePlans.filter(
      (p) =>
        (statusFilter === 'TODOS' || p.status === statusFilter) &&
        (servicePlanClientFilter === 'TODOS' || p.clientId === servicePlanClientFilter || normalizeSearch(p.clientName) === normalizeSearch(servicePlanClientFilter)) &&
        (!q || normalizeSearch(`${p.clientName} ${p.areaName} ${p.taskTitle} ${p.assignedWorkerNames} ${p.requiredSupplies}`).includes(q))
    );
  }, [servicePlans, search, statusFilter, servicePlanClientFilter]);

  const filteredSup = useMemo(() => {
    const q = normalizeSearch(search);
    return supervisions.filter(
      (s) =>
        (statusFilter === 'TODOS' || s.serviceStatus === statusFilter) &&
        (!dateFilter || s.reportDate === dateFilter) &&
        (!q || normalizeSearch(`${s.clientName} ${s.leaderName} ${s.incidents} ${s.checklistSummary}`).includes(q))
    );
  }, [supervisions, search, statusFilter, dateFilter]);

  const filteredAtt = useMemo(() => {
    const q = normalizeSearch(search);
    return attendance.filter(
      (a) =>
        (statusFilter === 'TODOS' || a.status === statusFilter) &&
        (!dateFilter || a.attendanceDate === dateFilter) &&
        (!q || normalizeSearch(`${a.workerName} ${a.workerCedula} ${a.clientName} ${a.leaderName || ''}`).includes(q))
    );
  }, [attendance, search, statusFilter, dateFilter]);

  const monthSchedules = useMemo(
    () => schedules.filter((s) => !calendarMonth || (s.scheduledVisitDate || '').startsWith(calendarMonth) || !s.scheduledVisitDate),
    [schedules, calendarMonth]
  );

  const filteredCln = useMemo(() => {
    const q = normalizeSearch(search);
    return schedules.filter(
      (s) =>
        (statusFilter === 'TODOS' || s.status === statusFilter) &&
        (!dateFilter || s.scheduledVisitDate === dateFilter) &&
        (!filterBySelectedDay || s.scheduledVisitDate === selectedCalDay) &&
        (!q || normalizeSearch(`${s.clientName} ${s.areaName} ${s.taskDescription} ${s.assignedOperatorNames} ${s.leaderName}`).includes(q))
    );
  }, [schedules, search, statusFilter, dateFilter, filterBySelectedDay, selectedCalDay]);

  const calendarCells = useMemo(() => {
    const [yStr, mStr] = calendarMonth.split('-');
    const year = Number(yStr) || new Date().getFullYear();
    const monthIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
    const daysInMonth = new Date(year, monthIdx + 1, 0).getDate();
    const firstJsDow = new Date(year, monthIdx, 1).getDay(); // 0=Sun..6=Sat
    const leadingBlanks = (firstJsDow + 6) % 7; // Mon=0..Sun=6
    const byDay = new Map<string, CleaningScheduleItem[]>();
    for (const s of monthSchedules) {
      if (!s.scheduledVisitDate) continue;
      const arr = byDay.get(s.scheduledVisitDate) || [];
      arr.push(s);
      byDay.set(s.scheduledVisitDate, arr);
    }
    const cells: Array<{ dayNum: number | null; iso: string; items: CleaningScheduleItem[] }> = [];
    for (let i = 0; i < leadingBlanks; i++) cells.push({ dayNum: null, iso: `blank-${i}`, items: [] });
    for (let d = 1; d <= daysInMonth; d++) {
      const iso = `${calendarMonth}-${String(d).padStart(2, '0')}`;
      cells.push({ dayNum: d, iso, items: byDay.get(iso) || [] });
    }
    return cells;
  }, [calendarMonth, monthSchedules]);

  const selectedDayItems = useMemo(
    () => schedules.filter((s) => s.scheduledVisitDate === selectedCalDay),
    [schedules, selectedCalDay]
  );

  const dailyRoutePoints: MapMarkerPoint[] = useMemo(() => {
    const pts: MapMarkerPoint[] = [];
    selectedDayItems.forEach((it, idx) => {
      const cl = clients.find((c) => c.id === it.clientId || normalizeSearch(c.name) === normalizeSearch(it.clientName));
      if (cl && (Math.abs(cl.latitude || 0) > 0.0001 || Math.abs(cl.longitude || 0) > 0.0001)) {
        pts.push({
          id: it.id,
          label: it.clientName,
          subLabel: `${it.scheduledTimeRange || it.shift} · ${it.activityType || it.areaName} (${it.leaderName || 'Líder'})`,
          lat: cl.latitude ?? 0,
          lng: cl.longitude ?? 0,
          tone: it.status === 'EJECUTADO' ? 'done' : it.status === 'EN_PROCESO' ? 'active' : 'pending',
          orderNumber: idx + 1,
        });
      }
    });
    return pts;
  }, [selectedDayItems, clients]);

  const toggleWorkerInClOps = (fullName: string) => {
    const list = clOps.split(',').map((s) => s.trim()).filter(Boolean);
    const exists = list.some((n) => n.toUpperCase() === fullName.toUpperCase());
    const next = exists
      ? list.filter((n) => n.toUpperCase() !== fullName.toUpperCase())
      : [...list, fullName];
    setClOps(next.join(', '));
  };

  const avgAttendance = useMemo(() => {
    const totalA = supervisions.reduce((s, r) => s + (r.assignedOperators || 0), 0);
    const totalP = supervisions.reduce((s, r) => s + (r.presentOperators || 0), 0);
    return totalA > 0 ? Math.round((totalP / totalA) * 100) : 100;
  }, [supervisions]);

  const openSupForm = (r?: OperationSupervision) => {
    setEditSup(r || null);
    setSuClientId(r?.clientId || '');
    setSuClient(r?.clientName || clients[0]?.name || '');
    setSuLeader(r?.leaderName || clients[0]?.assignedLeaderName || '');
    setSuPhone(r?.leaderPhone || '');
    setSuDate(r?.reportDate || todayIso());
    setSuShift(r?.shift || 'DIURNO');
    setSuAssigned(String(r?.assignedOperators ?? (clients[0]?.operatorCount || 1)));
    setSuPresent(String(r?.presentOperators ?? (clients[0]?.operatorCount || 1)));
    setSuStatus(r?.serviceStatus || 'CONFORME');
    setSuChecklist(r?.checklistSummary || '');
    setSuIncidents(r?.incidents || '');
    setSuActions(r?.actionsTaken || '');
    setSupModal(true);
  };

  const openAttForm = (a?: WorkerAttendanceEntry) => {
    setEditAtt(a || null);
    const firstW = scopedWorkers[0];
    const firstC = clients[0];
    setAtWorkerId(a?.workerId || firstW?.id || '');
    setAtWorkerName(a?.workerName || firstW?.fullName || '');
    setAtWorkerCedula(a?.workerCedula || firstW?.cedula || '');
    setAtWorkerCompany(a?.workerCompanyName || firstW?.companyName || company?.name || '');
    setAtIsBackup(a?.isBackup ?? false);
    setAtClientId(a?.clientId || firstC?.id || '');
    setAtClientName(a?.clientName || firstC?.name || '');
    setAtLeaderName(a?.leaderName || firstC?.assignedLeaderName || '');
    setAtDate(a?.attendanceDate || todayIso());
    setAtCheckIn(a?.checkInTime || nowTimeHm());
    setAtCheckOut(a?.checkOutTime || '');
    setAtStatus(a?.status || 'PRESENTE');
    setAtNotes(a?.notes || '');
    setAttModal(true);
  };

  const openClnForm = (r?: CleaningScheduleItem) => {
    setEditCln(r || null);
    setClClientId(r?.clientId || '');
    setClClient(r?.clientName || clients[0]?.name || '');
    setClLeader(r?.leaderName || clients[0]?.assignedLeaderName || '');
    setClArea(r?.areaName || '');
    setClTask(r?.taskDescription || '');
    setClActivityType((r?.activityType as typeof clActivityType) || 'INSPECCION');
    setClFreq(r?.frequency || 'DIARIA');
    setClWeekdays(r?.selectedWeekdays?.length ? r.selectedWeekdays : [1, 2, 3, 4, 5]);
    setClWeeklyCount(String(r?.weeklyFrequencyCount ?? 5));
    setClMonthlyCount(String(r?.monthlyFrequencyCount ?? 20));
    setClShift(r?.shift || 'DIURNO');
    setClOps(r?.assignedOperatorNames || '');
    setClCov(r?.coverageStatus || 'ASIGNADO');
    setClBackupName(r?.backupWorkerName || '');
    setClWorkWeekends(Boolean(r?.workWeekends));
    setClWorkHolidays(Boolean(r?.workHolidays));
    setClVisitMode((r?.leaderVisitMode as typeof clVisitMode) || 'TRANSPORTE_PUBLICO');
    setClDriverName(r?.leaderDriverName || '');
    setClVisitDate(r?.scheduledVisitDate || selectedCalDay || todayIso());
    setClTimeRange(r?.scheduledTimeRange || '08:00 - 10:00');
    setClTransitMin(String(r?.estimatedTransitMinutes ?? 30));
    setClStatus(r?.status || 'PENDIENTE');
    setClNotes(r?.notes || '');
    setClnModal(true);
  };

  const openServicePlanForm = (p?: ServiceCleaningPlan) => {
    const firstC = clients[0];
    setEditSp(p || null);
    setSpClientId(p?.clientId || firstC?.id || '');
    setSpClientName(p?.clientName || firstC?.name || '');
    setSpArea(p?.areaName || '');
    setSpTask(p?.taskTitle || '');
    setSpChecklist(p?.checklistItems || '');
    setSpFreq(p?.frequency || 'DIARIA');
    setSpDays(p?.daysOfWeek || 'LUN-VIE');
    setSpShift(p?.shift || 'DIURNO');
    setSpWorkers(p?.assignedWorkerNames || '');
    setSpSupplies(p?.requiredSupplies || '');
    setSpStatus(p?.status || 'PENDIENTE');
    setSpVerifiedDate(p?.lastVerifiedDate || '');
    setSpNotes(p?.notes || '');
    setSpModal(true);
  };

  const saveServicePlan = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    if (!spClientName.trim() || !spArea.trim() || !spTask.trim()) {
      onNotify('Completa servicio, área y tarea de limpieza.', 'error');
      return;
    }
    const matchedClient = allCompanyClients.find((c) => c.id === spClientId || normalizeSearch(c.name) === normalizeSearch(spClientName));
    setBusy(true);
    try {
      await saveServiceCleaningPlan(db, wsId, user, {
        ...(editSp ? { id: editSp.id } : {}),
        companyId: cid,
        clientId: matchedClient?.id || spClientId,
        clientName: spClientName.trim(),
        assignedLeaderUid: matchedClient?.assignedLeaderUid || (isScopedLeader ? user.uid : ''),
        assignedLeaderName: matchedClient?.assignedLeaderName || user.displayName || '',
        areaName: spArea.trim(),
        taskTitle: spTask.trim(),
        checklistItems: spChecklist.trim(),
        frequency: spFreq,
        daysOfWeek: spDays.trim() || 'LUN-VIE',
        shift: spShift.trim() || 'DIURNO',
        assignedWorkerNames: spWorkers.trim(),
        requiredSupplies: spSupplies.trim(),
        status: spStatus,
        lastVerifiedDate: spStatus === 'CUMPLIDO' ? (spVerifiedDate || todayIso()) : spVerifiedDate,
        notes: spNotes.trim(),
      });
      onNotify('Cronograma de limpieza por servicio guardado.');
      setSpModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const printServiceCleaningPlanPdf = () => {
    const title = `CRONOGRAMA DE LIMPIEZA Y MANTENIMIENTO POR SERVICIO`;
    const rowsHtml = filteredServicePlans
      .map(
        (p) => `<tr>
          <td><strong>${p.clientName}</strong></td>
          <td>${p.areaName}</td>
          <td>${p.taskTitle}${p.checklistItems ? `<br/><small style="color:#555">${p.checklistItems}</small>` : ''}</td>
          <td>${p.frequency} · ${p.daysOfWeek} (${p.shift})</td>
          <td>${p.assignedWorkerNames || '—'}</td>
          <td>${p.requiredSupplies || '—'}</td>
          <td><strong>${p.status}</strong>${p.lastVerifiedDate ? `<br/><small>${p.lastVerifiedDate}</small>` : ''}</td>
        </tr>`
      )
      .join('');
    const win = window.open('', '_blank', 'width=1024,height=760');
    if (!win) return;
    win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>${title}</title>
      <style>body{font-family:Inter,Arial,sans-serif;padding:24px;color:#0f172a;font-size:12px}
      h1{font-size:18px;margin:0 0 4px} .sub{color:#475569;margin-bottom:16px}
      table{width:100%;border-collapse:collapse} th,td{border:1px solid #cbd5e1;padding:6px 8px;text-align:left;vertical-align:top}
      th{background:#0f172a;color:#fff;font-size:11px;text-transform:uppercase}</style></head>
      <body><h1>${company?.name || 'Kálpe ERP'}</h1>
      <div class="sub">${title} · Emitido ${todayIso()} · ${filteredServicePlans.length} tareas</div>
      <table><thead><tr><th>Servicio / Cliente</th><th>Área / Zona</th><th>Tarea & Checklist</th><th>Frecuencia / Turno</th><th>Operarios</th><th>Insumos</th><th>Cumplimiento</th></tr></thead>
      <tbody>${rowsHtml || '<tr><td colspan="7">Sin tareas registradas</td></tr>'}</tbody></table>
      <script>window.onload=()=>window.print()</script></body></html>`);
    win.document.close();
  };

  const openBatchModal = () => {
    setBgYearMonth(calendarMonth);
    setBgLeaderName(clients.find((c) => c.assignedLeaderName)?.assignedLeaderName || user.displayName || 'Líder de Operaciones');
    setBgClientIds(clients.filter((c) => c.active !== false).map((c) => c.id));
    setBatchModal(true);
  };

  const saveSup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const matchedSupClient = allCompanyClients.find((c) => c.id === suClientId || normalizeSearch(c.name) === normalizeSearch(suClient));
    const payload = {
      companyId: cid,
      leaderName: suLeader.trim(),
      assignedLeaderUid: matchedSupClient?.assignedLeaderUid || (isScopedLeader ? user.uid : ''),
      leaderPhone: suPhone.trim(),
      clientId: suClientId || matchedSupClient?.id || '',
      clientName: suClient.trim(),
      reportDate: suDate || todayIso(),
      shift: suShift.trim() || 'DIURNO',
      assignedOperators: Math.max(0, parseInt(suAssigned, 10) || 0),
      presentOperators: Math.max(0, parseInt(suPresent, 10) || 0),
      serviceStatus: suStatus,
      checklistSummary: suChecklist.trim(),
      incidents: suIncidents.trim(),
      actionsTaken: suActions.trim(),
    };
    try {
      if (editSup) await updateGenericWorkspaceRecord(db, wsId, 'operation_supervisions', editSup.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'operation_supervisions', 'supv', { ...payload, userId: user.uid });
      onNotify('Supervisión de operaciones guardada.');
      setSupModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveAtt = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const matchedAttClient = allCompanyClients.find((c) => c.id === atClientId || normalizeSearch(c.name) === normalizeSearch(atClientName));
    const payload = {
      companyId: cid,
      workerId: atWorkerId,
      workerCedula: atWorkerCedula.trim().toUpperCase(),
      workerName: atWorkerName.trim().toUpperCase(),
      workerCompanyName: atWorkerCompany.trim() || company?.name || '',
      isBackup: atIsBackup,
      clientId: atClientId || matchedAttClient?.id || '',
      clientName: atClientName.trim(),
      leaderName: atLeaderName.trim(),
      assignedLeaderUid: matchedAttClient?.assignedLeaderUid || (isScopedLeader ? user.uid : ''),
      attendanceDate: atDate || todayIso(),
      checkInTime: atCheckIn.trim(),
      checkOutTime: atCheckOut.trim(),
      status: atStatus,
      notes: atNotes.trim(),
    };
    try {
      if (editAtt) await updateGenericWorkspaceRecord(db, wsId, 'worker_attendance', editAtt.id, payload);
      else await recordWorkerAttendance(db, wsId, user, payload);
      onNotify('Asistencia registrada.');
      setAttModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveCln = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const dayNames = WEEKDAYS.filter((d) => clWeekdays.includes(d.id)).map((d) => d.label).join('-');
    const matchedClnClient = allCompanyClients.find((c) => c.id === clClientId || normalizeSearch(c.name) === normalizeSearch(clClient));
    const payload = {
      companyId: cid,
      clientId: clClientId || matchedClnClient?.id || '',
      clientName: clClient.trim(),
      leaderName: clLeader.trim(),
      assignedLeaderUid: matchedClnClient?.assignedLeaderUid || (isScopedLeader ? user.uid : ''),
      areaName: clArea.trim(),
      taskDescription: clTask.trim(),
      activityType: clActivityType,
      frequency: clFreq,
      dayOfWeek: dayNames || 'LUN-VIE',
      selectedWeekdays: clWeekdays,
      weeklyFrequencyCount: Math.max(0, Math.min(7, parseInt(clWeeklyCount, 10) || clWeekdays.length)),
      monthlyFrequencyCount: Math.max(0, Math.min(31, parseInt(clMonthlyCount, 10) || 20)),
      shift: clShift.trim() || 'DIURNO',
      assignedOperatorNames: clOps.trim(),
      coverageStatus: clCov,
      backupWorkerName: clBackupName.trim(),
      workWeekends: clWorkWeekends,
      workHolidays: clWorkHolidays,
      leaderVisitMode: clVisitMode,
      leaderDriverName: clVisitMode === 'CHOFER_ASIGNADO' ? clDriverName.trim() : '',
      scheduledVisitDate: clVisitDate,
      scheduledTimeRange: clTimeRange.trim(),
      estimatedTransitMinutes: Math.max(0, Math.min(1440, parseInt(clTransitMin, 10) || 0)),
      status: clStatus,
      notes: clNotes.trim(),
    };
    try {
      if (editCln) await updateGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', editCln.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', 'cln', { ...payload, userId: user.uid });
      onNotify('Cronograma de visitas guardado.');
      setClnModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const runBatchGenerator = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !company) return;
    const chosenClients = clients.filter((c) => bgClientIds.includes(c.id));
    if (chosenClients.length === 0 && !bgIncludeAdmin) {
      onNotify('Selecciona al menos un cliente o habilita días administrativos.', 'error');
      return;
    }
    setBusy(true);
    try {
      const created = await generateLeaderMonthlyCleaningBatch(db, wsId, user, company, {
        yearMonth: bgYearMonth,
        leaderName: bgLeaderName.trim() || 'Líder',
        selectedClients: chosenClients,
        activities: bgActivities.length ? bgActivities : ['INSPECCION'],
        selectedWeekdays: bgWeekdays.length ? bgWeekdays : [1, 2, 3, 4, 5],
        frequency: bgFrequency,
        visitsPerWeek: Math.max(1, parseInt(bgVisitsPerWeek, 10) || 1),
        visitsPerMonth: Math.max(1, parseInt(bgVisitsPerMonth, 10) || 2),
        includeAdminDays: bgIncludeAdmin,
        adminWeekdays: bgAdminWeekdays.length ? bgAdminWeekdays : [5],
        transportMode: bgTransportMode,
        driverName: bgDriverName.trim(),
        workWeekends: bgWorkWeekends,
        shiftStart: bgShiftStart,
        shiftEnd: bgShiftEnd,
      });
      setCalendarMonth(bgYearMonth);
      onNotify(`Cronograma generado: ${created} actividades programadas para ${formatYearMonthLabel(bgYearMonth)}.`);
      setBatchModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando cronograma mensual', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Operaciones, Supervisión y Asistencia"
        subtitle={`Supervisión de líderes, pase de asistencia (incluye préstamos interempresa) y cronogramas de ${company?.name || ''}`}
        actions={
          <>
            {isOpsManager && (
              <button
                type="button"
                onClick={() => setAssignLeadersModal(true)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-primary-soft/20 px-3 py-2 text-xs font-bold text-kalpe-primary"
              >
                <Users className="h-3.5 w-3.5" /> Asignar Servicios a Líderes
              </button>
            )}
            {(tab === 'supervision' || tab === 'cleaning' || tab === 'service_plan') && (
              <button
                type="button"
                onClick={() => {
                  if (tab === 'supervision') printOperationsScheduleDocument(filteredSup, company, snapshot.noteTemplates);
                  else if (tab === 'cleaning') printCleaningScheduleDocument(filteredCln, formatYearMonthLabel(calendarMonth), company, snapshot.noteTemplates);
                  else printServiceCleaningPlanPdf();
                }}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Printer className="h-3.5 w-3.5" /> PDF Cronograma
              </button>
            )}
            {tab === 'cleaning' && (
              <>
                <button
                  type="button"
                  onClick={() => setDailyRouteModal(true)}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-emerald/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-emerald"
                >
                  <Route className="h-3.5 w-3.5" /> Ver Ruta Diaria en Mapa
                </button>
                <button
                  type="button"
                  onClick={openBatchModal}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
                >
                  <Wand2 className="h-3.5 w-3.5" /> Generar Cronograma Visitas
                </button>
              </>
            )}
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
            >
              <Download className="h-3.5 w-3.5" /> Exportar Excel / PDF
            </button>
            <button
              type="button"
              data-tour-id="ops_add_supervision_fab"
              onClick={() => {
                if (tab === 'supervision') openSupForm();
                else if (tab === 'attendance') openAttForm();
                else if (tab === 'cleaning') openClnForm();
                else openServicePlanForm();
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" />{' '}
              {tab === 'supervision'
                ? 'Nueva Inspección'
                : tab === 'attendance'
                  ? 'Marcar Entrada/Salida'
                  : tab === 'cleaning'
                    ? 'Nueva Visita'
                    : 'Nueva Tarea Limpieza'}
            </button>
          </>
        }
      />

      {isScopedLeader && (
        <div className="rounded-2xl border border-kalpe-primary/40 bg-kalpe-primary-soft/15 px-4 py-3 text-xs">
          <div className="font-bold text-kalpe-primary">
            Vista de Líder de Operaciones — Filtrado estricto ({clients.length} servicio(s) asignado(s))
          </div>
          {clients.length > 0 ? (
            <div className="mt-1.5 flex flex-wrap gap-1.5">
              {clients.map((c) => (
                <span key={c.id} className="rounded-full border border-kalpe-primary/30 bg-kalpe-surface px-2.5 py-0.5 text-[11px] font-semibold">
                  {c.name}
                </span>
              ))}
            </div>
          ) : (
            <div className="mt-1 text-kalpe-inkMuted">
              Aún no tienes servicios asignados. Solicita a Gerencia General, Gerente de Operaciones/Logística o Jefe de Operaciones que asigne tus sedes.
            </div>
          )}
        </div>
      )}

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Asistencia Supervisión" value={`${avgAttendance}%`} tone={avgAttendance >= 90 ? 'emerald' : 'amber'} />
        <StatTile label="Registros Asistencia" value={String(attendance.length)} helper={`${attendance.filter((a) => a.isBackup).length} con backup`} />
        <StatTile label="Cronograma Visitas" value={String(schedules.length)} tone="primary" helper={`${supervisions.length} inspecciones`} />
        <StatTile
          label="Limpieza por Servicio"
          value={String(servicePlans.length)}
          tone="emerald"
          helper={`${servicePlans.filter((p) => p.status === 'CUMPLIDO').length} cumplidas`}
        />
      </div>

      <div data-tour-id="ops_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
            setStatusFilter('TODOS');
          }}
          tabs={[
            { id: 'supervision', label: 'Inspecciones / Supervisión', count: supervisions.length, icon: <ClipboardCheck className="h-3.5 w-3.5" /> },
            { id: 'attendance', label: 'Entradas / Salidas', count: attendance.length, icon: <UserCheck className="h-3.5 w-3.5" /> },
            { id: 'cleaning', label: 'Cronograma de Visitas', count: schedules.length, icon: <CalendarClock className="h-3.5 w-3.5" /> },
            { id: 'service_plan', label: 'Limpieza por Servicio', count: servicePlans.length, icon: <Sparkles className="h-3.5 w-3.5" /> },
          ]}
        />
      </div>

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar cliente, líder, trabajador, área, tarea..."
        resultCount={
          tab === 'supervision'
            ? filteredSup.length
            : tab === 'attendance'
              ? filteredAtt.length
              : tab === 'cleaning'
                ? filteredCln.length
                : filteredServicePlans.length
        }
      >
        {tab === 'service_plan' ? (
          <select
            value={servicePlanClientFilter}
            onChange={(e) => setServicePlanClientFilter(e.target.value)}
            className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
          >
            <option value="TODOS">Todos los servicios</option>
            {clients.map((c) => (
              <option key={c.id} value={c.id}>{c.name}</option>
            ))}
          </select>
        ) : (
          <>
            <input
              type="date"
              value={dateFilter}
              onChange={(e) => setDateFilter(e.target.value)}
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
              title="Filtrar por fecha"
            />
            {dateFilter && (
              <button type="button" onClick={() => setDateFilter('')} className="rounded-xl border border-kalpe-border px-2.5 py-2 text-xs">
                Todas las fechas
              </button>
            )}
          </>
        )}
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          {tab === 'supervision' && (
            <>
              <option value="CONFORME">Conforme</option>
              <option value="OBSERVACION">Observación</option>
              <option value="NOVEDAD_CRITICA">Novedad Crítica</option>
            </>
          )}
          {tab === 'attendance' && (
            <>
              <option value="PRESENTE">Presente</option>
              <option value="RETARDO">Retardo</option>
              <option value="AUSENTE">Ausente</option>
              <option value="PERMISO">Permiso</option>
              <option value="BACKUP_CUBIERTO">Backup Cubierto</option>
            </>
          )}
          {tab === 'cleaning' && (
            <>
              <option value="PENDIENTE">Pendiente</option>
              <option value="EN_PROCESO">En proceso</option>
              <option value="EJECUTADO">Ejecutado</option>
            </>
          )}
          {tab === 'service_plan' && (
            <>
              <option value="PENDIENTE">Pendiente</option>
              <option value="EN_PROCESO">En proceso</option>
              <option value="CUMPLIDO">Cumplido</option>
              <option value="OBSERVACION">Observación</option>
            </>
          )}
        </select>
      </SearchFilterBar>

      {tab === 'supervision' && (
        filteredSup.length === 0 ? (
          <EmptyState title="Sin reportes de supervisión" subtitle="Registra el pase de lista diario de líderes, checklist y novedades por sede." />
        ) : (
          <div className="space-y-2.5">
            {filteredSup.map((s) => (
              <div key={s.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-kalpe-inkMuted">{s.reportDate}</span>
                    <StatusBadge label={s.serviceStatus} tone={s.serviceStatus === 'CONFORME' ? 'emerald' : s.serviceStatus === 'OBSERVACION' ? 'amber' : 'crimson'} />
                    <span className="rounded bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px]">Turno {s.shift}</span>
                  </div>
                  <div className="mt-1 text-sm font-bold">{s.clientName}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Líder: {s.leaderName} {s.leaderPhone ? `(${s.leaderPhone})` : ''} · Asistencia: <strong>{s.presentOperators}/{s.assignedOperators}</strong>
                  </div>
                  {s.checklistSummary && <div className="mt-1 text-[11px]">Checklist: {s.checklistSummary}</div>}
                  {s.incidents && <div className="mt-1 text-kalpe-amber">Novedad: {s.incidents}</div>}
                  {s.actionsTaken && <div className="text-[11px] text-kalpe-emerald">Acción: {s.actionsTaken}</div>}
                </div>
                <div className="flex gap-1.5">
                  <button type="button" onClick={() => openSupForm(s)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'operation_supervisions', id: s.id, label: s.clientName })} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'attendance' && (
        filteredAtt.length === 0 ? (
          <EmptyState title="Sin registros de entradas/salidas" subtitle="Marca asistencia por operario (incluyendo personal en préstamo) y salidas de turno." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Fecha / Horario</th>
                  <th className="px-4 py-3">Trabajador</th>
                  <th className="px-4 py-3">Cliente / Líder</th>
                  <th className="px-4 py-3">Estado</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredAtt.map((a) => (
                  <tr key={a.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3 font-mono text-[11px]">
                      <div>{a.attendanceDate}</div>
                      <div className="text-kalpe-inkMuted">{a.checkInTime || '--:--'} → {a.checkOutTime || 'En turno'}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-bold">{a.workerName}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{a.workerCedula} · {a.workerCompanyName}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-semibold">{a.clientName}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">Líder: {a.leaderName || '—'}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap gap-1">
                        <StatusBadge label={a.status} tone={a.status === 'PRESENTE' ? 'emerald' : a.status === 'AUSENTE' ? 'crimson' : 'amber'} />
                        {a.isBackup && <StatusBadge label="BACKUP" tone="primary" />}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex justify-end gap-1">
                        {!a.checkOutTime && (
                          <button
                            type="button"
                            onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'worker_attendance', a.id, { checkOutTime: nowTimeHm() }).then(() => onNotify('Salida marcada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                            className="rounded-lg bg-kalpe-emerald px-2 py-1 text-[10px] font-bold text-white"
                          >
                            Salida
                          </button>
                        )}
                        <button type="button" onClick={() => openAttForm(a)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        {getRoleCapabilities(snapshot.workspace, user.uid, role).canDeleteOperations && (
                          <button type="button" onClick={() => setDeleteTarget({ col: 'worker_attendance', id: a.id, label: a.workerName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'cleaning' && (
        <div className="space-y-4">
          {/* 7-column Visual Monthly Cleaning Calendar Grid (1:1 APK) */}
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <CalendarDays className="h-4 w-4 text-kalpe-primary" />
                <span className="text-sm font-extrabold">Calendario Mensual de Operaciones y Visitas</span>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => setCalendarMonth(shiftYearMonth(calendarMonth, -1))}
                  className="rounded-lg border border-kalpe-border p-1.5 hover:bg-kalpe-surfaceAlt"
                  title="Mes anterior"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                </button>
                <span className="min-w-[130px] text-center font-bold">{formatYearMonthLabel(calendarMonth)}</span>
                <button
                  type="button"
                  onClick={() => setCalendarMonth(shiftYearMonth(calendarMonth, 1))}
                  className="rounded-lg border border-kalpe-border p-1.5 hover:bg-kalpe-surfaceAlt"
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
                if (cell.dayNum === null) return <div key={cell.iso} className="h-14 rounded-xl bg-kalpe-surfaceAlt/20" />;
                const isSelected = cell.iso === selectedCalDay;
                const doneCount = cell.items.filter((x) => x.status === 'EJECUTADO').length;
                return (
                  <button
                    key={cell.iso}
                    type="button"
                    onClick={() => setSelectedCalDay(cell.iso)}
                    className={`flex h-14 flex-col justify-between rounded-xl border p-1.5 text-left transition ${
                      isSelected
                        ? 'border-kalpe-primary bg-kalpe-primary/10 ring-1 ring-kalpe-primary'
                        : 'border-kalpe-border bg-kalpe-surfaceAlt/30 hover:border-kalpe-primary/50'
                    }`}
                  >
                    <span className={`font-mono text-[11px] font-bold ${isSelected ? 'text-kalpe-primary' : ''}`}>{cell.dayNum}</span>
                    {cell.items.length > 0 && (
                      <div className="flex items-center justify-between gap-1">
                        <span className="rounded bg-kalpe-primary/15 px-1.5 py-0.5 font-mono text-[9px] font-bold text-kalpe-primary">
                          {cell.items.length}
                        </span>
                        {doneCount > 0 && (
                          <span className="font-mono text-[9px] font-bold text-kalpe-emerald">✓{doneCount}</span>
                        )}
                      </div>
                    )}
                  </button>
                );
              })}
            </div>

            {/* Selected Day Detail Bar */}
            <div className="mt-3 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="font-bold">
                  Día seleccionado: <span className="font-mono text-kalpe-primary">{selectedCalDay}</span> ({selectedDayItems.length} actividades)
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => setFilterBySelectedDay((v) => !v)}
                    className={`rounded-lg border px-2.5 py-1 text-[11px] font-bold ${
                      filterBySelectedDay ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border bg-kalpe-surface'
                    }`}
                  >
                    {filterBySelectedDay ? 'Mostrando solo este día' : 'Filtrar lista a este día'}
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      openClnForm();
                      setClVisitDate(selectedCalDay);
                    }}
                    className="rounded-lg bg-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primaryInk"
                  >
                    + Visita el {selectedCalDay.slice(8)}
                  </button>
                </div>
              </div>
              {selectedDayItems.length > 0 && (
                <div className="mt-2 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
                  {selectedDayItems.map((it) => (
                    <div key={it.id} className="flex items-center justify-between rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5 text-[11px]">
                      <div className="min-w-0 truncate">
                        <span className="font-bold">{it.clientName}</span>
                        <span className="text-kalpe-inkMuted"> · {it.activityType || it.areaName}</span>
                      </div>
                      <StatusBadge label={it.status} tone={it.status === 'EJECUTADO' ? 'emerald' : 'amber'} />
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          {filteredCln.length === 0 ? (
            <EmptyState title="Sin cronograma de limpieza" subtitle="Usa 'Generar Cronograma Mensual' para programar visitas de líderes o crea actividades manualmente." />
          ) : (
            <div className="space-y-2.5">
              {filteredCln.map((c) => {
                const matchedClient = clients.find((cl) => cl.id === c.clientId || normalizeSearch(cl.name) === normalizeSearch(c.clientName));
                const mapHref = matchedClient?.mapsUrl
                  || (matchedClient?.latitude && matchedClient?.longitude ? `https://www.google.com/maps?q=${matchedClient.latitude},${matchedClient.longitude}` : '')
                  || (matchedClient?.address ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(matchedClient.address)}` : '');
                return (
                  <div key={c.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        {c.scheduledVisitDate && <span className="font-mono text-[11px] font-bold text-kalpe-inkMuted">{c.scheduledVisitDate}</span>}
                        <StatusBadge label={c.frequency} tone="primary" />
                        {c.activityType && <StatusBadge label={c.activityType} tone="neutral" />}
                        <StatusBadge label={c.status} tone={c.status === 'EJECUTADO' ? 'emerald' : c.status === 'EN_PROCESO' ? 'amber' : 'neutral'} />
                        <StatusBadge label={c.coverageStatus} tone={c.coverageStatus === 'ASIGNADO' ? 'emerald' : 'amber'} />
                      </div>
                      <div className="mt-1 text-sm font-bold">{c.clientName} — {c.areaName}</div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        {c.taskDescription} · Días: {c.dayOfWeek} ({c.shift}) {c.scheduledTimeRange ? `· ${c.scheduledTimeRange}` : ''}
                      </div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Líder: {c.leaderName || '—'} · Visita: {c.leaderVisitMode || 'TRANSPORTE_PUBLICO'} {c.leaderDriverName ? `(${c.leaderDriverName})` : ''} · Operarios: {c.assignedOperatorNames || '—'}
                        {c.backupWorkerName ? ` · Backup: ${c.backupWorkerName}` : ''}
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      {mapHref && (
                        <button
                          type="button"
                          onClick={() => openExternalLink(mapHref)}
                          className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2 py-1.5 text-[11px] font-bold text-kalpe-teal hover:border-kalpe-teal"
                          title="Abrir sede en Google Maps"
                        >
                          <MapPin className="h-3.5 w-3.5" /> Mapa
                        </button>
                      )}
                      {c.status !== 'EJECUTADO' && (
                        <button
                          type="button"
                          onClick={() =>
                            void updateGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', c.id, {
                              status: c.status === 'PENDIENTE' ? 'EN_PROCESO' : 'EJECUTADO',
                            })
                              .then(() => onNotify('Estado actualizado.'))
                              .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                          }
                          className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                        >
                          Avanzar
                        </button>
                      )}
                      <button type="button" onClick={() => openClnForm(c)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                      {roleCaps.canDeleteOperations && (
                        <button type="button" onClick={() => setDeleteTarget({ col: 'cleaning_schedules', id: c.id, label: c.areaName })} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* 4. CRONOGRAMA DE LIMPIEZA Y MANTENIMIENTO POR SERVICIO */}
      {tab === 'service_plan' && (
        filteredServicePlans.length === 0 ? (
          <EmptyState
            title="Sin cronograma de limpieza por servicio"
            subtitle="Define las rutinas diarias, semanales y profundas que deben cumplir los trabajadores de limpieza y mantenimiento en cada sede."
          />
        ) : (
          <div className="space-y-2.5">
            {filteredServicePlans.map((p) => (
              <div key={p.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge label={p.frequency} tone="primary" />
                    <StatusBadge label={p.status} tone={p.status === 'CUMPLIDO' ? 'emerald' : p.status === 'OBSERVACION' ? 'crimson' : 'amber'} />
                    <span className="rounded bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-semibold">{p.daysOfWeek} · Turno {p.shift}</span>
                    {p.lastVerifiedDate && <span className="font-mono text-[10px] text-kalpe-emerald">Verificado: {p.lastVerifiedDate}</span>}
                  </div>
                  <div className="text-sm font-bold">{p.clientName} — {p.areaName}</div>
                  <div className="font-semibold text-kalpe-ink">{p.taskTitle}</div>
                  {p.checklistItems && <div className="text-[11px] text-kalpe-inkMuted">Checklist: {p.checklistItems}</div>}
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Operarios: <strong className="text-kalpe-ink">{p.assignedWorkerNames || 'Por asignar'}</strong>
                    {p.requiredSupplies ? ` · Insumos: ${p.requiredSupplies}` : ''}
                    {p.assignedLeaderName ? ` · Líder: ${p.assignedLeaderName}` : ''}
                  </div>
                  {p.notes && <div className="text-[11px] text-kalpe-amber">Obs: {p.notes}</div>}
                </div>
                <div className="flex shrink-0 flex-wrap items-center gap-1.5">
                  {p.status !== 'CUMPLIDO' && (
                    <button
                      type="button"
                      onClick={() =>
                        void saveServiceCleaningPlan(db, wsId, user, {
                          ...p,
                          status: 'CUMPLIDO',
                          lastVerifiedDate: todayIso(),
                        })
                          .then(() => onNotify(`Tarea "${p.taskTitle}" marcada como CUMPLIDA.`))
                          .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                      }
                      className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      Cumplido
                    </button>
                  )}
                  <button type="button" onClick={() => openServicePlanForm(p)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                  {roleCaps.canDeleteOperations && (
                    <button
                      type="button"
                      onClick={() => setDeleteTarget({ col: 'service_cleaning_plans', id: p.id, label: `${p.clientName} — ${p.taskTitle}` })}
                      className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* Batch Monthly Cleaning Generator Modal */}
      <ModalDialog open={batchModal} title="Generador de Cronograma Mensual de Líderes" size="lg" onClose={() => setBatchModal(false)}>
        <form onSubmit={runBatchGenerator} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Mes a planificar *">
              <input type="month" required value={bgYearMonth} onChange={(e) => setBgYearMonth(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Líder Responsable *">
              <input required minLength={2} value={bgLeaderName} onChange={(e) => setBgLeaderName(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Frecuencia Visita">
              <select value={bgFrequency} onChange={(e) => setBgFrequency(e.target.value as CleaningScheduleItem['frequency'])} className={inputCls}>
                <option value="DIARIA">Diaria</option>
                <option value="INTERDIARIA">Interdiaria</option>
                <option value="SEMANAL">Semanal</option>
                <option value="QUINCENAL">Quincenal</option>
                <option value="MENSUAL">Mensual</option>
              </select>
            </Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Visitas / Semana"><input type="number" min="1" max="7" value={bgVisitsPerWeek} onChange={(e) => setBgVisitsPerWeek(e.target.value)} className={inputCls} /></Field>
            <Field label="Visitas / Mes"><input type="number" min="1" max="31" value={bgVisitsPerMonth} onChange={(e) => setBgVisitsPerMonth(e.target.value)} className={inputCls} /></Field>
            <Field label="Inicio Turno"><input type="time" value={bgShiftStart} onChange={(e) => setBgShiftStart(e.target.value)} className={inputCls} /></Field>
            <Field label="Fin Turno"><input type="time" value={bgShiftEnd} onChange={(e) => setBgShiftEnd(e.target.value)} className={inputCls} /></Field>
          </div>

          <Field label="Días habilitados de campo">
            <div className="flex flex-wrap gap-1.5">
              {WEEKDAYS.map((d) => {
                const active = bgWeekdays.includes(d.id);
                return (
                  <button
                    key={d.id}
                    type="button"
                    onClick={() => setBgWeekdays((prev) => (prev.includes(d.id) ? prev.filter((x) => x !== d.id) : [...prev, d.id].sort()))}
                    className={`rounded-lg border px-2.5 py-1 text-xs font-bold ${active ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
                  >
                    {d.label}
                  </button>
                );
              })}
            </div>
          </Field>

          <Field label="Actividades a rotar">
            <div className="flex flex-wrap gap-3">
              {[
                { id: 'INSPECCION', label: 'Inspección' },
                { id: 'SEGUIMIENTO', label: 'Seguimiento' },
                { id: 'ENTREGA_PRODUCTOS', label: 'Entrega de Productos' },
              ].map((act) => (
                <label key={act.id} className="flex items-center gap-1.5 font-semibold">
                  <input
                    type="checkbox"
                    checked={bgActivities.includes(act.id)}
                    onChange={(e) =>
                      setBgActivities((prev) => (e.target.checked ? [...prev, act.id] : prev.filter((x) => x !== act.id)))
                    }
                  />
                  {act.label}
                </label>
              ))}
            </div>
          </Field>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Traslado del Líder">
              <select value={bgTransportMode} onChange={(e) => setBgTransportMode(e.target.value as typeof bgTransportMode)} className={inputCls}>
                <option value="TRANSPORTE_PUBLICO">Transporte Público</option>
                <option value="CHOFER_ASIGNADO">Chofer Asignado</option>
              </select>
            </Field>
            {bgTransportMode === 'CHOFER_ASIGNADO' && (
              <Field label="Nombre Chofer"><input value={bgDriverName} onChange={(e) => setBgDriverName(e.target.value)} className={inputCls} /></Field>
            )}
          </div>

          <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 space-y-2">
            <div className="flex flex-wrap gap-4">
              <label className="flex items-center gap-1.5 font-semibold">
                <input type="checkbox" checked={bgIncludeAdmin} onChange={(e) => setBgIncludeAdmin(e.target.checked)} />
                Incluir días Administrativos en oficina principal
              </label>
              <label className="flex items-center gap-1.5 font-semibold">
                <input type="checkbox" checked={bgWorkWeekends} onChange={(e) => setBgWorkWeekends(e.target.checked)} />
                Incluir fines de semana
              </label>
            </div>
            {bgIncludeAdmin && (
              <div className="flex flex-wrap items-center gap-1.5">
                <span className="text-[11px] text-kalpe-inkMuted">Días admin:</span>
                {WEEKDAYS.map((d) => {
                  const active = bgAdminWeekdays.includes(d.id);
                  return (
                    <button
                      key={d.id}
                      type="button"
                      onClick={() => setBgAdminWeekdays((prev) => (prev.includes(d.id) ? prev.filter((x) => x !== d.id) : [...prev, d.id].sort()))}
                      className={`rounded-lg border px-2 py-0.5 text-[10px] font-bold ${active ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
                    >
                      {d.label}
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold text-kalpe-inkMuted">Sedes / Clientes a incluir ({bgClientIds.length}/{clients.length})</span>
              <div className="flex gap-2 text-[11px]">
                <button type="button" onClick={() => setBgClientIds(clients.map((c) => c.id))} className="font-bold text-kalpe-primary hover:underline">Todas</button>
                <button type="button" onClick={() => setBgClientIds([])} className="text-kalpe-inkMuted hover:underline">Ninguna</button>
              </div>
            </div>
            <div className="max-h-36 grid gap-1.5 overflow-y-auto rounded-xl border border-kalpe-border p-2.5 sm:grid-cols-2">
              {clients.map((c) => (
                <label key={c.id} className="flex items-center gap-2 text-[11px]">
                  <input
                    type="checkbox"
                    checked={bgClientIds.includes(c.id)}
                    onChange={(e) => setBgClientIds((prev) => (e.target.checked ? [...prev, c.id] : prev.filter((x) => x !== c.id)))}
                  />
                  <span className="truncate">{c.name}</span>
                </label>
              ))}
            </div>
          </div>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setBatchModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Generando...' : 'Generar Cronograma'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Supervision Modal */}
      <ModalDialog open={supModal} title={editSup ? 'Editar Supervisión' : 'Nueva Supervisión Diaria'} size="lg" onClose={() => setSupModal(false)}>
        <form onSubmit={saveSup} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Sede registrada (autocompleta)">
              <select
                value={suClientId}
                onChange={(e) => {
                  const cl = clients.find((x) => x.id === e.target.value);
                  setSuClientId(e.target.value);
                  if (cl) {
                    setSuClient(cl.name);
                    if (cl.assignedLeaderName) setSuLeader(cl.assignedLeaderName);
                    if (cl.operatorCount) setSuAssigned(String(cl.operatorCount));
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Entrada manual --</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Cliente / Sede *"><input required minLength={2} value={suClient} onChange={(e) => setSuClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder de Operaciones *"><input required minLength={2} value={suLeader} onChange={(e) => setSuLeader(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono líder"><input value={suPhone} onChange={(e) => setSuPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha"><input type="date" value={suDate} onChange={(e) => setSuDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Turno"><input value={suShift} onChange={(e) => setSuShift(e.target.value)} className={inputCls} /></Field>
            <Field label="Operarios asignados"><input type="number" min="0" value={suAssigned} onChange={(e) => setSuAssigned(e.target.value)} className={inputCls} /></Field>
            <Field label="Operarios presentes"><input type="number" min="0" value={suPresent} onChange={(e) => setSuPresent(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Estado del Servicio">
            <select value={suStatus} onChange={(e) => setSuStatus(e.target.value as OperationSupervision['serviceStatus'])} className={inputCls}>
              <option value="CONFORME">Conforme</option>
              <option value="OBSERVACION">Observación</option>
              <option value="NOVEDAD_CRITICA">Novedad Crítica</option>
            </select>
          </Field>
          <Field label="Resumen Checklist / Calidad"><input value={suChecklist} onChange={(e) => setSuChecklist(e.target.value)} className={inputCls} /></Field>
          <Field label="Incidencias / Novedades"><textarea rows={2} value={suIncidents} onChange={(e) => setSuIncidents(e.target.value)} className={inputCls} /></Field>
          <Field label="Acciones Tomadas"><input value={suActions} onChange={(e) => setSuActions(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSupModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Attendance Modal */}
      <ModalDialog open={attModal} title={editAtt ? 'Editar Asistencia' : 'Registrar Entrada / Salida'} size="lg" onClose={() => setAttModal(false)}>
        <form onSubmit={saveAtt} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Trabajador activo (incluye préstamo)">
              <select
                value={atWorkerId}
                onChange={(e) => {
                  const w = scopedWorkers.find((x) => x.id === e.target.value);
                  setAtWorkerId(e.target.value);
                  if (w) {
                    setAtWorkerName(w.fullName);
                    setAtWorkerCedula(w.cedula);
                    setAtWorkerCompany(w.companyName);
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Entrada manual --</option>
                {scopedWorkers.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.fullName} ({w.cedula}){w.isLoanedIn ? ` [PRÉSTAMO ${w.loanOriginCompany}]` : ''}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Nombre Trabajador *"><input required minLength={2} value={atWorkerName} onChange={(e) => setAtWorkerName(e.target.value)} className={inputCls} /></Field>
            <Field label="Cédula"><input value={atWorkerCedula} onChange={(e) => setAtWorkerCedula(e.target.value)} className={inputCls} /></Field>
            <Field label="Sede / Cliente *">
              <select
                value={atClientId}
                onChange={(e) => {
                  const cl = clients.find((x) => x.id === e.target.value);
                  setAtClientId(e.target.value);
                  if (cl) {
                    setAtClientName(cl.name);
                    if (cl.assignedLeaderName) setAtLeaderName(cl.assignedLeaderName);
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Manual --</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Nombre Cliente / Sede *"><input required minLength={2} value={atClientName} onChange={(e) => setAtClientName(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder Responsable"><input value={atLeaderName} onChange={(e) => setAtLeaderName(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha"><input type="date" value={atDate} onChange={(e) => setAtDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Estado">
              <select value={atStatus} onChange={(e) => setAtStatus(e.target.value as WorkerAttendanceEntry['status'])} className={inputCls}>
                <option value="PRESENTE">Presente</option>
                <option value="RETARDO">Retardo</option>
                <option value="AUSENTE">Ausente</option>
                <option value="PERMISO">Permiso</option>
                <option value="BACKUP_CUBIERTO">Backup Cubierto</option>
              </select>
            </Field>
            <Field label="Hora Entrada"><input type="time" value={atCheckIn} onChange={(e) => setAtCheckIn(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora Salida"><input type="time" value={atCheckOut} onChange={(e) => setAtCheckOut(e.target.value)} className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2 text-xs font-semibold">
            <input type="checkbox" checked={atIsBackup} onChange={(e) => setAtIsBackup(e.target.checked)} />
            Operario en cobertura de Backup / Suplencia
          </label>
          <Field label="Observaciones"><input value={atNotes} onChange={(e) => setAtNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAttModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Asistencia</button>
          </div>
        </form>
      </ModalDialog>

      {/* Cleaning Schedule Modal */}
      <ModalDialog open={clnModal} title={editCln ? 'Editar Actividad de Cronograma' : 'Nueva Actividad de Cronograma'} size="lg" onClose={() => setClnModal(false)}>
        <form onSubmit={saveCln} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Sede registrada">
              <select
                value={clClientId}
                onChange={(e) => {
                  const cl = clients.find((x) => x.id === e.target.value);
                  setClClientId(e.target.value);
                  if (cl) {
                    setClClient(cl.name);
                    if (cl.assignedLeaderName) setClLeader(cl.assignedLeaderName);
                  }
                }}
                className={inputCls}
              >
                <option value="">-- Entrada manual --</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Cliente / Sede *"><input required minLength={2} value={clClient} onChange={(e) => setClClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Área *"><input required minLength={2} value={clArea} onChange={(e) => setClArea(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder de Operaciones"><input value={clLeader} onChange={(e) => setClLeader(e.target.value)} className={inputCls} /></Field>
            <Field label="Tipo de Actividad">
              <select value={clActivityType} onChange={(e) => setClActivityType(e.target.value as typeof clActivityType)} className={inputCls}>
                <option value="INSPECCION">Inspección</option>
                <option value="SEGUIMIENTO">Seguimiento</option>
                <option value="ENTREGA_PRODUCTOS">Entrega de Productos</option>
                <option value="ADMINISTRATIVO">Administrativo</option>
              </select>
            </Field>
            <Field label="Frecuencia">
              <select value={clFreq} onChange={(e) => setClFreq(e.target.value as CleaningScheduleItem['frequency'])} className={inputCls}>
                <option value="DIARIA">Diaria</option>
                <option value="INTERDIARIA">Interdiaria</option>
                <option value="SEMANAL">Semanal</option>
                <option value="QUINCENAL">Quincenal</option>
                <option value="MENSUAL">Mensual</option>
                <option value="PROFUNDA">Profunda</option>
              </select>
            </Field>
          </div>

          <Field label="Días de visita / ejecución">
            <div className="flex flex-wrap gap-1.5">
              {WEEKDAYS.map((d) => {
                const active = clWeekdays.includes(d.id);
                return (
                  <button
                    key={d.id}
                    type="button"
                    onClick={() =>
                      setClWeekdays((prev) => (prev.includes(d.id) ? prev.filter((x) => x !== d.id) : [...prev, d.id].sort()))
                    }
                    className={`rounded-lg border px-2.5 py-1 text-xs font-bold ${
                      active ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'
                    }`}
                  >
                    {d.label}
                  </button>
                );
              })}
            </div>
          </Field>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Turno"><input value={clShift} onChange={(e) => setClShift(e.target.value)} className={inputCls} /></Field>
            <Field label="Frec. Semanal"><input type="number" min="0" max="7" value={clWeeklyCount} onChange={(e) => setClWeeklyCount(e.target.value)} className={inputCls} /></Field>
            <Field label="Frec. Mensual"><input type="number" min="0" max="31" value={clMonthlyCount} onChange={(e) => setClMonthlyCount(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha Visita"><input type="date" value={clVisitDate} onChange={(e) => setClVisitDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Horario"><input value={clTimeRange} onChange={(e) => setClTimeRange(e.target.value)} className={inputCls} /></Field>
            <Field label="Tránsito (min)"><input type="number" min="0" max="1440" value={clTransitMin} onChange={(e) => setClTransitMin(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cobertura">
              <select value={clCov} onChange={(e) => setClCov(e.target.value as CleaningScheduleItem['coverageStatus'])} className={inputCls}>
                <option value="ASIGNADO">Asignado</option>
                <option value="FALTA_CUBIERTA_BACKUP">Falta cubierta backup</option>
                <option value="FALTA_NO_CUBIERTA">Falta no cubierta</option>
                <option value="VACANTE_CUBIERTA_BACKUP">Vacante cubierta backup</option>
                <option value="VACANTE_NO_CUBIERTA">Vacante no cubierta</option>
              </select>
            </Field>
            <Field label="Operario Backup"><input value={clBackupName} onChange={(e) => setClBackupName(e.target.value)} className={inputCls} /></Field>
            <Field label="Traslado del Líder">
              <select value={clVisitMode} onChange={(e) => setClVisitMode(e.target.value as typeof clVisitMode)} className={inputCls}>
                <option value="TRANSPORTE_PUBLICO">Transporte Público</option>
                <option value="CHOFER_ASIGNADO">Chofer Asignado</option>
              </select>
            </Field>
            {clVisitMode === 'CHOFER_ASIGNADO' && (
              <Field label="Chofer Asignado"><input value={clDriverName} onChange={(e) => setClDriverName(e.target.value)} className={inputCls} /></Field>
            )}
          </div>

          <div className="flex flex-wrap gap-4 text-xs">
            <label className="flex items-center gap-1.5"><input type="checkbox" checked={clWorkWeekends} onChange={(e) => setClWorkWeekends(e.target.checked)} /> Labora fines de semana</label>
            <label className="flex items-center gap-1.5"><input type="checkbox" checked={clWorkHolidays} onChange={(e) => setClWorkHolidays(e.target.checked)} /> Labora feriados</label>
          </div>

          <Field label="Tarea / Descripción *"><input required minLength={2} value={clTask} onChange={(e) => setClTask(e.target.value)} className={inputCls} /></Field>
          <Field label="Operarios asignados (selecciona personal o edita)">
            <div className="space-y-2">
              {scopedWorkers.length > 0 && (
                <div className="flex max-h-28 flex-wrap gap-1.5 overflow-y-auto rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2">
                  {scopedWorkers.slice(0, 60).map((w) => {
                    const selected = clOps
                      .split(',')
                      .map((s) => s.trim().toUpperCase())
                      .includes(w.fullName.toUpperCase());
                    return (
                      <button
                        key={w.id}
                        type="button"
                        onClick={() => toggleWorkerInClOps(w.fullName)}
                        className={`rounded-lg border px-2 py-1 text-[10px] font-bold transition ${
                          selected
                            ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                            : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary'
                        }`}
                      >
                        {selected ? '✓ ' : '+ '}{w.fullName}
                      </button>
                    );
                  })}
                </div>
              )}
              <input value={clOps} onChange={(e) => setClOps(e.target.value)} placeholder="Nombres separados por coma (ej: JUAN PEREZ, MARIA GOMEZ)" className={inputCls} />
            </div>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Estado">
              <select value={clStatus} onChange={(e) => setClStatus(e.target.value as CleaningScheduleItem['status'])} className={inputCls}>
                <option value="PENDIENTE">Pendiente</option>
                <option value="EN_PROCESO">En proceso</option>
                <option value="EJECUTADO">Ejecutado</option>
              </select>
            </Field>
            <Field label="Notas"><input value={clNotes} onChange={(e) => setClNotes(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setClnModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={clearMonthOpen}
        title={`Vaciar ${formatYearMonthLabel(calendarMonth)}`}
        message={`¿Eliminar todas las actividades programadas en el calendario para ${formatYearMonthLabel(calendarMonth)}?`}
        danger
        busy={busy}
        onCancel={() => setClearMonthOpen(false)}
        onConfirm={() => {
          setBusy(true);
          void clearCleaningSchedulesForMonth(db, wsId, schedules, cid, calendarMonth)
            .then((n) => {
              onNotify(`Se vaciaron ${n} actividades de ${formatYearMonthLabel(calendarMonth)}.`);
              setClearMonthOpen(false);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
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
          void (deleteTarget.col === 'service_cleaning_plans'
            ? deleteServiceCleaningPlan(db, wsId, deleteTarget.id)
            : deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id))
            .then(() => {
              onNotify('Registro eliminado.');
              setDeleteTarget(null);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />

      {/* Assign Services to Operations Leaders Modal (Gerencia / Ops Managers) */}
      <ModalDialog open={assignLeadersModal} title="Asignar Servicios a Líderes de Operaciones" size="lg" onClose={() => setAssignLeadersModal(false)}>
        <div className="space-y-3 text-xs">
          <p className="text-kalpe-inkMuted">
            Cada Líder de Operaciones verá <strong>estrictamente sus servicios asignados</strong> en Inspecciones, Entradas/Salidas, Cronograma de Visitas y Cronograma de Limpieza por Servicio.
          </p>
          {allCompanyClients.length === 0 ? (
            <EmptyState title="Sin sedes registradas" subtitle="Crea clientes/sedes en Catálogos para asignarles un líder." />
          ) : (
            <div className="max-h-[60vh] space-y-2 overflow-y-auto pr-1">
              {allCompanyClients.map((cl) => (
                <div key={cl.id} className="flex flex-col justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 sm:flex-row sm:items-center">
                  <div className="min-w-0 flex-1">
                    <div className="truncate font-bold">{cl.name}</div>
                    <div className="truncate text-[11px] text-kalpe-inkMuted">{cl.address || 'Sin dirección'} · Líder actual: {cl.assignedLeaderName || 'Sin asignar'}</div>
                  </div>
                  <select
                    value={cl.assignedLeaderUid || ''}
                    onChange={async (e) => {
                      const uid = e.target.value;
                      const picked = workspaceUsers.find((u) => u.uid === uid);
                      try {
                        await updateClientSite(db, wsId, cl.id, {
                          assignedLeaderUid: uid,
                          assignedLeaderName: picked ? picked.name : cl.assignedLeaderName || '',
                        });
                        onNotify(`Servicio "${cl.name}" asignado a ${picked ? picked.name : 'Sin usuario líder'}.`);
                      } catch (err) {
                        onNotify(formatFirestoreError(err), 'error');
                      }
                    }}
                    className="w-full rounded-xl border border-kalpe-border bg-kalpe-surface px-2.5 py-2 text-xs sm:w-64"
                  >
                    <option value="">— Sin usuario líder asignado —</option>
                    {workspaceUsers.map((u) => (
                      <option key={u.uid} value={u.uid}>
                        {u.name} ({u.title || u.role})
                      </option>
                    ))}
                  </select>
                </div>
              ))}
            </div>
          )}
        </div>
      </ModalDialog>

      {/* Service Cleaning Plan Modal */}
      <ModalDialog open={spModal} title={editSp ? 'Editar Tarea de Limpieza por Servicio' : 'Nueva Tarea de Limpieza por Servicio'} size="lg" onClose={() => setSpModal(false)}>
        <form onSubmit={saveServicePlan} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Servicio / Cliente *">
              <select
                required
                value={spClientId}
                onChange={(e) => {
                  setSpClientId(e.target.value);
                  const found = clients.find((c) => c.id === e.target.value);
                  if (found) setSpClientName(found.name);
                }}
                className={inputCls}
              >
                <option value="">-- Seleccionar sede --</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Área / Zona del Servicio *">
              <input required value={spArea} onChange={(e) => setSpArea(e.target.value)} placeholder="Ej: Baños Piso 1, Comedor, Recepción, Planta" className={inputCls} />
            </Field>
          </div>
          <Field label="Tarea de Limpieza / Mantenimiento *">
            <input required value={spTask} onChange={(e) => setSpTask(e.target.value)} placeholder="Ej: Lavado, desinfección profunda y reposición de insumos sanitarios" className={inputCls} />
          </Field>
          <Field label="Checklist de Verificación (pasos obligatorios)">
            <textarea rows={2} value={spChecklist} onChange={(e) => setSpChecklist(e.target.value)} placeholder="Ej: Barrer, fregar con amonio cuaternario, limpiar vidrios, retirar basura..." className={inputCls} />
          </Field>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Frecuencia">
              <select value={spFreq} onChange={(e) => setSpFreq(e.target.value as ServiceCleaningPlan['frequency'])} className={inputCls}>
                <option value="DIARIA">Diaria</option>
                <option value="INTERDIARIA">Interdiaria</option>
                <option value="SEMANAL">Semanal</option>
                <option value="QUINCENAL">Quincenal</option>
                <option value="MENSUAL">Mensual</option>
                <option value="PROFUNDA">Limpieza Profunda</option>
              </select>
            </Field>
            <Field label="Días">
              <input value={spDays} onChange={(e) => setSpDays(e.target.value)} placeholder="LUN-VIE" className={inputCls} />
            </Field>
            <Field label="Turno">
              <select value={spShift} onChange={(e) => setSpShift(e.target.value)} className={inputCls}>
                <option value="DIURNO">Diurno</option>
                <option value="VESPERTINO">Vespertino</option>
                <option value="NOCTURNO">Nocturno</option>
                <option value="MIXTO">Mixto</option>
              </select>
            </Field>
            <Field label="Estado">
              <select value={spStatus} onChange={(e) => setSpStatus(e.target.value as ServiceCleaningPlan['status'])} className={inputCls}>
                <option value="PENDIENTE">Pendiente</option>
                <option value="EN_PROCESO">En proceso</option>
                <option value="CUMPLIDO">Cumplido</option>
                <option value="OBSERVACION">Observación</option>
              </select>
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Operarios de Limpieza Asignados">
              <input value={spWorkers} onChange={(e) => setSpWorkers(e.target.value)} placeholder="Nombres de los trabajadores asignados" className={inputCls} />
            </Field>
            <Field label="Insumos / Equipos Requeridos">
              <input value={spSupplies} onChange={(e) => setSpSupplies(e.target.value)} placeholder="Ej: Desinfectante, mopa microfibra, guantes nitrilo" className={inputCls} />
            </Field>
          </div>
          {scopedWorkers.length > 0 && (
            <div className="flex flex-wrap gap-1">
              {scopedWorkers.slice(0, 12).map((w) => (
                <button
                  key={w.id}
                  type="button"
                  onClick={() => {
                    const arr = spWorkers.split(',').map((s) => s.trim()).filter(Boolean);
                    if (!arr.includes(w.fullName)) setSpWorkers([...arr, w.fullName].join(', '));
                  }}
                  className="rounded-full border border-kalpe-border px-2 py-0.5 text-[10px] hover:border-kalpe-primary"
                >
                  + {w.fullName}
                </button>
              ))}
            </div>
          )}
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Fecha de Verificación">
              <input type="date" value={spVerifiedDate} onChange={(e) => setSpVerifiedDate(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Notas / Observaciones">
              <input value={spNotes} onChange={(e) => setSpNotes(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSpModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Tarea</button>
          </div>
        </form>
      </ModalDialog>

      {/* Daily Route Map Modal */}
      <ModalDialog open={dailyRouteModal} title={`Ruta Diaria de Visitas — ${selectedCalDay}`} size="xl" onClose={() => setDailyRouteModal(false)}>
        <div className="space-y-3 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
            <div>
              <div className="font-bold">{selectedDayItems.length} visitas programadas · {dailyRoutePoints.length} sedes con coordenadas GPS</div>
              <div className="text-[11px] text-kalpe-inkMuted">Cambia el día en el calendario para inspeccionar la ruta de otra fecha.</div>
            </div>
            {dailyRoutePoints.length > 0 && (
              <button
                type="button"
                onClick={() =>
                  openExternalLink(
                    buildGoogleMapsDirectionsUrl(
                      company?.latitude || 0,
                      company?.longitude || 0,
                      dailyRoutePoints.map((pt) => ({ lat: pt.lat, lng: pt.lng, address: pt.label }))
                    )
                  )
                }
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 font-bold text-kalpe-primaryInk"
              >
                <ExternalLink className="h-3.5 w-3.5" /> Abrir Ruta en Google Maps
              </button>
            )}
          </div>
          {dailyRoutePoints.length > 0 ? (
            <InteractiveRouteWebMap
              originLat={company?.latitude || 0}
              originLng={company?.longitude || 0}
              originLabel={company?.name || 'Base'}
              points={dailyRoutePoints}
              heightClass="h-80"
            />
          ) : (
            <EmptyState title="Sin paradas georreferenciadas para este día" subtitle="Asegúrate de que las sedes programadas tengan su Pin GPS guardado en Catálogos → Clientes / Sedes." />
          )}
        </div>
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        onClose={() => setExportOpen(false)}
        title={
          tab === 'supervision'
            ? 'Supervisión de Líderes'
            : tab === 'attendance'
              ? 'Control de Asistencia'
              : tab === 'cleaning'
                ? 'Cronograma de Visitas de Líderes'
                : 'Cronograma de Limpieza por Servicio'
        }
        subtitle={`Empresa: ${company?.name || ''}`}
        fileBaseName={`operaciones_${tab}_${company?.shortName || 'kalpe'}`}
        company={company}
        headers={
          tab === 'supervision'
            ? ['Fecha', 'Cliente', 'Líder', 'Turno', 'Presentes', 'Asignados', 'Estado', 'Incidencias']
            : tab === 'attendance'
              ? ['Fecha', 'Cédula', 'Trabajador', 'Sede', 'Entrada', 'Salida', 'Backup', 'Estado']
              : tab === 'cleaning'
                ? ['Fecha', 'Cliente', 'Área', 'Actividad', 'Frecuencia', 'Días', 'Líder', 'Operarios', 'Estado']
                : ['Servicio', 'Área', 'Tarea', 'Frecuencia', 'Días', 'Turno', 'Operarios', 'Insumos', 'Estado']
        }
        rows={
          tab === 'supervision'
            ? filteredSup.map((s) => [s.reportDate, s.clientName, s.leaderName, s.shift, s.presentOperators, s.assignedOperators, s.serviceStatus, s.incidents])
            : tab === 'attendance'
              ? filteredAtt.map((a) => [a.attendanceDate, a.workerCedula, a.workerName, a.clientName, a.checkInTime, a.checkOutTime, a.isBackup ? 'SI' : 'NO', a.status])
              : tab === 'cleaning'
                ? filteredCln.map((c) => [c.scheduledVisitDate || '', c.clientName, c.areaName, c.taskDescription, c.frequency, c.dayOfWeek, c.leaderName, c.assignedOperatorNames || '', c.status])
                : filteredServicePlans.map((p) => [p.clientName, p.areaName || p.areaZone || '', p.taskTitle, p.frequency, p.daysOfWeek || '', p.shift, p.assignedWorkerNames || p.assignedOperators || '', p.requiredSupplies || '', p.status])
        }
        multiSheets={[
          { name: 'Supervision', headers: ['Fecha', 'Cliente', 'Líder', 'Turno', 'Presentes', 'Asignados', 'Estado', 'Incidencias'], rows: filteredSup.map((s) => [s.reportDate, s.clientName, s.leaderName, s.shift, s.presentOperators, s.assignedOperators, s.serviceStatus, s.incidents]) },
          { name: 'Asistencia', headers: ['Fecha', 'Cédula', 'Trabajador', 'Sede', 'Entrada', 'Salida', 'Backup', 'Estado'], rows: filteredAtt.map((a) => [a.attendanceDate, a.workerCedula, a.workerName, a.clientName, a.checkInTime, a.checkOutTime, a.isBackup ? 'SI' : 'NO', a.status]) },
          { name: 'VisitasLideres', headers: ['Fecha', 'Cliente', 'Área', 'Actividad', 'Frecuencia', 'Días', 'Líder', 'Operarios', 'Estado'], rows: filteredCln.map((c) => [c.scheduledVisitDate || '', c.clientName, c.areaName, c.taskDescription, c.frequency, c.dayOfWeek, c.leaderName, c.assignedOperatorNames || '', c.status]) },
          { name: 'LimpiezaServicios', headers: ['Servicio', 'Área', 'Tarea', 'Frecuencia', 'Días', 'Turno', 'Operarios', 'Insumos', 'Estado'], rows: filteredServicePlans.map((p) => [p.clientName, p.areaName || p.areaZone || '', p.taskTitle, p.frequency, p.daysOfWeek || '', p.shift, p.assignedWorkerNames || p.assignedOperators || '', p.requiredSupplies || '', p.status]) },
        ]}
      />
    </div>
  );
};
