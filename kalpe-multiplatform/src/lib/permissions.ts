import type { CustomRoleDefinition, SharedWorkspace, MachineryServiceConfig } from './types';

function isPlainObject(value: unknown): value is Record<string, unknown> {
  if (typeof value !== 'object' || value === null) return false;
  const proto = Object.getPrototypeOf(value);
  return proto === Object.prototype || proto === null;
}

/**
 * Recursively removes `undefined` keys and replaces `NaN`/`Infinity` with 0.
 * Preserves Firestore FieldValue sentinels (serverTimestamp, arrayUnion, etc.),
 * Timestamps, Dates, and non-plain objects untouched.
 */
export function stripUndefinedDeep<T>(value: T): T {
  if (value === undefined) return value;
  if (typeof value === 'number') {
    return (Number.isFinite(value) ? value : 0) as unknown as T;
  }
  if (Array.isArray(value)) {
    return value
      .filter((item) => item !== undefined)
      .map((item) => stripUndefinedDeep(item)) as unknown as T;
  }
  if (isPlainObject(value)) {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value)) {
      if (v === undefined) continue;
      out[k] = stripUndefinedDeep(v);
    }
    return out as T;
  }
  return value;
}

/**
 * Prepares a patch object for `updateDoc`, stripping `undefined`, `id`, `createdAt`,
 * `userId`, and any extra forbidden immutable fields (such as `companyId`).
 */
export function sanitizeUpdatePayload<T extends Record<string, unknown>>(
  patch: T,
  extraForbiddenKeys: string[] = []
): Record<string, unknown> {
  const forbidden = new Set(['id', 'createdAt', 'userId', ...extraForbiddenKeys]);
  const cleaned = stripUndefinedDeep(patch) as Record<string, unknown>;
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(cleaned)) {
    if (forbidden.has(k) || v === undefined) continue;
    out[k] = v;
  }
  return out;
}

export function clampStr(value: unknown, maxLen: number, fallback = ''): string {
  const s = String(value ?? '').trim();
  if (!s) return fallback.slice(0, maxLen);
  return s.slice(0, maxLen);
}

export function clampInt(value: unknown, min: number, max: number, fallback = min): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.round(n)));
}

export function clampNum(value: unknown, min: number, max: number, fallback = min): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, n));
}

export function formatFirestoreError(err: unknown, context?: string): string {
  const code = String((err as { code?: string })?.code || '').toLowerCase();
  const raw = err instanceof Error ? err.message : String(err || '');
  const lower = raw.toLowerCase();
  const prefix = context ? `${context}: ` : '';

  if (
    code.includes('permission-denied') ||
    lower.includes('missing or insufficient permissions') ||
    lower.includes('permission_denied')
  ) {
    return `${prefix}Tu rol actual no tiene permiso para realizar esta acción o faltan datos válidos en el formulario.`;
  }
  if (lower.includes('unsupported field value: undefined') || lower.includes('invalid data')) {
    return `${prefix}Se detectó un campo vacío o inválido antes de guardar. Verifica los campos obligatorios e intenta de nuevo.`;
  }
  if (code.includes('unauthenticated') || lower.includes('not authenticated') || lower.includes('auth/')) {
    return `${prefix}Tu sesión venció o requiere reconexión. Vuelve a iniciar sesión con Google.`;
  }
  if (
    code.includes('unavailable') ||
    code.includes('deadline-exceeded') ||
    lower.includes('network') ||
    lower.includes('failed to fetch') ||
    lower.includes('offline')
  ) {
    return `${prefix}Sin conexión estable con el servidor. Los cambios se sincronizarán al recuperar internet.`;
  }
  if (code.includes('not-found') || lower.includes('no document to update')) {
    return `${prefix}El registro ya no existe o fue eliminado desde otro dispositivo.`;
  }
  if (code.includes('failed-precondition') || lower.includes('index')) {
    return `${prefix}La consulta requiere sincronizar el estado actual del proyecto. Recarga e intenta de nuevo.`;
  }
  if (code.includes('resource-exhausted') || lower.includes('quota')) {
    return `${prefix}El servicio alcanzó temporalmente su límite de solicitudes. Espera unos segundos e intenta de nuevo.`;
  }
  if (lower.includes('app check') || lower.includes('api key') || lower.includes('app id')) {
    return `${prefix}Falta configurar correctamente la credencial Web de Firebase para esta función en Windows.`;
  }
  return raw ? `${prefix}${raw}` : `${prefix}No se pudo completar la operación.`;
}

// ---------- ROLE CAPABILITY MATRIX (1:1 MIRROR OF firestore.rules) ----------

