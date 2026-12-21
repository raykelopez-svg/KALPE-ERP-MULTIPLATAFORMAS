import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { Crosshair, ExternalLink, Layers, MapPin, Navigation, Search, X } from 'lucide-react';
import { distanceKmHaversine, resolveGoogleMapsCoordsFromText } from '../../lib/formatters';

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

  const validStops = useMemo(
    () => points.filter((p) => Number.isFinite(p.lat) && Number.isFinite(p.lng) && (p.lat !== 0 || p.lng !== 0)),
    [points]
  );

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;
    const map = L.map(containerRef.current, {
      center: [originLat || 10.4806, originLng || -66.9036],
      zoom: 12,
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
    const safeOriginLat = originLat || 10.4806;
    const safeOriginLng = originLng || -66.9036;

    const originMarker = L.marker([safeOriginLat, safeOriginLng], {
      icon: makePinIcon('origin', 'S'),
    }).bindPopup(`<strong>Origen:</strong> ${originLabel}`);
    originMarker.addTo(group);
    boundsPts.push([safeOriginLat, safeOriginLng]);

    validStops.forEach((pt, idx) => {
      const m = L.marker([pt.lat, pt.lng], {
        icon: makePinIcon(pt.tone, String(pt.orderNumber || idx + 1)),
      }).bindPopup(`<strong>${pt.label}</strong>${pt.subLabel ? `<br/>${pt.subLabel}` : ''}`);
      m.addTo(group);
      boundsPts.push([pt.lat, pt.lng]);
    });

    if (driverLat && driverLng && (driverLat !== 0 || driverLng !== 0)) {
      L.marker([driverLat, driverLng], {
        icon: makePinIcon('driver', '🚚'),
      })
        .bindPopup('<strong>Ubicación GPS Chofer</strong>')
        .addTo(group);
      boundsPts.push([driverLat, driverLng]);
    }

    if (boundsPts.length > 1) {
      map.fitBounds(L.latLngBounds(boundsPts), { padding: [36, 36], maxZoom: 15 });
    } else {
      map.setView([safeOriginLat, safeOriginLng], 13);
    }

    if (validStops.length === 0) {
      setRouteSummary(null);
      return;
    }

    // Fetch real road route via OSRM with clean Haversine fallback
    let cancelled = false;
    const allWaypoints = [[safeOriginLat, safeOriginLng], ...validStops.map((s) => [s.lat, s.lng])];
    const coordStr = allWaypoints.map(([la, ln]) => `${ln},${la}`).join(';');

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
        const lineLatLngs: L.LatLngTuple[] = allWaypoints.map(([la, ln]) => [la, ln]);
        L.polyline(lineLatLngs, { color: '#1B365D', weight: 3, dashArray: '6 6', opacity: 0.8 }).addTo(group);
        let km = 0;
        for (let i = 1; i < allWaypoints.length; i++) {
          km += distanceKmHaversine(
            allWaypoints[i - 1][0],
            allWaypoints[i - 1][1],
            allWaypoints[i][0],
            allWaypoints[i][1]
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
  }, [originLat, originLng, originLabel, validStops, driverLat, driverLng, onRouteComputed]);

  return (
    <div className="relative overflow-hidden rounded-2xl border border-kalpe-border dark:border-slate-800">
      <div ref={containerRef} className={`${heightClass} w-full z-0`} />
      <div className="pointer-events-none absolute left-3 top-3 z-[400] flex flex-wrap gap-2">
        {routeSummary && (
          <div className="pointer-events-auto rounded-lg bg-slate-900/85 px-2.5 py-1 text-[11px] font-bold text-white shadow">
            Ruta ({routeSummary.source}): {routeSummary.km} km · ~{routeSummary.mins} min
          </div>
        )}
      </div>
      <button
        type="button"
        onClick={() => setTileMode((m) => (m === 'OSM' ? 'SAT' : 'OSM'))}
        className="absolute right-3 top-3 z-[400] inline-flex items-center gap-1 rounded-lg bg-white/95 px-2.5 py-1.5 text-xs font-bold text-slate-800 shadow hover:bg-white"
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
  initialLat = 10.4806,
  initialLng = -66.9036,
  onClose,
  onConfirm,
  onSelect,
}: LocationPinPickerModalProps) {
  const modalTitle = title || initialLabel;
  const mapElRef = useRef<HTMLDivElement | null>(null);
  const mapObjRef = useRef<L.Map | null>(null);
  const markerRef = useRef<L.Marker | null>(null);

  const [lat, setLat] = useState(initialLat || 10.4806);
  const [lng, setLng] = useState(initialLng || -66.9036);
  const [address, setAddress] = useState(initialAddress);
  const [mapsInput, setMapsInput] = useState(initialMapsUrl);
  const [searchQuery, setSearchQuery] = useState('');
  const [countryScope, setCountryScope] = useState<'ve' | 'all'>('ve');
  const [results, setResults] = useState<PlaceCandidate[]>([]);
  const [searching, setSearching] = useState(false);
  const [gpsStatus, setGpsStatus] = useState<string>('');

  useEffect(() => {
    if (!open) return;
    const parsed = resolveGoogleMapsCoordsFromText(initialMapsUrl || '');
    const startLat = parsed?.lat ?? (initialLat || 10.4806);
    const startLng = parsed?.lng ?? (initialLng || -66.9036);
    setLat(startLat);
    setLng(startLng);
    setAddress(initialAddress || '');
    setMapsInput(initialMapsUrl || '');
    setResults([]);
  }, [open, initialAddress, initialMapsUrl, initialLat, initialLng]);

  useEffect(() => {
    if (!open || !mapElRef.current) return;
    const map = L.map(mapElRef.current, {
      center: [lat, lng],
      zoom: 14,
    });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap',
      maxZoom: 19,
    }).addTo(map);

    const marker = L.marker([lat, lng], {
      draggable: true,
      icon: makePinIcon('driver', '📍'),
    }).addTo(map);

    const updateFromCoords = async (nextLat: number, nextLng: number) => {
      const fLat = Number(nextLat.toFixed(6));
      const fLng = Number(nextLng.toFixed(6));
      setLat(fLat);
      setLng(fLng);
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
        // Ignore reverse geocode failure offline
      }
    };

    marker.on('dragend', () => {
      const pos = marker.getLatLng();
      void updateFromCoords(pos.lat, pos.lng);
    });
    map.on('click', (ev: L.LeafletMouseEvent) => {
      marker.setLatLng(ev.latlng);
      void updateFromCoords(ev.latlng.lat, ev.latlng.lng);
    });

    mapObjRef.current = map;
    markerRef.current = marker;

    setTimeout(() => map.invalidateSize(), 120);

    return () => {
      map.remove();
      mapObjRef.current = null;
      markerRef.current = null;
    };
  }, [open]);

  const moveMarkerTo = (nextLat: number, nextLng: number, nextAddress?: string) => {
    const fLat = Number(nextLat.toFixed(6));
    const fLng = Number(nextLng.toFixed(6));
    setLat(fLat);
    setLng(fLng);
    setMapsInput(`https://www.google.com/maps?q=${fLat},${fLng}`);
    if (nextAddress) setAddress(nextAddress.slice(0, 220));
    if (markerRef.current && mapObjRef.current) {
      markerRef.current.setLatLng([fLat, fLng]);
      mapObjRef.current.setView([fLat, fLng], 16);
    }
  };

  const handleSearch = async () => {
    const q = searchQuery.trim();
    if (!q) return;
    const directCoords = resolveGoogleMapsCoordsFromText(q);
    if (directCoords) {
      moveMarkerTo(directCoords.lat, directCoords.lng, address || q);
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
          feats.map((f: { geometry: { coordinates: [number, number] }; properties: { name?: string; city?: string; country?: string } }) => ({
            displayName: [f.properties?.name, f.properties?.city, f.properties?.country].filter(Boolean).join(', '),
            lat: Number(f.geometry.coordinates[1]),
            lng: Number(f.geometry.coordinates[0]),
          }))
        );
      }
    } finally {
      setSearching(false);
    }
  };

  const handleParseUrl = () => {
    const coords = resolveGoogleMapsCoordsFromText(mapsInput);
    if (coords) moveMarkerTo(coords.lat, coords.lng);
  };

  const handleUseMyLocation = () => {
    if (!navigator.geolocation) {
      setGpsStatus('Este dispositivo o navegador no soporta geolocalización GPS.');
      return;
    }
    setGpsStatus('Obteniendo ubicación GPS actual...');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const fLat = Number(pos.coords.latitude.toFixed(6));
        const fLng = Number(pos.coords.longitude.toFixed(6));
        let resolvedAddr = '';
        try {
          const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${fLat}&lon=${fLng}`);
          if (res.ok) {
            const data = await res.json();
            if (data?.display_name) resolvedAddr = String(data.display_name).slice(0, 220);
          }
        } catch {
          // Offline fallback uses coords only
        }
        moveMarkerTo(fLat, fLng, resolvedAddr || undefined);
        setGpsStatus(resolvedAddr ? 'Ubicación GPS fijada.' : `GPS fijado (${fLat}, ${fLng}).`);
      },
      (err) => {
        setGpsStatus(
          err.code === 1
            ? 'Permiso de ubicación denegado. Autoriza el acceso GPS en tu navegador o sistema.'
            : 'No se pudo obtener la señal GPS. Verifica que la ubicación esté encendida.'
        );
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 5000 }
    );
  };

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
      <div className="flex max-h-[92vh] w-full max-w-3xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-3.5 dark:border-slate-800">
          <div className="flex items-center gap-2">
            <MapPin className="h-5 w-5 text-kalpe-teal" />
            <div>
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-slate-100">{modalTitle}</h3>
              <p className="text-[11px] text-kalpe-inkMuted">Haz clic en el mapa, arrastra el pin o busca una dirección exacta</p>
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
              onClick={handleUseMyLocation}
              className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 text-xs font-bold dark:border-slate-700"
            >
              <Crosshair className="h-3.5 w-3.5" /> GPS
            </button>
          </div>

          {gpsStatus && (
            <div className="rounded-xl bg-slate-100 px-3 py-1.5 text-[11px] font-medium text-slate-700 dark:bg-slate-800 dark:text-slate-200">
              {gpsStatus}
            </div>
          )}

          {results.length > 0 && (
            <div className="max-h-32 overflow-y-auto rounded-xl border border-kalpe-border bg-slate-50 p-1.5 dark:border-slate-700 dark:bg-slate-800/70">
              {results.map((r, i) => (
                <button
                  key={i}
                  type="button"
                  onClick={() => {
                    moveMarkerTo(r.lat, r.lng, r.displayName);
                    setResults([]);
                  }}
                  className="block w-full rounded-lg px-2.5 py-1.5 text-left text-xs hover:bg-white dark:hover:bg-slate-700"
                >
                  {r.displayName}
                </button>
              ))}
            </div>
          )}

          <div ref={mapElRef} className="h-72 w-full rounded-xl border border-kalpe-border dark:border-slate-700" />

          <div className="grid gap-3 md:grid-cols-2">
            <div>
              <label className="text-[11px] font-bold text-kalpe-inkMuted">Dirección descriptiva</label>
              <input
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="Ej. Av. Francisco de Miranda, Torre X"
                className="mt-1 w-full rounded-xl border border-kalpe-border bg-white px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800"
              />
            </div>
            <div>
              <label className="text-[11px] font-bold text-kalpe-inkMuted">Link Google Maps / Coordenadas (Pegar & Resolver)</label>
              <div className="mt-1 flex gap-1.5">
                <input
                  value={mapsInput}
                  onChange={(e) => setMapsInput(e.target.value)}
                  placeholder="https://maps.google.com/?q=10.48,-66.90"
                  className="w-full rounded-xl border border-kalpe-border bg-white px-3 py-2 text-xs dark:border-slate-700 dark:bg-slate-800"
                />
                <button
                  type="button"
                  onClick={handleParseUrl}
                  className="rounded-xl bg-slate-200 px-2.5 text-xs font-bold text-slate-800 dark:bg-slate-700 dark:text-slate-100"
                >
                  Resolver
                </button>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-100 px-3 py-2 text-xs dark:bg-slate-800">
            <span className="font-mono font-bold">
              Lat: {lat.toFixed(6)} · Lng: {lng.toFixed(6)}
            </span>
            <a
              href={mapsInput || `https://www.google.com/maps?q=${lat},${lng}`}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1 font-bold text-kalpe-teal hover:underline"
            >
              <Navigation className="h-3.5 w-3.5" /> Abrir Google Maps <ExternalLink className="h-3 w-3" />
            </a>
          </div>
        </div>

        <div className="flex justify-end gap-2 border-t border-kalpe-border px-5 py-3 dark:border-slate-800">
          <button type="button" onClick={onClose} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-bold dark:border-slate-700">
            Cancelar
          </button>
          <button
            type="button"
            onClick={() => {
              const picked: PickedLocation = {
                address: address.trim() || `${lat.toFixed(5)}, ${lng.toFixed(5)}`,
                mapsUrl: mapsInput.trim() || `https://www.google.com/maps?q=${lat},${lng}`,
                lat,
                lng,
              };
              onConfirm?.(picked);
              onSelect?.(picked);
              onClose();
            }}
            className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white"
          >
            Confirmar Ubicación
          </button>
        </div>
      </div>
    </div>
  );
}
