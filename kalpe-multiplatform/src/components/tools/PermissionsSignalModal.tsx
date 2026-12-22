import React, { useCallback, useEffect, useState } from 'react';
import {
  Bell,
  Camera,
  CheckCircle2,
  CloudOff,
  Compass,
  HardDrive,
  RefreshCw,
  Settings,
  ShieldCheck,
  Smartphone,
  Wifi,
  WifiOff,
  AlertTriangle,
} from 'lucide-react';
import { ModalDialog } from '../UiPrimitives';
import {
  getCurrentBrowserPosition,
  openExternalLink,
  showNativeNotification,
  todayIso,
} from '../../lib/formatters';

export const STARTUP_PERMS_STORAGE_KEY = 'kalpe_startup_perms_prompted_v1';
export const MANUAL_SIGNAL_SAVER_KEY = 'kalpe_manual_signal_saver_v1';

type PermState = 'granted' | 'prompt' | 'denied' | 'unsupported';

interface Props {
  open: boolean;
  isFirstLaunchPrompt?: boolean;
  isOnline: boolean;
  syncFromCache: boolean;
  hasPendingWrites: boolean;
  manualSignalSaver: boolean;
  slowConnection: boolean;
  connectionLabel: string;
  bcvRate: number;
  bcvLastSyncDate?: string;
  onToggleManualSignalSaver: (enabled: boolean) => void;
  onSyncBcvRate?: () => Promise<number | null>;
  onNotify?: (msg: string, tone?: 'success' | 'error') => void;
  onClose: () => void;
}

async function queryBrowserPermission(name: string): Promise<PermState> {
  if (typeof navigator === 'undefined') return 'unsupported';
  if (name === 'notifications') {
    if (typeof Notification === 'undefined') return 'unsupported';
    if (Notification.permission === 'granted') return 'granted';
    if (Notification.permission === 'denied') return 'denied';
    return 'prompt';
  }
  try {
    if (navigator.permissions && typeof navigator.permissions.query === 'function') {
      const status = await navigator.permissions.query({ name: name as PermissionName });
      if (status.state === 'granted' || status.state === 'denied' || status.state === 'prompt') {
        return status.state;
      }
    }
  } catch {
    // Safari / Electron may not expose every permission name via permissions.query
  }
  return 'prompt';
}

