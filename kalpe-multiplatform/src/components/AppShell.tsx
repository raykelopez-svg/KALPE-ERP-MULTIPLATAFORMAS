import React, { useMemo, useState } from 'react';
import {
  LayoutDashboard,
  FileText,
  ShoppingCart,
  Package,
  Landmark,
  ClipboardCheck,
  Truck,
  Wrench,
  Users,
  Bell,
  PhoneIncoming,
  TrendingUp,
  ShieldCheck,
  HelpCircle,
  Sun,
  Moon,
  ChevronDown,
  AlertTriangle,
  FolderKanban,
  LogOut,
  Menu,
  X,
  Wifi,
  WifiOff,
  RefreshCw,
  ArrowLeftRight,
  HardHat,
  BarChart3,
  History,
  Store,
  FileEdit,
  QrCode,
  FileSpreadsheet,
  Plus,
  LayoutGrid,
  ShieldAlert,
  Sparkles,
  Boxes,
  Factory,
  Route,
  PackageCheck,
  Receipt,
} from 'lucide-react';
import type { Company, ErpModuleId, ErpRole, ErpSnapshot } from '../lib/types';
import {
  isModuleEnabledByIndustryProfile,
  resolveEnabledModules,
} from '../types/industrial';
import {
  getAllowedModuleCodesForRole,
  isModuleIdAllowed,
  resolveRoleLabel,
} from '../lib/formatters';
import { buildOperationalAlerts } from '../lib/alertsEngine';
import { SpotlightTourOverlay } from './tools/SpotlightTourOverlay';
import { ExecutiveAiPanel } from './tools/ExecutiveAiPanel';
import { CompanyLogoBadge, ModalDialog } from './UiPrimitives';

export interface ErpNavItem {
  id: ErpModuleId;
  label: string;
  shortLabel: string;
  icon: React.ComponentType<{ className?: string }>;
  group: string;
  description: string;
}

export const APK_DEPARTMENT_ORDER: string[] = [
  'Principal',
  'Almacén, Inventario y Logística',
  'Planta y Calidad',
  'Comercial y Flota DSD',
  'Compras, Administración y Contabilidad',
  'Operaciones y Flota',
  'Talento Humano, Nómina y Comercial',
  'Formatos PDF, Seguridad y Auditoría',
];

