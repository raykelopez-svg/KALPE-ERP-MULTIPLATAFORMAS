import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { Crosshair, ExternalLink, Layers, MapPin, Navigation, Search, X } from 'lucide-react';
import {
  distanceKmHaversine,
  getCurrentBrowserPosition,
  openExternalLink,
  resolveGoogleMapsCoordsFromText,
  resolveGoogleMapsLinkAsync,
} from '../../lib/formatters';

export interface MapMarkerPoint {
  id: string;
  label: string;
  subLabel?: string;
  lat: number;
  lng: number;
  tone: 'origin' | 'pending' | 'active' | 'done' | 'driver';
  orderNumber?: number;
}

interface InteractiveRouteWebMapProps {
  originLat: number;
  originLng: number;
  originLabel: string;
  points: MapMarkerPoint[];
  driverLat?: number;
  driverLng?: number;
  heightClass?: string;
  onRouteComputed?: (km: number, minutes: number) => void;
}

const DEFAULT_VIEWPORT_CENTER: L.LatLngTuple = [8.0, -66.0];
const DEFAULT_VIEWPORT_ZOOM = 6;

function isValidCoord(lat?: number, lng?: number): boolean {
  return (
    typeof lat === 'number' &&
    typeof lng === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    (Math.abs(lat) > 0.0001 || Math.abs(lng) > 0.0001)
  );
}

