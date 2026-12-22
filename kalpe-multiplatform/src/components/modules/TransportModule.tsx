import React, { useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Ban,
  Building2,
  CheckCircle2,
  Crosshair,
  Edit3,
  ExternalLink,
  Flag,
  LocateFixed,
  Lock,
  MapPin,
  Navigation,
  Plus,
  Printer,
  Radio,
  Route,
  Search,
  SkipForward,
  Sparkles,
  Trash2,
  Truck,
  Undo2,
  UserCheck,
  Users,
  Wrench,
} from 'lucide-react';
import type { DeliveryNote, ErpRole, ErpSnapshot, TransportRouteStop, TransportTrip } from '../../lib/types';
import {
  advanceTransportTripStatus,
  createTransportTripWithStops,
  deleteGenericWorkspaceRecord,
  updateGenericWorkspaceRecord,
  updateTransportStopStatus,
  updateTransportTripDriverLocation,
} from '../../lib/erpService';
import {
  buildGoogleMapsDirectionsUrl,
  distanceKmHaversine,
  formatUsd,
  getCurrentBrowserPosition,
  makeSafeId,
  normalizeSearch,
  nowTimeHm,
  printTransportSheetDocument,
  resolveGoogleMapsCoordsFromText,
  resolveGoogleMapsLinkAsync,
  showNativeNotification,
  todayIso,
} from '../../lib/formatters';
import { getRoleCapabilities } from '../../lib/permissions';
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
import { InteractiveRouteWebMap, LocationPinPickerModal, type MapMarkerPoint } from '../tools/InteractiveMapComponents';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

type DestinationSourceMode = 'CLIENTE' | 'PROVEEDOR' | 'SERVICIO_ESPECIAL' | 'OTRO';

const STATUS_CHIPS: Array<{ id: TransportTrip['status']; label: string }> = [
  { id: 'PROGRAMADO', label: 'Programado' },
  { id: 'EN_RUTA', label: 'En Ruta' },
  { id: 'LLEGO', label: 'En Destino' },
  { id: 'RETORNANDO', label: 'Retornando' },
  { id: 'COMPLETADO', label: 'Completado' },
  { id: 'CANCELADO', label: 'Cancelado' },
];

const hasRealCoords = (lat?: number, lng?: number) =>
  typeof lat === 'number' &&
  typeof lng === 'number' &&
  Number.isFinite(lat) &&
  Number.isFinite(lng) &&
  (Math.abs(lat) > 0.0001 || Math.abs(lng) > 0.0001);

const occupiesResources = (status: TransportTrip['status']) =>
  status === 'EN_RUTA' || status === 'LLEGO' || status === 'RETORNANDO';

function stopTypeLabel(type?: string): string {
  switch ((type || '').toUpperCase()) {
    case 'PROVEEDOR':
      return 'Proveedor';
    case 'SERVICIO_ESPECIAL':
      return 'Servicio Especial';
    case 'OTRO':
    case 'MANUAL':
      return 'Otro / Manual';
    default:
      return 'Cliente';
  }
}

async function geocodeAddressNominatim(query: string): Promise<{ lat: number; lng: number; displayName: string } | null> {
  const clean = query.trim();
  if (!clean) return null;
  const fullQuery = clean.toLowerCase().includes('venezuela') ? clean : `${clean}, Venezuela`;
  try {
    const res = await fetch(
      `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=ve&q=${encodeURIComponent(fullQuery)}`
    );
    if (!res.ok) return null;
    const rows = (await res.json()) as Array<{ lat?: string; lon?: string; display_name?: string }>;
    const first = rows[0];
    if (!first?.lat || !first?.lon) return null;
    const lat = parseFloat(first.lat);
    const lng = parseFloat(first.lon);
    if (!hasRealCoords(lat, lng)) return null;
    return { lat, lng, displayName: String(first.display_name || clean).slice(0, 220) };
  } catch {
    return null;
  }
}

