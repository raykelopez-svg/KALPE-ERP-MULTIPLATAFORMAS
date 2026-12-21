import React, { useState } from 'react';
import {
  HelpCircle,
  ShieldCheck,
  Settings2,
  CheckCircle2,
  AlertTriangle,
  Smartphone,
  Monitor,
  Layers,
} from 'lucide-react';
import {
  DEFAULT_PROJECT_METADATA,
  isFirebaseConfigured,
  loadFirebaseConfig,
  saveRuntimeFirebaseConfig,
  signInWithGoogleKalpe,
} from '../lib/firebase';
import { HelpCenterModal } from './HelpCenterModal';

interface AuthScreenProps {
  onConfigSaved: () => void;
}

export const AuthScreen: React.FC<AuthScreenProps> = ({ onConfigSaved }) => {
  const existing = loadFirebaseConfig();
  const [configured, setConfigured] = useState(() => isFirebaseConfigured(existing));
  const [showConfigForm, setShowConfigForm] = useState(!configured);
  const [apiKey, setApiKey] = useState(existing.apiKey);
  const [appId, setAppId] = useState(existing.appId);
  const [projectId, setProjectId] = useState(existing.projectId || DEFAULT_PROJECT_METADATA.projectId);
  const [databaseId, setDatabaseId] = useState(existing.databaseId || DEFAULT_PROJECT_METADATA.databaseId);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [helpOpen, setHelpOpen] = useState(false);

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
    setShowConfigForm(false);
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
      <header className="flex items-center justify-between border-b border-kalpe-border/60 px-6 py-4">
        <div className="flex items-center gap-3">
          <img
            src="/kalpe-logo-192.png"
            alt="Kalpe ERP"
            className="h-10 w-10 rounded-xl bg-white object-contain p-1 shadow-sm"
          />
          <div>
            <div className="text-sm font-bold tracking-tight">Kalpe ERP</div>
            <div className="font-mono text-[11px] text-kalpe-inkMuted">
              Android · Windows · macOS · iOS
            </div>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <button
            onClick={() => setHelpOpen(true)}
            className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 py-2 text-xs font-semibold text-kalpe-primary transition hover:opacity-90"
          >
            <HelpCircle className="h-4 w-4" />
            Ayuda
          </button>
        </div>
      </header>

      <main className="mx-auto flex w-full max-w-5xl flex-1 items-center justify-center p-6">
        <div className="grid w-full gap-8 lg:grid-cols-12">
          <div className="flex flex-col justify-center space-y-6 lg:col-span-7">
            <div className="inline-flex w-fit items-center gap-2 rounded-full border border-kalpe-border bg-kalpe-surface px-3 py-1 text-xs font-semibold text-kalpe-amber">
              <Layers className="h-3.5 w-3.5" />
              Mismo Firebase y Firestore en tiempo real
            </div>
            <h1 className="text-3xl font-extrabold leading-tight tracking-tight sm:text-4xl">
              Control corporativo multiempresa desde tu PC, Mac, iPhone o Android.
            </h1>
            <p className="max-w-xl text-sm leading-relaxed text-kalpe-inkMuted">
              Inicia sesión con la misma cuenta de Google que utilizas en Android para acceder al
              instante a tus proyectos, empresas separadas, inventario Kardex, compras, entregas,
              finanzas, transporte, RRHH y auditoría.
            </p>
            <div className="grid gap-3 sm:grid-cols-3">
              {[
                { icon: ShieldCheck, title: 'Aislamiento estricto', desc: 'Cada empresa conserva sus códigos, personal y stock.' },
                { icon: Monitor, title: 'Escritorio nativo', desc: 'Instaladores .exe para Windows y .dmg para macOS.' },
                { icon: Smartphone, title: 'Listo para iOS', desc: 'Instalable en iPhone y iPad desde Safari como app.' },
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
              {showConfigForm ? (
                <form onSubmit={handleSaveConfig} className="space-y-4">
                  <div>
                    <h2 className="text-base font-bold">Conectar con Firebase Web</h2>
                    <p className="mt-1 text-xs text-kalpe-inkMuted">
                      El proyecto y la base de datos ya están preconfigurados. Solo pega tu{' '}
                      <strong className="text-kalpe-ink">Web API Key</strong> y{' '}
                      <strong className="text-kalpe-ink">App ID</strong> desde Firebase Console →
                      Configuración del proyecto → Tus apps (Web).
                    </p>
                  </div>

                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Project ID (prellenado)
                    </label>
                    <input
                      value={projectId}
                      onChange={(e) => setProjectId(e.target.value)}
                      className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                      Firestore Database ID (prellenado)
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

                  <div className="flex gap-2">
                    <button
                      type="submit"
                      className="flex-1 rounded-xl bg-kalpe-primary px-4 py-2.5 text-sm font-bold text-kalpe-primaryInk transition hover:opacity-90"
                    >
                      Guardar conexión
                    </button>
                    {configured && (
                      <button
                        type="button"
                        onClick={() => {
                          setError('');
                          setShowConfigForm(false);
                        }}
                        className="rounded-xl border border-kalpe-border px-3 py-2.5 text-xs font-semibold text-kalpe-inkMuted"
                      >
                        Cancelar
                      </button>
                    )}
                  </div>
                </form>
              ) : (
                <div className="space-y-5">
                  <div>
                    <div className="mb-2 inline-flex items-center gap-1.5 rounded-full bg-kalpe-emerald-soft px-2.5 py-1 text-[11px] font-semibold text-kalpe-emerald">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      Conectado a {projectId}
                    </div>
                    <h2 className="text-xl font-bold">Iniciar sesión</h2>
                    <p className="mt-1 text-xs text-kalpe-inkMuted">
                      Accede con tu cuenta de Google para sincronizar tus proyectos Kalpe.
                    </p>
                  </div>

                  {error && (
                    <div className="flex items-start gap-2 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3 text-xs text-kalpe-crimson">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                      <span>{error}</span>
                    </div>
                  )}

                  <button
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

                  <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3.5 text-[11px] leading-relaxed text-kalpe-inkMuted">
                    <strong className="text-kalpe-ink">Consejo rápido:</strong> Si estás en iPhone o
                    iPad, pulsa <em>Compartir → Agregar a pantalla de inicio</em> en Safari para
                    instalar Kalpe como aplicación independiente.
                  </div>
                  <div className="text-center">
                    <button
                      type="button"
                      onClick={() => {
                        setError('');
                        setShowConfigForm(true);
                      }}
                      className="inline-flex items-center gap-1 text-[11px] text-kalpe-inkMuted underline-offset-2 hover:text-kalpe-ink hover:underline"
                    >
                      <Settings2 className="h-3 w-3" />
                      Configuración avanzada (solo administradores)
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      </main>

      <HelpCenterModal open={helpOpen} onClose={() => setHelpOpen(false)} context="auth" />
    </div>
  );
};
