import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { Download, Edit3, Plus, Trash2 } from 'lucide-react';
import type {
  CleaningScheduleItem,
  ErpRole,
  ErpSnapshot,
  OperationSupervision,
  SpecialService,
  SpecialServiceInventoryItem,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatUsd,
  normalizeSearch,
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

export const OperationsModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'supervision' | 'cleaning' | 'special' | 'pool'>('supervision');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  // Modals & edit states
  const [supModal, setSupModal] = useState(false);
  const [editSup, setEditSup] = useState<OperationSupervision | null>(null);
  const [clnModal, setClnModal] = useState(false);
  const [editCln, setEditCln] = useState<CleaningScheduleItem | null>(null);
  const [spcModal, setSpcModal] = useState(false);
  const [editSpc, setEditSpc] = useState<SpecialService | null>(null);
  const [poolModal, setPoolModal] = useState(false);
  const [editPool, setEditPool] = useState<SpecialServiceInventoryItem | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Supervision form
  const [suLeader, setSuLeader] = useState('');
  const [suPhone, setSuPhone] = useState('');
  const [suClient, setSuClient] = useState('');
  const [suDate, setSuDate] = useState(todayIso());
  const [suShift, setSuShift] = useState('DIURNO');
  const [suAssigned, setSuAssigned] = useState('1');
  const [suPresent, setSuPresent] = useState('1');
  const [suStatus, setSuStatus] = useState<OperationSupervision['serviceStatus']>('CONFORME');
  const [suIncidents, setSuIncidents] = useState('');

  // Cleaning form
  const [clClient, setClClient] = useState('');
  const [clLeader, setClLeader] = useState('');
  const [clArea, setClArea] = useState('');
  const [clTask, setClTask] = useState('');
  const [clFreq, setClFreq] = useState<CleaningScheduleItem['frequency']>('DIARIA');
  const [clDay, setClDay] = useState('LUNES');
  const [clShift, setClShift] = useState('DIURNO');
  const [clOps, setClOps] = useState('');
  const [clCov, setClCov] = useState<CleaningScheduleItem['coverageStatus']>('ASIGNADO');
  const [clStatus, setClStatus] = useState<CleaningScheduleItem['status']>('PENDIENTE');
  const [clNotes, setClNotes] = useState('');

  // Special service form
  const [spCode, setSpCode] = useState('');
  const [spClient, setSpClient] = useState('');
  const [spSite, setSpSite] = useState('');
  const [spDesc, setSpDesc] = useState('');
  const [spDate, setSpDate] = useState(todayIso());
  const [spDays, setSpDays] = useState('1');
  const [spSup, setSpSup] = useState('');
  const [spCost, setSpCost] = useState('0');
  const [spBill, setSpBill] = useState('0');
  const [spStatus, setSpStatus] = useState<SpecialService['status']>('PROGRAMADO');
  const [spNotes, setSpNotes] = useState('');

  // Pool form
  const [plCode, setPlCode] = useState('');
  const [plName, setPlName] = useState('');
  const [plCat, setPlCat] = useState('EQUIPO');
  const [plUom, setPlUom] = useState('UND');
  const [plTotal, setPlTotal] = useState('1');
  const [plAvail, setPlAvail] = useState('1');
  const [plVal, setPlVal] = useState('0');
  const [plCond, setPlCond] = useState<SpecialServiceInventoryItem['conditionStatus']>('DISPONIBLE');
  const [plNotes, setPlNotes] = useState('');

  const supervisions = useMemo(() => snapshot.supervisions.filter((s) => s.companyId === cid), [snapshot.supervisions, cid]);
  const schedules = useMemo(() => snapshot.cleaningSchedules.filter((s) => s.companyId === cid), [snapshot.cleaningSchedules, cid]);
  const specials = useMemo(() => snapshot.specialServices.filter((s) => s.companyId === cid), [snapshot.specialServices, cid]);
  const pool = useMemo(() => snapshot.specialServiceInventory.filter((i) => i.companyId === cid), [snapshot.specialServiceInventory, cid]);

  const filteredSup = useMemo(() => {
    const q = normalizeSearch(search);
    return supervisions.filter((s) => (statusFilter === 'TODOS' || s.serviceStatus === statusFilter) && (!q || normalizeSearch(`${s.clientName} ${s.leaderName} ${s.incidents}`).includes(q)));
  }, [supervisions, search, statusFilter]);

  const filteredCln = useMemo(() => {
    const q = normalizeSearch(search);
    return schedules.filter((s) => (statusFilter === 'TODOS' || s.status === statusFilter) && (!q || normalizeSearch(`${s.clientName} ${s.areaName} ${s.taskDescription} ${s.assignedOperatorNames} ${s.leaderName}`).includes(q)));
  }, [schedules, search, statusFilter]);

  const filteredSpc = useMemo(() => {
    const q = normalizeSearch(search);
    return specials.filter((s) => (statusFilter === 'TODOS' || s.status === statusFilter) && (!q || normalizeSearch(`${s.serviceCode} ${s.clientName} ${s.serviceDescription} ${s.siteLocation}`).includes(q)));
  }, [specials, search, statusFilter]);

  const filteredPool = useMemo(() => {
    const q = normalizeSearch(search);
    return pool.filter((i) => (statusFilter === 'TODOS' || i.conditionStatus === statusFilter) && (!q || normalizeSearch(`${i.code} ${i.name} ${i.category}`).includes(q)));
  }, [pool, search, statusFilter]);

  const avgAttendance = useMemo(() => {
    const totalA = supervisions.reduce((s, r) => s + (r.assignedOperators || 0), 0);
    const totalP = supervisions.reduce((s, r) => s + (r.presentOperators || 0), 0);
    return totalA > 0 ? Math.round((totalP / totalA) * 100) : 100;
  }, [supervisions]);

  const openSupForm = (r?: OperationSupervision) => {
    setEditSup(r || null);
    setSuLeader(r?.leaderName || ''); setSuPhone(r?.leaderPhone || ''); setSuClient(r?.clientName || '');
    setSuDate(r?.reportDate || todayIso()); setSuShift(r?.shift || 'DIURNO');
    setSuAssigned(String(r?.assignedOperators ?? 1)); setSuPresent(String(r?.presentOperators ?? 1));
    setSuStatus(r?.serviceStatus || 'CONFORME'); setSuIncidents(r?.incidents || '');
    setSupModal(true);
  };

  const openClnForm = (r?: CleaningScheduleItem) => {
    setEditCln(r || null);
    setClClient(r?.clientName || ''); setClLeader(r?.leaderName || ''); setClArea(r?.areaName || '');
    setClTask(r?.taskDescription || ''); setClFreq(r?.frequency || 'DIARIA'); setClDay(r?.dayOfWeek || 'LUNES');
    setClShift(r?.shift || 'DIURNO'); setClOps(r?.assignedOperatorNames || '');
    setClCov(r?.coverageStatus || 'ASIGNADO'); setClStatus(r?.status || 'PENDIENTE'); setClNotes(r?.notes || '');
    setClnModal(true);
  };

  const openSpcForm = (r?: SpecialService) => {
    setEditSpc(r || null);
    setSpCode(r?.serviceCode || `SE-${String(Date.now()).slice(-4)}`);
    setSpClient(r?.clientName || ''); setSpSite(r?.siteLocation || ''); setSpDesc(r?.serviceDescription || '');
    setSpDate(r?.scheduledDate || todayIso()); setSpDays(String(r?.durationDays ?? 1));
    setSpSup(r?.supervisorName || ''); setSpCost(String(r?.estimatedCostUsd ?? 0));
    setSpBill(String(r?.billedAmountUsd ?? 0)); setSpStatus(r?.status || 'PROGRAMADO'); setSpNotes(r?.notes || '');
    setSpcModal(true);
  };

  const openPoolForm = (r?: SpecialServiceInventoryItem) => {
    setEditPool(r || null);
    setPlCode(r?.code || ''); setPlName(r?.name || ''); setPlCat(r?.category || 'EQUIPO');
    setPlUom(r?.uom || 'UND'); setPlTotal(String(r?.totalQuantity ?? 1)); setPlAvail(String(r?.availableQuantity ?? 1));
    setPlVal(String(r?.unitValueUsd ?? 0)); setPlCond(r?.conditionStatus || 'DISPONIBLE'); setPlNotes(r?.notes || '');
    setPoolModal(true);
  };

  const saveSup = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, leaderName: suLeader, leaderPhone: suPhone, clientId: '', clientName: suClient, reportDate: suDate, shift: suShift, assignedOperators: parseInt(suAssigned, 10) || 0, presentOperators: parseInt(suPresent, 10) || 0, serviceStatus: suStatus, checklistSummary: '', incidents: suIncidents, actionsTaken: '' };
    try {
      if (editSup) await updateGenericWorkspaceRecord(db, wsId, 'operation_supervisions', editSup.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'operation_supervisions', 'supv', payload);
      onNotify('Supervisión guardada.'); setSupModal(false);
    } finally { setBusy(false); }
  };

  const saveCln = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, clientId: '', clientName: clClient, leaderName: clLeader, areaName: clArea, taskDescription: clTask, frequency: clFreq, dayOfWeek: clDay, shift: clShift, assignedOperatorNames: clOps, coverageStatus: clCov, status: clStatus, notes: clNotes };
    try {
      if (editCln) await updateGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', editCln.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', 'cln', payload);
      onNotify('Actividad de cronograma guardada.'); setClnModal(false);
    } finally { setBusy(false); }
  };

  const saveSpc = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, serviceCode: spCode.toUpperCase(), clientName: spClient, siteLocation: spSite, serviceDescription: spDesc, scheduledDate: spDate, durationDays: parseInt(spDays, 10) || 1, supervisorName: spSup, estimatedCostUsd: parseFloat(spCost) || 0, billedAmountUsd: parseFloat(spBill) || 0, status: spStatus, notes: spNotes };
    try {
      if (editSpc) await updateGenericWorkspaceRecord(db, wsId, 'special_services', editSpc.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'special_services', 'spc', payload);
      onNotify('Servicio especial guardado.'); setSpcModal(false);
    } finally { setBusy(false); }
  };

  const savePool = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, code: plCode.toUpperCase(), name: plName, category: plCat, uom: plUom, totalQuantity: parseFloat(plTotal) || 0, availableQuantity: parseFloat(plAvail) || 0, unitValueUsd: parseFloat(plVal) || 0, conditionStatus: plCond, notes: plNotes };
    try {
      if (editPool) await updateGenericWorkspaceRecord(db, wsId, 'special_service_inventory', editPool.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'special_service_inventory', 'spi', payload);
      onNotify('Ítem de pool retornable guardado.'); setPoolModal(false);
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Operaciones, Limpieza y Servicios Especiales"
        subtitle={`Supervisión diaria, cronograma, servicios eventuales y pool retornable para ${company?.name || ''}`}
        actions={
          <>
            <button type="button" onClick={() => exportRowsToCsv(`operaciones_${tab}_${company?.shortName}.csv`, ['ID', 'Detalle'], (tab === 'supervision' ? filteredSup.map((s) => [s.reportDate, `${s.clientName} - ${s.leaderName} (${s.serviceStatus})`]) : tab === 'cleaning' ? filteredCln.map((s) => [s.clientName, `${s.areaName} - ${s.taskDescription} (${s.status})`]) : tab === 'special' ? filteredSpc.map((s) => [s.serviceCode, `${s.clientName} - ${s.status}`]) : filteredPool.map((i) => [i.code, `${i.name} (${i.availableQuantity}/${i.totalQuantity})`])))} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            <button type="button" onClick={() => { if (tab === 'supervision') openSupForm(); else if (tab === 'cleaning') openClnForm(); else if (tab === 'special') openSpcForm(); else openPoolForm(); }} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Nuevo</button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Asistencia Promedio" value={`${avgAttendance}%`} tone={avgAttendance >= 90 ? 'emerald' : 'amber'} />
        <StatTile label="Actividades Limpieza" value={String(schedules.length)} />
        <StatTile label="Servicios Especiales" value={String(specials.length)} tone="primary" />
        <StatTile label="Ítems Pool Retornable" value={String(pool.length)} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
        tabs={[
          { id: 'supervision', label: 'Supervisión Diaria', count: supervisions.length },
          { id: 'cleaning', label: 'Cronograma Limpieza', count: schedules.length },
          { id: 'special', label: 'Servicios Especiales', count: specials.length },
          { id: 'pool', label: 'Pool Retornable', count: pool.length },
        ]}
      />

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar cliente, líder, tarea, código..." resultCount={tab === 'supervision' ? filteredSup.length : tab === 'cleaning' ? filteredCln.length : tab === 'special' ? filteredSpc.length : filteredPool.length}>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          {tab === 'supervision' && <><option value="CONFORME">Conforme</option><option value="OBSERVACION">Observación</option><option value="NOVEDAD_CRITICA">Novedad Crítica</option></>}
          {tab === 'cleaning' && <><option value="PENDIENTE">Pendiente</option><option value="EN_PROCESO">En proceso</option><option value="EJECUTADO">Ejecutado</option></>}
          {tab === 'special' && <><option value="COTIZADO">Cotizado</option><option value="PROGRAMADO">Programado</option><option value="EN_EJECUCION">En ejecución</option><option value="COMPLETADO">Completado</option><option value="FACTURADO">Facturado</option></>}
          {tab === 'pool' && <><option value="DISPONIBLE">Disponible</option><option value="EN_SERVICIO">En servicio</option><option value="EN_REVISION">En revisión</option></>}
        </select>
      </SearchFilterBar>

      {tab === 'supervision' && (
        filteredSup.length === 0 ? <EmptyState title="Sin reportes de supervisión" subtitle="Registra el pase de lista y estado de servicio diario en cada sede." /> : (
          <div className="space-y-2.5">
            {filteredSup.map((s) => (
              <div key={s.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2"><span className="font-mono text-kalpe-inkMuted">{s.reportDate}</span><StatusBadge label={s.serviceStatus} tone={s.serviceStatus === 'CONFORME' ? 'emerald' : s.serviceStatus === 'OBSERVACION' ? 'amber' : 'crimson'} /></div>
                  <div className="mt-1 text-sm font-bold">{s.clientName}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">Líder: {s.leaderName} · Turno {s.shift} · Asistencia: <strong>{s.presentOperators}/{s.assignedOperators}</strong></div>
                  {s.incidents && <div className="mt-1 text-kalpe-amber">Novedad: {s.incidents}</div>}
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

      {tab === 'cleaning' && (
        filteredCln.length === 0 ? <EmptyState title="Sin cronograma de limpieza" subtitle="Programa rutinas diarias, semanales o profundas por sede y área." /> : (
          <div className="space-y-2.5">
            {filteredCln.map((c) => (
              <div key={c.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge label={c.frequency} tone="primary" />
                    <StatusBadge label={c.status} tone={c.status === 'EJECUTADO' ? 'emerald' : c.status === 'EN_PROCESO' ? 'amber' : 'neutral'} />
                    <StatusBadge label={c.coverageStatus} tone={c.coverageStatus === 'ASIGNADO' ? 'emerald' : 'amber'} />
                  </div>
                  <div className="mt-1 text-sm font-bold">{c.clientName} — {c.areaName}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{c.taskDescription} · {c.dayOfWeek} ({c.shift}) · Operarios: {c.assignedOperatorNames || '—'}</div>
                </div>
                <div className="flex items-center gap-1.5">
                  {c.status !== 'EJECUTADO' && (
                    <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'cleaning_schedules', c.id, { status: c.status === 'PENDIENTE' ? 'EN_PROCESO' : 'EJECUTADO' }).then(() => onNotify('Estado actualizado.'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white">Avanzar</button>
                  )}
                  <button type="button" onClick={() => openClnForm(c)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'cleaning_schedules', id: c.id, label: c.areaName })} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'special' && (
        filteredSpc.length === 0 ? <EmptyState title="Sin servicios especiales" subtitle="Registra limpiezas eventuales, costos estimados y facturación." /> : (
          <div className="space-y-2.5">
            {filteredSpc.map((s) => {
              const margin = s.billedAmountUsd - s.estimatedCostUsd;
              return (
                <div key={s.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                  <div>
                    <div className="flex items-center gap-2"><span className="font-mono font-bold text-kalpe-primary">{s.serviceCode}</span><StatusBadge label={s.status} tone={s.status === 'FACTURADO' || s.status === 'COMPLETADO' ? 'emerald' : 'primary'} /></div>
                    <div className="mt-1 text-sm font-bold">{s.clientName} — {s.serviceDescription}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">Fecha: {s.scheduledDate} · Sede: {s.siteLocation || '—'} · Supervisor: {s.supervisorName || '—'}</div>
                  </div>
                  <div className="flex items-center gap-2">
                    <div className="mr-2 text-right font-mono">
                      <div className="font-bold">Fact. {formatUsd(s.billedAmountUsd)}</div>
                      <div className={`text-[10px] ${margin >= 0 ? 'text-kalpe-emerald' : 'text-kalpe-crimson'}`}>Margen {formatUsd(margin)}</div>
                    </div>
                    <button type="button" onClick={() => openSpcForm(s)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                    <button type="button" onClick={() => setDeleteTarget({ col: 'special_services', id: s.id, label: s.serviceCode })} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {tab === 'pool' && (
        filteredPool.length === 0 ? <EmptyState title="Sin pool retornable" subtitle="Controla equipos y utensilios reutilizables para servicios especiales." /> : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredPool.map((i) => (
              <div key={i.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between">
                  <div><div className="font-mono font-bold text-kalpe-primary">{i.code}</div><div className="text-sm font-bold">{i.name}</div></div>
                  <StatusBadge label={i.conditionStatus} tone={i.conditionStatus === 'DISPONIBLE' ? 'emerald' : 'amber'} />
                </div>
                <div className="mt-2 font-mono">Disponible: <strong>{i.availableQuantity}</strong> / {i.totalQuantity} {i.uom}</div>
                <div className="text-[11px] text-kalpe-inkMuted">{i.category} · Valor unit. {formatUsd(i.unitValueUsd)}</div>
                <div className="mt-3 flex justify-end gap-1.5">
                  <button type="button" onClick={() => openPoolForm(i)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'special_service_inventory', id: i.id, label: i.name })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* Modals */}
      <ModalDialog open={supModal} title={editSup ? 'Editar Supervisión' : 'Nueva Supervisión Diaria'} size="md" onClose={() => setSupModal(false)}>
        <form onSubmit={saveSup} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente / Sede *"><input required value={suClient} onChange={(e) => setSuClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder *"><input required value={suLeader} onChange={(e) => setSuLeader(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono líder"><input value={suPhone} onChange={(e) => setSuPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha"><input type="date" value={suDate} onChange={(e) => setSuDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Turno"><input value={suShift} onChange={(e) => setSuShift(e.target.value)} className={inputCls} /></Field>
            <Field label="Estado"><select value={suStatus} onChange={(e) => setSuStatus(e.target.value as OperationSupervision['serviceStatus'])} className={inputCls}><option value="CONFORME">Conforme</option><option value="OBSERVACION">Observación</option><option value="NOVEDAD_CRITICA">Novedad Crítica</option></select></Field>
            <Field label="Operarios asignados"><input type="number" value={suAssigned} onChange={(e) => setSuAssigned(e.target.value)} className={inputCls} /></Field>
            <Field label="Operarios presentes"><input type="number" value={suPresent} onChange={(e) => setSuPresent(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Incidencias / Novedades"><textarea rows={2} value={suIncidents} onChange={(e) => setSuIncidents(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setSupModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={clnModal} title={editCln ? 'Editar Actividad' : 'Nueva Actividad de Limpieza'} size="md" onClose={() => setClnModal(false)}>
        <form onSubmit={saveCln} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente / Sede *"><input required value={clClient} onChange={(e) => setClClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Área *"><input required value={clArea} onChange={(e) => setClArea(e.target.value)} className={inputCls} /></Field>
            <Field label="Líder"><input value={clLeader} onChange={(e) => setClLeader(e.target.value)} className={inputCls} /></Field>
            <Field label="Frecuencia"><select value={clFreq} onChange={(e) => setClFreq(e.target.value as CleaningScheduleItem['frequency'])} className={inputCls}><option value="DIARIA">Diaria</option><option value="INTERDIARIA">Interdiaria</option><option value="SEMANAL">Semanal</option><option value="QUINCENAL">Quincenal</option><option value="MENSUAL">Mensual</option><option value="PROFUNDA">Profunda</option></select></Field>
            <Field label="Día"><input value={clDay} onChange={(e) => setClDay(e.target.value)} className={inputCls} /></Field>
            <Field label="Turno"><input value={clShift} onChange={(e) => setClShift(e.target.value)} className={inputCls} /></Field>
            <Field label="Cobertura"><select value={clCov} onChange={(e) => setClCov(e.target.value as CleaningScheduleItem['coverageStatus'])} className={inputCls}><option value="ASIGNADO">Asignado</option><option value="FALTA_CUBIERTA_BACKUP">Falta cubierta backup</option><option value="FALTA_NO_CUBIERTA">Falta no cubierta</option><option value="VACANTE_CUBIERTA_BACKUP">Vacante cubierta backup</option><option value="VACANTE_NO_CUBIERTA">Vacante no cubierta</option></select></Field>
            <Field label="Estado"><select value={clStatus} onChange={(e) => setClStatus(e.target.value as CleaningScheduleItem['status'])} className={inputCls}><option value="PENDIENTE">Pendiente</option><option value="EN_PROCESO">En proceso</option><option value="EJECUTADO">Ejecutado</option></select></Field>
          </div>
          <Field label="Tarea *"><input required value={clTask} onChange={(e) => setClTask(e.target.value)} className={inputCls} /></Field>
          <Field label="Operarios asignados"><input value={clOps} onChange={(e) => setClOps(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={clNotes} onChange={(e) => setClNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setClnModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={spcModal} title={editSpc ? 'Editar Servicio Especial' : 'Nuevo Servicio Especial'} size="md" onClose={() => setSpcModal(false)}>
        <form onSubmit={saveSpc} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={spCode} onChange={(e) => setSpCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Cliente *"><input required value={spClient} onChange={(e) => setSpClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Ubicación"><input value={spSite} onChange={(e) => setSpSite(e.target.value)} className={inputCls} /></Field>
            <Field label="Supervisor"><input value={spSup} onChange={(e) => setSpSup(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha"><input type="date" value={spDate} onChange={(e) => setSpDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Duración (días)"><input type="number" value={spDays} onChange={(e) => setSpDays(e.target.value)} className={inputCls} /></Field>
            <Field label="Costo estimado USD"><input type="number" step="0.01" value={spCost} onChange={(e) => setSpCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Monto facturado USD"><input type="number" step="0.01" value={spBill} onChange={(e) => setSpBill(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Descripción *"><input required value={spDesc} onChange={(e) => setSpDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Estado"><select value={spStatus} onChange={(e) => setSpStatus(e.target.value as SpecialService['status'])} className={inputCls}><option value="COTIZADO">Cotizado</option><option value="PROGRAMADO">Programado</option><option value="EN_EJECUCION">En ejecución</option><option value="COMPLETADO">Completado</option><option value="FACTURADO">Facturado</option><option value="CANCELADO">Cancelado</option></select></Field>
          <Field label="Notas"><input value={spNotes} onChange={(e) => setSpNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setSpcModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={poolModal} title={editPool ? 'Editar Ítem Pool' : 'Nuevo Ítem Pool Retornable'} size="md" onClose={() => setPoolModal(false)}>
        <form onSubmit={savePool} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={plCode} onChange={(e) => setPlCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={plCat} onChange={(e) => setPlCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Total"><input type="number" step="0.01" value={plTotal} onChange={(e) => setPlTotal(e.target.value)} className={inputCls} /></Field>
            <Field label="Disponible"><input type="number" step="0.01" value={plAvail} onChange={(e) => setPlAvail(e.target.value)} className={inputCls} /></Field>
            <Field label="Valor unit. USD"><input type="number" step="0.01" value={plVal} onChange={(e) => setPlVal(e.target.value)} className={inputCls} /></Field>
            <Field label="Condición"><select value={plCond} onChange={(e) => setPlCond(e.target.value as SpecialServiceInventoryItem['conditionStatus'])} className={inputCls}><option value="DISPONIBLE">Disponible</option><option value="EN_SERVICIO">En servicio</option><option value="EN_REVISION">En revisión</option></select></Field>
          </div>
          <Field label="Nombre *"><input required value={plName} onChange={(e) => setPlName(e.target.value)} className={inputCls} /></Field>
          <Field label="UOM"><input value={plUom} onChange={(e) => setPlUom(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={plNotes} onChange={(e) => setPlNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setPoolModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar registro" message={`¿Eliminar "${deleteTarget?.label || ''}"?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id).then(() => { onNotify('Registro eliminado.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
