import type { Company, ErpModuleId, Product, SharedWorkspace } from '../lib/types';

export type KalpeSystemModuleCode =
  | 'CORE_ERP'
  | 'SERVICIOS_EPP'
  | 'MAQUINARIA'
  | 'MULTIALMACEN_FEFO'
  | 'MANUFACTURA_QA'
  | 'DISTRIBUCION_DSD'
  | 'ENVASES_COMODATO'
  | 'POS_HORECA'
  | 'KALPE_MARKET';

export type IndustryProfileCode =
  | 'SERVICIOS_MANTENIMIENTO'
  | 'MANUFACTURA_QUIMICA'
  | 'ALIMENTOS_BEBIDAS'
  | 'DISTRIBUIDORA_DSD'
  | 'COMERCIO_HORECA'
  | 'MULTIGIRO';

export const SYSTEM_MODULE_CATALOG: Array<{
  code: KalpeSystemModuleCode;
  label: string;
  description: string;
}> = [
  {
    code: 'CORE_ERP',
    label: 'ERP Base (Compras, Finanzas, RRHH)',
    description: 'Catálogos, Kardex, Compras, Cuentas por Pagar, Facturación y RRHH',
  },
  {
    code: 'SERVICIOS_EPP',
    label: 'Servicios y EPP (LOPCYMAT)',
    description: 'Control de dotaciones EPP/uniformes, operaciones de campo y limpieza',
  },
  {
    code: 'MAQUINARIA',
    label: 'Maquinarias y Mantenimiento',
    description: 'Flota de equipos, traslados TR/RT y cronograma preventivo/correctivo',
  },
  {
    code: 'MULTIALMACEN_FEFO',
    label: 'Multialmacén, UOM y Lotes FEFO',
    description: 'Múltiples almacenes, conversiones UOM, traslados y caducidad FEFO',
  },
  {
    code: 'MANUFACTURA_QA',
    label: 'Manufactura BOM y Calidad QA',
    description: 'Fórmulas, Órdenes de Producción, costeo real, QA y Recall por lote',
  },
  {
    code: 'DISTRIBUCION_DSD',
    label: 'Distribución y Preventa DSD',
    description: 'Listas de precios, preventa por ruta, cargas de camión y liquidación',
  },
  {
    code: 'ENVASES_COMODATO',
    label: 'Envases Retornables y Comodatos',
    description: 'Kardex de envases por cliente y equipos entregados en comodato',
  },
  {
    code: 'POS_HORECA',
    label: 'POS Mostrador HoReCa / Bimoneda',
    description: 'Caja rápida bimoneda USD/Bs, mesas/KDS, recetas BOM y Cierre Z',
  },
  {
    code: 'KALPE_MARKET',
    label: 'Kálpe Market B2B',
    description: 'Portal de proveedor y compras mayoristas B2B',
  },
];

export const LEGACY_DEFAULT_MODULES: KalpeSystemModuleCode[] = [
  'CORE_ERP',
  'SERVICIOS_EPP',
  'MAQUINARIA',
  'KALPE_MARKET',
];

