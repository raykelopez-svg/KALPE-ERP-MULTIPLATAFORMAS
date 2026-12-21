import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Download,
  Edit3,
  ExternalLink,
  Plus,
  Printer,
  Trash2,
} from 'lucide-react';
import type { ErpRole, ErpSnapshot, TransportTrip } from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatUsd,
  normalizeSearch,
  printTransportSheetDocument,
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
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const FLOW: TransportTrip['status'][] = ['PROGRAMADO', 'EN_RUTA', 'LLEGO', 'RETORNANDO', 'COMPLETADO'];

export const TransportModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<TransportTrip | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<TransportTrip | null>(null);
  const [busy, setBusy] = useState(false);

  const [tripCode, setTripCode] = useState('');
  const [driverName, setDriverName] = useState('');
  const [vehicleName, setVehicleName] = useState('');
  const [vehiclePlate, setVehiclePlate] = useState('');
  const [originName, setOriginName] = useState('Almacén Principal');
  const [destName, setDestName] = useState('');
  const [destAddr, setDestAddr] = useState('');
  const [destMaps, setDestMaps] = useState('');
  const [purpose, setPurpose] = useState('');
  const [tripDate, setTripDate] = useState(todayIso());
  const [depTime, setDepTime] = useState('');
  const [arrTime, setArrTime] = useState('');
  const [retTime, setRetTime] = useState('');
  const [distanceKm, setDistanceKm] = useState('0');
  const [fuelCost, setFuelCost] = useState('0');
  const [tollCost, setTollCost] = useState('0');
  const [status, setStatus] = useState<TransportTrip['status']>('PROGRAMADO');
  const [notes, setNotes] = useState('');

  const trips = useMemo(() => snapshot.transportTrips.filter((t) => t.companyId === cid), [snapshot.transportTrips, cid]);

  const filtered = useMemo(() => {
    const q = normalizeSearch(search);
    return trips.filter((t) => {
      if (statusFilter !== 'TODOS' && t.status !== statusFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${t.tripCode} ${t.driverName} ${t.vehicleName} ${t.vehiclePlate} ${t.destinationName} ${t.purpose}`).includes(q);
    });
  }, [trips, search, statusFilter]);

  const stats = useMemo(() => {
    const active = trips.filter((t) => ['PROGRAMADO', 'EN_RUTA', 'LLEGO', 'RETORNANDO'].includes(t.status)).length;
    const completed = trips.filter((t) => t.status === 'COMPLETADO').length;
    const km = trips.reduce((s, t) => s + (t.distanceKm || 0), 0);
    const costs = trips.reduce((s, t) => s + (t.fuelCostUsd || 0) + (t.tollCostUsd || 0), 0);
    return { active, completed, km, costs };
  }, [trips]);

  const openForm = (t?: TransportTrip) => {
    setEditing(t || null);
    setTripCode(t?.tripCode || `VIAJE-${String(trips.length + 1).padStart(3, '0')}`);
    setDriverName(t?.driverName || ''); setVehicleName(t?.vehicleName || ''); setVehiclePlate(t?.vehiclePlate || '');
    setOriginName(t?.originName || company?.warehouseName || 'Almacén Principal');
    setDestName(t?.destinationName || ''); setDestAddr(t?.destinationAddress || ''); setDestMaps(t?.destinationMapsUrl || '');
    setPurpose(t?.purpose || ''); setTripDate(t?.tripDate || todayIso());
    setDepTime(t?.departureTime || ''); setArrTime(t?.arrivalTime || ''); setRetTime(t?.returnTime || '');
    setDistanceKm(String(t?.distanceKm ?? 0)); setFuelCost(String(t?.fuelCostUsd ?? 0)); setTollCost(String(t?.tollCostUsd ?? 0));
    setStatus(t?.status || 'PROGRAMADO'); setNotes(t?.notes || '');
    setModalOpen(true);
  };

  const saveTrip = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      userId: user.uid,
      companyId: cid,
      tripCode: tripCode.trim().toUpperCase(),
      driverName: driverName.trim(),
      vehicleName: vehicleName.trim(),
      vehiclePlate: vehiclePlate.trim().toUpperCase(),
      originName: originName.trim(),
      originAddress: '',
      originLat: 0,
      originLng: 0,
      destinationName: destName.trim(),
      destinationAddress: destAddr.trim(),
      destinationMapsUrl: destMaps.trim(),
      destinationLat: 0,
      destinationLng: 0,
      purpose: purpose.trim(),
      tripDate,
      departureTime: depTime,
      arrivalTime: arrTime,
      returnTime: retTime,
      distanceKm: parseFloat(distanceKm) || 0,
      fuelCostUsd: parseFloat(fuelCost) || 0,
      tollCostUsd: parseFloat(tollCost) || 0,
      status,
      notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'transport_trips', 'trp', payload);
      onNotify('Viaje guardado.');
      setModalOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando viaje', 'error');
    } finally {
      setBusy(false);
    }
  };

  const advanceStatus = async (t: TransportTrip) => {
    const idx = FLOW.indexOf(t.status);
    if (idx < 0 || idx >= FLOW.length - 1) return;
    const next = FLOW[idx + 1];
    await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', t.id, { status: next });
    onNotify(`${t.tripCode} avanzado a ${next}.`);
  };

  const mapsLink = (t: TransportTrip) =>
    t.destinationMapsUrl ||
    `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${t.destinationName} ${t.destinationAddress}`)}`;

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Transporte, Rutas y Hojas de Ruta"
        subtitle={`Control de flota, costos de combustible/peajes y Google Maps para ${company?.name || ''}`}
        actions={
          <>
            <button type="button" onClick={() => exportRowsToCsv(`transporte_${company?.shortName}.csv`, ['Código', 'Fecha', 'Chofer', 'Vehículo', 'Placa', 'Destino', 'Km', 'Combustible', 'Peajes', 'Estado'], filtered.map((t) => [t.tripCode, t.tripDate || '', t.driverName, t.vehicleName, t.vehiclePlate, t.destinationName, t.distanceKm || 0, t.fuelCostUsd || 0, t.tollCostUsd || 0, t.status]))} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            <button type="button" onClick={() => openForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Programar Viaje</button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Viajes Activos" value={String(stats.active)} tone={stats.active > 0 ? 'primary' : 'default'} />
        <StatTile label="Completados" value={String(stats.completed)} tone="emerald" />
        <StatTile label="Kilometraje Total" value={`${stats.km.toFixed(1)} km`} />
        <StatTile label="Combustible y Peajes" value={formatUsd(stats.costs)} tone="amber" />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar código, chofer, vehículo, placa, destino..." resultCount={filtered.length}>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          <option value="PROGRAMADO">Programado</option>
          <option value="EN_RUTA">En ruta</option>
          <option value="LLEGO">Llegó</option>
          <option value="RETORNANDO">Retornando</option>
          <option value="COMPLETADO">Completado</option>
          <option value="CANCELADO">Cancelado</option>
        </select>
      </SearchFilterBar>

      {filtered.length === 0 ? (
        <EmptyState title="Sin viajes registrados" subtitle="Programa un despacho para controlar ruta, horarios y costos." />
      ) : (
        <div className="space-y-2.5">
          {filtered.map((t) => (
            <div key={t.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
              <div className="min-w-0 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono font-bold text-kalpe-primary">{t.tripCode}</span>
                  <StatusBadge label={t.status} tone={t.status === 'COMPLETADO' ? 'emerald' : t.status === 'CANCELADO' ? 'crimson' : 'primary'} />
                  {t.tripDate && <span className="font-mono text-[10px] text-kalpe-inkMuted">{t.tripDate}</span>}
                </div>
                <div className="text-sm font-bold">{t.destinationName}</div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  Chofer: <strong>{t.driverName}</strong> · {t.vehicleName} ({t.vehiclePlate}) · {t.distanceKm || 0} km · Costo {formatUsd((t.fuelCostUsd || 0) + (t.tollCostUsd || 0))}
                </div>
                {(t.purpose || t.notes) && <div className="text-[11px] text-kalpe-inkMuted">{t.purpose} {t.notes}</div>}
              </div>
              <div className="flex flex-wrap items-center gap-1.5">
                {FLOW.includes(t.status) && t.status !== 'COMPLETADO' && (
                  <button type="button" onClick={() => void advanceStatus(t)} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk">
                    Avanzar estado
                  </button>
                )}
                <a href={mapsLink(t)} target="_blank" rel="noreferrer" className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary">
                  <ExternalLink className="h-3.5 w-3.5" /> Maps
                </a>
                <button type="button" onClick={() => printTransportSheetDocument(t, company)} className="rounded-lg border border-kalpe-border p-1.5" title="Imprimir Hoja de Ruta"><Printer className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => openForm(t)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => setDeleteTarget(t)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={modalOpen} title={editing ? `Editar ${editing.tripCode}` : 'Programar Viaje'} size="lg" onClose={() => setModalOpen(false)}>
        <form onSubmit={saveTrip} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código *"><input required value={tripCode} onChange={(e) => setTripCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha"><input type="date" value={tripDate} onChange={(e) => setTripDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Estado"><select value={status} onChange={(e) => setStatus(e.target.value as TransportTrip['status'])} className={inputCls}><option value="PROGRAMADO">Programado</option><option value="EN_RUTA">En ruta</option><option value="LLEGO">Llegó</option><option value="RETORNANDO">Retornando</option><option value="COMPLETADO">Completado</option><option value="CANCELADO">Cancelado</option></select></Field>
            <Field label="Chofer *"><input required value={driverName} onChange={(e) => setDriverName(e.target.value)} className={inputCls} /></Field>
            <Field label="Vehículo *"><input required value={vehicleName} onChange={(e) => setVehicleName(e.target.value)} className={inputCls} /></Field>
            <Field label="Placa"><input value={vehiclePlate} onChange={(e) => setVehiclePlate(e.target.value)} className={inputCls} /></Field>
            <Field label="Origen"><input value={originName} onChange={(e) => setOriginName(e.target.value)} className={inputCls} /></Field>
            <Field label="Destino *"><input required value={destName} onChange={(e) => setDestName(e.target.value)} className={inputCls} /></Field>
            <Field label="Link Maps"><input value={destMaps} onChange={(e) => setDestMaps(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Dirección destino"><input value={destAddr} onChange={(e) => setDestAddr(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Salida"><input type="time" value={depTime} onChange={(e) => setDepTime(e.target.value)} className={inputCls} /></Field>
            <Field label="Llegada"><input type="time" value={arrTime} onChange={(e) => setArrTime(e.target.value)} className={inputCls} /></Field>
            <Field label="Retorno"><input type="time" value={retTime} onChange={(e) => setRetTime(e.target.value)} className={inputCls} /></Field>
            <Field label="Distancia (km)"><input type="number" step="0.1" value={distanceKm} onChange={(e) => setDistanceKm(e.target.value)} className={inputCls} /></Field>
            <Field label="Combustible USD"><input type="number" step="0.01" value={fuelCost} onChange={(e) => setFuelCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Peajes USD"><input type="number" step="0.01" value={tollCost} onChange={(e) => setTollCost(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Propósito"><input value={purpose} onChange={(e) => setPurpose(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title={`Eliminar ${deleteTarget?.tripCode || ''}`} message="¿Eliminar este viaje?" danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'transport_trips', deleteTarget.id).then(() => { onNotify('Viaje eliminado.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