function makePinIcon(tone: MapMarkerPoint['tone'], labelText: string): L.DivIcon {
  const palette: Record<MapMarkerPoint['tone'], { bg: string; ring: string }> = {
    origin: { bg: '#0F766E', ring: '#99F6E4' },
    pending: { bg: '#1B365D', ring: '#BFDBFE' },
    active: { bg: '#D97706', ring: '#FDE68A' },
    done: { bg: '#059669', ring: '#A7F3D0' },
    driver: { bg: '#DC2626', ring: '#FECACA' },
  };
  const { bg, ring } = palette[tone];
  return L.divIcon({
    className: 'kalpe-map-pin',
    html: `<div style="width:28px;height:28px;border-radius:9999px;background:${bg};border:3px solid ${ring};color:#fff;font-weight:800;font-size:11px;display:flex;align-items:center;justify-content:center;box-shadow:0 3px 10px rgba(0,0,0,0.35);">${labelText}</div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
  });
}

export function InteractiveRouteWebMap({
  originLat,
  originLng,
  originLabel,
  points,
  driverLat,
  driverLng,
  heightClass = 'h-80',
  onRouteComputed,
}: InteractiveRouteWebMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layerGroupRef = useRef<L.LayerGroup | null>(null);
  const tileLayerRef = useRef<L.TileLayer | null>(null);
  const [tileMode, setTileMode] = useState<'OSM' | 'SAT'>('OSM');
  const [routeSummary, setRouteSummary] = useState<{ km: number; mins: number; source: 'OSRM' | 'LINEA' } | null>(null);

  const hasOrigin = isValidCoord(originLat, originLng);
  const hasDriver = isValidCoord(driverLat, driverLng);

  const validStops = useMemo(
    () => points.filter((p) => isValidCoord(p.lat, p.lng)),
    [points]
  );

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;
    const initialCenter: L.LatLngTuple = hasOrigin
      ? [originLat, originLng]
      : hasDriver && driverLat !== undefined && driverLng !== undefined
        ? [driverLat, driverLng]
        : validStops[0]
          ? [validStops[0].lat, validStops[0].lng]
          : DEFAULT_VIEWPORT_CENTER;
    const initialZoom = hasOrigin || hasDriver || validStops.length > 0 ? 12 : DEFAULT_VIEWPORT_ZOOM;

    const map = L.map(containerRef.current, {
      center: initialCenter,
      zoom: initialZoom,
      zoomControl: true,
    });
    const tiles = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap',
      maxZoom: 19,
    }).addTo(map);
    const group = L.layerGroup().addTo(map);

    mapRef.current = map;
    tileLayerRef.current = tiles;
    layerGroupRef.current = group;

    return () => {
      map.remove();
      mapRef.current = null;
      tileLayerRef.current = null;
      layerGroupRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !tileLayerRef.current) return;
    tileLayerRef.current.setUrl(
      tileMode === 'SAT'
        ? 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'
        : 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png'
    );
  }, [tileMode]);

  useEffect(() => {
    const map = mapRef.current;
    const group = layerGroupRef.current;
    if (!map || !group) return;

    group.clearLayers();
    const boundsPts: L.LatLngTuple[] = [];
    const routeWaypoints: L.LatLngTuple[] = [];

    if (hasOrigin) {
      L.marker([originLat, originLng], {
        icon: makePinIcon('origin', 'S'),
      })
        .bindPopup(`<strong>Origen:</strong> ${originLabel}`)
        .addTo(group);
      boundsPts.push([originLat, originLng]);
      routeWaypoints.push([originLat, originLng]);
    } else if (hasDriver && driverLat !== undefined && driverLng !== undefined) {
      routeWaypoints.push([driverLat, driverLng]);
    }

    validStops.forEach((pt, idx) => {
      L.marker([pt.lat, pt.lng], {
        icon: makePinIcon(pt.tone, String(pt.orderNumber || idx + 1)),
      })
        .bindPopup(`<strong>${pt.label}</strong>${pt.subLabel ? `<br/>${pt.subLabel}` : ''}`)
        .addTo(group);
      boundsPts.push([pt.lat, pt.lng]);
      routeWaypoints.push([pt.lat, pt.lng]);
    });

    if (hasDriver && driverLat !== undefined && driverLng !== undefined) {
      L.marker([driverLat, driverLng], {
        icon: makePinIcon('driver', '🚚'),
      })
        .bindPopup('<strong>Ubicación GPS Chofer</strong>')
        .addTo(group);
      boundsPts.push([driverLat, driverLng]);
    }

    if (boundsPts.length > 1) {
      map.fitBounds(L.latLngBounds(boundsPts), { padding: [36, 36], maxZoom: 15 });
    } else if (boundsPts.length === 1) {
      map.setView(boundsPts[0], 14);
    } else {
      map.setView(DEFAULT_VIEWPORT_CENTER, DEFAULT_VIEWPORT_ZOOM);
    }

    if (routeWaypoints.length < 2) {
      setRouteSummary(null);
      return;
    }

    let cancelled = false;
    const coordStr = routeWaypoints.map(([la, ln]) => `${ln},${la}`).join(';');

    fetch(`https://router.project-osrm.org/route/v1/driving/${coordStr}?overview=full&geometries=geojson`)
      .then((r) => (r.ok ? r.json() : Promise.reject(new Error('osrm'))))
      .then((data) => {
        if (cancelled) return;
        const route = data?.routes?.[0];
        if (!route?.geometry?.coordinates?.length) throw new Error('no route');
        const latLngs: L.LatLngTuple[] = route.geometry.coordinates.map(
          ([lng, lat]: [number, number]) => [lat, lng]
        );
        L.polyline(latLngs, { color: '#0F766E', weight: 4, opacity: 0.85 }).addTo(group);
        const km = Number((route.distance / 1000).toFixed(2));
        const mins = Math.max(1, Math.round(route.duration / 60));
        setRouteSummary({ km, mins, source: 'OSRM' });
        onRouteComputed?.(km, mins);
      })
      .catch(() => {
        if (cancelled) return;
        L.polyline(routeWaypoints, { color: '#1B365D', weight: 3, dashArray: '6 6', opacity: 0.8 }).addTo(group);
        let km = 0;
        for (let i = 1; i < routeWaypoints.length; i++) {
          km += distanceKmHaversine(
            routeWaypoints[i - 1][0],
            routeWaypoints[i - 1][1],
            routeWaypoints[i][0],
            routeWaypoints[i][1]
          );
        }
        const roundedKm = Number(km.toFixed(2));
        const mins = Math.max(5, Math.round((roundedKm / 38) * 60));
        setRouteSummary({ km: roundedKm, mins, source: 'LINEA' });
        onRouteComputed?.(roundedKm, mins);
      });

    return () => {
      cancelled = true;
    };
  }, [originLat, originLng, originLabel, hasOrigin, hasDriver, validStops, driverLat, driverLng, onRouteComputed]);

  const noCoordsYet = !hasOrigin && !hasDriver && validStops.length === 0;

  return (
    <div className="relative isolate z-0 overflow-hidden rounded-2xl border border-kalpe-border dark:border-slate-800">
      <div ref={containerRef} className={`${heightClass} w-full z-0`} />
      <div className="pointer-events-none absolute left-3 top-3 z-[20] flex flex-wrap gap-2">
        {routeSummary && (
          <div className="pointer-events-auto rounded-lg bg-slate-900/85 px-2.5 py-1 text-[11px] font-bold text-white shadow">
            Ruta ({routeSummary.source}): {routeSummary.km} km · ~{routeSummary.mins} min
          </div>
        )}
        {noCoordsYet && (
          <div className="pointer-events-auto rounded-lg bg-amber-600/95 px-2.5 py-1 text-[11px] font-bold text-white shadow">
            Sin coordenadas GPS fijadas aún · Usa «Mi GPS» o marca un Pin en el mapa
          </div>
        )}
      </div>
      <button
        type="button"
        onClick={() => setTileMode((m) => (m === 'OSM' ? 'SAT' : 'OSM'))}
        className="absolute right-3 top-3 z-[20] inline-flex items-center gap-1 rounded-lg bg-white/95 px-2.5 py-1.5 text-xs font-bold text-slate-800 shadow hover:bg-white"
      >
        <Layers className="h-3.5 w-3.5" />
        {tileMode === 'OSM' ? 'Satélite' : 'Calles'}
      </button>
    </div>
  );
}