export const PermissionsSignalModal: React.FC<Props> = ({
  open,
  isFirstLaunchPrompt = false,
  isOnline,
  syncFromCache,
  hasPendingWrites,
  manualSignalSaver,
  slowConnection,
  connectionLabel,
  bcvRate,
  bcvLastSyncDate,
  onToggleManualSignalSaver,
  onSyncBcvRate,
  onNotify,
  onClose,
}) => {
  const [geoState, setGeoState] = useState<PermState>('prompt');
  const [notifState, setNotifState] = useState<PermState>('prompt');
  const [camState, setCamState] = useState<PermState>('prompt');
  const [busyPerm, setBusyPerm] = useState<string | null>(null);
  const [storageSummary, setStorageSummary] = useState<string>('');
  const [syncingBcv, setSyncingBcv] = useState(false);

  const isWindowsDesktop =
    typeof window !== 'undefined' && window.kalpeDesktop?.platform === 'win32';
  const isIosBrowserNotInstalled = (() => {
    if (typeof window === 'undefined') return false;
    const ua = window.navigator.userAgent;
    const isIos = /iPad|iPhone|iPod/.test(ua);
    const standalone =
      window.matchMedia('(display-mode: standalone)').matches ||
      Boolean((window.navigator as unknown as { standalone?: boolean }).standalone);
    return isIos && !standalone;
  })();

  const today = todayIso();
  const isBcvOutdated = Boolean(bcvLastSyncDate && bcvLastSyncDate !== today);

  const refreshStatuses = useCallback(async () => {
    const [g, n, c] = await Promise.all([
      queryBrowserPermission('geolocation'),
      queryBrowserPermission('notifications'),
      queryBrowserPermission('camera'),
    ]);
    setGeoState(g);
    setNotifState(n);
    setCamState(c);
    try {
      if (navigator.storage && typeof navigator.storage.estimate === 'function') {
        const est = await navigator.storage.estimate();
        const usedMb = ((est.usage || 0) / (1024 * 1024)).toFixed(1);
        const quotaMb = ((est.quota || 0) / (1024 * 1024)).toFixed(0);
        if (est.quota) {
          setStorageSummary(`${usedMb} MB usados de ${quotaMb} MB disponibles para caché sin conexión`);
        }
      }
    } catch {
      setStorageSummary('');
    }
  }, []);

  useEffect(() => {
    if (open) {
      void refreshStatuses();
    }
  }, [open, refreshStatuses]);

  const requestLocation = async () => {
    setBusyPerm('geo');
    try {
      const pos = await getCurrentBrowserPosition(6500);
      setGeoState('granted');
      onNotify?.(
        pos.source === 'GPS'
          ? `Ubicación GPS concedida (${pos.lat.toFixed(4)}, ${pos.lng.toFixed(4)}).`
          : `Ubicación por red activa (${pos.lat.toFixed(4)}, ${pos.lng.toFixed(4)}).`
      );
    } catch (err) {
      setGeoState('denied');
      onNotify?.(
        err instanceof Error ? err.message : 'No se pudo activar el permiso de ubicación.',
        'error'
      );
    } finally {
      setBusyPerm(null);
    }
  };

  const requestNotifications = async () => {
    setBusyPerm('notif');
    try {
      if (typeof window !== 'undefined' && window.kalpeDesktop?.showNotification) {
        await window.kalpeDesktop.showNotification(
          'Kalpe ERP — Notificaciones activas',
          'Recibirás alertas de órdenes de compra, stock mínimo y vencimientos LOPCYMAT.'
        );
        setNotifState('granted');
        onNotify?.('Notificaciones de Windows activas.');
        return;
      }
      if (typeof Notification === 'undefined') {
        setNotifState('unsupported');
        onNotify?.('Este navegador no admite notificaciones web.', 'error');
        return;
      }
      const perm = await Notification.requestPermission();
      setNotifState(perm === 'granted' ? 'granted' : perm === 'denied' ? 'denied' : 'prompt');
      if (perm === 'granted') {
        showNativeNotification('Kalpe ERP', 'Notificaciones corporativas activadas.');
        onNotify?.('Notificaciones activadas correctamente.');
      } else {
        onNotify?.('Permiso de notificaciones no otorgado.', 'error');
      }
    } finally {
      setBusyPerm(null);
    }
  };

  const requestCamera = async () => {
    setBusyPerm('cam');
    try {
      if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== 'function') {
        setCamState('unsupported');
        onNotify?.('Este equipo no expone acceso a cámara desde el navegador.', 'error');
        return;
      }
      const stream = await navigator.mediaDevices.getUserMedia({ video: true });
      stream.getTracks().forEach((t) => t.stop());
      setCamState('granted');
      onNotify?.('Permiso de cámara concedido para escáner QR.');
    } catch {
      setCamState('denied');
      onNotify?.('No se pudo activar la cámara. Verifica privacidad del sistema.', 'error');
    } finally {
      setBusyPerm(null);
    }
  };

  const requestAllMissing = async () => {
    if (notifState !== 'granted') await requestNotifications();
    if (geoState !== 'granted') await requestLocation();
    if (camState !== 'granted') await requestCamera();
    try {
      localStorage.setItem(STARTUP_PERMS_STORAGE_KEY, '1');
    } catch {
      // ignore
    }
  };

  const handleClose = () => {
    try {
      localStorage.setItem(STARTUP_PERMS_STORAGE_KEY, '1');
    } catch {
      // ignore
    }
    onClose();
  };

  const renderBadge = (state: PermState) => {
    if (state === 'granted') {
      return (
        <span className="inline-flex items-center gap-1 rounded-full bg-kalpe-emerald-soft px-2 py-0.5 text-[10px] font-bold text-kalpe-emerald">
          <CheckCircle2 className="h-3 w-3" /> Activo
        </span>
      );
    }
    if (state === 'denied') {
      return (
        <span className="inline-flex items-center gap-1 rounded-full bg-kalpe-crimson-soft px-2 py-0.5 text-[10px] font-bold text-kalpe-crimson">
          <AlertTriangle className="h-3 w-3" /> Bloqueado
        </span>
      );
    }
    if (state === 'unsupported') {
      return (
        <span className="rounded-full bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-semibold text-kalpe-inkMuted">
          No disponible
        </span>
      );
    }
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-kalpe-amber-soft px-2 py-0.5 text-[10px] font-bold text-kalpe-amber">
        Pendiente
      </span>
    );
  };

  return (
    <ModalDialog
      open={open}
      onClose={handleClose}
      title={
        isFirstLaunchPrompt
          ? 'Permisos Iniciales y Ahorro de Señal'
          : 'Centro de Permisos, Señal y Estado'
      }
      subtitle="Configura el acceso del equipo, ahorra señal/datos sin conexión y revisa alertas críticas del sistema."
      size="lg"
    >
      <div className="space-y-4">
        {/* Permissions section */}
        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <h4 className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              <ShieldCheck className="h-4 w-4 text-kalpe-primary" />
              Permisos del dispositivo
            </h4>
            {(geoState !== 'granted' || notifState !== 'granted' || camState !== 'granted') && (
              <button
                type="button"
                disabled={busyPerm !== null}
                onClick={() => void requestAllMissing()}
                className="rounded-lg bg-kalpe-primary px-3 py-1.5 text-[11px] font-bold text-kalpe-primaryInk hover:opacity-95 disabled:opacity-50"
              >
                {busyPerm ? 'Solicitando...' : 'Otorgar todos'}
              </button>
            )}
          </div>

          <div className="space-y-2 rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <Compass className="h-4 w-4 shrink-0 text-kalpe-primary" />
                <div>
                  <div className="text-xs font-bold">Ubicación GPS en tiempo real</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Rutas de transporte, paradas Google Maps y sedes.
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-2">
                {renderBadge(geoState)}
                {geoState !== 'granted' && (
                  <button
                    type="button"
                    disabled={busyPerm !== null}
                    onClick={() => void requestLocation()}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                  >
                    Activar
                  </button>
                )}
              </div>
            </div>

            <div className="flex items-center justify-between gap-2 border-t border-kalpe-border/60 pt-2">
              <div className="flex items-center gap-2.5">
                <Bell className="h-4 w-4 shrink-0 text-kalpe-amber" />
                <div>
                  <div className="text-xs font-bold">Notificaciones del sistema</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Alertas de OC, stock crítico y vencimientos LOPCYMAT.
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-2">
                {renderBadge(notifState)}
                {notifState !== 'granted' && notifState !== 'unsupported' && (
                  <button
                    type="button"
                    disabled={busyPerm !== null}
                    onClick={() => void requestNotifications()}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                  >
                    Activar
                  </button>
                )}
              </div>
            </div>

            <div className="flex items-center justify-between gap-2 border-t border-kalpe-border/60 pt-2">
              <div className="flex items-center gap-2.5">
                <Camera className="h-4 w-4 shrink-0 text-kalpe-emerald" />
                <div>
                  <div className="text-xs font-bold">Cámara (Escáner QR)</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Lectura rápida de SKU, maquinarias y notas de entrega.
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-2">
                {renderBadge(camState)}
                {camState !== 'granted' && camState !== 'unsupported' && (
                  <button
                    type="button"
                    disabled={busyPerm !== null}
                    onClick={() => void requestCamera()}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                  >
                    Activar
                  </button>
                )}
              </div>
            </div>

            {isWindowsDesktop && (geoState === 'denied' || camState === 'denied') && (
              <div className="flex justify-end pt-1">
                <button
                  type="button"
                  onClick={() => openExternalLink('ms-settings:privacy-location')}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-semibold text-kalpe-primary hover:border-kalpe-primary"
                >
                  <Settings className="h-3.5 w-3.5" /> Abrir Privacidad de Windows
                </button>
              </div>
            )}
          </div>
        </div>

        {/* Signal Saver & Offline Mode */}
        <div
          className={`rounded-2xl border p-3.5 ${
            manualSignalSaver || !isOnline
              ? 'border-kalpe-amber/50 bg-kalpe-amber/10'
              : 'border-kalpe-border bg-kalpe-surfaceAlt/50'
          }`}
        >
          <div className="flex items-start justify-between gap-3">
            <div>
              <div className="flex items-center gap-1.5 text-xs font-extrabold">
                <CloudOff className="h-4 w-4 text-kalpe-amber" />
                Modo Ahorro de Señal / Sin Conexión
              </div>
              <p className="mt-1 text-[11px] leading-relaxed text-kalpe-inkMuted">
                Cuando no hay internet o activas este modo, Kalpe pausa los reintentos de red en segundo plano para ahorrar señal, datos móviles y batería. Todos tus registros se guardan en caché local y se suben solos al reconectar.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onToggleManualSignalSaver(!manualSignalSaver)}
              className={`shrink-0 rounded-xl px-3 py-2 text-xs font-extrabold transition ${
                manualSignalSaver
                  ? 'bg-kalpe-emerald text-white'
                  : 'border border-kalpe-amber/50 bg-kalpe-surface text-kalpe-amber hover:bg-kalpe-amber/15'
              }`}
            >
              {manualSignalSaver ? 'Reconectar ahora' : 'Activar ahorro'}
            </button>
          </div>
        </div>

        {/* Important live system signals */}
        <div className="space-y-2">
          <h4 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
            Señales y estado del sistema
          </h4>
          <div className="grid gap-2 sm:grid-cols-2">
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surface p-2.5">
              <div className="flex items-center gap-1.5 text-xs font-bold">
                {!isOnline || manualSignalSaver ? (
                  <WifiOff className="h-3.5 w-3.5 text-kalpe-amber" />
                ) : (
                  <Wifi className="h-3.5 w-3.5 text-kalpe-emerald" />
                )}
                <span>
                  {!isOnline
                    ? 'Sin internet (Ahorro auto)'
                    : manualSignalSaver
                      ? 'Ahorro de señal activo'
                      : slowConnection
                        ? `Red lenta (${connectionLabel})`
                        : `En línea (${connectionLabel})`}
                </span>
              </div>
              <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                {hasPendingWrites
                  ? 'Tienes cambios locales esperando conexión para sincronizar.'
                  : syncFromCache
                    ? 'Mostrando datos guardados localmente en el dispositivo.'
                    : 'Sincronizado en vivo con todos los equipos.'}
              </div>
            </div>

            <div className="rounded-xl border border-kalpe-border bg-kalpe-surface p-2.5">
              <div className="flex items-center justify-between gap-1">
                <span className="text-xs font-bold">
                  Tasa BCV: Bs. {bcvRate.toFixed(2)}
                </span>
                {isBcvOutdated && isOnline && !manualSignalSaver && onSyncBcvRate && (
                  <button
                    type="button"
                    disabled={syncingBcv}
                    onClick={async () => {
                      setSyncingBcv(true);
                      try {
                        await onSyncBcvRate();
                      } finally {
                        setSyncingBcv(false);
                      }
                    }}
                    className="inline-flex items-center gap-1 rounded-md bg-kalpe-primary/15 px-2 py-0.5 text-[10px] font-bold text-kalpe-primary"
                  >
                    <RefreshCw className={`h-3 w-3 ${syncingBcv ? 'animate-spin' : ''}`} />
                    Actualizar
                  </button>
                )}
              </div>
              <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                {isBcvOutdated
                  ? `Última sincronización: ${bcvLastSyncDate} (desactualizada).`
                  : `Actualizada al día (${bcvLastSyncDate || today}).`}
              </div>
            </div>
          </div>

          {storageSummary && (
            <div className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-[11px] text-kalpe-inkMuted">
              <HardDrive className="h-3.5 w-3.5 shrink-0 text-kalpe-primary" />
              <span>{storageSummary}</span>
            </div>
          )}

          {isIosBrowserNotInstalled && (
            <div className="flex items-start gap-2 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3 py-2 text-[11px] text-kalpe-primary">
              <Smartphone className="mt-0.5 h-4 w-4 shrink-0" />
              <span>
                En iPhone Safari toca <strong>... → Compartir → Agregar a pantalla de inicio</strong> para abrir Kalpe a pantalla completa como app nativa.
              </span>
            </div>
          )}
        </div>

        <div className="flex justify-end border-t border-kalpe-border pt-3">
          <button
            type="button"
            onClick={handleClose}
            className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-extrabold text-kalpe-primaryInk hover:opacity-95"
          >
            Continuar
          </button>
        </div>
      </div>
    </ModalDialog>
  );
};
