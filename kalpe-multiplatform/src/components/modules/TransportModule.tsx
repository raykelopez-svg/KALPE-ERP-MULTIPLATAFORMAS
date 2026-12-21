import React, { useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  Ban,
  CheckCircle2,
  Crosshair,
  Edit3,
  ExternalLink,
  LocateFixed,
  MapPin,
  Navigation,
  Plus,
  Printer,
  Radio,
  Route,
  SkipForward,
  Truck,
} from 'lucide-react';
import type { DeliveryNote, ErpRole, ErpSnapshot, TransportRouteStop, TransportTrip } from '../../lib/types';
import {
  advanceTransportTripStatus,
  createTransportTripWithStops,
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
import { InteractiveRouteWebMap, LocationPinPickerModal, type MapMarkerPoint } from '../tools/InteractiveMapComponents';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const hasRealCoords = (lat?: number, lng?: number) =>
  typeof lat === 'number' &&
  typeof lng === 'number' &&
  Number.isFinite(lat) &&
  Number.isFinite(lng) &&
  (Math.abs(lat) > 0.0001 || Math.abs(lng) > 0.0001);

export const TransportModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [selectedTripId, setSelectedTripId] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [editTrip, setEditTrip] = useState<TransportTrip | null>(null);
  const [cancelTarget, setCancelTarget] = useState<TransportTrip | null>(null);
  const [busy, setBusy] = useState(false);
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
  const [pinTarget, setPinTarget] = useState<{ kind: 'ORIGIN' } | { kind: 'STOP'; stopId: string } | null>(null);

  // Trip form state
  const [driverName, setDriverName] = useState('');
  const [vehicleName, setVehicleName] = useState('');
  const [vehiclePlate, setVehiclePlate] = useState('');
  const [originName, setOriginName] = useState('Mi Ubicación GPS Actual');
  const [originAddress, setOriginAddress] = useState('');
  const [originLat, setOriginLat] = useState(0);
  const [originLng, setOriginLng] = useState(0);
  const [tripDate, setTripDate] = useState(todayIso());
  const [depTime, setDepTime] = useState(nowTimeHm());
  const [fuelUsd, setFuelUsd] = useState('0');
  const [tollUsd, setTollUsd] = useState('0');
  const [purpose, setPurpose] = useState('Despacho de materiales y equipos');
  const [notes, setNotes] = useState('');
  const [routeDistanceKm, setRouteDistanceKm] = useState(0);
  const [routeMinutes, setRouteMinutes] = useState(0);

  const [stopsDraft, setStopsDraft] = useState<TransportRouteStop[]>([]);

  const companyTrips = useMemo(() => snapshot.transportTrips.filter((t) => t.companyId === cid), [snapshot.transportTrips, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companySpecialServices = useMemo(
    () => snapshot.specialServices.filter((s) => s.companyId === cid && s.status !== 'CANCELADO'),
    [snapshot.specialServices, cid]
  );

  // Eligible Delivery Notes for 1:1 locking
  const availableNotes: DeliveryNote[] = useMemo(() => {
    const lockedIds = new Set<string>();
    for (const t of companyTrips) {
      if (t.status === 'PROGRAMADO' || t.status === 'EN_RUTA' || t.status === 'LLEGO' || t.status === 'RETORNANDO') {
        (t.linkedDeliveryNoteIds || []).forEach((id) => lockedIds.add(id));
        (t.stops || []).forEach((s) => {
          if (s.linkedDeliveryNoteId) lockedIds.add(s.linkedDeliveryNoteId);
        });
      }
    }
    return snapshot.deliveryNotes.filter(
      (n) =>
        n.companyId === cid &&
        n.status === 'EMITIDA' &&
        !lockedIds.has(n.id) &&
        (!n.dispatchStatus || n.dispatchStatus === 'SIN_DESPACHO' || n.dispatchStatus === 'REPROGRAMAR')
    );
  }, [snapshot.deliveryNotes, companyTrips, cid]);

  // Busy drivers/vehicles check
  const busyResources = useMemo(() => {
    const active = companyTrips.filter((t) => t.status === 'EN_RUTA' || t.status === 'LLEGO' || t.status === 'RETORNANDO');
    return {
      drivers: new Set(active.map((t) => normalizeSearch(t.driverName))),
      plates: new Set(active.map((t) => t.vehiclePlate.toUpperCase().replace(/[^A-Z0-9]/g, ''))),
    };
  }, [companyTrips]);

  const driverBusy = driverName.trim().length > 1 && busyResources.drivers.has(normalizeSearch(driverName));
  const plateBusy = vehiclePlate.trim().length > 2 && busyResources.plates.has(vehiclePlate.toUpperCase().replace(/[^A-Z0-9]/g, ''));

  const filteredTrips = useMemo(() => {
    const q = normalizeSearch(search);
    return companyTrips.filter(
      (t) =>
        (statusFilter === 'TODOS' || t.status === statusFilter) &&
        (!q || normalizeSearch(`${t.tripCode} ${t.driverName} ${t.vehiclePlate} ${t.destinationName} ${t.purpose}`).includes(q))
    );
  }, [companyTrips, search, statusFilter]);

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

  const snapOriginToCurrentGps = async (silent = false) => {
    setOriginGpsBusy(true);
    setGpsErrorBanner('');
    try {
      const pos = await getCurrentBrowserPosition();
      const addr = await reverseGeocodeAddress(pos.lat, pos.lng);
      setOriginMode('GPS');
      setOriginLat(pos.lat);
      setOriginLng(pos.lng);
      setOriginAddress(addr);
      setOriginName('Mi Ubicación GPS Actual');
      if (!silent) onNotify(`Origen fijado en tu ubicación GPS actual: ${addr}`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Permiso de ubicación GPS denegado o no disponible.';
      setGpsErrorBanner(msg);
      if (!silent) {
        onNotify(msg, 'error');
      }
    } finally {
      setOriginGpsBusy(false);
    }
  };

  const applyCompanyOrigin = () => {
    const parsedCompanyCoords = company?.mapsUrl ? resolveGoogleMapsCoordsFromText(company.mapsUrl) : null;
    const compLat = hasRealCoords(company?.latitude, company?.longitude)
      ? company!.latitude!
      : parsedCompanyCoords?.lat || 0;
    const compLng = hasRealCoords(company?.latitude, company?.longitude)
      ? company!.longitude!
      : parsedCompanyCoords?.lng || 0;
    setOriginMode('COMPANY');
    setOriginName(company?.warehouseName || company?.shortName || 'Sede de la Empresa');
    setOriginAddress(company?.fiscalAddress || '');
    setOriginLat(compLat);
    setOriginLng(compLng);
    setGpsErrorBanner('');
  };

  const openCreateModal = () => {
    setEditTrip(null);
    setOriginMode('GPS');
    setOriginName('Mi Ubicación GPS Actual');
    setOriginAddress('');
    setOriginLat(0);
    setOriginLng(0);
    setDriverName('');
    setVehicleName('');
    setVehiclePlate('');
    setTripDate(todayIso());
    setDepTime(nowTimeHm());
    setFuelUsd('0');
    setTollUsd('0');
    setPurpose('Despacho de materiales y equipos');
    setNotes('');
    setRouteDistanceKm(0);
    setRouteMinutes(0);

    setStopsDraft([
      {
        stopId: makeSafeId('stp'),
        order: 1,
        destinationType: 'CLIENTE',
        destinationName: '',
        address: '',
        mapsUrl: '',
        latitude: 0,
        longitude: 0,
        linkedDeliveryNoteId: '',
        linkedDeliveryNoteCode: '',
        status: 'PENDIENTE',
        arrivalTime: '',
        skipReason: '',
        notes: '',
      },
    ]);
    setCreateOpen(true);
    // Always default to real live device GPS on open so it never starts from a wrong address
    void snapOriginToCurrentGps(true);
  };

  const openEditTripModal = (t: TransportTrip) => {
    setEditTrip(t);
    setDriverName(t.driverName);
    setVehicleName(t.vehicleName);
    setVehiclePlate(t.vehiclePlate);
    setOriginName(t.originName);
    setOriginAddress(t.originAddress);
    setOriginLat(t.originLat);
    setOriginLng(t.originLng);
    setOriginMode(t.originName.toLowerCase().includes('gps') ? 'GPS' : 'COMPANY');
    setTripDate(t.tripDate || todayIso());
    setDepTime(t.departureTime || nowTimeHm());
    setFuelUsd(String(t.fuelCostUsd || 0));
    setTollUsd(String(t.tollCostUsd || 0));
    setPurpose(t.purpose || '');
    setNotes(t.notes || '');
    setRouteDistanceKm(t.distanceKm || 0);
    setRouteMinutes(t.estimatedMinutes || 0);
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

  const confirmCancelTrip = async () => {
    if (!cancelTarget || !wsId) return;
    setBusy(true);
    try {
      await advanceTransportTripStatus(db, wsId, user, role, cancelTarget, 'CANCELADO', nowTimeHm());
      const linkedIds = new Set<string>([
        ...(cancelTarget.linkedDeliveryNoteIds || []),
        ...(cancelTarget.stops || []).map((s) => s.linkedDeliveryNoteId).filter(Boolean),
      ]);
      for (const noteId of linkedIds) {
        await updateGenericWorkspaceRecord(db, wsId, 'delivery_notes', noteId, {
          dispatchStatus: 'SIN_DESPACHO',
          transportTripId: '',
          transportTripCode: '',
        });
      }
      onNotify(`Viaje ${cancelTarget.tripCode} cancelado y ${linkedIds.size} nota(s) liberada(s).`);
      setCancelTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error cancelando viaje', 'error');
    } finally {
      setBusy(false);
    }
  };

  const addStop = () => {
    setStopsDraft((prev) => [
      ...prev,
      {
        stopId: makeSafeId('stp'),
        order: prev.length + 1,
        destinationType: 'CLIENTE',
        destinationName: '',
        address: '',
        mapsUrl: '',
        latitude: 0,
        longitude: 0,
        linkedDeliveryNoteId: '',
        linkedDeliveryNoteCode: '',
        status: 'PENDIENTE',
        arrivalTime: '',
        skipReason: '',
        notes: '',
      },
    ]);
  };

  const updateStop = (stopId: string, patch: Partial<TransportRouteStop>) => {
    setStopsDraft((prev) => prev.map((s) => (s.stopId === stopId ? { ...s, ...patch } : s)));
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

  const captureSingleGpsForTrip = async (trip: TransportTrip) => {
    setCapturingGps(true);
    try {
      const pos = await getCurrentBrowserPosition();
      const addr = await reverseGeocodeAddress(pos.lat, pos.lng);
      const stamp = `${todayIso()} ${nowTimeHm()}`;
      await updateTransportTripDriverLocation(db, wsId, trip.id, pos.lat, pos.lng, addr, stamp);
      setSelectedTripId(trip.id);
      onNotify(`Ubicación GPS actualizada para ${trip.tripCode}: ${addr}`);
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
    if (!navigator.geolocation) {
      onNotify('Este navegador o dispositivo no soporta seguimiento GPS en tiempo real.', 'error');
      return;
    }
    setSelectedTripId(trip.id);
    setLiveGpsBanner(`Conectando señal GPS en vivo para ${trip.tripCode}...`);
    setLiveTripId(trip.id);
    onNotify(`Transmitiendo GPS en tiempo real para ${trip.tripCode}.`);
  };

  useEffect(() => {
    if (!liveTripId || !wsId) return;
    if (!navigator.geolocation) {
      setLiveTripId(null);
      return;
    }
    let cancelled = false;
    const watchId = navigator.geolocation.watchPosition(
      async (pos) => {
        if (cancelled) return;
        const nowMs = Date.now();
        const lat = Number(pos.coords.latitude.toFixed(6));
        const lng = Number(pos.coords.longitude.toFixed(6));
        const movedKm =
          lastPushRef.current.syncAt > 0
            ? distanceKmHaversine(lastPushRef.current.lat, lastPushRef.current.lng, lat, lng)
            : 999;
        if (nowMs - lastPushRef.current.syncAt < 6000 && movedKm < 0.015) {
          return;
        }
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
        setLiveGpsBanner(`GPS en vivo (${lat.toFixed(5)}, ${lng.toFixed(5)}) · ${addr}`);
        try {
          await updateTransportTripDriverLocation(db, wsId, liveTripId, lat, lng, addr, stamp);
        } catch {
          // Next GPS tick will retry silently
        }
      },
      (err) => {
        if (cancelled) return;
        setLiveTripId(null);
        setLiveGpsBanner('');
        onNotify(
          err.code === 1
            ? 'Permiso de ubicación denegado. Autoriza la ubicación en tu navegador para transmitir en tiempo real.'
            : 'Señal GPS interrumpida en tiempo real.',
          'error'
        );
      },
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 3000 }
    );
    return () => {
      cancelled = true;
      navigator.geolocation.clearWatch(watchId);
    };
  }, [liveTripId, wsId, db, onNotify]);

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
    const validStops = stopsDraft
      .filter((s) => s.destinationName.trim().length >= 2)
      .map((s, idx) => ({ ...s, order: idx + 1 }));
    if (validStops.length === 0) {
      onNotify('Agrega al menos un destino válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      if (editTrip) {
        const firstStop = validStops[0];
        const linkedIds = validStops.map((s) => s.linkedDeliveryNoteId).filter(Boolean);
        const linkedRefs = validStops.map((s) => s.linkedDeliveryNoteCode).filter(Boolean).join(', ');
        await updateGenericWorkspaceRecord(db, wsId, 'transport_trips', editTrip.id, {
          driverName: driverName.trim(),
          vehicleName: vehicleName.trim(),
          vehiclePlate: vehiclePlate.trim().toUpperCase(),
          originName: originName.trim() || 'Ubicación Actual',
          originAddress,
          originLat,
          originLng,
          destinationName: firstStop.destinationName,
          destinationAddress: firstStop.address,
          destinationMapsUrl: firstStop.mapsUrl,
          destinationLat: firstStop.latitude,
          destinationLng: firstStop.longitude,
          stops: validStops,
          linkedDeliveryNoteIds: linkedIds,
          linkedDocumentRef: linkedRefs,
          purpose,
          tripDate,
          departureTime: depTime,
          distanceKm: routeDistanceKm,
          estimatedMinutes: routeMinutes,
          fuelCostUsd: parseFloat(fuelUsd) || 0,
          tollCostUsd: parseFloat(tollUsd) || 0,
          notes,
        });
        onNotify(`Viaje ${editTrip.tripCode} actualizado.`);
      } else {
        const code = await createTransportTripWithStops(db, wsId, user, role, company, {
          driverName,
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
          fuelCostUsd: parseFloat(fuelUsd) || 0,
          tollCostUsd: parseFloat(tollUsd) || 0,
          notes,
        });
        onNotify(`Viaje multi-parada ${code} programado. Notas de Entrega vinculadas en estado PROGRAMADA.`);
      }
      setEditTrip(null);
      setCreateOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando viaje', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Transporte, Rutas Multi-Parada y Mapas"
        subtitle={`Despacho de flota con GPS real en tiempo real, trazado OSRM, candado 1:1 de Notas de Entrega y Google Maps (${company?.shortName || ''})`}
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
        <StatTile label="En Ruta / Activos" value={String(companyTrips.filter((t) => t.status === 'EN_RUTA' || t.status === 'RETORNANDO').length)} tone="amber" />
        <StatTile label="Programados" value={String(companyTrips.filter((t) => t.status === 'PROGRAMADO').length)} tone="primary" />
        <StatTile label="Completados" value={String(companyTrips.filter((t) => t.status === 'COMPLETADO').length)} tone="emerald" />
        <StatTile label="Notas Listas p/ Despacho" value={String(availableNotes.length)} />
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
                    {focusedTrip.driverName} · {focusedTrip.vehicleName} ({focusedTrip.vehiclePlate})
                  </div>
                </div>
                <StatusBadge
                  label={focusedTrip.status}
                  tone={focusedTrip.status === 'COMPLETADO' ? 'emerald' : focusedTrip.status === 'CANCELADO' ? 'crimson' : 'amber'}
                />
              </div>

              <div className="rounded-xl bg-kalpe-surfaceAlt p-2.5 text-[11px]">
                <div><strong>Origen:</strong> {focusedTrip.originName} {focusedTrip.originAddress ? `(${focusedTrip.originAddress})` : ''}</div>
                <div><strong>Distancia / Tiempo:</strong> {focusedTrip.distanceKm || 0} km · {focusedTrip.estimatedMinutes || 0} min</div>
                <div><strong>Costos:</strong> Combustible {formatUsd(focusedTrip.fuelCostUsd || 0)} · Peajes {formatUsd(focusedTrip.tollCostUsd || 0)}</div>
              </div>

              {hasRealCoords(focusedTrip.driverLat, focusedTrip.driverLng) ? (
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
              ) : null}

              {/* Stop timeline */}
              <div className="max-h-40 space-y-1.5 overflow-y-auto">
                {(focusedTrip.stops || []).map((st) => (
                  <div key={st.stopId} className="flex items-center justify-between gap-2 rounded-xl border border-kalpe-border px-2.5 py-2">
                    <div className="min-w-0">
                      <div className="truncate font-bold">
                        #{st.order} {st.destinationName}
                      </div>
                      <div className="truncate text-[10px] text-kalpe-inkMuted">
                        {st.destinationType ? `[${st.destinationType}] · ` : ''}
                        {st.linkedDeliveryNoteCode ? `Nota: ${st.linkedDeliveryNoteCode} · ` : ''}
                        {st.address || 'Sin dirección'}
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
                                void updateTransportStopStatus(db, wsId, user, role, focusedTrip, st.stopId, 'LLEGADO', nowTimeHm()).then(() =>
                                  onNotify(`Parada #${st.order} marcada LLEGADO.`)
                                )
                              }
                              className="rounded-lg bg-kalpe-emerald p-1 text-white"
                              title="Marcar Llegado"
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() =>
                                void updateTransportStopStatus(
                                  db,
                                  wsId,
                                  user,
                                  role,
                                  focusedTrip,
                                  st.stopId,
                                  'OMITIDA',
                                  nowTimeHm(),
                                  'Reprogramado'
                                ).then(() => onNotify(`Parada #${st.order} omitida/reprogramada.`))
                              }
                              className="rounded-lg bg-kalpe-amber p-1 text-white"
                              title="Omitir / Reprogramar"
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
                      {liveTripId === focusedTrip.id ? 'Detener GPS en Vivo' : 'GPS en Vivo'}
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
                  href={buildGoogleMapsDirectionsUrl(
                    hasRealCoords(focusedTrip.driverLat, focusedTrip.driverLng)
                      ? focusedTrip.driverLat!
                      : hasRealCoords(focusedTrip.originLat, focusedTrip.originLng)
                        ? focusedTrip.originLat
                        : 0,
                    hasRealCoords(focusedTrip.driverLat, focusedTrip.driverLng)
                      ? focusedTrip.driverLng!
                      : hasRealCoords(focusedTrip.originLat, focusedTrip.originLng)
                        ? focusedTrip.originLng
                        : 0,
                    (focusedTrip.stops?.length
                      ? focusedTrip.stops
                      : [
                          {
                            latitude: focusedTrip.destinationLat,
                            longitude: focusedTrip.destinationLng,
                            address: focusedTrip.destinationAddress,
                            mapsUrl: focusedTrip.destinationMapsUrl,
                            destinationName: focusedTrip.destinationName,
                          },
                        ]
                    ).map((s) => {
                      const parsed = s.mapsUrl ? resolveGoogleMapsCoordsFromText(s.mapsUrl) : null;
                      const lat = hasRealCoords(s.latitude, s.longitude) ? s.latitude : parsed?.lat || 0;
                      const lng = hasRealCoords(s.latitude, s.longitude) ? s.longitude : parsed?.lng || 0;
                      return {
                        lat,
                        lng,
                        address: s.address || s.destinationName,
                        name: s.destinationName,
                      };
                    })
                  )}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary"
                >
                  <Navigation className="h-3.5 w-3.5 text-kalpe-teal" /> Navegar Google Maps <ExternalLink className="h-3 w-3" />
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

      <div data-tour-id="transport_search_input">
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar viaje, chofer, placa o destino...">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
          >
            <option value="TODOS">Estado: Todos</option>
            <option value="PROGRAMADO">Programado</option>
            <option value="EN_RUTA">En Ruta</option>
            <option value="LLEGO">En Destino</option>
            <option value="RETORNANDO">Retornando</option>
            <option value="COMPLETADO">Completado</option>
            <option value="CANCELADO">Cancelado</option>
          </select>
        </SearchFilterBar>
      </div>

      {filteredTrips.length === 0 ? (
        <EmptyState title="Sin viajes de transporte" subtitle="Programa rutas con mapa interactivo, GPS real, paradas múltiples y notas de entrega vinculadas." />
      ) : (
        <div className="space-y-2.5">
          {filteredTrips.map((t) => {
            const isSelected = focusedTrip?.id === t.id;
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
                <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Truck className="h-3.5 w-3.5 text-kalpe-primary" />
                      <span className="font-mono font-bold text-kalpe-primary">{t.tripCode}</span>
                      <StatusBadge label={t.status} tone={t.status === 'COMPLETADO' ? 'emerald' : t.status === 'CANCELADO' ? 'crimson' : 'amber'} />
                      {(t.stops?.length || 0) > 1 && <StatusBadge label={`${t.stops?.length} paradas`} tone="primary" />}
                      {t.linkedDocumentRef && <span className="font-mono text-[10px] text-kalpe-teal">Notas: {t.linkedDocumentRef}</span>}
                    </div>
                    <div className="font-bold">
                      {t.originName} → {t.destinationName}
                    </div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Chofer: {t.driverName} · Vehículo: {t.vehicleName} ({t.vehiclePlate}) · {t.tripDate || '—'} · Salida {t.departureTime || '—'}
                    </div>
                  </div>
                  <div className="flex flex-wrap gap-1.5" onClick={(e) => e.stopPropagation()}>
                    {t.status !== 'COMPLETADO' && t.status !== 'CANCELADO' && (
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
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'EN_RUTA', nowTimeHm()).then(() =>
                            onNotify('Viaje iniciado en ruta.')
                          )
                        }
                        className="rounded-lg bg-kalpe-amber px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Salir a Ruta
                      </button>
                    )}
                    {t.status === 'EN_RUTA' && (
                      <button
                        type="button"
                        onClick={() =>
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'LLEGO', nowTimeHm()).then(() =>
                            onNotify('Llegada registrada.')
                          )
                        }
                        className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                      >
                        Llegó a Destino
                      </button>
                    )}
                    {t.status === 'LLEGO' && (
                      <button
                        type="button"
                        onClick={() =>
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'RETORNANDO', nowTimeHm()).then(() =>
                            onNotify('Retornando a sede.')
                          )
                        }
                        className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                      >
                        Retornando
                      </button>
                    )}
                    {(t.status === 'LLEGO' || t.status === 'RETORNANDO') && (
                      <button
                        type="button"
                        onClick={() =>
                          void advanceTransportTripStatus(db, wsId, user, role, t, 'COMPLETADO', nowTimeHm()).then(() =>
                            onNotify('Viaje completado.')
                          )
                        }
                        className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                      >
                        Completar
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
                          onClick={() => setCancelTarget(t)}
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                          title="Cancelar viaje y liberar notas"
                        >
                          <Ban className="h-3.5 w-3.5" />
                        </button>
                      </>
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

      {/* Multi-stop trip builder modal */}
      <ModalDialog open={createOpen} title="Programar Ruta Multi-Parada con GPS Real" size="xl" onClose={() => setCreateOpen(false)}>
        <form onSubmit={handleSaveTrip} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Chofer *">
              <input required value={driverName} onChange={(e) => setDriverName(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Vehículo *">
              <input required value={vehicleName} onChange={(e) => setVehicleName(e.target.value)} placeholder="Ej: NPR / Van" className={inputCls} />
            </Field>
            <Field label="Placa">
              <input value={vehiclePlate} onChange={(e) => setVehiclePlate(e.target.value)} className={inputCls} />
            </Field>
          </div>

          {(driverBusy || plateBusy) && (
            <div className="flex items-center gap-2 rounded-xl bg-amber-50 p-3 text-xs font-bold text-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
              <AlertTriangle className="h-4 w-4 shrink-0" />
              {driverBusy ? `Aviso: ${driverName} ya tiene otro viaje activo EN RUTA. ` : ''}
              {plateBusy ? `Aviso: La placa ${vehiclePlate} está asignada a una ruta activa.` : ''}
            </div>
          )}

          <div className="space-y-2.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-[11px] font-extrabold uppercase text-kalpe-inkMuted">Modo de Punto de Salida</span>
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
                <button
                  type="button"
                  onClick={() => void snapOriginToCurrentGps(false)}
                  className="rounded-lg bg-kalpe-amber px-2.5 py-1 font-bold text-white"
                >
                  Permitir GPS / Reintentar
                </button>
              </div>
            )}
            <div className="grid gap-3 sm:grid-cols-4">
              <div className="sm:col-span-2">
                <Field label="Punto de Salida (Origen)">
                  <input value={originName} onChange={(e) => setOriginName(e.target.value)} className={inputCls} />
                </Field>
              </div>
              <Field label="Fecha / Hora Salida">
                <div className="flex gap-1.5">
                  <input type="date" value={tripDate} onChange={(e) => setTripDate(e.target.value)} className={inputCls} />
                  <input type="time" value={depTime} onChange={(e) => setDepTime(e.target.value)} className={inputCls} />
                </div>
              </Field>
              <div className="flex flex-col justify-end gap-1.5">
                <div className="flex gap-1.5">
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
                    <MapPin className="h-3.5 w-3.5" /> Mapa
                  </button>
                </div>
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-kalpe-inkMuted">
              <span className="truncate">
                <strong>Dirección de salida:</strong> {originAddress || 'Se usará tu ubicación GPS real al iniciar Google Maps'}
              </span>
              <span className="font-mono font-bold text-kalpe-teal">
                {hasRealCoords(originLat, originLng)
                  ? `GPS: ${originLat.toFixed(5)}, ${originLng.toFixed(5)}`
                  : 'Origen dinámico: Mi Ubicación GPS'}
              </span>
            </div>
          </div>

          {/* Stops builder */}
          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-xs font-extrabold uppercase text-kalpe-inkMuted">Paradas de la Ruta ({stopsDraft.length})</span>
              <button
                type="button"
                onClick={addStop}
                className="inline-flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primary"
              >
                <Route className="h-3.5 w-3.5" /> + Agregar Parada
              </button>
            </div>

            {stopsDraft.map((stop, idx) => {
              const stopHasGps = hasRealCoords(stop.latitude, stop.longitude);
              return (
                <div key={stop.stopId} className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surface p-3 text-xs">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className="font-mono font-extrabold text-kalpe-primary">Parada #{idx + 1}</span>
                      <select
                        value={stop.destinationType || 'CLIENTE'}
                        onChange={(e) =>
                          updateStop(stop.stopId, {
                            destinationType: e.target.value as TransportRouteStop['destinationType'],
                          })
                        }
                        className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px] font-bold"
                      >
                        <option value="CLIENTE">Cliente / Sede</option>
                        <option value="PROVEEDOR">Proveedor</option>
                        <option value="SERVICIO_ESPECIAL">Servicio Especial</option>
                        <option value="MANUAL">Destino Manual</option>
                      </select>
                    </div>
                    {stopsDraft.length > 1 && (
                      <button
                        type="button"
                        onClick={() => setStopsDraft((prev) => prev.filter((s) => s.stopId !== stop.stopId))}
                        className="text-[11px] font-bold text-kalpe-crimson hover:underline"
                      >
                        Quitar parada
                      </button>
                    )}
                  </div>

                  <div className="grid gap-2.5 sm:grid-cols-3">
                    {stop.destinationType !== 'MANUAL' && (
                      <Field
                        label={
                          stop.destinationType === 'PROVEEDOR'
                            ? 'Seleccionar Proveedor'
                            : stop.destinationType === 'SERVICIO_ESPECIAL'
                              ? 'Seleccionar Servicio Especial'
                              : 'Seleccionar Cliente / Sede'
                        }
                      >
                        {stop.destinationType === 'PROVEEDOR' ? (
                          <select
                            value=""
                            onChange={(e) => {
                              const sup = snapshot.suppliers.find((x) => x.id === e.target.value);
                              if (!sup) return;
                              const parsed = sup.mapsUrl ? resolveGoogleMapsCoordsFromText(sup.mapsUrl) : null;
                              updateStop(stop.stopId, {
                                destinationName: sup.name,
                                address: sup.address || '',
                                mapsUrl: sup.mapsUrl || '',
                                latitude: hasRealCoords(sup.latitude, sup.longitude) ? sup.latitude! : parsed?.lat || 0,
                                longitude: hasRealCoords(sup.latitude, sup.longitude) ? sup.longitude! : parsed?.lng || 0,
                              });
                            }}
                            className={inputCls}
                          >
                            <option value="">-- Cargar proveedor --</option>
                            {snapshot.suppliers.map((s) => (
                              <option key={s.id} value={s.id}>
                                {s.name}
                              </option>
                            ))}
                          </select>
                        ) : stop.destinationType === 'SERVICIO_ESPECIAL' ? (
                          <select
                            value=""
                            onChange={(e) => {
                              const sv = companySpecialServices.find((x) => x.id === e.target.value);
                              if (!sv) return;
                              const cli = companyClients.find((c) => normalizeSearch(c.name) === normalizeSearch(sv.clientName));
                              const parsedSv = sv.siteMapsUrl ? resolveGoogleMapsCoordsFromText(sv.siteMapsUrl) : null;
                              const parsedCli = cli?.mapsUrl ? resolveGoogleMapsCoordsFromText(cli.mapsUrl) : null;
                              const lat = hasRealCoords(sv.siteLatitude, sv.siteLongitude)
                                ? sv.siteLatitude!
                                : parsedSv?.lat || (hasRealCoords(cli?.latitude, cli?.longitude) ? cli!.latitude! : parsedCli?.lat || 0);
                              const lng = hasRealCoords(sv.siteLatitude, sv.siteLongitude)
                                ? sv.siteLongitude!
                                : parsedSv?.lng || (hasRealCoords(cli?.latitude, cli?.longitude) ? cli!.longitude! : parsedCli?.lng || 0);
                              updateStop(stop.stopId, {
                                destinationName: `${sv.clientName} — ${sv.serviceDescription}`,
                                address: sv.siteLocation || cli?.address || '',
                                mapsUrl: sv.siteMapsUrl || cli?.mapsUrl || '',
                                latitude: lat,
                                longitude: lng,
                              });
                            }}
                            className={inputCls}
                          >
                            <option value="">-- Cargar servicio especial --</option>
                            {companySpecialServices.map((sv) => (
                              <option key={sv.id} value={sv.id}>
                                {sv.serviceCode} · {sv.clientName} ({sv.serviceDescription})
                              </option>
                            ))}
                          </select>
                        ) : (
                          <select
                            value=""
                            onChange={(e) => {
                              const c = companyClients.find((x) => x.id === e.target.value);
                              if (!c) return;
                              const parsed = c.mapsUrl ? resolveGoogleMapsCoordsFromText(c.mapsUrl) : null;
                              updateStop(stop.stopId, {
                                destinationName: c.name,
                                address: c.address,
                                mapsUrl: c.mapsUrl || '',
                                latitude: hasRealCoords(c.latitude, c.longitude) ? c.latitude! : parsed?.lat || 0,
                                longitude: hasRealCoords(c.latitude, c.longitude) ? c.longitude! : parsed?.lng || 0,
                              });
                            }}
                            className={inputCls}
                          >
                            <option value="">-- Cargar sede --</option>
                            {companyClients.map((c) => (
                              <option key={c.id} value={c.id}>
                                {c.name}
                              </option>
                            ))}
                          </select>
                        )}
                      </Field>
                    )}

                    <Field label="Destino *">
                      <input
                        required
                        value={stop.destinationName}
                        onChange={(e) => updateStop(stop.stopId, { destinationName: e.target.value })}
                        placeholder="Nombre exacto del destino"
                        className={inputCls}
                      />
                    </Field>

                    <Field label="Vincular Nota de Entrega (Candado 1:1)">
                      <select
                        value={stop.linkedDeliveryNoteId}
                        onChange={(e) => {
                          const note = availableNotes.find((n) => n.id === e.target.value);
                          const matchedClient = note
                            ? companyClients.find((c) => normalizeSearch(c.name) === normalizeSearch(note.clientName))
                            : undefined;
                          updateStop(stop.stopId, {
                            linkedDeliveryNoteId: note?.id || '',
                            linkedDeliveryNoteCode: note?.controlNumber || '',
                            ...(note && !stop.destinationName ? { destinationName: note.clientName } : {}),
                            ...(matchedClient && !stop.address ? { address: matchedClient.address } : {}),
                            ...(matchedClient && !stopHasGps && hasRealCoords(matchedClient.latitude, matchedClient.longitude)
                              ? { latitude: matchedClient.latitude!, longitude: matchedClient.longitude!, mapsUrl: matchedClient.mapsUrl || '' }
                              : {}),
                          });
                        }}
                        className={inputCls}
                      >
                        <option value="">-- Sin nota vinculada --</option>
                        {availableNotes.map((n) => (
                          <option key={n.id} value={n.id}>
                            {n.controlNumber} — {n.clientName}
                          </option>
                        ))}
                      </select>
                    </Field>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <input
                      value={stop.address}
                      onChange={(e) => updateStop(stop.stopId, { address: e.target.value })}
                      placeholder="Dirección exacta de parada"
                      className={`${inputCls} flex-1`}
                    />
                    <button
                      type="button"
                      onClick={() => setPinTarget({ kind: 'STOP', stopId: stop.stopId })}
                      className={`inline-flex items-center gap-1 rounded-xl px-3 py-2 text-xs font-bold text-white ${
                        stopHasGps ? 'bg-kalpe-teal' : 'bg-kalpe-amber'
                      }`}
                    >
                      <MapPin className="h-3.5 w-3.5" />
                      {stopHasGps
                        ? `GPS: ${stop.latitude.toFixed(4)}, ${stop.longitude.toFixed(4)}`
                        : 'Ubicar Pin en Mapa'}
                    </button>
                  </div>
                </div>
              );
            })}
          </div>

          <InteractiveRouteWebMap
            originLat={originLat}
            originLng={originLng}
            originLabel={originName}
            points={draftMarkers}
            heightClass="h-56"
            onRouteComputed={(km, mins) => {
              setRouteDistanceKm(km);
              setRouteMinutes(mins);
            }}
          />

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Propósito">
              <input value={purpose} onChange={(e) => setPurpose(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Combustible USD">
              <input type="number" step="0.01" value={fuelUsd} onChange={(e) => setFuelUsd(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Peajes / Viáticos USD">
              <input type="number" step="0.01" value={tollUsd} onChange={(e) => setTollUsd(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Notas de ruta">
            <input value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} />
          </Field>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">
              Cancelar
            </button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Programando...' : 'Programar Viaje y Bloquear Notas'}
            </button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(cancelTarget)}
        title={`Cancelar viaje ${cancelTarget?.tripCode || ''}`}
        message="Al cancelar este viaje, todas las Notas de Entrega vinculadas volverán a quedar disponibles (SIN_DESPACHO) para otro despacho."
        confirmLabel="Cancelar viaje y liberar notas"
        danger
        onCancel={() => setCancelTarget(null)}
        onConfirm={() => void confirmCancelTrip()}
      />

      <LocationPinPickerModal
        open={Boolean(pinTarget)}
        initialLabel={pinTarget?.kind === 'ORIGIN' ? 'Ubicación de Origen / Salida' : 'Ubicación Exacta de Parada'}
        initialAddress={
          pinTarget?.kind === 'ORIGIN'
            ? originAddress
            : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.address || ''
        }
        initialMapsUrl={
          pinTarget?.kind === 'ORIGIN'
            ? ''
            : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.mapsUrl || ''
        }
        initialLat={
          pinTarget?.kind === 'ORIGIN'
            ? originLat
            : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.latitude || 0
        }
        initialLng={
          pinTarget?.kind === 'ORIGIN'
            ? originLng
            : stopsDraft.find((s) => pinTarget?.kind === 'STOP' && s.stopId === pinTarget.stopId)?.longitude || 0
        }
        onClose={() => setPinTarget(null)}
        onConfirm={(picked) => {
          if (pinTarget?.kind === 'ORIGIN') {
            setOriginAddress(picked.address);
            setOriginLat(picked.lat);
            setOriginLng(picked.lng);
          } else if (pinTarget?.kind === 'STOP') {
            updateStop(pinTarget.stopId, {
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