export const TransportModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('TODOS');
  const [onlyMyTrips, setOnlyMyTrips] = useState(false);
  const [selectedTripId, setSelectedTripId] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [editTrip, setEditTrip] = useState<TransportTrip | null>(null);

  // Reason / action modals (1:1 APK)
  const [cancelTarget, setCancelTarget] = useState<TransportTrip | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [skipTarget, setSkipTarget] = useState<{ trip: TransportTrip; stop: TransportRouteStop } | null>(null);
  const [skipReason, setSkipReason] = useState('');
  const [earlyReturnTarget, setEarlyReturnTarget] = useState<TransportTrip | null>(null);
  const [earlyReturnReason, setEarlyReturnReason] = useState('');
  const [chooseNextStopTrip, setChooseNextStopTrip] = useState<TransportTrip | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<TransportTrip | null>(null);

  const [busy, setBusy] = useState(false);
  const [geocodingBusy, setGeocodingBusy] = useState(false);
  const [liveTripId, setLiveTripId] = useState<string | null>(null);
  const [capturingGps, setCapturingGps] = useState(false);
  const [originGpsBusy, setOriginGpsBusy] = useState(false);
  const [originMode, setOriginMode] = useState<'GPS' | 'COMPANY'>('GPS');
  const [gpsErrorBanner, setGpsErrorBanner] = useState('');
  const [liveGpsBanner, setLiveGpsBanner] = useState<string>('');
  const lastPushRef = useRef<{ lat: number; lng: number; address: string; geoAt: number; syncAt: number }>({
    lat: 0,
    lng: 0,
    address: '',
    geoAt: 0,
    syncAt: 0,
  });

  // Pin picker state
  const [pinTarget, setPinTarget] = useState<{ kind: 'ORIGIN' } | { kind: 'CUSTOM' } | { kind: 'STOP'; stopId: string } | null>(null);

  // Trip form state
  const [tripCodeDraft, setTripCodeDraft] = useState('');
  const [driverName, setDriverName] = useState('');
  const [driverUserId, setDriverUserId] = useState('');
  const [driverWorkerId, setDriverWorkerId] = useState('');
  const [showDriverPicker, setShowDriverPicker] = useState(false);
  const [showAllWorkersInPicker, setShowAllWorkersInPicker] = useState(false);
  const [driverSearch, setDriverSearch] = useState('');
  const [vehicleMode, setVehicleMode] = useState<'FLEET' | 'MANUAL'>('FLEET');
  const [selectedVehicleAssetId, setSelectedVehicleAssetId] = useState('');
  const [vehicleName, setVehicleName] = useState('');
  const [vehiclePlate, setVehiclePlate] = useState('');
  const [resolvingCustomLink, setResolvingCustomLink] = useState(false);
  const [originName, setOriginName] = useState('Mi Ubicación GPS Actual');
  const [originAddress, setOriginAddress] = useState('');
  const [originLat, setOriginLat] = useState(0);
  const [originLng, setOriginLng] = useState(0);
  const [tripDate, setTripDate] = useState(todayIso());
  const [depTime, setDepTime] = useState(nowTimeHm());
  const [odoStart, setOdoStart] = useState('');
  const [odoEnd, setOdoEnd] = useState('');
  const [fuelUsd, setFuelUsd] = useState('0');
  const [tollUsd, setTollUsd] = useState('0');
  const [purpose, setPurpose] = useState('Despacho de materiales y equipos');
  const [notes, setNotes] = useState('');
  const [routeDistanceKm, setRouteDistanceKm] = useState(0);
  const [routeMinutes, setRouteMinutes] = useState(0);

  // 1:1 APK Stop Composer state (Cliente / Proveedor / Servicio Especial / Otros-Mapa)
  const [stopsDraft, setStopsDraft] = useState<TransportRouteStop[]>([]);
  const [destMode, setDestMode] = useState<DestinationSourceMode>('CLIENTE');
  const [stopSearch, setStopSearch] = useState('');
  const [selectedNoteIdForStop, setSelectedNoteIdForStop] = useState('');
  const [customName, setCustomName] = useState('');
  const [customAddr, setCustomAddr] = useState('');
  const [customMapsUrl, setCustomMapsUrl] = useState('');
  const [customLat, setCustomLat] = useState(0);
  const [customLng, setCustomLng] = useState(0);

  const companyTrips = useMemo(() => snapshot.transportTrips.filter((t) => t.companyId === cid), [snapshot.transportTrips, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companySpecialServices = useMemo(
    () => snapshot.specialServices.filter((s) => s.companyId === cid && s.status !== 'CANCELADO'),
    [snapshot.specialServices, cid]
  );
  const companyWorkers = useMemo(
    () => snapshot.workers.filter((w) => w.companyId === cid && w.status === 'ACTIVO'),
    [snapshot.workers, cid]
  );
  const companyVehicles = useMemo(
    () =>
      snapshot.fixedAssets.filter(
        (a) =>
          a.companyId === cid &&
          a.status !== 'DESINCORPORADO' &&
          ((a.category || '').toUpperCase().includes('VEHIC') || Boolean((a.vehiclePlate || '').trim()))
      ),
    [snapshot.fixedAssets, cid]
  );

  const companiesById = useMemo(
    () => new Map(snapshot.companies.map((c) => [c.id, c])),
    [snapshot.companies]
  );

  // Strict cross-company driver & plate busy locks (1:1 APK)
  const busyLocks = useMemo(() => {
    const drivers = new Map<string, string>();
    const plates = new Map<string, string>();
    for (const t of snapshot.transportTrips) {
      if (editTrip && t.id === editTrip.id) continue;
      if (!occupiesResources(t.status)) continue;
      const compLbl = t.companyId === cid ? 'esta empresa' : (companiesById.get(t.companyId)?.shortName || 'otra empresa');
      const dKey = normalizeSearch(t.driverName);
      if (dKey) drivers.set(dKey, `${compLbl} (${t.tripCode})`);
      const pKey = (t.vehiclePlate || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
      if (pKey.length >= 3 && pKey !== 'PORASIGNAR' && pKey !== 'SP') {
        plates.set(pKey, `${compLbl} (${t.tripCode})`);
      }
    }
    return { drivers, plates };
  }, [snapshot.transportTrips, editTrip, cid, companiesById]);

  const busyDriverMsg = driverName.trim().length > 1 ? busyLocks.drivers.get(normalizeSearch(driverName)) || '' : '';
  const normPlate = vehiclePlate.toUpperCase().replace(/[^A-Z0-9]/g, '');
  const busyPlateMsg = normPlate.length >= 3 ? busyLocks.plates.get(normPlate) || '' : '';

  // Available Choferes (native + loaned workers, 1:1 APK)
  const availableDrivers = useMemo(() => {
    const workersById = new Map(snapshot.workers.map((w) => [w.id, w]));
    const native = companyWorkers
      .filter((w) => showAllWorkersInPicker || normalizeSearch(w.role).includes('chofer') || normalizeSearch(w.role).includes('conductor') || normalizeSearch(w.role).includes('transporte'))
      .map((w) => ({
        name: w.fullName,
        workerId: w.id,
        label: `${w.fullName} · ${w.role || 'Chofer'} (${company?.shortName || 'Empresa'})`,
      }));
    const loaned = snapshot.workerLoans
      .filter((l) => {
        if (l.status !== 'ACTIVO' || l.borrowingCompanyId !== cid) return false;
        const wk = workersById.get(l.workerId);
        if (wk && wk.status !== 'ACTIVO') return false;
        const roleTxt = normalizeSearch(l.workerRole || wk?.role || '');
        return showAllWorkersInPicker || roleTxt.includes('chofer') || roleTxt.includes('conductor');
      })
      .map((l) => ({
        name: l.workerName,
        workerId: l.workerId,
        label: `${l.workerName} · Prestado por ${l.hiringCompanyName}`,
      }));

    const seen = new Set<string>();
    const combined: Array<{ name: string; workerId: string; label: string }> = [];
    for (const item of [...native, ...loaned]) {
      const key = normalizeSearch(item.name);
      if (seen.has(key) || busyLocks.drivers.has(key)) continue;
      seen.add(key);
      combined.push(item);
    }
    const q = normalizeSearch(driverSearch);
    return q ? combined.filter((x) => normalizeSearch(x.label).includes(q)) : combined;
  }, [companyWorkers, snapshot.workers, snapshot.workerLoans, cid, company, showAllWorkersInPicker, busyLocks.drivers, driverSearch]);

  const workspaceUsers = useMemo(() => {
    const ws = snapshot.workspace;
    if (ws && ws.memberUids?.length) {
      return ws.memberUids.map((uid) => {
        const name = (ws.memberNames?.[uid] || '').trim() || (ws.memberEmails?.[uid] || '').split('@')[0] || 'Usuario';
        const r = ws.memberRoles?.[uid] || 'MIEMBRO';
        return { uid, name, label: `${name} · ${r}` };
      });
    }
    return [{ uid: user.uid, name: user.displayName || user.email || 'Mi usuario', label: `${user.displayName || 'Mi usuario'} · Tu cuenta` }];
  }, [snapshot.workspace, user]);

  // Outbound delivery notes for 1:1 locking (1:1 APK)
  const outboundNotes = useMemo(() => {
    const lockedByMap = new Map<string, string>();
    for (const t of companyTrips) {
      if (editTrip && t.id === editTrip.id) continue;
      if (t.status === 'PROGRAMADO' || occupiesResources(t.status)) {
        (t.linkedDeliveryNoteIds || []).forEach((id) => lockedByMap.set(id, t.tripCode));
        (t.stops || []).forEach((s) => {
          if (s.linkedDeliveryNoteId && s.status !== 'OMITIDA') lockedByMap.set(s.linkedDeliveryNoteId, t.tripCode);
        });
      }
    }
    return snapshot.deliveryNotes
      .filter((n) => n.companyId === cid && n.status === 'EMITIDA' && n.noteType !== 'RETORNO')
      .map((n) => {
        const externalLockCode =
          lockedByMap.get(n.id) ||
          (n.transportTripId && n.transportTripId !== editTrip?.id && (n.dispatchStatus === 'PROGRAMADA' || n.dispatchStatus === 'EN_RUTA')
            ? n.transportTripCode || 'Otro viaje'
            : '');
        return { note: n, lockedByCode: externalLockCode };
      });
  }, [snapshot.deliveryNotes, companyTrips, cid, editTrip]);

  const availableNotesCount = useMemo(
    () =>
      outboundNotes.filter(
        ({ note, lockedByCode }) => !lockedByCode && note.dispatchStatus !== 'ENTREGADA'
      ).length,
    [outboundNotes]
  );

  // Delivery Notes queued for Transport assignment (marked PROGRAMADA / EN_RUTA / REPROGRAMAR without a trip yet)
  const pendingDispatchQueue = useMemo(
    () =>
      outboundNotes
        .filter(
          ({ note, lockedByCode }) =>
            !lockedByCode &&
            !note.transportTripId &&
            (note.dispatchStatus === 'PROGRAMADA' ||
              note.dispatchStatus === 'EN_RUTA' ||
              note.dispatchStatus === 'REPROGRAMAR')
        )
        .map(({ note }) => note),
    [outboundNotes]
  );

  const [selectedQueueIds, setSelectedQueueIds] = useState<string[]>([]);

  // Filtered destination lists for Stop Composer (1:1 APK)
  const filteredClientsForStop = useMemo(() => {
    const q = normalizeSearch(stopSearch);
    if (!q) return companyClients;
    return companyClients.filter((c) => normalizeSearch(`${c.name} ${c.address} ${c.contactName} ${c.rif}`).includes(q));
  }, [companyClients, stopSearch]);

  const filteredSuppliersForStop = useMemo(() => {
    const q = normalizeSearch(stopSearch);
    if (!q) return snapshot.suppliers;
    return snapshot.suppliers.filter((s) => normalizeSearch(`${s.name} ${s.rif} ${s.address} ${s.corridor}`).includes(q));
  }, [snapshot.suppliers, stopSearch]);

  const filteredSpecialsForStop = useMemo(() => {
    const q = normalizeSearch(stopSearch);
    if (!q) return companySpecialServices;
    return companySpecialServices.filter((s) =>
      normalizeSearch(`${s.serviceCode} ${s.clientName} ${s.siteLocation} ${s.serviceDescription}`).includes(q)
    );
  }, [companySpecialServices, stopSearch]);

  const myTripsCount = useMemo(
    () => companyTrips.filter((t) => t.driverUserId === user.uid).length,
    [companyTrips, user.uid]
  );

  const totalAccumulatedKm = useMemo(
    () => companyTrips.reduce((acc, t) => acc + (Number(t.distanceKm) || 0), 0),
    [companyTrips]
  );

  const filteredTrips = useMemo(() => {
    const q = normalizeSearch(search);
    return companyTrips.filter((t) => {
      if (statusFilter !== 'TODOS' && t.status !== statusFilter) return false;
      if (onlyMyTrips && t.driverUserId !== user.uid) return false;
      if (!q) return true;
      const stopsText = (t.stops || []).map((s) => `${s.destinationName} ${s.address} ${s.linkedDeliveryNoteCode} ${s.destinationType}`).join(' ');
      return normalizeSearch(
        `${t.tripCode} ${t.driverName} ${t.vehicleName} ${t.vehiclePlate} ${t.destinationName} ${t.destinationAddress} ${t.purpose} ${t.linkedDocumentRef || ''} ${stopsText}`
      ).includes(q);
    });
  }, [companyTrips, search, statusFilter, onlyMyTrips, user.uid]);

  const focusedTrip: TransportTrip | null = useMemo(
    () => companyTrips.find((t) => t.id === selectedTripId) || filteredTrips[0] || null,
    [companyTrips, filteredTrips, selectedTripId]
  );

  const reverseGeocodeAddress = async (lat: number, lng: number): Promise<string> => {
    try {
      const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${lat}&lon=${lng}`);
      if (res.ok) {
        const data = await res.json();
        if (data?.display_name) return String(data.display_name).slice(0, 220);
      }
    } catch {
      // Fallback to coordinates label
    }
    return `GPS ${lat.toFixed(5)}, ${lng.toFixed(5)}`;
  };

  const roleCaps = useMemo(
    () => getRoleCapabilities(snapshot.workspace, user.uid, role),
    [snapshot.workspace, user.uid, role]
  );

  const companyFallbackCoords = useMemo(() => {
    const parsed = company?.mapsUrl ? resolveGoogleMapsCoordsFromText(company.mapsUrl) : null;
    const lat = hasRealCoords(company?.latitude, company?.longitude) ? company!.latitude! : parsed?.lat || 0;
    const lng = hasRealCoords(company?.latitude, company?.longitude) ? company!.longitude! : parsed?.lng || 0;
    return hasRealCoords(lat, lng) ? { lat, lng } : undefined;
  }, [company?.latitude, company?.longitude, company?.mapsUrl]);

  const snapOriginToCurrentGps = async (silent = false) => {
    setOriginGpsBusy(true);
    setGpsErrorBanner('');
    try {
      const pos = await getCurrentBrowserPosition(8000, companyFallbackCoords);
      const isApprox = pos.source !== 'GPS';
      const addr = await reverseGeocodeAddress(pos.lat, pos.lng);
      setOriginMode('GPS');
      setOriginLat(pos.lat);
      setOriginLng(pos.lng);
      setOriginAddress(addr);
      setOriginName(isApprox ? 'Ubicación Aproximada (Red/Sede)' : 'Mi Ubicación GPS Actual');
      if (!silent) {
        onNotify(
          isApprox
            ? `Origen fijado por red/sede (PC sin GPS nativo): ${addr}`
            : `Origen fijado en tu ubicación GPS actual: ${addr}`
        );
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Permiso de ubicación GPS denegado o no disponible.';
      setGpsErrorBanner(msg);
      if (!silent) onNotify(msg, 'error');
    } finally {
      setOriginGpsBusy(false);
    }
  };

  const applyCompanyOrigin = () => {
    const parsedCompanyCoords = company?.mapsUrl ? resolveGoogleMapsCoordsFromText(company.mapsUrl) : null;
    const compLat = hasRealCoords(company?.latitude, company?.longitude) ? company!.latitude! : parsedCompanyCoords?.lat || 0;
    const compLng = hasRealCoords(company?.latitude, company?.longitude) ? company!.longitude! : parsedCompanyCoords?.lng || 0;
    setOriginMode('COMPANY');
    setOriginName(company?.warehouseName || company?.shortName || 'Sede de la Empresa');
    setOriginAddress(company?.fiscalAddress || '');
    setOriginLat(compLat);
    setOriginLng(compLng);
    setGpsErrorBanner('');
  };

  const openCreateModal = () => {
    setEditTrip(null);
    setTripCodeDraft(`VIAJE-${String(companyTrips.length + 1).padStart(3, '0')}`);
    setOriginMode('GPS');
    setOriginName('Mi Ubicación GPS Actual');
    setOriginAddress('');
    setOriginLat(0);
    setOriginLng(0);
    setDriverName('');
    setDriverUserId('');
    setDriverWorkerId('');
    setShowDriverPicker(false);
    setDriverSearch('');
    setVehicleMode(companyVehicles.length > 0 ? 'FLEET' : 'MANUAL');
    setSelectedVehicleAssetId('');
    setVehicleName('');
    setVehiclePlate('');
    setTripDate(todayIso());
    setDepTime(nowTimeHm());
    setOdoStart('');
    setOdoEnd('');
    setFuelUsd('0');
    setTollUsd('0');
    setPurpose('Entrega de materiales');
    setNotes('');
    setRouteDistanceKm(0);
    setRouteMinutes(0);
    setStopsDraft([]);
    setDestMode('CLIENTE');
    setStopSearch('');
    setSelectedNoteIdForStop('');
    setCustomName('');
    setCustomAddr('');
    setCustomMapsUrl('');
    setCustomLat(0);
    setCustomLng(0);
    setCreateOpen(true);
    void snapOriginToCurrentGps(true);
  };

  const openCreateFromQueuedNotes = (notesList: DeliveryNote[]) => {
    if (notesList.length === 0) return;
    setEditTrip(null);
    setTripCodeDraft(`VIAJE-${String(companyTrips.length + 1).padStart(3, '0')}`);
    applyCompanyOrigin();
    setDriverName('');
    setDriverUserId('');
    setDriverWorkerId('');
    setShowDriverPicker(false);
    setDriverSearch('');
    setVehicleMode(companyVehicles.length > 0 ? 'FLEET' : 'MANUAL');
    setSelectedVehicleAssetId('');
    setVehicleName('');
    setVehiclePlate('');
    setTripDate(todayIso());
    setDepTime(nowTimeHm());
    setOdoStart('');
    setOdoEnd('');
    setFuelUsd('0');
    setTollUsd('0');
    setPurpose(
      notesList.length === 1
        ? `Despacho Nota ${notesList[0].controlNumber} — ${notesList[0].clientName}`
        : `Despacho consolidado (${notesList.map((n) => n.controlNumber).join(', ')})`
    );
    setNotes(
      notesList
        .map((n) => `${n.controlNumber}: ${n.clientName} (${n.items.length} ítems)`)
        .join(' | ')
        .slice(0, 280)
    );

    const generatedStops: TransportRouteStop[] = notesList.map((n, idx) => {
      const matchedClient = companyClients.find(
        (c) =>
          (n.clientId && c.id === n.clientId) ||
          normalizeSearch(c.name) === normalizeSearch(n.clientName)
      );
      const parsedCoords = matchedClient?.mapsUrl
        ? resolveGoogleMapsCoordsFromText(matchedClient.mapsUrl)
        : null;
      const lat = hasRealCoords(matchedClient?.latitude, matchedClient?.longitude)
        ? matchedClient!.latitude!
        : parsedCoords?.lat || 0;
      const lng = hasRealCoords(matchedClient?.latitude, matchedClient?.longitude)
        ? matchedClient!.longitude!
        : parsedCoords?.lng || 0;
      return {
        stopId: makeSafeId('stp'),
        order: idx + 1,
        destinationType: n.specialServiceId ? 'SERVICIO_ESPECIAL' : 'CLIENTE',
        destinationName: matchedClient?.name || n.clientName,
        address: matchedClient?.address || '',
        mapsUrl: matchedClient?.mapsUrl || '',
        latitude: lat,
        longitude: lng,
        linkedDeliveryNoteId: n.id,
        linkedDeliveryNoteCode: n.controlNumber,
        status: 'PENDIENTE',
        arrivalTime: '',
        skipReason: '',
        notes: n.receiverName ? `Recibe: ${n.receiverName}` : '',
      };
    });

    setStopsDraft(generatedStops);
    setRouteDistanceKm(0);
    setRouteMinutes(0);
    setDestMode('CLIENTE');
    setStopSearch('');
    setSelectedNoteIdForStop('');
    setCustomName('');
    setCustomAddr('');
    setCustomMapsUrl('');
    setCustomLat(0);
    setCustomLng(0);
    setSelectedQueueIds([]);
    setCreateOpen(true);
  };

  const openEditTripModal = (t: TransportTrip) => {
    setEditTrip(t);
    setTripCodeDraft(t.tripCode);
    setDriverName(t.driverName);
    setDriverUserId(t.driverUserId || '');
    setDriverWorkerId(t.driverWorkerId || '');
    setShowDriverPicker(false);
    setDriverSearch('');
    setVehicleName(t.vehicleName);
    setVehiclePlate(t.vehiclePlate);
    setOriginName(t.originName);
    setOriginAddress(t.originAddress);
    setOriginLat(t.originLat);
    setOriginLng(t.originLng);
    setOriginMode(t.originName.toLowerCase().includes('gps') ? 'GPS' : 'COMPANY');
    setTripDate(t.tripDate || todayIso());
    setDepTime(t.departureTime || nowTimeHm());
    setOdoStart(t.odometerStartKm ? String(t.odometerStartKm) : '');
    setOdoEnd(t.odometerEndKm ? String(t.odometerEndKm) : '');
    setFuelUsd(String(t.fuelCostUsd || 0));
    setTollUsd(String(t.tollCostUsd || 0));
    setPurpose(t.purpose || '');
    setNotes(t.notes || '');
    setRouteDistanceKm(t.distanceKm || 0);
    setRouteMinutes(t.estimatedMinutes || 0);
    setDestMode('CLIENTE');
    setStopSearch('');
    setSelectedNoteIdForStop('');
    setCustomName('');
    setCustomAddr('');
    setCustomMapsUrl('');
    setCustomLat(0);
    setCustomLng(0);
    setStopsDraft(
      t.stops && t.stops.length > 0
        ? t.stops
        : [
            {
              stopId: makeSafeId('stp'),
              order: 1,
              destinationType: 'CLIENTE',
              destinationName: t.destinationName,
              address: t.destinationAddress,
              mapsUrl: t.destinationMapsUrl,
              latitude: t.destinationLat,
              longitude: t.destinationLng,
              linkedDeliveryNoteId: '',
              linkedDeliveryNoteCode: t.linkedDocumentRef || '',
              status: 'PENDIENTE',
              arrivalTime: '',
              skipReason: '',
              notes: '',
            },
          ]
    );
    setCreateOpen(true);
  };

  const handleResolveCustomMapsUrl = async (rawUrl: string) => {
    const clean = rawUrl.trim();
    if (!clean) return;
    setResolvingCustomLink(true);
    try {
      const resolved = await resolveGoogleMapsLinkAsync(clean);
      if (resolved && resolved.lat !== null && resolved.lng !== null) {
        setCustomLat(resolved.lat);
        setCustomLng(resolved.lng);
        if (resolved.finalUrl) setCustomMapsUrl(resolved.finalUrl);
        onNotify(`Coordenadas extraídas del enlace (${resolved.lat.toFixed(5)}, ${resolved.lng.toFixed(5)}).`);
      } else {
        if (resolved?.finalUrl) setCustomMapsUrl(resolved.finalUrl);
        onNotify('Enlace guardado. Google Maps lo abrirá directamente, o puedes fijar el Pin en el mapa.', 'success');
      }
    } finally {
      setResolvingCustomLink(false);
    }
  };

  const appendStopToDraft = async (
    type: DestinationSourceMode,
    name: string,
    address: string,
    mapsUrl: string,
    lat: number,
    lng: number
  ) => {
    if (name.trim().length < 2) {
      onNotify('Escribe al menos 2 caracteres para el nombre del destino.', 'error');
      return;
    }
    let effLat = hasRealCoords(lat, lng) ? lat : 0;
    let effLng = hasRealCoords(lat, lng) ? lng : 0;
    let effMapsUrl = mapsUrl.trim();
    if (!hasRealCoords(effLat, effLng) && effMapsUrl) {
      const syncParsed = resolveGoogleMapsCoordsFromText(effMapsUrl);
      if (syncParsed) {
        effLat = syncParsed.lat;
        effLng = syncParsed.lng;
      } else if (/maps\.app\.goo\.gl|goo\.gl\/maps/i.test(effMapsUrl)) {
        const asyncRes = await resolveGoogleMapsLinkAsync(effMapsUrl);
        if (asyncRes && asyncRes.lat !== null && asyncRes.lng !== null) {
          effLat = asyncRes.lat;
          effLng = asyncRes.lng;
          effMapsUrl = asyncRes.finalUrl || effMapsUrl;
        } else if (asyncRes?.finalUrl) {
          effMapsUrl = asyncRes.finalUrl;
        }
      }
    }

    const noteEntry = outboundNotes.find((x) => x.note.id === selectedNoteIdForStop && !x.lockedByCode);
    const alreadyUsed = noteEntry ? stopsDraft.some((s) => s.linkedDeliveryNoteId === noteEntry.note.id) : false;
    const linkedNoteId = noteEntry && !alreadyUsed ? noteEntry.note.id : '';
    const linkedNoteCode = noteEntry && !alreadyUsed ? noteEntry.note.controlNumber : '';

    setStopsDraft((prev) => [
      ...prev,
      {
        stopId: makeSafeId('stp'),
        order: prev.length + 1,
        destinationType: type,
        destinationName: name.trim(),
        address: address.trim(),
        mapsUrl: effMapsUrl,
        latitude: effLat,
        longitude: effLng,
        linkedDeliveryNoteId: linkedNoteId,
        linkedDeliveryNoteCode: linkedNoteCode,
        status: 'PENDIENTE',
        arrivalTime: '',
        skipReason: '',
        notes: '',
      },
    ]);
    setSelectedNoteIdForStop('');
    setCustomName('');
    setCustomAddr('');
    setCustomMapsUrl('');
    setCustomLat(0);
    setCustomLng(0);
  };

  const moveDraftStop = (idx: number, delta: -1 | 1) => {
    const target = idx + delta;
    if (target < 0 || target >= stopsDraft.length) return;
    setStopsDraft((prev) => {
      const copy = [...prev];
      const tmp = copy[target];
      copy[target] = copy[idx];
      copy[idx] = tmp;
      return copy.map((s, i) => ({ ...s, order: i + 1 }));
    });
  };

  const updateDraftStop = (stopId: string, patch: Partial<TransportRouteStop>) => {
    setStopsDraft((prev) => prev.map((s) => (s.stopId === stopId ? { ...s, ...patch } : s)));
  };

  const geocodeDraftMissingStops = async () => {
    const missing = stopsDraft.filter((s) => !hasRealCoords(s.latitude, s.longitude));
    if (missing.length === 0) {
      onNotify('Todas las paradas del borrador ya tienen coordenadas exactas.');
      return;
    }
    setGeocodingBusy(true);
    let located = 0;
    const updated = [...stopsDraft];
    for (let i = 0; i < updated.length; i++) {
      const s = updated[i];
      if (!hasRealCoords(s.latitude, s.longitude)) {
        const res = await geocodeAddressNominatim(s.address || s.destinationName);
        if (res) {
          located += 1;
          updated[i] = {
            ...s,
            latitude: res.lat,
            longitude: res.lng,
            address: s.address || res.displayName,
            mapsUrl: s.mapsUrl || `https://www.google.com/maps/search/?api=1&query=${res.lat},${res.lng}`,
          };
        }
      }
    }
    setStopsDraft(updated);
    setGeocodingBusy(false);
    onNotify(
      located > 0
        ? `Se ubicaron ${located} parada(s) con coordenadas reales.`
        : 'No se hallaron coordenadas automáticas; usa el botón "Pin" para fijarlas manualmente.',
      located > 0 ? 'success' : 'error'
    );
  };

  const geocodeTripMissingStops = async (trip: TransportTrip) => {
    const stops = trip.stops || [];
    const missingCount = stops.filter((s) => !hasRealCoords(s.latitude, s.longitude)).length;
    if (missingCount === 0) {
      onNotify(`Todas las paradas de ${trip.tripCode} ya tienen coordenadas exactas.`);
      return;
    }
    setGeocodingBusy(true);
    let located = 0;
    const updated = [...stops];
    for (let i = 0; i < updated.length; i++) {
      const s = updated[i];
      if (!hasRealCoords(s.latitude, s.longitude)) {
        const res = await geocodeAddressNominatim(s.address || s.destinationName);
        if (res) {
          located += 1;
          updated[i] = {
            ...s,
            latitude: res.lat,
            longitude: res.lng,
            address: s.address || res.displayName,
            mapsUrl: s.mapsUrl || `https://www.google.com/maps/search/?api=1&query=${res.lat},${res.lng}`,
          };
        }
      }
    }
    setGeocodingBusy(false);
    if (located > 0) {
      try {
        const first = updated[0];
        await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', trip.id, {
          stops: updated,
          destinationLat: first?.latitude ?? trip.destinationLat,
          destinationLng: first?.longitude ?? trip.destinationLng,
          destinationAddress: first?.address ?? trip.destinationAddress,
        });
        onNotify(`Se ubicaron ${located} de ${missingCount} parada(s) de ${trip.tripCode}.`);
      } catch (err) {
        onNotify(err instanceof Error ? err.message : 'Error guardando coordenadas', 'error');
      }
    } else {
      onNotify('No se encontraron coordenadas automáticas. Edita el viaje y fija el pin manualmente.', 'error');
    }
  };

  const handleChooseNextActiveStop = async (trip: TransportTrip, chosenStop: TransportRouteStop) => {
    if (!wsId) return;
    setBusy(true);
    try {
      const updatedStops = (trip.stops || []).map((s) => {
        if (s.stopId === chosenStop.stopId) return { ...s, status: 'EN_CURSO' as const };
        if (s.status === 'EN_CURSO') return { ...s, status: 'PENDIENTE' as const };
        return s;
      });
      await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', trip.id, {
        stops: updatedStops,
        activeStopId: chosenStop.stopId,
        status: 'EN_RUTA',
        destinationName: chosenStop.destinationName,
        destinationAddress: chosenStop.address,
        destinationMapsUrl: chosenStop.mapsUrl,
        destinationLat: chosenStop.latitude,
        destinationLng: chosenStop.longitude,
      });
      onNotify(`En ruta hacia Parada #${chosenStop.order}: ${chosenStop.destinationName}`);
      setChooseNextStopTrip(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error cambiando parada activa', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmCancelTrip = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cancelTarget || !wsId || cancelReason.trim().length < 3) return;
    setBusy(true);
    try {
      await advanceTransportTripStatus(db, wsId, user, role, cancelTarget, 'CANCELADO', nowTimeHm(), cancelReason.trim());
      onNotify(`Viaje ${cancelTarget.tripCode} cancelado y notas vinculadas liberadas a REPROGRAMAR.`);
      setCancelTarget(null);
      setCancelReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error cancelando viaje', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmSkipStop = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!skipTarget || !wsId || skipReason.trim().length < 3) return;
    setBusy(true);
    try {
      await updateTransportStopStatus(
        db,
        wsId,
        user,
        role,
        skipTarget.trip,
        skipTarget.stop.stopId,
        'OMITIDA',
        nowTimeHm(),
        skipReason.trim()
      );
      onNotify(`Parada #${skipTarget.stop.order} omitida${skipTarget.stop.linkedDeliveryNoteCode ? ` y nota ${skipTarget.stop.linkedDeliveryNoteCode} liberada` : ''}.`);
      setSkipTarget(null);
      setSkipReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error omitiendo parada', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmEarlyReturn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!earlyReturnTarget || !wsId || earlyReturnReason.trim().length < 3) return;
    setBusy(true);
    try {
      await advanceTransportTripStatus(
        db,
        wsId,
        user,
        role,
        earlyReturnTarget,
        'RETORNANDO',
        nowTimeHm(),
        earlyReturnReason.trim()
      );
      onNotify(`Retorno anticipado iniciado para ${earlyReturnTarget.tripCode}. Paradas pendientes marcadas OMITIDAS.`);
      setEarlyReturnTarget(null);
      setEarlyReturnReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error iniciando retorno anticipado', 'error');
    } finally {
      setBusy(false);
    }
  };

  const draftMarkers: MapMarkerPoint[] = useMemo(
    () =>
      stopsDraft
        .filter((s) => hasRealCoords(s.latitude, s.longitude))
        .map((s, idx) => ({
          id: s.stopId,
          label: s.destinationName || `Parada ${idx + 1}`,
          subLabel: s.linkedDeliveryNoteCode ? `NE: ${s.linkedDeliveryNoteCode}` : s.address,
          lat: s.latitude,
          lng: s.longitude,
          tone: 'pending',
          orderNumber: idx + 1,
        })),
    [stopsDraft]
  );

  const focusedMarkers: MapMarkerPoint[] = useMemo(() => {
    if (!focusedTrip) return [];
    const stops =
      focusedTrip.stops && focusedTrip.stops.length > 0
        ? focusedTrip.stops
        : [
            {
              stopId: 'legacy_1',
              order: 1,
              destinationType: 'CLIENTE',
              destinationName: focusedTrip.destinationName,
              address: focusedTrip.destinationAddress,
              mapsUrl: focusedTrip.destinationMapsUrl,
              latitude: focusedTrip.destinationLat,
              longitude: focusedTrip.destinationLng,
              linkedDeliveryNoteId: '',
              linkedDeliveryNoteCode: focusedTrip.linkedDocumentRef || '',
              status:
                focusedTrip.status === 'COMPLETADO' || focusedTrip.status === 'LLEGO'
                  ? 'LLEGADO'
                  : focusedTrip.status === 'EN_RUTA'
                    ? 'EN_CURSO'
                    : 'PENDIENTE',
              arrivalTime: focusedTrip.arrivalTime,
              skipReason: '',
              notes: '',
            } as TransportRouteStop,
          ];
    return stops
      .filter((s) => hasRealCoords(s.latitude, s.longitude))
      .map((s, idx) => ({
        id: s.stopId,
        label: s.destinationName,
        subLabel: s.linkedDeliveryNoteCode || s.address,
        lat: s.latitude,
        lng: s.longitude,
        tone: s.status === 'LLEGADO' ? 'done' : s.status === 'EN_CURSO' ? 'active' : 'pending',
        orderNumber: s.order || idx + 1,
      }));
  }, [focusedTrip]);

  const buildMapsUrlForTrip = (trip: TransportTrip, nextStopOnly = false): string => {
    const originLatEff = hasRealCoords(trip.driverLat, trip.driverLng)
      ? trip.driverLat!
      : hasRealCoords(trip.originLat, trip.originLng)
        ? trip.originLat
        : 0;
    const originLngEff = hasRealCoords(trip.driverLat, trip.driverLng)
      ? trip.driverLng!
      : hasRealCoords(trip.originLat, trip.originLng)
        ? trip.originLng
        : 0;
    const rawStops =
      trip.stops?.length
        ? trip.stops.filter((s) => s.status !== 'OMITIDA')
        : [
            {
              stopId: 'legacy',
              order: 1,
              destinationType: 'CLIENTE',
              destinationName: trip.destinationName,
              address: trip.destinationAddress,
              mapsUrl: trip.destinationMapsUrl,
              latitude: trip.destinationLat,
              longitude: trip.destinationLng,
              linkedDeliveryNoteId: '',
              linkedDeliveryNoteCode: '',
              status: 'PENDIENTE' as const,
              arrivalTime: '',
              skipReason: '',
              notes: '',
            },
          ];

    const targetList = nextStopOnly
      ? [
          rawStops.find((s) => s.stopId === trip.activeStopId && s.status !== 'LLEGADO' && s.status !== 'OMITIDA') ||
            rawStops.find((s) => s.status !== 'LLEGADO' && s.status !== 'OMITIDA') ||
            rawStops[0],
        ].filter(Boolean)
      : rawStops;

    return buildGoogleMapsDirectionsUrl(
      originLatEff,
      originLngEff,
      targetList.map((s) => {
        const parsed = s.mapsUrl ? resolveGoogleMapsCoordsFromText(s.mapsUrl) : null;
        const lat = hasRealCoords(s.latitude, s.longitude) ? s.latitude : parsed?.lat || 0;
        const lng = hasRealCoords(s.latitude, s.longitude) ? s.longitude : parsed?.lng || 0;
        return { lat, lng, address: s.address || '', name: s.destinationName, mapsUrl: s.mapsUrl || '' };
      })
    );
  };

  const captureSingleGpsForTrip = async (trip: TransportTrip) => {
    setCapturingGps(true);
    try {
      const pos = await getCurrentBrowserPosition(8000, companyFallbackCoords);
      const isApprox = pos.source !== 'GPS';
      const addr = await reverseGeocodeAddress(pos.lat, pos.lng);
      const stamp = `${todayIso()} ${nowTimeHm()}`;
      await updateTransportTripDriverLocation(db, wsId, trip.id, pos.lat, pos.lng, addr, stamp);
      setSelectedTripId(trip.id);
      const gpsMsg = isApprox
        ? `Ubicación aproximada registrada para ${trip.tripCode}: ${addr}`
        : `Ubicación GPS actualizada para ${trip.tripCode}: ${addr}`;
      onNotify(gpsMsg);
      void showNativeNotification('Transporte Kálpe ERP', gpsMsg);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'No se pudo obtener la señal GPS actual.', 'error');
    } finally {
      setCapturingGps(false);
    }
  };

  const toggleLiveGps = (trip: TransportTrip) => {
    if (liveTripId === trip.id) {
      setLiveTripId(null);
      setLiveGpsBanner('');
      onNotify(`GPS en tiempo real detenido para ${trip.tripCode}.`);
      return;
    }
    setSelectedTripId(trip.id);
    setLiveGpsBanner(`Conectando señal de ubicación para ${trip.tripCode}...`);
    setLiveTripId(trip.id);
    onNotify(`Transmitiendo ubicación para ${trip.tripCode}.`);
  };

  useEffect(() => {
    if (!liveTripId || !wsId) return;
    let cancelled = false;
    let watchId: number | null = null;
    let fallbackTimer: ReturnType<typeof setInterval> | null = null;

    const pushCoords = async (lat: number, lng: number, approximate: boolean) => {
      if (cancelled) return;
      const nowMs = Date.now();
      const movedKm =
        lastPushRef.current.syncAt > 0
          ? distanceKmHaversine(lastPushRef.current.lat, lastPushRef.current.lng, lat, lng)
          : 999;
      if (nowMs - lastPushRef.current.syncAt < 6000 && movedKm < 0.015) return;
      let addr = lastPushRef.current.address;
      if (!addr || movedKm >= 0.06 || nowMs - lastPushRef.current.geoAt >= 25000) {
        addr = await reverseGeocodeAddress(lat, lng);
        if (cancelled) return;
        lastPushRef.current.address = addr;
        lastPushRef.current.geoAt = nowMs;
      }
      lastPushRef.current.lat = lat;
      lastPushRef.current.lng = lng;
      lastPushRef.current.syncAt = nowMs;
      const stamp = `${todayIso()} ${nowTimeHm()}`;
      setLiveGpsBanner(
        `${approximate ? 'Ubicación aprox. (Red/Sede)' : 'GPS en vivo'} (${lat.toFixed(5)}, ${lng.toFixed(5)}) · ${addr}`
      );
      try {
        await updateTransportTripDriverLocation(db, wsId, liveTripId, lat, lng, addr, stamp);
      } catch {
        // Retry on next tick
      }
    };

    const startNetworkFallback = () => {
      if (cancelled || fallbackTimer) return;
      const runOnce = async () => {
        try {
          const pos = await getCurrentBrowserPosition(8000, companyFallbackCoords);
          await pushCoords(pos.lat, pos.lng, pos.source !== 'GPS');
        } catch {
          if (!cancelled) {
            setLiveGpsBanner('PC sin sensor GPS activo. Usa "Marcar GPS" o selecciona un punto en el mapa.');
          }
        }
      };
      void runOnce();
      fallbackTimer = setInterval(() => void runOnce(), 30000);
    };

    if (typeof navigator !== 'undefined' && navigator.geolocation) {
      watchId = navigator.geolocation.watchPosition(
        (pos) => {
          const lat = Number(pos.coords.latitude.toFixed(6));
          const lng = Number(pos.coords.longitude.toFixed(6));
          void pushCoords(lat, lng, false);
        },
        () => {
          if (cancelled) return;
          if (watchId !== null && navigator.geolocation) {
            navigator.geolocation.clearWatch(watchId);
            watchId = null;
          }
          startNetworkFallback();
        },
        { enableHighAccuracy: false, timeout: 12000, maximumAge: 10000 }
      );
    } else {
      startNetworkFallback();
    }

    return () => {
      cancelled = true;
      if (watchId !== null && typeof navigator !== 'undefined' && navigator.geolocation) {
        navigator.geolocation.clearWatch(watchId);
      }
      if (fallbackTimer) clearInterval(fallbackTimer);
    };
  }, [liveTripId, wsId, db, companyFallbackCoords]);

  useEffect(() => {
    if (!liveTripId) return;
    const tracked = companyTrips.find((t) => t.id === liveTripId);
    if (!tracked || tracked.status === 'COMPLETADO' || tracked.status === 'CANCELADO') {
      setLiveTripId(null);
      setLiveGpsBanner('');
    }
  }, [companyTrips, liveTripId]);

  const handleSaveTrip = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !company) return;
    if (busyDriverMsg || busyPlateMsg) {
      onNotify('Resuelve el conflicto de chofer o placa antes de guardar.', 'error');
      return;
    }
    const validStops = stopsDraft
      .filter((s) => s.destinationName.trim().length >= 2)
      .map((s, idx) => ({ ...s, order: idx + 1 }));
    if (validStops.length === 0) {
      onNotify('Agrega al menos una parada (Cliente, Proveedor, Servicio Especial u Otro/Manual).', 'error');
      return;
    }
    setBusy(true);
    const parsedOdoStart = Math.max(0, parseFloat(odoStart.replace(',', '.')) || 0);
    const parsedOdoEnd = Math.max(0, parseFloat(odoEnd.replace(',', '.')) || 0);
    try {
      if (editTrip) {
        const firstStop = validStops[0];
        const linkedIds = Array.from(new Set(validStops.map((s) => s.linkedDeliveryNoteId).filter(Boolean)));
        const linkedRefs = validStops.map((s) => s.linkedDeliveryNoteCode).filter(Boolean).join(', ');
        await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', editTrip.id, {
          tripCode: (tripCodeDraft.trim().toUpperCase() || editTrip.tripCode).slice(0, 40),
          driverName: driverName.trim().slice(0, 100),
          driverUserId: driverUserId.trim().slice(0, 128),
          driverWorkerId: driverWorkerId.trim().slice(0, 128),
          vehicleName: vehicleName.trim().slice(0, 100),
          vehiclePlate: vehiclePlate.trim().toUpperCase().slice(0, 40),
          originName: (originName.trim() || 'Ubicación Actual').slice(0, 140),
          originAddress: originAddress.trim().slice(0, 250),
          originLat,
          originLng,
          destinationName: firstStop.destinationName.slice(0, 140),
          destinationAddress: firstStop.address.slice(0, 250),
          destinationMapsUrl: firstStop.mapsUrl,
          destinationLat: firstStop.latitude,
          destinationLng: firstStop.longitude,
          stops: validStops,
          linkedDeliveryNoteIds: linkedIds,
          linkedDocumentRef: linkedRefs,
          purpose: purpose.trim().slice(0, 200),
          tripDate,
          departureTime: depTime,
          distanceKm: routeDistanceKm,
          estimatedMinutes: routeMinutes,
          odometerStartKm: parsedOdoStart,
          odometerEndKm: parsedOdoEnd,
          fuelCostUsd: Math.max(0, parseFloat(fuelUsd) || 0),
          tollCostUsd: Math.max(0, parseFloat(tollUsd) || 0),
          notes: notes.trim().slice(0, 300),
        });
        onNotify(`Viaje ${tripCodeDraft || editTrip.tripCode} actualizado.`);
      } else {
        const code = await createTransportTripWithStops(db, wsId, user, role, company, {
          tripCode: tripCodeDraft,
          driverName,
          driverUserId,
          driverWorkerId,
          vehicleName,
          vehiclePlate,
          originName: originName.trim() || 'Ubicación Actual',
          originAddress,
          originLat,
          originLng,
          stops: validStops,
          purpose,
          tripDate,
          departureTime: depTime,
          distanceKm: routeDistanceKm,
          estimatedMinutes: routeMinutes,
          odometerStartKm: parsedOdoStart,
          odometerEndKm: parsedOdoEnd,
          fuelCostUsd: Math.max(0, parseFloat(fuelUsd) || 0),
          tollCostUsd: Math.max(0, parseFloat(tollUsd) || 0),
          notes,
        });
        onNotify(`Viaje multi-parada ${code} programado (${validStops.length} parada(s)).`);
      }
      setEditTrip(null);
      setCreateOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando viaje', 'error');
    } finally {
      setBusy(false);
    }
  };

  const focusedMissingCoords = (focusedTrip?.stops || []).filter((s) => !hasRealCoords(s.latitude, s.longitude)).length;
  const draftMissingCoords = stopsDraft.filter((s) => !hasRealCoords(s.latitude, s.longitude)).length;

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Transporte, Rutas Multi-Parada y Google Maps"
        subtitle={`Despacho con destinos de Clientes, Proveedores, Servicios Especiales u Otros, GPS en tiempo real, candado 1:1 de Notas de Entrega y choferes exclusivos (${company?.shortName || ''})`}
        actions={
          <button
            type="button"
            data-tour-id="transport_add_trip_fab"
            onClick={openCreateModal}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            <Plus className="h-3.5 w-3.5" /> Programar Ruta Multi-Parada
          </button>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="En Ruta / Activos" value={String(companyTrips.filter((t) => occupiesResources(t.status)).length)} helper={`${companyTrips.filter((t) => t.status === 'PROGRAMADO').length} por salir`} tone="amber" />
        <StatTile label="Distancia Acumulada" value={`${totalAccumulatedKm.toFixed(1)} km`} helper={`${companyTrips.length} viajes totales`} tone="emerald" />
        <StatTile label="Completados" value={String(companyTrips.filter((t) => t.status === 'COMPLETADO').length)} tone="primary" />
        <StatTile label="Notas Listas p/ Despacho" value={String(availableNotesCount)} />
      </div>

      {liveTripId && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-emerald-400/50 bg-emerald-50 px-4 py-2.5 text-xs text-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200">
          <div className="flex items-center gap-2 font-bold">
            <Radio className="h-4 w-4 animate-pulse text-emerald-600 dark:text-emerald-400" />
            <span>{liveGpsBanner || 'Transmitiendo ubicación GPS en tiempo real...'}</span>
          </div>
          <button
            type="button"
            onClick={() => {
              setLiveTripId(null);
              setLiveGpsBanner('');
            }}
            className="rounded-lg border border-emerald-500/40 bg-white px-3 py-1 font-bold text-emerald-800 hover:bg-emerald-100 dark:bg-slate-900 dark:text-emerald-200"
          >
            Detener GPS en Vivo
          </button>
        </div>
      )}

      {/* Pending Dispatch Requests Queue from Delivery Notes (1:1 Mirror with Android APK) */}
      {pendingDispatchQueue.length > 0 && (
        <div className="rounded-2xl border border-kalpe-amber/50 bg-kalpe-amber/10 p-4 shadow-sm">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="text-sm font-extrabold text-kalpe-ink">
                  Solicitudes de Despacho Pendientes ({pendingDispatchQueue.length})
                </h3>
                <StatusBadge label="Notas de Entrega en Cola" tone="amber" />
              </div>
              <p className="text-[11px] text-kalpe-inkMuted">
                Notas marcadas para despacho o ruta desde Almacén. Asígnales un viaje individual o agrupa varias en una sola ruta multi-parada.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {selectedQueueIds.length > 0 && (
                <button
                  type="button"
                  onClick={() => {
                    const batch = pendingDispatchQueue.filter((n) => selectedQueueIds.includes(n.id));
                    openCreateFromQueuedNotes(batch);
                  }}
                  className="rounded-xl bg-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primaryInk shadow-sm"
                >
                  Crear Ruta con Seleccionadas ({selectedQueueIds.length})
                </button>
              )}
              {pendingDispatchQueue.length > 1 && (
                <button
                  type="button"
                  onClick={() => openCreateFromQueuedNotes(pendingDispatchQueue)}
                  className="rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-1.5 text-xs font-bold text-kalpe-primary"
                >
                  Agrupar Todas ({pendingDispatchQueue.length})
                </button>
              )}
            </div>
          </div>

          <div className="grid gap-2 md:grid-cols-2 lg:grid-cols-3">
            {pendingDispatchQueue.map((note) => {
              const checked = selectedQueueIds.includes(note.id);
              return (
                <div
                  key={note.id}
                  className={`flex flex-col justify-between gap-2 rounded-xl border bg-kalpe-surface p-3 text-xs transition ${
                    checked ? 'border-kalpe-primary ring-1 ring-kalpe-primary/30' : 'border-kalpe-border'
                  }`}
                >
                  <div className="flex items-start gap-2">
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={() =>
                        setSelectedQueueIds((prev) =>
                          prev.includes(note.id) ? prev.filter((id) => id !== note.id) : [...prev, note.id]
                        )
                      }
                      className="mt-1 h-4 w-4 accent-kalpe-primary"
                    />
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center justify-between gap-1">
                        <span className="font-mono font-extrabold text-kalpe-primary">{note.controlNumber}</span>
                        <StatusBadge
                          label={note.dispatchStatus === 'EN_RUTA' ? 'Urgente / En Ruta' : note.dispatchStatus || 'PROGRAMADA'}
                          tone={note.dispatchStatus === 'EN_RUTA' ? 'crimson' : 'amber'}
                        />
                      </div>
                      <div className="mt-0.5 truncate font-bold text-kalpe-ink">{note.clientName}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">
                        {note.items.length} ítem(s) · {formatUsd(note.totalUsd)}
                        {note.receiverName ? ` · Recibe: ${note.receiverName}` : ''}
                      </div>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => openCreateFromQueuedNotes([note])}
                    className="w-full rounded-lg bg-kalpe-primary px-3 py-1.5 text-[11px] font-bold text-kalpe-primaryInk hover:opacity-95"
                  >
                    Asignar Ruta
                  </button>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Live Interactive Map View for focused Trip */}
      <div className="grid gap-4 lg:grid-cols-5">
        <div className="lg:col-span-3">
          <InteractiveRouteWebMap
            originLat={focusedTrip?.originLat || company?.latitude || 0}
            originLng={focusedTrip?.originLng || company?.longitude || 0}
            originLabel={focusedTrip?.originName || company?.warehouseName || 'Origen'}
            points={focusedMarkers}
            driverLat={focusedTrip?.driverLat}
            driverLng={focusedTrip?.driverLng}
            heightClass="h-80"
          />
        </div>

        <div className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:col-span-2">
          {focusedTrip ? (
            <div className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <span className="font-mono text-sm font-extrabold text-kalpe-primary">{focusedTrip.tripCode}</span>
                  <div className="font-bold">
                    {focusedTrip.driverName} · {focusedTrip.vehicleName} ({focusedTrip.vehiclePlate || 'Sin placa'})
                  </div>
                </div>
                <StatusBadge
                  label={focusedTrip.status}
                  tone={focusedTrip.status === 'COMPLETADO' ? 'emerald' : focusedTrip.status === 'CANCELADO' ? 'crimson' : 'amber'}
                />
              </div>

              <div className="rounded-xl bg-kalpe-surfaceAlt p-2.5 text-[11px] space-y-0.5">
                <div><strong>Origen:</strong> {focusedTrip.originName} {focusedTrip.originAddress ? `(${focusedTrip.originAddress})` : ''}</div>
                <div><strong>Distancia / Tiempo:</strong> {(focusedTrip.distanceKm || 0).toFixed(1)} km · {focusedTrip.estimatedMinutes || 0} min</div>
                <div>
                  <strong>Odómetro / Costos:</strong>{' '}
                  {(focusedTrip.odometerStartKm || 0) > 0 || (focusedTrip.odometerEndKm || 0) > 0
                    ? `${Math.round(focusedTrip.odometerStartKm || 0)}→${Math.round(focusedTrip.odometerEndKm || 0)} km · `
                    : ''}
                  Comb. {formatUsd(focusedTrip.fuelCostUsd || 0)} · Peajes {formatUsd(focusedTrip.tollCostUsd || 0)}
                </div>
              </div>

              {hasRealCoords(focusedTrip.driverLat, focusedTrip.driverLng) && (
                <div className="flex items-start gap-2 rounded-xl border border-emerald-500/30 bg-emerald-50/70 px-2.5 py-2 text-[11px] text-emerald-950 dark:bg-emerald-950/35 dark:text-emerald-100">
                  <LocateFixed className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-600 dark:text-emerald-400" />
                  <div className="min-w-0">
                    <div className="font-bold">
                      GPS Chofer {liveTripId === focusedTrip.id ? '(EN VIVO)' : ''}
                      {focusedTrip.driverLocationUpdatedAt ? ` · ${focusedTrip.driverLocationUpdatedAt}` : ''}
                    </div>
                    <div className="truncate text-[10px] opacity-90">
                      {focusedTrip.driverLocationAddress || `${focusedTrip.driverLat?.toFixed(5)}, ${focusedTrip.driverLng?.toFixed(5)}`}
                    </div>
                  </div>
                </div>
              )}

              {focusedMissingCoords > 0 && (
                <button
                  type="button"
                  disabled={geocodingBusy}
                  onClick={() => void geocodeTripMissingStops(focusedTrip)}
                  className="flex w-full items-center justify-center gap-1.5 rounded-xl border border-kalpe-amber/60 bg-kalpe-amber/10 px-3 py-1.5 text-[11px] font-bold text-kalpe-amber"
                >
                  <MapPin className="h-3.5 w-3.5" />
                  {geocodingBusy ? 'Ubicando paradas...' : `Ubicar ${focusedMissingCoords} parada(s) sin coordenadas`}
                </button>
              )}

              {/* Stop timeline */}
              <div className="max-h-40 space-y-1.5 overflow-y-auto">
                {(focusedTrip.stops || []).map((st) => (
                  <div key={st.stopId} className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-border px-2.5 py-2">
                    <div className="min-w-0">
                      <div className="truncate font-bold">
                        #{st.order} {st.destinationName}
                      </div>
                      <div className="truncate text-[10px] text-kalpe-inkMuted">
                        [{stopTypeLabel(st.destinationType)}] ·{' '}
                        {st.linkedDeliveryNoteCode ? `Nota: ${st.linkedDeliveryNoteCode} · ` : ''}
                        {st.skipReason ? `Omitida: ${st.skipReason}` : st.address || 'Sin dirección'}
                      </div>
                    </div>
                    <div className="flex shrink-0 items-center gap-1">
                      <StatusBadge label={st.status} tone={st.status === 'LLEGADO' ? 'emerald' : st.status === 'OMITIDA' ? 'crimson' : 'primary'} />
                      {(st.status === 'PENDIENTE' || st.status === 'EN_CURSO') &&
                        focusedTrip.status !== 'CANCELADO' &&
                        focusedTrip.status !== 'COMPLETADO' && (
                          <>
                            <button
                              type="button"
                              onClick={() =>
                                void updateTransportStopStatus(db, wsId, user, role, focusedTrip, st.stopId, 'LLEGADO', nowTimeHm())
                                  .then(() => onNotify(`Parada #${st.order} marcada LLEGADO.`))
                                  .catch((err) => onNotify(err instanceof Error ? err.message : 'Error actualizando parada', 'error'))
                              }
                              className="rounded-lg bg-kalpe-emerald p-1 text-white"
                              title="Marcar Llegado"
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setSkipTarget({ trip: focusedTrip, stop: st });
                                setSkipReason('');
                              }}
                              className="rounded-lg bg-kalpe-amber p-1 text-white"
                              title="Omitir / Reprogramar con motivo"
                            >
                              <SkipForward className="h-3.5 w-3.5" />
                            </button>
                          </>
                        )}
                    </div>
                  </div>
                ))}
              </div>

              <div className="flex flex-wrap gap-1.5 pt-1">
                {focusedTrip.status !== 'COMPLETADO' && focusedTrip.status !== 'CANCELADO' && (
                  <>
                    <button
                      type="button"
                      onClick={() => toggleLiveGps(focusedTrip)}
                      className={`inline-flex items-center gap-1 rounded-xl px-2.5 py-1.5 font-bold ${
                        liveTripId === focusedTrip.id
                          ? 'bg-emerald-600 text-white'
                          : 'border border-emerald-500/40 text-emerald-700 hover:bg-emerald-50 dark:text-emerald-300'
                      }`}
                    >
                      <Radio className="h-3.5 w-3.5" />
                      {liveTripId === focusedTrip.id ? 'Detener GPS' : 'GPS en Vivo'}
                    </button>
                    <button
                      type="button"
                      disabled={capturingGps}
                      onClick={() => void captureSingleGpsForTrip(focusedTrip)}
                      className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary disabled:opacity-60"
                    >
                      <Crosshair className="h-3.5 w-3.5 text-kalpe-teal" /> {capturingGps ? 'Ubicando...' : 'Mi GPS'}
                    </button>
                  </>
                )}
                <a
                  href={buildMapsUrlForTrip(focusedTrip, false)}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary"
                >
                  <Navigation className="h-3.5 w-3.5 text-kalpe-teal" /> Ruta Maps <ExternalLink className="h-3 w-3" />
                </a>
                <a
                  href={buildMapsUrlForTrip(focusedTrip, true)}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 rounded-xl border border-kalpe-primary/50 px-2.5 py-1.5 font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                >
                  <Route className="h-3.5 w-3.5" /> Ir a Parada
                </a>
                <button
                  type="button"
                  onClick={() => printTransportSheetDocument(focusedTrip, company, snapshot.noteTemplates)}
                  className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 font-bold"
                >
                  <Printer className="h-3.5 w-3.5" /> Hoja de Ruta PDF
                </button>
              </div>
            </div>
          ) : (
            <div className="py-12 text-center text-kalpe-inkMuted">
              Selecciona o programa un viaje para ver el trazado de ruta real en el mapa.
            </div>
          )}
        </div>
      </div>

      {/* Search & 1:1 APK Filter Chips */}
      <div className="space-y-2" data-tour-id="transport_search_input">
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder="Buscar viaje, Nota de Entrega, chofer, placa, parada, cliente o proveedor..."
          resultCount={filteredTrips.length}
        />
        <div className="flex flex-wrap gap-1.5 text-xs">
          <button
            type="button"
            onClick={() => {
              setStatusFilter('TODOS');
              setOnlyMyTrips(false);
            }}
            className={`rounded-full border px-3 py-1.5 font-bold transition ${
              statusFilter === 'TODOS' && !onlyMyTrips
                ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary/50'
            }`}
          >
            Todos ({companyTrips.length})
          </button>
          <button
            type="button"
            onClick={() => setOnlyMyTrips((v) => !v)}
            className={`rounded-full border px-3 py-1.5 font-bold transition ${
              onlyMyTrips
                ? 'border-kalpe-teal bg-kalpe-teal text-white'
                : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-teal/60'
            }`}
          >
            Mis viajes ({myTripsCount})
          </button>
          {STATUS_CHIPS.map((st) => {
            const cnt = companyTrips.filter((t) => t.status === st.id).length;
            const active = statusFilter === st.id;
            return (
              <button
                key={st.id}
                type="button"
                onClick={() => setStatusFilter(active ? 'TODOS' : st.id)}
                className={`rounded-full border px-3 py-1.5 font-bold transition ${
                  active
                    ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                    : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary/50'
                }`}
              >
                {st.label} ({cnt})
              </button>
            );
          })}
        </div>
      </div>

      {filteredTrips.length === 0 ? (
        <EmptyState title="Sin viajes de transporte" subtitle="Programa rutas con destinos de Clientes, Proveedores, Servicios Especiales u Otros, GPS real y Notas de Entrega." />
      ) : (
        <div className="space-y-2.5">
          {filteredTrips.map((t) => {
            const isSelected = focusedTrip?.id === t.id;
            const stops = t.stops || [];
            const pendingStops = stops.filter((s) => s.status !== 'LLEGADO' && s.status !== 'OMITIDA');
            const activeStop = stops.find((s) => s.stopId === t.activeStopId && s.status !== 'LLEGADO' && s.status !== 'OMITIDA') || pendingStops[0];
            return (
              <div
                key={t.id}
                onClick={() => setSelectedTripId(t.id)}
                className={`cursor-pointer rounded-2xl border p-4 text-xs transition ${
                  isSelected
                    ? 'border-kalpe-primary bg-kalpe-primary-soft/20'
                    : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-primary/50'
                }`}
              >
                <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-start">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Truck className="h-3.5 w-3.5 text-kalpe-primary" />
                      <span className="font-mono font-bold text-kalpe-primary">{t.tripCode}</span>
                      <StatusBadge label={t.status} tone={t.status === 'COMPLETADO' ? 'emerald' : t.status === 'CANCELADO' ? 'crimson' : 'amber'} />
                      {(t.distanceKm || 0) > 0 && <StatusBadge label={`${t.distanceKm.toFixed(1)} km`} tone="neutral" />}
                      {stops.length > 1 && <StatusBadge label={`${stops.length} paradas`} tone="primary" />}
                      {t.driverUserId === user.uid && <StatusBadge label="Tu ruta asignada" tone="emerald" />}
                      {t.linkedDocumentRef && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 px-2 py-0.5 font-mono text-[10px] font-bold text-kalpe-emerald">
                          <Lock className="h-2.5 w-2.5" /> {t.linkedDocumentRef}
                        </span>
                      )}
                    </div>
                    <div className="font-bold">
                      {t.originName} → {t.destinationName}
                    </div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Chofer: {t.driverName} · Vehículo: {t.vehicleName} ({t.vehiclePlate || 'Sin placa'}) · {t.tripDate || '—'} · Salida {t.departureTime || '--:--'} · Llegada {t.arrivalTime || '--:--'} · Retorno {t.returnTime || '--:--'}
                    </div>
                    {t.cancelReason && <div className="text-[11px] font-semibold text-kalpe-crimson">Cancelado: {t.cancelReason}</div>}
                    {t.earlyReturnReason && <div className="text-[11px] font-semibold text-kalpe-amber">Retorno anticipado: {t.earlyReturnReason}</div>}
                  </div>
                  <div className="flex flex-wrap gap-1.5" onClick={(e) => e.stopPropagation()}>
                    {occupiesResources(t.status) && (
                      <button
                        type="button"
                        onClick={() => toggleLiveGps(t)}
                        className={`inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 text-[11px] font-bold ${
                          liveTripId === t.id
                            ? 'bg-emerald-600 text-white'
                            : 'border border-emerald-500/40 text-emerald-700 dark:text-emerald-300'
                        }`}
                      >
                        <Radio className="h-3 w-3" /> {liveTripId === t.id ? 'En Vivo' : 'GPS Vivo'}
                      </button>
                    )}
                    {t.status === 'PROGRAMADO' && (
                      <button
                        type="button"
                        onClick={() =>
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'EN_RUTA', nowTimeHm())
                            .then(() => onNotify('Viaje iniciado en ruta.'))
                            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error iniciando viaje', 'error'))
                        }
                        className="rounded-lg bg-kalpe-amber px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Salir a Ruta
                      </button>
                    )}
                    {t.status === 'EN_RUTA' && (
                      <>
                        {activeStop ? (
                          <button
                            type="button"
                            onClick={() =>
                              void updateTransportStopStatus(db, wsId, user, role, t, activeStop.stopId, 'LLEGADO', nowTimeHm())
                                .then(() => onNotify(`Llegada registrada en Parada #${activeStop.order}.`))
                                .catch((err) => onNotify(err instanceof Error ? err.message : 'Error registrando llegada', 'error'))
                            }
                            className="inline-flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                          >
                            <Flag className="h-3 w-3" /> Llegué Parada {activeStop.order}
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() =>
                              void advanceTransportTripStatus(db, wsId, user, role, t, 'LLEGO', nowTimeHm())
                                .then(() => onNotify('Llegada registrada.'))
                                .catch((err) => onNotify(err instanceof Error ? err.message : 'Error', 'error'))
                            }
                            className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                          >
                            Llegó a Destino
                          </button>
                        )}
                        {pendingStops.length > 1 && (
                          <button
                            type="button"
                            onClick={() => setChooseNextStopTrip(t)}
                            className="rounded-lg border border-kalpe-primary/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"
                          >
                            Otra Parada
                          </button>
                        )}
                      </>
                    )}
                    {t.status === 'LLEGO' && (
                      <>
                        {pendingStops.length > 0 ? (
                          <>
                            <button
                              type="button"
                              onClick={() => setChooseNextStopTrip(t)}
                              className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                            >
                              Siguiente ({pendingStops.length})
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setEarlyReturnTarget(t);
                                setEarlyReturnReason('');
                              }}
                              className="inline-flex items-center gap-1 rounded-lg border border-kalpe-amber px-2.5 py-1.5 text-[11px] font-bold text-kalpe-amber"
                            >
                              <Undo2 className="h-3 w-3" /> Retorno Anticipado
                            </button>
                          </>
                        ) : (
                          <>
                            <button
                              type="button"
                              onClick={() =>
                                void advanceTransportTripStatus(db, wsId, user, role, t, 'RETORNANDO', nowTimeHm())
                                  .then(() => onNotify('En retorno a sede.'))
                                  .catch((err) => onNotify(err instanceof Error ? err.message : 'Error', 'error'))
                              }
                              className="rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary"
                            >
                              En Retorno
                            </button>
                            <button
                              type="button"
                              onClick={() =>
                                void advanceTransportTripStatus(db, wsId, user, role, t, 'COMPLETADO', nowTimeHm())
                                  .then(() => onNotify('Retorno registrado y viaje completado.'))
                                  .catch((err) => onNotify(err instanceof Error ? err.message : 'Error', 'error'))
                              }
                              className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                            >
                              Registrar Retorno
                            </button>
                          </>
                        )}
                      </>
                    )}
                    {t.status === 'RETORNANDO' && (
                      <button
                        type="button"
                        onClick={() =>
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'COMPLETADO', nowTimeHm())
                            .then(() => onNotify('Retorno en sede confirmado.'))
                            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error', 'error'))
                        }
                        className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Confirmar Retorno en Sede
                      </button>
                    )}
                    {(t.status === 'PROGRAMADO' || t.status === 'EN_RUTA') && (
                      <>
                        <button
                          type="button"
                          onClick={() => openEditTripModal(t)}
                          className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary"
                          title="Editar viaje"
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setCancelTarget(t);
                            setCancelReason('');
                          }}
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                          title="Cancelar viaje y liberar notas"
                        >
                          <Ban className="h-3.5 w-3.5" />
                        </button>
                      </>
                    )}
                    {roleCaps.canDeleteTransport && (t.status === 'PROGRAMADO' || t.status === 'COMPLETADO' || t.status === 'CANCELADO') && (
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(t)}
                        className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                        title="Eliminar viaje"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => printTransportSheetDocument(t, company, snapshot.noteTemplates)}
                      className="rounded-lg border border-kalpe-border p-1.5"
                      title="Imprimir Hoja de Ruta"
                    >
                      <Printer className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* 1:1 APK Multi-Stop Trip Builder Modal */}
      <ModalDialog
        open={createOpen}
        title={editTrip ? `Editar ${editTrip.tripCode}` : 'Programar Despacho Multi-Parada'}
        subtitle="Agrega destinos de Clientes, Proveedores, Servicios Especiales u Otros / Mapa Manual"
        size="xl"
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleSaveTrip} className="space-y-4 text-xs">
          {/* Code, Date & Departure */}
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código de Viaje *">
              <input required minLength={2} value={tripCodeDraft} onChange={(e) => setTripCodeDraft(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Fecha">
              <input type="date" value={tripDate} onChange={(e) => setTripDate(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Hora Salida">
              <input type="time" value={depTime} onChange={(e) => setDepTime(e.target.value)} className={inputCls} />
            </Field>
          </div>

          {/* Driver + Picker + Workspace User Link + Vehicle */}
          <div className="space-y-2.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="grid gap-3 sm:grid-cols-3">
              <Field label="Chofer *">
                <div className="flex gap-1.5">
                  <input
                    required
                    minLength={2}
                    value={driverName}
                    onChange={(e) => setDriverName(e.target.value)}
                    placeholder="Nombre del chofer"
                    className={inputCls}
                  />
                  <button
                    type="button"
                    onClick={() => setShowDriverPicker((v) => !v)}
                    className="shrink-0 rounded-xl border border-kalpe-primary/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                    title="Elegir chofer disponible"
                  >
                    <Users className="inline h-3.5 w-3.5" /> ({availableDrivers.length})
                  </button>
                </div>
              </Field>
              <Field label="Vehículo *">
                <div className="space-y-1.5">
                  <div className="flex gap-1">
                    <button
                      type="button"
                      onClick={() => setVehicleMode('FLEET')}
                      className={`flex-1 rounded-lg px-2 py-1 text-[10px] font-bold ${
                        vehicleMode === 'FLEET'
                          ? 'bg-kalpe-primary text-kalpe-primaryInk'
                          : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted'
                      }`}
                    >
                      Lista Flota ({companyVehicles.length})
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setVehicleMode('MANUAL');
                        setSelectedVehicleAssetId('');
                      }}
                      className={`flex-1 rounded-lg px-2 py-1 text-[10px] font-bold ${
                        vehicleMode === 'MANUAL'
                          ? 'bg-kalpe-primary text-kalpe-primaryInk'
                          : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted'
                      }`}
                    >
                      Ingreso Manual
                    </button>
                  </div>
                  {vehicleMode === 'FLEET' ? (
                    <select
                      value={selectedVehicleAssetId}
                      onChange={(e) => {
                        const vid = e.target.value;
                        setSelectedVehicleAssetId(vid);
                        const v = companyVehicles.find((x) => x.id === vid);
                        if (v) {
                          const display = [v.name, v.vehicleBrand, v.vehicleModel].filter(Boolean).join(' · ');
                          setVehicleName(display.slice(0, 100));
                          setVehiclePlate((v.vehiclePlate || '').toUpperCase());
                          if (!driverName.trim() && v.defaultDriverName) setDriverName(v.defaultDriverName);
                          if (!odoStart.trim() && v.currentOdometerKm) setOdoStart(String(v.currentOdometerKm));
                        }
                      }}
                      className={inputCls}
                    >
                      <option value="">
                        {companyVehicles.length === 0
                          ? '-- Sin vehículos en Mobiliario/Activos (cambia a Manual) --'
                          : '-- Seleccionar vehículo de la empresa --'}
                      </option>
                      {companyVehicles.map((v) => {
                        const plateNorm = (v.vehiclePlate || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
                        const busyLabel = plateNorm ? busyLocks.plates.get(plateNorm) : '';
                        return (
                          <option key={v.id} value={v.id} disabled={Boolean(busyLabel)}>
                            {v.name} {v.vehiclePlate ? `[${v.vehiclePlate}]` : ''}
                            {v.vehicleBrand ? ` · ${v.vehicleBrand} ${v.vehicleModel || ''}` : ''}
                            {busyLabel ? ` (OCUPADO: ${busyLabel})` : ''}
                          </option>
                        );
                      })}
                    </select>
                  ) : (
                    <input
                      required
                      minLength={2}
                      value={vehicleName}
                      onChange={(e) => setVehicleName(e.target.value)}
                      placeholder="Ej: NPR / Van / Hilux / Moto"
                      className={inputCls}
                    />
                  )}
                </div>
              </Field>
              <Field label="Placa">
                <input value={vehiclePlate} onChange={(e) => setVehiclePlate(e.target.value.toUpperCase())} placeholder="Ej: A12BC3D" className={inputCls} />
              </Field>
            </div>

            {showDriverPicker && (
              <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surface p-2.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <input
                    value={driverSearch}
                    onChange={(e) => setDriverSearch(e.target.value)}
                    placeholder="Buscar chofer disponible (sin viaje activo en el grupo)..."
                    className={`${inputCls} max-w-sm`}
                  />
                  <label className="inline-flex items-center gap-1.5 text-[11px] font-semibold">
                    <input
                      type="checkbox"
                      checked={showAllWorkersInPicker}
                      onChange={(e) => setShowAllWorkersInPicker(e.target.checked)}
                    />
                    Mostrar toda la nómina activa
                  </label>
                </div>
                {availableDrivers.length === 0 ? (
                  <div className="text-[11px] text-kalpe-inkMuted">No hay choferes libres con ese filtro. Activa "Mostrar toda la nómina activa" o escríbelo arriba.</div>
                ) : (
                  <div className="grid max-h-32 gap-1.5 overflow-y-auto sm:grid-cols-2">
                    {availableDrivers.map((d) => (
                      <button
                        key={d.workerId + d.name}
                        type="button"
                        onClick={() => {
                          setDriverName(d.name);
                          setDriverWorkerId(d.workerId);
                          setShowDriverPicker(false);
                        }}
                        className="rounded-lg border border-kalpe-border px-2.5 py-1.5 text-left text-[11px] font-semibold hover:border-kalpe-primary hover:bg-kalpe-primary/10"
                      >
                        {d.label}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}

            <Field label="Cuenta de usuario del chofer (para filtro 'Mis viajes' y GPS)">
              <select value={driverUserId} onChange={(e) => setDriverUserId(e.target.value)} className={inputCls}>
                <option value="">-- Sin vincular a cuenta de usuario --</option>
                {workspaceUsers.map((wu) => (
                  <option key={wu.uid} value={wu.uid}>
                    {wu.label}
                  </option>
                ))}
              </select>
            </Field>

            {(busyDriverMsg || busyPlateMsg) && (
              <div className="flex items-center gap-2 rounded-xl bg-kalpe-crimson/10 p-2.5 font-bold text-kalpe-crimson">
                <AlertTriangle className="h-4 w-4 shrink-0" />
                <span>
                  {busyDriverMsg ? `Candado chofer: ocupado actualmente en ${busyDriverMsg}. ` : ''}
                  {busyPlateMsg ? `Candado vehículo: placa ocupada en ${busyPlateMsg}.` : ''}
                </span>
              </div>
            )}
          </div>

          {/* Origin Selector (GPS Real vs Sede de la Empresa vs Pin en Mapa) */}
          <div className="space-y-2.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-[11px] font-extrabold uppercase text-kalpe-inkMuted">Punto de Salida (Origen)</span>
              <div className="inline-flex rounded-xl border border-kalpe-border bg-kalpe-surface p-0.5 text-[11px]">
                <button
                  type="button"
                  onClick={() => void snapOriginToCurrentGps(false)}
                  className={`rounded-lg px-2.5 py-1 font-bold ${originMode === 'GPS' ? 'bg-kalpe-teal text-white' : 'text-kalpe-inkMuted'}`}
                >
                  Mi Ubicación GPS Actual
                </button>
                <button
                  type="button"
                  onClick={applyCompanyOrigin}
                  className={`rounded-lg px-2.5 py-1 font-bold ${originMode === 'COMPANY' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'text-kalpe-inkMuted'}`}
                >
                  Sede de la Empresa
                </button>
              </div>
            </div>
            {gpsErrorBanner && (
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-amber/50 bg-kalpe-amber/10 px-3 py-2 text-[11px] text-amber-900 dark:text-amber-200">
                <span>{gpsErrorBanner}</span>
                <button type="button" onClick={() => void snapOriginToCurrentGps(false)} className="rounded-lg bg-kalpe-amber px-2.5 py-1 font-bold text-white">
                  Reintentar GPS
                </button>
              </div>
            )}
            <div className="grid gap-2.5 sm:grid-cols-3">
              <Field label="Nombre de Salida">
                <input value={originName} onChange={(e) => setOriginName(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Dirección de Salida">
                <input value={originAddress} onChange={(e) => setOriginAddress(e.target.value)} placeholder="Dirección o GPS actual" className={inputCls} />
              </Field>
              <div className="flex items-end gap-1.5">
                <button
                  type="button"
                  disabled={originGpsBusy}
                  onClick={() => void snapOriginToCurrentGps(false)}
                  className="flex flex-1 items-center justify-center gap-1 rounded-xl bg-kalpe-teal px-2.5 py-2 text-[11px] font-bold text-white disabled:opacity-60"
                >
                  <Crosshair className="h-3.5 w-3.5" /> {originGpsBusy ? 'GPS...' : 'Mi GPS'}
                </button>
                <button
                  type="button"
                  onClick={() => setPinTarget({ kind: 'ORIGIN' })}
                  className="flex flex-1 items-center justify-center gap-1 rounded-xl border border-kalpe-primary px-2.5 py-2 text-[11px] font-bold text-kalpe-primary"
                >
                  <MapPin className="h-3.5 w-3.5" /> Pin Mapa
                </button>
              </div>
            </div>
          </div>

          {/* 1:1 APK Stops Added List */}
          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surface p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-extrabold text-kalpe-primary">Paradas de la Ruta ({stopsDraft.length})</span>
              {draftMissingCoords > 0 && (
                <button
                  type="button"
                  disabled={geocodingBusy}
                  onClick={() => void geocodeDraftMissingStops()}
                  className="inline-flex items-center gap-1 rounded-lg border border-kalpe-amber bg-kalpe-amber/10 px-2.5 py-1 text-[11px] font-bold text-kalpe-amber"
                >
                  <MapPin className="h-3.5 w-3.5" />
                  {geocodingBusy ? 'Ubicando...' : `Ubicar ${draftMissingCoords} sin coordenadas`}
                </button>
              )}
            </div>

            {stopsDraft.length === 0 ? (
              <div className="rounded-xl border border-dashed border-kalpe-amber/60 bg-kalpe-amber/5 p-3 text-center text-[11px] font-semibold text-kalpe-amber">
                Aún no has agregado paradas. Elige abajo entre <strong>Cliente</strong>, <strong>Proveedor</strong>, <strong>Servicio Especial</strong> u <strong>Otro / Mapa Manual</strong> para agregar tu primera parada.
              </div>
            ) : (
              <div className="space-y-2">
                {stopsDraft.map((stop, idx) => {
                  const stopHasGps = hasRealCoords(stop.latitude, stop.longitude);
                  return (
                    <div key={stop.stopId} className="flex flex-col gap-2 rounded-xl border border-kalpe-primary/30 bg-kalpe-primary/5 p-2.5 sm:flex-row sm:items-center">
                      <div className="min-w-0 flex-1 space-y-1">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-mono font-extrabold text-kalpe-primary">#{idx + 1}</span>
                          <span className="font-bold">{stop.destinationName}</span>
                          <StatusBadge label={stopTypeLabel(stop.destinationType)} tone="primary" />
                          {stop.linkedDeliveryNoteCode && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 px-2 py-0.5 font-mono text-[10px] font-bold text-kalpe-emerald">
                              <Lock className="h-2.5 w-2.5" /> {stop.linkedDeliveryNoteCode}
                            </span>
                          )}
                        </div>
                        <input
                          value={stop.address}
                          onChange={(e) => updateDraftStop(stop.stopId, { address: e.target.value })}
                          placeholder="Dirección exacta de parada..."
                          className="w-full rounded-lg border border-kalpe-border bg-kalpe-surface px-2 py-1 text-[11px]"
                        />
                      </div>
                      <div className="flex shrink-0 items-center gap-1">
                        <button
                          type="button"
                          onClick={() => setPinTarget({ kind: 'STOP', stopId: stop.stopId })}
                          className={`inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-[10px] font-bold text-white ${stopHasGps ? 'bg-kalpe-teal' : 'bg-kalpe-amber'}`}
                          title="Ubicar Pin en Mapa"
                        >
                          <MapPin className="h-3 w-3" /> {stopHasGps ? 'GPS OK' : 'Pin'}
                        </button>
                        <button
                          type="button"
                          disabled={idx === 0}
                          onClick={() => moveDraftStop(idx, -1)}
                          className="rounded-lg border border-kalpe-border p-1.5 disabled:opacity-30"
                          title="Subir parada"
                        >
                          <ArrowUp className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          disabled={idx === stopsDraft.length - 1}
                          onClick={() => moveDraftStop(idx, 1)}
                          className="rounded-lg border border-kalpe-border p-1.5 disabled:opacity-30"
                          title="Bajar parada"
                        >
                          <ArrowDown className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setStopsDraft((prev) => prev.filter((s) => s.stopId !== stop.stopId).map((s, i) => ({ ...s, order: i + 1 })))}
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                          title="Quitar parada"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

            {/* 1:1 APK Optional Delivery Note 1:1 Lock Chips before adding stop */}
            {outboundNotes.length > 0 && (
              <div className="space-y-1.5 border-t border-kalpe-border pt-2.5">
                <div className="text-[11px] font-bold text-kalpe-inkMuted">
                  Vincular Nota de Entrega a la siguiente parada (Candado 1:1 opcional)
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {outboundNotes.slice(0, 14).map(({ note, lockedByCode }) => {
                    const alreadyInDraft = stopsDraft.some((s) => s.linkedDeliveryNoteId === note.id);
                    const disabled = Boolean(lockedByCode) || alreadyInDraft;
                    const selected = selectedNoteIdForStop === note.id;
                    return (
                      <button
                        key={note.id}
                        type="button"
                        disabled={disabled}
                        onClick={() => setSelectedNoteIdForStop(selected ? '' : note.id)}
                        className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1 font-mono text-[11px] font-bold transition ${
                          disabled
                            ? 'cursor-not-allowed border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted opacity-60'
                            : selected
                              ? 'border-kalpe-emerald bg-kalpe-emerald text-white'
                              : 'border-kalpe-border bg-kalpe-surface hover:border-kalpe-emerald'
                        }`}
                      >
                        {lockedByCode && <Lock className="h-3 w-3 text-kalpe-crimson" />}
                        <span>
                          {note.controlNumber}
                          {lockedByCode ? ` (${lockedByCode})` : alreadyInDraft ? ' (En ruta)' : ` · ${note.clientName.slice(0, 18)}`}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {/* 1:1 APK DestinationSourceMode 4-Tab Selector: Cliente | Proveedor | Servicio Especial | Otros / Mapa Manual */}
            <div className="space-y-2.5 border-t border-kalpe-border pt-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-[11px] font-extrabold uppercase text-kalpe-inkMuted">Agregar Destino Desde:</span>
                <div className="flex flex-wrap gap-1.5">
                  {([
                    { id: 'CLIENTE', label: `Cliente (${companyClients.length})`, icon: <Building2 className="h-3.5 w-3.5" /> },
                    { id: 'PROVEEDOR', label: `Proveedor (${snapshot.suppliers.length})`, icon: <Truck className="h-3.5 w-3.5" /> },
                    { id: 'SERVICIO_ESPECIAL', label: `Servicio Especial (${companySpecialServices.length})`, icon: <Sparkles className="h-3.5 w-3.5" /> },
                    { id: 'OTRO', label: 'Otros / Mapa Manual', icon: <MapPin className="h-3.5 w-3.5" /> },
                  ] as const).map((tabItem) => (
                    <button
                      key={tabItem.id}
                      type="button"
                      onClick={() => {
                        setDestMode(tabItem.id);
                        setStopSearch('');
                      }}
                      className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-[11px] font-bold transition ${
                        destMode === tabItem.id
                          ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                          : 'border-kalpe-border bg-kalpe-surfaceAlt hover:border-kalpe-primary/60'
                      }`}
                    >
                      {tabItem.icon} {tabItem.label}
                    </button>
                  ))}
                </div>
              </div>

              {destMode !== 'OTRO' ? (
                <div className="space-y-2">
                  <div className="relative">
                    <Search className="pointer-events-none absolute left-3 top-2.5 h-3.5 w-3.5 text-kalpe-inkMuted" />
                    <input
                      value={stopSearch}
                      onChange={(e) => setStopSearch(e.target.value)}
                      placeholder={
                        destMode === 'CLIENTE'
                          ? 'Buscar cliente o sede para agregar a la ruta...'
                          : destMode === 'PROVEEDOR'
                            ? 'Buscar proveedor por nombre, RIF o corredor...'
                            : 'Buscar servicio especial por código, cliente o ubicación...'
                      }
                      className={`${inputCls} pl-8`}
                    />
                  </div>
                  <div className="grid max-h-44 gap-1.5 overflow-y-auto sm:grid-cols-2">
                    {destMode === 'CLIENTE' &&
                      (filteredClientsForStop.length === 0 ? (
                        <div className="col-span-2 py-3 text-center text-[11px] text-kalpe-inkMuted">No hay clientes con ese criterio.</div>
                      ) : (
                        filteredClientsForStop.map((c) => (
                          <button
                            key={c.id}
                            type="button"
                            onClick={() => appendStopToDraft('CLIENTE', c.name, c.address || '', c.mapsUrl || '', c.latitude || 0, c.longitude || 0)}
                            className="flex items-start gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5 text-left transition hover:border-kalpe-primary hover:bg-kalpe-primary/10"
                          >
                            <Plus className="mt-0.5 h-4 w-4 shrink-0 text-kalpe-primary" />
                            <div className="min-w-0">
                              <div className="truncate font-bold">{c.name}</div>
                              <div className="truncate text-[10px] text-kalpe-inkMuted">{c.address || 'Sin dirección registrada'}</div>
                            </div>
                          </button>
                        ))
                      ))}

                    {destMode === 'PROVEEDOR' &&
                      (filteredSuppliersForStop.length === 0 ? (
                        <div className="col-span-2 py-3 text-center text-[11px] text-kalpe-inkMuted">No hay proveedores con ese criterio.</div>
                      ) : (
                        filteredSuppliersForStop.map((s) => (
                          <button
                            key={s.id}
                            type="button"
                            onClick={() => appendStopToDraft('PROVEEDOR', s.name, s.address || s.corridor || '', s.mapsUrl || '', s.latitude || 0, s.longitude || 0)}
                            className="flex items-start gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5 text-left transition hover:border-kalpe-primary hover:bg-kalpe-primary/10"
                          >
                            <Plus className="mt-0.5 h-4 w-4 shrink-0 text-kalpe-primary" />
                            <div className="min-w-0">
                              <div className="truncate font-bold">{s.name}</div>
                              <div className="truncate text-[10px] text-kalpe-inkMuted">
                                {s.rif ? `${s.rif} · ` : ''}{s.address || s.corridor || 'Sin dirección registrada'}
                              </div>
                            </div>
                          </button>
                        ))
                      ))}

                    {destMode === 'SERVICIO_ESPECIAL' &&
                      (filteredSpecialsForStop.length === 0 ? (
                        <div className="col-span-2 py-3 text-center text-[11px] text-kalpe-inkMuted">No hay servicios especiales activos con ese criterio.</div>
                      ) : (
                        filteredSpecialsForStop.map((sp) => {
                          const cli = companyClients.find((c) => normalizeSearch(c.name) === normalizeSearch(sp.clientName));
                          const lat = hasRealCoords(sp.siteLatitude, sp.siteLongitude) ? sp.siteLatitude! : cli?.latitude || 0;
                          const lng = hasRealCoords(sp.siteLatitude, sp.siteLongitude) ? sp.siteLongitude! : cli?.longitude || 0;
                          return (
                            <button
                              key={sp.id}
                              type="button"
                              onClick={() =>
                                appendStopToDraft(
                                  'SERVICIO_ESPECIAL',
                                  `${sp.serviceCode} • ${sp.clientName}`,
                                  sp.siteLocation || cli?.address || sp.serviceDescription || '',
                                  sp.siteMapsUrl || cli?.mapsUrl || '',
                                  lat,
                                  lng
                                )
                              }
                              className="flex items-start gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5 text-left transition hover:border-kalpe-primary hover:bg-kalpe-primary/10"
                            >
                              <Plus className="mt-0.5 h-4 w-4 shrink-0 text-kalpe-primary" />
                              <div className="min-w-0">
                                <div className="truncate font-bold">{sp.serviceCode} — {sp.clientName}</div>
                                <div className="truncate text-[10px] text-kalpe-inkMuted">{sp.siteLocation || sp.serviceDescription}</div>
                              </div>
                            </button>
                          );
                        })
                      ))}
                  </div>
                </div>
              ) : (
                <div className="space-y-2.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
                  <div className="grid gap-2.5 sm:grid-cols-2">
                    <Field label="Nombre del destino (Otros / Manual) *">
                      <input
                        value={customName}
                        onChange={(e) => setCustomName(e.target.value)}
                        placeholder="Ej: Banco, Taller Externo, Aduana, Oficina..."
                        className={inputCls}
                      />
                    </Field>
                    <Field label="Dirección exacta">
                      <input
                        value={customAddr}
                        onChange={(e) => setCustomAddr(e.target.value)}
                        placeholder="Calle, avenida, sector, ciudad"
                        className={inputCls}
                      />
                    </Field>
                  </div>
                  <div className="flex flex-wrap items-end gap-2">
                    <div className="min-w-[200px] flex-1">
                      <Field label="Enlace Google Maps (corto o completo) o Coordenadas">
                        <div className="flex gap-1.5">
                          <input
                            value={customMapsUrl}
                            onChange={(e) => {
                              const val = e.target.value;
                              setCustomMapsUrl(val);
                              const parsed = resolveGoogleMapsCoordsFromText(val);
                              if (parsed) {
                                setCustomLat(parsed.lat);
                                setCustomLng(parsed.lng);
                              }
                            }}
                            onPaste={(e) => {
                              const pasted = e.clipboardData.getData('text');
                              if (/maps\.app\.goo\.gl|goo\.gl\/maps/i.test(pasted)) {
                                setTimeout(() => void handleResolveCustomMapsUrl(pasted), 60);
                              }
                            }}
                            placeholder="https://maps.app.goo.gl/... o 10.4806,-66.9036"
                            className={inputCls}
                          />
                          <button
                            type="button"
                            disabled={resolvingCustomLink || !customMapsUrl.trim()}
                            onClick={() => void handleResolveCustomMapsUrl(customMapsUrl)}
                            className="shrink-0 rounded-xl border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary disabled:opacity-50"
                          >
                            {resolvingCustomLink ? '...' : 'Resolver Link'}
                          </button>
                        </div>
                      </Field>
                    </div>
                    <button
                      type="button"
                      onClick={() => setPinTarget({ kind: 'CUSTOM' })}
                      className={`inline-flex items-center gap-1 rounded-xl px-3 py-2 text-xs font-bold text-white ${
                        hasRealCoords(customLat, customLng) ? 'bg-kalpe-teal' : 'bg-kalpe-amber'
                      }`}
                    >
                      <MapPin className="h-3.5 w-3.5" />
                      {hasRealCoords(customLat, customLng)
                        ? `GPS: ${customLat.toFixed(4)}, ${customLng.toFixed(4)}`
                        : 'Fijar Pin en Mapa'}
                    </button>
                    <button
                      type="button"
                      disabled={customName.trim().length < 2 || resolvingCustomLink}
                      onClick={() => void appendStopToDraft('OTRO', customName, customAddr, customMapsUrl, customLat, customLng)}
                      className="inline-flex items-center gap-1 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
                    >
                      <Plus className="h-3.5 w-3.5" /> Agregar Parada a la Ruta
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>

          <InteractiveRouteWebMap
            originLat={originLat}
            originLng={originLng}
            originLabel={originName}
            points={draftMarkers}
            heightClass="h-52"
            onRouteComputed={(km, mins) => {
              setRouteDistanceKm(km);
              setRouteMinutes(mins);
            }}
          />

          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
            <div className="sm:col-span-2 lg:col-span-1">
              <Field label="Propósito / Carga">
                <input value={purpose} onChange={(e) => setPurpose(e.target.value)} className={inputCls} />
              </Field>
            </div>
            <Field label="Odómetro Inicial (km)">
              <input type="number" step="0.1" min="0" value={odoStart} onChange={(e) => setOdoStart(e.target.value)} placeholder="0" className={inputCls} />
            </Field>
            <Field label="Odómetro Final (km)">
              <input type="number" step="0.1" min="0" value={odoEnd} onChange={(e) => setOdoEnd(e.target.value)} placeholder="0" className={inputCls} />
            </Field>
            <Field label="Combustible USD">
              <input type="number" step="0.01" min="0" value={fuelUsd} onChange={(e) => setFuelUsd(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Peajes / Viáticos USD">
              <input type="number" step="0.01" min="0" value={tollUsd} onChange={(e) => setTollUsd(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Observaciones de ruta">
            <input maxLength={300} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} />
          </Field>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
              Cancelar
            </button>
            <button
              type="submit"
              disabled={busy || stopsDraft.length === 0 || Boolean(busyDriverMsg) || Boolean(busyPlateMsg)}
              className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
            >
              {busy ? 'Guardando...' : editTrip ? 'Guardar Cambios' : 'Programar Viaje y Bloquear Notas'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Choose Next Stop Modal (1:1 APK) */}
      <ModalDialog
        open={Boolean(chooseNextStopTrip)}
        title={`Elegir Siguiente Parada — ${chooseNextStopTrip?.tripCode || ''}`}
        size="sm"
        onClose={() => setChooseNextStopTrip(null)}
      >
        <div className="space-y-2 text-xs">
          {(chooseNextStopTrip?.stops || [])
            .filter((s) => s.status !== 'LLEGADO' && s.status !== 'OMITIDA')
            .map((st) => (
              <button
                key={st.stopId}
                type="button"
                disabled={busy}
                onClick={() => chooseNextStopTrip && void handleChooseNextActiveStop(chooseNextStopTrip, st)}
                className="flex w-full items-center gap-2.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 text-left transition hover:border-kalpe-primary hover:bg-kalpe-primary/10"
              >
                <Navigation className="h-4 w-4 shrink-0 text-kalpe-primary" />
                <div className="min-w-0 flex-1">
                  <div className="font-bold">#{st.order} {st.destinationName}</div>
                  <div className="truncate text-[10px] text-kalpe-inkMuted">
                    [{stopTypeLabel(st.destinationType)}] {st.linkedDeliveryNoteCode ? `· Nota: ${st.linkedDeliveryNoteCode}` : ''} {st.address ? `· ${st.address}` : ''}
                  </div>
                </div>
              </button>
            ))}
        </div>
      </ModalDialog>

      {/* Cancel Trip with Reason Modal (1:1 APK) */}
      <ModalDialog
        open={Boolean(cancelTarget)}
        title={`Cancelar Viaje ${cancelTarget?.tripCode || ''}`}
        size="sm"
        onClose={() => setCancelTarget(null)}
      >
        <form onSubmit={confirmCancelTrip} className="space-y-3 text-xs">
          <p className="text-kalpe-inkMuted">
            Al cancelar se liberarán todas las Notas de Entrega vinculadas (estado <strong>REPROGRAMAR</strong>) y quedarán disponibles chofer y vehículo.
          </p>
          <Field label="Motivo de cancelación *">
            <textarea
              required
              minLength={3}
              rows={3}
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              placeholder="Ej: Falla mecánica, cliente reprogramó despacho..."
              className={inputCls}
            />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCancelTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Volver</button>
            <button type="submit" disabled={busy || cancelReason.trim().length < 3} className="rounded-xl bg-kalpe-crimson px-4 py-2 font-bold text-white disabled:opacity-50">
              Confirmar Cancelación
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Skip Single Stop with Reason Modal (1:1 APK) */}
      <ModalDialog
        open={Boolean(skipTarget)}
        title={`Omitir Parada #${skipTarget?.stop.order || ''}`}
        size="sm"
        onClose={() => setSkipTarget(null)}
      >
        <form onSubmit={confirmSkipStop} className="space-y-3 text-xs">
          <p className="text-kalpe-inkMuted">
            Omitir <strong>"{skipTarget?.stop.destinationName}"</strong>
            {skipTarget?.stop.linkedDeliveryNoteCode ? ` liberará la nota ${skipTarget.stop.linkedDeliveryNoteCode} a REPROGRAMAR.` : '.'}
          </p>
          <Field label="Motivo de omisión *">
            <textarea
              required
              minLength={3}
              rows={3}
              value={skipReason}
              onChange={(e) => setSkipReason(e.target.value)}
              placeholder="Ej: Sede cerrada, no había persona autorizada para recibir..."
              className={inputCls}
            />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSkipTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy || skipReason.trim().length < 3} className="rounded-xl bg-kalpe-amber px-4 py-2 font-bold text-white disabled:opacity-50">
              Omitir y Liberar
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Early Return with Reason Modal (1:1 APK) */}
      <ModalDialog
        open={Boolean(earlyReturnTarget)}
        title="Retorno Anticipado a Sede"
        size="sm"
        onClose={() => setEarlyReturnTarget(null)}
      >
        <form onSubmit={confirmEarlyReturn} className="space-y-3 text-xs">
          <p className="font-semibold text-kalpe-amber">
            Aún quedan {(earlyReturnTarget?.stops || []).filter((s) => s.status !== 'LLEGADO' && s.status !== 'OMITIDA').length} parada(s) pendiente(s). Si retornas ahora, se marcarán como OMITIDA y sus Notas de Entrega quedarán en REPROGRAMAR.
          </p>
          <Field label="Motivo del retorno anticipado *">
            <textarea
              required
              minLength={3}
              rows={3}
              value={earlyReturnReason}
              onChange={(e) => setEarlyReturnReason(e.target.value)}
              placeholder="Ej: Horario de recepción cerrado, lluvia intensa, emergencia en planta..."
              className={inputCls}
            />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setEarlyReturnTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy || earlyReturnReason.trim().length < 3} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk disabled:opacity-50">
              Iniciar Retorno
            </button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title={`Eliminar viaje ${deleteTarget?.tripCode || ''}`}
        message="¿Deseas eliminar este registro de viaje del historial?"
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget || !wsId) return;
          setBusy(true);
          void deleteGenericWorkspaceRecord(db, wsId, 'transport_trips', deleteTarget.id)
            .then(() => {
              onNotify(`Viaje ${deleteTarget.tripCode} eliminado.`);
              setDeleteTarget(null);
            })
            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error eliminando viaje', 'error'))
            .finally(() => setBusy(false));
        }}
      />

      <LocationPinPickerModal
        open={Boolean(pinTarget)}
        initialLabel={
          pinTarget?.kind === 'ORIGIN'
            ? 'Ubicación de Origen / Salida'
            : pinTarget?.kind === 'CUSTOM'
              ? customName || 'Destino Manual'
              : 'Ubicación Exacta de Parada'
        }
        initialAddress={
          pinTarget?.kind === 'ORIGIN'
            ? originAddress
            : pinTarget?.kind === 'CUSTOM'
              ? customAddr
              : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.address || ''
        }
        initialMapsUrl={
          pinTarget?.kind === 'ORIGIN'
            ? ''
            : pinTarget?.kind === 'CUSTOM'
              ? customMapsUrl
              : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.mapsUrl || ''
        }
        initialLat={
          pinTarget?.kind === 'ORIGIN'
            ? originLat
            : pinTarget?.kind === 'CUSTOM'
              ? customLat
              : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.latitude || 0
        }
        initialLng={
          pinTarget?.kind === 'ORIGIN'
            ? originLng
            : pinTarget?.kind === 'CUSTOM'
              ? customLng
              : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.longitude || 0
        }
        onClose={() => setPinTarget(null)}
        onConfirm={(picked) => {
          if (pinTarget?.kind === 'ORIGIN') {
            setOriginAddress(picked.address);
            setOriginLat(picked.lat);
            setOriginLng(picked.lng);
          } else if (pinTarget?.kind === 'CUSTOM') {
            setCustomAddr(picked.address);
            setCustomMapsUrl(picked.mapsUrl);
            setCustomLat(picked.lat);
            setCustomLng(picked.lng);
          } else if (pinTarget?.kind === 'STOP') {
            updateDraftStop(pinTarget.stopId, {
              address: picked.address,
              mapsUrl: picked.mapsUrl,
              latitude: picked.lat,
              longitude: picked.lng,
            });
          }
        }}
      />
    </div>
  );
};
