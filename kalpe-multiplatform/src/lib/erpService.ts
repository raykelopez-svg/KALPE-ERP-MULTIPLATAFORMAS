import {
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Firestore,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import type {
  AccountingEntry,
  AssignedWorkerRef,
  AuditLogEntry,
  CleaningScheduleItem,
  ClientInvoice,
  ClientSite,
  Company,
  CustomRoleDefinition,
  DeliveryNote,
  DocumentLineItem,
  EppRecord,
  ErpRole,
  InterCompanyStockRequest,
  MachineryAsset,
  MachineryMovement,
  MachineryServiceConfig,
  MachineryTechnician,
  MaintenanceTask,
  MarketConnection,
  MarketListing,
  MarketOrder,
  MarketRfq,
  MarketRfqQuote,
  MarketVendor,
  NoteTemplateConfig,
  Product,
  PurchaseRequest,
  QuoteDraftDocument,
  RecruitmentCandidate,
  SalesOpportunity,
  SalesQuoteRequest,
  SalesQuoteRequestItem,
  ServiceCleaningPlan,
  SpecialService,
  SpecialServiceInventoryItem,
  SslRecord,
  Supplier,
  SupplierPriceEntry,
  TransportRouteStop,
  TransportTrip,
  VendorInvoice,
  Worker,
  WorkerAttendanceEntry,
  WorkerLoan,
  WorkspaceAccessRequest,
} from './types';
import {
  companyCodeTag,
  generateSaltHex,
  hashMemberPasswordSha256,
  hashWorkspacePinSha256,
  makeSafeId,
  normalizeUsername,
  stripBase64Prefix,
  todayIso,
} from './formatters';
import { getNextAtomicCorrelativeCloud } from './cloudFunctionsService';

function wsDoc(db: Firestore, workspaceId: string, col: string, id: string) {
  return doc(db, 'workspaces', workspaceId, col, id);
}

/**
 * Recursively removes keys with `undefined` values from plain objects and arrays
 * while preserving Firestore FieldValue sentinels (serverTimestamp, deleteField),
 * Timestamp instances, and Date objects.
 */
export function stripUndefinedDeep<T>(value: T): T {
  if (typeof value === 'number') {
    return (Number.isFinite(value) ? value : 0) as unknown as T;
  }
  if (value === null || value === undefined || typeof value !== 'object') {
    return value;
  }
  if (Array.isArray(value)) {
    return value
      .filter((item) => item !== undefined)
      .map((item) => stripUndefinedDeep(item)) as unknown as T;
  }
  // Preserve non-plain objects (Date, Firestore Timestamp, FieldValue sentinels)
  const proto = Object.getPrototypeOf(value);
  if (proto !== Object.prototype && proto !== null) {
    return value;
  }
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
    if (v !== undefined) {
      out[k] = stripUndefinedDeep(v);
    }
  }
  return out as T;
}

export async function logAudit(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  role: ErpRole,
  module: string,
  action: string,
  documentRef: string,
  summary: string,
  snapshot?: { collection: string; docId: string; snapshotData: Record<string, unknown> }
): Promise<void> {
  if (!companyId) return;
  const id = makeSafeId('aud');
  await setDoc(wsDoc(db, workspaceId, 'audit_logs', id), {
    userId: user.uid,
    companyId,
    module: module.slice(0, 40),
    action: action.slice(0, 60),
    documentRef: documentRef.slice(0, 60),
    summary: summary.slice(0, 240),
    actorName: (user.displayName || user.email || 'Usuario').slice(0, 100),
    actorRole: role,
    ...(snapshot
      ? {
          snapshotCollection: snapshot.collection.slice(0, 60),
          snapshotDocId: snapshot.docId.slice(0, 128),
          snapshotJson: JSON.stringify(snapshot.snapshotData).slice(0, 32000),
          restorable: true,
        }
      : {}),
    createdAt: serverTimestamp(),
  });
}