export interface PickedLocation {
  address: string;
  mapsUrl: string;
  lat: number;
  lng: number;
}

interface LocationPinPickerModalProps {
  open: boolean;
  title?: string;
  initialLabel?: string;
  initialAddress?: string;
  initialMapsUrl?: string;
  initialLat?: number;
  initialLng?: number;
  onClose: () => void;
  onConfirm?: (picked: PickedLocation) => void;
  onSelect?: (picked: PickedLocation) => void;
}

interface PlaceCandidate {
  displayName: string;
  lat: number;
  lng: number;
}

export function LocationPinPickerModal({
  open,
  title,
  initialLabel = 'Seleccionar Ubicación en Mapa',
  initialAddress = '',
  initialMapsUrl = '',
  initialLat = 0,
  initialLng = 0,
  onClose,
  onConfirm,
  onSelect,
}: LocationPinPickerModalProps) {
  const modalTitle = title || initialLabel;
  const mapElRef = useRef<HTMLDivElement | null>(null);
  const mapObjRef = useRef<L.Map | null>(null);
  const markerRef = useRef<L.Marker | null>(null);

  const [lat, setLat] = useState(0);
  const [lng, setLng] = useState(0);
  const [hasPin, setHasPin] = useState(false);
  const [address, setAddress] = useState(initialAddress);
  const [mapsInput, setMapsInput] = useState(initialMapsUrl);
  const [searchQuery, setSearchQuery] = useState('');
  const [countryScope, setCountryScope] = useState<'ve' | 'all'>('ve');
  const [results, setResults] = useState<PlaceCandidate[]>([]);
  const [searching, setSearching] = useState(false);
  const [gpsStatus, setGpsStatus] = useState<string>('');

  const placeOrMoveMarker = (nextLat: number, nextLng: number, nextAddress?: string, zoom = 16, preserveMapsUrl = false) => {
    const fLat = Number(nextLat.toFixed(6));
    const fLng = Number(nextLng.toFixed(6));
    setLat(fLat);
    setLng(fLng);
    setHasPin(true);
    if (!preserveMapsUrl) {
      setMapsInput(`https://www.google.com/maps?q=${fLat},${fLng}`);
    }
    if (nextAddress && !/^https?:\/\//i.test(nextAddress.trim())) {
      setAddress(nextAddress.slice(0, 220));
    }
    const map = mapObjRef.current;
    if (map) {
      if (!markerRef.current) {
        const m = L.marker([fLat, fLng], {
          draggable: true,
          icon: makePinIcon('driver', '📍'),
        }).addTo(map);
        m.on('dragend', () => {
          const pos = m.getLatLng();
          void reverseUpdate(pos.lat, pos.lng);
        });
        markerRef.current = m;
      } else {
        markerRef.current.setLatLng([fLat, fLng]);
      }
      map.setView([fLat, fLng], zoom);
    }
  };

  const reverseUpdate = async (nextLat: number, nextLng: number) => {
    const fLat = Number(nextLat.toFixed(6));
    const fLng = Number(nextLng.toFixed(6));
    setLat(fLat);
    setLng(fLng);
    setHasPin(true);
    setMapsInput(`https://www.google.com/maps?q=${fLat},${fLng}`);
    try {
      const res = await fetch(
        `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${fLat}&lon=${fLng}`
      );
      if (res.ok) {
        const data = await res.json();
        if (data?.display_name) setAddress(String(data.display_name).slice(0, 220));
      }
    } catch {
      // Offline fallback keeps coords only
    }
  };

  useEffect(() => {
    if (!open || !mapElRef.current) return;
    let cancelled = false;

    const parsed = resolveGoogleMapsCoordsFromText(initialMapsUrl || '');
    const initValid = parsed
      ? { lat: parsed.lat, lng: parsed.lng }
      : isValidCoord(initialLat, initialLng)
        ? { lat: initialLat, lng: initialLng }
        : null;

    setAddress(initialAddress || '');
    setMapsInput(initialMapsUrl || '');
    setResults([]);
    setGpsStatus('');

    const map = L.map(mapElRef.current, {
      center: initValid ? [initValid.lat, initValid.lng] : DEFAULT_VIEWPORT_CENTER,
      zoom: initValid ? 15 : DEFAULT_VIEWPORT_ZOOM,
    });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap',
      maxZoom: 19,
    }).addTo(map);

    mapObjRef.current = map;
    markerRef.current = null;

    if (initValid) {
      setLat(initValid.lat);
      setLng(initValid.lng);
      setHasPin(true);
      const marker = L.marker([initValid.lat, initValid.lng], {
        draggable: true,
        icon: makePinIcon('driver', '📍'),
      }).addTo(map);
      marker.on('dragend', () => {
        const pos = marker.getLatLng();
        void reverseUpdate(pos.lat, pos.lng);
      });
      markerRef.current = marker;
    } else {
      setLat(0);
      setLng(0);
      setHasPin(false);
      // Automatically try user's real device GPS when no initial coordinates exist
      setGpsStatus('Obteniendo tu ubicación GPS actual...');
      void getCurrentBrowserPosition()
        .then(async (pos) => {
          if (cancelled) return;
          let resolvedAddr = '';
          try {
            const res = await fetch(
              `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${pos.lat}&lon=${pos.lng}`
            );
            if (res.ok) {
              const data = await res.json();
              if (data?.display_name) resolvedAddr = String(data.display_name).slice(0, 220);
            }
          } catch {
            // Keep coords
          }
          if (cancelled) return;
          placeOrMoveMarker(pos.lat, pos.lng, resolvedAddr || undefined, 16);
          setGpsStatus('Ubicación GPS actual detectada automáticamente.');
        })
        .catch(() => {
          if (cancelled) return;
          setGpsStatus('No se detectó GPS automático. Haz clic en el mapa, busca tu dirección o pulsa «Mi GPS».');
        });
    }

    map.on('click', (ev: L.LeafletMouseEvent) => {
      if (!markerRef.current) {
        const m = L.marker(ev.latlng, {
          draggable: true,
          icon: makePinIcon('driver', '📍'),
        }).addTo(map);
        m.on('dragend', () => {
          const pos = m.getLatLng();
          void reverseUpdate(pos.lat, pos.lng);
        });
        markerRef.current = m;
      } else {
        markerRef.current.setLatLng(ev.latlng);
      }
      void reverseUpdate(ev.latlng.lat, ev.latlng.lng);
    });

    setTimeout(() => map.invalidateSize(), 120);

    return () => {
      cancelled = true;
      map.remove();
      mapObjRef.current = null;
      markerRef.current = null;
    };
  }, [open]);

  const handleSearch = async () => {
    const q = searchQuery.trim();
    if (!q) return;
    const directCoords = resolveGoogleMapsCoordsFromText(q);
    if (directCoords) {
      placeOrMoveMarker(directCoords.lat, directCoords.lng, address || q);
      return;
    }
    setSearching(true);
    try {
      const cc = countryScope === 've' ? '&countrycodes=ve' : '';
      const res = await fetch(
        `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=${encodeURIComponent(q)}${cc}`
      );
      if (res.ok) {
        const list = (await res.json()) as Array<{ display_name: string; lat: string; lon: string }>;
        if (list.length > 0) {
          setResults(
            list.map((it) => ({
              displayName: it.display_name,
              lat: Number(it.lat),
              lng: Number(it.lon),
            }))
          );
          setSearching(false);
          return;
        }
      }
      const pRes = await fetch(
        `https://photon.komoot.io/api/?limit=6&q=${encodeURIComponent(countryScope === 've' ? `${q} Venezuela` : q)}`
      );
      if (pRes.ok) {
        const pData = await pRes.json();
        const feats = Array.isArray(pData?.features) ? pData.features : [];
        setResults(
          feats.map(
            (f: {
              geometry: { coordinates: [number, number] };
              properties: { name?: string; city?: string; country?: string };
            }) => ({
              displayName: [f.properties?.name, f.properties?.city, f.properties?.country].filter(Boolean).join(', '),
              lat: Number(f.geometry.coordinates[1]),
              lng: Number(f.geometry.coordinates[0]),
            })
          )
        );
      }
    } finally {
      setSearching(false);
    }
  };

  const handleParseUrl = async () => {
    const raw = mapsInput.trim();
    if (!raw) return;
    setGpsStatus('Resolviendo enlace de Google Maps...');
    const resolved = await resolveGoogleMapsLinkAsync(raw);
    if (resolved.lat !== null && resolved.lng !== null) {
      placeOrMoveMarker(resolved.lat, resolved.lng, undefined, 16, true);
      if (resolved.finalUrl && resolved.finalUrl !== raw) {
        setMapsInput(resolved.finalUrl);
      }
      if (!address.trim() || /^https?:\/\//i.test(address.trim())) {
        try {
          const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${resolved.lat}&lon=${resolved.lng}`);
          if (res.ok) {
            const data = await res.json();
            if (data?.display_name) setAddress(String(data.display_name).slice(0, 220));
          }
        } catch {
          // Keep coords
        }
      }
      setGpsStatus(`Enlace resuelto correctamente (${resolved.lat.toFixed(5)}, ${resolved.lng.toFixed(5)}).`);
    } else if (/^https?:\/\//i.test(raw)) {
      setGpsStatus('Enlace guardado. Puedes confirmar con el enlace directo o tocar el mapa para fijar el pin.');
    } else {
      setGpsStatus('No se detectaron coordenadas válidas en el texto pegado.');
    }
  };

  const handleUseMyLocation = async () => {
    setGpsStatus('Obteniendo ubicación GPS actual...');
    try {
      const pos = await getCurrentBrowserPosition();
      let resolvedAddr = '';
      try {
        const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${pos.lat}&lon=${pos.lng}`);
        if (res.ok) {
          const data = await res.json();
          if (data?.display_name) resolvedAddr = String(data.display_name).slice(0, 220);
        }
      } catch {
        // Offline fallback uses coords only
      }
      placeOrMoveMarker(pos.lat, pos.lng, resolvedAddr || undefined);
      setGpsStatus(
        pos.source === 'NETWORK'
          ? `Ubicación estimada por red (${pos.lat}, ${pos.lng}). Arrastra el pin para afinar.`
          : resolvedAddr
          ? 'Ubicación GPS fijada.'
          : `GPS fijado (${pos.lat}, ${pos.lng}).`
      );
    } catch (err) {
      setGpsStatus(err instanceof Error ? err.message : 'No se pudo obtener la señal GPS.');
    }
  };

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-[1100] flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
      <div className="flex max-h-[92vh] w-full max-w-3xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-3.5 dark:border-slate-800">
          <div className="flex items-center gap-2">
            <MapPin className="h-5 w-5 text-kalpe-teal" />
            <div>
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-slate-100">{modalTitle}</h3>
              <p className="text-[11px] text-kalpe-inkMuted">Haz clic en el mapa, usa tu GPS actual o busca una dirección exacta</p>
            </div>
          </div>
          <button type="button" onClick={onClose} className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800">
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-3 overflow-y-auto p-4">
          <div className="flex flex-wrap gap-2">
            <div className="flex flex-1 items-center gap-2 rounded-xl border border-kalpe-border bg-slate-50 px-3 py-1.5 dark:border-slate-700 dark:bg-slate-800">
              <Search className="h-4 w-4 text-slate-400" />
              <input
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && void handleSearch()}
                placeholder="Buscar zona, avenida, centro comercial o coordenadas..."
                className="w-full bg-transparent text-xs outline-none dark:text-slate-100"
              />
            </div>
            <select
              value={countryScope}
              onChange={(e) => setCountryScope(e.target.value as 've' | 'all')}
              className="rounded-xl border border-kalpe-border bg-white px-2.5 py-1.5 text-xs font-bold dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <option value="ve">Venezuela</option>
              <option value="all">Global</option>
            </select>
            <button
              type="button"
              onClick={() => void handleSearch()}
              disabled={searching}
              className="rounded-xl bg-kalpe-teal px-3 py-1.5 text-xs font-bold text-white hover:opacity-90"
            >
              {searching ? 'Buscando...' : 'Buscar'}
            </button>
            <button
              type="button"
              onClick={() => void handleUseMyLocation()}
              className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 text-xs font-bold dark:border-slate-700"
            >
              <Crosshair className="h-3.5 w-3.5" /> Mi GPS
            </button>
          </div>

          {gpsStatus && (
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-100 px-3 py-1.5 text-[11px] font-medium text-slate-700 dark:bg-slate-800 dark:text-slate-200">
              <span>{gpsStatus}</span>
              {typeof window !== 'undefined' && window.kalpeDesktop?.platform === 'win32' && (
                <button
                  type="button"
                  onClick={() => openExternalLink('ms-settings:privacy-location')}
                  className="rounded-lg border border-kalpe-border bg-white px-2 py-0.5 text-[10px] font-bold text-kalpe-primary hover:underline dark:bg-slate-900"
                >
                  Privacidad Ubicación Windows
                </button>
              )}
            </div>
          )}

          {results.length > 0 && (
            <div className="max-h-32 overflow-y-auto rounded-xl border border-kalpe-border bg-slate-50 p-1.5 dark:border-slate-700 dark:bg-slate-800/70">
              {results.map((r, i) => (
                <button
                  key={i}
                  type="button"
                  onClick={() => {
                    placeOrMoveMarker(r.lat, r.lng, r.displayName);
                    setResults([]);
                  }}
                  className="block w-full rounded-lg px-2.5 py-1.5 text-left text-xs hover:bg-white dark:hover:bg-slate-700"
                >
                  {r.displayName}
                </button>
              ))}
            </div>
          )}

          <div className="relative isolate z-0 overflow-hidden rounded-xl border border-kalpe-border dark:border-slate-700">
            <div ref={mapElRef} className="h-72 w-full" />
          </div>

          <div className="grid gap-3 md:grid-cols-2">
            <div>
              <label className="text-[11px] font-bold text-kalpe-inkMuted">Dirección descriptiva (no se cruza con el enlace)</label>
              <input
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="Ej. Av. Principal, Edificio o Referencia"
                className="mt-1 w-full rounded-xl border border-kalpe-border bg-white px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800"
              />
            </div>
            <div>
              <label className="text-[11px] font-bold text-kalpe-inkMuted">Link Google Maps / Coordenadas (soporta maps.app.goo.gl)</label>
              <div className="mt-1 flex gap-1.5">
                <input
                  value={mapsInput}
                  onChange={(e) => setMapsInput(e.target.value)}
                  onPaste={(e) => {
                    const pasted = e.clipboardData.getData('text');
                    if (pasted && /^https?:\/\//i.test(pasted.trim())) {
                      setTimeout(() => void handleParseUrl(), 60);
                    }
                  }}
                  placeholder="Pegar enlace Google Maps o Lat, Lng"
                  className="w-full rounded-xl border border-kalpe-border bg-white px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800"
                />
                <button
                  type="button"
                  onClick={() => void handleParseUrl()}
                  className="rounded-xl bg-slate-200 px-2.5 text-xs font-bold text-slate-800 dark:bg-slate-700 dark:text-slate-100"
                >
                  Resolver
                </button>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-100 px-3 py-2 text-xs dark:bg-slate-800">
            <span className="font-mono font-bold">
              {hasPin ? `Lat: ${lat.toFixed(6)} · Lng: ${lng.toFixed(6)}` : 'Sin pin seleccionado — toca el mapa, pega un link o usa «Mi GPS»'}
            </span>
            {(hasPin || mapsInput.trim()) && (
              <button
                type="button"
                onClick={() => openExternalLink(mapsInput.trim() || `https://www.google.com/maps?q=${lat},${lng}`)}
                className="inline-flex items-center gap-1 font-bold text-kalpe-teal hover:underline"
              >
                <Navigation className="h-3.5 w-3.5" /> Abrir Google Maps <ExternalLink className="h-3 w-3" />
              </button>
            )}
          </div>
        </div>

        <div className="flex justify-end gap-2 border-t border-kalpe-border px-5 py-3 dark:border-slate-800">
          <button type="button" onClick={onClose} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-bold dark:border-slate-700">
            Cancelar
          </button>
          <button
            type="button"
            disabled={!hasPin && !address.trim() && !mapsInput.trim()}
            onClick={() => {
              const cleanAddr = /^https?:\/\//i.test(address.trim()) ? '' : address.trim();
              const picked: PickedLocation = {
                address: cleanAddr || (hasPin ? `${lat.toFixed(5)}, ${lng.toFixed(5)}` : 'Ubicación por enlace Google Maps'),
                mapsUrl: mapsInput.trim() || (hasPin ? `https://www.google.com/maps?q=${lat},${lng}` : ''),
                lat: hasPin ? lat : 0,
                lng: hasPin ? lng : 0,
              };
              onConfirm?.(picked);
              onSelect?.(picked);
              onClose();
            }}
            className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white disabled:opacity-50"
          >
            Confirmar Ubicación
          </button>
        </div>
      </div>
    </div>
  );
}
