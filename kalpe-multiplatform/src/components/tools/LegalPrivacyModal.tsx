import React, { useState } from 'react';
import {
  AlertTriangle,
  Camera,
  CheckCircle2,
  Database,
  Lock,
  MapPin,
  ShieldCheck,
  Trash2,
  X,
} from 'lucide-react';
import { deleteUserAccountDataCloud } from '../../lib/cloudFunctionsService';

interface LegalPrivacyModalProps {
  open: boolean;
  userEmail?: string | null;
  onClose: () => void;
  onAccountDeleted?: () => void;
  onNotify?: (msg: string, tone?: 'success' | 'error') => void;
}

export const LegalPrivacyModal: React.FC<LegalPrivacyModalProps> = ({
  open,
  userEmail,
  onClose,
  onAccountDeleted,
  onNotify,
}) => {
  const [deleteStep, setDeleteStep] = useState(false);
  const [confirmWord, setConfirmWord] = useState('');
  const [deleting, setDeleting] = useState(false);

  if (!open) return null;

  const handleDeleteAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    if (confirmWord.trim().toUpperCase() !== 'ELIMINAR') {
      onNotify?.('Debes escribir exactamente ELIMINAR para confirmar.', 'error');
      return;
    }
    setDeleting(true);
    try {
      const res = await deleteUserAccountDataCloud('ELIMINAR');
      onNotify?.(`Cuenta eliminada permanentemente (${res.purgedDocs} registros purgados).`);
      onClose();
      onAccountDeleted?.();
    } catch (err) {
      onNotify?.(
        err instanceof Error
          ? err.message
          : 'No se pudo completar la eliminación de cuenta. Verifica tu conexión.',
        'error'
      );
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface text-xs shadow-2xl">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <ShieldCheck className="h-5 w-5 text-kalpe-emerald" />
            <div>
              <h3 className="text-sm font-extrabold text-kalpe-ink">
                Privacidad, Legal y Control de Cuenta
              </h3>
              <p className="text-[11px] text-kalpe-inkMuted">
                Cumplimiento corporativo y política de datos de Kálpe ERP
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="flex h-9 w-9 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
            aria-label="Cerrar privacidad y legal"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="space-y-4 overflow-y-auto p-5">
          <div className="rounded-xl border border-kalpe-emerald/30 bg-kalpe-emerald-soft/40 p-3.5">
            <div className="flex items-center gap-2 font-bold text-kalpe-emerald">
              <CheckCircle2 className="h-4 w-4" />
              Aislamiento Zero-Trust en Google Cloud / Firebase
            </div>
            <p className="mt-1 leading-relaxed text-kalpe-inkMuted">
              Todos tus espacios corporativos, empresas, inventario Kardex, nómina, compras y
              actas se almacenan cifrados en tránsito (TLS) y en reposo dentro de Google Cloud
              Firestore con reglas estrictas por proyecto, empresa activa y rol asignado. Los PIN
              administrativos y credenciales de colaboradores se protegen mediante hash SHA-256.
            </p>
          </div>

          <div className="space-y-2">
            <h4 className="font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              Uso transparente de permisos del dispositivo
            </h4>
            <div className="grid gap-2 sm:grid-cols-3">
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <MapPin className="mb-1.5 h-4 w-4 text-kalpe-primary" />
                <div className="font-bold">Ubicación GPS</div>
                <p className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                  Solo cuando abres Transporte, el mapa de sedes o marcas tu salida GPS.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <Camera className="mb-1.5 h-4 w-4 text-kalpe-amber" />
                <div className="font-bold">Cámara / QR</div>
                <p className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                  Únicamente al escanear códigos QR de invitación, SKUs, notas o recepción.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <Database className="mb-1.5 h-4 w-4 text-kalpe-emerald" />
                <div className="font-bold">Archivos / Storage</div>
                <p className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                  Para subir logos, fotos de flota/evidencias (≤ 5 MB) e importar Excel/CSV.
                </p>
              </div>
            </div>
          </div>

          <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3.5 leading-relaxed text-kalpe-inkMuted">
            <div className="mb-1 flex items-center gap-1.5 font-bold text-kalpe-ink">
              <Lock className="h-3.5 w-3.5 text-kalpe-primary" /> Términos de Servicio y Auditoría
            </div>
            Kálpe ERP no vende ni comparte tus datos con terceros. El asistente gerencial IA analiza
            únicamente los indicadores y archivos que decides consultar en sesión mediante Firebase
            AI Logic. Las operaciones sensibles quedan registradas en la bitácora de auditoría con
            opción de restauración para Gerencia.
          </div>

          {userEmail && (
            <div className="rounded-xl border border-kalpe-crimson/35 bg-kalpe-crimson-soft/30 p-4">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-1.5 font-extrabold text-kalpe-crimson">
                    <AlertTriangle className="h-4 w-4" />
                    Eliminación Permanente de Cuenta y Datos
                  </div>
                  <p className="mt-1 text-[11px] text-kalpe-inkMuted">
                    Cuenta activa: <strong className="text-kalpe-ink">{userEmail}</strong>. Esta
                    acción borra irreversiblemente tu perfil de usuario, espacios individuales,
                    perfiles de proveedor y archivos personales en la nube.
                  </p>
                </div>
                {!deleteStep && (
                  <button
                    type="button"
                    onClick={() => setDeleteStep(true)}
                    className="shrink-0 rounded-xl border border-kalpe-crimson px-3 py-1.5 font-bold text-kalpe-crimson hover:bg-kalpe-crimson hover:text-white"
                  >
                    Solicitar borrado
                  </button>
                )}
              </div>

              {deleteStep && (
                <form onSubmit={handleDeleteAccount} className="mt-3 space-y-2.5 border-t border-kalpe-crimson/25 pt-3">
                  <p className="font-semibold text-kalpe-crimson">
                    Escribe <span className="font-mono underline">ELIMINAR</span> para confirmar el
                    borrado definitivo:
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <input
                      value={confirmWord}
                      onChange={(e) => setConfirmWord(e.target.value)}
                      placeholder="Escribe ELIMINAR"
                      className="min-w-[180px] flex-1 rounded-xl border border-kalpe-crimson/40 bg-kalpe-surface px-3 py-2 font-mono text-xs uppercase outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => {
                        setDeleteStep(false);
                        setConfirmWord('');
                      }}
                      className="rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 font-semibold"
                    >
                      Cancelar
                    </button>
                    <button
                      type="submit"
                      disabled={deleting || confirmWord.trim().toUpperCase() !== 'ELIMINAR'}
                      className="flex items-center gap-1.5 rounded-xl bg-kalpe-crimson px-3.5 py-2 font-bold text-white disabled:opacity-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      {deleting ? 'Eliminando...' : 'Eliminar mi cuenta'}
                    </button>
                  </div>
                </form>
              )}
            </div>
          )}
        </div>

        <div className="flex justify-end border-t border-kalpe-border px-5 py-3">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
          >
            Entendido
          </button>
        </div>
      </div>
    </div>
  );
};
