import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import { collection, onSnapshot, query, where, type Firestore } from 'firebase/firestore';
import jsQR from 'jsqr';
import {
  Building2,
  Plus,
  KeyRound,
  HelpCircle,
  LogOut,
  Users,
  ArrowRight,
  ChevronDown,
  ChevronUp,
  Store,
  QrCode,
  RefreshCw,
  Sparkles,
  Lock,
  ShieldCheck,
  Trash2,
  ImageUp,
  Camera,
  X,
} from 'lucide-react';
import type { MarketVendor, SharedWorkspace } from '../lib/types';
import {
  createBlankWorkspace,
  createDemoWorkspace,
  deleteWorkspaceByOwner,
  requestJoinWithInviteCode,
  setWorkspaceAdminPin,
  updateWorkspaceMetadata,
  verifyWorkspaceAdminPin,
} from '../lib/erpService';
import { SpotlightTourOverlay } from './tools/SpotlightTourOverlay';

interface ProjectHubScreenProps {
  user: User;
  db: Firestore;
  workspaces: SharedWorkspace[];
  loading: boolean;
  onSelectWorkspace: (workspaceId: string) => void;
  onOpenVendorPortal: () => void;
  onSignOut: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const ProjectHubScreen: React.FC<ProjectHubScreenProps> = ({
  user,
  db,
  workspaces,
  loading,
  onSelectWorkspace,
  onOpenVendorPortal,
  onSignOut,
  onNotify,
}) => {
  const [myVendors, setMyVendors] = useState<MarketVendor[]>([]);
  const [showCreate, setShowCreate] = useState(false);
  const [showJoin, setShowJoin] = useState(false);
  const [tourOpen, setTourOpen] = useState(false);
  const [legalOpen, setLegalOpen] = useState(false);
  const [showCreateTip, setShowCreateTip] = useState(true);
  const [submitting, setSubmitting] = useState(false);

  // Create form
  const [wsName, setWsName] = useState('');
  const [wsDesc, setWsDesc] = useState('');
  const [companyName, setCompanyName] = useState('');
  const [companyShort, setCompanyShort] = useState('');
  const [rif, setRif] = useState('J-');
  const [bcvRate, setBcvRate] = useState('45.00');

  // Join / QR form
  const [joinCode, setJoinCode] = useState('');
  const [qrCamOn, setQrCamOn] = useState(false);
  const videoRef = React.useRef<HTMLVideoElement | null>(null);
  const streamRef = React.useRef<MediaStream | null>(null);

  // Manage Workspace & PIN modal
  const [managingWs, setManagingWs] = useState<SharedWorkspace | null>(null);
  const [pinVerified, setPinVerified] = useState(false);
  const [pinInput, setPinInput] = useState('');
  const [newPin, setNewPin] = useState('');
  const [editWsName, setEditWsName] = useState('');
  const [editWsDesc, setEditWsDesc] = useState('');
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    const q = query(collection(db, 'market_vendors'), where('ownerUid', '==', user.uid));
    const unsub = onSnapshot(
      q,
      (snap) => setMyVendors(snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketVendor, 'id'>) }))),
      () => {}
    );
    return () => unsub();
  }, [db, user.uid]);

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setQrCamOn(false);
  };

  useEffect(() => {
    if (!showJoin) stopCamera();
    return () => stopCamera();
  }, [showJoin]);

  useEffect(() => {
    if (!qrCamOn || !showJoin) return;
    let rafId = 0;
    const canvas = document.createElement('canvas');
    const tick = () => {
      const v = videoRef.current;
      if (v && v.readyState === v.HAVE_ENOUGH_DATA) {
        canvas.width = v.videoWidth;
        canvas.height = v.videoHeight;
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(v, 0, 0, canvas.width, canvas.height);
          const qr = jsQR(ctx.getImageData(0, 0, canvas.width, canvas.height).data, canvas.width, canvas.height);
          if (qr?.data) {
            const clean = qr.data.replace(/^KALPE-JOIN:/i, '').trim().toUpperCase();
            setJoinCode(clean);
            stopCamera();
            onNotify(`Código QR leído: ${clean}`);
            return;
          }
        }
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [qrCamOn, showJoin, onNotify]);

  const startQrCamera = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      setQrCamOn(true);
    } catch {
      onNotify('No se pudo abrir la cámara. Sube una imagen QR o escribe el código manualmente.', 'error');
    }
  };

  const handleQrImageFile = (file: File) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const c = document.createElement('canvas');
        c.width = img.width;
        c.height = img.height;
        const ctx = c.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(img, 0, 0);
        const qr = jsQR(ctx.getImageData(0, 0, c.width, c.height).data, c.width, c.height);
        if (qr?.data) {
          const clean = qr.data.replace(/^KALPE-JOIN:/i, '').trim().toUpperCase();
          setJoinCode(clean);
          onNotify(`Código QR leído: ${clean}`);
        } else {
          onNotify('No se detectó código QR en la imagen.', 'error');
        }
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (wsName.trim().length < 2 || companyName.trim().length < 2 || companyShort.trim().length < 2) {
      onNotify('Completa nombre del proyecto, empresa y nombre corto.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      const id = await createBlankWorkspace(db, user, {
        workspaceName: wsName,
        description: wsDesc,
        companyName,
        companyShortName: companyShort,
        rif,
        bcvRate: parseFloat(bcvRate) || 45,
      });
      setShowCreate(false);
      onNotify('Proyecto creado y sincronizado con Firebase.');
      onSelectWorkspace(id);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error creando proyecto.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateDemo = async () => {
    setSubmitting(true);
    try {
      const id = await createDemoWorkspace(db, user);
      onNotify('Espacio de demostración creado con datos de ejemplo.');
      onSelectWorkspace(id);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error creando datos de ejemplo.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleJoin = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = joinCode.replace(/^KALPE-JOIN:/i, '').trim().toUpperCase();
    if (cleaned.length < 4) {
      onNotify('Ingresa un código de empresa válido.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      const msg = await requestJoinWithInviteCode(db, user, cleaned);
      setShowJoin(false);
      setJoinCode('');
      onNotify(msg);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'No se pudo enviar la solicitud.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const openManageWorkspace = (ws: SharedWorkspace) => {
    setManagingWs(ws);
    setEditWsName(ws.name);
    setEditWsDesc(ws.description || '');
    setPinInput('');
    setNewPin('');
    setConfirmDelete(false);
    setPinVerified(!ws.hasSecurityPin && !ws.securityPinHash);
  };

  const primaryVendor = myVendors[0] || null;

  return (
    <div className="safe-top safe-bottom min-h-screen bg-kalpe-bg text-kalpe-ink">
      <header className="sticky top-0 z-20 border-b border-kalpe-border bg-kalpe-surface/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-4 sm:px-6">
          <div className="flex items-center gap-3">
            <img
              src="/kalpe-logo-192.png"
              alt="Kalpe"
              className="h-10 w-10 rounded-xl bg-white object-contain p-1 shadow-sm"
            />
            <div>
              <h1 className="text-base font-bold">Hub de Proyectos Kalpe</h1>
              <p className="text-xs text-kalpe-inkMuted">{user.displayName || user.email}</p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => onNotify('Espacios sincronizados en tiempo real con Firebase.')}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 text-xs font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
              title="Actualizar espacios desde la nube"
            >
              <RefreshCw className="h-4 w-4" />
              <span className="hidden sm:inline">Actualizar</span>
            </button>
            <button
              type="button"
              onClick={() => setLegalOpen(true)}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 text-xs font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
              title="Privacidad y cumplimiento"
            >
              <ShieldCheck className="h-4 w-4 text-kalpe-emerald" />
              <span className="hidden sm:inline">Seguridad</span>
            </button>
            <button
              type="button"
              onClick={() => setTourOpen(true)}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 text-xs font-semibold text-kalpe-primary"
            >
              <HelpCircle className="h-4 w-4" />
              Cómo empezar
            </button>
            <button
              type="button"
              onClick={onSignOut}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 text-xs font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
            >
              <LogOut className="h-4 w-4" />
              Salir
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl space-y-6 p-4 sm:p-6">
        {/* Hero Bar */}
        <div className="flex flex-col justify-between gap-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 lg:flex-row lg:items-center">
          <div>
            <h2 className="text-xl font-bold">Tus espacios de trabajo corporativos</h2>
            <p className="mt-1 text-xs text-kalpe-inkMuted">
              Selecciona un proyecto sincronizado con tu celular Android, crea uno nuevo en blanco,
              únete con código/QR o prueba el demo.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              data-tour-id="selector_demo_btn"
              disabled={submitting}
              onClick={() => void handleCreateDemo()}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 py-2.5 text-xs font-bold text-kalpe-primary hover:opacity-90 disabled:opacity-50"
            >
              <Sparkles className="h-4 w-4" />
              Explorar con Datos de Ejemplo
            </button>
            <button
              type="button"
              data-tour-id="selector_join_code_btn"
              onClick={() => setShowJoin(true)}
              className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-4 py-2.5 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
            >
              <KeyRound className="h-4 w-4 text-kalpe-amber" />
              Unirme con código / QR
            </button>
            <button
              type="button"
              data-tour-id="selector_create_project_btn"
              onClick={() => setShowCreate(true)}
              className="flex items-center gap-2 rounded-xl bg-kalpe-primary px-4 py-2.5 text-xs font-bold text-kalpe-primaryInk hover:opacity-95"
            >
              <Plus className="h-4 w-4" />
              Nuevo Espacio
            </button>
          </div>
        </div>

        {/* Standalone Kalpe Market B2B Vendor Portal Card (1:1 APK ProjectSelectorScreen) */}
        <div
          data-tour-id="selector_vendor_portal_card"
          className="flex flex-col justify-between gap-4 rounded-2xl border border-kalpe-primary/35 bg-gradient-to-r from-kalpe-surface via-kalpe-surface to-kalpe-primary-soft/35 p-5 shadow-sm sm:flex-row sm:items-center"
        >
          <div className="flex items-start gap-3.5">
            <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-kalpe-primary-soft text-kalpe-primary">
              <Store className="h-6 w-6" />
            </div>
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="text-base font-extrabold text-kalpe-ink">
                  {primaryVendor ? primaryVendor.companyName : 'Kálpe Market — Proveedores'}
                </h3>
                <span className="rounded-full bg-kalpe-emerald-soft px-2.5 py-0.5 text-[10px] font-extrabold text-kalpe-emerald">
                  {primaryVendor?.verifiedStatus === 'VERIFICADO'
                    ? 'Verificado'
                    : primaryVendor
                      ? 'Perfil Activo'
                      : 'Gratis B2B'}
                </span>
              </div>
              <p className="mt-1 text-xs text-kalpe-inkMuted">
                {primaryVendor
                  ? `${primaryVendor.rif} · Trust ${primaryVendor.trustScore}/1000${
                      myVendors.length > 1 ? ` · ${myVendors.length} perfiles` : ''
                    }`
                  : 'Vende productos, servicios o alquiler de maquinaria a empresas en Kálpe sin necesidad de crear un ERP.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onOpenVendorPortal}
            className="flex shrink-0 items-center justify-center gap-2 rounded-xl bg-kalpe-primary px-4 py-2.5 text-xs font-bold text-kalpe-primaryInk shadow-sm hover:opacity-95"
          >
            <span>
              {primaryVendor ? 'Abrir Portal de Proveedor' : 'Crear Perfil de Proveedor Gratuito'}
            </span>
            <ArrowRight className="h-4 w-4" />
          </button>
        </div>

        {/* Workspaces Grid */}
        <div data-tour-id="selector_projects_header" className="flex items-center justify-between">
          <h3 className="text-sm font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
            Espacios Corporativos ({workspaces.length})
          </h3>
          <span className="rounded-full bg-kalpe-emerald-soft px-2.5 py-0.5 text-[11px] font-bold text-kalpe-emerald">
            Nube sincronizada
          </span>
        </div>

        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-36 animate-pulse rounded-2xl border border-kalpe-border bg-kalpe-surface" />
            ))}
          </div>
        ) : workspaces.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-kalpe-border bg-kalpe-surface p-12 text-center">
            <Building2 className="mx-auto mb-3 h-10 w-10 text-kalpe-inkMuted" />
            <h3 className="text-base font-bold">Aún no tienes proyectos asignados</h3>
            <p className="mx-auto mt-1 max-w-md text-xs text-kalpe-inkMuted">
              Crea tu primer proyecto corporativo como Gerencia, explora con datos de ejemplo o
              ingresa el código de acceso de una empresa existente.
            </p>
          </div>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {workspaces.map((ws) => {
              const myRole = ws.memberRoles?.[user.uid] || 'MIEMBRO';
              const isOwner = ws.ownerUid === user.uid;
              return (
                <div
                  key={ws.id}
                  className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-5 transition hover:border-kalpe-primary hover:shadow-lg"
                >
                  <div>
                    <div className="flex items-center justify-between gap-2">
                      <span className="rounded-full bg-kalpe-primary-soft px-2.5 py-0.5 font-mono text-[11px] font-bold text-kalpe-primary">
                        {myRole}
                      </span>
                      <div className="flex items-center gap-2 text-xs text-kalpe-inkMuted">
                        {ws.hasSecurityPin && (
                          <span title="Protegido con PIN">
                            <Lock className="h-3.5 w-3.5 text-kalpe-amber" />
                          </span>
                        )}
                        <span className="flex items-center gap-1">
                          <Users className="h-3.5 w-3.5" />
                          {ws.memberUids?.length || 1}
                        </span>
                      </div>
                    </div>
                    <h3 className="mt-3 text-base font-bold text-kalpe-ink">{ws.name}</h3>
                    <p className="mt-1 line-clamp-2 text-xs text-kalpe-inkMuted">
                      {ws.description || `Propietario: ${ws.ownerName}`}
                    </p>
                  </div>
                  <div className="mt-4 flex items-center justify-between gap-2 border-t border-kalpe-border pt-3">
                    {isOwner ? (
                      <button
                        type="button"
                        onClick={() => openManageWorkspace(ws)}
                        className="rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold text-kalpe-inkMuted hover:border-kalpe-primary hover:text-kalpe-ink"
                      >
                        Administrar
                      </button>
                    ) : (
                      <span className="text-[11px] text-kalpe-inkMuted">Colaborador</span>
                    )}
                    <button
                      type="button"
                      onClick={() => onSelectWorkspace(ws.id)}
                      className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primaryInk hover:opacity-95"
                    >
                      <span>Abrir ERP</span>
                      <ArrowRight className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </main>

      {/* Create Blank Workspace Modal */}
      {showCreate && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleCreate}
            className="w-full max-w-lg space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 shadow-2xl"
          >
            <h3 className="text-lg font-bold">Crear nuevo proyecto Kalpe</h3>
            <button
              type="button"
              onClick={() => setShowCreateTip((v) => !v)}
              className="flex w-full items-center justify-between rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft px-3 py-2 text-left text-xs font-semibold text-kalpe-amber"
            >
              <span>¿Cómo funciona un proyecto con varias empresas?</span>
              {showCreateTip ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
            {showCreateTip && (
              <p className="rounded-xl bg-kalpe-bg/70 p-3 text-xs leading-relaxed text-kalpe-inkMuted">
                Un proyecto agrupa a tu grupo corporativo. Luego podrás crear más empresas dentro de
                Catálogos, y cada una mantendrá separados sus códigos de acceso, clientes, inventario
                y personal.
              </p>
            )}
            <div className="grid gap-3 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Nombre del proyecto *
                </label>
                <input
                  required
                  value={wsName}
                  onChange={(e) => setWsName(e.target.value)}
                  placeholder="Ej. Grupo Corporativo 2026"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Empresa inicial *
                </label>
                <input
                  required
                  value={companyName}
                  onChange={(e) => setCompanyName(e.target.value)}
                  placeholder="Ej. MANSERCA C.A."
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Siglas / Corto *
                </label>
                <input
                  required
                  value={companyShort}
                  onChange={(e) => setCompanyShort(e.target.value)}
                  placeholder="MANSERCA"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm uppercase outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">RIF *</label>
                <input
                  required
                  value={rif}
                  onChange={(e) => setRif(e.target.value)}
                  placeholder="J-30500693-8"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm uppercase outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Tasa BCV (Bs./USD)
                </label>
                <input
                  type="number"
                  step="0.01"
                  value={bcvRate}
                  onChange={(e) => setBcvRate(e.target.value)}
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Descripción
                </label>
                <input
                  value={wsDesc}
                  onChange={(e) => setWsDesc(e.target.value)}
                  placeholder="Opcional"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-60"
              >
                {submitting ? 'Creando...' : 'Crear proyecto'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Join via Code or QR */}
      {showJoin && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleJoin}
            className="w-full max-w-md space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 shadow-2xl"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold">Unirme con código o QR</h3>
              <button type="button" onClick={() => setShowJoin(false)} className="rounded-lg p-1 text-kalpe-inkMuted">
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="text-xs text-kalpe-inkMuted">
              Escanea el código QR generado por Gerencia o escribe el código exclusivo de la empresa.
            </p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => (qrCamOn ? stopCamera() : void startQrCamera())}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2 text-xs font-bold text-kalpe-primary"
              >
                <Camera className="h-3.5 w-3.5" />
                {qrCamOn ? 'Detener cámara' : 'Escanear QR'}
              </button>
              <label className="flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-bold text-kalpe-ink">
                <ImageUp className="h-3.5 w-3.5 text-kalpe-amber" />
                Subir imagen QR
                <input
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && handleQrImageFile(e.target.files[0])}
                />
              </label>
            </div>
            {qrCamOn && (
              <video ref={videoRef} className="h-44 w-full rounded-xl border border-kalpe-primary bg-black object-cover" muted playsInline />
            )}
            <input
              required
              value={joinCode}
              onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
              placeholder="Ej. MANSERCA-7K2P"
              className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3.5 py-2.5 font-mono text-sm uppercase tracking-wider outline-none focus:border-kalpe-primary"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowJoin(false)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-60"
              >
                {submitting ? 'Enviando...' : 'Solicitar ingreso'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Workspace Manage & PIN Security Modal */}
      {managingWs && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 text-xs shadow-2xl">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Lock className="h-4 w-4 text-kalpe-amber" />
                <h3 className="text-base font-bold">Administrar {managingWs.name}</h3>
              </div>
              <button type="button" onClick={() => setManagingWs(null)} className="rounded-lg p-1 text-kalpe-inkMuted">
                <X className="h-4 w-4" />
              </button>
            </div>

            {!pinVerified ? (
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  const ok = await verifyWorkspaceAdminPin(db, managingWs.id, pinInput, managingWs.securityPinHash || '');
                  if (ok) {
                    setPinVerified(true);
                  } else {
                    onNotify('PIN incorrecto.', 'error');
                  }
                }}
                className="space-y-3"
              >
                <p className="text-kalpe-inkMuted">Ingresa el PIN administrativo (4-6 dígitos) para editar o eliminar este espacio.</p>
                <input
                  type="password"
                  maxLength={6}
                  required
                  value={pinInput}
                  onChange={(e) => setPinInput(e.target.value)}
                  placeholder="PIN de 4 a 6 dígitos"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2.5 font-mono text-sm tracking-widest outline-none focus:border-kalpe-primary"
                />
                <div className="flex justify-end gap-2">
                  <button type="button" onClick={() => setManagingWs(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
                  <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Verificar PIN</button>
                </div>
              </form>
            ) : (
              <div className="space-y-4">
                <div className="space-y-2">
                  <label className="block font-semibold text-kalpe-inkMuted">Nombre del proyecto</label>
                  <input value={editWsName} onChange={(e) => setEditWsName(e.target.value)} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs outline-none focus:border-kalpe-primary" />
                  <label className="block font-semibold text-kalpe-inkMuted">Descripción</label>
                  <input value={editWsDesc} onChange={(e) => setEditWsDesc(e.target.value)} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs outline-none focus:border-kalpe-primary" />
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={async () => {
                      setSubmitting(true);
                      try {
                        await updateWorkspaceMetadata(db, managingWs.id, editWsName, editWsDesc);
                        onNotify('Datos del espacio actualizados.');
                        setManagingWs(null);
                      } finally {
                        setSubmitting(false);
                      }
                    }}
                    className="w-full rounded-xl bg-kalpe-primary py-2 font-bold text-kalpe-primaryInk"
                  >
                    Guardar Cambios
                  </button>
                </div>

                <div className="space-y-2 border-t border-kalpe-border pt-3">
                  <label className="block font-semibold text-kalpe-inkMuted">
                    {managingWs.hasSecurityPin ? 'Cambiar PIN administrativo (4-6 dígitos)' : 'Configurar PIN administrativo (4-6 dígitos)'}
                  </label>
                  <div className="flex gap-2">
                    <input
                      type="password"
                      maxLength={6}
                      value={newPin}
                      onChange={(e) => setNewPin(e.target.value.replace(/\D/g, ''))}
                      placeholder="Ej. 1234"
                      className="flex-1 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono outline-none focus:border-kalpe-primary"
                    />
                    <button
                      type="button"
                      disabled={submitting}
                      onClick={async () => {
                        setSubmitting(true);
                        try {
                          await setWorkspaceAdminPin(db, managingWs.id, user, newPin);
                          onNotify('PIN administrativo actualizado.');
                          setNewPin('');
                        } catch (err) {
                          onNotify(err instanceof Error ? err.message : 'Error guardando PIN', 'error');
                        } finally {
                          setSubmitting(false);
                        }
                      }}
                      className="rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2 font-bold text-kalpe-primary"
                    >
                      Guardar PIN
                    </button>
                  </div>
                </div>

                <div className="border-t border-kalpe-border pt-3">
                  {!confirmDelete ? (
                    <button
                      type="button"
                      onClick={() => setConfirmDelete(true)}
                      className="flex w-full items-center justify-center gap-1.5 rounded-xl border border-kalpe-crimson/40 py-2 font-bold text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                    >
                      <Trash2 className="h-3.5 w-3.5" /> Eliminar espacio corporativo
                    </button>
                  ) : (
                    <div className="space-y-2 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3">
                      <p className="font-bold text-kalpe-crimson">¿Confirmas eliminar permanentemente "{managingWs.name}"?</p>
                      <div className="flex justify-end gap-2">
                        <button type="button" onClick={() => setConfirmDelete(false)} className="rounded-lg border border-kalpe-border bg-kalpe-surface px-3 py-1 font-semibold">Cancelar</button>
                        <button
                          type="button"
                          disabled={submitting}
                          onClick={async () => {
                            setSubmitting(true);
                            try {
                              await deleteWorkspaceByOwner(db, managingWs.id);
                              onNotify('Espacio eliminado.');
                              setManagingWs(null);
                            } finally {
                              setSubmitting(false);
                            }
                          }}
                          className="rounded-lg bg-kalpe-crimson px-3 py-1 font-bold text-white"
                        >
                          Sí, eliminar
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Privacy & Compliance Modal */}
      {legalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md space-y-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 text-xs shadow-2xl">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-bold">
                <ShieldCheck className="h-5 w-5 text-kalpe-emerald" /> Privacidad y Seguridad Kalpe ERP
              </div>
              <button type="button" onClick={() => setLegalOpen(false)} className="rounded-lg p-1 text-kalpe-inkMuted"><X className="h-4 w-4" /></button>
            </div>
            <p className="leading-relaxed text-kalpe-inkMuted">
              Kalpe ERP sincroniza tus datos empresariales sobre Firebase Firestore con reglas de aislamiento estricto por proyecto, rol de usuario y empresa activa. El historial de eliminaciones críticas queda auditado y los PIN de proyecto se almacenan cifrados mediante SHA-256.
            </p>
            <div className="flex justify-end">
              <button type="button" onClick={() => setLegalOpen(false)} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Entendido</button>
            </div>
          </div>
        </div>
      )}

      <SpotlightTourOverlay open={tourOpen} onClose={() => setTourOpen(false)} context="hub" />
    </div>
  );
};