export const INDUSTRY_PROFILES: Array<{
  code: IndustryProfileCode;
  label: string;
  summary: string;
  defaultModules: KalpeSystemModuleCode[];
}> = [
  {
    code: 'SERVICIOS_MANTENIMIENTO',
    label: 'Servicios y Mantenimiento',
    summary: 'Contratos de limpieza/servicios, EPP LOPCYMAT, flota de maquinarias y ERP completo.',
    defaultModules: ['CORE_ERP', 'SERVICIOS_EPP', 'MAQUINARIA', 'KALPE_MARKET'],
  },
  {
    code: 'MANUFACTURA_QUIMICA',
    label: 'Manufactura Química',
    summary: 'Fórmulas BOM, compatibilidad química, UOMs, control de lotes, MSDS y QA/Recall.',
    defaultModules: ['CORE_ERP', 'MULTIALMACEN_FEFO', 'MANUFACTURA_QA', 'MAQUINARIA', 'KALPE_MARKET'],
  },
  {
    code: 'ALIMENTOS_BEBIDAS',
    label: 'Alimentos y Bebidas',
    summary: 'Trazabilidad FEFO, cadena de frío, producción, preventa DSD y envases retornables.',
    defaultModules: [
      'CORE_ERP',
      'MULTIALMACEN_FEFO',
      'MANUFACTURA_QA',
      'DISTRIBUCION_DSD',
      'ENVASES_COMODATO',
      'KALPE_MARKET',
    ],
  },
  {
    code: 'DISTRIBUIDORA_DSD',
    label: 'Distribuidora DSD',
    summary: 'Listas de precios por canal, rutas de preventa, consolidación en camión y liquidación.',
    defaultModules: [
      'CORE_ERP',
      'MULTIALMACEN_FEFO',
      'DISTRIBUCION_DSD',
      'ENVASES_COMODATO',
      'KALPE_MARKET',
    ],
  },
  {
    code: 'COMERCIO_HORECA',
    label: 'Comercio y HoReCa',
    summary: 'Panaderías, cafeterías, licorerías, bodegones y restaurantes: POS bimoneda, mesas/KDS y Cierre Z.',
    defaultModules: [
      'CORE_ERP',
      'POS_HORECA',
      'MULTIALMACEN_FEFO',
      'MANUFACTURA_QA',
      'ENVASES_COMODATO',
      'KALPE_MARKET',
    ],
  },
  {
    code: 'MULTIGIRO',
    label: 'Multigiro Integral',
    summary: 'Todos los módulos operativos activos simultáneamente (Servicios + Planta + DSD + POS).',
    defaultModules: SYSTEM_MODULE_CATALOG.map((m) => m.code),
  },
];

export function resolveEffectiveProfileCode(
  company?: Company | null,
  workspace?: SharedWorkspace | null
): IndustryProfileCode {
  const raw = (company?.industryProfile || workspace?.industryProfile || '').trim().toUpperCase();
  const match = INDUSTRY_PROFILES.find((p) => p.code === raw);
  return match ? match.code : 'SERVICIOS_MANTENIMIENTO';
}

export function resolveEnabledModules(
  company?: Company | null,
  workspace?: SharedWorkspace | null
): Set<string> {
  const cmpMods = Array.isArray(company?.enabledModules)
    ? company!.enabledModules!.map((m) => m.trim()).filter(Boolean)
    : [];
  if (cmpMods.length > 0) return new Set(cmpMods);

  const wsMods = Array.isArray(workspace?.enabledModules)
    ? workspace!.enabledModules!.map((m) => m.trim()).filter(Boolean)
    : [];
  if (wsMods.length > 0) return new Set(wsMods);

  const rawProfile = (company?.industryProfile || workspace?.industryProfile || '').trim().toUpperCase();
  if (rawProfile) {
    const profile = INDUSTRY_PROFILES.find((p) => p.code === rawProfile);
    if (profile) return new Set(profile.defaultModules);
  }
  return new Set(LEGACY_DEFAULT_MODULES);
}

export function isModuleEnabledByIndustryProfile(
  moduleId: ErpModuleId,
  enabledModules: Set<string>
): boolean {
  switch (moduleId) {
    case 'warehouses_batches':
      return enabledModules.has('MULTIALMACEN_FEFO');
    case 'manufacturing':
      return enabledModules.has('MANUFACTURA_QA');
    case 'distribution_dsd':
      return enabledModules.has('DISTRIBUCION_DSD');
    case 'returnables_assets':
      return enabledModules.has('ENVASES_COMODATO');
    case 'pos_horeca':
      return enabledModules.has('POS_HORECA');
    default:
      return true;
  }
}

// ---------- WAREHOUSES, TRANSFERS & BATCHES (PHASE I1) ----------

export type WarehouseType =
  | 'PLANTA'
  | 'CEDI'
  | 'MATERIA_PRIMA'
  | 'PRODUCTO_TERMINADO'
  | 'CUARENTENA'
  | 'CAMION_MOVIL'
  | 'RETORNO';

export type HazardCompatibility =
  | 'GENERAL'
  | 'ACIDOS'
  | 'ALCALINOS_CLORADOS'
  | 'INFLAMABLES'
  | 'ALIMENTOS';

