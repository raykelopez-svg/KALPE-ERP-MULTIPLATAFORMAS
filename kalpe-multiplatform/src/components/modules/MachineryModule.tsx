import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  ArrowLeftRight,
  Download,
  Edit3,
  Plus,
  Printer,
  Trash2,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  MachineryAsset,
  MaintenanceTask,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  registerMachineryMovement,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatTimestamp,
  normalizeSearch,
  printMachineryMovementDocument,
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

export const MachineryModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'fleet' | 'movements' | 'maintenance'>('fleet');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  const [assetModal, setAssetModal] = useState(false);
  const [editAsset, setEditAsset] = useState<MachineryAsset | null>(null);
  const [moveTarget, setMoveTarget] = useState<MachineryAsset | null>(null);
  const [taskModal, setTaskModal] = useState(false);
  const [editTask, setEditTask] = useState<MaintenanceTask | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Asset form
  const [mCode, setMCode] = useState('');
  const [mPrev, setMPrev] = useState('');
  const [mCat, setMCat] = useState('PULIDORA');
  const [mDesc, setMDesc] = useState('');
  const [mModel, setMModel] = useState('');
  const [mQty, setMQty] = useState('1');
  const [mLoc, setMLoc] = useState('');
  const [mStatus, setMStatus] = useState<MachineryAsset['status']>('OPERATIVA');
  const [mObs, setMObs] = useState('');

  // Movement (TR/RT) form
  const [mvType, setMvType] = useState<'TRASLADO' | 'RETIRO'>('TRASLADO');
  const [mvDest, setMvDest] = useState('');
  const [mvStatus, setMvStatus] = useState<MachineryAsset['status']>('OPERATIVA');
  const [mvTrans, setMvTrans] = useState('');
  const [mvRec, setMvRec] = useState('');
  const [mvReason, setMvReason] = useState('');
  const [mvNotes, setMvNotes] = useState('');

  // Maintenance task form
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

  const fleet = useMemo(() => snapshot.machineryAssets.filter((m) => m.companyId === cid), [snapshot.machineryAssets, cid]);
  const movements = useMemo(() => snapshot.machineryMovements.filter((m) => m.companyId === cid), [snapshot.machineryMovements, cid]);
  const tasks = useMemo(() => snapshot.maintenanceTasks.filter((t) => t.companyId === cid), [snapshot.maintenanceTasks, cid]);

  const filteredFleet = useMemo(() => {
    const q = normalizeSearch(search);
    return fleet.filter((m) => (statusFilter === 'TODOS' || m.status === statusFilter) && (!q || normalizeSearch(`${m.code} ${m.previousCode} ${m.category} ${m.description} ${m.model} ${m.currentLocation}`).includes(q)));
  }, [fleet, search, statusFilter]);

  const filteredMoves = useMemo(() => {
    const q = normalizeSearch(search);
    return movements.filter((m) => (statusFilter === 'TODOS' || m.movementType === statusFilter) && (!q || normalizeSearch(`${m.controlNumber} ${m.assetCode} ${m.assetDescription} ${m.originLocation} ${m.destinationLocation}`).includes(q)));
  }, [movements, search, statusFilter]);

  const filteredTasks = useMemo(() => {
    const q = normalizeSearch(search);
    return tasks.filter((t) => (statusFilter === 'TODOS' || t.status === statusFilter) && (!q || normalizeSearch(`${t.assetCode} ${t.assetDescription} ${t.location} ${t.technicianName}`).includes(q)));
  }, [tasks, search, statusFilter]);

  const stats = useMemo(() => ({
    ok: fleet.filter((m) => m.status === 'OPERATIVA').length,
    repair: fleet.filter((m) => m.status === 'POR_REPARAR').length,
    down: fleet.filter((m) => m.status === 'SIN_REPARACION').length,
    pendingTasks: tasks.filter((t) => t.status === 'PENDIENTE').length,
  }), [fleet, tasks]);

  const openAssetForm = (m?: MachineryAsset) => {
    setEditAsset(m || null);
    setMCode(m?.code || ''); setMPrev(m?.previousCode || ''); setMCat(m?.category || 'PULIDORA');
    setMDesc(m?.description || ''); setMModel(m?.model || ''); setMQty(String(m?.quantity ?? 1));
    setMLoc(m?.currentLocation || ''); setMStatus(m?.status || 'OPERATIVA'); setMObs(m?.observations || '');
    setAssetModal(true);
  };

  const openMoveModal = (m: MachineryAsset) => {
    setMoveTarget(m);
    setMvType('TRASLADO'); setMvDest(''); setMvStatus(m.status);
    setMvTrans(''); setMvRec(''); setMvReason(''); setMvNotes('');
  };

  const openTaskForm = (t?: MaintenanceTask) => {
    setEditTask(t || null);
    setTAssetId(t?.assetId || ''); setTAssetCode(t?.assetCode || ''); setTAssetDesc(t?.assetDescription || '');
    setTLoc(t?.location || ''); setTTech(t?.technicianName || ''); setTFreq(t?.frequency || 'MENSUAL');
    setTShift(t?.shift || 'MAÑANA'); setTDate(t?.scheduledDate || todayIso());
    setTStatus(t?.status || 'PENDIENTE'); setTNotes(t?.notes || '');
    setTaskModal(true);
  };

  const saveAsset = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, code: mCode.toUpperCase(), previousCode: mPrev.toUpperCase(), category: mCat.toUpperCase(), description: mDesc, model: mModel, quantity: parseInt(mQty, 10) || 1, currentLocation: mLoc, status: mStatus, observations: mObs };
    try {
      if (editAsset) await updateGenericWorkspaceRecord(db, wsId, 'machinery_assets', editAsset.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'machinery_assets', 'maq', payload);
      onNotify('Equipo guardado.'); setAssetModal(false);
    } finally { setBusy(false); }
  };

  const submitMove = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !moveTarget) return;
    setBusy(true);
    try {
      const code = await registerMachineryMovement(db, wsId, user, role, company, moveTarget, {
        movementType: mvType, destinationLocation: mvDest, resultingStatus: mvStatus,
        transportName: mvTrans, receiverName: mvRec, reason: mvReason, notes: mvNotes,
      });
      onNotify(`${mvType} ${code} registrado y ubicación actualizada.`);
      setMoveTarget(null);
    } finally { setBusy(false); }
  };

  const saveTask = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = { userId: user.uid, companyId: cid, assetId: tAssetId, assetCode: tAssetCode.toUpperCase(), assetDescription: tAssetDesc, location: tLoc, technicianName: tTech, frequency: tFreq, shift: tShift, scheduledDate: tDate, status: tStatus, notes: tNotes };
    try {
      if (editTask) await updateGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', editTask.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', 'mnt', payload);
      onNotify('Tarea de mantenimiento guardada.'); setTaskModal(false);
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Maquinaria, Traslados (TR/RT) y Mantenimiento"
        subtitle={`Flota técnica y trazabilidad de movimientos para ${company?.name || ''}`}
        actions={
          <>
            <button type="button" onClick={() => exportRowsToCsv(`maquinaria_${company?.shortName}.csv`, ['Código', 'Cod. Ant.', 'Categoría', 'Descripción', 'Ubicación', 'Estado'], filteredFleet.map((m) => [m.code, m.previousCode, m.category, m.description, m.currentLocation, m.status]))} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            <button type="button" onClick={() => (tab === 'maintenance' ? openTaskForm() : openAssetForm())} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
              <Plus className="h-3.5 w-3.5" /> {tab === 'maintenance' ? 'Nueva tarea' : 'Nuevo equipo'}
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

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
        tabs={[
          { id: 'fleet', label: 'Flota Equipos', count: fleet.length },
          { id: 'movements', label: 'Traslados TR / Retiros RT', count: movements.length },
          { id: 'maintenance', label: 'Cronograma Manto.', count: tasks.length },
        ]}
      />

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar código, equipo, sede, técnico..." resultCount={tab === 'fleet' ? filteredFleet.length : tab === 'movements' ? filteredMoves.length : filteredTasks.length}>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Todos</option>
          {tab === 'fleet' && <><option value="OPERATIVA">Operativa</option><option value="POR_REPARAR">Por reparar</option><option value="SIN_REPARACION">Sin reparación</option></>}
          {tab === 'movements' && <><option value="TRASLADO">Traslado (TR)</option><option value="RETIRO">Retiro (RT)</option></>}
          {tab === 'maintenance' && <><option value="PENDIENTE">Pendiente</option><option value="EJECUTADA">Ejecutada</option><option value="REPROGRAMADA">Reprogramada</option><option value="NO_EJECUTADA">No ejecutada</option></>}
        </select>
      </SearchFilterBar>

      {tab === 'fleet' && (
        filteredFleet.length === 0 ? <EmptyState title="Sin equipos" subtitle="Registra maquinaria o ajusta los filtros." /> : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Código</th><th className="px-4 py-3">Equipo</th><th className="px-4 py-3">Ubicación</th><th className="px-4 py-3">Estado</th><th className="px-4 py-3 text-right">Acciones</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredFleet.map((m) => (
                  <tr key={m.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3"><div className="font-mono font-bold text-kalpe-primary">{m.code}</div>{m.previousCode && <div className="font-mono text-[10px] text-kalpe-inkMuted">Ant: {m.previousCode}</div>}</td>
                    <td className="px-4 py-3"><div className="font-semibold">{m.description}</div><div className="text-[10px] text-kalpe-inkMuted">{m.category} {m.model ? `· ${m.model}` : ''}</div></td>
                    <td className="px-4 py-3">{m.currentLocation || '—'}</td>
                    <td className="px-4 py-3"><StatusBadge label={m.status} tone={m.status === 'OPERATIVA' ? 'emerald' : m.status === 'POR_REPARAR' ? 'amber' : 'crimson'} /></td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex justify-end gap-1">
                        <button type="button" onClick={() => openMoveModal(m)} className="rounded-lg border border-kalpe-primary/50 px-2 py-1 text-[10px] font-bold text-kalpe-primary" title="Registrar TR / RT"><ArrowLeftRight className="inline h-3 w-3" /> TR/RT</button>
                        <button type="button" onClick={() => openAssetForm(m)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => setDeleteTarget({ col: 'machinery_assets', id: m.id, label: m.code })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'movements' && (
        filteredMoves.length === 0 ? <EmptyState title="Sin traslados ni retiros" subtitle="Usa el botón TR/RT en Flota Equipos para mover maquinaria con trazabilidad." /> : (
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
                </div>
                <button type="button" onClick={() => printMachineryMovementDocument(mv, company)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-3 py-1.5 text-[11px] font-bold hover:border-kalpe-primary">
                  <Printer className="h-3.5 w-3.5" /> Imprimir PDF
                </button>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'maintenance' && (
        filteredTasks.length === 0 ? <EmptyState title="Sin cronograma de mantenimiento" subtitle="Programa revisiones preventivas o correctivas para tus equipos." /> : (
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
                  <div className="text-[11px] text-kalpe-inkMuted">Fecha: {t.scheduledDate} · Sede: {t.location || '—'} · Técnico: {t.technicianName || '—'}</div>
                </div>
                <div className="flex items-center gap-1.5">
                  {t.status !== 'EJECUTADA' && (
                    <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'maintenance_tasks', t.id, { status: 'EJECUTADA' }).then(() => onNotify('Mantenimiento marcado ejecutado.'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white">Ejecutar</button>
                  )}
                  <button type="button" onClick={() => openTaskForm(t)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'maintenance_tasks', id: t.id, label: t.assetCode })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* Asset Modal */}
      <ModalDialog open={assetModal} title={editAsset ? `Editar ${editAsset.code}` : 'Nuevo Equipo'} size="md" onClose={() => setAssetModal(false)}>
        <form onSubmit={saveAsset} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={mCode} onChange={(e) => setMCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Código anterior"><input value={mPrev} onChange={(e) => setMPrev(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={mCat} onChange={(e) => setMCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Modelo"><input value={mModel} onChange={(e) => setMModel(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad"><input type="number" value={mQty} onChange={(e) => setMQty(e.target.value)} className={inputCls} /></Field>
            <Field label="Estado"><select value={mStatus} onChange={(e) => setMStatus(e.target.value as MachineryAsset['status'])} className={inputCls}><option value="OPERATIVA">Operativa</option><option value="POR_REPARAR">Por reparar</option><option value="SIN_REPARACION">Sin reparación</option></select></Field>
          </div>
          <Field label="Descripción *"><input required value={mDesc} onChange={(e) => setMDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Ubicación actual"><input value={mLoc} onChange={(e) => setMLoc(e.target.value)} className={inputCls} /></Field>
          <Field label="Observaciones"><input value={mObs} onChange={(e) => setMObs(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setAssetModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      {/* TR/RT Movement Modal */}
      <ModalDialog open={Boolean(moveTarget)} title={`Mover Equipo — ${moveTarget?.code || ''}`} subtitle={`Origen actual: ${moveTarget?.currentLocation || 'Almacén'}`} size="md" onClose={() => setMoveTarget(null)}>
        <form onSubmit={submitMove} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo de nota"><select value={mvType} onChange={(e) => setMvType(e.target.value as 'TRASLADO' | 'RETIRO')} className={inputCls}><option value="TRASLADO">Traslado (TR)</option><option value="RETIRO">Retiro a taller/almacén (RT)</option></select></Field>
            <Field label="Estado resultante"><select value={mvStatus} onChange={(e) => setMvStatus(e.target.value as MachineryAsset['status'])} className={inputCls}><option value="OPERATIVA">Operativa</option><option value="POR_REPARAR">Por reparar</option><option value="SIN_REPARACION">Sin reparación</option></select></Field>
          </div>
          <Field label="Destino *"><input required value={mvDest} onChange={(e) => setMvDest(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Transporte / Chofer"><input value={mvTrans} onChange={(e) => setMvTrans(e.target.value)} className={inputCls} /></Field>
            <Field label="Persona que recibe"><input value={mvRec} onChange={(e) => setMvRec(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Motivo"><input value={mvReason} onChange={(e) => setMvReason(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={mvNotes} onChange={(e) => setMvNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setMoveTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar {mvType}</button></div>
        </form>
      </ModalDialog>

      {/* Maintenance Task Modal */}
      <ModalDialog open={taskModal} title={editTask ? 'Editar Tarea' : 'Nueva Tarea de Mantenimiento'} size="md" onClose={() => setTaskModal(false)}>
        <form onSubmit={saveTask} className="space-y-3">
          <Field label="Seleccionar equipo">
            <select value={tAssetId} onChange={(e) => { setTAssetId(e.target.value); const m = fleet.find((x) => x.id === e.target.value); if (m) { setTAssetCode(m.code); setTAssetDesc(m.description); setTLoc(m.currentLocation); } }} className={inputCls}>
              <option value="">-- Seleccionar o escribir --</option>
              {fleet.map((m) => <option key={m.id} value={m.id}>{m.code} — {m.description}</option>)}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código equipo *"><input required value={tAssetCode} onChange={(e) => setTAssetCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Ubicación"><input value={tLoc} onChange={(e) => setTLoc(e.target.value)} className={inputCls} /></Field>
            <Field label="Técnico"><input value={tTech} onChange={(e) => setTTech(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha programada"><input type="date" value={tDate} onChange={(e) => setTDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Frecuencia"><select value={tFreq} onChange={(e) => setTFreq(e.target.value as MaintenanceTask['frequency'])} className={inputCls}><option value="MENSUAL">Mensual</option><option value="QUINCENAL">Quincenal</option><option value="CORRECTIVO">Correctivo</option></select></Field>
            <Field label="Turno"><select value={tShift} onChange={(e) => setTShift(e.target.value as MaintenanceTask['shift'])} className={inputCls}><option value="MAÑANA">Mañana</option><option value="TARDE">Tarde</option></select></Field>
          </div>
          <Field label="Descripción equipo *"><input required value={tAssetDesc} onChange={(e) => setTAssetDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Estado"><select value={tStatus} onChange={(e) => setTStatus(e.target.value as MaintenanceTask['status'])} className={inputCls}><option value="PENDIENTE">Pendiente</option><option value="EJECUTADA">Ejecutada</option><option value="REPROGRAMADA">Reprogramada</option><option value="NO_EJECUTADA">No ejecutada</option></select></Field>
          <Field label="Notas"><input value={tNotes} onChange={(e) => setTNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setTaskModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar registro" message={`¿Eliminar "${deleteTarget?.label || ''}"?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id).then(() => { onNotify('Eliminado.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