function getCustomRoleDef(ws: SharedWorkspace | null | undefined, roleCode: string): CustomRoleDefinition | null {
  if (!ws || !roleCode || !roleCode.startsWith('CUSTOM_')) return null;
  const raw = ws.customRoles;
  if (!raw) return null;
  if (Array.isArray(raw)) {
    return raw.find((r) => r && r.code.toUpperCase() === roleCode) || null;
  }
  if (typeof raw === 'object') {
    const direct = (raw as Record<string, CustomRoleDefinition>)[roleCode];
    if (direct) return direct;
    return Object.values(raw).find((r) => r && r.code?.toUpperCase() === roleCode) || null;
  }
  return null;
}

export interface RoleCapabilities {
  roleCode: string;
  isOwner: boolean;
  isGerencia: boolean;
  isAdminOrGerencia: boolean;
  // Listener gates
  canListMemberCredentials: boolean;
  canListMarketConnections: boolean;
  // Companies
  canManageCompanies: boolean;
  canDeleteCompanies: boolean;
  // Catalogs & Inventory
  canDeleteProducts: boolean;
  canDeleteSuppliers: boolean;
  canDeleteClients: boolean;
  canWriteSpecialInventory: boolean;
  canDeleteSpecialInventory: boolean;
  // Notes & Operations
  canVoidNotes: boolean;
  canDeleteDeliveryNotes: boolean;
  canDeleteSpecialServices: boolean;
  canWriteOperations: boolean;
  canUpdateOperations: boolean;
  canDeleteOperations: boolean;
  canWriteAttendance: boolean;
  canWriteCleaning: boolean;
  canAssignLeaders: boolean;
  // Purchases & Quotes
  canApprovePurchases: boolean;
  canReceivePurchases: boolean;
  canPayPurchaseOrders: boolean;
  canDeletePurchaseRequest: (status: string) => boolean;
  canManageQuotes: boolean;
  canManageSalesQuoteRequests: boolean;
  // Finance & Invoices
  canPayInvoices: boolean;
  canDeleteVendorInvoices: boolean;
  canCreateAccounting: boolean;
  canUpdateAccounting: boolean;
  canDeleteAccounting: boolean;
  canManageFixedAssets: boolean;
  canManageVehicles: boolean;
  canManageClientInvoices: boolean;
  canDeleteClientInvoices: boolean;
  // HR, Payroll & LOPCYMAT SSL
  canManagePayroll: boolean;
  canManageSsl: boolean;
  canCreateCandidates: boolean;
  canManageCandidates: boolean;
  canDeleteWorkers: boolean;
  // Machinery & Transport & Reception
  canDeleteMachinery: boolean;
  canManageTechnicians: boolean;
  canDeleteTechnicians: boolean;
  canDeleteTransport: boolean;
  canDeleteReception: boolean;
  // Sales & Templates & Group Loans & Audit
  canManageSales: boolean;
  canManageNoteTemplates: boolean;
  canManageWorkerLoans: boolean;
  canDeleteWorkerLoans: boolean;
  canUpdateInterCompany: boolean;
  canDeleteInterCompany: boolean;
  canRestoreAuditLogs: boolean;
  // Market B2B
  canManageMarketConnections: boolean;
  canManageMarketRfqs: boolean;
  canCreateMarketOrders: boolean;
  canUpdateMarketOrdersAsBuyer: boolean;
  // Industrial & DSD
  canManageWarehouses: boolean;
  canManageManufacturing: boolean;
  canApproveQa: boolean;
  canOverrideCredit: boolean;
}