export const ERP_NAV_ITEMS: ErpNavItem[] = [
  {
    id: 'dashboard',
    label: 'Panel Ejecutivo',
    shortLabel: 'Panel',
    icon: LayoutDashboard,
    group: 'Principal',
    description: 'Resumen gerencial, KPIs, alertas y accesos',
  },
  // Departamento 1: Almacén, Inventario y Logística (6 módulos)
  {
    id: 'catalogs',
    label: 'Catálogos y Estructuras',
    shortLabel: 'Catálogos',
    icon: Package,
    group: 'Almacén, Inventario y Logística',
    description: 'Productos, proveedores, estructuras de clientes y logos',
  },
  {
    id: 'deliveries',
    label: 'Notas de Entrega / Retorno',
    shortLabel: 'Entregas',
    icon: FileText,
    group: 'Almacén, Inventario y Logística',
    description: 'Despachos, retornos, servicios especiales y maquinarias',
  },
  {
    id: 'transport',
    label: 'Transporte y Google Maps',
    shortLabel: 'Transporte',
    icon: Truck,
    group: 'Almacén, Inventario y Logística',
    description: 'Choferes, vehículos, rutas en mapa y navegación GPS',
  },
  {
    id: 'group_loans',
    label: 'Préstamos e Inter-Empresas',
    shortLabel: 'Grupo',
    icon: ArrowLeftRight,
    group: 'Almacén, Inventario y Logística',
    description: 'Préstamo de personal entre empresas y traslado de insumos',
  },
  {
    id: 'mrp',
    label: 'Proyección MRP',
    shortLabel: 'MRP',
    icon: BarChart3,
    group: 'Almacén, Inventario y Logística',
    description: 'Demanda mensual por dotación de clientes',
  },
  {
    id: 'kardex',
    label: 'Kardex Almacén',
    shortLabel: 'Kardex',
    icon: History,
    group: 'Almacén, Inventario y Logística',
    description: 'Trazabilidad de entradas, salidas y ajustes',
  },
  {
    id: 'warehouses_batches',
    label: 'Multialmacén y Lotes FEFO',
    shortLabel: 'Almacenes',
    icon: Boxes,
    group: 'Almacén, Inventario y Logística',
    description: 'Almacenes múltiples, conversión UOM, traslados y lotes FEFO',
  },
  {
    id: 'manufacturing',
    label: 'Manufactura BOM y Calidad QA',
    shortLabel: 'Manufactura',
    icon: Factory,
    group: 'Planta y Calidad',
    description: 'Fórmulas BOM, órdenes de producción, costeo real, QA y Recall',
  },
  {
    id: 'distribution_dsd',
    label: 'Distribución y Preventa DSD',
    shortLabel: 'Rutas DSD',
    icon: Route,
    group: 'Comercial y Flota DSD',
    description: 'Listas de precios, preventa en ruta, cargas de camión y liquidación',
  },
  {
    id: 'returnables_assets',
    label: 'Envases y Comodatos',
    shortLabel: 'Envases',
    icon: PackageCheck,
    group: 'Comercial y Flota DSD',
    description: 'Kardex de envases retornables por cliente y activos en comodato',
  },
  {
    id: 'pos_horeca',
    label: 'POS Mostrador HoReCa',
    shortLabel: 'POS Caja',
    icon: Receipt,
    group: 'Comercial y Flota DSD',
    description: 'Caja rápida bimoneda USD/Bs, mesas/KDS, recetas BOM y Cierre Z',
  },
  // Departamento 2: Compras, Administración y Contabilidad (3 módulos)
  {
    id: 'purchases',
    label: 'Compras y Cotizador',
    shortLabel: 'Compras',
    icon: ShoppingCart,
    group: 'Compras, Administración y Contabilidad',
    description: 'Lotes, solicitudes desde Ventas, pagos y aprobaciones',
  },
  {
    id: 'market',
    label: 'Kalpe Market B2B',
    shortLabel: 'Market',
    icon: Store,
    group: 'Compras, Administración y Contabilidad',
    description: 'Explora proveedores verificados, sincroniza precios y gestiona tu Portal',
  },
  {
    id: 'finance',
    label: 'Administración y Contabilidad',
    shortLabel: 'Finanzas',
    icon: Landmark,
    group: 'Compras, Administración y Contabilidad',
    description: 'Cuentas por Pagar, Facturación Clientes, SENIAT, Contabilidad y Mobiliario',
  },
  // Departamento 3: Operaciones y Flota
  {
    id: 'operations',
    label: 'Operaciones, Asistencia y Limpieza',
    shortLabel: 'Operaciones',
    icon: ClipboardCheck,
    group: 'Operaciones y Flota',
    description: 'Líderes asignados, inspecciones, entradas/salidas y cronogramas de visitas y limpieza',
  },
  {
    id: 'machinery',
    label: 'Maquinarias y Cronograma',
    shortLabel: 'Maquinaria',
    icon: Wrench,
    group: 'Operaciones y Flota',
    description: 'Flota completa, técnicos editables, calendario, traslados y retiros',
  },
  // Departamento 4: Talento Humano, Nómina, EPP y LOPCYMAT
  {
    id: 'hr',
    label: 'Nómina, EPP y LOPCYMAT',
    shortLabel: 'Nómina / SSL',
    icon: Users,
    group: 'Talento Humano, Nómina y Comercial',
    description: 'Nómina por sede, Selección, EPP/Uniformes y Seguridad y Salud Laboral (INPSASEL)',
  },
  {
    id: 'epp',
    label: 'EPP y Uniformes (Acceso Directo)',
    shortLabel: 'EPP',
    icon: HardHat,
    group: 'Talento Humano, Nómina y Comercial',
    description: 'Control directo de prendas entregadas, retornos y actas LOPCYMAT',
  },
  {
    id: 'reception',
    label: 'Recepción y Vigilancia',
    shortLabel: 'Recepción',
    icon: PhoneIncoming,
    group: 'Talento Humano, Nómina y Comercial',
    description: 'Visitas, paquetes y validación de salidas internas',
  },
  {
    id: 'sales',
    label: 'Ventas y Licitaciones',
    shortLabel: 'Ventas',
    icon: TrendingUp,
    group: 'Talento Humano, Nómina y Comercial',
    description: 'Cotización con inventario, solicitudes a Compras y propuestas PDF',
  },
  // Departamento 5: Formatos PDF, Seguridad y Auditoría (2 módulos)
  {
    id: 'note_editor',
    label: 'Centro de Notas y Plantillas PDF',
    shortLabel: 'Plantillas',
    icon: FileEdit,
    group: 'Formatos PDF, Seguridad y Auditoría',
    description: 'Edita textos y encabezados de todos los documentos exportables',
  },
  {
    id: 'team',
    label: 'Equipo, Roles y Auditoría',
    shortLabel: 'Equipo',
    icon: ShieldCheck,
    group: 'Formatos PDF, Seguridad y Auditoría',
    description: 'Códigos de acceso, permisos, bloqueos y bitácora',
  },
];

export function getAllowedNavItems(snapshot: ErpSnapshot, userRole: ErpRole): ErpNavItem[] {
  const allowedCodes = getAllowedModuleCodesForRole(snapshot.workspace, userRole);
  const enabledModules = resolveEnabledModules(snapshot.activeCompany, snapshot.workspace);
  return ERP_NAV_ITEMS.filter(
    (item) =>
      isModuleIdAllowed(item.id, allowedCodes) &&
      isModuleEnabledByIndustryProfile(item.id, enabledModules)
  );
}