export async function createBlankWorkspace(
  db: Firestore,
  user: User,
  input: {
    workspaceName: string;
    description: string;
    companyName: string;
    companyShortName: string;
    rif: string;
    bcvRate: number;
    industryProfile?: string;
    enabledModules?: string[];
  }
): Promise<string> {
  const workspaceId = makeSafeId('ws');
  const companyId = makeSafeId('cmp');
  const displayName = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);
  const cleanProfile = (input.industryProfile || 'SERVICIOS_MANTENIMIENTO').trim().toUpperCase().slice(0, 40);
  const cleanModules = Array.isArray(input.enabledModules) && input.enabledModules.length > 0
    ? input.enabledModules.map((m) => m.trim()).filter(Boolean).slice(0, 20)
    : undefined;

  batch.set(
    doc(db, 'workspaces', workspaceId),
    stripUndefinedDeep({
      ownerUid: user.uid,
      name: input.workspaceName.trim().slice(0, 100),
      ownerName: displayName,
      description: input.description.trim().slice(0, 240),
      memberUids: [user.uid],
      memberRoles: { [user.uid]: 'GERENCIA' },
      memberNames: { [user.uid]: displayName },
      memberEmails: { [user.uid]: user.email || '' },
      memberCompanyIds: { [user.uid]: companyId },
      lastJoinCode: '',
      active: true,
      ...(input.industryProfile ? { industryProfile: cleanProfile } : {}),
      ...(cleanModules ? { enabledModules: cleanModules } : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  batch.set(
    wsDoc(db, workspaceId, 'companies', companyId),
    stripUndefinedDeep({
      userId: user.uid,
      name: input.companyName.trim().slice(0, 120),
      shortName: input.companyShortName.trim().toUpperCase().slice(0, 30),
      rif: input.rif.trim().toUpperCase().slice(0, 30),
      fiscalAddress: 'Sede Principal',
      withholdingAgent: true,
      withholdingPercent: 75,
      warehouseName: 'Almacén Principal',
      prefixOc: 'OC',
      prefixNe: 'NE',
      nextNeNumber: 1,
      nextOcNumber: 1,
      ...(input.industryProfile ? { industryProfile: cleanProfile } : {}),
      ...(cleanModules ? { enabledModules: cleanModules } : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  batch.set(wsDoc(db, workspaceId, 'settings', 'global'), {
    userId: user.uid,
    bcvRate: input.bcvRate > 0 ? input.bcvRate : 45,
    bcvLastSyncDate: todayIso(),
    bcvSource: 'MANUAL',
    activeCompanyId: companyId,
    seeded: true,
    dataVersion: 'blank_v1',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  await batch.commit();
  return workspaceId;
}

export async function createDemoWorkspace(
  db: Firestore,
  user: User,
  bcvRate = 48.5
): Promise<string> {
  const workspaceId = makeSafeId('ws');
  const cmp1 = makeSafeId('cmp');
  const cmp2 = makeSafeId('cmp');
  const displayName = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);

  batch.set(doc(db, 'workspaces', workspaceId), {
    ownerUid: user.uid,
    name: 'Grupo Demo Kalpe Corporativo',
    ownerName: displayName,
    description: 'Entorno de prueba con 2 empresas aisladas, catálogos, dotaciones, nómina y flota',
    memberUids: [user.uid],
    memberRoles: { [user.uid]: 'GERENCIA' },
    memberNames: { [user.uid]: displayName },
    memberEmails: { [user.uid]: user.email || '' },
    memberCompanyIds: { [user.uid]: cmp1 },
    lastJoinCode: '',
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'companies', cmp1), {
    userId: user.uid,
    name: 'SERVICIOS DEMO MANSERCA, C.A.',
    shortName: 'MANSERCA-DEMO',
    rif: 'J-31261844-2',
    fiscalAddress: 'Av. Principal Industrial, Centro Empresarial Torre B',
    withholdingAgent: true,
    withholdingPercent: 75,
    warehouseName: 'Almacén Central Demo',
    prefixOc: 'OC',
    prefixNe: 'NE',
    nextNeNumber: 1,
    nextOcNumber: 1,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'companies', cmp2), {
    userId: user.uid,
    name: 'CORPORACION OPERATIVA KALPE, C.A.',
    shortName: 'KALPE-OPS',
    rif: 'J-40873837-6',
    fiscalAddress: 'Zona Industrial Norte, Galpón 4',
    withholdingAgent: true,
    withholdingPercent: 75,
    warehouseName: 'Almacén Norte Demo',
    prefixOc: 'OC-K',
    prefixNe: 'NE-K',
    nextNeNumber: 1,
    nextOcNumber: 1,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'settings', 'global'), {
    userId: user.uid,
    bcvRate,
    bcvLastSyncDate: todayIso(),
    bcvSource: 'MANUAL',
    activeCompanyId: cmp1,
    seeded: true,
    dataVersion: 'demo_v1',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  const demoProducts = [
    { sku: 'QUI-CLORO-01', category: 'Químicos y Limpieza', description: 'Cloro Industrial Concentrado 20L', uom: 'CUÑ', ivaPercent: 16, averageCostUsd: 18.5, minStock: 10, currentStock: 28, specs: 'Hipoclorito al 5.25%' },
    { sku: 'QUI-DESINF-02', category: 'Químicos y Limpieza', description: 'Desinfectante Bactericida Pino 20L', uom: 'CUÑ', ivaPercent: 16, averageCostUsd: 16.0, minStock: 12, currentStock: 8, specs: 'Uso industrial alto tráfico' },
    { sku: 'EPP-BOTA-42', category: 'EPP', description: 'Botas de Seguridad Puntera Acero T-42', uom: 'PAR', ivaPercent: 16, averageCostUsd: 24.0, minStock: 6, currentStock: 14, specs: 'Dieléctrica antideslizante' },
    { sku: 'UN24-CAM-L', category: 'Uniformes Nuevos', description: 'Chemise Operativo Azul Marino T-L (UN24)', uom: 'UND', ivaPercent: 16, averageCostUsd: 11.5, minStock: 10, currentStock: 22, specs: 'Algodón bordado' },
    { sku: 'MAT-MOPA-01', category: 'Productos y Materiales', description: 'Mopa Microfibra Industrial 45cm', uom: 'UND', ivaPercent: 16, averageCostUsd: 4.8, minStock: 15, currentStock: 35, specs: 'Lavable alta resistencia' },
  ];
  demoProducts.forEach((p) => {
    batch.set(wsDoc(db, workspaceId, 'products', makeSafeId('prd')), {
      userId: user.uid,
      companyId: cmp1,
      ...p,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  });

  const supId = makeSafeId('sup');
  batch.set(wsDoc(db, workspaceId, 'suppliers', supId), {
    userId: user.uid,
    name: 'DISTRIBUIDORA QUIMICA CENTRAL, C.A.',
    rif: 'J-30554210-1',
    paymentTerms: 'CREDITO 15 DIAS',
    pricesIncludeIva: false,
    minOrderUsd: 120,
    logisticsMode: 'DELIVERY_GRATIS',
    fixedFreightUsd: 0,
    corridor: 'Corredor Centro-Norte',
    distanceKm: 8.5,
    travelMinutes: 25,
    phone: '0412-5550101',
    address: 'Av. Fuerzas Armadas, Edif. Comercial Local 3',
    contactName: 'Carlos Mendoza',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'supplier_prices', makeSafeId('spr')), {
    userId: user.uid,
    productSku: 'QUI-CLORO-01',
    productDescription: 'Cloro Industrial Concentrado 20L',
    supplierId: supId,
    supplierName: 'DISTRIBUIDORA QUIMICA CENTRAL, C.A.',
    unitPriceUsd: 17.8,
    includesIva: false,
    presentation: 'Cuñete 20 Litros',
    notes: 'Precio convenio demo',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  const cliId = makeSafeId('cli');
  batch.set(wsDoc(db, workspaceId, 'clients', cliId), {
    userId: user.uid,
    companyId: cmp1,
    name: 'PLANTA ALIMENTOS HORIZONTE',
    legalName: 'ALIMENTOS HORIZONTE INDUSTRIAS, C.A.',
    rif: 'J-30998877-4',
    address: 'Zona Industrial Sur Parcela 14',
    fiscalAddress: 'Zona Industrial Sur Parcela 14',
    active: true,
    contactName: 'Ing. María Pérez',
    contactPhone: '0414-5550202',
    dotationSummary: 'QUI-CLORO-01:4 | QUI-DESINF-02:3 | MAT-MOPA-01:5',
    assignedLeaderName: 'PEDRO RAMIREZ',
    operatorCount: 8,
    utilityCount: 2,
    vacationerCount: 1,
    uniformType: 'Uniforme Completo + EPP',
    eppFrequency: 'TRIMESTRAL',
    workStartTime: '07:00',
    workEndTime: '16:00',
    workDaysPattern: 'Lun-Vie',
    isInterdiario: false,
    visitDurationMinutes: 60,
    corporateEmails: ['operaciones@horizonte.com'],
    contacts: [{ name: 'Ing. María Pérez', role: 'Gerente de Planta', phone: '0414-5550202', email: 'operaciones@horizonte.com', isPrimary: true }],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'client_dotations', makeSafeId('dot')), {
    userId: user.uid,
    companyId: cmp1,
    clientId: cliId,
    clientName: 'PLANTA ALIMENTOS HORIZONTE',
    productSku: 'QUI-CLORO-01',
    productDescription: 'Cloro Industrial Concentrado 20L',
    monthlyQuantity: 4,
    frequency: 'MENSUAL',
    nextDeliveryDate: todayIso(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'workers', makeSafeId('wrk')), {
    userId: user.uid,
    companyId: cmp1,
    companyName: 'SERVICIOS DEMO MANSERCA, C.A.',
    cedula: 'V-18456789',
    fullName: 'PEDRO RAMIREZ',
    role: 'LIDER DE OPERACIONES',
    workCenter: 'PLANTA ALIMENTOS HORIZONTE',
    status: 'ACTIVO',
    hireDate: '2024-03-01',
    exitDate: '',
    shirtSize: 'L',
    pantsSize: '32',
    bootSize: '42',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'machinery_assets', makeSafeId('maq')), {
    userId: user.uid,
    companyId: cmp1,
    code: 'MAQ-001',
    previousCode: '',
    category: 'Abrillantadoras',
    description: 'Pulidora Industrial Viper 20" 175RPM',
    model: 'VIPER DS350',
    quantity: 1,
    currentLocation: 'PLANTA ALIMENTOS HORIZONTE',
    status: 'OPERATIVA',
    observations: 'Mantenimiento preventivo al día',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  await batch.commit();
  return workspaceId;
}

export async function setWorkspaceAdminPin(
  db: Firestore,
  workspaceId: string,
  user: User,
  rawPin: string
): Promise<void> {
  const clean = rawPin.trim();
  if (!/^\d{4,6}$/.test(clean)) {
    throw new Error('El PIN debe tener entre 4 y 6 dígitos numéricos.');
  }
  const hash = await hashWorkspacePinSha256(workspaceId, clean);
  const batch = writeBatch(db);
  batch.set(doc(db, 'workspaces', workspaceId, 'private_security', 'pin'), {
    ownerUid: user.uid,
    pinHash: hash,
    updatedAt: serverTimestamp(),
  });
  batch.update(doc(db, 'workspaces', workspaceId), {
    hasSecurityPin: true,
    securityPinHash: '',
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
}

export async function verifyWorkspaceAdminPin(
  db: Firestore,
  workspaceId: string,
  rawPin: string,
  legacyHash = ''
): Promise<boolean> {
  const expected = await hashWorkspacePinSha256(workspaceId, rawPin);
  const snap = await getDoc(doc(db, 'workspaces', workspaceId, 'private_security', 'pin'));
  if (snap.exists()) {
    const stored = String(snap.data()?.pinHash || '').trim();
    if (stored) return stored.toLowerCase() === expected.toLowerCase();
  }
  if (legacyHash.trim()) {
    return legacyHash.trim().toLowerCase() === expected.toLowerCase();
  }
  return false;
}

export async function updateWorkspaceMetadata(
  db: Firestore,
  workspaceId: string,
  name: string,
  description: string
): Promise<void> {
  await updateDoc(doc(db, 'workspaces', workspaceId), {
    name: name.trim().slice(0, 100),
    description: description.trim().slice(0, 240),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteWorkspaceByOwner(db: Firestore, workspaceId: string): Promise<void> {
  await deleteDoc(doc(db, 'workspaces', workspaceId));
}

export async function requestJoinWithInviteCode(
  db: Firestore,
  user: User,
  rawCode: string
): Promise<string> {
  const code = rawCode.trim().toUpperCase();
  const snap = await getDoc(doc(db, 'invite_codes', code));
  if (!snap.exists()) {
    throw new Error('Código de empresa no encontrado. Verifica con Gerencia.');
  }
  const invite = snap.data();
  if (!invite.active || (invite.usedCount ?? 0) >= (invite.maxUses ?? 1)) {
    throw new Error('Este código ya expiró o alcanzó su cupo máximo.');
  }
  const requestId = `${invite.workspaceId}_${user.uid}`;
  await setDoc(doc(db, 'workspace_access_requests', requestId), {
    workspaceId: invite.workspaceId,
    workspaceName: invite.workspaceName,
    ownerUid: invite.ownerUid,
    applicantUid: user.uid,
    applicantEmail: user.email || '',
    applicantName: (user.displayName || user.email || 'Colaborador').slice(0, 100),
    inviteCode: code,
    requestedRole: invite.assignedRole,
    status: 'PENDIENTE',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return `Solicitud enviada a ${invite.workspaceName} (${invite.assignedRole}). Gerencia debe aprobar tu ingreso.`;
}

export async function updateWorkspaceSettings(
  db: Firestore,
  workspaceId: string,
  user: User,
  patch: {
    bcvRate?: number;
    bcvLastSyncDate?: string;
    bcvSource?: string;
    activeCompanyId?: string;
    customStockCategories?: string[];
    customMachineryCategories?: string[];
    machineryServiceConfigs?: MachineryServiceConfig[];
    settingsDocId?: string;
  }
): Promise<void> {
  const preferredDocId = (patch.settingsDocId || '').trim() || 'global';
  let ref = wsDoc(db, workspaceId, 'settings', preferredDocId);
  let existing = await getDoc(ref);
  if (!existing.exists() && preferredDocId === 'global') {
    const mainRef = wsDoc(db, workspaceId, 'settings', 'main');
    const mainSnap = await getDoc(mainRef);
    if (mainSnap.exists()) {
      ref = mainRef;
      existing = mainSnap;
    }
  }

  // Strictly allow only fields permitted by firestore.rules on settings/{settingId}
  // (machineryServiceConfigs is persisted locally per workspace/company matching Android APK)
  const allowedPatch: Record<string, unknown> = {};
  if (typeof patch.bcvRate === 'number' && Number.isFinite(patch.bcvRate) && patch.bcvRate > 0) {
    allowedPatch.bcvRate = Math.min(1000000, Number(patch.bcvRate.toFixed(4)));
  }
  if (typeof patch.bcvLastSyncDate === 'string') {
    allowedPatch.bcvLastSyncDate = patch.bcvLastSyncDate.trim().slice(0, 30);
  }
  if (typeof patch.bcvSource === 'string') {
    allowedPatch.bcvSource = patch.bcvSource.trim().slice(0, 60);
  }
  if (typeof patch.activeCompanyId === 'string') {
    allowedPatch.activeCompanyId = patch.activeCompanyId.trim().slice(0, 128);
  }
  if (Array.isArray(patch.customStockCategories)) {
    allowedPatch.customStockCategories = patch.customStockCategories
      .map((c) => String(c || '').trim())
      .filter(Boolean)
      .slice(0, 80);
  }
  if (Array.isArray(patch.customMachineryCategories)) {
    allowedPatch.customMachineryCategories = patch.customMachineryCategories
      .map((c) => String(c || '').trim())
      .filter(Boolean)
      .slice(0, 80);
  }

  if (Object.keys(allowedPatch).length === 0) {
    return;
  }

  if (!existing.exists()) {
    await setDoc(
      ref,
      stripUndefinedDeep({
        userId: user.uid,
        bcvRate: typeof allowedPatch.bcvRate === 'number' ? allowedPatch.bcvRate : 45,
        bcvLastSyncDate: typeof allowedPatch.bcvLastSyncDate === 'string' ? allowedPatch.bcvLastSyncDate : todayIso(),
        bcvSource: typeof allowedPatch.bcvSource === 'string' ? allowedPatch.bcvSource : 'MANUAL',
        activeCompanyId: typeof allowedPatch.activeCompanyId === 'string' ? allowedPatch.activeCompanyId : '',
        seeded: true,
        ...(Array.isArray(allowedPatch.customStockCategories)
          ? { customStockCategories: allowedPatch.customStockCategories }
          : {}),
        ...(Array.isArray(allowedPatch.customMachineryCategories)
          ? { customMachineryCategories: allowedPatch.customMachineryCategories }
          : {}),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
    return;
  }

  await updateDoc(
    ref,
    stripUndefinedDeep({
      ...(typeof allowedPatch.bcvRate === 'number' && !allowedPatch.bcvLastSyncDate
        ? { bcvLastSyncDate: todayIso() }
        : {}),
      ...(typeof allowedPatch.bcvRate === 'number' && !allowedPatch.bcvSource
        ? { bcvSource: 'MANUAL' }
        : {}),
      ...allowedPatch,
      updatedAt: serverTimestamp(),
    })
  );
}

// ---------- COMPANIES ----------
export async function createCompany(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  input: {
    name: string;
    shortName: string;
    rif: string;
    fiscalAddress: string;
    warehouseName: string;
    withholdingPercent: 0 | 75 | 100;
    prefixOc?: string;
    prefixNe?: string;
    mapsUrl?: string;
    latitude?: number;
    longitude?: number;
    customLogoBase64?: string;
    pdfHeaderNote?: string;
    pdfFooterNote?: string;
    pdfDeliveryIntro?: string;
    pdfMachineryIntro?: string;
    industryProfile?: string;
    enabledModules?: string[];
    posBusinessSubtype?: string;
    posEnableTablesAndKds?: boolean;
    posAutoDeductBom?: boolean;
    posAllowNegativeStockOverride?: boolean;
    posThermalPaperWidthMm?: number;
  }
): Promise<string> {
  const id = makeSafeId('cmp');
  await setDoc(
    wsDoc(db, workspaceId, 'companies', id),
    stripUndefinedDeep({
      userId: user.uid,
      name: input.name.trim(),
      shortName: input.shortName.trim().toUpperCase(),
      rif: input.rif.trim().toUpperCase(),
      fiscalAddress: input.fiscalAddress.trim(),
      ...(input.mapsUrl ? { mapsUrl: input.mapsUrl.trim() } : {}),
      ...(typeof input.latitude === 'number' ? { latitude: input.latitude } : {}),
      ...(typeof input.longitude === 'number' ? { longitude: input.longitude } : {}),
      withholdingAgent: input.withholdingPercent > 0,
      withholdingPercent: input.withholdingPercent,
      warehouseName: input.warehouseName.trim() || 'Almacén Principal',
      prefixOc: (input.prefixOc || 'OC').trim().toUpperCase(),
      prefixNe: (input.prefixNe || 'NE').trim().toUpperCase(),
      nextNeNumber: 1,
      nextOcNumber: 1,
      customLogoBase64: stripBase64Prefix(input.customLogoBase64),
      pdfHeaderNote: (input.pdfHeaderNote || '').trim(),
      pdfFooterNote: (input.pdfFooterNote || '').trim(),
      pdfDeliveryIntro: (input.pdfDeliveryIntro || '').trim(),
      pdfMachineryIntro: (input.pdfMachineryIntro || '').trim(),
      ...(input.industryProfile ? { industryProfile: input.industryProfile.trim().toUpperCase().slice(0, 40) } : {}),
      ...(Array.isArray(input.enabledModules) && input.enabledModules.length > 0
        ? { enabledModules: input.enabledModules.map((m) => m.trim()).filter(Boolean).slice(0, 20) }
        : {}),
      ...(typeof input.posBusinessSubtype === 'string'
        ? { posBusinessSubtype: input.posBusinessSubtype.trim().toUpperCase().slice(0, 40) }
        : {}),
      ...(typeof input.posEnableTablesAndKds === 'boolean' ? { posEnableTablesAndKds: input.posEnableTablesAndKds } : {}),
      ...(typeof input.posAutoDeductBom === 'boolean' ? { posAutoDeductBom: input.posAutoDeductBom } : {}),
      ...(typeof input.posAllowNegativeStockOverride === 'boolean'
        ? { posAllowNegativeStockOverride: input.posAllowNegativeStockOverride }
        : {}),
      ...(typeof input.posThermalPaperWidthMm === 'number'
        ? { posThermalPaperWidthMm: input.posThermalPaperWidthMm === 58 ? 58 : 80 }
        : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await logAudit(db, workspaceId, user, id, role, 'CATALOGS', 'CREAR_EMPRESA', input.rif, `Empresa creada: ${input.name}`);
  return id;
}

export async function updateCompany(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  companyId: string,
  patch: Partial<Company>
): Promise<void> {
  const clean: Record<string, unknown> = stripUndefinedDeep({ ...patch, updatedAt: serverTimestamp() });
  delete clean.id;
  delete clean.userId;
  delete clean.createdAt;
  delete clean.nextNeNumber;
  delete clean.nextOcNumber;
  if ('customLogoBase64' in clean) {
    clean.customLogoBase64 = stripBase64Prefix(patch.customLogoBase64).slice(0, 250000);
  }
  if (typeof clean.name === 'string') clean.name = clean.name.trim().slice(0, 120);
  if (typeof clean.shortName === 'string') clean.shortName = clean.shortName.trim().toUpperCase().slice(0, 30);
  if (typeof clean.rif === 'string') clean.rif = clean.rif.trim().toUpperCase().slice(0, 30);
  if (typeof clean.fiscalAddress === 'string') clean.fiscalAddress = clean.fiscalAddress.trim().slice(0, 250);
  if (typeof clean.mapsUrl === 'string') clean.mapsUrl = clean.mapsUrl.trim().slice(0, 350);
  if (typeof clean.warehouseName === 'string') clean.warehouseName = (clean.warehouseName.trim() || 'Almacén Principal').slice(0, 80);
  if (typeof clean.pdfHeaderNote === 'string') clean.pdfHeaderNote = clean.pdfHeaderNote.trim().slice(0, 300);
  if (typeof clean.pdfFooterNote === 'string') clean.pdfFooterNote = clean.pdfFooterNote.trim().slice(0, 300);
  if (typeof clean.pdfDeliveryIntro === 'string') clean.pdfDeliveryIntro = clean.pdfDeliveryIntro.trim().slice(0, 600);
  if (typeof clean.pdfMachineryIntro === 'string') clean.pdfMachineryIntro = clean.pdfMachineryIntro.trim().slice(0, 600);
  if (typeof clean.industryProfile === 'string') {
    clean.industryProfile = clean.industryProfile.trim().toUpperCase().slice(0, 40);
  }
  if (Array.isArray(clean.enabledModules)) {
    clean.enabledModules = clean.enabledModules.map((m) => String(m).trim()).filter(Boolean).slice(0, 20);
  }
  if (typeof clean.posBusinessSubtype === 'string') {
    clean.posBusinessSubtype = clean.posBusinessSubtype.trim().toUpperCase().slice(0, 40);
  }
  if ('posThermalPaperWidthMm' in clean && typeof clean.posThermalPaperWidthMm === 'number') {
    clean.posThermalPaperWidthMm = clean.posThermalPaperWidthMm === 58 ? 58 : 80;
  }
  if (typeof patch.withholdingPercent === 'number') {
    clean.withholdingAgent = patch.withholdingPercent > 0;
  }
  await updateDoc(wsDoc(db, workspaceId, 'companies', companyId), clean);
  await logAudit(db, workspaceId, user, companyId, role, 'CATALOGS', 'EDITAR_EMPRESA', patch.rif || companyId, `Datos fiscales y marca actualizados: ${patch.name || companyId}`);
}

// ---------- PRODUCTS & KARDEX ----------
export async function createProduct(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  role: ErpRole,
  input: {
    sku: string;
    category: string;
    description: string;
    uom: string;
    ivaPercent: 0 | 16;
    averageCostUsd: number;
    minStock: number;
    currentStock: number;
    specs: string;
    itemClass?: string;
    baseUom?: string;
    purchaseUom?: string;
    purchaseToBaseFactor?: number;
    salesUom?: string;
    salesToBaseFactor?: number;
    unitWeightKg?: number;
    requiresBatchControl?: boolean;
    requiresColdChain?: boolean;
    msdsUrl?: string;
    hazardClass?: string;
    sanitaryRegNo?: string;
  }
): Promise<void> {
  const id = makeSafeId('prd');
  const baseUom = (input.baseUom || input.uom).trim().toUpperCase() || 'UND';
  await setDoc(
    wsDoc(db, workspaceId, 'products', id),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      sku: input.sku.trim().toUpperCase(),
      category: input.category.trim() || 'GENERAL',
      description: input.description.trim(),
      uom: input.uom.trim().toUpperCase() || 'UND',
      ivaPercent: input.ivaPercent,
      averageCostUsd: Math.max(0, input.averageCostUsd),
      minStock: Math.max(0, input.minStock),
      currentStock: Math.max(0, input.currentStock),
      specs: input.specs.trim(),
      ...(input.itemClass ? { itemClass: input.itemClass.trim().slice(0, 32) } : {}),
      ...(input.baseUom ? { baseUom: baseUom.slice(0, 16) } : {}),
      ...(input.purchaseUom ? { purchaseUom: input.purchaseUom.trim().toUpperCase().slice(0, 16) } : {}),
      ...(typeof input.purchaseToBaseFactor === 'number' && input.purchaseToBaseFactor > 0
        ? { purchaseToBaseFactor: input.purchaseToBaseFactor }
        : {}),
      ...(input.salesUom ? { salesUom: input.salesUom.trim().toUpperCase().slice(0, 16) } : {}),
      ...(typeof input.salesToBaseFactor === 'number' && input.salesToBaseFactor > 0
        ? { salesToBaseFactor: input.salesToBaseFactor }
        : {}),
      ...(typeof input.unitWeightKg === 'number' && input.unitWeightKg >= 0
        ? { unitWeightKg: input.unitWeightKg }
        : {}),
      ...(typeof input.requiresBatchControl === 'boolean' ? { requiresBatchControl: input.requiresBatchControl } : {}),
      ...(typeof input.requiresColdChain === 'boolean' ? { requiresColdChain: input.requiresColdChain } : {}),
      ...(input.msdsUrl ? { msdsUrl: input.msdsUrl.trim().slice(0, 600) } : {}),
      ...(input.hazardClass ? { hazardClass: input.hazardClass.trim().toUpperCase().slice(0, 40) } : {}),
      ...(input.sanitaryRegNo ? { sanitaryRegNo: input.sanitaryRegNo.trim().slice(0, 80) } : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await logAudit(db, workspaceId, user, companyId, role, 'CATALOGS', 'CREAR_PRODUCTO', input.sku, `Producto agregado: ${input.description}`);
}

export async function updateProduct(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  product: Product,
  patch: Partial<Product>
): Promise<void> {
  const payload = stripUndefinedDeep({
    sku: (patch.sku ?? product.sku).trim().toUpperCase(),
    category: (patch.category ?? product.category).trim() || 'GENERAL',
    description: (patch.description ?? product.description).trim(),
    uom: (patch.uom ?? product.uom).trim().toUpperCase() || 'UND',
    ivaPercent: patch.ivaPercent ?? product.ivaPercent,
    averageCostUsd: Math.max(0, Number(patch.averageCostUsd ?? product.averageCostUsd)),
    minStock: Math.max(0, Number(patch.minStock ?? product.minStock)),
    specs: (patch.specs ?? product.specs).trim(),
    ...(patch.itemClass !== undefined ? { itemClass: patch.itemClass.trim().slice(0, 32) } : {}),
    ...(patch.baseUom !== undefined ? { baseUom: patch.baseUom.trim().toUpperCase().slice(0, 16) } : {}),
    ...(patch.purchaseUom !== undefined ? { purchaseUom: patch.purchaseUom.trim().toUpperCase().slice(0, 16) } : {}),
    ...(patch.purchaseToBaseFactor !== undefined
      ? { purchaseToBaseFactor: Math.max(0, Number(patch.purchaseToBaseFactor || 0)) }
      : {}),
    ...(patch.salesUom !== undefined ? { salesUom: patch.salesUom.trim().toUpperCase().slice(0, 16) } : {}),
    ...(patch.salesToBaseFactor !== undefined
      ? { salesToBaseFactor: Math.max(0, Number(patch.salesToBaseFactor || 0)) }
      : {}),
    ...(patch.unitWeightKg !== undefined ? { unitWeightKg: Math.max(0, Number(patch.unitWeightKg || 0)) } : {}),
    ...(patch.requiresBatchControl !== undefined ? { requiresBatchControl: Boolean(patch.requiresBatchControl) } : {}),
    ...(patch.requiresColdChain !== undefined ? { requiresColdChain: Boolean(patch.requiresColdChain) } : {}),
    ...(patch.msdsUrl !== undefined ? { msdsUrl: patch.msdsUrl.trim().slice(0, 600) } : {}),
    ...(patch.hazardClass !== undefined ? { hazardClass: patch.hazardClass.trim().toUpperCase().slice(0, 40) } : {}),
    ...(patch.sanitaryRegNo !== undefined ? { sanitaryRegNo: patch.sanitaryRegNo.trim().slice(0, 80) } : {}),
    updatedAt: serverTimestamp(),
  });
  await updateDoc(wsDoc(db, workspaceId, 'products', product.id), payload);
  await logAudit(db, workspaceId, user, product.companyId, role, 'CATALOGS', 'EDITAR_PRODUCTO', product.sku, `Editado producto: ${patch.description ?? product.description}`);
}

export async function deleteProduct(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  product: Product
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'products', product.id));
  await logAudit(db, workspaceId, user, product.companyId, role, 'CATALOGS', 'ELIMINAR_PRODUCTO', product.sku, `Eliminado: ${product.description}`);
}

export async function adjustProductStock(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  product: Product,
  delta: number,
  reason: string
): Promise<void> {
  const nextStock = Math.max(0, Number((product.currentStock + delta).toFixed(2)));
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'products', product.id), {
    currentStock: nextStock,
    updatedAt: serverTimestamp(),
  });
  batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
    userId: user.uid,
    companyId: product.companyId,
    productId: product.id,
    productSku: product.sku,
    productName: product.description,
    movementType: delta >= 0 ? 'AJUSTE_POSITIVO' : 'AJUSTE_NEGATIVO',
    documentRef: `AJ-${todayIso()}`,
    quantity: Math.abs(delta),
    unitCostUsd: product.averageCostUsd,
    resultingStock: nextStock,
    notes: reason.trim() || 'Ajuste manual de stock',
    actorName: (user.displayName || user.email || 'Usuario').slice(0, 100),
    createdAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, product.companyId, role, 'KARDEX', 'AJUSTE_STOCK', product.sku, `Ajuste ${delta >= 0 ? '+' : ''}${delta} en ${product.description} (Stock: ${nextStock})`);
}

// ---------- CLIENTS ----------
export async function createClientSite(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: Partial<ClientSite> & { name: string }
): Promise<string> {
  const id = makeSafeId('cli');
  await setDoc(
    wsDoc(db, workspaceId, 'clients', id),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      name: input.name.trim().slice(0, 120),
      address: (input.address || '').trim().slice(0, 250),
      mapsUrl: (input.mapsUrl || '').trim().slice(0, 350),
      ...(typeof input.latitude === 'number' && !Number.isNaN(input.latitude) ? { latitude: input.latitude } : {}),
      ...(typeof input.longitude === 'number' && !Number.isNaN(input.longitude) ? { longitude: input.longitude } : {}),
      active: input.active ?? true,
      contactName: (input.contactName || '').trim().slice(0, 100),
      contactPhone: (input.contactPhone || '').trim().slice(0, 40),
      dotationSummary: (input.dotationSummary || '').trim().slice(0, 300),
      assignedLeaderWorkerId: (input.assignedLeaderWorkerId || '').trim().slice(0, 128),
      assignedLeaderUid: (input.assignedLeaderUid || '').trim().slice(0, 128),
      assignedLeaderName: (input.assignedLeaderName || '').trim().slice(0, 120),
      operatorCount: Math.max(0, Math.min(5000, Math.round(Number(input.operatorCount || 0)))),
      utilityCount: Math.max(0, Math.min(5000, Math.round(Number(input.utilityCount || 0)))),
      vacationerCount: Math.max(0, Math.min(5000, Math.round(Number(input.vacationerCount || 0)))),
      uniformType: (input.uniformType || '').trim().slice(0, 120),
      eppFrequency: (input.eppFrequency || '').trim().slice(0, 40),
      eppProfileNotes: (input.eppProfileNotes || '').trim().slice(0, 300),
      workStartTime: (input.workStartTime || '').trim().slice(0, 16),
      workEndTime: (input.workEndTime || '').trim().slice(0, 16),
      workDaysPattern: (input.workDaysPattern || '').trim().slice(0, 60),
      isInterdiario: Boolean(input.isInterdiario),
      ...(typeof input.visitDurationMinutes === 'number' && Number.isFinite(input.visitDurationMinutes) && input.visitDurationMinutes > 0
        ? { visitDurationMinutes: Math.max(15, Math.min(480, Math.round(input.visitDurationMinutes))) }
        : {}),
      rif: (input.rif || '').trim().toUpperCase().slice(0, 30),
      legalName: (input.legalName || '').trim().slice(0, 160),
      fiscalAddress: (input.fiscalAddress || '').trim().slice(0, 250),
      corporateEmails: Array.isArray(input.corporateEmails) ? input.corporateEmails.slice(0, 10) : [],
      contacts: Array.isArray(input.contacts) ? input.contacts.slice(0, 30) : [],
      paymentTerms: (input.paymentTerms || '').trim().slice(0, 60),
      commercialNotes: (input.commercialNotes || '').trim().slice(0, 500),
      ...(input.salesChannel ? { salesChannel: input.salesChannel.trim().toUpperCase().slice(0, 40) } : {}),
      ...(input.priceListId ? { priceListId: input.priceListId.trim().slice(0, 128) } : {}),
      ...(input.routeZone ? { routeZone: input.routeZone.trim().slice(0, 80) } : {}),
      ...(Array.isArray(input.visitDays) && input.visitDays.length > 0 ? { visitDays: input.visitDays.slice(0, 7) } : {}),
      ...(input.assignedSellerName ? { assignedSellerName: input.assignedSellerName.trim().slice(0, 100) } : {}),
      ...(typeof input.creditLimitUsd === 'number' && input.creditLimitUsd >= 0 ? { creditLimitUsd: input.creditLimitUsd } : {}),
      ...(typeof input.creditDays === 'number' && input.creditDays >= 0 ? { creditDays: Math.round(input.creditDays) } : {}),
      ...(typeof input.currentBalanceUsd === 'number' && input.currentBalanceUsd >= 0 ? { currentBalanceUsd: input.currentBalanceUsd } : {}),
      ...(typeof input.creditBlocked === 'boolean' ? { creditBlocked: input.creditBlocked } : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  return id;
}

export async function updateClientSite(
  db: Firestore,
  workspaceId: string,
  clientId: string,
  patch: Partial<ClientSite>
): Promise<void> {
  const clean: Record<string, unknown> = stripUndefinedDeep({ ...patch, updatedAt: serverTimestamp() });
  delete clean.id;
  delete clean.userId;
  delete clean.companyId;
  delete clean.createdAt;
  if (typeof clean.name === 'string') clean.name = clean.name.trim().slice(0, 120);
  if (typeof clean.address === 'string') clean.address = clean.address.trim().slice(0, 250);
  if (typeof clean.mapsUrl === 'string') clean.mapsUrl = clean.mapsUrl.trim().slice(0, 350);
  if (typeof clean.contactName === 'string') clean.contactName = clean.contactName.trim().slice(0, 100);
  if (typeof clean.contactPhone === 'string') clean.contactPhone = clean.contactPhone.trim().slice(0, 40);
  if (typeof clean.dotationSummary === 'string') clean.dotationSummary = clean.dotationSummary.trim().slice(0, 300);
  if (typeof clean.assignedLeaderUid === 'string') clean.assignedLeaderUid = clean.assignedLeaderUid.trim().slice(0, 128);
  if (typeof clean.assignedLeaderName === 'string') clean.assignedLeaderName = clean.assignedLeaderName.trim().slice(0, 120);
  if (typeof clean.uniformType === 'string') clean.uniformType = clean.uniformType.trim().slice(0, 120);
  if (typeof clean.eppFrequency === 'string') clean.eppFrequency = clean.eppFrequency.trim().slice(0, 40);
  if (typeof clean.eppProfileNotes === 'string') clean.eppProfileNotes = clean.eppProfileNotes.trim().slice(0, 300);
  if (typeof clean.workStartTime === 'string') clean.workStartTime = clean.workStartTime.trim().slice(0, 16);
  if (typeof clean.workEndTime === 'string') clean.workEndTime = clean.workEndTime.trim().slice(0, 16);
  if (typeof clean.workDaysPattern === 'string') clean.workDaysPattern = clean.workDaysPattern.trim().slice(0, 60);
  if (typeof clean.commercialNotes === 'string') clean.commercialNotes = clean.commercialNotes.trim().slice(0, 500);
  if (typeof clean.operatorCount === 'number') clean.operatorCount = Math.max(0, Math.min(5000, Math.round(clean.operatorCount)));
  if (typeof clean.utilityCount === 'number') clean.utilityCount = Math.max(0, Math.min(5000, Math.round(clean.utilityCount)));
  if (typeof clean.vacationerCount === 'number') clean.vacationerCount = Math.max(0, Math.min(5000, Math.round(clean.vacationerCount)));
  if (typeof clean.visitDurationMinutes === 'number') {
    if (clean.visitDurationMinutes > 0) {
      clean.visitDurationMinutes = Math.max(15, Math.min(480, Math.round(clean.visitDurationMinutes)));
    } else {
      delete clean.visitDurationMinutes;
    }
  }
  await updateDoc(wsDoc(db, workspaceId, 'clients', clientId), clean);
}

export async function deleteClientSite(
  db: Firestore,
  workspaceId: string,
  clientId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'clients', clientId));
}

// ---------- SUPPLIERS & PRICES ----------
export async function createSupplier(
  db: Firestore,
  workspaceId: string,
  user: User,
  input: Partial<Supplier> & { name: string }
): Promise<void> {
  const safeRif = (input.rif || '').trim().toUpperCase();
  await setDoc(
    wsDoc(db, workspaceId, 'suppliers', makeSafeId('sup')),
    stripUndefinedDeep({
      userId: user.uid,
      name: input.name.trim().slice(0, 120),
      rif: (safeRif.length >= 4 ? safeRif : 'J-00000000-0').slice(0, 30),
      paymentTerms: ((input.paymentTerms || '').trim() || 'CONTADO').slice(0, 50),
      pricesIncludeIva: Boolean(input.pricesIncludeIva),
      minOrderUsd: Math.max(0, Number(input.minOrderUsd || 0)),
      logisticsMode: input.logisticsMode || 'DELIVERY_GRATIS',
      fixedFreightUsd: Math.max(0, Number(input.fixedFreightUsd || 0)),
      corridor: (input.corridor || '').trim().slice(0, 80),
      distanceKm: Math.max(0, Number(input.distanceKm || 0)),
      travelMinutes: Math.max(0, Math.min(10000, Math.round(Number(input.travelMinutes || 0)))),
      phone: (input.phone || '').trim().slice(0, 40),
      whatsapp: (input.whatsapp || '').trim().slice(0, 40),
      emails: Array.isArray(input.emails) ? input.emails.slice(0, 10) : [],
      contacts: Array.isArray(input.contacts) ? input.contacts.slice(0, 30) : [],
      address: (input.address || '').trim().slice(0, 250),
      mapsUrl: (input.mapsUrl || '').trim().slice(0, 350),
      ...(typeof input.latitude === 'number' && !Number.isNaN(input.latitude) ? { latitude: input.latitude } : {}),
      ...(typeof input.longitude === 'number' && !Number.isNaN(input.longitude) ? { longitude: input.longitude } : {}),
      contactName: (input.contactName || '').trim().slice(0, 120),
      category: (input.category || '').trim().slice(0, 80),
      bankDetails: (input.bankDetails || '').trim().slice(0, 300),
      notes: (input.notes || '').trim().slice(0, 500),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
}

export async function updateSupplier(
  db: Firestore,
  workspaceId: string,
  supplierId: string,
  patch: Partial<Supplier>
): Promise<void> {
  const clean: Record<string, unknown> = stripUndefinedDeep({ ...patch, updatedAt: serverTimestamp() });
  delete clean.id;
  delete clean.userId;
  delete clean.createdAt;
  if (typeof clean.name === 'string') clean.name = clean.name.trim().slice(0, 120);
  if (typeof clean.rif === 'string') {
    const r = clean.rif.trim().toUpperCase();
    clean.rif = (r.length >= 4 ? r : 'J-00000000-0').slice(0, 30);
  }
  if (typeof clean.paymentTerms === 'string') clean.paymentTerms = (clean.paymentTerms.trim() || 'CONTADO').slice(0, 50);
  if (typeof clean.travelMinutes === 'number') clean.travelMinutes = Math.max(0, Math.min(10000, Math.round(clean.travelMinutes)));
  if (typeof clean.address === 'string') clean.address = clean.address.trim().slice(0, 250);
  if (typeof clean.mapsUrl === 'string') clean.mapsUrl = clean.mapsUrl.trim().slice(0, 350);
  if (typeof clean.bankDetails === 'string') clean.bankDetails = clean.bankDetails.trim().slice(0, 300);
  if (typeof clean.notes === 'string') clean.notes = clean.notes.trim().slice(0, 500);
  await updateDoc(wsDoc(db, workspaceId, 'suppliers', supplierId), clean);
}

export async function deleteSupplier(
  db: Firestore,
  workspaceId: string,
  supplierId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'suppliers', supplierId));
}

export async function createOrUpdateSupplierPrice(
  db: Firestore,
  workspaceId: string,
  user: User,
  entry: Partial<SupplierPriceEntry> & {
    productSku: string;
    productDescription: string;
    supplierId: string;
    supplierName: string;
    unitPriceUsd: number;
  }
): Promise<void> {
  const id = entry.id || makeSafeId('spr');
  const mutableFields = stripUndefinedDeep({
    productSku: entry.productSku.trim().toUpperCase().slice(0, 40),
    productDescription: entry.productDescription.trim().slice(0, 160),
    supplierId: entry.supplierId,
    supplierName: entry.supplierName.trim().slice(0, 120),
    unitPriceUsd: Math.max(0, Number(entry.unitPriceUsd) || 0),
    includesIva: Boolean(entry.includesIva),
    presentation: (entry.presentation || '').trim().slice(0, 40),
    notes: (entry.notes || '').trim().slice(0, 160),
    updatedAt: serverTimestamp(),
  });
  if (entry.id) {
    await updateDoc(wsDoc(db, workspaceId, 'supplier_prices', id), mutableFields);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'supplier_prices', id), {
      userId: user.uid,
      ...mutableFields,
      createdAt: serverTimestamp(),
    });
  }
}

export async function deleteSupplierPrice(
  db: Firestore,
  workspaceId: string,
  priceId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'supplier_prices', priceId));
}

// ---------- DELIVERY NOTES ----------
export async function issueDeliveryNote(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  bcvRate: number,
  input: {
    clientId: string;
    clientName: string;
    receiverName: string;
    carrierName: string;
    notes: string;
    noteType: 'ENTREGA' | 'RETORNO';
    noteScope?: 'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO';
    serviceType?: 'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL';
    returnReason?: string;
    referenceNoteCode?: string;
    linkedSourceNoteId?: string;
    specialServiceId?: string;
    specialServiceCode?: string;
    specialServiceName?: string;
    assignedWorkers?: AssignedWorkerRef[];
    items: Array<{
      product: Product;
      quantity: number;
      nonReturnedQty?: number;
      closedWithoutReturn?: boolean;
      nonReturnReason?: string;
      itemObservation?: string;
    }>;
    returnableItems?: Array<{
      item: SpecialServiceInventoryItem;
      quantity: number;
      nonReturnedQty?: number;
      closedWithoutReturn?: boolean;
      nonReturnReason?: string;
      itemObservation?: string;
    }>;
  }
): Promise<string> {
  const docType = input.noteType === 'RETORNO' ? 'RETURN_NOTE' : 'DELIVERY_NOTE';
  const defaultPrefix = input.noteType === 'RETORNO' ? 'RT' : company.prefixNe || 'NE';
  const atomic = await getNextAtomicCorrelativeCloud(workspaceId, docType, defaultPrefix);
  const controlNumber =
    atomic?.code || `${defaultPrefix}-${String(company.nextNeNumber || 1).padStart(5, '0')}`;
  const noteId = makeSafeId('ne');
  const docItems: DocumentLineItem[] = [
    ...input.items.map(({ product, quantity, nonReturnedQty, closedWithoutReturn, nonReturnReason, itemObservation }) => ({
      productId: product.id,
      sku: product.sku,
      description: product.description,
      uom: product.uom,
      quantity,
      unitCostUsd: product.averageCostUsd,
      ivaPercent: product.ivaPercent,
      inventorySource: 'PRINCIPAL',
      ...(itemObservation?.trim() ? { itemObservation: itemObservation.trim().slice(0, 240) } : {}),
      ...(nonReturnedQty && nonReturnedQty > 0 ? { nonReturnedQty: Number(nonReturnedQty.toFixed(2)) } : {}),
      ...(closedWithoutReturn ? { closedWithoutReturn: true } : {}),
      ...(nonReturnReason?.trim() ? { nonReturnReason: nonReturnReason.trim().slice(0, 240) } : {}),
    })),
    ...(input.returnableItems || []).map(({ item, quantity, nonReturnedQty, closedWithoutReturn, nonReturnReason, itemObservation }) => ({
      productId: item.id,
      sku: item.code,
      description: item.name,
      uom: item.uom,
      quantity,
      unitCostUsd: item.unitValueUsd || 0,
      ivaPercent: 0,
      inventorySource: 'RETORNABLE',
      ...(itemObservation?.trim() ? { itemObservation: itemObservation.trim().slice(0, 240) } : {}),
      ...(nonReturnedQty && nonReturnedQty > 0 ? { nonReturnedQty: Number(nonReturnedQty.toFixed(2)) } : {}),
      ...(closedWithoutReturn ? { closedWithoutReturn: true } : {}),
      ...(nonReturnReason?.trim() ? { nonReturnReason: nonReturnReason.trim().slice(0, 240) } : {}),
    })),
  ];
  const totalUsd = Number(
    docItems.reduce((acc, it) => acc + it.quantity * it.unitCostUsd, 0).toFixed(2)
  );
  const actor = (user.displayName || user.email || 'Almacén').slice(0, 100);
  const batch = writeBatch(db);
  const firstWorker = input.assignedWorkers?.[0];

  batch.set(wsDoc(db, workspaceId, 'delivery_notes', noteId), {
    userId: user.uid,
    companyId: company.id,
    controlNumber,
    noteType: input.noteType,
    noteScope: input.noteScope || 'MATERIALES',
    serviceType: input.serviceType || 'FIJO',
    ...(input.returnReason ? { returnReason: input.returnReason.trim() } : {}),
    ...(input.referenceNoteCode ? { referenceNoteCode: input.referenceNoteCode.trim() } : {}),
    ...(input.linkedSourceNoteId ? { linkedSourceNoteId: input.linkedSourceNoteId } : {}),
    ...(input.specialServiceId ? { specialServiceId: input.specialServiceId } : {}),
    ...(input.specialServiceCode ? { specialServiceCode: input.specialServiceCode } : {}),
    ...(input.specialServiceName ? { specialServiceName: input.specialServiceName } : {}),
    ...(input.assignedWorkers?.length ? { assignedWorkers: input.assignedWorkers } : {}),
    ...(firstWorker ? { workerName: firstWorker.workerName, workerCedula: firstWorker.workerCedula } : {}),
    clientId: input.clientId,
    clientName: input.clientName,
    receiverName: input.receiverName.trim(),
    carrierName: input.carrierName.trim(),
    dispatcherName: actor,
    notes: input.notes.trim(),
    status: 'EMITIDA',
    dispatchStatus: 'SIN_DESPACHO',
    voidReason: '',
    items: docItems,
    totalUsd,
    bcvRateAtIssue: bcvRate > 0 ? bcvRate : 45,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.update(wsDoc(db, workspaceId, 'companies', company.id), {
    nextNeNumber: Math.max((company.nextNeNumber || 1) + 1, (atomic?.seq || 0) + 1),
    updatedAt: serverTimestamp(),
  });

  for (const { product, quantity } of input.items) {
    if (quantity <= 0.0001) continue;
    const nextStock =
      input.noteType === 'RETORNO'
        ? Number((product.currentStock + quantity).toFixed(2))
        : Math.max(0, Number((product.currentStock - quantity).toFixed(2)));
    batch.update(wsDoc(db, workspaceId, 'products', product.id), {
      currentStock: nextStock,
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: company.id,
      productId: product.id,
      productSku: product.sku,
      productName: product.description,
      movementType: input.noteType === 'RETORNO' ? 'RETORNO' : 'SALIDA_ENTREGA',
      documentRef: controlNumber,
      quantity,
      unitCostUsd: product.averageCostUsd,
      resultingStock: nextStock,
      notes: `${input.noteType === 'RETORNO' ? 'Retorno' : 'Entrega'} a ${input.clientName}`,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }

  for (const { item, quantity } of input.returnableItems || []) {
    if (quantity <= 0.0001) continue;
    const nextAvail =
      input.noteType === 'RETORNO'
        ? Math.min(item.totalQuantity, Number((item.availableQuantity + quantity).toFixed(2)))
        : Math.max(0, Number((item.availableQuantity - quantity).toFixed(2)));
    batch.update(wsDoc(db, workspaceId, 'special_service_inventory', item.id), {
      availableQuantity: nextAvail,
      conditionStatus: nextAvail < item.totalQuantity ? 'EN_SERVICIO' : 'DISPONIBLE',
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: company.id,
      productId: item.id,
      productSku: item.code,
      productName: `[RETORNABLE] ${item.name}`,
      movementType: input.noteType === 'RETORNO' ? 'RETORNO' : 'SALIDA_ENTREGA',
      documentRef: controlNumber,
      quantity,
      unitCostUsd: item.unitValueUsd || 0,
      resultingStock: nextAvail,
      notes: `Inventario Retornable (${input.noteType}) — ${input.clientName}`,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'NOTES', 'EMITIR_NOTA', controlNumber, `${input.noteType} emitida a ${input.clientName} por $${totalUsd}`);
  return controlNumber;
}

// Strictly follows firestore.rules affectedKeys(['transportTripId','transportTripCode','dispatchStatus','updatedAt'])
export async function updateDeliveryNoteDispatch(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  note: DeliveryNote,
  patch: { dispatchStatus: DeliveryNote['dispatchStatus']; transportTripId?: string; transportTripCode?: string }
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'delivery_notes', note.id), {
    dispatchStatus: patch.dispatchStatus || 'SIN_DESPACHO',
    transportTripId: patch.transportTripId ?? note.transportTripId ?? '',
    transportTripCode: patch.transportTripCode ?? note.transportTripCode ?? '',
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, note.companyId, role, 'NOTES', 'ESTADO_DESPACHO', note.controlNumber, `Despacho actualizado: ${patch.dispatchStatus}`);
}

export async function voidDeliveryNote(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  note: DeliveryNote,
  products: Product[],
  reason: string
): Promise<void> {
  if (note.transportTripId && (note.dispatchStatus === 'PROGRAMADA' || note.dispatchStatus === 'EN_RUTA')) {
    throw new Error(`No se puede anular una nota asignada al viaje ${note.transportTripCode || note.transportTripId}. Cancela el viaje o libera la parada primero.`);
  }
  const actor = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);
  const safeReason = reason.trim().length >= 3 ? reason.trim().slice(0, 240) : 'Anulada por Gerencia';
  batch.update(wsDoc(db, workspaceId, 'delivery_notes', note.id), {
    status: 'ANULADA',
    voidReason: safeReason,
    updatedAt: serverTimestamp(),
  });
  for (const item of note.items) {
    if (item.quantity <= 0.0001) continue;
    const prod = products.find((p) => p.id === item.productId);
    if (!prod) continue;
    const restored =
      note.noteType === 'RETORNO'
        ? Math.max(0, Number((prod.currentStock - item.quantity).toFixed(2)))
        : Number((prod.currentStock + item.quantity).toFixed(2));
    batch.update(wsDoc(db, workspaceId, 'products', prod.id), {
      currentStock: restored,
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: note.companyId,
      productId: prod.id,
      productSku: prod.sku,
      productName: prod.description,
      movementType: 'REVERSO_ANULACION',
      documentRef: note.controlNumber,
      quantity: item.quantity,
      unitCostUsd: item.unitCostUsd,
      resultingStock: restored,
      notes: `Anulación de ${note.controlNumber}: ${reason.trim()}`,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }
  await batch.commit();
  await logAudit(db, workspaceId, user, note.companyId, role, 'NOTES', 'ANULAR_NOTA', note.controlNumber, `Anulada: ${reason.trim()}`);
}

export async function deleteDeliveryNoteGerencia(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  note: DeliveryNote,
  products: Product[],
  reason = ''
): Promise<void> {
  if (note.status === 'EMITIDA' && note.transportTripId && (note.dispatchStatus === 'PROGRAMADA' || note.dispatchStatus === 'EN_RUTA')) {
    throw new Error(`No se puede eliminar una nota asignada al viaje ${note.transportTripCode || note.transportTripId}. Cancela o completa el despacho primero.`);
  }
  const actor = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);
  const safeReason = (reason.trim() || 'Eliminada permanentemente por Gerencia').slice(0, 200);

  if (note.status === 'EMITIDA') {
    for (const item of note.items || []) {
      if (item.quantity <= 0.0001) continue;
      const prod = products.find((p) => p.id === item.productId || (item.sku && p.sku.toUpperCase() === item.sku.toUpperCase()));
      if (!prod) continue;
      const restored =
        note.noteType === 'RETORNO'
          ? Math.max(0, Number((prod.currentStock - item.quantity).toFixed(2)))
          : Number((prod.currentStock + item.quantity).toFixed(2));
      batch.update(wsDoc(db, workspaceId, 'products', prod.id), {
        currentStock: restored,
        updatedAt: serverTimestamp(),
      });
      batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
        userId: user.uid,
        companyId: note.companyId,
        productId: prod.id,
        productSku: prod.sku,
        productName: prod.description,
        movementType: 'REVERSO_ANULACION',
        documentRef: note.controlNumber,
        quantity: item.quantity,
        unitCostUsd: item.unitCostUsd || prod.averageCostUsd || 0,
        resultingStock: restored,
        notes: `Reverso por eliminación Gerencia de ${note.controlNumber}: ${safeReason}`.slice(0, 240),
        actorName: actor,
        createdAt: serverTimestamp(),
      });
    }
  }

  batch.delete(wsDoc(db, workspaceId, 'delivery_notes', note.id));
  await batch.commit();

  const snapshotPayload: Record<string, unknown> = { ...note };
  delete snapshotPayload.id;
  await logAudit(
    db,
    workspaceId,
    user,
    note.companyId,
    role,
    'NOTES',
    'ELIMINAR_NOTA',
    note.controlNumber,
    `Nota ${note.controlNumber} (${note.status}) eliminada por Gerencia: ${safeReason}`.slice(0, 240),
    {
      collection: 'delivery_notes',
      docId: note.id,
      snapshotData: snapshotPayload,
    }
  );
}

// ---------- TRANSPORT TRIPS (MULTI-STOP & 1:1 DELIVERY NOTE LOCK) ----------
export async function createTransportTripWithStops(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  input: {
    tripCode?: string;
    driverName: string;
    driverUserId?: string;
    driverWorkerId?: string;
    vehicleName: string;
    vehiclePlate: string;
    originName: string;
    originAddress: string;
    originLat: number;
    originLng: number;
    stops: TransportRouteStop[];
    purpose: string;
    tripDate: string;
    departureTime: string;
    distanceKm: number;
    estimatedMinutes: number;
    odometerStartKm?: number;
    odometerEndKm?: number;
    fuelCostUsd: number;
    tollCostUsd: number;
    notes: string;
  }
): Promise<string> {
  const tripId = makeSafeId('trp');
  const rawCode = (input.tripCode || '').trim().toUpperCase().slice(0, 40);
  const tripCode = rawCode.length >= 2 ? rawCode : `VIAJE-${String(Date.now()).slice(-5)}`;
  const primaryStop = input.stops[0];
  if (!primaryStop) throw new Error('Agrega al menos una parada de destino.');

  const linkedNoteIds = Array.from(
    new Set(input.stops.map((s) => s.linkedDeliveryNoteId).filter((id) => id.trim().length > 0))
  );
  const linkedNoteCodes = input.stops
    .map((s) => s.linkedDeliveryNoteCode)
    .filter((c) => c.trim().length > 0)
    .join(', ');

  const batch = writeBatch(db);
  batch.set(
    wsDoc(db, workspaceId, 'transport_trips', tripId),
    stripUndefinedDeep({
      userId: user.uid,
      companyId: company.id,
      tripCode,
      driverName: input.driverName.trim().slice(0, 100),
      driverUserId: (input.driverUserId || '').trim().slice(0, 128),
      driverWorkerId: (input.driverWorkerId || '').trim().slice(0, 128),
      vehicleName: input.vehicleName.trim().slice(0, 100),
      vehiclePlate: input.vehiclePlate.trim().toUpperCase().slice(0, 40),
      originName: (input.originName.trim() || company.warehouseName || 'Ubicación actual').slice(0, 140),
      originAddress: input.originAddress.trim().slice(0, 250),
      originLat: Number.isFinite(Number(input.originLat)) ? Math.max(-90, Math.min(90, Number(input.originLat))) : 0,
      originLng: Number.isFinite(Number(input.originLng)) ? Math.max(-180, Math.min(180, Number(input.originLng))) : 0,
      destinationName: primaryStop.destinationName.trim().slice(0, 140),
      destinationAddress: primaryStop.address.trim().slice(0, 250),
      destinationMapsUrl: primaryStop.mapsUrl.trim(),
      destinationLat: Number.isFinite(Number(primaryStop.latitude)) ? Math.max(-90, Math.min(90, Number(primaryStop.latitude))) : 0,
      destinationLng: Number.isFinite(Number(primaryStop.longitude)) ? Math.max(-180, Math.min(180, Number(primaryStop.longitude))) : 0,
      stops: input.stops.slice(0, 30).map((s, idx) => ({ ...s, order: idx + 1 })),
      activeStopId: primaryStop.stopId,
      linkedDeliveryNoteIds: linkedNoteIds.slice(0, 50),
      linkedDocumentRef: linkedNoteCodes,
      purpose: input.purpose.trim().slice(0, 200),
      tripDate: input.tripDate || todayIso(),
      departureTime: input.departureTime.trim(),
      arrivalTime: '',
      returnTime: '',
      distanceKm: Math.max(0, Math.min(10000, Number(input.distanceKm) || 0)),
      estimatedMinutes: Math.max(0, Math.round(Number(input.estimatedMinutes) || 0)),
      odometerStartKm: Math.max(0, Math.min(10000000, Number(input.odometerStartKm) || 0)),
      odometerEndKm: Math.max(0, Math.min(10000000, Number(input.odometerEndKm) || 0)),
      fuelCostUsd: Math.max(0, Math.min(1000000, Number(input.fuelCostUsd) || 0)),
      tollCostUsd: Math.max(0, Math.min(1000000, Number(input.tollCostUsd) || 0)),
      status: 'PROGRAMADO',
      cancelReason: '',
      earlyReturnReason: '',
      notes: input.notes.trim().slice(0, 300),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Atomically lock linked delivery notes (only allowed fields in firestore.rules)
  for (const noteId of linkedNoteIds) {
    batch.update(wsDoc(db, workspaceId, 'delivery_notes', noteId), {
      transportTripId: tripId,
      transportTripCode: tripCode,
      dispatchStatus: 'PROGRAMADA',
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'TRANSPORT', 'CREAR_VIAJE', tripCode, `Viaje ${tripCode} con ${input.stops.length} parada(s) — Chofer ${input.driverName}`);
  return tripCode;
}

export async function advanceTransportTripStatus(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  trip: TransportTrip,
  nextStatus: TransportTrip['status'],
  timeHm: string,
  reason = ''
): Promise<void> {
  const batch = writeBatch(db);
  const cleanReason = reason.trim().slice(0, 240);
  const patch: Record<string, unknown> = {
    status: nextStatus,
    updatedAt: serverTimestamp(),
  };
  if (nextStatus === 'EN_RUTA') patch.departureTime = trip.departureTime || timeHm;
  if (nextStatus === 'LLEGO') patch.arrivalTime = timeHm;
  if (nextStatus === 'COMPLETADO') patch.returnTime = timeHm;
  if (nextStatus === 'CANCELADO') {
    patch.cancelReason = cleanReason;
    patch.activeStopId = '';
  }
  if (nextStatus === 'RETORNANDO' && cleanReason) {
    patch.earlyReturnReason = cleanReason;
    patch.activeStopId = '';
  }

  const releasedOmittedNoteIds = new Set<string>();

  if (Array.isArray(trip.stops) && trip.stops.length > 0) {
    if (nextStatus === 'EN_RUTA') {
      patch.stops = trip.stops.map((s, i) =>
        i === 0 && s.status === 'PENDIENTE' ? { ...s, status: 'EN_CURSO' } : s
      );
    } else if (nextStatus === 'CANCELADO') {
      patch.stops = trip.stops.map((s) =>
        s.status === 'LLEGADO' || s.status === 'OMITIDA'
          ? s
          : { ...s, status: 'OMITIDA', skipReason: cleanReason || 'Viaje cancelado' }
      );
    } else if (nextStatus === 'RETORNANDO' && cleanReason) {
      patch.stops = trip.stops.map((s) => {
        if (s.status === 'LLEGADO' || s.status === 'OMITIDA') return s;
        if (s.linkedDeliveryNoteId) releasedOmittedNoteIds.add(s.linkedDeliveryNoteId);
        return { ...s, status: 'OMITIDA', skipReason: `Retorno anticipado: ${cleanReason}` };
      });
    }
  }

  batch.update(wsDoc(db, workspaceId, 'transport_trips', trip.id), patch);

  // Sync linked delivery notes status strictly via allowed fields
  const noteIds = Array.from(
    new Set([...(trip.linkedDeliveryNoteIds || []), ...(trip.stops || []).map((s) => s.linkedDeliveryNoteId).filter(Boolean)])
  );
  const noteDispatchStatus: DeliveryNote['dispatchStatus'] =
    nextStatus === 'PROGRAMADO'
      ? 'PROGRAMADA'
      : nextStatus === 'EN_RUTA' || nextStatus === 'LLEGO' || nextStatus === 'RETORNANDO'
      ? 'EN_RUTA'
      : nextStatus === 'COMPLETADO'
      ? 'ENTREGADA'
      : 'REPROGRAMAR';

  for (const nid of noteIds) {
    const isReleased = nextStatus === 'CANCELADO' || releasedOmittedNoteIds.has(nid);
    batch.update(wsDoc(db, workspaceId, 'delivery_notes', nid), {
      transportTripId: isReleased ? '' : trip.id,
      transportTripCode: isReleased ? '' : trip.tripCode,
      dispatchStatus: isReleased ? 'REPROGRAMAR' : noteDispatchStatus,
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(
    db,
    workspaceId,
    user,
    trip.companyId,
    role,
    'TRANSPORT',
    `ESTADO_${nextStatus}`,
    trip.tripCode,
    `Viaje ${trip.tripCode} → ${nextStatus}${cleanReason ? ` (${cleanReason})` : ''}`
  );
}

export async function updateTransportStopStatus(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  trip: TransportTrip,
  stopId: string,
  nextStopStatus: TransportRouteStop['status'],
  timeHm: string,
  skipReason = ''
): Promise<void> {
  const stops = trip.stops || [];
  if (stops.length === 0) return;

  const updatedStops = stops.map((s) =>
    s.stopId === stopId
      ? {
          ...s,
          status: nextStopStatus,
          arrivalTime: nextStopStatus === 'LLEGADO' ? timeHm : s.arrivalTime,
          skipReason: nextStopStatus === 'OMITIDA' ? skipReason.trim().slice(0, 200) : s.skipReason,
        }
      : s
  );

  // Auto promote next PENDIENTE stop to EN_CURSO
  const nextPendingIdx = updatedStops.findIndex((s) => s.status === 'PENDIENTE');
  if ((nextStopStatus === 'LLEGADO' || nextStopStatus === 'OMITIDA') && nextPendingIdx >= 0) {
    updatedStops[nextPendingIdx] = { ...updatedStops[nextPendingIdx], status: 'EN_CURSO' };
  }

  const targetStop = updatedStops.find((s) => s.stopId === stopId);
  const allDone = updatedStops.every((s) => s.status === 'LLEGADO' || s.status === 'OMITIDA');
  const nextTripStatus: TransportTrip['status'] = allDone ? 'LLEGO' : trip.status === 'PROGRAMADO' ? 'EN_RUTA' : trip.status;

  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'transport_trips', trip.id), {
    stops: updatedStops,
    activeStopId: nextPendingIdx >= 0 ? updatedStops[nextPendingIdx].stopId : stopId,
    status: nextTripStatus,
    ...(allDone ? { arrivalTime: timeHm } : {}),
    updatedAt: serverTimestamp(),
  });

  if (targetStop?.linkedDeliveryNoteId) {
    batch.update(wsDoc(db, workspaceId, 'delivery_notes', targetStop.linkedDeliveryNoteId), {
      transportTripId: nextStopStatus === 'OMITIDA' ? '' : trip.id,
      transportTripCode: nextStopStatus === 'OMITIDA' ? '' : trip.tripCode,
      dispatchStatus:
        nextStopStatus === 'LLEGADO' ? 'ENTREGADA' : nextStopStatus === 'OMITIDA' ? 'REPROGRAMAR' : 'EN_RUTA',
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(db, workspaceId, user, trip.companyId, role, 'TRANSPORT', `PARADA_${nextStopStatus}`, trip.tripCode, `${targetStop?.destinationName || stopId}: ${nextStopStatus}`);
}

export async function updateTransportTripDriverLocation(
  db: Firestore,
  workspaceId: string,
  tripId: string,
  driverLat: number,
  driverLng: number,
  driverLocationAddress: string,
  driverLocationUpdatedAt: string
): Promise<void> {
  if (!workspaceId || !tripId) return;
  const safeLat = Math.max(-90, Math.min(90, Number(driverLat) || 0));
  const safeLng = Math.max(-180, Math.min(180, Number(driverLng) || 0));
  await updateDoc(wsDoc(db, workspaceId, 'transport_trips', tripId), {
    driverLat: safeLat,
    driverLng: safeLng,
    driverLocationAddress: driverLocationAddress.trim().slice(0, 250),
    driverLocationUpdatedAt: driverLocationUpdatedAt.trim().slice(0, 40),
    updatedAt: serverTimestamp(),
  });
}

// ---------- PURCHASES & QUOTE DRAFTS ----------
export async function createPurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  input: {
    title: string;
    supplierId: string;
    supplierName: string;
    urgency: 'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA';
    justification: string;
    items: DocumentLineItem[];
    autoApprove?: boolean;
  }
): Promise<string> {
  const atomic = await getNextAtomicCorrelativeCloud(
    workspaceId,
    'PURCHASE_REQUEST',
    company.prefixOc || 'OC'
  );
  const requestCode =
    atomic?.code || `${company.prefixOc || 'OC'}-${String(company.nextOcNumber || 1).padStart(5, '0')}`;
  const subtotalUsd = Number(input.items.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0).toFixed(2));
  const ivaUsd = Number(
    input.items.reduce((s, i) => s + i.quantity * i.unitCostUsd * ((i.ivaPercent ?? 16) / 100), 0).toFixed(2)
  );
  const withholdingUsd = company.withholdingAgent
    ? Number((ivaUsd * (company.withholdingPercent / 100)).toFixed(2))
    : 0;
  const totalUsd = Number((subtotalUsd + ivaUsd - withholdingUsd).toFixed(2));

  const batch = writeBatch(db);
  batch.set(wsDoc(db, workspaceId, 'purchase_requests', makeSafeId('oc')), {
    userId: user.uid,
    companyId: company.id,
    requestCode,
    title: input.title.trim().slice(0, 140),
    requesterName: (user.displayName || user.email || 'Compras').slice(0, 100),
    supplierId: (input.supplierId || '').slice(0, 128),
    supplierName: (input.supplierName || '').slice(0, 120),
    urgency: input.urgency,
    status: input.autoApprove ? 'APROBADA' : 'PENDIENTE',
    justification: input.justification.trim().slice(0, 400),
    items: input.items,
    subtotalUsd,
    ivaUsd,
    withholdingUsd,
    totalUsd,
    aiRecommendation: '',
    aiRecommendedSupplier: (input.supplierName || '').slice(0, 120),
    aiDecisionScore: 85,
    approverNotes: input.autoApprove ? 'Aprobada en lote gerencial' : '',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'companies', company.id), {
    nextOcNumber: Math.max((company.nextOcNumber || 1) + 1, (atomic?.seq || 0) + 1),
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'PURCHASES', 'CREAR_OC', requestCode, `Solicitud ${requestCode}: ${input.title}`);
  return requestCode;
}

export async function decidePurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: PurchaseRequest,
  decision: 'APROBADA' | 'RECHAZADA',
  notes: string
): Promise<void> {
  const cleanNotes = (notes || '').trim().slice(0, 280);
  const safeSupplierId = (req.supplierId || '').trim().slice(0, 128);
  const safeSupplierName = ((req.supplierName || '').trim() || 'Por definir').slice(0, 120);
  const reasonText = (cleanNotes || (decision === 'APROBADA' ? 'Aprobada por Gerencia' : 'Rechazada por Gerencia')).slice(0, 240);
  await updateDoc(
    wsDoc(db, workspaceId, 'purchase_requests', req.id),
    stripUndefinedDeep({
      status: decision,
      approverNotes: cleanNotes,
      supplierId: safeSupplierId,
      supplierName: safeSupplierName,
      selectedSupplierReason: reasonText,
      updatedAt: serverTimestamp(),
    })
  );
  await logAudit(
    db,
    workspaceId,
    user,
    req.companyId,
    role,
    'PURCHASES',
    decision,
    req.requestCode,
    `${decision} por Gerencia: ${cleanNotes || req.title}`.slice(0, 240)
  );
}

export async function receivePurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: PurchaseRequest,
  products: Product[]
): Promise<void> {
  const actor = (user.displayName || user.email || 'Almacén').trim().slice(0, 100) || 'Almacén';
  const safeDocRef = (req.requestCode || 'OC').trim().slice(0, 60) || 'OC';
  const safeSupplier = (req.supplierName || 'Proveedor').trim().slice(0, 120) || 'Proveedor';
  const safeNotes = `Recepción OC ${safeDocRef} — ${safeSupplier}`.slice(0, 240);
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'purchase_requests', req.id), {
    status: 'RECIBIDA',
    approverNotes: `${req.approverNotes || 'Recibida en almacén'} • Ingresada al Kardex`.slice(0, 300),
    updatedAt: serverTimestamp(),
  });
  for (const item of req.items) {
    const qty = Number(item.quantity);
    if (!Number.isFinite(qty) || qty <= 0) continue;
    const prod = products.find((p) => p.id === item.productId || (Boolean(item.sku) && p.sku === item.sku));
    if (!prod) continue;
    const currentStock = Number.isFinite(prod.currentStock) && prod.currentStock >= 0 ? prod.currentStock : 0;
    const currentAvg = Number.isFinite(prod.averageCostUsd) && prod.averageCostUsd >= 0 ? prod.averageCostUsd : 0;
    const unitCost = Number.isFinite(item.unitCostUsd) && item.unitCostUsd >= 0 ? Math.min(item.unitCostUsd, 10000000) : 0;
    const nextStock = Math.min(10000000, Math.max(0, Number((currentStock + qty).toFixed(2))));
    const weightedAvg = nextStock > 0 ? Math.min(10000000, Math.max(0, ((currentStock * currentAvg) + (qty * unitCost)) / nextStock)) : unitCost;
    batch.update(wsDoc(db, workspaceId, 'products', prod.id), {
      currentStock: nextStock,
      averageCostUsd: Number(weightedAvg.toFixed(4)),
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: req.companyId,
      productId: prod.id,
      productSku: (prod.sku || 'SKU').trim().slice(0, 40) || 'SKU',
      productName: (prod.description || 'Producto').trim().slice(0, 160) || 'Producto',
      movementType: 'ENTRADA_COMPRA',
      documentRef: safeDocRef,
      quantity: Math.min(10000000, qty),
      unitCostUsd: unitCost,
      resultingStock: nextStock,
      notes: safeNotes,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }
  await batch.commit();
  await logAudit(db, workspaceId, user, req.companyId, role, 'PURCHASES', 'RECIBIR_OC', safeDocRef, 'Mercancía ingresada al almacén');
}

export async function deletePurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: PurchaseRequest
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'purchase_requests', req.id));
  await logAudit(db, workspaceId, user, req.companyId, role, 'PURCHASES', 'ELIMINAR_OC', req.requestCode, `Eliminada solicitud ${req.requestCode}`);
}

export async function saveQuoteDraft(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  draft: Partial<QuoteDraftDocument> & { companyId: string; title: string; items: QuoteDraftDocument['items'] }
): Promise<string> {
  const id = draft.id || makeSafeId('qdr');
  const quoteCode = draft.quoteCode || `COT-${String(Date.now()).slice(-5)}`;
  const mutableFields = stripUndefinedDeep({
    companyId: draft.companyId,
    quoteCode,
    title: draft.title.trim().slice(0, 140),
    status: draft.status || 'EN_PROCESO',
    batchMode: draft.batchMode || 'PUNTUAL',
    requesterName: (draft.requesterName || user.displayName || user.email || 'Compras').slice(0, 100),
    observation: (draft.observation || '').trim().slice(0, 500),
    items: draft.items,
    subtotalUsd: Math.max(0, Number(draft.subtotalUsd || 0)),
    ivaUsd: Math.max(0, Number(draft.ivaUsd || 0)),
    withholdingUsd: Math.max(0, Number(draft.withholdingUsd || 0)),
    totalUsd: Math.max(0, Number(draft.totalUsd || 0)),
    respectMinOrder: draft.respectMinOrder ?? true,
    proximityWeight: Math.max(0, Math.min(1, Number(draft.proximityWeight ?? 0.3))),
    approverNotes: (draft.approverNotes || '').trim().slice(0, 300),
    rejectionReason: (draft.rejectionReason || '').trim().slice(0, 300),
    cancelReason: (draft.cancelReason || '').trim().slice(0, 300),
    linkedPurchaseCodes: Array.isArray(draft.linkedPurchaseCodes) ? draft.linkedPurchaseCodes : [],
    updatedAt: serverTimestamp(),
  });
  if (draft.id) {
    await updateDoc(wsDoc(db, workspaceId, 'quote_drafts', id), mutableFields);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'quote_drafts', id), {
      userId: user.uid,
      ...mutableFields,
      createdAt: serverTimestamp(),
    });
  }
  await logAudit(db, workspaceId, user, draft.companyId, role, 'PURCHASES', 'GUARDAR_COTIZACION', quoteCode, `${draft.title} ($${mutableFields.totalUsd.toFixed(2)})`);
  return id;
}

export async function updateQuoteDraftStatus(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  draft: QuoteDraftDocument,
  nextStatus: QuoteDraftDocument['status'],
  notesOrReason = '',
  linkedPurchaseCodes?: string[]
): Promise<void> {
  const patch: Record<string, unknown> = {
    status: nextStatus,
    updatedAt: serverTimestamp(),
  };
  if (nextStatus === 'APROBADA') patch.approverNotes = notesOrReason.trim();
  if (nextStatus === 'RECHAZADA') patch.rejectionReason = notesOrReason.trim();
  if (nextStatus === 'CANCELADA') patch.cancelReason = notesOrReason.trim();
  if (linkedPurchaseCodes) patch.linkedPurchaseCodes = linkedPurchaseCodes;
  await updateDoc(wsDoc(db, workspaceId, 'quote_drafts', draft.id), patch);
  await logAudit(db, workspaceId, user, draft.companyId, role, 'PURCHASES', `COTIZACION_${nextStatus}`, draft.quoteCode, notesOrReason || draft.title);
}

export async function deleteQuoteDraft(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  draft: QuoteDraftDocument
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'quote_drafts', draft.id));
  await logAudit(db, workspaceId, user, draft.companyId, role, 'PURCHASES', 'ELIMINAR_COTIZACION', draft.quoteCode, draft.title);
}

// ---------- FINANCE ----------
export async function createVendorInvoice(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  companyId: string,
  bcvRate: number,
  input: {
    purchaseRequestId?: string;
    purchaseRequestCode?: string;
    supplierId?: string;
    supplierName: string;
    supplierRif: string;
    invoiceNumber: string;
    controlNumber: string;
    issueDate: string;
    dueDate: string;
    subtotalUsd: number;
    ivaUsd: number;
    withholdingPercent: 0 | 75 | 100;
    notes: string;
  }
): Promise<void> {
  const withholdingUsd = Number(((input.ivaUsd * input.withholdingPercent) / 100).toFixed(2));
  const netPayableUsd = Number((input.subtotalUsd + input.ivaUsd - withholdingUsd).toFixed(2));
  await setDoc(wsDoc(db, workspaceId, 'vendor_invoices', makeSafeId('vinv')), {
    userId: user.uid,
    companyId,
    purchaseRequestId: input.purchaseRequestId || '',
    purchaseRequestCode: input.purchaseRequestCode || '',
    supplierId: input.supplierId || '',
    supplierName: input.supplierName.trim(),
    supplierRif: input.supplierRif.trim().toUpperCase(),
    invoiceNumber: input.invoiceNumber.trim(),
    controlNumber: input.controlNumber.trim(),
    issueDate: input.issueDate || todayIso(),
    dueDate: input.dueDate || todayIso(),
    subtotalUsd: Math.max(0, input.subtotalUsd),
    ivaUsd: Math.max(0, input.ivaUsd),
    withholdingPercent: input.withholdingPercent,
    withholdingUsd,
    withholdingVoucherNo: '',
    netPayableUsd,
    paidUsd: 0,
    bcvRate: bcvRate > 0 ? bcvRate : 45,
    status: 'PENDIENTE',
    workflowStage: 'CARGADA_COMPRAS',
    lastPaymentRef: '',
    notes: input.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, companyId, role, 'FINANCE', 'CREAR_CXP', input.invoiceNumber, `Factura proveedor ${input.supplierName}: $${netPayableUsd}`);
}

export async function updateVendorInvoice(
  db: Firestore,
  workspaceId: string,
  invId: string,
  patch: Partial<VendorInvoice>
): Promise<void> {
  const clean: Record<string, unknown> = stripUndefinedDeep({ ...patch, updatedAt: serverTimestamp() });
  delete clean.id;
  delete clean.userId;
  delete clean.companyId;
  delete clean.createdAt;
  await updateDoc(wsDoc(db, workspaceId, 'vendor_invoices', invId), clean);
}

export async function voidVendorInvoice(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: VendorInvoice,
  reason: string
): Promise<void> {
  const safeReason = reason.trim().length >= 3 ? reason.trim().slice(0, 240) : 'Anulada por Administración';
  await updateDoc(wsDoc(db, workspaceId, 'vendor_invoices', inv.id), {
    status: 'ANULADA',
    workflowStage: 'ANULADA',
    voidReason: safeReason,
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'ANULAR_CXP', inv.invoiceNumber, `Anulada CxP: ${safeReason}`);
}

export async function registerVendorInvoicePayment(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: VendorInvoice,
  amountUsd: number,
  paymentRef: string,
  options?: { voucherNo?: string; recordLedger?: boolean; bcvRate?: number }
): Promise<void> {
  const nextPaid = Math.min(inv.netPayableUsd, Number((inv.paidUsd + amountUsd).toFixed(2)));
  const status = nextPaid >= inv.netPayableUsd - 0.01 ? 'PAGADA' : 'ABONADA';
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'vendor_invoices', inv.id), {
    paidUsd: nextPaid,
    status,
    workflowStage: status === 'PAGADA' ? 'PAGADA_GERENCIA' : 'SOLICITUD_PAGO_ADMIN',
    lastPaymentRef: paymentRef.trim(),
    paymentProofRef: paymentRef.trim(),
    ...(options?.voucherNo ? { withholdingVoucherNo: options.voucherNo.trim() } : {}),
    updatedAt: serverTimestamp(),
  });
  if (options?.recordLedger) {
    batch.set(wsDoc(db, workspaceId, 'accounting_entries', makeSafeId('acc')), {
      userId: user.uid,
      companyId: inv.companyId,
      entryDate: todayIso(),
      entryType: 'EGRESO',
      category: 'PROVEEDORES',
      concept: `Pago factura ${inv.invoiceNumber} — ${inv.supplierName}`,
      documentRef: paymentRef.trim() || inv.invoiceNumber,
      paymentMethod: 'TRANSFERENCIA',
      amountUsd,
      bcvRate: options.bcvRate || inv.bcvRate || 45,
      linkedServiceId: '',
      notes: 'Auto-registrado desde CxP',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'PAGO_PROVEEDOR', inv.invoiceNumber, `Pago $${amountUsd} (${status}) Ref: ${paymentRef}`);
}

export async function createClientInvoice(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  companyId: string,
  bcvRate: number,
  input: {
    invoiceNumber: string;
    controlNumber: string;
    clientName: string;
    clientRif: string;
    issueDate: string;
    dueDate: string;
    subtotalUsd: number;
    ivaPercent: 0 | 16;
    notes: string;
    items?: Array<Record<string, unknown>>;
    salesOpportunityId?: string;
    salesProposalCode?: string;
  }
): Promise<void> {
  const ivaUsd = Number(((input.subtotalUsd * input.ivaPercent) / 100).toFixed(2));
  const totalUsd = Number((input.subtotalUsd + ivaUsd).toFixed(2));
  await setDoc(wsDoc(db, workspaceId, 'client_invoices', makeSafeId('cinv')), {
    userId: user.uid,
    companyId,
    invoiceNumber: input.invoiceNumber.trim(),
    controlNumber: input.controlNumber.trim(),
    ...(input.salesOpportunityId ? { salesOpportunityId: input.salesOpportunityId } : {}),
    ...(input.salesProposalCode ? { salesProposalCode: input.salesProposalCode } : {}),
    clientName: input.clientName.trim(),
    clientRif: input.clientRif.trim().toUpperCase(),
    issueDate: input.issueDate || todayIso(),
    dueDate: input.dueDate || todayIso(),
    items: Array.isArray(input.items) ? input.items : [],
    subtotalUsd: Math.max(0, input.subtotalUsd),
    ivaPercent: input.ivaPercent,
    ivaUsd,
    totalUsd,
    collectedUsd: 0,
    bcvRate: bcvRate > 0 ? bcvRate : 45,
    status: 'EMITIDA',
    notes: input.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, companyId, role, 'FINANCE', 'CREAR_CXC', input.invoiceNumber, `Factura cliente ${input.clientName}: $${totalUsd}`);
}

export async function voidClientInvoice(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: ClientInvoice,
  reason: string
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'client_invoices', inv.id), {
    status: 'ANULADA',
    notes: `${inv.notes ? inv.notes + ' · ' : ''}ANULADA: ${reason.trim()}`.slice(0, 300),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'ANULAR_CXC', inv.invoiceNumber, reason || 'Anulada');
}

export async function deleteClientInvoice(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: ClientInvoice
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'client_invoices', inv.id));
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'ELIMINAR_CXC', inv.invoiceNumber, `Eliminada factura ${inv.invoiceNumber}`);
}

export async function registerClientInvoiceCollection(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: ClientInvoice,
  amountUsd: number,
  paymentRef: string,
  recordLedger = true
): Promise<void> {
  const nextCollected = Math.min(inv.totalUsd, Number((inv.collectedUsd + amountUsd).toFixed(2)));
  const status = nextCollected >= inv.totalUsd - 0.01 ? 'COBRADA' : 'ABONADA';
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'client_invoices', inv.id), {
    collectedUsd: nextCollected,
    status,
    paymentRef: paymentRef.trim(),
    updatedAt: serverTimestamp(),
  });
  if (recordLedger) {
    batch.set(wsDoc(db, workspaceId, 'accounting_entries', makeSafeId('acc')), {
      userId: user.uid,
      companyId: inv.companyId,
      entryDate: todayIso(),
      entryType: 'INGRESO',
      category: 'COBRANZAS',
      concept: `Cobro factura ${inv.invoiceNumber} — ${inv.clientName}`,
      documentRef: paymentRef.trim() || inv.invoiceNumber,
      paymentMethod: 'TRANSFERENCIA',
      amountUsd,
      bcvRate: inv.bcvRate || 45,
      linkedServiceId: '',
      notes: 'Auto-registrado desde CxC',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'COBRO_CLIENTE', inv.invoiceNumber, `Cobro $${amountUsd} (${status}) Ref: ${paymentRef}`);
}

export async function deleteAccountingEntry(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  entry: AccountingEntry
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'accounting_entries', entry.id));
  await logAudit(db, workspaceId, user, entry.companyId, role, 'FINANCE', 'ELIMINAR_ASIENTO', entry.documentRef || entry.id, `Eliminado: ${entry.concept}`);
}

// ---------- MACHINERY MOVEMENTS & TECHNICIANS ----------
export async function registerMachineryMovement(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  asset: MachineryAsset,
  input: {
    movementType: 'TRASLADO' | 'RETIRO';
    destinationLocation: string;
    resultingStatus: 'OPERATIVA' | 'POR_REPARAR' | 'SIN_REPARACION';
    transportName: string;
    receiverName: string;
    reason: string;
    evidenceUrl?: string;
    notes: string;
  }
): Promise<string> {
  const prefix = input.movementType === 'RETIRO' ? 'RT' : 'TR';
  const controlNumber = `${prefix}-${company.shortName || 'KP'}-${String(Date.now()).slice(-5)}`;
  const actor = (user.displayName || user.email || 'Mantenimiento').slice(0, 100);
  const batch = writeBatch(db);
  const mergedNotes = [
    input.notes.trim(),
    input.evidenceUrl?.trim() ? `Evidencia: ${input.evidenceUrl.trim()}` : '',
  ]
    .filter(Boolean)
    .join(' · ')
    .slice(0, 300);

  batch.set(wsDoc(db, workspaceId, 'machinery_movements', makeSafeId('mmv')), {
    userId: user.uid,
    companyId: company.id,
    controlNumber,
    movementType: input.movementType,
    assetId: asset.id,
    assetCode: asset.code,
    assetDescription: asset.description,
    originLocation: (asset.currentLocation || 'Almacén').slice(0, 120),
    destinationLocation: input.destinationLocation.trim().slice(0, 120),
    resultingStatus: input.resultingStatus,
    transportName: input.transportName.trim().slice(0, 100),
    receiverName: input.receiverName.trim().slice(0, 100),
    dispatcherName: actor,
    reason: input.reason.trim().slice(0, 240),
    notes: mergedNotes,
    createdAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'machinery_assets', asset.id), {
    currentLocation: input.destinationLocation.trim().slice(0, 120),
    status: input.resultingStatus,
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'MACHINERY', input.movementType, controlNumber, `${asset.code} movido a ${input.destinationLocation}`);
  return controlNumber;
}

export async function saveMachineryTechnician(
  db: Firestore,
  workspaceId: string,
  user: User,
  tech: Partial<MachineryTechnician> & { companyId: string; fullName: string }
): Promise<void> {
  const id = tech.id || makeSafeId('mtec');
  const mutableFields = stripUndefinedDeep({
    companyId: tech.companyId,
    fullName: tech.fullName.trim().slice(0, 100),
    phone: (tech.phone || '').trim().slice(0, 40),
    specialty: (tech.specialty || 'Mantenimiento Preventivo y Correctivo').trim().slice(0, 120),
    notes: (tech.notes || '').trim().slice(0, 300),
    active: tech.active ?? true,
    availableWeekdays: tech.availableWeekdays?.length ? tech.availableWeekdays : [1, 2, 3, 4, 5],
    allowWeekends: Boolean(tech.allowWeekends),
    printSymbol: (tech.printSymbol || '●').slice(0, 6),
    updatedAt: serverTimestamp(),
  });
  if (tech.id) {
    await updateDoc(wsDoc(db, workspaceId, 'machinery_technicians', id), mutableFields);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'machinery_technicians', id), {
      userId: user.uid,
      ...mutableFields,
      createdAt: serverTimestamp(),
    });
  }
}

// ---------- EPP & WORKER ATTENDANCE ----------
export async function recordEppDeliveryOrReturn(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  input: {
    recordType: 'ENTREGA' | 'RETORNO';
    worker: Worker;
    product?: Product | null;
    itemCode: string;
    itemDescription: string;
    size: string;
    quantity: number;
    reason: string;
    notes: string;
    controlNumber?: string;
  }
): Promise<string> {
  const controlNumber = input.controlNumber?.trim() || `EPP-${company.shortName || 'KP'}-${String(Date.now()).slice(-5)}`;
  const actor = (user.displayName || user.email || 'RRHH/SSL').slice(0, 100);
  const qty = Math.max(1, Number(input.quantity));
  const batch = writeBatch(db);
  batch.set(wsDoc(db, workspaceId, 'epp_records', makeSafeId('epp')), {
    userId: user.uid,
    companyId: company.id,
    controlNumber,
    recordType: input.recordType,
    workerId: input.worker.id,
    workerCedula: input.worker.cedula,
    workerName: input.worker.fullName,
    workerRole: input.worker.role,
    workCenter: input.worker.workCenter || company.shortName,
    productId: input.product?.id || '',
    itemCode: input.itemCode.trim().toUpperCase(),
    itemDescription: input.itemDescription.trim(),
    size: input.size.trim() || 'UNICA',
    quantity: qty,
    reason: input.reason.trim() || 'Dotación reglamentaria LOPCYMAT',
    notes: input.notes.trim(),
    deliveredBy: actor,
    recordDate: todayIso(),
    createdAt: serverTimestamp(),
  });

  if (input.product) {
    const nextStock =
      input.recordType === 'RETORNO'
        ? Number((input.product.currentStock + qty).toFixed(2))
        : Math.max(0, Number((input.product.currentStock - qty).toFixed(2)));
    batch.update(wsDoc(db, workspaceId, 'products', input.product.id), {
      currentStock: nextStock,
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: company.id,
      productId: input.product.id,
      productSku: input.product.sku,
      productName: input.product.description,
      movementType: input.recordType === 'RETORNO' ? 'RETORNO' : 'SALIDA_ENTREGA',
      documentRef: controlNumber,
      quantity: qty,
      unitCostUsd: input.product.averageCostUsd,
      resultingStock: nextStock,
      notes: `EPP ${input.recordType} · ${input.worker.fullName}`,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'EPP', `EPP_${input.recordType}`, controlNumber, `${input.itemDescription} (${qty}) → ${input.worker.fullName}`);
  return controlNumber;
}

export async function recordWorkerAttendance(
  db: Firestore,
  workspaceId: string,
  user: User,
  entry: Omit<WorkerAttendanceEntry, 'id' | 'userId' | 'createdAt'>
): Promise<void> {
  await setDoc(wsDoc(db, workspaceId, 'worker_attendance', makeSafeId('att')), {
    userId: user.uid,
    companyId: entry.companyId,
    workerId: entry.workerId,
    workerCedula: entry.workerCedula,
    workerName: entry.workerName,
    workerCompanyName: entry.workerCompanyName,
    isBackup: Boolean(entry.isBackup),
    clientId: entry.clientId,
    clientName: entry.clientName,
    leaderName: entry.leaderName || '',
    attendanceDate: entry.attendanceDate || todayIso(),
    checkInTime: entry.checkInTime || '',
    checkOutTime: entry.checkOutTime || '',
    status: entry.status,
    notes: entry.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// ---------- GROUP & INTER-COMPANY LOANS ----------
export async function createWorkerLoan(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  input: {
    worker: Worker;
    borrowingCompany: Company;
    durationType: 'TEMPORAL' | 'POR_SERVICIO' | 'INDEFINIDO';
    targetClientName: string;
    startDate: string;
    endDate: string;
    notes: string;
  }
): Promise<void> {
  await setDoc(wsDoc(db, workspaceId, 'worker_loans', makeSafeId('wln')), {
    userId: user.uid,
    workerId: input.worker.id,
    workerName: input.worker.fullName,
    workerCedula: input.worker.cedula,
    workerRole: input.worker.role,
    hiringCompanyId: input.worker.companyId,
    hiringCompanyName: input.worker.companyName,
    borrowingCompanyId: input.borrowingCompany.id,
    borrowingCompanyName: input.borrowingCompany.name,
    durationType: input.durationType,
    indefiniteLoan: input.durationType === 'INDEFINIDO',
    targetClientName: input.targetClientName.trim(),
    startDate: input.startDate || todayIso(),
    endDate: input.durationType === 'INDEFINIDO' ? '' : input.endDate,
    status: 'PENDIENTE',
    notes: input.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, input.worker.companyId, role, 'GROUP_LOANS', 'SOLICITAR_PRESTAMO', input.worker.cedula, `Préstamo solicitado: ${input.worker.fullName} → ${input.borrowingCompany.shortName}`);
}

export async function decideWorkerLoan(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  loan: WorkerLoan,
  decision: 'ACTIVO' | 'RECHAZADO',
  reason = ''
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'worker_loans', loan.id), {
    status: decision,
    approvedBy: (user.displayName || user.email || 'Gerencia').slice(0, 100),
    rejectionReason: decision === 'RECHAZADO' ? reason.trim() : '',
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, loan.hiringCompanyId, role, 'GROUP_LOANS', decision === 'ACTIVO' ? 'APROBAR_PRESTAMO' : 'RECHAZAR_PRESTAMO', loan.workerCedula, `${loan.workerName}: ${decision}`);
}

export async function finalizeWorkerLoan(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  loan: WorkerLoan
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'worker_loans', loan.id), {
    status: 'FINALIZADO',
    endDate: todayIso(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, loan.hiringCompanyId, role, 'GROUP_LOANS', 'FINALIZAR_PRESTAMO', loan.workerCedula, `Retornado a ${loan.hiringCompanyName}`);
}

export async function createInterCompanyRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  input: {
    requestingCompany: Company;
    sourceCompany: Company;
    items: DocumentLineItem[];
    notes: string;
  }
): Promise<string> {
  const requestCode = `IC-${String(Date.now()).slice(-6)}`;
  await setDoc(wsDoc(db, workspaceId, 'inter_company_requests', makeSafeId('icr')), {
    userId: user.uid,
    requestCode,
    requestingCompanyId: input.requestingCompany.id,
    requestingCompanyName: input.requestingCompany.name,
    sourceCompanyId: input.sourceCompany.id,
    sourceCompanyName: input.sourceCompany.name,
    requesterName: (user.displayName || user.email || 'Almacén').slice(0, 100),
    approverName: '',
    status: 'PENDIENTE',
    items: input.items,
    linkedDeliveryNoteId: '',
    linkedDeliveryNoteCode: '',
    notes: input.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, input.requestingCompany.id, role, 'GROUP_LOANS', 'SOLICITAR_STOCK_INTER', requestCode, `Solicitud a ${input.sourceCompany.shortName}`);
  return requestCode;
}

export async function approveInterCompanyRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: InterCompanyStockRequest,
  allProducts: Product[]
): Promise<void> {
  const actor = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'inter_company_requests', req.id), {
    status: 'APROBADA',
    approverName: actor,
    updatedAt: serverTimestamp(),
  });

  for (const item of req.items) {
    const srcProd = allProducts.find(
      (p) => p.companyId === req.sourceCompanyId && (p.id === item.productId || p.sku === item.sku)
    );
    if (srcProd) {
      const nextSrcStock = Math.max(0, Number((srcProd.currentStock - item.quantity).toFixed(2)));
      batch.update(wsDoc(db, workspaceId, 'products', srcProd.id), {
        currentStock: nextSrcStock,
        updatedAt: serverTimestamp(),
      });
      batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
        userId: user.uid,
        companyId: req.sourceCompanyId,
        productId: srcProd.id,
        productSku: srcProd.sku,
        productName: srcProd.description,
        movementType: 'SALIDA_ENTREGA',
        documentRef: req.requestCode,
        quantity: item.quantity,
        unitCostUsd: item.unitCostUsd,
        resultingStock: nextSrcStock,
        notes: `Préstamo interempresa hacia ${req.requestingCompanyName}`,
        actorName: actor,
        createdAt: serverTimestamp(),
      });
    }

    const dstProd = allProducts.find(
      (p) => p.companyId === req.requestingCompanyId && p.sku === item.sku
    );
    if (dstProd) {
      const nextDstStock = Number((dstProd.currentStock + item.quantity).toFixed(2));
      batch.update(wsDoc(db, workspaceId, 'products', dstProd.id), {
        currentStock: nextDstStock,
        updatedAt: serverTimestamp(),
      });
      batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
        userId: user.uid,
        companyId: req.requestingCompanyId,
        productId: dstProd.id,
        productSku: dstProd.sku,
        productName: dstProd.description,
        movementType: 'RETORNO',
        documentRef: req.requestCode,
        quantity: item.quantity,
        unitCostUsd: item.unitCostUsd,
        resultingStock: nextDstStock,
        notes: `Recepción interempresa desde ${req.sourceCompanyName}`,
        actorName: actor,
        createdAt: serverTimestamp(),
      });
    } else {
      const newProdId = makeSafeId('prd');
      batch.set(wsDoc(db, workspaceId, 'products', newProdId), {
        userId: user.uid,
        companyId: req.requestingCompanyId,
        sku: item.sku,
        category: srcProd?.category || 'GENERAL',
        description: item.description,
        uom: item.uom || 'UND',
        ivaPercent: item.ivaPercent ?? 16,
        averageCostUsd: item.unitCostUsd,
        minStock: 0,
        currentStock: item.quantity,
        specs: `Transferido desde ${req.sourceCompanyName} (${req.requestCode})`,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
        userId: user.uid,
        companyId: req.requestingCompanyId,
        productId: newProdId,
        productSku: item.sku,
        productName: item.description,
        movementType: 'ENTRADA_COMPRA',
        documentRef: req.requestCode,
        quantity: item.quantity,
        unitCostUsd: item.unitCostUsd,
        resultingStock: item.quantity,
        notes: `Alta automática desde ${req.sourceCompanyName}`,
        actorName: actor,
        createdAt: serverTimestamp(),
      });
    }
  }

  await batch.commit();
  await logAudit(db, workspaceId, user, req.sourceCompanyId, role, 'GROUP_LOANS', 'APROBAR_STOCK_INTER', req.requestCode, `Transferencia aprobada a ${req.requestingCompanyName}`);
}

export async function rejectInterCompanyRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: InterCompanyStockRequest,
  reason: string
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'inter_company_requests', req.id), {
    status: 'RECHAZADA',
    approverName: (user.displayName || user.email || 'Gerencia').slice(0, 100),
    notes: reason ? `${req.notes ? req.notes + ' · ' : ''}Rechazado: ${reason}` : req.notes,
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, req.sourceCompanyId, role, 'GROUP_LOANS', 'RECHAZAR_STOCK_INTER', req.requestCode, reason || 'Rechazada');
}

// ---------- HR: HIRE CANDIDATE -> WORKER ----------
export async function hireCandidateToWorker(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  candidate: RecruitmentCandidate
): Promise<void> {
  const batch = writeBatch(db);
  batch.set(wsDoc(db, workspaceId, 'workers', makeSafeId('wrk')), {
    userId: user.uid,
    companyId: company.id,
    companyName: company.name,
    cedula: candidate.cedula.trim().toUpperCase(),
    fullName: candidate.fullName.trim().toUpperCase(),
    role: candidate.targetRole.trim().toUpperCase(),
    workCenter: candidate.targetWorkCenter.trim() || company.shortName,
    status: 'ACTIVO',
    hireDate: todayIso(),
    exitDate: '',
    shirtSize: candidate.fittedShirtSize || candidate.declaredShirtSize || '',
    pantsSize: candidate.fittedPantsSize || candidate.declaredPantsSize || '',
    bootSize: candidate.fittedBootSize || candidate.declaredBootSize || '',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'recruitment_candidates', candidate.id), {
    stage: 'CONTRATADO',
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'HR', 'CONTRATAR', candidate.cedula, `${candidate.fullName} incorporado a nómina`);
}

// ---------- NOTE TEMPLATE STUDIO ----------
export async function saveNoteTemplateConfig(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  tpl: NoteTemplateConfig
): Promise<void> {
  const docId = `${tpl.companyId}_${tpl.templateType}`;
  const ref = wsDoc(db, workspaceId, 'note_templates', docId);
  const existing = await getDoc(ref);
  const mutableFields = stripUndefinedDeep({
    companyId: tpl.companyId,
    templateType: tpl.templateType,
    customTitle: tpl.customTitle.trim().slice(0, 120),
    customSubtitle: tpl.customSubtitle.trim().slice(0, 160),
    headerNote: tpl.headerNote.trim().slice(0, 300),
    introText: tpl.introText.trim().slice(0, 600),
    legalClause: tpl.legalClause.trim().slice(0, 800),
    footerNote: tpl.footerNote.trim().slice(0, 300),
    signatureLeftLabel: tpl.signatureLeftLabel.trim().slice(0, 80),
    signatureCenterLabel: tpl.signatureCenterLabel.trim().slice(0, 80),
    signatureRightLabel: tpl.signatureRightLabel.trim().slice(0, 80),
    logoPosition: tpl.logoPosition || 'LEFT',
    logoScale: Math.max(0.5, Math.min(2.0, Number(tpl.logoScale) || 1.0)),
    fontScale: Math.max(0.7, Math.min(1.5, Number(tpl.fontScale) || 1.0)),
    primaryColorHex: tpl.primaryColorHex.trim() || '#1B365D',
    accentColorHex: tpl.accentColorHex.trim() || '#0F766E',
    showPrices: Boolean(tpl.showPrices),
    showCodes: Boolean(tpl.showCodes),
    showSignatures: Boolean(tpl.showSignatures),
    updatedAt: serverTimestamp(),
  });
  if (existing.exists()) {
    await updateDoc(ref, mutableFields);
  } else {
    await setDoc(ref, { userId: user.uid, ...mutableFields, createdAt: serverTimestamp() });
  }
  await logAudit(db, workspaceId, user, tpl.companyId, role, 'NOTE_EDITOR', 'GUARDAR_PLANTILLA', tpl.templateType, `Plantilla ${tpl.templateType} actualizada`);
}

// ---------- MARKET B2B OPERATIONS ----------
export async function registerMarketVendor(
  db: Firestore,
  user: User,
  input: Omit<MarketVendor, 'id' | 'ownerUid' | 'verifiedStatus' | 'trustScore' | 'completedOrdersCount' | 'onTimeRatePercent' | 'planTier' | 'active'>
): Promise<string> {
  const vendorId = makeSafeId('vnd');
  await setDoc(doc(db, 'market_vendors', vendorId), {
    ...input,
    ownerUid: user.uid,
    verifiedStatus: 'PENDIENTE',
    trustScore: 500,
    completedOrdersCount: 0,
    onTimeRatePercent: 100,
    planTier: 'FREE',
    acceptedTermsAt: serverTimestamp(),
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return vendorId;
}

export async function publishMarketListing(
  db: Firestore,
  user: User,
  vendor: MarketVendor,
  input: {
    itemType: MarketListing['itemType'];
    sku: string;
    title: string;
    description: string;
    category: string;
    uom: string;
    priceMode: MarketListing['priceMode'];
    publicPriceUsd: number;
    includesIva: boolean;
    minQty: number;
    availability: MarketListing['availability'];
    priceValidUntil?: string;
    linkedProductId?: string;
    salesUom?: string;
    tierPricing?: Array<{ minQty: number; unitPriceUsd: number }>;
    requiresReturnableContainer?: boolean;
    returnableContainerSku?: string;
  }
): Promise<void> {
  const tokens = `${input.title} ${input.sku} ${input.category} ${vendor.companyName}`
    .toLowerCase()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 30);
  const cleanTiers = (input.tierPricing || [])
    .filter((t) => Number(t.minQty) >= 1 && Number(t.unitPriceUsd) > 0)
    .slice(0, 20)
    .map((t) => ({ minQty: Number(t.minQty), unitPriceUsd: Number(t.unitPriceUsd) }));
  const reqContainer = Boolean(input.requiresReturnableContainer);
  await setDoc(doc(db, 'market_listings', makeSafeId('mlst')), {
    vendorId: vendor.id,
    ownerUid: user.uid,
    vendorName: vendor.companyName,
    vendorVerified: vendor.verifiedStatus === 'VERIFICADO',
    itemType: input.itemType,
    sku: input.sku.trim().toUpperCase(),
    title: input.title.trim(),
    description: input.description.trim(),
    category: input.category.trim() || 'GENERAL',
    uom: input.uom.trim().toUpperCase() || 'UND',
    priceMode: input.priceMode,
    publicPriceUsd: Math.max(0, Number(input.publicPriceUsd)),
    includesIva: input.includesIva,
    minQty: Math.max(1, Number(input.minQty) || 1),
    availability: input.availability,
    coverageZones: vendor.coverageZones || [],
    searchTokens: tokens,
    priceValidUntil: (input.priceValidUntil || '').trim().slice(0, 30),
    salesUom: (input.salesUom || '').trim().toUpperCase().slice(0, 20),
    tierPricing: cleanTiers,
    requiresReturnableContainer: reqContainer,
    returnableContainerSku: reqContainer ? (input.returnableContainerSku || '').trim().toUpperCase().slice(0, 40) : '',
    ...(input.linkedProductId ? { sourceProductId: input.linkedProductId.trim().slice(0, 128) } : {}),
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function createMarketConnection(
  db: Firestore,
  workspaceId: string,
  buyerName: string,
  vendor: MarketVendor,
  requestVip: boolean
): Promise<void> {
  const connId = `${workspaceId}_${vendor.id}`;
  await setDoc(doc(db, 'market_connections', connId), {
    buyerWorkspaceId: workspaceId,
    buyerName,
    vendorId: vendor.id,
    vendorOwnerUid: vendor.ownerUid,
    vendorName: vendor.companyName,
    localSupplierId: '',
    status: requestVip ? 'SOLICITUD_VIP' : 'CONECTADO',
    vipDiscountPercent: 0,
    approvedCreditDays: 0,
    autoSyncPrices: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function createMarketRfq(
  db: Firestore,
  user: User,
  workspaceId: string,
  buyerName: string,
  input: {
    title: string;
    category: string;
    deliveryZone: string;
    requiredDate: string;
    notes: string;
    sourceModule: 'COMPRAS' | 'VENTAS';
    items: Array<{ sku: string; description: string; uom: string; quantity: number }>;
    isOpenMarket?: boolean;
    invitedVendorIds?: string[];
    invitedVendorOwnerUids?: string[];
  }
): Promise<string> {
  const atomic = await getNextAtomicCorrelativeCloud(workspaceId, 'MARKET_RFQ', 'RFQ');
  const rfqCode = atomic?.code || `RFQ-${String(Date.now()).slice(-6)}`;
  await setDoc(doc(db, 'market_rfqs', makeSafeId('rfq')), {
    rfqCode,
    buyerWorkspaceId: workspaceId,
    buyerOwnerUid: user.uid,
    buyerName,
    sourceModule: input.sourceModule,
    title: input.title.trim(),
    category: input.category.trim() || 'GENERAL',
    deliveryZone: input.deliveryZone.trim(),
    requiredDate: input.requiredDate || todayIso(),
    notes: input.notes.trim(),
    items: input.items,
    invitedVendorIds: input.invitedVendorIds || [],
    invitedVendorOwnerUids: input.invitedVendorOwnerUids || [],
    isOpenMarket: input.isOpenMarket ?? true,
    status: 'ABIERTA',
    awardedVendorId: '',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return rfqCode;
}

export async function createMarketOrderFromListing(
  db: Firestore,
  workspaceId: string,
  company: Company,
  listing: MarketListing,
  vendor: MarketVendor | undefined,
  qty: number,
  deliveryAddress: string,
  overrideUnitPriceUsd?: number
): Promise<string> {
  const atomic = await getNextAtomicCorrelativeCloud(workspaceId, 'MARKET_ORDER', 'ORD');
  const orderCode = atomic?.code || `MKT-${String(Date.now()).slice(-6)}`;
  const unitPrice = overrideUnitPriceUsd !== undefined ? overrideUnitPriceUsd : listing.publicPriceUsd;
  const subtotal = Number((unitPrice * qty).toFixed(2));
  const iva = listing.includesIva ? 0 : Number((subtotal * 0.16).toFixed(2));
  const freight = vendor?.logisticsMode === 'FLETE_FIJO' ? vendor.fixedFreightUsd : 0;
  const total = Number((subtotal + iva + freight).toFixed(2));

  await setDoc(doc(db, 'market_orders', makeSafeId('mord')), {
    orderCode,
    buyerWorkspaceId: workspaceId,
    buyerName: company.name,
    buyerRif: company.rif,
    buyerPurchaseRequestId: '',
    vendorId: listing.vendorId,
    vendorOwnerUid: listing.ownerUid || vendor?.ownerUid || '',
    vendorName: listing.vendorName,
    items: [
      {
        sku: listing.sku,
        description: listing.title,
        uom: listing.uom,
        quantity: qty,
        unitPriceUsd: unitPrice,
      },
    ],
    subtotalUsd: subtotal,
    ivaUsd: iva,
    freightUsd: freight,
    totalUsd: total,
    deliveryAddress: deliveryAddress || company.fiscalAddress,
    deliveryMapsUrl: company.mapsUrl || '',
    paymentTerms: vendor?.paymentTerms || 'CONTADO',
    status: 'ENVIADA',
    vendorInvoiceNumber: '',
    vendorControlNumber: '',
    notes: 'Orden generada desde Kalpe Market B2B Multiplataforma',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return orderCode;
}

export async function updateMarketOrderStatus(
  db: Firestore,
  order: MarketOrder,
  nextStatus: string,
  extra?: { vendorInvoiceNumber?: string; vendorControlNumber?: string; notes?: string }
): Promise<void> {
  await updateDoc(doc(db, 'market_orders', order.id), {
    status: nextStatus,
    ...(extra?.vendorInvoiceNumber !== undefined ? { vendorInvoiceNumber: extra.vendorInvoiceNumber } : {}),
    ...(extra?.vendorControlNumber !== undefined ? { vendorControlNumber: extra.vendorControlNumber } : {}),
    ...(extra?.notes !== undefined ? { notes: extra.notes } : {}),
    updatedAt: serverTimestamp(),
  });
}

export async function updateMarketVendorProfile(
  db: Firestore,
  vendor: MarketVendor,
  patch: Partial<MarketVendor>
): Promise<void> {
  const clean: Record<string, unknown> = {
    companyName: (patch.companyName ?? vendor.companyName).trim(),
    rif: (patch.rif ?? vendor.rif).trim().toUpperCase(),
    vendorType: patch.vendorType ?? vendor.vendorType,
    categories: patch.categories ?? vendor.categories,
    description: (patch.description ?? vendor.description).trim(),
    phone: (patch.phone ?? vendor.phone).trim(),
    emails: patch.emails ?? vendor.emails,
    address: (patch.address ?? vendor.address).trim(),
    mapsUrl: (patch.mapsUrl ?? vendor.mapsUrl).trim(),
    latitude: Number(patch.latitude ?? vendor.latitude) || 0,
    longitude: Number(patch.longitude ?? vendor.longitude) || 0,
    coverageZones: patch.coverageZones ?? vendor.coverageZones,
    logisticsMode: patch.logisticsMode ?? vendor.logisticsMode,
    minOrderUsd: Math.max(0, Number(patch.minOrderUsd ?? vendor.minOrderUsd) || 0),
    fixedFreightUsd: Math.max(0, Number(patch.fixedFreightUsd ?? vendor.fixedFreightUsd) || 0),
    paymentTerms: (patch.paymentTerms ?? vendor.paymentTerms).trim(),
    active: patch.active ?? vendor.active,
    updatedAt: serverTimestamp(),
  };
  await updateDoc(doc(db, 'market_vendors', vendor.id), clean);
}

export async function updateMarketListing(
  db: Firestore,
  vendor: MarketVendor,
  listingId: string,
  input: {
    itemType: MarketListing['itemType'];
    sku: string;
    title: string;
    description: string;
    category: string;
    uom: string;
    priceMode: MarketListing['priceMode'];
    publicPriceUsd: number;
    includesIva: boolean;
    minQty: number;
    availability: MarketListing['availability'];
    priceValidUntil?: string;
    salesUom?: string;
    tierPricing?: Array<{ minQty: number; unitPriceUsd: number }>;
    requiresReturnableContainer?: boolean;
    returnableContainerSku?: string;
    active?: boolean;
  }
): Promise<void> {
  const tokens = `${input.title} ${input.sku} ${input.category} ${vendor.companyName}`
    .toLowerCase()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 30);
  const cleanTiers = (input.tierPricing || [])
    .filter((t) => Number(t.minQty) >= 1 && Number(t.unitPriceUsd) > 0)
    .slice(0, 20)
    .map((t) => ({ minQty: Number(t.minQty), unitPriceUsd: Number(t.unitPriceUsd) }));
  const reqContainer = Boolean(input.requiresReturnableContainer);
  await updateDoc(doc(db, 'market_listings', listingId), {
    vendorName: vendor.companyName,
    vendorVerified: vendor.verifiedStatus === 'VERIFICADO',
    itemType: input.itemType,
    sku: input.sku.trim().toUpperCase(),
    title: input.title.trim(),
    description: input.description.trim(),
    category: input.category.trim() || 'GENERAL',
    uom: input.uom.trim().toUpperCase() || 'UND',
    priceMode: input.priceMode,
    publicPriceUsd: Math.max(0, Number(input.publicPriceUsd)),
    includesIva: input.includesIva,
    minQty: Math.max(1, Number(input.minQty) || 1),
    availability: input.availability,
    priceValidUntil: input.priceValidUntil || '',
    salesUom: (input.salesUom || '').trim().toUpperCase().slice(0, 20),
    tierPricing: cleanTiers,
    requiresReturnableContainer: reqContainer,
    returnableContainerSku: reqContainer ? (input.returnableContainerSku || '').trim().toUpperCase().slice(0, 40) : '',
    coverageZones: vendor.coverageZones || [],
    searchTokens: tokens,
    active: input.active ?? true,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteMarketListing(db: Firestore, listingId: string): Promise<void> {
  await deleteDoc(doc(db, 'market_listings', listingId));
}

export async function respondMarketConnection(
  db: Firestore,
  connId: string,
  vendorName: string,
  status: 'VIP_APROBADO' | 'CONECTADO' | 'BLOQUEADO',
  vipDiscountPercent = 0,
  approvedCreditDays = 0,
  customPrices?: Record<string, number>
): Promise<void> {
  await updateDoc(doc(db, 'market_connections', connId), {
    vendorName,
    status,
    vipDiscountPercent: Math.max(0, Math.min(90, Number(vipDiscountPercent) || 0)),
    approvedCreditDays: Math.max(0, Math.min(180, Math.round(Number(approvedCreditDays) || 0))),
    ...(customPrices !== undefined ? { customPrices } : {}),
    updatedAt: serverTimestamp(),
  });
}

export async function submitMarketRfqQuote(
  db: Firestore,
  user: User,
  rfq: MarketRfq,
  vendor: MarketVendor,
  input: {
    items: Array<{
      sku: string;
      description: string;
      uom: string;
      quantity: number;
      unitPriceUsd: number;
      includesIva?: boolean;
    }>;
    freightUsd: number;
    deliveryDays: number;
    paymentTerms: string;
    validUntil: string;
    notes: string;
  }
): Promise<void> {
  let subtotal = 0;
  let iva = 0;
  for (const it of input.items) {
    const line = it.quantity * it.unitPriceUsd;
    if (it.includesIva) {
      const base = line / 1.16;
      subtotal += base;
      iva += line - base;
    } else {
      subtotal += line;
      iva += line * 0.16;
    }
  }
  subtotal = Number(subtotal.toFixed(2));
  iva = Number(iva.toFixed(2));
  const freight = Math.max(0, Number(input.freightUsd) || 0);
  const total = Number((subtotal + iva + freight).toFixed(2));
  await setDoc(doc(db, 'market_rfqs', rfq.id, 'quotes', vendor.id), {
    rfqId: rfq.id,
    vendorId: vendor.id,
    vendorOwnerUid: user.uid,
    vendorName: vendor.companyName,
    items: input.items,
    subtotalUsd: subtotal,
    ivaUsd: iva,
    freightUsd: freight,
    totalUsd: total,
    deliveryDays: Math.max(0, Math.round(Number(input.deliveryDays) || 1)),
    paymentTerms: input.paymentTerms.trim() || vendor.paymentTerms,
    validUntil: input.validUntil || todayIso(),
    notes: input.notes.trim(),
    status: 'ENVIADA',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// ---------- GENERIC HELPERS ----------
export async function createGenericWorkspaceRecord(
  db: Firestore,
  workspaceId: string,
  collectionName: string,
  prefix: string,
  payload: Record<string, unknown>,
  immutable = false
): Promise<string> {
  const id = makeSafeId(prefix);
  const clean = stripUndefinedDeep({ ...payload });
  delete clean.id;
  await setDoc(wsDoc(db, workspaceId, collectionName, id), {
    ...clean,
    createdAt: serverTimestamp(),
    ...(immutable ? {} : { updatedAt: serverTimestamp() }),
  });
  return id;
}

export async function updateGenericWorkspaceRecord(
  db: Firestore,
  workspaceId: string,
  collectionName: string,
  docId: string,
  patch: Record<string, unknown>
): Promise<void> {
  const clean = stripUndefinedDeep({ ...patch });
  delete clean.id;
  delete clean.userId;
  delete clean.createdAt;
  const immutableCompanyCollections = new Set([
    'products',
    'clients',
    'delivery_notes',
    'purchase_requests',
    'client_dotations',
    'vendor_invoices',
    'special_services',
    'special_service_inventory',
  ]);
  if (immutableCompanyCollections.has(collectionName)) {
    delete clean.companyId;
  }
  await updateDoc(wsDoc(db, workspaceId, collectionName, docId), {
    ...clean,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteGenericWorkspaceRecord(
  db: Firestore,
  workspaceId: string,
  collectionName: string,
  docId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, collectionName, docId));
}

// ---------- TEAM, INVITE CODES, CUSTOM ROLES & MEMBER CREDENTIALS ----------
export async function createCompanyScopedInviteCode(
  db: Firestore,
  workspaceId: string,
  workspaceName: string,
  user: User,
  company: Company,
  input: { assignedRole: ErpRole; customCode?: string; areaPosition?: string; maxUses: number }
): Promise<string> {
  const short = company.shortName.trim().toUpperCase().replace(/[^A-Z0-9]/g, '') || 'EMP';
  const rand = Math.random().toString(36).slice(2, 6).toUpperCase();
  const code = (input.customCode?.trim().toUpperCase().replace(/[^A-Z0-9_-]/g, '') || `${short}-${rand}`).slice(0, 32);
  const label = `${companyCodeTag(company)} ${company.name} · ${input.assignedRole}`.slice(0, 120);

  await setDoc(doc(db, 'invite_codes', code), {
    code,
    workspaceId,
    workspaceName,
    ownerUid: user.uid,
    assignedRole: input.assignedRole,
    label,
    areaPosition: (input.areaPosition || '').trim().slice(0, 120),
    active: true,
    maxUses: Math.max(1, Math.min(500, input.maxUses)),
    usedCount: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return code;
}

export async function toggleInviteCodeActive(
  db: Firestore,
  code: string,
  active: boolean
): Promise<void> {
  await updateDoc(doc(db, 'invite_codes', code), {
    active,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteInviteCode(db: Firestore, code: string): Promise<void> {
  await deleteDoc(doc(db, 'invite_codes', code));
}

export async function approveAccessRequestWithCredential(
  db: Firestore,
  req: WorkspaceAccessRequest,
  companyId: string,
  companyName: string,
  assignedRole: ErpRole,
  username: string,
  rawPassword: string
): Promise<void> {
  const cleanUser = normalizeUsername(username);
  if (cleanUser.length < 3) throw new Error('Usuario debe tener al menos 3 caracteres válidos (a-z, 0-9, ., _, -).');
  if (rawPassword.trim().length < 4) throw new Error('La contraseña debe tener al menos 4 caracteres.');

  const wsRef = doc(db, 'workspaces', req.workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  const memberUids: string[] = Array.isArray(ws.memberUids) ? [...ws.memberUids] : [];
  if (!memberUids.includes(req.applicantUid)) {
    memberUids.push(req.applicantUid);
  }
  const salt = generateSaltHex(12);
  const hash = await hashMemberPasswordSha256(salt, rawPassword);
  const cleanRole = (assignedRole || req.requestedRole || 'ALMACEN').trim().toUpperCase();

  const batch = writeBatch(db);
  batch.update(wsRef, {
    memberUids,
    memberRoles: { ...(ws.memberRoles || {}), [req.applicantUid]: cleanRole },
    memberNames: { ...(ws.memberNames || {}), [req.applicantUid]: req.applicantName },
    memberEmails: { ...(ws.memberEmails || {}), [req.applicantUid]: req.applicantEmail },
    memberCompanyIds: { ...(ws.memberCompanyIds || {}), [req.applicantUid]: companyId },
    lastJoinCode: req.inviteCode,
    updatedAt: serverTimestamp(),
  });
  batch.update(doc(db, 'workspace_access_requests', req.id), {
    status: 'APROBADA',
    requestedRole: cleanRole,
    assignedUsername: cleanUser,
    updatedAt: serverTimestamp(),
  });
  batch.set(wsDoc(db, req.workspaceId, 'member_credentials', req.applicantUid), {
    workspaceId: req.workspaceId,
    companyId,
    companyName,
    memberUid: req.applicantUid,
    memberEmail: req.applicantEmail,
    memberName: req.applicantName,
    username: cleanUser,
    passwordSalt: salt,
    passwordHash: hash,
    assignedRole: cleanRole,
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
}

export async function approveAccessRequest(
  db: Firestore,
  req: WorkspaceAccessRequest,
  companyId: string
): Promise<void> {
  const wsRef = doc(db, 'workspaces', req.workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  const memberUids: string[] = Array.isArray(ws.memberUids) ? [...ws.memberUids] : [];
  if (!memberUids.includes(req.applicantUid)) {
    memberUids.push(req.applicantUid);
  }
  const batch = writeBatch(db);
  batch.update(wsRef, {
    memberUids,
    memberRoles: { ...(ws.memberRoles || {}), [req.applicantUid]: req.requestedRole },
    memberNames: { ...(ws.memberNames || {}), [req.applicantUid]: req.applicantName },
    memberEmails: { ...(ws.memberEmails || {}), [req.applicantUid]: req.applicantEmail },
    memberCompanyIds: { ...(ws.memberCompanyIds || {}), [req.applicantUid]: companyId },
    lastJoinCode: req.inviteCode,
    updatedAt: serverTimestamp(),
  });
  batch.update(doc(db, 'workspace_access_requests', req.id), {
    status: 'APROBADA',
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
}

export async function rejectAccessRequest(
  db: Firestore,
  reqId: string,
  reason: string
): Promise<void> {
  await updateDoc(doc(db, 'workspace_access_requests', reqId), {
    status: 'RECHAZADA',
    rejectionReason: reason.trim() || 'Rechazada por Gerencia',
    updatedAt: serverTimestamp(),
  });
}

export async function updateWorkspaceMemberRole(
  db: Firestore,
  workspaceId: string,
  uid: string,
  newRole: ErpRole
): Promise<void> {
  const wsRef = doc(db, 'workspaces', workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  await updateDoc(wsRef, {
    memberRoles: { ...(ws.memberRoles || {}), [uid]: newRole },
    updatedAt: serverTimestamp(),
  });
}

export async function assignWorkspaceMemberCompany(
  db: Firestore,
  workspaceId: string,
  uid: string,
  companyId: string
): Promise<void> {
  const wsRef = doc(db, 'workspaces', workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  await updateDoc(wsRef, {
    memberCompanyIds: { ...(ws.memberCompanyIds || {}), [uid]: companyId },
    updatedAt: serverTimestamp(),
  });
}

export async function updateWorkspaceRolePermissions(
  db: Firestore,
  workspaceId: string,
  roleCode: string,
  allowedModules: string[],
  customRoleDef?: CustomRoleDefinition
): Promise<void> {
  const cleanCode = roleCode.trim().toUpperCase();
  const normalized = Array.from(new Set(['DASHBOARD', ...allowedModules.map((m) => m.trim().toUpperCase())])).sort();
  const updates: Record<string, unknown> = {
    [`rolePermissions.${cleanCode}`]: normalized,
    updatedAt: serverTimestamp(),
  };
  if (customRoleDef) {
    updates[`customRoles.${cleanCode}`] = { ...customRoleDef, allowedModules: normalized };
  }
  await updateDoc(doc(db, 'workspaces', workspaceId), updates);
}

export async function saveWorkspaceCustomRole(
  db: Firestore,
  workspaceId: string,
  roleDef: CustomRoleDefinition
): Promise<void> {
  const cleanCode = roleDef.code.trim().toUpperCase();
  const allowed = Array.from(new Set(['DASHBOARD', ...(roleDef.allowedModules || [])])).sort();
  const sanitized: CustomRoleDefinition = { ...roleDef, code: cleanCode, allowedModules: allowed };
  await updateDoc(doc(db, 'workspaces', workspaceId), {
    [`customRoles.${cleanCode}`]: sanitized,
    [`rolePermissions.${cleanCode}`]: allowed,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteWorkspaceCustomRole(
  db: Firestore,
  workspaceId: string,
  roleCode: string
): Promise<void> {
  const cleanCode = roleCode.trim().toUpperCase();
  await updateDoc(doc(db, 'workspaces', workspaceId), {
    [`customRoles.${cleanCode}`]: deleteField(),
    [`rolePermissions.${cleanCode}`]: deleteField(),
    updatedAt: serverTimestamp(),
  });
}

export async function saveWorkspaceCustomRoles(
  db: Firestore,
  workspaceId: string,
  customRoles: CustomRoleDefinition[]
): Promise<void> {
  const map: Record<string, CustomRoleDefinition> = {};
  for (const r of customRoles) {
    const code = r.code.trim().toUpperCase();
    map[code] = { ...r, code };
  }
  await updateDoc(doc(db, 'workspaces', workspaceId), {
    customRoles: map,
    updatedAt: serverTimestamp(),
  });
}

export async function blockWorkspaceUser(
  db: Firestore,
  workspaceId: string,
  targetUid: string,
  targetEmail: string
): Promise<void> {
  const wsRef = doc(db, 'workspaces', workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  if (ws.ownerUid === targetUid) throw new Error('No se puede bloquear al propietario del proyecto.');
  const memberUids: string[] = (Array.isArray(ws.memberUids) ? ws.memberUids : []).filter((id: string) => id !== targetUid);
  const blockedUids: string[] = Array.from(new Set([...(Array.isArray(ws.blockedUids) ? ws.blockedUids : []), ...(targetUid ? [targetUid] : [])]));
  const cleanEmail = targetEmail.trim().toLowerCase();
  const blockedEmails: string[] = Array.from(new Set([...(Array.isArray(ws.blockedEmails) ? ws.blockedEmails : []), ...(cleanEmail ? [cleanEmail] : [])]));
  const memberRoles = { ...(ws.memberRoles || {}) };
  const memberNames = { ...(ws.memberNames || {}) };
  const memberEmails = { ...(ws.memberEmails || {}) };
  const memberCompanyIds = { ...(ws.memberCompanyIds || {}) };
  delete memberRoles[targetUid];
  delete memberNames[targetUid];
  delete memberEmails[targetUid];
  delete memberCompanyIds[targetUid];

  await updateDoc(wsRef, {
    memberUids,
    blockedUids,
    blockedEmails,
    memberRoles,
    memberNames,
    memberEmails,
    memberCompanyIds,
    updatedAt: serverTimestamp(),
  });
}

export async function unblockWorkspaceUser(
  db: Firestore,
  workspaceId: string,
  targetUid?: string | null,
  targetEmail?: string | null
): Promise<void> {
  const wsRef = doc(db, 'workspaces', workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  const blockedUids = (Array.isArray(ws.blockedUids) ? ws.blockedUids : []).filter((u: string) => u !== targetUid);
  const cleanEmail = (targetEmail || '').trim().toLowerCase();
  const blockedEmails = (Array.isArray(ws.blockedEmails) ? ws.blockedEmails : []).filter(
    (e: string) => e.trim().toLowerCase() !== cleanEmail
  );
  await updateDoc(wsRef, {
    blockedUids,
    blockedEmails,
    updatedAt: serverTimestamp(),
  });
}

export async function saveMemberCredential(
  db: Firestore,
  workspaceId: string,
  input: {
    memberUid: string;
    memberEmail: string;
    memberName: string;
    companyId: string;
    companyName: string;
    username: string;
    rawPassword: string;
    assignedRole: ErpRole;
    active: boolean;
  }
): Promise<void> {
  const cleanUser = normalizeUsername(input.username);
  if (cleanUser.length < 3) throw new Error('Usuario debe tener al menos 3 caracteres válidos (a-z, 0-9, ., _, -).');
  if (input.rawPassword.trim().length < 4) throw new Error('La contraseña debe tener al menos 4 caracteres.');
  const salt = generateSaltHex(12);
  const hash = await hashMemberPasswordSha256(salt, input.rawPassword);

  await setDoc(wsDoc(db, workspaceId, 'member_credentials', input.memberUid), {
    workspaceId,
    companyId: input.companyId,
    companyName: input.companyName,
    memberUid: input.memberUid,
    memberEmail: input.memberEmail,
    memberName: input.memberName,
    username: cleanUser,
    passwordSalt: salt,
    passwordHash: hash,
    assignedRole: input.assignedRole,
    active: input.active,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteMemberCredential(
  db: Firestore,
  workspaceId: string,
  memberUid: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'member_credentials', memberUid));
}

export async function removeWorkspaceMember(
  db: Firestore,
  workspaceId: string,
  uid: string
): Promise<void> {
  const wsRef = doc(db, 'workspaces', workspaceId);
  const wsSnap = await getDoc(wsRef);
  if (!wsSnap.exists()) throw new Error('Proyecto no encontrado.');
  const ws = wsSnap.data();
  if (ws.ownerUid === uid) throw new Error('No se puede remover al propietario del proyecto.');
  const memberUids: string[] = (Array.isArray(ws.memberUids) ? ws.memberUids : []).filter(
    (id: string) => id !== uid
  );
  const memberRoles = { ...(ws.memberRoles || {}) };
  const memberNames = { ...(ws.memberNames || {}) };
  const memberEmails = { ...(ws.memberEmails || {}) };
  const memberCompanyIds = { ...(ws.memberCompanyIds || {}) };
  delete memberRoles[uid];
  delete memberNames[uid];
  delete memberEmails[uid];
  delete memberCompanyIds[uid];
  await updateDoc(wsRef, {
    memberUids,
    memberRoles,
    memberNames,
    memberEmails,
    memberCompanyIds,
    updatedAt: serverTimestamp(),
  });
}

export async function restoreAuditSnapshot(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  entry: AuditLogEntry
): Promise<void> {
  if (!entry.restorable || !entry.snapshotCollection || !entry.snapshotJson) {
    throw new Error('Este evento no contiene un snapshot restaurable.');
  }
  const parsed = JSON.parse(entry.snapshotJson) as Record<string, unknown>;
  const targetId = entry.snapshotDocId || makeSafeId('rst');
  const batch = writeBatch(db);
  batch.set(wsDoc(db, workspaceId, entry.snapshotCollection, targetId), {
    ...parsed,
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'audit_logs', entry.id), {
    restoredAt: new Date().toISOString(),
    restoredBy: user.displayName || user.email || user.uid,
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, entry.companyId, role, 'AUDIT', 'RESTAURAR_SNAPSHOT', entry.documentRef, `Restaurado ${entry.snapshotCollection}/${targetId}`);
}

// ---------- SALES WON AUTOMATION (BILLING + WAREHOUSE + TRANSPORT + HR) ----------
export async function executeSalesWonWorkflow(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  opp: SalesOpportunity,
  bcvRate: number
): Promise<void> {
  const batch = writeBatch(db);
  // 1. Mark notifications across all 4 downstream departments
  batch.update(wsDoc(db, workspaceId, 'sales_opportunities', opp.id), {
    stage: 'GANADO',
    probabilityPercent: 100,
    billingNotified: true,
    warehouseNotified: true,
    transportNotified: true,
    recruitmentNotified: true,
    updatedAt: serverTimestamp(),
  });

  // 2. If Servicio Especial, auto-register scheduled Special Service if none created
  if (opp.opportunityType === 'SERVICIO_ESPECIAL') {
    batch.set(wsDoc(db, workspaceId, 'special_services', makeSafeId('spc')), {
      userId: user.uid,
      companyId: company.id,
      serviceCode: `SE-${opp.proposalCode}`,
      clientName: opp.clientName,
      siteLocation: opp.clientAddress || opp.clientName,
      siteMapsUrl: opp.clientMapsUrl || '',
      serviceDescription: opp.scopeDescription || `Servicio adjudicado desde ${opp.proposalCode}`,
      scheduledDate: opp.expectedCloseDate || todayIso(),
      durationDays: 1,
      supervisorName: opp.contactName || 'Operaciones',
      linkedSalesId: opp.id,
      linkedSalesCode: opp.proposalCode,
      estimatedCostUsd: opp.costBaseUsd || 0,
      billedAmountUsd: opp.estimatedAmountUsd || 0,
      status: 'PROGRAMADO',
      notes: `Generado automáticamente al aprobar ${opp.proposalCode}`,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  // 3. Create pre-billing draft in Client Invoices if amount > 0
  if (opp.estimatedAmountUsd > 0 && !opp.billingNotified) {
    const subtotal = Number(opp.estimatedAmountUsd.toFixed(2));
    const ivaUsd = Number((subtotal * 0.16).toFixed(2));
    const totalUsd = Number((subtotal + ivaUsd).toFixed(2));
    batch.set(wsDoc(db, workspaceId, 'client_invoices', makeSafeId('cinv')), {
      userId: user.uid,
      companyId: company.id,
      invoiceNumber: `PRE-${opp.proposalCode}`,
      controlNumber: 'POR-EMITIR',
      salesOpportunityId: opp.id,
      salesProposalCode: opp.proposalCode,
      clientName: opp.clientName,
      clientRif: opp.clientRif || '',
      issueDate: todayIso(),
      dueDate: opp.expectedCloseDate || todayIso(),
      items: [],
      subtotalUsd: subtotal,
      ivaPercent: 16,
      ivaUsd,
      totalUsd,
      collectedUsd: 0,
      bcvRate: bcvRate > 0 ? bcvRate : 45,
      status: 'EMITIDA',
      notes: `Pre-factura generada por cierre GANADO de ${opp.proposalCode}`,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  await logAudit(
    db,
    workspaceId,
    user,
    company.id,
    role,
    'SALES',
    'CIERRE_GANADO_4_DEPTOS',
    opp.proposalCode,
    `Flujo ejecutado (Administración, Almacén, Transporte y RRHH) para ${opp.clientName}`
  );
}

// ---------- MACHINERY MAINTENANCE OUTCOME & MONTHLY SCHEDULE BATCH ENGINE ----------
export async function updateMaintenanceTaskOutcome(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  task: MaintenanceTask,
  newStatus: MaintenanceTask['status'],
  notes: string,
  newScheduledDate?: string | null
): Promise<void> {
  const cleanNotes = notes.trim().slice(0, 300);
  const cleanDate = newScheduledDate && newScheduledDate.trim().length >= 4 ? newScheduledDate.trim().slice(0, 30) : undefined;
  const payload: Record<string, unknown> = {
    status: newStatus,
    notes: cleanNotes,
    updatedAt: serverTimestamp(),
  };
  if (cleanDate) {
    payload.scheduledDate = cleanDate;
  }
  await updateDoc(wsDoc(db, workspaceId, 'maintenance_tasks', task.id), payload);
  await logAudit(
    db,
    workspaceId,
    user,
    task.companyId,
    role,
    'MACHINERY',
    `MANTENIMIENTO_${newStatus}`,
    task.assetCode,
    `${task.assetCode} (${task.location}): ${newStatus}${cleanDate ? ` · Fecha ${cleanDate}` : ''}${cleanNotes ? ` — ${cleanNotes}` : ''}`
  );
}

export async function clearMaintenanceTasksForMonth(
  db: Firestore,
  workspaceId: string,
  tasks: MaintenanceTask[],
  companyId: string,
  yearMonth: string
): Promise<number> {
  const targets = tasks.filter(
    (t) => t.companyId === companyId && (t.scheduledDate || '').startsWith(`${yearMonth}-`)
  );
  if (targets.length === 0) return 0;
  for (let i = 0; i < targets.length; i += 400) {
    const chunk = targets.slice(i, i + 400);
    const batch = writeBatch(db);
    for (const t of chunk) {
      batch.delete(wsDoc(db, workspaceId, 'maintenance_tasks', t.id));
    }
    await batch.commit();
  }
  return targets.length;
}

export async function generateMachineryMonthlySchedule(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  yearMonth: string,
  assets: MachineryAsset[],
  configs: MachineryServiceConfig[],
  technicians: MachineryTechnician[],
  existingTasks: MaintenanceTask[],
  overwriteExisting: boolean
): Promise<number> {
  const [yStr, mStr] = yearMonth.split('-');
  const year = Number(yStr) || new Date().getFullYear();
  const monthIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
  const daysInMonth = new Date(year, monthIdx + 1, 0).getDate();

  if (overwriteExisting) {
    await clearMaintenanceTasksForMonth(db, workspaceId, existingTasks, companyId, yearMonth);
  }

  const existingKeys = new Set(
    (overwriteExisting ? [] : existingTasks)
      .filter((t) => t.companyId === companyId && (t.scheduledDate || '').startsWith(`${yearMonth}-`))
      .map((t) => `${t.assetCode.toUpperCase()}|${t.scheduledDate}`)
  );

  const activeTechs = technicians.filter((t) => t.companyId === companyId && t.active);
  const resolveAllowedDate = (rawDay: number, techName: string): string => {
    const desired = Math.max(1, Math.min(daysInMonth, rawDay || 10));
    const techObj = activeTechs.find((t) => t.fullName.toUpperCase() === techName.trim().toUpperCase());
    const isAllowed = (day: number) => {
      const dowJs = new Date(year, monthIdx, day).getDay(); // 0=Sun..6=Sat
      const isoDow = dowJs === 0 ? 7 : dowJs;
      if (techObj) {
        if (!techObj.allowWeekends && (isoDow === 6 || isoDow === 7)) return false;
        const avail = techObj.availableWeekdays?.length ? techObj.availableWeekdays : [1, 2, 3, 4, 5];
        return avail.includes(isoDow);
      }
      return isoDow !== 6 && isoDow !== 7;
    };
    if (isAllowed(desired)) return `${yearMonth}-${String(desired).padStart(2, '0')}`;
    for (let offset = 1; offset <= daysInMonth; offset++) {
      if (desired + offset <= daysInMonth && isAllowed(desired + offset)) {
        return `${yearMonth}-${String(desired + offset).padStart(2, '0')}`;
      }
      if (desired - offset >= 1 && isAllowed(desired - offset)) {
        return `${yearMonth}-${String(desired - offset).padStart(2, '0')}`;
      }
    }
    return `${yearMonth}-${String(desired).padStart(2, '0')}`;
  };

  const includedConfigs = configs.filter((c) => c.included);
  const assetsByLoc = new Map<string, MachineryAsset[]>();
  for (const a of assets.filter((x) => x.companyId === companyId && x.status === 'OPERATIVA')) {
    const key = (a.currentLocation || 'SIN SEDE').trim().toUpperCase();
    const arr = assetsByLoc.get(key) || [];
    arr.push(a);
    assetsByLoc.set(key, arr);
  }

  const fallbackTech = activeTechs[0]?.fullName || 'Técnico Asignado';
  const toCreate: Array<{ id: string; data: Record<string, unknown> }> = [];

  for (const cfg of includedConfigs) {
    const locAssets = assetsByLoc.get(cfg.location.trim().toUpperCase()) || [];
    if (locAssets.length === 0) continue;
    const freqValid: 'MENSUAL' | 'QUINCENAL' | 'CORRECTIVO' =
      cfg.frequency === 'QUINCENAL' ? 'QUINCENAL' : cfg.frequency === 'CORRECTIVO' ? 'CORRECTIVO' : 'MENSUAL';
    const visits: Array<{ day: number; tech: string; shift: string }> = [
      { day: cfg.dayV1 || 10, tech: cfg.techV1 || fallbackTech, shift: cfg.shiftV1 || 'MAÑANA' },
    ];
    if (freqValid === 'QUINCENAL') {
      visits.push({
        day: cfg.dayV2 && cfg.dayV2 > 0 ? cfg.dayV2 : Math.min(28, (cfg.dayV1 || 10) + 14),
        tech: cfg.techV2 || cfg.techV1 || fallbackTech,
        shift: cfg.shiftV2 || cfg.shiftV1 || 'TARDE',
      });
    }

    for (const v of visits) {
      const dateIso = resolveAllowedDate(v.day, v.tech);
      const safeTech = v.tech.trim().length >= 2 ? v.tech.trim().slice(0, 100) : 'Técnico Asignado';
      for (const asset of locAssets) {
        const key = `${asset.code.toUpperCase()}|${dateIso}`;
        if (existingKeys.has(key)) continue;
        existingKeys.add(key);
        toCreate.push({
          id: makeSafeId('mnt'),
          data: {
            userId: user.uid,
            companyId,
            assetId: asset.id,
            assetCode: (asset.code || 'MAQ').trim().slice(0, 40),
            assetDescription: (asset.description || asset.code || 'Equipo').trim().slice(0, 160),
            location: (asset.currentLocation || cfg.location || 'Sede').trim().slice(0, 120),
            technicianName: safeTech,
            frequency: freqValid,
            shift: v.shift === 'TARDE' ? 'TARDE' : 'MAÑANA',
            scheduledDate: dateIso,
            status: 'PENDIENTE',
            notes: `Planificado ${yearMonth} (${freqValid})`.slice(0, 300),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          },
        });
      }
    }
  }

  for (let i = 0; i < toCreate.length; i += 400) {
    const chunk = toCreate.slice(i, i + 400);
    const batch = writeBatch(db);
    for (const item of chunk) {
      batch.set(wsDoc(db, workspaceId, 'maintenance_tasks', item.id), item.data);
    }
    await batch.commit();
  }
  return toCreate.length;
}

// ---------- OPERATIONS LEADER MONTHLY CLEANING SCHEDULE BATCH ----------
export async function clearCleaningSchedulesForMonth(
  db: Firestore,
  workspaceId: string,
  schedules: CleaningScheduleItem[],
  companyId: string,
  yearMonth: string
): Promise<number> {
  const targets = schedules.filter(
    (s) => s.companyId === companyId && (s.scheduledVisitDate || '').startsWith(`${yearMonth}-`)
  );
  if (targets.length === 0) return 0;
  const batch = writeBatch(db);
  for (const s of targets) {
    batch.delete(wsDoc(db, workspaceId, 'cleaning_schedules', s.id));
  }
  await batch.commit();
  return targets.length;
}

export async function generateLeaderMonthlyCleaningBatch(
  db: Firestore,
  workspaceId: string,
  user: User,
  company: Company,
  input: {
    yearMonth: string;
    leaderName: string;
    selectedClients: ClientSite[];
    activities: string[];
    selectedWeekdays: number[];
    frequency: CleaningScheduleItem['frequency'];
    visitsPerWeek: number;
    visitsPerMonth: number;
    includeAdminDays: boolean;
    adminWeekdays: number[];
    transportMode: 'TRANSPORTE_PUBLICO' | 'CHOFER_ASIGNADO';
    driverName: string;
    workWeekends: boolean;
    shiftStart?: string;
    shiftEnd?: string;
  }
): Promise<number> {
  const [yStr, mStr] = input.yearMonth.split('-');
  const year = Number(yStr) || new Date().getFullYear();
  const monthIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
  const daysInMonth = new Date(year, monthIdx + 1, 0).getDate();
  const allowedWeekdays = input.selectedWeekdays.length ? input.selectedWeekdays : [1, 2, 3, 4, 5];
  const adminDays = input.adminWeekdays.length ? input.adminWeekdays : [5];
  const fieldActivities = input.activities.filter((a) => a !== 'ADMINISTRATIVO');
  const activeField = fieldActivities.length ? fieldActivities : ['INSPECCION'];
  const dayNames: Record<number, string> = { 1: 'Lunes', 2: 'Martes', 3: 'Miércoles', 4: 'Jueves', 5: 'Viernes', 6: 'Sábado', 7: 'Domingo' };

  const targetMonthly =
    input.frequency === 'DIARIA'
      ? daysInMonth
      : input.frequency === 'INTERDIARIA'
      ? Math.ceil(daysInMonth / 2)
      : input.frequency === 'SEMANAL'
      ? Math.max(1, input.visitsPerWeek) * 4
      : input.frequency === 'QUINCENAL'
      ? 2
      : Math.max(1, input.visitsPerMonth);

  const clientCountMap = new Map<string, number>();
  const clientWeekMap = new Map<string, number>();
  let actIdx = 0;
  const batch = writeBatch(db);
  let created = 0;

  for (let day = 1; day <= daysInMonth; day++) {
    const jsDate = new Date(year, monthIdx, day);
    const jsDow = jsDate.getDay();
    const isoDow = jsDow === 0 ? 7 : jsDow;
    if (!input.workWeekends && (isoDow === 6 || isoDow === 7)) continue;
    const dateIso = `${input.yearMonth}-${String(day).padStart(2, '0')}`;
    const weekNum = Math.ceil((day + new Date(year, monthIdx, 1).getDay()) / 7);

    if (input.includeAdminDays && adminDays.includes(isoDow)) {
      batch.set(wsDoc(db, workspaceId, 'cleaning_schedules', makeSafeId('cln')), {
        userId: user.uid,
        companyId: company.id,
        clientId: company.id,
        clientName: `OFICINA PRINCIPAL (${company.shortName})`,
        leaderName: input.leaderName,
        areaName: 'Administración / Documentación',
        taskDescription: 'Gestión administrativa, reportes operativos, recaudos y actas',
        activityType: 'ADMINISTRATIVO',
        frequency: input.frequency,
        dayOfWeek: dayNames[isoDow] || 'Lunes',
        selectedWeekdays: adminDays,
        shift: `${input.shiftStart || '07:00'} - ${input.shiftEnd || '16:00'}`,
        assignedOperatorNames: input.leaderName,
        coverageStatus: 'ASIGNADO',
        workWeekends: input.workWeekends,
        leaderVisitMode: input.transportMode,
        leaderDriverName: input.transportMode === 'CHOFER_ASIGNADO' ? input.driverName : '',
        scheduledVisitDate: dateIso,
        scheduledTimeRange: '07:30 - 10:00',
        status: 'PENDIENTE',
        notes: 'Bloque administrativo en sede',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      created++;
    }

    if (!allowedWeekdays.includes(isoDow)) continue;
    if (input.frequency === 'INTERDIARIA' && day % 2 === 0) continue;

    for (const site of input.selectedClients) {
      if (site.isInterdiario && day % 2 === 0) continue;
      const soFar = clientCountMap.get(site.id) || 0;
      if (soFar >= targetMonthly) continue;
      const wKey = `${site.id}_${weekNum}`;
      const wSoFar = clientWeekMap.get(wKey) || 0;
      if (input.frequency === 'SEMANAL' && wSoFar >= Math.max(1, input.visitsPerWeek)) continue;
      if (input.frequency === 'QUINCENAL') {
        if (soFar === 0 && day > 14) continue;
        if (soFar === 1 && day < 15) continue;
      }

      const activity = activeField[actIdx % activeField.length];
      actIdx++;
      const totalStaff = (site.operatorCount || 0) + (site.utilityCount || 0) + (site.vacationerCount || 0);

      batch.set(wsDoc(db, workspaceId, 'cleaning_schedules', makeSafeId('cln')), {
        userId: user.uid,
        companyId: company.id,
        clientId: site.id,
        clientName: site.name,
        leaderName: input.leaderName,
        areaName: `${activity} · ${site.workDaysPattern || 'Lun-Vie'}`,
        taskDescription:
          activity === 'ENTREGA_PRODUCTOS'
            ? `Entrega y verificación de insumos / dotación en ${site.name}`
            : activity === 'SEGUIMIENTO'
            ? `Seguimiento operativo, incidencias y control de personal en ${site.name}`
            : `Inspección de calidad, asistencia y checklist de servicio (${site.name})`,
        activityType: activity,
        frequency: input.frequency,
        dayOfWeek: dayNames[isoDow] || 'Lunes',
        selectedWeekdays: allowedWeekdays,
        weeklyFrequencyCount: input.visitsPerWeek,
        monthlyFrequencyCount: targetMonthly,
        shift: `${site.workStartTime || '07:00'} - ${site.workEndTime || '16:00'}`,
        assignedOperatorNames: totalStaff > 0 ? `${totalStaff} emp.` : 'Cuadrilla asignada',
        coverageStatus: 'ASIGNADO',
        workWeekends: input.workWeekends,
        leaderVisitMode: input.transportMode,
        leaderDriverName: input.transportMode === 'CHOFER_ASIGNADO' ? input.driverName : '',
        scheduledVisitDate: dateIso,
        scheduledTimeRange: `${site.workStartTime || '08:00'} - ${site.workEndTime || '10:00'}`,
        estimatedTransitMinutes: input.transportMode === 'TRANSPORTE_PUBLICO' ? 30 : 20,
        status: 'PENDIENTE',
        notes: `Planificado desde Generador de Líder (${input.frequency})`,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });

      clientCountMap.set(site.id, soFar + 1);
      clientWeekMap.set(wKey, wSoFar + 1);
      created++;
    }
  }

  if (created > 0) {
    await batch.commit();
  }
  return created;
}

// ---------- APK PARITY EXTENSIONS (AUTH, SPECIAL SERVICES, PURCHASES, FINANCE, MARKET, HR) ----------

/**
 * Verifies a collaborator's assigned `@username` + SHA-256 password against
 * `workspaces/{workspaceId}/member_credentials/{uid}` (1:1 mirror of APK ProjectSelectorScreen).
 */
export async function verifyMemberLoginCredential(
  db: Firestore,
  workspaceId: string,
  memberUid: string,
  rawUsername: string,
  rawPassword: string
): Promise<{ ok: boolean; reason?: string; requiresCredential: boolean }> {
  const snap = await getDoc(doc(db, 'workspaces', workspaceId, 'member_credentials', memberUid));
  if (!snap.exists()) {
    // Legacy member without explicit credential record can enter directly
    return { ok: true, requiresCredential: false };
  }
  const data = snap.data();
  if (data.active === false) {
    return {
      ok: false,
      requiresCredential: true,
      reason: 'Tu credencial de colaborador fue desactivada por Gerencia.',
    };
  }
  const cleanUser = normalizeUsername(rawUsername);
  const expectedUser = normalizeUsername(String(data.username || ''));
  if (!cleanUser || cleanUser !== expectedUser) {
    return {
      ok: false,
      requiresCredential: true,
      reason: 'El @usuario ingresado no coincide con tu credencial asignada.',
    };
  }
  const salt = String(data.passwordSalt || '');
  const storedHash = String(data.passwordHash || '').toLowerCase();
  const computed = (await hashMemberPasswordSha256(salt, rawPassword.trim())).toLowerCase();
  if (computed !== storedHash) {
    return {
      ok: false,
      requiresCredential: true,
      reason: 'Contraseña incorrecta. Verifica con Gerencia si necesitas restablecerla.',
    };
  }
  return { ok: true, requiresCredential: true };
}

export async function checkMemberRequiresCredential(
  db: Firestore,
  workspaceId: string,
  memberUid: string
): Promise<{ requiresCredential: boolean; expectedUsername?: string; active?: boolean }> {
  try {
    const snap = await getDoc(doc(db, 'workspaces', workspaceId, 'member_credentials', memberUid));
    if (!snap.exists()) return { requiresCredential: false };
    const data = snap.data();
    return {
      requiresCredential: true,
      expectedUsername: String(data.username || ''),
      active: data.active !== false,
    };
  } catch {
    return { requiresCredential: false };
  }
}

export async function resetWorkspacePinAsOwner(
  db: Firestore,
  workspaceId: string,
  user: User,
  newPin: string
): Promise<void> {
  await setWorkspaceAdminPin(db, workspaceId, user, newPin);
}

/**
 * Closes a Special Service with line-by-line return/consumption reconciliation
 * back into Principal or Returnable stock + Kardex entries (1:1 APK SpecialServicesTab).
 */
export async function closeSpecialServiceWithReconciliation(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  service: SpecialService,
  products: Product[],
  returnables: SpecialServiceInventoryItem[],
  lines: Array<{
    productId: string;
    sku: string;
    description: string;
    deliveredQty: number;
    returnedQty: number;
    destination: 'PRINCIPAL' | 'RETORNABLE';
  }>,
  notes: string
): Promise<void> {
  const actor = (user.displayName || user.email || 'Operaciones').slice(0, 100);
  const batch = writeBatch(db);
  const trimmedNotes = notes.trim();
  const mergedServiceNotes = [service.notes || '', trimmedNotes ? `[Cierre ${todayIso()}] ${trimmedNotes}` : '']
    .filter(Boolean)
    .join(' · ')
    .slice(0, 400);
  batch.update(wsDoc(db, workspaceId, 'special_services', service.id), {
    status: 'COMPLETADO',
    returnClosed: true,
    missingObservation: trimmedNotes.slice(0, 300),
    notes: mergedServiceNotes,
    updatedAt: serverTimestamp(),
  });

  for (const line of lines) {
    if (line.returnedQty <= 0) continue;
    if (line.destination === 'RETORNABLE') {
      const ret = returnables.find((r) => r.id === line.productId || r.code === line.sku);
      if (ret) {
        const nextAvail = Math.min(ret.totalQuantity, Number((ret.availableQuantity + line.returnedQty).toFixed(2)));
        batch.update(wsDoc(db, workspaceId, 'special_service_inventory', ret.id), {
          availableQuantity: nextAvail,
          conditionStatus: nextAvail < ret.totalQuantity ? 'EN_SERVICIO' : 'DISPONIBLE',
          updatedAt: serverTimestamp(),
        });
        batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
          userId: user.uid,
          companyId: service.companyId,
          productId: ret.id,
          productSku: ret.code,
          productName: `[RETORNABLE] ${ret.name}`,
          movementType: 'RETORNO',
          documentRef: service.serviceCode,
          quantity: line.returnedQty,
          unitCostUsd: ret.unitValueUsd || 0,
          resultingStock: nextAvail,
          notes: `Cierre Servicio Especial ${service.serviceCode} (Retornó ${line.returnedQty}/${line.deliveredQty})`,
          actorName: actor,
          createdAt: serverTimestamp(),
        });
      }
    } else {
      const prod = products.find((p) => p.id === line.productId || p.sku === line.sku);
      if (prod) {
        const nextStock = Number((prod.currentStock + line.returnedQty).toFixed(2));
        batch.update(wsDoc(db, workspaceId, 'products', prod.id), {
          currentStock: nextStock,
          updatedAt: serverTimestamp(),
        });
        batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
          userId: user.uid,
          companyId: service.companyId,
          productId: prod.id,
          productSku: prod.sku,
          productName: prod.description,
          movementType: 'RETORNO',
          documentRef: service.serviceCode,
          quantity: line.returnedQty,
          unitCostUsd: prod.averageCostUsd,
          resultingStock: nextStock,
          notes: `Cierre Servicio Especial ${service.serviceCode} (Retornó ${line.returnedQty}/${line.deliveredQty})`,
          actorName: actor,
          createdAt: serverTimestamp(),
        });
      }
    }
  }

  await batch.commit();
  await logAudit(
    db,
    workspaceId,
    user,
    service.companyId,
    role,
    'NOTES',
    'CIERRE_SERVICIO_ESPECIAL',
    service.serviceCode,
    `Servicio culminado y conciliado (${lines.length} líneas). ${notes.trim()}`
  );
}

export async function updatePurchaseRequestPaymentRefund(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: PurchaseRequest,
  payload: {
    paymentMethod: string;
    paymentBank: string;
    paymentReference: string;
    paymentDate: string;
    paidAmountUsd: number;
    refundUsd: number;
    refundRef: string;
    refundReason: string;
  }
): Promise<void> {
  const refundAmount = Math.max(0, Number(payload.refundUsd) || 0);
  await updateDoc(
    wsDoc(db, workspaceId, 'purchase_requests', req.id),
    stripUndefinedDeep({
      paymentMethod: payload.paymentMethod.trim().slice(0, 40),
      paymentBank: payload.paymentBank.trim().slice(0, 80),
      paymentReference: payload.paymentReference.trim().slice(0, 120),
      paymentDate: (payload.paymentDate || todayIso()).slice(0, 30),
      paidAmountUsd: Math.max(0, Number(payload.paidAmountUsd) || 0),
      refundAmountUsd: refundAmount,
      refundReference: payload.refundRef.trim().slice(0, 120),
      refundReason: payload.refundReason.trim().slice(0, 240),
      ...(refundAmount > 0 ? { refundDate: todayIso() } : {}),
      updatedAt: serverTimestamp(),
    })
  );
  await logAudit(
    db,
    workspaceId,
    user,
    req.companyId,
    role,
    'PURCHASES',
    'PAGO_REINTEGRO_OC',
    req.requestCode,
    `Pago $${payload.paidAmountUsd.toFixed(2)} (${payload.paymentMethod}) · Reintegro $${payload.refundUsd.toFixed(2)}`
  );
}

export async function updatePurchaseRequestGerencia(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  req: PurchaseRequest,
  patch: {
    title: string;
    supplierId: string;
    supplierName: string;
    urgency: PurchaseRequest['urgency'];
    justification: string;
    items: DocumentLineItem[];
  }
): Promise<void> {
  const subtotalUsd = Number(patch.items.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0).toFixed(2));
  const ivaUsd = Number(
    patch.items.reduce((s, i) => s + i.quantity * i.unitCostUsd * ((i.ivaPercent ?? 16) / 100), 0).toFixed(2)
  );
  const withholdingUsd = company.withholdingAgent
    ? Number((ivaUsd * (company.withholdingPercent / 100)).toFixed(2))
    : 0;
  const totalUsd = Number((subtotalUsd + ivaUsd - withholdingUsd).toFixed(2));
  await updateDoc(wsDoc(db, workspaceId, 'purchase_requests', req.id), {
    title: patch.title.trim(),
    supplierId: patch.supplierId,
    supplierName: patch.supplierName,
    urgency: patch.urgency,
    justification: patch.justification.trim(),
    items: patch.items,
    subtotalUsd,
    ivaUsd,
    withholdingUsd,
    totalUsd,
    updatedAt: serverTimestamp(),
  });
  await logAudit(
    db,
    workspaceId,
    user,
    req.companyId,
    role,
    'PURCHASES',
    'EDITAR_OC_GERENCIA',
    req.requestCode,
    `OC editada por Gerencia · Nuevo total $${totalUsd.toFixed(2)}`
  );
}

export async function sendPurchaseRequestToMarket(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  req: PurchaseRequest,
  vendor: MarketVendor
): Promise<string> {
  const atomic = await getNextAtomicCorrelativeCloud(workspaceId, 'MARKET_ORDER', 'ORD');
  const orderCode = atomic?.code || `MKT-${String(Date.now()).slice(-6)}`;
  const orderId = makeSafeId('mord');
  const freight = vendor.logisticsMode === 'FLETE_FIJO' ? vendor.fixedFreightUsd : 0;
  const total = Number((req.subtotalUsd + req.ivaUsd + freight).toFixed(2));
  const batch = writeBatch(db);
  batch.set(doc(db, 'market_orders', orderId), {
    orderCode,
    buyerWorkspaceId: workspaceId,
    buyerName: company.name,
    buyerRif: company.rif,
    buyerPurchaseRequestId: req.id,
    vendorId: vendor.id,
    vendorOwnerUid: vendor.ownerUid,
    vendorName: vendor.companyName,
    items: req.items.map((it) => ({
      sku: it.sku,
      description: it.description,
      uom: it.uom,
      quantity: it.quantity,
      unitPriceUsd: it.unitCostUsd,
    })),
    subtotalUsd: req.subtotalUsd,
    ivaUsd: req.ivaUsd,
    freightUsd: freight,
    totalUsd: total,
    deliveryAddress: company.fiscalAddress,
    deliveryMapsUrl: company.mapsUrl || '',
    paymentTerms: vendor.paymentTerms || 'CONTADO',
    status: 'ENVIADA',
    vendorInvoiceNumber: '',
    vendorControlNumber: '',
    notes: `Generada desde Orden de Compra ${req.requestCode}`.slice(0, 400),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, req.companyId, role, 'PURCHASES', 'ENVIAR_OC_MARKET', req.requestCode, `Enviada a Kálpe Market (${orderCode}) -> ${vendor.companyName}`);
  return orderCode;
}

export async function registerVendorInvoiceRefund(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: VendorInvoice,
  refundUsd: number,
  refundRef: string,
  refundReason: string
): Promise<void> {
  const safeRefund = Math.max(0, Number(((inv.refundUsd || 0) + refundUsd).toFixed(2)));
  const noteSuffix = `Reintegro -$${refundUsd.toFixed(2)} (${refundRef.trim() || 'S/R'}): ${refundReason.trim()}`;
  const mergedNotes = [inv.notes || '', noteSuffix].filter(Boolean).join(' · ').slice(0, 300);
  await updateDoc(wsDoc(db, workspaceId, 'vendor_invoices', inv.id), {
    refundUsd: safeRefund,
    refundRef: refundRef.trim().slice(0, 120),
    refundReason: refundReason.trim().slice(0, 240),
    notes: mergedNotes,
    updatedAt: serverTimestamp(),
  });
  await logAudit(
    db,
    workspaceId,
    user,
    inv.companyId,
    role,
    'FINANCE',
    'REINTEGRO_CXP',
    inv.invoiceNumber,
    `Nota de Crédito / Reintegro -$${refundUsd.toFixed(2)} (Ref: ${refundRef || 'N/A'}): ${refundReason}`
  );
}

export async function fetchMarketRfqQuotes(
  db: Firestore,
  rfqId: string
): Promise<MarketRfqQuote[]> {
  const snap = await getDocs(collection(db, 'market_rfqs', rfqId, 'quotes'));
  return snap.docs.map((d) => ({
    id: d.id,
    ...(d.data() as Omit<MarketRfqQuote, 'id'>),
  }));
}

export async function awardMarketRfqQuote(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  company: Company,
  rfq: MarketRfq,
  quote: MarketRfqQuote
): Promise<{ orderCode: string; ocCode: string }> {
  const atomicOrd = await getNextAtomicCorrelativeCloud(workspaceId, 'MARKET_ORDER', 'ORD');
  const orderCode = atomicOrd?.code || `MKT-${String(Date.now()).slice(-6)}`;
  const atomicOc = await getNextAtomicCorrelativeCloud(
    workspaceId,
    'PURCHASE_REQUEST',
    company.prefixOc || 'OC'
  );
  const ocCode =
    atomicOc?.code || `${company.prefixOc || 'OC'}-${String(company.nextOcNumber || 1).padStart(5, '0')}`;

  const orderId = makeSafeId('mord');
  const ocId = makeSafeId('oc');
  const withholdingUsd = company.withholdingAgent
    ? Number((quote.ivaUsd * (company.withholdingPercent / 100)).toFixed(2))
    : 0;

  const batch = writeBatch(db);
  batch.update(doc(db, 'market_rfqs', rfq.id), {
    status: 'ADJUDICADA',
    awardedVendorId: quote.vendorId,
    updatedAt: serverTimestamp(),
  });
  batch.update(doc(db, 'market_rfqs', rfq.id, 'quotes', quote.id), {
    status: 'SELECCIONADA',
    updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'market_orders', orderId), {
    orderCode,
    buyerWorkspaceId: workspaceId,
    buyerName: company.name.slice(0, 120),
    buyerRif: (company.rif || '').slice(0, 30),
    buyerPurchaseRequestId: ocId,
    vendorId: quote.vendorId,
    vendorOwnerUid: quote.vendorOwnerUid || '',
    vendorName: quote.vendorName.slice(0, 120),
    sourceRfqId: rfq.id,
    items: quote.items,
    subtotalUsd: Math.max(0, Number(quote.subtotalUsd || 0)),
    ivaUsd: Math.max(0, Number(quote.ivaUsd || 0)),
    freightUsd: Math.max(0, Number(quote.freightUsd || 0)),
    totalUsd: Math.max(0, Number(quote.totalUsd || 0)),
    deliveryAddress: (company.fiscalAddress || '').slice(0, 250),
    deliveryMapsUrl: (company.mapsUrl || '').slice(0, 350),
    paymentTerms: (quote.paymentTerms || 'CONTADO').slice(0, 60),
    status: 'ENVIADA',
    vendorInvoiceNumber: '',
    vendorControlNumber: '',
    notes: `Adjudicada desde licitación ${rfq.rfqCode || rfq.id}`.slice(0, 400),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.set(wsDoc(db, workspaceId, 'purchase_requests', ocId), {
    userId: user.uid,
    companyId: company.id,
    requestCode: ocCode,
    title: `Adjudicación RFQ ${rfq.rfqCode || ''} — ${rfq.title || ''}`.trim().slice(0, 140),
    requesterName: (user.displayName || user.email || 'Compras').slice(0, 100),
    supplierId: quote.vendorId,
    supplierName: quote.vendorName.slice(0, 120),
    urgency: 'ALTA',
    status: role === 'GERENCIA' ? 'APROBADA' : 'PENDIENTE',
    justification: `Adjudicada en Kálpe Market B2B (${orderCode}) · Entrega ${quote.deliveryDays} días`.slice(0, 400),
    items: quote.items.map((it) => ({
      productId: '',
      sku: it.sku,
      description: it.description,
      uom: it.uom,
      quantity: it.quantity,
      unitCostUsd: it.unitPriceUsd,
      ivaPercent: it.includesIva ? 0 : 16,
    })),
    subtotalUsd: Math.max(0, Number(quote.subtotalUsd || 0)),
    ivaUsd: Math.max(0, Number(quote.ivaUsd || 0)),
    withholdingUsd,
    totalUsd: Math.max(0, Number((quote.totalUsd - withholdingUsd).toFixed(2))),
    aiRecommendation: '',
    aiRecommendedSupplier: '',
    aiDecisionScore: 0,
    approverNotes: `Adjudicación Market (${orderCode})`.slice(0, 300),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'companies', company.id), {
    nextOcNumber: Math.max((company.nextOcNumber || 1) + 1, (atomicOc?.seq || 0) + 1),
    updatedAt: serverTimestamp(),
  });

  await batch.commit();
  await logAudit(
    db,
    workspaceId,
    user,
    company.id,
    role,
    'PURCHASES',
    'ADJUDICAR_RFQ',
    rfq.rfqCode || rfq.id,
    `Adjudicada a ${quote.vendorName} por $${quote.totalUsd.toFixed(2)} -> ${orderCode} / ${ocCode}`
  );
  return { orderCode, ocCode };
}

export async function syncMarketVendorPricesToErp(
  db: Firestore,
  workspaceId: string,
  user: User,
  vendor: MarketVendor,
  listings: MarketListing[],
  connection: MarketConnection | undefined,
  existingSuppliers: Supplier[],
  existingPrices: SupplierPriceEntry[]
): Promise<{ supplierName: string; syncedCount: number }> {
  // Ensure local Supplier exists
  const localSupplier = existingSuppliers.find(
    (s) =>
      s.id === connection?.localSupplierId ||
      (s.rif && vendor.rif && s.rif.toUpperCase() === vendor.rif.toUpperCase()) ||
      s.name.toLowerCase() === vendor.companyName.toLowerCase()
  );
  let supplierId = localSupplier?.id || '';
  if (!supplierId) {
    supplierId = makeSafeId('sup');
    const safeRif = (vendor.rif || '').trim().toUpperCase();
    await setDoc(wsDoc(db, workspaceId, 'suppliers', supplierId), {
      userId: user.uid,
      name: vendor.companyName.slice(0, 120),
      rif: (safeRif.length >= 4 ? safeRif : 'J-00000000-0').slice(0, 30),
      paymentTerms: (vendor.paymentTerms || 'CONTADO').slice(0, 50),
      pricesIncludeIva: false,
      minOrderUsd: Math.max(0, Number(vendor.minOrderUsd || 0)),
      logisticsMode: vendor.logisticsMode || 'DELIVERY_GRATIS',
      fixedFreightUsd: Math.max(0, Number(vendor.fixedFreightUsd || 0)),
      corridor: (vendor.coverageZones || []).join(', ').slice(0, 80),
      distanceKm: 0,
      travelMinutes: 0,
      phone: (vendor.phone || '').slice(0, 40),
      emails: Array.isArray(vendor.emails) ? vendor.emails.slice(0, 10) : [],
      address: (vendor.address || '').slice(0, 250),
      mapsUrl: (vendor.mapsUrl || '').slice(0, 350),
      latitude: Number(vendor.latitude || 0),
      longitude: Number(vendor.longitude || 0),
      notes: 'Sincronizado desde Kálpe Market B2B',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    if (connection) {
      await updateDoc(doc(db, 'market_connections', connection.id), {
        localSupplierId: supplierId,
        updatedAt: serverTimestamp(),
      });
    }
  }

  const vendorListings = listings.filter((l) => l.vendorId === vendor.id && l.active !== false && l.publicPriceUsd > 0);
  const vipPct = connection?.status === 'VIP_APROBADO' ? Number(connection.vipDiscountPercent || 0) : 0;
  const customPrices = connection?.customPrices || {};
  let syncedCount = 0;

  const batch = writeBatch(db);
  for (const l of vendorListings) {
    const custom = customPrices[l.sku] ?? customPrices[l.id];
    const finalPrice =
      custom !== undefined && custom > 0
        ? Number(custom.toFixed(4))
        : Number((l.publicPriceUsd * (1 - vipPct / 100)).toFixed(4));
    const existing = existingPrices.find(
      (p) => p.supplierId === supplierId && p.productSku.toUpperCase() === l.sku.toUpperCase()
    );
    const mutableFields = {
      productSku: l.sku.trim().toUpperCase().slice(0, 40),
      productDescription: l.title.trim().slice(0, 160),
      supplierId,
      supplierName: vendor.companyName.trim().slice(0, 120),
      unitPriceUsd: Math.max(0, finalPrice),
      includesIva: Boolean(l.includesIva),
      presentation: (l.uom || 'UND').trim().slice(0, 40),
      notes: (
        custom !== undefined
          ? 'Precio VIP por SKU (Kálpe Market)'
          : vipPct > 0
            ? `Sincronizado Kálpe Market (-${vipPct}% VIP)`
            : 'Sincronizado Kálpe Market B2B'
      ).slice(0, 160),
      updatedAt: serverTimestamp(),
    };
    if (existing?.id) {
      batch.update(wsDoc(db, workspaceId, 'supplier_prices', existing.id), mutableFields);
    } else {
      batch.set(wsDoc(db, workspaceId, 'supplier_prices', makeSafeId('spr')), {
        userId: user.uid,
        ...mutableFields,
        createdAt: serverTimestamp(),
      });
    }
    syncedCount++;
  }
  if (syncedCount > 0) {
    await batch.commit();
  }
  return { supplierName: vendor.companyName, syncedCount };
}

export async function rateMarketOrderByBuyer(
  db: Firestore,
  order: MarketOrder,
  rating: number,
  notes: string
): Promise<void> {
  const orderRef = doc(db, 'market_orders', order.id);
  // Step 1: If order is in dispatch or invoiced, transition status to ENTREGADA first (firestore.rules separates status transition & rating update)
  if (order.status === 'EN_DESPACHO' || order.status === 'FACTURADA') {
    await updateDoc(orderRef, {
      status: 'ENTREGADA',
      updatedAt: serverTimestamp(),
    });
  }
  const mergedNotes = [order.notes || '', notes.trim() ? `Calificación (${rating}/5): ${notes.trim()}` : `Calificación comprador: ${rating}/5`]
    .filter(Boolean)
    .join(' · ')
    .slice(0, 400);
  // Step 2: Persist buyer confirmation & on-time boolean
  await updateDoc(orderRef, {
    buyerConfirmedAt: serverTimestamp(),
    buyerRatingDeliveredOnTime: Math.round(rating) >= 4,
    notes: mergedNotes,
    updatedAt: serverTimestamp(),
  });
}

export async function rateMarketOrderPaymentByVendor(
  db: Firestore,
  order: MarketOrder,
  paymentRating: 'A_TIEMPO' | 'TARDE'
): Promise<void> {
  await updateDoc(doc(db, 'market_orders', order.id), {
    vendorRatingPaidOnTime: paymentRating === 'A_TIEMPO',
    updatedAt: serverTimestamp(),
  });
}

export async function createMultiItemInterCompanyRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  fromCompany: Company,
  toCompany: Company,
  items: Array<{ product: Product; quantity: number }>,
  notes: string
): Promise<number> {
  const validItems = items.filter((it) => it.quantity > 0);
  if (validItems.length === 0) return 0;
  const requesterName = (user.displayName || user.email || 'Almacén').slice(0, 100);
  const requestCode = `ICR-${String(Date.now()).slice(-6)}`;
  await setDoc(wsDoc(db, workspaceId, 'inter_company_requests', makeSafeId('icr')), {
    userId: user.uid,
    requestCode,
    requestingCompanyId: toCompany.id,
    requestingCompanyName: toCompany.name.slice(0, 120),
    sourceCompanyId: fromCompany.id,
    sourceCompanyName: fromCompany.name.slice(0, 120),
    requesterName,
    approverName: '',
    status: 'PENDIENTE',
    items: validItems.map(({ product, quantity }) => ({
      productId: product.id,
      sku: product.sku,
      description: product.description,
      uom: product.uom,
      quantity: Number(quantity),
      unitCostUsd: Number(product.averageCostUsd || 0),
    })),
    linkedDeliveryNoteId: '',
    linkedDeliveryNoteCode: '',
    notes: notes.trim().slice(0, 300),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return validItems.length;
}

export async function createBatchPayrollForSite(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  siteName: string,
  workers: Worker[],
  input: {
    periodLabel: string;
    paymentDate: string;
    bcvRate: number;
    defaultBaseSalaryUsd: number;
    defaultCestaticketUsd: number;
    defaultBonusUsd: number;
    defaultDeductionsUsd?: number;
  }
): Promise<number> {
  const batch = writeBatch(db);
  let created = 0;
  const rate = input.bcvRate > 0 ? input.bcvRate : 45;
  const periodMonth = (input.paymentDate || todayIso()).slice(0, 7);
  for (const w of workers) {
    if (w.status !== 'ACTIVO') continue;
    const baseUsd = Math.max(0, Number((input.defaultBaseSalaryUsd || 0).toFixed(2)));
    const cestaUsd = Math.max(0, Number((input.defaultCestaticketUsd || 0).toFixed(2)));
    const bonusUsd = Math.max(0, Number((input.defaultBonusUsd || 0).toFixed(2)));
    const deductions = Math.max(0, Number((input.defaultDeductionsUsd || 0).toFixed(2)));
    const netUsd = Math.max(0, Number((baseUsd + cestaUsd + bonusUsd - deductions).toFixed(2)));
    batch.set(wsDoc(db, workspaceId, 'payroll_records', makeSafeId('pay')), {
      userId: user.uid,
      companyId,
      workerId: w.id,
      workerCedula: w.cedula,
      workerName: w.fullName,
      role: w.role || 'OPERARIO',
      workCenter: w.workCenter || siteName,
      periodLabel: input.periodLabel.trim(),
      periodMonth,
      baseSalaryUsd: baseUsd,
      cestaticketUsd: cestaUsd,
      nonSalaryBonusesUsd: 0,
      weekendHolidayBonusUsd: 0,
      vacationPayUsd: 0,
      prestacionesUsd: 0,
      liquidationUsd: 0,
      bonusesUsd: bonusUsd,
      deductionsUsd: deductions,
      netPayUsd: netUsd,
      bcvRate: rate,
      settlementReason: 'REGULAR',
      weekendDaysWorked: 0,
      holidaysWorked: 0,
      paymentRef: '',
      status: 'BORRADOR',
      notes: `Lote de nómina generado para ${siteName} (${input.paymentDate || todayIso()})`,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    created++;
  }
  if (created > 0) await batch.commit();
  return created;
}

export async function fetchMyAccessRequestsOnce(
  db: Firestore,
  userUid: string
): Promise<WorkspaceAccessRequest[]> {
  const snap = await getDocs(
    query(collection(db, 'workspace_access_requests'), where('applicantUid', '==', userUid))
  );
  return snap.docs.map((d) => ({
    id: d.id,
    ...(d.data() as Omit<WorkspaceAccessRequest, 'id'>),
  }));
}

// ---------- SERVICE CLEANING PLANS (CRONOGRAMA DE LIMPIEZA POR SERVICIO) ----------
export async function saveServiceCleaningPlan(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyIdOrInput: string | Partial<ServiceCleaningPlan>,
  maybeInput?: Partial<ServiceCleaningPlan>
): Promise<string> {
  const input: Partial<ServiceCleaningPlan> =
    typeof companyIdOrInput === 'string' ? (maybeInput || {}) : companyIdOrInput;
  const companyId =
    typeof companyIdOrInput === 'string' ? companyIdOrInput : (input.companyId || '');
  const id = input.id || makeSafeId('scl');
  const area = (input.areaZone || input.areaName || 'Área General').trim().slice(0, 140);
  const checklist = (input.taskChecklist || input.checklistItems || '').trim().slice(0, 600);
  const operators = (input.assignedOperators || input.assignedWorkerNames || '').trim().slice(0, 240);
  const leader = (input.leaderName || input.assignedLeaderName || user.displayName || 'Líder Operaciones').trim().slice(0, 120);
  const mutable = stripUndefinedDeep({
    clientId: (input.clientId || '').trim().slice(0, 128),
    clientName: (input.clientName || '').trim().slice(0, 140),
    assignedLeaderUid: (input.assignedLeaderUid || '').trim().slice(0, 128),
    assignedLeaderName: leader,
    leaderName: leader,
    areaZone: area,
    areaName: area,
    taskTitle: (input.taskTitle || 'Limpieza de Servicio').trim().slice(0, 180),
    taskChecklist: checklist,
    checklistItems: checklist,
    frequency: (input.frequency || 'DIARIA').trim().slice(0, 30),
    daysOfWeek: (input.daysOfWeek || 'Lun-Vie').trim().slice(0, 80),
    shift: (input.shift || 'MAÑANA').trim().slice(0, 40),
    assignedOperators: operators,
    assignedWorkerNames: operators,
    requiredSupplies: (input.requiredSupplies || '').trim().slice(0, 240),
    status: (input.status || 'PENDIENTE').trim().slice(0, 30),
    lastVerifiedDate: (input.lastVerifiedDate || '').trim().slice(0, 30),
    notes: (input.notes || '').trim().slice(0, 400),
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'service_cleaning_plans', id), mutable);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'service_cleaning_plans', id), {
      userId: user.uid,
      companyId,
      ...mutable,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

export async function deleteServiceCleaningPlan(
  db: Firestore,
  workspaceId: string,
  planId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'service_cleaning_plans', planId));
}

// ---------- LOPCYMAT / INPSASEL SSL RECORDS ----------
export async function saveSslRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyIdOrInput: string | Partial<SslRecord>,
  maybeInput?: Partial<SslRecord>
): Promise<string> {
  const input: Partial<SslRecord> =
    typeof companyIdOrInput === 'string' ? (maybeInput || {}) : companyIdOrInput;
  const companyId =
    typeof companyIdOrInput === 'string' ? companyIdOrInput : (input.companyId || '');
  const id = input.id || makeSafeId('ssl');
  const category = (input.category || input.recordType || 'RIESGO_NOTIFICACION').trim().slice(0, 40);
  const eventDate = (input.eventDate || input.recordDate || todayIso()).trim().slice(0, 30);
  const expiryDate = (input.expiryDate || input.dueDate || '').trim().slice(0, 30);
  const workCenter = (input.workCenter || input.clientName || '').trim().slice(0, 140);
  const done60 = Boolean(input.inpsasel60MinDone ?? input.inpsasel60MinNotified);
  const done24 = Boolean(input.inpsasel24HrDone ?? input.inpsasel24hDeclared);
  const refCode = (input.inpsaselRefCode || input.inpsaselCode || '').trim().slice(0, 60);
  const medResult = (input.medicalResult || input.medicalFitness || '').trim().slice(0, 40);
  const details = (input.details || input.findings || '').trim().slice(0, 800);
  const mutable = stripUndefinedDeep({
    category,
    recordType: category,
    recordCode: (input.recordCode || `SSL-${Date.now().toString().slice(-6)}`).trim().slice(0, 40),
    title: (input.title || 'Registro LOPCYMAT').trim().slice(0, 180),
    workerId: (input.workerId || '').trim().slice(0, 128),
    workerName: (input.workerName || '').trim().slice(0, 140),
    workerCedula: (input.workerCedula || '').trim().slice(0, 40),
    workCenter,
    clientName: workCenter,
    eventDate,
    recordDate: eventDate,
    expiryDate,
    dueDate: expiryDate,
    severity: (input.severity || 'NA').trim().slice(0, 30),
    status: (input.status || 'VIGENTE').trim().slice(0, 30),
    inpsasel60MinDone: done60,
    inpsasel60MinNotified: done60,
    inpsasel24HrDone: done24,
    inpsasel24hDeclared: done24,
    inpsaselRefCode: refCode,
    inpsaselCode: refCode,
    medicalResult: medResult,
    medicalFitness: medResult,
    responsibleName: (input.responsibleName || user.displayName || 'SSL').trim().slice(0, 120),
    details,
    findings: details,
    correctiveActions: (input.correctiveActions || '').trim().slice(0, 600),
    notes: (input.notes || '').trim().slice(0, 600),
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'ssl_records', id), mutable);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'ssl_records', id), {
      userId: user.uid,
      companyId,
      ...mutable,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

export async function deleteSslRecord(
  db: Firestore,
  workspaceId: string,
  recordId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'ssl_records', recordId));
}

// ---------- SALES -> PURCHASES QUOTATION REQUESTS (UNCODED ITEMS) ----------
export async function saveSalesQuoteRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyIdOrInput: string | Partial<SalesQuoteRequest>,
  maybeInput?: Partial<SalesQuoteRequest>
): Promise<{ id: string; requestCode: string }> {
  const input: Partial<SalesQuoteRequest> =
    typeof companyIdOrInput === 'string' ? (maybeInput || {}) : companyIdOrInput;
  const companyId =
    typeof companyIdOrInput === 'string' ? companyIdOrInput : (input.companyId || '');
  const id = input.id || makeSafeId('sqr');
  const requestCode = (input.requestCode || `SCV-${Date.now().toString().slice(-6)}`).trim().slice(0, 40);
  const proposalId = (input.salesOpportunityId || input.linkedProposalId || '').trim().slice(0, 128);
  const proposalCode = (input.salesProposalCode || input.linkedProposalCode || '').trim().slice(0, 50);
  const normalizedItems = (input.items || []).slice(0, 100).map((it, idx) => {
    const tid = (it.tempId || it.id || `item_${idx}_${Date.now()}`).trim();
    const mergedOffers = (it.offers && it.offers.length > 0 ? it.offers : it.supplierOffers || []);
    return {
      tempId: tid,
      id: tid,
      sku: it.sku || 'SIN_CODIFICAR',
      description: (it.description || '').trim().slice(0, 200),
      specs: (it.specs || '').trim().slice(0, 300),
      uom: (it.uom || 'UND').trim().slice(0, 30),
      quantity: Math.max(0.01, Number(it.quantity) || 1),
      uncataloged: it.uncataloged !== false,
      offers: mergedOffers,
      supplierOffers: mergedOffers,
      selectedSupplierId: it.selectedSupplierId || '',
      selectedSupplierName: it.selectedSupplierName || '',
      selectedUnitCostUsd: Number(it.selectedUnitCostUsd || 0),
    };
  });
  const mutable = stripUndefinedDeep({
    requestCode,
    salesOpportunityId: proposalId,
    linkedProposalId: proposalId,
    salesProposalCode: proposalCode,
    linkedProposalCode: proposalCode,
    clientName: (input.clientName || 'Prospecto').trim().slice(0, 140),
    requestedByUid: (input.requestedByUid || user.uid).trim().slice(0, 128),
    requestedByName: (input.requestedByName || user.displayName || user.email || 'Ventas').trim().slice(0, 120),
    requestDate: (input.requestDate || todayIso()).trim().slice(0, 30),
    status: (input.status || 'PENDIENTE_COMPRAS').trim().slice(0, 30),
    items: normalizedItems,
    notes: (input.notes || '').trim().slice(0, 500),
    purchasesNotes: (input.purchasesNotes || '').trim().slice(0, 500),
    respondedByName: (input.respondedByName || '').trim().slice(0, 120),
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'sales_quote_requests', id), mutable);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'sales_quote_requests', id), {
      userId: user.uid,
      companyId,
      ...mutable,
      createdAt: serverTimestamp(),
    });
  }
  return { id, requestCode };
}

export async function deleteSalesQuoteRequest(
  db: Firestore,
  workspaceId: string,
  reqId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, 'sales_quote_requests', reqId));
}