export function getRoleCapabilities(
  ws: SharedWorkspace | null | undefined,
  userUid: string | null | undefined,
  rawRole: string | null | undefined
): RoleCapabilities {
  const roleCode = (rawRole || 'ALMACEN').trim().toUpperCase();
  const isOwner = Boolean(ws && userUid && ws.ownerUid === userUid);
  const custom = getCustomRoleDef(ws, roleCode);

  const hasRole = (allowed: string[]) => isOwner || allowed.includes(roleCode);
  const hasModule = (allowed: string[], moduleKey: string) =>
    isOwner || allowed.includes(roleCode) || Boolean(custom?.allowedModules?.includes(moduleKey));
  const hasAction = (allowed: string[], actionKey: keyof CustomRoleDefinition) =>
    isOwner || allowed.includes(roleCode) || Boolean(custom && custom[actionKey] === true);

  const customLabelUpper = (custom?.label || '').toUpperCase();
  const isOpsLeadershipCustom =
    Boolean(custom?.allowedModules?.includes('OPERATIONS')) &&
    (customLabelUpper.includes('GERENT') || customLabelUpper.includes('JEFE') || customLabelUpper.includes('LOGIST'));

  return {
    roleCode,
    isOwner,
    isGerencia: isOwner || roleCode === 'GERENCIA',
    isAdminOrGerencia: hasRole(['GERENCIA', 'ADMINISTRACION']),
    canListMemberCredentials: isOwner || roleCode === 'GERENCIA',
    canListMarketConnections: hasRole(['GERENCIA', 'ADMINISTRACION', 'COMPRAS']),
    canManageCompanies: hasRole(['GERENCIA', 'ADMINISTRACION']),
    canDeleteCompanies: isOwner || roleCode === 'GERENCIA',
    canDeleteProducts: hasRole(['GERENCIA', 'ADMINISTRACION']),
    canDeleteSuppliers: hasModule(['GERENCIA', 'ADMINISTRACION'], 'CATALOGS'),
    canDeleteClients: hasModule(['GERENCIA', 'ADMINISTRACION'], 'CATALOGS'),
    canWriteSpecialInventory: hasModule(['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'OPERACIONES'], 'CATALOGS'),
    canDeleteSpecialInventory: hasModule(['GERENCIA', 'ADMINISTRACION'], 'CATALOGS'),
    canVoidNotes: hasAction(['GERENCIA', 'ADMINISTRACION'], 'canVoidNotes'),
    canDeleteDeliveryNotes: isOwner || hasAction(['GERENCIA'], 'canVoidNotes'),
    canDeleteSpecialServices: hasModule(['GERENCIA', 'ADMINISTRACION'], 'NOTES'),
    canWriteOperations: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'MANTENIMIENTO', 'RRHH'], 'OPERATIONS'),
    canUpdateOperations: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES'], 'OPERATIONS'),
    canDeleteOperations: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES'], 'OPERATIONS'),
    canWriteAttendance: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'RRHH'], 'OPERATIONS'),
    canWriteCleaning: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES'], 'OPERATIONS'),
    canAssignLeaders: isOwner || hasRole(['GERENCIA', 'ADMINISTRACION']) || isOpsLeadershipCustom,
    canApprovePurchases: isOwner || roleCode === 'GERENCIA' || hasAction(['GERENCIA'], 'canApprovePurchases'),
    canReceivePurchases: isOwner || roleCode === 'GERENCIA' || hasAction(['GERENCIA', 'ADMINISTRACION', 'ALMACEN'], 'canReceivePurchases'),
    canPayPurchaseOrders: isOwner || roleCode === 'GERENCIA' || hasAction(['GERENCIA', 'ADMINISTRACION', 'COMPRAS'], 'canPayInvoices'),
    canDeletePurchaseRequest: (status: string) =>
      isOwner ||
      hasAction(['GERENCIA'], 'canApprovePurchases') ||
      (roleCode === 'ADMINISTRACION' && status === 'PENDIENTE'),
    canManageQuotes:
      hasModule(['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'OPERACIONES', 'VENTAS'], 'PURCHASES') ||
      hasAction(['GERENCIA', 'COMPRAS'], 'canManageQuotes'),
    canManageSalesQuoteRequests:
      hasModule(['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'VENTAS'], 'SALES') ||
      hasModule(['GERENCIA', 'ADMINISTRACION', 'COMPRAS'], 'PURCHASES'),
    canPayInvoices: isOwner || roleCode === 'GERENCIA' || hasAction(['GERENCIA', 'ADMINISTRACION'], 'canPayInvoices'),
    canDeleteVendorInvoices: hasRole(['GERENCIA', 'ADMINISTRACION']),
    canCreateAccounting:
      hasModule(['GERENCIA', 'ADMINISTRACION', 'VENTAS', 'RRHH'], 'FINANCE') ||
      hasAction(['GERENCIA', 'ADMINISTRACION'], 'canPayInvoices'),
    canUpdateAccounting:
      hasModule(['GERENCIA', 'ADMINISTRACION'], 'FINANCE') ||
      hasAction(['GERENCIA', 'ADMINISTRACION'], 'canPayInvoices'),
    canDeleteAccounting: hasModule(['GERENCIA', 'ADMINISTRACION'], 'FINANCE'),
    canManageFixedAssets: hasModule(['GERENCIA', 'ADMINISTRACION'], 'FINANCE'),
    canManageVehicles:
      hasModule(['GERENCIA', 'ADMINISTRACION', 'TRANSPORTE', 'OPERACIONES'], 'TRANSPORT') ||
      hasModule(['GERENCIA', 'ADMINISTRACION'], 'FINANCE'),
    canManageClientInvoices: hasModule(['GERENCIA', 'ADMINISTRACION', 'VENTAS'], 'FINANCE'),
    canDeleteClientInvoices: hasModule(['GERENCIA', 'ADMINISTRACION'], 'FINANCE'),
    canManagePayroll: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH'], 'HR_PAYROLL'),
    canManageSsl: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH', 'OPERACIONES'], 'HR_PAYROLL'),
    canCreateCandidates: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH', 'VENTAS'], 'HR_PAYROLL'),
    canManageCandidates: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH'], 'HR_PAYROLL'),
    canDeleteWorkers: hasRole(['GERENCIA', 'ADMINISTRACION']),
    canDeleteMachinery: hasRole(['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO']),
    canManageTechnicians: hasModule(['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO', 'OPERACIONES'], 'MACHINERY'),
    canDeleteTechnicians: hasModule(['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO'], 'MACHINERY'),
    canDeleteTransport: hasModule(['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'TRANSPORTE'], 'TRANSPORT'),
    canDeleteReception:
      hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH', 'OPERACIONES'], 'RECEPTION') ||
      hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH'], 'HR_PAYROLL'),
    canManageSales: hasModule(['GERENCIA', 'ADMINISTRACION', 'VENTAS'], 'SALES'),
    canManageNoteTemplates: hasModule(['GERENCIA', 'ADMINISTRACION'], 'NOTE_EDITOR'),
    canManageWorkerLoans: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH', 'OPERACIONES', 'TRANSPORTE'], 'GROUP_LOANS'),
    canDeleteWorkerLoans: hasModule(['GERENCIA', 'ADMINISTRACION', 'RRHH'], 'GROUP_LOANS'),
    canUpdateInterCompany: hasModule(['GERENCIA', 'ADMINISTRACION', 'ALMACEN'], 'GROUP_LOANS'),
    canDeleteInterCompany: hasModule(['GERENCIA', 'ADMINISTRACION'], 'GROUP_LOANS'),
    canRestoreAuditLogs: hasModule(['GERENCIA', 'ADMINISTRACION'], 'TEAM_AUDIT'),
    canManageMarketConnections: hasRole(['GERENCIA', 'ADMINISTRACION', 'COMPRAS']),
    canManageMarketRfqs: hasRole(['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'VENTAS']),
    canCreateMarketOrders: hasRole(['GERENCIA', 'COMPRAS']),
    canUpdateMarketOrdersAsBuyer: hasRole(['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN']),
    canManageWarehouses: hasModule(['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'PRODUCCION', 'CALIDAD'], 'WAREHOUSES_BATCHES'),
    canManageManufacturing: hasModule(['GERENCIA', 'ADMINISTRACION', 'PRODUCCION', 'CALIDAD'], 'MANUFACTURING'),
    canApproveQa: hasModule(['GERENCIA', 'ADMINISTRACION', 'CALIDAD'], 'MANUFACTURING'),
    canOverrideCredit: hasRole(['GERENCIA', 'ADMINISTRACION']),
  };
}

// ---------- LOCAL MACHINERY SERVICE CONFIGS (1:1 WITH ANDROID APK ErpViewModel.kt) ----------

function machineryConfigStorageKey(workspaceId: string, companyId: string): string {
  return `kalpe_machinery_service_configs_v1_${workspaceId || 'ws'}_${companyId || 'all'}`;
}

export function loadLocalMachineryServiceConfigs(
  workspaceId: string,
  companyId: string,
  legacyFromSettings?: Record<string, MachineryServiceConfig>
): Record<string, MachineryServiceConfig> {
  const base: Record<string, MachineryServiceConfig> = legacyFromSettings ? { ...legacyFromSettings } : {};
  try {
    const raw = localStorage.getItem(machineryConfigStorageKey(workspaceId, companyId));
    if (raw) {
      const parsed = JSON.parse(raw) as Record<string, MachineryServiceConfig>;
      if (parsed && typeof parsed === 'object') {
        return { ...base, ...parsed };
      }
    }
  } catch {
    // Ignore storage read issues
  }
  return base;
}

export function saveLocalMachineryServiceConfig(
  workspaceId: string,
  companyId: string,
  locationKey: string,
  config: MachineryServiceConfig
): Record<string, MachineryServiceConfig> {
  const current = loadLocalMachineryServiceConfigs(workspaceId, companyId);
  const cleanConfig = stripUndefinedDeep(config);
  const next = {
    ...current,
    [locationKey]: cleanConfig,
  };
  try {
    localStorage.setItem(machineryConfigStorageKey(workspaceId, companyId), JSON.stringify(next));
  } catch {
    // Ignore quota errors
  }
  return next;
}