interface AppShellProps {
  snapshot: ErpSnapshot;
  activeModule: ErpModuleId;
  userRole: ErpRole;
  userName: string;
  darkMode: boolean;
  isOnline: boolean;
  syncFromCache: boolean;
  hasPendingWrites: boolean;
  manualSignalSaver?: boolean;
  slowConnection?: boolean;
  connectionLabel?: string;
  onToggleManualSignalSaver?: (enabled: boolean) => void;
  onOpenPermissionsSignal?: () => void;
  onToggleTheme: () => void;
  onSelectModule: (id: ErpModuleId) => void;
  onConfirmSwitchCompany: (company: Company) => Promise<void>;
  onUpdateBcvRate: (rate: number) => Promise<void>;
  onSyncBcvRate?: () => Promise<number | null>;
  onOpenQrScanner: () => void;
  onOpenImport: () => void;
  onOpenLegal?: () => void;
  onOpenSuperAdmin?: () => void;
  isSuperAdmin?: boolean;
  onBackToProjects: () => void;
  onSignOut: () => void;
  children: React.ReactNode;
}

export const AppShell: React.FC<AppShellProps> = ({
  snapshot,
  activeModule,
  userRole,
  userName,
  darkMode,
  isOnline,
  syncFromCache,
  hasPendingWrites,
  manualSignalSaver = false,
  slowConnection = false,
  connectionLabel = 'Red estable',
  onToggleManualSignalSaver,
  onOpenPermissionsSignal,
  onToggleTheme,
  onSelectModule,
  onConfirmSwitchCompany,
  onUpdateBcvRate,
  onSyncBcvRate,
  onOpenQrScanner,
  onOpenImport,
  onOpenLegal,
  onOpenSuperAdmin,
  isSuperAdmin = false,
  onBackToProjects,
  onSignOut,
  children,
}) => {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [companyDropdownOpen, setCompanyDropdownOpen] = useState(false);
  const [pendingSwitchCompany, setPendingSwitchCompany] = useState<Company | null>(null);
  const [switchingCompany, setSwitchingCompany] = useState(false);
  const [bcvModalOpen, setBcvModalOpen] = useState(false);
  const [bcvInput, setBcvInput] = useState('');
  const [syncingBcv, setSyncingBcv] = useState(false);
  const [alertsOpen, setAlertsOpen] = useState(false);
  const [helpOpen, setHelpOpen] = useState(false);
  const [aiModalOpen, setAiModalOpen] = useState(false);

  const activeCompany = snapshot.activeCompany;
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const roleLabel = resolveRoleLabel(snapshot.workspace, userRole);

  const allowedItems = useMemo(() => getAllowedNavItems(snapshot, userRole), [snapshot, userRole]);
  const groupedNav = useMemo(() => {
    return APK_DEPARTMENT_ORDER.map((group) => ({
      group,
      items: allowedItems.filter((i) => i.group === group),
    })).filter((g) => g.items.length > 0);
  }, [allowedItems]);

  const mobileQuickIds = useMemo(() => {
    const preferred: ErpModuleId[] = ['dashboard', 'deliveries', 'purchases', 'catalogs'];
    const allowedSet = new Set(allowedItems.map((i) => i.id));
    const result = preferred.filter((id) => allowedSet.has(id));
    for (const item of allowedItems) {
      if (result.length >= 4) break;
      if (!result.includes(item.id)) result.push(item.id);
    }
    return result;
  }, [allowedItems]);

  const operationalAlerts = useMemo(() => buildOperationalAlerts(snapshot), [snapshot]);
  const totalAlerts = useMemo(
    () => operationalAlerts.reduce((acc, a) => acc + a.count, 0),
    [operationalAlerts]
  );

  const handleRequestSwitch = (company: Company) => {
    setCompanyDropdownOpen(false);
    if (company.id === activeCompany?.id) return;
    setPendingSwitchCompany(company);
  };

  const executeCompanySwitch = async () => {
    if (!pendingSwitchCompany) return;
    setSwitchingCompany(true);
    try {
      await onConfirmSwitchCompany(pendingSwitchCompany);
      setPendingSwitchCompany(null);
    } finally {
      setSwitchingCompany(false);
    }
  };

  const saveBcv = async (e: React.FormEvent) => {
    e.preventDefault();
    const val = parseFloat(bcvInput);
    if (!Number.isFinite(val) || val <= 0) return;
    await onUpdateBcvRate(val);
    setBcvModalOpen(false);
  };

  const renderNavGroups = (onPick?: () => void) => (
    <div className="space-y-3 pb-10">
      {groupedNav.map(({ group, items }) => (
        <div key={group} className="space-y-0.5">
          <div className="px-3 pb-0.5 pt-1 text-[10px] font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
            {group}
          </div>
          {items.map((item) => {
            const active = activeModule === item.id;
            const Icon = item.icon;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => {
                  onSelectModule(item.id);
                  onPick?.();
                }}
                className={`flex w-full items-center gap-2.5 rounded-xl px-3 py-1.5 text-left text-xs font-semibold transition ${
                  active
                    ? 'bg-kalpe-primary text-kalpe-primaryInk shadow-sm'
                    : 'text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink'
                }`}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span className="truncate">{item.label}</span>
              </button>
            );
          })}
        </div>
      ))}
    </div>
  );

  return (
    <div className="safe-top flex h-screen w-full overflow-hidden bg-kalpe-bg text-kalpe-ink">
      {/* Desktop Sidebar organized by exact 5 APK Departments */}
      <aside className="no-print hidden w-72 shrink-0 flex-col border-r border-kalpe-border bg-kalpe-surface lg:flex">
        <div className="flex items-center gap-3 border-b border-kalpe-border px-4 py-3.5">
          <CompanyLogoBadge
            company={activeCompany}
            fallbackName={snapshot.workspace?.name || 'Kalpe ERP'}
            size={38}
          />
          <div className="min-w-0 flex-1">
            <div className="truncate text-sm font-extrabold">
              {activeCompany?.shortName || snapshot.workspace?.name || 'Kalpe ERP'}
            </div>
            <div className="truncate font-mono text-[10px] font-semibold text-kalpe-primary">
              {roleLabel} · {userName}
            </div>
          </div>
        </div>

        <nav data-tour-id="nav_departments_hub" className="flex-1 overflow-y-auto px-3 pt-2.5">
          {renderNavGroups()}
        </nav>

        <div className="space-y-1 border-t border-kalpe-border bg-kalpe-surface px-3 py-2.5">
          <button
            type="button"
            onClick={onBackToProjects}
            className="flex w-full items-center gap-2.5 rounded-xl px-3 py-1.5 text-xs font-semibold text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
          >
            <FolderKanban className="h-4 w-4" />
            Cambiar de proyecto
          </button>
          <button
            type="button"
            onClick={onSignOut}
            className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-xs font-semibold text-kalpe-crimson hover:bg-kalpe-crimson-soft"
          >
            <LogOut className="h-4 w-4" />
            Cerrar sesión
          </button>
        </div>
      </aside>

      {/* Main Column */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Top Context Bar */}
        <header className="no-print z-30 flex h-16 shrink-0 items-center justify-between gap-2 border-b border-kalpe-border bg-kalpe-surface px-4">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              className="flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-ink lg:hidden"
              aria-label="Abrir menú"
            >
              <Menu className="h-5 w-5" />
            </button>

            {/* Active Company Selector with Strict Confirmation */}
            <div className="relative">
              <button
                type="button"
                data-tour-id="company_selector_chip"
                onClick={() => setCompanyDropdownOpen((v) => !v)}
                className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-1.5 text-left transition hover:border-kalpe-primary"
              >
                <CompanyLogoBadge company={activeCompany} fallbackName="KP" size={28} />
                <div className="max-w-[130px] sm:max-w-[210px]">
                  <div className="truncate text-xs font-bold leading-tight">
                    {activeCompany?.shortName || 'Sin empresa'}
                  </div>
                  <div className="truncate font-mono text-[10px] text-kalpe-inkMuted">
                    {activeCompany?.rif || 'Selecciona empresa'}
                  </div>
                </div>
                <ChevronDown className="h-4 w-4 text-kalpe-inkMuted" />
              </button>

              {companyDropdownOpen && (
                <>
                  <div
                    className="fixed inset-0 z-30"
                    onClick={() => setCompanyDropdownOpen(false)}
                  />
                  <div className="absolute left-0 top-full z-40 mt-2 w-80 rounded-2xl border border-kalpe-border bg-kalpe-surface p-2 shadow-2xl">
                    <div className="px-3 py-1.5 text-[10px] font-bold uppercase tracking-wider text-kalpe-inkMuted">
                      Empresas aisladas ({snapshot.companies.length})
                    </div>
                    <div className="max-h-72 space-y-1 overflow-y-auto">
                      {snapshot.companies.map((c) => {
                        const isCurrent = c.id === activeCompany?.id;
                        return (
                          <button
                            key={c.id}
                            type="button"
                            onClick={() => handleRequestSwitch(c)}
                            className={`flex w-full items-center justify-between gap-2.5 rounded-xl px-2.5 py-2 text-left text-xs transition ${
                              isCurrent
                                ? 'bg-kalpe-primary-soft font-bold text-kalpe-primary'
                                : 'hover:bg-kalpe-surfaceAlt'
                            }`}
                          >
                            <div className="flex min-w-0 items-center gap-2.5">
                              <CompanyLogoBadge company={c} size={30} />
                              <div className="min-w-0">
                                <div className="truncate font-semibold">{c.name}</div>
                                <div className="font-mono text-[10px] text-kalpe-inkMuted">{c.rif}</div>
                              </div>
                            </div>
                            {isCurrent && (
                              <span className="shrink-0 rounded-full bg-kalpe-primary px-2 py-0.5 text-[10px] font-bold text-kalpe-primaryInk">
                                Activa
                              </span>
                            )}
                          </button>
                        );
                      })}
                    </div>
                    <div className="mt-2 space-y-1 border-t border-kalpe-border pt-2">
                      <button
                        type="button"
                        onClick={() => {
                          setCompanyDropdownOpen(false);
                          onSelectModule('catalogs');
                        }}
                        className="flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-bold text-kalpe-primary hover:bg-kalpe-primary-soft"
                      >
                        <Plus className="h-3.5 w-3.5" /> + Nueva / Gestionar Empresas
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setCompanyDropdownOpen(false);
                          onBackToProjects();
                        }}
                        className="flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-semibold text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
                      >
                        <FolderKanban className="h-3.5 w-3.5" /> Cambiar / Crear Proyecto
                      </button>
                      {onOpenPermissionsSignal && (
                        <button
                          type="button"
                          onClick={() => {
                            setCompanyDropdownOpen(false);
                            onOpenPermissionsSignal();
                          }}
                          className="flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-semibold text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
                        >
                          <Wifi className="h-3.5 w-3.5 text-kalpe-primary" /> Permisos y Ahorro de Señal
                        </button>
                      )}
                      {onOpenLegal && (
                        <button
                          type="button"
                          onClick={() => {
                            setCompanyDropdownOpen(false);
                            onOpenLegal();
                          }}
                          className="flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-semibold text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
                        >
                          <ShieldCheck className="h-3.5 w-3.5 text-kalpe-emerald" /> Privacidad, Legal y Cuenta
                        </button>
                      )}
                      {isSuperAdmin && onOpenSuperAdmin && (
                        <button
                          type="button"
                          onClick={() => {
                            setCompanyDropdownOpen(false);
                            onOpenSuperAdmin();
                          }}
                          className="flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-bold text-kalpe-amber hover:bg-kalpe-amber-soft"
                        >
                          <ShieldAlert className="h-3.5 w-3.5" /> Consola Super-Admin
                        </button>
                      )}
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>

          <div className="flex items-center gap-1.5 sm:gap-2">
            {/* Global QR Scanner Button */}
            <button
              type="button"
              data-tour-id="topbar_qr_scanner_button"
              onClick={onOpenQrScanner}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
              title="Escáner QR Global (SKU, Maquinaria, Notas, OC)"
            >
              <QrCode className="h-4 w-4 text-kalpe-primary" />
              <span className="hidden md:inline">QR</span>
            </button>

            {/* Global Excel/CSV Importer Button */}
            <button
              type="button"
              data-tour-id="quick_import_file_button"
              onClick={onOpenImport}
              className="flex h-10 items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
              title="Importador Excel/CSV (Productos, Precios, Dotaciones, Personal, Flota)"
            >
              <FileSpreadsheet className="h-4 w-4 text-kalpe-emerald" />
              <span className="hidden md:inline">Importar</span>
            </button>

            {/* Live Sync, Signal Saver & Permissions Trigger */}
            <button
              type="button"
              onClick={onOpenPermissionsSignal}
              title={
                manualSignalSaver
                  ? 'Modo Ahorro de Señal activo. Haz clic para reconectar o revisar permisos.'
                  : !isOnline || syncFromCache
                    ? 'Trabajando sin conexión (ahorro de señal automático). Haz clic para ver estado.'
                    : slowConnection
                      ? `Conexión lenta (${connectionLabel}). Haz clic para activar Ahorro de Señal o revisar permisos.`
                      : hasPendingWrites
                        ? 'Sincronizando cambios en tiempo real...'
                        : 'En línea · Haz clic para revisar permisos y ahorro de señal'
              }
              className={`flex h-10 items-center gap-1.5 rounded-xl border px-2.5 text-[11px] font-semibold transition hover:opacity-90 ${
                !isOnline || syncFromCache || manualSignalSaver || slowConnection
                  ? 'border-kalpe-amber/40 bg-kalpe-amber/10 text-kalpe-amber'
                  : hasPendingWrites
                    ? 'border-kalpe-primary/40 bg-kalpe-primary-soft text-kalpe-primary'
                    : 'border-kalpe-emerald/40 bg-kalpe-emerald-soft text-kalpe-emerald'
              }`}
            >
              {!isOnline || syncFromCache || manualSignalSaver ? (
                <>
                  <WifiOff className="h-3.5 w-3.5" />
                  <span className="hidden xl:inline">
                    {manualSignalSaver ? 'Ahorro señal' : 'Sin conexión'}
                  </span>
                </>
              ) : hasPendingWrites ? (
                <>
                  <RefreshCw className="h-3.5 w-3.5 animate-spin" />
                  <span className="hidden xl:inline">Sincronizando</span>
                </>
              ) : (
                <>
                  <Wifi className="h-3.5 w-3.5" />
                  <span className="hidden xl:inline">
                    {slowConnection ? `Lenta (${connectionLabel})` : 'En línea'}
                  </span>
                </>
              )}
            </button>

            <button
              type="button"
              data-tour-id="topbar_ai_advisor_button"
              onClick={() => setAiModalOpen(true)}
              className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#7C3AED] to-[#2563EB] px-3 py-2 text-xs font-extrabold text-white shadow-sm transition hover:opacity-95"
              title="Abrir Asesor Gerencial IA Unificado (3-en-1)"
            >
              <Sparkles className="h-4 w-4" />
              <span className="hidden sm:inline">Asesor IA</span>
            </button>

            <button
              type="button"
              data-tour-id="bcv_rate_button"
              onClick={() => {
                setBcvInput(bcvRate.toFixed(2));
                setBcvModalOpen(true);
              }}
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 font-mono text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
              title="Actualizar tasa BCV"
            >
              BCV {bcvRate.toFixed(2)}
            </button>

            <button
              type="button"
              data-tour-id="topbar_alerts_button"
              onClick={() => setAlertsOpen((v) => !v)}
              className="relative flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-ink hover:border-kalpe-primary"
              aria-label="Alertas"
            >
              <Bell className="h-4 w-4" />
              {totalAlerts > 0 && (
                <span className="absolute -right-1 -top-1 flex h-5 min-w-[20px] items-center justify-center rounded-full bg-kalpe-crimson px-1 font-mono text-[10px] font-bold text-white">
                  {totalAlerts}
                </span>
              )}
            </button>

            <button
              type="button"
              onClick={() => setHelpOpen(true)}
              className="flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-primary hover:border-kalpe-primary"
              aria-label="Tour interactivo y ayuda"
              title="Tutorial interactivo paso a paso"
            >
              <HelpCircle className="h-4 w-4" />
            </button>

            <button
              type="button"
              onClick={onToggleTheme}
              className="flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-ink hover:border-kalpe-primary"
              aria-label="Cambiar tema"
            >
              {darkMode ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
          </div>
        </header>

        {/* Offline / Signal-Saver / Slow-Network Banner */}
        {(!isOnline || manualSignalSaver || slowConnection) && (
          <div className="no-print flex flex-wrap items-center justify-between gap-2 border-b border-kalpe-amber/30 bg-kalpe-amber/10 px-4 py-2 text-xs text-kalpe-amber">
            <div className="flex items-center gap-2 font-semibold">
              <WifiOff className="h-4 w-4 shrink-0" />
              <span>
                {!isOnline
                  ? 'Sin conexión — Ahorro de señal activo: los cambios se guardan localmente y se sincronizarán al recuperar red.'
                  : manualSignalSaver
                    ? 'Modo Ahorro de Señal activo: sincronización pausada para cuidar señal/datos.'
                    : `Señal lenta detectada (${connectionLabel}). Puedes activar Ahorro de Señal para trabajar sin cortes.`}
              </span>
            </div>
            <div className="flex items-center gap-2">
              {manualSignalSaver && onToggleManualSignalSaver && (
                <button
                  type="button"
                  onClick={() => onToggleManualSignalSaver(false)}
                  className="rounded-lg bg-kalpe-emerald px-2.5 py-1 text-[11px] font-bold text-white"
                >
                  Reconectar ahora
                </button>
              )}
              {!manualSignalSaver && slowConnection && onToggleManualSignalSaver && (
                <button
                  type="button"
                  onClick={() => onToggleManualSignalSaver(true)}
                  className="rounded-lg bg-kalpe-amber px-2.5 py-1 text-[11px] font-bold text-slate-950"
                >
                  Activar ahorro
                </button>
              )}
              {onOpenPermissionsSignal && (
                <button
                  type="button"
                  onClick={onOpenPermissionsSignal}
                  className="rounded-lg border border-kalpe-amber/40 px-2.5 py-1 text-[11px] font-bold"
                >
                  Estado y permisos
                </button>
              )}
            </div>
          </div>
        )}

        {/* Workspace Scroll Content */}
        <main className="flex-1 overflow-y-auto p-4 pb-24 sm:p-6 lg:pb-8">{children}</main>

        {/* Mobile/iOS Bottom Nav (4 quick + 5th full 5-Department Hub Drawer 1:1 APK) */}
        <nav className="no-print safe-bottom fixed bottom-0 left-0 right-0 z-30 flex items-center justify-around border-t border-kalpe-border bg-kalpe-surface/95 px-2 py-1.5 backdrop-blur lg:hidden">
          {mobileQuickIds.map((id) => {
            const item = ERP_NAV_ITEMS.find((n) => n.id === id);
            if (!item) return null;
            const Icon = item.icon;
            const active = activeModule === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => onSelectModule(id)}
                className={`flex min-h-[48px] min-w-[56px] flex-col items-center justify-center rounded-xl px-2 py-1 text-[10px] font-semibold ${
                  active ? 'text-kalpe-primary' : 'text-kalpe-inkMuted'
                }`}
              >
                <Icon className="mb-0.5 h-5 w-5" />
                <span>{item.shortLabel}</span>
              </button>
            );
          })}
          <button
            type="button"
            onClick={() => setMobileMenuOpen(true)}
            className={`flex min-h-[48px] min-w-[56px] flex-col items-center justify-center rounded-xl px-2 py-1 text-[10px] font-semibold ${
              mobileMenuOpen ? 'text-kalpe-primary' : 'text-kalpe-inkMuted'
            }`}
          >
            <LayoutGrid className="mb-0.5 h-5 w-5" />
            <span>Módulos</span>
          </button>
        </nav>
      </div>

      {/* Mobile Drawer with all 5 Departments */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 flex bg-black/70 lg:hidden">
          <div className="flex h-full w-80 flex-col bg-kalpe-surface p-4 shadow-2xl">
            <div className="mb-3 flex items-center justify-between border-b border-kalpe-border pb-3">
              <div className="flex min-w-0 items-center gap-2.5">
                <CompanyLogoBadge
                  company={activeCompany}
                  fallbackName={snapshot.workspace?.name || 'Kalpe ERP'}
                  size={36}
                />
                <div className="min-w-0">
                  <div className="truncate text-sm font-bold">
                    {activeCompany?.shortName || snapshot.workspace?.name || 'Kalpe ERP'}
                  </div>
                  <div className="truncate font-mono text-[10px] text-kalpe-primary">
                    {roleLabel} · {userName}
                  </div>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-kalpe-inkMuted"
                aria-label="Cerrar menú"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="flex-1 overflow-y-auto">{renderNavGroups(() => setMobileMenuOpen(false))}</div>
            <div className="mt-3 space-y-1 border-t border-kalpe-border pt-3">
              <button
                type="button"
                onClick={onBackToProjects}
                className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                <FolderKanban className="h-4 w-4" />
                Cambiar de proyecto
              </button>
              <button
                type="button"
                onClick={onSignOut}
                className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-xs font-semibold text-kalpe-crimson"
              >
                <LogOut className="h-4 w-4" />
                Cerrar sesión
              </button>
            </div>
          </div>
          <div className="flex-1" onClick={() => setMobileMenuOpen(false)} />
        </div>
      )}

      {/* Mandatory Company-Switch Confirmation Modal */}
      {pendingSwitchCompany && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md space-y-4 rounded-2xl border border-kalpe-amber/50 bg-kalpe-surface p-6 shadow-2xl">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-kalpe-amber-soft text-kalpe-amber">
                <AlertTriangle className="h-5 w-5" />
              </div>
              <div>
                <h3 className="text-base font-bold">¿Seguro que deseas cambiar de empresa?</h3>
                <p className="mt-1 text-xs leading-relaxed text-kalpe-inkMuted">
                  Vas a salir de <strong className="text-kalpe-ink">{activeCompany?.name}</strong> y
                  entrar en <strong className="text-kalpe-ink">{pendingSwitchCompany.name}</strong>.
                  Todos los módulos, inventario, personal y códigos QR cambiarán a esa empresa para
                  evitar mezclar información.
                </p>
              </div>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setPendingSwitchCompany(null)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={executeCompanySwitch}
                disabled={switchingCompany}
                className="rounded-xl bg-kalpe-amber px-4 py-2 text-xs font-bold text-white disabled:opacity-60"
              >
                {switchingCompany ? 'Cambiando...' : `Sí, cambiar a ${pendingSwitchCompany.shortName}`}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* BCV Rate Modal with Official Auto-Sync (1:1 APK) */}
      {bcvModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
          <form
            onSubmit={saveBcv}
            className="w-full max-w-sm space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-5 shadow-2xl"
          >
            <div>
              <h3 className="text-base font-bold">Tasa Oficial BCV (Bs./USD)</h3>
              {snapshot.settings?.bcvLastSyncDate && (
                <p className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                  Última sincronización: {snapshot.settings.bcvLastSyncDate}
                  {snapshot.settings.bcvSource ? ` · ${snapshot.settings.bcvSource}` : ''}
                </p>
              )}
            </div>
            {onSyncBcvRate && (
              <button
                type="button"
                disabled={syncingBcv}
                onClick={async () => {
                  setSyncingBcv(true);
                  try {
                    const synced = await onSyncBcvRate();
                    if (synced) setBcvInput(synced.toFixed(2));
                  } finally {
                    setSyncingBcv(false);
                  }
                }}
                className="flex w-full items-center justify-center gap-2 rounded-xl border border-kalpe-emerald/40 bg-kalpe-emerald-soft px-3.5 py-2.5 text-xs font-bold text-kalpe-emerald hover:opacity-90 disabled:opacity-60"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${syncingBcv ? 'animate-spin' : ''}`} />
                {syncingBcv ? 'Consultando tasa oficial BCV...' : 'Sincronizar Tasa BCV Oficial'}
              </button>
            )}
            <input
              type="number"
              step="0.01"
              required
              value={bcvInput}
              onChange={(e) => setBcvInput(e.target.value)}
              className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2.5 font-mono text-base font-bold outline-none focus:border-kalpe-primary"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setBcvModalOpen(false)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="submit"
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                Guardar tasa
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Alerts Drawer powered by ErpAlertsEngine (1:1 APK) */}
      {alertsOpen && (
        <div className="fixed inset-0 z-50 flex justify-end bg-black/60">
          <div className="flex h-full w-full max-w-sm flex-col bg-kalpe-surface p-5 shadow-2xl">
            <div className="mb-4 flex items-center justify-between border-b border-kalpe-border pb-3">
              <div>
                <h3 className="text-sm font-bold">Centro de Alertas — {activeCompany?.shortName}</h3>
                <p className="text-[11px] text-kalpe-inkMuted">
                  {operationalAlerts.length} categoría(s) activa(s) · {totalAlerts} evento(s)
                </p>
              </div>
              <button
                type="button"
                onClick={() => setAlertsOpen(false)}
                className="flex h-10 w-10 items-center justify-center rounded-lg text-kalpe-inkMuted"
                aria-label="Cerrar alertas"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="flex-1 space-y-2.5 overflow-y-auto text-xs">
              {operationalAlerts.length === 0 ? (
                <div className="rounded-xl border border-kalpe-emerald/30 bg-kalpe-emerald-soft/40 p-4 text-center font-semibold text-kalpe-emerald">
                  Sin alertas críticas ni pendientes para {activeCompany?.shortName}.
                </div>
              ) : (
                operationalAlerts.map((al) => (
                  <button
                    key={al.id}
                    type="button"
                    onClick={() => {
                      onSelectModule(al.moduleId);
                      setAlertsOpen(false);
                    }}
                    className={`flex w-full items-start justify-between gap-3 rounded-xl border p-3 text-left transition hover:border-kalpe-primary ${
                      al.severity === 'CRITICA'
                        ? 'border-kalpe-crimson/40 bg-kalpe-crimson-soft/30'
                        : al.severity === 'MEDIA'
                          ? 'border-kalpe-amber/40 bg-kalpe-amber-soft/25'
                          : 'border-kalpe-border bg-kalpe-bg/60'
                    }`}
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5">
                        <span
                          className={`rounded-full px-1.5 py-0.5 text-[9px] font-extrabold ${
                            al.severity === 'CRITICA'
                              ? 'bg-kalpe-crimson text-white'
                              : al.severity === 'MEDIA'
                                ? 'bg-kalpe-amber text-white'
                                : 'bg-kalpe-primary-soft text-kalpe-primary'
                          }`}
                        >
                          {al.severity}
                        </span>
                        <span className="truncate font-bold text-kalpe-ink">{al.title}</span>
                      </div>
                      <p className="mt-1 text-[11px] text-kalpe-inkMuted">{al.detail}</p>
                    </div>
                    <span className="shrink-0 font-mono text-sm font-extrabold text-kalpe-ink">
                      {al.count}
                    </span>
                  </button>
                ))
              )}
            </div>
          </div>
        </div>
      )}

      <ModalDialog
        open={aiModalOpen}
        title="Asesor Gerencial IA Unificado (3-en-1)"
        subtitle={`CEO Crítico + Enfoque de Energía + Ideas Frescas con datos en vivo de ${activeCompany?.shortName || 'Empresa'}`}
        size="xl"
        onClose={() => setAiModalOpen(false)}
      >
        <ExecutiveAiPanel snapshot={snapshot} />
      </ModalDialog>

      <SpotlightTourOverlay
        open={helpOpen}
        onClose={() => setHelpOpen(false)}
        context="erp"
        activeModule={activeModule}
        userRole={userRole}
        allowedModules={allowedItems.map((i) => i.id)}
        onNavigateModule={onSelectModule}
      />
    </div>
  );
};
