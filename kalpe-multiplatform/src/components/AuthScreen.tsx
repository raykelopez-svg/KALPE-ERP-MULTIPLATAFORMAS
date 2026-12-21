import React, { useState } from 'react';
import {
  HelpCircle,
  ShieldCheck,
  CheckCircle2,
  AlertTriangle,
  Building2,
  BarChart3,
  Sparkles,
  HardHat,
  Layers,
  Lightbulb,
  X,
} from 'lucide-react';
import {
  DEFAULT_PROJECT_METADATA,
  isFirebaseConfigured,
  loadFirebaseConfig,
  saveRuntimeFirebaseConfig,
  signInWithGoogleKalpe,
} from '../lib/firebase';
import { SpotlightTourOverlay } from './tools/SpotlightTourOverlay';
import { LegalPrivacyModal } from './tools/LegalPrivacyModal';

interface AuthScreenProps {
  onConfigSaved: () => void;
  checkingSession?: boolean;
}

export const AuthScreen: React.FC<AuthScreenProps> = ({
  onConfigSaved,
  checkingSession = false,
}) => {
  const existing = loadFirebaseConfig();
  const [configured, setConfigured] = useState(() => isFirebaseConfigured(existing));
  const [apiKey, setApiKey] = useState(existing.apiKey);
  const [appId, setAppId] = useState(existing.appId);
  const [projectId, setProjectId] = useState(existing.projectId || DEFAULT_PROJECT_METADATA.projectId);
  const [databaseId, setDatabaseId] = useState(existing.databaseId || DEFAULT_PROJECT_METADATA.databaseId);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [tourOpen, setTourOpen] = useState(false);
  const [tipsOpen, setTipsOpen] = useState(false);
  const [legalOpen, setLegalOpen] = useState(false);

  const handleSaveConfig = (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKey.trim() || !projectId.trim()) {
      setError('Ingresa al menos la API Key Web y el Project ID.');
      return;
    }
    saveRuntimeFirebaseConfig({
      apiKey: apiKey.trim(),
      appId: appId.trim(),
      projectId: projectId.trim(),
      authDomain: `${projectId.trim()}.firebaseapp.com`,
      storageBucket: `${projectId.trim()}.firebasestorage.app`,
      databaseId: databaseId.trim(),
    });
    setConfigured(true);
    setError('');
    onConfigSaved();
  };

  const handleGoogleSignIn = async () => {
    setError('');
    setLoading(true);
    try {
      await signInWithGoogleKalpe();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'No se pudo iniciar sesión con Google.';
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="safe-top safe-bottom relative flex min-h-screen flex-col bg-kalpe-bg text-kalpe-ink">
      <header className="flex flex-wrap items-center justify-between gap-2 border-b border-kalpe-border/60 px-6 py-4">
        <div className="flex items-center gap-3">
          <img
            src="/kalpe-logo-192.png"
            alt="Kalpe ERP"
            className="h-10 w-10 rounded-xl bg-white object-contain p-1 shadow-sm"
          />
          <div>
            <div className="text-sm font-bold tracking-tight">Kálpe ERP</div>
            <div className="font-mono text-[11px] text-kalpe-inkMuted">
              Android · Windows · macOS · Web · iOS
            </div>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setTipsOpen(true)}
            className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft px-3.5 text-xs font-semibold text-kalpe-amber transition hover:opacity-90"
          >
            <Lightbulb className="h-4 w-4" />
            Consejos rápidos
          </button>
          <button
            type="button"
            onClick={() => setTourOpen(true)}
            className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 text-xs font-semibold text-kalpe-primary transition hover:opacity-90"
          >
            <HelpCircle className="h-4 w-4" />
            Ayuda interactiva
          </button>
        </div>
      </header>

      <main className="mx-auto flex w-full max-w-5xl flex-1 items-center justify-center p-6">
        <div className="grid w-full gap-8 lg:grid-cols-12">
          <div className="flex flex-col justify-center space-y-6 lg:col-span-7">
            <div className="inline-flex w-fit items-center gap-2 rounded-full border border-kalpe-border bg-kalpe-surface px-3 py-1 text-xs font-semibold text-kalpe-amber">
              <Layers className="h-3.5 w-3.5" />
              Ecosistema corporativo sincronizado en tiempo real
            </div>
            <h1 className="text-3xl font-extrabold leading-tight tracking-tight sm:text-4xl">
              Control corporativo multiempresa desde tu PC, Mac, iPhone o Android.
            </h1>
            <p className="max-w-xl text-sm leading-relaxed text-kalpe-inkMuted">
              Inicia sesión con la misma cuenta de Google que utilizas en Android para acceder al
              instante a tus proyectos, empresas separadas, inventario Kardex, compras, entregas,
              finanzas, transporte, RRHH, Kálpe Market B2B y auditoría.
            </p>
            {/* 2x2 Executive Pillars Grid (1:1 APK AuthScreen) */}
            <div data-tour-id="auth_capabilities_grid" className="grid gap-3 sm:grid-cols-2">
              {[
                {
                  icon: Building2,
                  title: 'Multiempresa y Fiscal',
                  desc: 'Aislamiento estricto por empresa, logos PDF, retenciones SENIAT y tasa BCV.',
                },
                {
                  icon: BarChart3,
                  title: 'Kardex y MRP',
                  desc: 'Notas de entrega/retorno, inventario retornable y proyección mensual de insumos.',
                },
                {
                  icon: Sparkles,
                  title: 'Compras, Market e IA',
                  desc: 'Cotizador comparativo, licitaciones B2B y asistente gerencial con Gemini.',
                },
                {
                  icon: HardHat,
                  title: 'EPP, Flota y Operaciones',
                  desc: 'Actas LOPCYMAT, cronograma de maquinaria, rutas GPS, nómina y auditoría.',
                },
              ].map((item) => (
                <div
                  key={item.title}
                  className="rounded-xl border border-kalpe-border bg-kalpe-surface p-3.5"
                >
                  <item.icon className="mb-2 h-4 w-4 text-kalpe-primary" />
                  <div className="text-xs font-bold">{item.title}</div>
                  <div className="mt-0.5 text-[11px] leading-snug text-kalpe-inkMuted">
                    {item.desc}
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="lg:col-span-5">
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 shadow-xl">
              {!configured ? (
                <form onSubmit={handleSaveConfig} className="space-y-4">
                  <div>
                    <h2 className="text-base font-bold">Conectar con Firebase Web</h2>
                    <p className="mt-1 text-xs text-kalpe-inkMuted">
                      Pega tu <strong className="text-kalpe-ink">Web API Key</strong> y{' '}
                      <strong className="text-kalpe-ink">App ID</strong> desde Firebase Console.
                    </p>
                  </div>

                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Project ID
                    </label>
                    <input
                      value={projectId}
                      onChange={(e) => setProjectId(e.target.value)}
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Firestore Database ID
                    </label>
                    <input
                      value={databaseId}
                      onChange={(e) => setDatabaseId(e.target.value)}
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Firebase Web API Key *
                    </label>
                    <input
                      value={apiKey}
                      onChange={(e) => setApiKey(e.target.value)}
                      placeholder="AIzaSy..."
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Firebase Web App ID (opcional)
                    </label>
                    <input
                      value={appId}
                      onChange={(e) => setAppId(e.target.value)}
                      placeholder="1:1037535174419:web:..."
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                    />
                  </div>

                  {error && (
                    <div className="flex items-start gap-2 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3 text-xs text-kalpe-crimson">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                      <span>{error}</span>
                    </div>
                  )}

                  <button
                    type="submit"
                    className="w-full rounded-xl bg-kalpe-primary px-4 py-2.5 text-sm font-bold text-kalpe-primaryInk transition hover:opacity-90"
                  >
                    Guardar conexión
                  </button>
                </form>
              ) : (
                <div className="space-y-5">
                  <div>
                    <div className="mb-2 inline-flex items-center gap-1.5 rounded-full bg-kalpe-emerald-soft px-2.5 py-1 text-[11px] font-semibold text-kalpe-emerald">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      {checkingSession ? 'Buscando sesión guardada...' : 'Sincronización segura lista'}
                    </div>
                    <h2 className="text-xl font-bold">Iniciar sesión</h2>
                    <p className="mt-1 text-xs text-kalpe-inkMuted">
                      Accede con tu cuenta de Google para abrir tus proyectos corporativos o crear tu
                      Portal de Proveedor B2B gratuito.
                    </p>
                  </div>

                  {error && (
                    <div className="flex items-start gap-2 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3 text-xs text-kalpe-crimson">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                      <span>{error}</span>
                    </div>
                  )}

                  <button
                    type="button"
                    data-tour-id="auth_google_button"
                    onClick={handleGoogleSignIn}
                    disabled={loading}
                    className="flex w-full items-center justify-center gap-3 rounded-xl bg-kalpe-primary px-4 py-3 text-sm font-bold text-kalpe-primaryInk shadow-sm transition hover:opacity-95 disabled:opacity-60"
                  >
                    <svg className="h-5 w-5" viewBox="0 0 24 24">
                      <path
                        fill="currentColor"
                        d="M21.35 11.1h-9.18v2.92h5.27c-.23 1.24-.92 2.29-1.96 2.99v2.48h3.17c1.86-1.71 2.7-4.23 2.7-7.19 0-.4-.04-.8-.1-1.2z"
                      />
                      <path
                        fill="currentColor"
                        d="M12.17 21c2.65 0 4.88-.88 6.51-2.38l-3.17-2.48c-.88.59-2 .94-3.34.94-2.57 0-4.74-1.73-5.52-4.07H3.38v2.56C5 18.81 8.33 21 12.17 21z"
                      />
                    </svg>
                    {loading ? 'Abriendo Google...' : 'Continuar con Google'}
                  </button>

                  <div
                    data-tour-id="auth_security_footer"
                    className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3.5 text-[11px] leading-relaxed text-kalpe-inkMuted"
                  >
                    <div>
                      <strong className="text-kalpe-ink">Consejo rápido:</strong> Si estás en iPhone o
                      iPad, pulsa <em>Compartir → Agregar a pantalla de inicio</em> en Safari para
                      instalar Kálpe como app independiente.
                    </div>
                    <button
                      type="button"
                      onClick={() => setLegalOpen(true)}
                      className="inline-flex items-center gap-1 font-bold text-kalpe-primary hover:underline"
                    >
                      <ShieldCheck className="h-3.5 w-3.5" />
                      Política de Privacidad, Seguridad y Términos
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      </main>

      {/* Quick Tips Modal (1:1 APK AuthScreen) */}
      {tipsOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-lg space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 text-xs shadow-2xl">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-extrabold">
                <Lightbulb className="h-5 w-5 text-kalpe-amber" />
                Consejos rápidos para empezar en Kálpe
              </div>
              <button
                type="button"
                onClick={() => setTipsOpen(false)}
                className="flex h-9 w-9 items-center justify-center rounded-lg text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
                aria-label="Cerrar consejos"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="space-y-2.5">
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <div className="font-bold text-kalpe-primary">1. Si eres Dueño o Gerencia</div>
                <p className="mt-0.5 text-kalpe-inkMuted">
                  Inicia sesión con Google, crea tu espacio corporativo (o abre uno ya sincronizado
                  desde Android) y configura tu PIN administrativo para proteger cambios críticos.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <div className="font-bold text-kalpe-amber">2. Si eres Colaborador de una Empresa</div>
                <p className="mt-0.5 text-kalpe-inkMuted">
                  Pulsa «Unirme con código / QR» en el Hub, escanea el QR entregado por Gerencia y
                  cuando te aprueben ingresa usando tu @usuario y contraseña asignada.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                <div className="font-bold text-kalpe-emerald">3. Si eres Proveedor B2B (Gratis)</div>
                <p className="mt-0.5 text-kalpe-inkMuted">
                  No necesitas crear un ERP: tras iniciar sesión abre el Portal de Proveedores B2B
                  gratuito para publicar catálogo, responder licitaciones RFQ y configurar clientes VIP.
                </p>
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => {
                  setTipsOpen(false);
                  setTourOpen(true);
                }}
                className="rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 py-2 font-bold text-kalpe-primary"
              >
                Ver tour interactivo
              </button>
              <button
                type="button"
                onClick={() => setTipsOpen(false)}
                className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
              >
                Entendido
              </button>
            </div>
          </div>
        </div>
      )}

      <LegalPrivacyModal open={legalOpen} onClose={() => setLegalOpen(false)} />
      <SpotlightTourOverlay open={tourOpen} onClose={() => setTourOpen(false)} context="auth" />
    </div>
  );
};
