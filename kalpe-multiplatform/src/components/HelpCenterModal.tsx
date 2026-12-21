import React, { useState } from 'react';
import {
  HelpCircle,
  X,
  Search,
  BookOpen,
  Monitor,
  Smartphone,
  ShieldCheck,
  Building2,
  CheckCircle2,
} from 'lucide-react';

interface HelpCenterModalProps {
  open: boolean;
  onClose: () => void;
  context?: 'auth' | 'hub' | 'erp';
}

const HELP_GUIDES = [
  {
    id: 'create-project',
    category: 'Inicio y Proyectos',
    title: 'Cómo crear un proyecto y configurar tu primera empresa',
    steps: [
      'Inicia sesión con tu cuenta de Google (la misma de tu celular Android para ver los mismos datos).',
      'En el Hub de Proyectos pulsa "Nuevo proyecto", define el nombre del grupo, empresa inicial, RIF y tasa BCV.',
      'Tu cuenta queda como Gerencia (propietario) y podrás crear empresas adicionales, códigos QR y asignar roles.',
    ],
  },
  {
    id: 'company-isolation',
    category: 'Empresas y Seguridad',
    title: 'Separación estricta de empresas y préstamos interempresa',
    steps: [
      'Cada empresa mantiene aislados sus productos, clientes, notas de entrega, facturas, personal y códigos de acceso.',
      'Al cambiar de empresa en la barra superior, Kalpe siempre pedirá confirmación para evitar mezclar registros.',
      'Un trabajador de otra empresa solo aparecerá si tiene un Préstamo de Personal activo hacia la empresa actual.',
    ],
  },
  {
    id: 'codes-qr',
    category: 'Equipo y Roles',
    title: 'Generar códigos de acceso y QR por empresa',
    steps: [
      'Asegúrate de tener seleccionada arriba la empresa correcta (ej. MANSERCA).',
      'Ve a Equipo y Roles (o pulsa "Código y QR" en la tarjeta de la empresa activa dentro de Catálogos).',
      'Genera el código exclusivo para esa empresa, comparte el QR y aprueba las solicitudes pendientes en un clic.',
    ],
  },
  {
    id: 'purchases-deliveries',
    category: 'Operación Diaria',
    title: 'Flujo completo: Compras → Almacén → Notas de Entrega → Finanzas',
    steps: [
      'Compras registra la solicitud con IVA y retención SENIAT; Gerencia aprueba o rechaza desde PC o celular.',
      'Al recibir la compra, el stock y el Kardex se actualizan automáticamente en tiempo real.',
      'Al emitir una Nota de Entrega, el inventario descuenta existencias y puedes imprimir o guardar el PDF corporativo.',
    ],
  },
  {
    id: 'multiplatform-sync',
    category: '4 Plataformas',
    title: 'Cómo usar Kalpe en Android, Windows, Mac e iOS al mismo tiempo',
    steps: [
      'Los 4 dispositivos usan exactamente el mismo Firebase/Firestore en tiempo real con la misma cuenta de Google.',
      'En Windows y Mac puedes usar el instalador nativo (.exe / .dmg) generado con el script local o GitHub Actions.',
      'En iPhone/iPad abre el enlace PWA en Safari y pulsa Compartir → "Agregar a pantalla de inicio" para usarla como app.',
    ],
  },
];

