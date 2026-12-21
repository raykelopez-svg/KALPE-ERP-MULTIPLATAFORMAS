import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  ArrowLeftRight,
  CalendarDays,
  Download,
  Edit3,
  FileSpreadsheet,
  MapPin,
  Plus,
  Printer,
  QrCode,
  Trash2,
  UserCog,
  Wrench,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  MachineryAsset,
  MachineryTechnician,
  MaintenanceTask,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  registerMachineryMovement,
  saveMachineryTechnician,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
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

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

const SYMBOLS = ['●', '▲', '■', '◆', '★', '✚'];

export const MachineryModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'fleet' | 'schedule' | 'locations' | 'movements'>('fleet');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [monthFilter, setMonthFilter] = useState(todayIso().slice(0, 7));
  const [busy, setBusy] = useState(false);

  const [assetModal, setAssetModal] = useState(false);
  const [editAsset, setEditAsset] = useState<MachineryAsset | null>(null);
  const [moveTarget, setMoveTarget] = useState<MachineryAsset | null>(null);
  const [taskModal, setTaskModal] = useState(false);
  const [editTask, setEditTask] = useState<MaintenanceTask | null>(null);
  const [techModal, setTechModal] = useState(false);
  const [editTech, setEditTech] = useState<MachineryTechnician | null>(null);
  const [qrAsset, setQrAsset] = useState<MachineryAsset | null>(null);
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

  // TR/RT form
  const [mvType, setMvType] = useState<'TRASLADO' | 'RETIRO'>('TRASLADO');
  const [mvDest, setMvDest] = useState('');
  const [mvStatus, setMvStatus] = useState<MachineryAsset['status']>('OPERATIVA');
  const [mvTrans, setMvTrans] = useState('');
  const [mvRec, setMvRec] = useState('');
  const [mvReason, setMvReason] = useState('');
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

  const filteredTasks = useMemo(() => {
    const q = normalizeSearch(search);
    return tasks.filter(
      (t) =>
        (statusFilter === 'TODOS' || t.status === statusFilter) &&
        (!monthFilter || t.scheduledDate.startsWith(monthFilter)) &&
        (!q || normalizeSearch(`${t.assetCode} ${t.assetDescription} ${t.location} ${t.technicianName}`).includes(q))
    );
  }, [tasks, search, statusFilter, monthFilter]);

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
    setMvNotes('');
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
    setTDate(t?.scheduledDate || todayIso());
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

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Maquinaria, Mantenimiento y Traslados TR/RT"
        subtitle={`Flota técnica, cronograma mensual con técnicos, sedes y notas TR/RT de ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button type="button" onClick={() => onOpenImport('MACHINERY')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Excel
              </button>
            )}
            {tab === 'schedule' && (
              <>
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
              onClick={() => exportRowsToCsv(`maquinaria_${company?.shortName}.csv`, ['Código', 'Cod. Ant.', 'Categoría', 'Descripción', 'Ubicación', 'Estado'], filteredFleet.map((m) => [m.code, m.previousCode, m.category, m.description, m.currentLocation, m.status]))}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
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

      {tab !== 'locations' && (
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder="Buscar código, equipo, sede, técnico..."
          resultCount={tab === 'fleet' ? filteredFleet.length : tab === 'schedule' ? filteredTasks.length : filteredMoves.length}
        >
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
        ) : (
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
                {filteredFleet.map((m) => (
                  <tr key={m.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-kalpe-primary">{m.code}</div>
                      {m.previousCode && <div className="font-mono text-[10px] text-kalpe-inkMuted">Ant: {m.previousCode}</div>}
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-semibold">{m.description}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{m.category} {m.model ? `· ${m.model}` : ''}</div>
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
        )
      )}

      {tab === 'schedule' && (
        <div className="space-y-4">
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
            <EmptyState title="Sin visitas programadas" subtitle="Programa mantenimientos preventivos o correctivos para este mes." />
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
          <EmptyState title="Sin ubicaciones" subtitle="Agrega equipos a tu flota para agruparlos por sede." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {locationGroups.map((loc) => (
              <div
                key={loc.location}
                onClick={() => {
                  setSearch(loc.location);
                  setTab('fleet');
                }}
                className="cursor-pointer rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs transition hover:border-kalpe-primary"
              >
                <div className="flex items-center justify-between">
                  <div className="font-bold">{loc.location}</div>
                  <span className="rounded-full bg-kalpe-primary/15 px-2.5 py-0.5 font-mono font-bold text-kalpe-primary">{loc.total} eq.</span>
                </div>
                <div className="mt-2 flex gap-2 text-[11px]">
                  <span className="text-kalpe-emerald">● {loc.ok} Operativas</span>
                  <span className="text-kalpe-amber">● {loc.repair} Reparar</span>
                  <span className="text-kalpe-crimson">● {loc.down} Baja</span>
                </div>
              </div>
            ))}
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
                </div>
                <button type="button" onClick={() => printMachineryMovementDocument(mv, company, snapshot.noteTemplates)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-3 py-1.5 text-[11px] font-bold hover:border-kalpe-primary">
                  <Printer className="h-3.5 w-3.5" /> Imprimir PDF
                </button>
              </div>
            ))}
          </div>
        )
      )}

      {/* Asset Modal */}
      <ModalDialog open={assetModal} title={editAsset ? `Editar ${editAsset.code}` : 'Nuevo Equipo'} size="md" onClose={() => setAssetModal(false)}>
        <form onSubmit={saveAsset} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required minLength={2} value={mCode} onChange={(e) => setMCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Código anterior"><input value={mPrev} onChange={(e) => setMPrev(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={mCat} onChange={(e) => setMCat(e.target.value)} className={inputCls} /></Field>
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
          <Field label="Observaciones"><input value={mObs} onChange={(e) => setMObs(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAssetModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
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
          <Field label="Notas"><input value={mvNotes} onChange={(e) => setMvNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setMoveTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar {mvType}</button>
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
        code={qrAsset ? `MAQ:${qrAsset.code}` : ''}
        title={qrAsset ? `${qrAsset.code} — ${qrAsset.description}` : ''}
        subtitle={qrAsset ? `${qrAsset.category} · Ubicación: ${qrAsset.currentLocation}` : ''}
        onClose={() => setQrAsset(null)}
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