export const WAREHOUSE_TYPE_LABELS: Record<WarehouseType, string> = {
  PLANTA: 'Planta de Manufactura',
  CEDI: 'CEDI / Almacén Central',
  MATERIA_PRIMA: 'Materia Prima',
  PRODUCTO_TERMINADO: 'Producto Terminado',
  CUARENTENA: 'Cuarentena / QA',
  CAMION_MOVIL: 'Camión / Ruta Móvil',
  RETORNO: 'Almacén de Retornos',
};

export const HAZARD_COMPATIBILITY_LABELS: Record<HazardCompatibility, string> = {
  GENERAL: 'General / Neutro',
  ACIDOS: 'Ácidos / Corrosivos',
  ALCALINOS_CLORADOS: 'Alcalinos / Clorados',
  INFLAMABLES: 'Inflamables / Solventes',
  ALIMENTOS: 'Alimentos / Inocuo',
};

export interface Warehouse {
  id: string;
  userId?: string;
  companyId: string;
  code: string;
  name: string;
  warehouseType: WarehouseType | string;
  hazardCompatibility: HazardCompatibility | string;
  temperatureControl: boolean;
  minTempC?: number | null;
  maxTempC?: number | null;
  latitude?: number;
  longitude?: number;
  vehicleAssetId?: string;
  address?: string;
  active: boolean;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface WarehouseTransferItem {
  productId: string;
  productSku: string;
  productName: string;
  batchId: string;
  batchCode: string;
  uom: string;
  quantity: number;
  baseQuantity: number;
  unitCostUsd: number;
}

export interface WarehouseTransfer {
  id: string;
  companyId: string;
  transferCode: string;
  fromWarehouseId: string;
  fromWarehouseName: string;
  toWarehouseId: string;
  toWarehouseName: string;
  status: 'EN_TRANSITO' | 'RECIBIDO' | 'CANCELADO' | string;
  items: WarehouseTransferItem[];
  actorName: string;
  notes?: string;
  transferDate: string;
  receivedAt?: string;
  receivedByName?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export type BatchSourceType = 'COMPRA' | 'PRODUCCION' | 'AJUSTE';
export type BatchQaStatus = 'CUARENTENA' | 'APROBADO' | 'RECHAZADO' | 'VENCIDO';
export type BatchExpirySemaphore = 'VENCIDO' | 'CRITICO_30D' | 'PREVENTIVO_90D' | 'VIGENTE';

export interface InventoryBatch {
  id: string;
  userId?: string;
  companyId: string;
  productId: string;
  productSku: string;
  productName: string;
  warehouseId: string;
  warehouseName: string;
  batchCode: string;
  supplierBatchCode?: string;
  sourceType: BatchSourceType | string;
  sourceDocRef?: string;
  manufactureDate?: string;
  expirationDate?: string;
  initialQty: number;
  availableQty: number;
  reservedQty?: number;
  unitCostUsd: number;
  qaStatus: BatchQaStatus | string;
  coaUrl?: string;
  storageTempC?: number | null;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

// ---------- BOM FORMULAS, PRODUCTION ORDERS & QA (PHASE I2) ----------

export interface BomIngredient {
  productId: string;
  productSku: string;
  productName: string;
  quantity: number;
  uom: string;
  baseQuantity: number;
  scrapAllowancePercent: number;
}

export interface BomFormula {
  id: string;
  userId?: string;
  companyId: string;
  bomCode: string;
  version: number;
  outputProductId: string;
  outputSku: string;
  outputName: string;
  outputQty: number;
  outputUom: string;
  expectedYieldPercent: number;
  estimatedLaborCostUsd: number;
  estimatedOverheadCostUsd: number;
  ingredients: BomIngredient[];
  processSteps?: string[];
  safetyPpeNotes?: string;
  active: boolean;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export type ProductionOrderStatus =
  | 'PLANIFICADA'
  | 'EN_PROCESO'
  | 'EN_CUARENTENA_QA'
  | 'COMPLETADA'
  | 'CANCELADA';

export interface ProductionConsumedBatch {
  ingredientProductId: string;
  ingredientSku: string;
  ingredientName: string;
  batchId: string;
  batchCode: string;
  warehouseId: string;
  consumedBaseQty: number;
  unitCostUsd: number;
  totalCostUsd: number;
}

export interface ProductionOrder {
  id: string;
  userId?: string;
  companyId: string;
  orderCode: string;
  bomId: string;
  bomVersion: number;
  outputProductId: string;
  outputSku: string;
  outputName: string;
  sourceWarehouseId: string;
  targetWarehouseId: string;
  plannedQty: number;
  actualProducedQty: number;
  scrapQty: number;
  deviationReason?: string;
  outputBatchId?: string;
  batchCode?: string;
  expirationDate?: string;
  status: ProductionOrderStatus | string;
  consumedBatches?: ProductionConsumedBatch[];
  totalMaterialCostUsd: number;
  laborCostUsd: number;
  overheadCostUsd: number;
  actualUnitCostUsd: number;
  plannedDate?: string;
  startedAt?: string;
  completedAt?: string;
  assignedOperatorName?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface QaParameterMeasurement {
  parameterName: string;
  expectedSpec: string;
  measuredValue: string;
  passed: boolean;
}

export interface QaInspection {
  id: string;
  userId?: string;
  companyId: string;
  inspectionCode: string;
  batchId: string;
  batchCode: string;
  productId: string;
  productSku: string;
  productName: string;
  productionOrderId?: string;
  productionOrderCode?: string;
  inspectorName: string;
  inspectionDate: string;
  parameters: QaParameterMeasurement[];
  decision: 'APROBADO' | 'RETENIDO' | 'RECHAZADO' | string;
  coaDocumentUrl?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

// ---------- PURE CALCULATION HELPERS (1:1 WITH ANDROID) ----------

export function getUomFactorToBase(uom: string, product: Product): number {
  const clean = (uom || '').trim().toUpperCase();
  const base = (product.baseUom || product.uom || 'UND').trim().toUpperCase();
  if (!clean || clean === base) return 1;
  if (product.purchaseUom && clean === product.purchaseUom.trim().toUpperCase()) {
    return Math.max(0.0001, Number(product.purchaseToBaseFactor || 1));
  }
  if (product.salesUom && clean === product.salesUom.trim().toUpperCase()) {
    return Math.max(0.0001, Number(product.salesToBaseFactor || 1));
  }
  if ((clean === 'KG' && base === 'G') || (clean === 'L' && base === 'ML')) return 1000;
  if ((clean === 'G' && base === 'KG') || (clean === 'ML' && base === 'L')) return 0.001;
  return 1;
}

export const factorToBase = getUomFactorToBase;

export function convertToBaseQty(qty: number, uom: string, product: Product): number {
  return Math.max(0, qty) * getUomFactorToBase(uom, product);
}

export function convertFromBaseQty(baseQty: number, targetUom: string, product: Product): number {
  const factor = getUomFactorToBase(targetUom, product);
  return factor > 0 ? Math.max(0, baseQty) / factor : Math.max(0, baseQty);
}

export function evaluateBatchSemaphore(
  expirationDate: string | undefined,
  todayIso: string
): BatchExpirySemaphore {
  const exp = (expirationDate || '').trim().slice(0, 10);
  if (exp.length < 10 || todayIso.length < 10) return 'VIGENTE';
  const expMs = Date.parse(`${exp}T00:00:00Z`);
  const todMs = Date.parse(`${todayIso.slice(0, 10)}T00:00:00Z`);
  if (!Number.isFinite(expMs) || !Number.isFinite(todMs)) return 'VIGENTE';
  const days = Math.floor((expMs - todMs) / 86_400_000);
  if (days < 0) return 'VENCIDO';
  if (days <= 30) return 'CRITICO_30D';
  if (days <= 90) return 'PREVENTIVO_90D';
  return 'VIGENTE';
}

export function isBatchDispatchable(batch: InventoryBatch, todayIso: string): boolean {
  const qa = (batch.qaStatus || 'APROBADO').toUpperCase();
  const exp = (batch.expirationDate || '').trim().slice(0, 10);
  return qa === 'APROBADO' && Number(batch.availableQty || 0) > 0 && (!exp || exp >= todayIso);
}

export function sortBatchesFefo(
  batches: InventoryBatch[],
  productId: string,
  warehouseId?: string,
  todayIso: string = new Date().toISOString().slice(0, 10)
): InventoryBatch[] {
  return batches
    .filter(
      (b) =>
        b.productId === productId &&
        (!warehouseId || b.warehouseId === warehouseId) &&
        isBatchDispatchable(b, todayIso)
    )
    .sort((a, b) => {
      const expA = (a.expirationDate || '').trim() || '9999-12-31';
      const expB = (b.expirationDate || '').trim() || '9999-12-31';
      if (expA !== expB) return expA.localeCompare(expB);
      return (a.batchCode || '').localeCompare(b.batchCode || '');
    });
}

export function allocateBatchesFefo(
  batches: InventoryBatch[],
  productId: string,
  requiredBaseQty: number,
  warehouseId?: string,
  todayIso: string = new Date().toISOString().slice(0, 10)
): {
  allocations: Array<{ batch: InventoryBatch; takeBaseQty: number }>;
  missingBaseQty: number;
  fulfilled: boolean;
} {
  let remaining = Math.max(0, requiredBaseQty);
  if (remaining <= 0.0001) return { allocations: [], missingBaseQty: 0, fulfilled: true };
  const sorted = sortBatchesFefo(batches, productId, warehouseId, todayIso);
  const allocations: Array<{ batch: InventoryBatch; takeBaseQty: number }> = [];
  for (const batch of sorted) {
    if (remaining <= 0.0001) break;
    const take = Math.min(Number(batch.availableQty || 0), remaining);
    if (take > 0.0001) {
      allocations.push({ batch, takeBaseQty: take });
      remaining -= take;
    }
  }
  return {
    allocations,
    missingBaseQty: remaining > 0.0001 ? remaining : 0,
    fulfilled: remaining <= 0.0001,
  };
}

export function detectChemicalIncompatibilities(
  ingredients: BomIngredient[],
  productsById: Record<string, Product>
): string[] {
  const classes = new Set(
    ingredients
      .map((i) => (productsById[i.productId]?.hazardClass || '').trim().toUpperCase())
      .filter(Boolean)
  );
  const warnings: string[] = [];
  if (classes.has('ACIDOS') && classes.has('ALCALINOS_CLORADOS')) {
    warnings.push(
      'INCOMPATIBILIDAD QUÍMICA CRÍTICA: Mezcla de ÁCIDOS con ALCALINOS/CLORADOS (riesgo de liberación de gas cloro tóxico).'
    );
  }
  if (classes.has('INFLAMABLES') && (classes.has('ACIDOS') || classes.has('OXIDANTES'))) {
    warnings.push(
      'ADVERTENCIA DE SEGURIDAD: Presencia de INFLAMABLES junto a reactivos corrosivos/oxidantes.'
    );
  }
  return warnings;
}

export function calculateBomTheoreticalCost(
  bom: BomFormula,
  productsById: Record<string, Product>
): number {
  const matCost = (bom.ingredients || []).reduce((acc, ing) => {
    const prod = productsById[ing.productId];
    const unitCost = Number(prod?.averageCostUsd || 0);
    const baseQty =
      Number(ing.baseQuantity || 0) > 0
        ? Number(ing.baseQuantity)
        : prod
          ? convertToBaseQty(Number(ing.quantity || 0), ing.uom, prod)
          : Number(ing.quantity || 0);
    const scrapMult = 1 + Math.max(0, Number(ing.scrapAllowancePercent || 0)) / 100;
    return acc + baseQty * scrapMult * unitCost;
  }, 0);
  return (
    matCost +
    Math.max(0, Number(bom.estimatedLaborCostUsd || 0)) +
    Math.max(0, Number(bom.estimatedOverheadCostUsd || 0))
  );
}

export function requiresScrapDeviationReason(
  plannedQty: number,
  actualProducedQty: number,
  expectedYieldPercent: number
): boolean {
  if (plannedQty <= 0) return false;
  const safeYield = Math.max(1, Math.min(100, expectedYieldPercent || 100));
  const expectedMin = plannedQty * (safeYield / 100);
  return Math.abs(actualProducedQty - expectedMin) > plannedQty * 0.02 && actualProducedQty < expectedMin;
}