export const HelpCenterModal: React.FC<HelpCenterModalProps> = ({ open, onClose, context = 'erp' }) => {
  const [query, setQuery] = useState('');
  const [tab, setTab] = useState<'guides' | 'platforms'>('guides');

  if (!open) return null;

  const filtered = HELP_GUIDES.filter(
    (g) =>
      g.title.toLowerCase().includes(query.toLowerCase()) ||
      g.category.toLowerCase().includes(query.toLowerCase()) ||
      g.steps.some((s) => s.toLowerCase().includes(query.toLowerCase()))
  );

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
      <div className="flex max-h-[88vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface shadow-2xl">
        <div className="flex items-center justify-between border-b border-kalpe-border px-6 py-4">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-kalpe-primary-soft text-kalpe-primary">
              <HelpCircle className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-kalpe-ink">Centro de Ayuda Kalpe</h2>
              <p className="text-xs text-kalpe-inkMuted">
                {context === 'auth'
                  ? 'Guía de acceso y conexión multiplataforma'
                  : context === 'hub'
                    ? 'Cómo crear proyectos, empresas y unir a tu equipo'
                    : 'Guías prácticas paso a paso por módulo y plataforma'}
              </p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="flex h-10 w-10 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
            aria-label="Cerrar ayuda"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex gap-2 border-b border-kalpe-border px-6 py-3">
          <button
            onClick={() => setTab('guides')}
            className={`flex items-center gap-2 rounded-lg px-3.5 py-2 text-xs font-semibold transition ${
              tab === 'guides'
                ? 'bg-kalpe-primary text-kalpe-primaryInk'
                : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'
            }`}
          >
            <BookOpen className="h-4 w-4" />
            Guías y Consejos
          </button>
          <button
            onClick={() => setTab('platforms')}
            className={`flex items-center gap-2 rounded-lg px-3.5 py-2 text-xs font-semibold transition ${
              tab === 'platforms'
                ? 'bg-kalpe-primary text-kalpe-primaryInk'
                : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'
            }`}
          >
            <Monitor className="h-4 w-4" />
            Android · PC · Mac · iOS
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-6">
          {tab === 'guides' ? (
            <div className="space-y-4">
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-kalpe-inkMuted" />
                <input
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Buscar tema (proyectos, empresas, códigos QR, compras, iOS...)"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt py-2.5 pl-10 pr-4 text-sm text-kalpe-ink outline-none focus:border-kalpe-primary"
                />
              </div>

              {filtered.map((guide) => (
                <div
                  key={guide.id}
                  className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4"
                >
                  <div className="mb-1 text-[11px] font-semibold uppercase tracking-wider text-kalpe-amber">
                    {guide.category}
                  </div>
                  <h3 className="mb-2.5 text-sm font-bold text-kalpe-ink">{guide.title}</h3>
                  <ul className="space-y-2">
                    {guide.steps.map((step, i) => (
                      <li key={i} className="flex items-start gap-2 text-xs leading-relaxed text-kalpe-inkMuted">
                        <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-kalpe-emerald" />
                        <span>{step}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                <div className="mb-2 flex items-center gap-2 text-sm font-bold text-kalpe-ink">
                  <Smartphone className="h-4 w-4 text-kalpe-emerald" />
                  Android (.apk)
                </div>
                <p className="text-xs leading-relaxed text-kalpe-inkMuted">
                  App nativa completa intacta en el proyecto. Se compila automáticamente en GitHub Actions o con el script local de Android.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                <div className="mb-2 flex items-center gap-2 text-sm font-bold text-kalpe-ink">
                  <Monitor className="h-4 w-4 text-kalpe-primary" />
                  Windows PC (.exe)
                </div>
                <p className="text-xs leading-relaxed text-kalpe-inkMuted">
                  Ejecuta <code className="font-mono text-kalpe-ink">instalar-kalpe-windows.bat</code> al descomprimir el ZIP o descarga el instalador desde GitHub Actions.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                <div className="mb-2 flex items-center gap-2 text-sm font-bold text-kalpe-ink">
                  <Building2 className="h-4 w-4 text-kalpe-amber" />
                  macOS (.dmg)
                </div>
                <p className="text-xs leading-relaxed text-kalpe-inkMuted">
                  Haz doble clic en <code className="font-mono text-kalpe-ink">instalar-kalpe-mac.command</code> para generar el instalador .dmg para Apple Silicon o Intel.
                </p>
              </div>
              <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                <div className="mb-2 flex items-center gap-2 text-sm font-bold text-kalpe-ink">
                  <ShieldCheck className="h-4 w-4 text-kalpe-secondary" />
                  iOS / iPadOS (PWA + Xcode)
                </div>
                <p className="text-xs leading-relaxed text-kalpe-inkMuted">
                  Instalable al instante desde Safari (Compartir → Agregar a pantalla de inicio) o empaquetable con Capacitor/Xcode desde Mac.
                </p>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
