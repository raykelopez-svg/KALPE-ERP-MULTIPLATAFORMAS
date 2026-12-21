import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CalendarClock,
  ClipboardCheck,
  Download,
  Edit3,
  Plus,
  Printer,
  Trash2,
  UserCheck,
} from 'lucide-react';
import type {
  CleaningScheduleItem,
  ErpRole,
  ErpSnapshot,
  OperationSupervision,
  WorkerAttendanceEntry,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  recordWorkerAttendance,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  getCompanyScopedWorkers,
  normalizeSearch,
  nowTimeHm,
  printOperationsScheduleDocument,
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

export const OperationsModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'supervision' | 'attendance' | 'cleaning'>('supervision');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [dateFilter, setDateFilter] = useState('');
  const [busy, setBusy] = useState(false);

  // Modals
  const [supModal, setSupModal] = useState(false);
  const [editSup, setEditSup] = useState<OperationSupervision | null>(null);
  const [attModal, setAttModal] = useState(false);
  const [editAtt, setEditAtt] = useState<WorkerAttendanceEntry | null>(null);
  const [clnModal, setClnModal] = useState(false);
  const [editCln, setEditCln] = useState<CleaningScheduleItem | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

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

  const clients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid).filter((w) => w.status === 'ACTIVO'),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const supervisions = useMemo(() => snapshot.supervisions.filter((s) => s.companyId === cid), [snapshot.supervisions, cid]);
  const attendance = useMemo(() => snapshot.workerAttendance.filter((a) => a.companyId === cid), [snapshot.workerAttendance, cid]);
  const schedules = useMemo(() => snapshot.cleaningSchedules.filter((s) => s.companyId === cid), [snapshot.cleaningSchedules, cid]);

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

  const filteredCln = useMemo(() => {
    const q = normalizeSearch(search);
    return schedules.filter(
      (s) =>
        (statusFilter === 'TODOS' || s.status === statusFilter) &&
        (!dateFilter || s.scheduledVisitDate === dateFilter) &&
        (!q || normalizeSearch(`${s.clientName} ${s.areaName} ${s.taskDescription} ${s.assignedOperatorNames} ${s.leaderName}`).includes(q))
    );
  }, [schedules, search, statusFilter, dateFilter]);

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
    setClVisitDate(r?.scheduledVisitDate || todayIso());
    setClTimeRange(r?.scheduledTimeRange || '08:00 - 10:00');
    setClTransitMin(String(r?.estimatedTransitMinutes ?? 30));
    setClStatus(r?.status || 'PENDIENTE');
    setClNotes(r?.notes || '');
    setClnModal(true);
  };

  const saveSup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      companyId: cid,
      leaderName: suLeader.trim(),
      leaderPhone: suPhone.trim(),
      clientId: suClientId,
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
      onNotify(err instanceof Error ? err.message : 'Error guardando supervisión', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveAtt = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      companyId: cid,
      workerId: atWorkerId,
      workerCedula: atWorkerCedula.trim().toUpperCase(),
      workerName: atWorkerName.trim().toUpperCase(),
      workerCompanyName: atWorkerCompany.trim() || company?.name || '',
      isBackup: atIsBackup,
      clientId: atClientId,
      clientName: atClientName.trim(),
      leaderName: atLeaderName.trim(),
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
      onNotify(err instanceof Error ? err.message : 'Error registrando asistencia', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveCln = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const dayNames = WEEKDAYS.filter((d) => clWeekdays.includes(d.id)).map((d) => d.label).join('-');
    const payload = {
      companyId: cid,
      clientId: clClientId,
      clientName: clClient.trim(),
      leaderName: clLeader.trim(),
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
      onNotify('Cronograma de limpieza y visita guardado.');
      setClnModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando cronograma', 'error');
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
            {tab === 'supervision' && (
              <button
                type="button"
                onClick={() => printOperationsScheduleDocument(filteredSup, company, snapshot.noteTemplates)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Printer className="h-3.5 w-3.5" /> PDF Cronograma
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                if (tab === 'supervision') {
                  exportRowsToCsv(
                    `supervision_${company?.shortName}.csv`,
                    ['Fecha', 'Cliente', 'Líder', 'Turno', 'Presentes', 'Asignados', 'Estado', 'Incidencias'],
                    filteredSup.map((s) => [s.reportDate, s.clientName, s.leaderName, s.shift, s.presentOperators, s.assignedOperators, s.serviceStatus, s.incidents])
                  );
                } else if (tab === 'attendance') {
                  exportRowsToCsv(
                    `asistencia_${company?.shortName}.csv`,
                    ['Fecha', 'Cédula', 'Trabajador', 'Sede', 'Entrada', 'Salida', 'Backup', 'Estado'],
                    filteredAtt.map((a) => [a.attendanceDate, a.workerCedula, a.workerName, a.clientName, a.checkInTime, a.checkOutTime, a.isBackup ? 'SI' : 'NO', a.status])
                  );
                } else {
                  exportRowsToCsv(
                    `cronograma_limpieza_${company?.shortName}.csv`,
                    ['Cliente', 'Área', 'Actividad', 'Frecuencia', 'Días', 'Líder', 'Cobertura', 'Estado'],
                    filteredCln.map((c) => [c.clientName, c.areaName, c.taskDescription, c.frequency, c.dayOfWeek, c.leaderName, c.coverageStatus, c.status])
                  );
                }
              }}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              onClick={() => {
                if (tab === 'supervision') openSupForm();
                else if (tab === 'attendance') openAttForm();
                else openClnForm();
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> {tab === 'supervision' ? 'Nueva Supervisión' : tab === 'attendance' ? 'Marcar Asistencia' : 'Nueva Actividad'}
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Asistencia Supervisión" value={`${avgAttendance}%`} tone={avgAttendance >= 90 ? 'emerald' : 'amber'} />
        <StatTile label="Registros Asistencia" value={String(attendance.length)} helper={`${attendance.filter((a) => a.isBackup).length} con backup`} />
        <StatTile label="Supervisiones Líderes" value={String(supervisions.length)} tone="primary" />
        <StatTile label="Cronogramas Activos" value={String(schedules.length)} helper={`${schedules.filter((c) => c.coverageStatus !== 'ASIGNADO').length} novedades cobertura`} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => {
          setTab(id as typeof tab);
          setSearch('');
          setStatusFilter('TODOS');
        }}
        tabs={[
          { id: 'supervision', label: 'Supervisión de Líderes', count: supervisions.length, icon: <ClipboardCheck className="h-3.5 w-3.5" /> },
          { id: 'attendance', label: 'Entradas / Salidas (Asistencia)', count: attendance.length, icon: <UserCheck className="h-3.5 w-3.5" /> },
          { id: 'cleaning', label: 'Cronograma de Limpieza', count: schedules.length, icon: <CalendarClock className="h-3.5 w-3.5" /> },
        ]}
      />

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar cliente, líder, trabajador, área, novedad..."
        resultCount={tab === 'supervision' ? filteredSup.length : tab === 'attendance' ? filteredAtt.length : filteredCln.length}
      >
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
                            onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'worker_attendance', a.id, { checkOutTime: nowTimeHm() }).then(() => onNotify('Salida marcada.'))}
                            className="rounded-lg bg-kalpe-emerald px-2 py-1 text-[10px] font-bold text-white"
                          >
                            Salida
                          </button>
                        )}
                        <button type="button" onClick={() => openAttForm(a)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => setDeleteTarget({ col: 'worker_attendance', id: a.id, label: a.workerName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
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
        filteredCln.length === 0 ? (
          <EmptyState title="Sin cronograma de limpieza" subtitle="Programa rutinas, frecuencias semanales/mensuales, cobertura de backup y visitas de líderes." />
        ) : (
          <div className="space-y-2.5">
            {filteredCln.map((c) => (
              <div key={c.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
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
                  {c.status !== 'EJECUTADO' && (
                    <button
                      type="button"
                      onClick={() =>
                        void updateGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', c.id, {
                          status: c.status === 'PENDIENTE' ? 'EN_PROCESO' : 'EJECUTADO',
                        }).then(() => onNotify('Estado actualizado.'))
                      }
                      className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      Avanzar
                    </button>
                  )}
                  <button type="button" onClick={() => openClnForm(c)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'cleaning_schedules', id: c.id, label: c.areaName })} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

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
          <Field label="Operarios asignados"><input value={clOps} onChange={(e) => setClOps(e.target.value)} className={inputCls} /></Field>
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
              onNotify('Registro eliminado.');
              setDeleteTarget(null);
            })
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
