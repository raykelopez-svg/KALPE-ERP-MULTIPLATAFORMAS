export type ErpRole =
  | 'GERENCIA'
  | 'ADMINISTRACION'
  | 'COMPRAS'
  | 'ALMACEN'
  | 'MANTENIMIENTO'
  | 'OPERACIONES'
  | 'VENTAS'
  | 'RRHH'
  | 'TRANSPORTE'
  | 'PRODUCCION'
  | 'CALIDAD'
  | 'CAJERO'
  | 'MESERO'
  | string;

export type ErpModuleId =
  | 'dashboard'
  | 'catalogs'
  | 'deliveries'
  | 'transport'
  | 'group_loans'
  | 'mrp'
  | 'kardex'
  | 'warehouses_batches'
  | 'manufacturing'
  | 'distribution_dsd'
  | 'returnables_assets'
  | 'pos_horeca'
  | 'purchases'
  | 'market'
  | 'finance'
  | 'operations'
  | 'epp'
  | 'machinery'
  | 'hr'
  | 'reception'
  | 'sales'
  | 'note_editor'
  | 'team';

export const MODULE_CODE_MAP: Record<ErpModuleId, string> = {
  dashboard: 'DASHBOARD',
  catalogs: 'CATALOGS',
  deliveries: 'NOTES',
  transport: 'TRANSPORT',
  group_loans: 'GROUP_LOANS',
  mrp: 'INVENTORY',
  kardex: 'INVENTORY',
  warehouses_batches: 'WAREHOUSES_BATCHES',
  manufacturing: 'MANUFACTURING',
  distribution_dsd: 'DISTRIBUTION_DSD',
  returnables_assets: 'RETURNABLES_ASSETS',
  pos_horeca: 'POS_HORECA',
  purchases: 'PURCHASES',
  market: 'PURCHASES',
  finance: 'FINANCE',
  operations: 'OPERATIONS',
  epp: 'EPP',
  machinery: 'MACHINERY',
  hr: 'HR_PAYROLL',
  reception: 'RECEPTION',
  sales: 'SALES',
  note_editor: 'NOTE_EDITOR',
  team: 'TEAM_AUDIT',
};

export const BUILTIN_ROLES: Array<{ code: ErpRole; label: string }> = [
  { code: 'GERENCIA', label: 'Gerencia General' },
  { code: 'ADMINISTRACION', label: 'Administración y Finanzas' },
  { code: 'COMPRAS', label: 'Compras y Cotizaciones' },
  { code: 'ALMACEN', label: 'Almacén e Inventario' },
  { code: 'OPERACIONES', label: 'Operaciones y Líderes' },
  { code: 'MANTENIMIENTO', label: 'Maquinaria y Mantenimiento' },
  { code: 'TRANSPORTE', label: 'Transporte y Flota' },
  { code: 'RRHH', label: 'RRHH, Nómina y Selección' },
  { code: 'VENTAS', label: 'Ventas y Licitaciones' },
  { code: 'PRODUCCION', label: 'Producción y Planta' },
  { code: 'CALIDAD', label: 'Control de Calidad QA' },
  { code: 'CAJERO', label: 'Cajero / Mostrador POS' },
  { code: 'MESERO', label: 'Mesero / Comandas Salón' },
];

export interface CustomRoleDefinition {
  code: string;
  label: string;
  description: string;
  allowedModules: string[];
  canApprovePurchases: boolean;
  canReceivePurchases?: boolean;
  canPayInvoices: boolean;
  canVoidNotes: boolean;
  canManageCatalogs: boolean;
  canManageMaintenance: boolean;
  canManageQuotes: boolean;
  canManageSales: boolean;
  canExportData: boolean;
}

export interface DirectoryContact {
  name: string;
  role: string;
  phone: string;
  email: string;
  isPrimary?: boolean;
}

export interface AssignedWorkerRef {
  workerId: string;
  workerName: string;
  workerCedula: string;
}

export interface MachineryServiceConfig {
  location: string;
  included: boolean;
  frequency: 'MENSUAL' | 'QUINCENAL' | 'CORRECTIVO' | string;
  shiftV1: 'MAÑANA' | 'TARDE' | string;
  techV1: string;
  dayV1: number;
  shiftV2?: 'MAÑANA' | 'TARDE' | string;
  techV2?: string;
  dayV2?: number;
}

export interface SharedWorkspace {
  id: string;
  ownerUid: string;
  name: string;
  ownerName: string;
  description?: string;
  memberUids: string[];
  memberRoles: Record<string, ErpRole>;
  memberNames: Record<string, string>;
  memberEmails: Record<string, string>;
  memberCompanyIds?: Record<string, string>;
  memberCustomTitles?: Record<string, string>;
  blockedUids?: string[];
  blockedEmails?: string[];
  customRoles?: Record<string, CustomRoleDefinition> | CustomRoleDefinition[];
  rolePermissions?: Record<string, string[] | Record<string, unknown>>;
  hasSecurityPin?: boolean;
  securityPinHash?: string;
  lastJoinCode: string;
  active: boolean;
  industryProfile?: string;
  enabledModules?: string[];
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface WorkspaceSettings {
  id: string;
  userId: string;
  bcvRate: number;
  bcvLastSyncDate?: string;
  bcvSource?: string;
  activeCompanyId: string;
  seeded: boolean;
  dataVersion?: string;
  customStockCategories?: string[];
  customMachineryCategories?: string[];
  machineryServiceConfigs?: MachineryServiceConfig[];
}

export interface Company {
  id: string;
  userId: string;
  name: string;
  shortName: string;
  rif: string;
  fiscalAddress: string;
  mapsUrl?: string;
  latitude?: number;
  longitude?: number;
  withholdingAgent: boolean;
  withholdingPercent: 0 | 75 | 100;
  warehouseName: string;
  prefixOc: string;
  prefixNe: string;
  nextNeNumber: number;
  nextOcNumber: number;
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

export interface Product {
  id: string;
  userId: string;
  companyId: string;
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
  updatedAt?: unknown;
}

export interface Supplier {
  id: string;
  userId: string;
  name: string;
  rif: string;
  paymentTerms: string;
  pricesIncludeIva: boolean;
  minOrderUsd: number;
  logisticsMode: 'DELIVERY_GRATIS' | 'RETIRO_PROPIO' | 'FLETE_FIJO';
  fixedFreightUsd: number;
  corridor: string;
  distanceKm: number;
  travelMinutes: number;
  phone: string;
  whatsapp?: string;
  emails?: string[];
  contacts?: DirectoryContact[];
  address?: string;
  mapsUrl?: string;
  latitude?: number;
  longitude?: number;
  contactName?: string;
  category?: string;
  bankDetails?: string;
  notes?: string;
}

export interface ClientSite {
  id: string;
  userId: string;
  companyId: string;
  name: string;
  address: string;
  mapsUrl?: string;
  latitude?: number;
  longitude?: number;
  active?: boolean;
  contactName: string;
  contactPhone: string;
  dotationSummary: string;
  assignedLeaderWorkerId?: string;
  assignedLeaderUid?: string;
  assignedLeaderName?: string;
  operatorCount?: number;
  utilityCount?: number;
  vacationerCount?: number;
  uniformType?: string;
  eppFrequency?: string;
  eppProfileNotes?: string;
  workStartTime?: string;
  workEndTime?: string;
  workDaysPattern?: string;
  isInterdiario?: boolean;
  visitDurationMinutes?: number;
  rif?: string;
  legalName?: string;
  fiscalAddress?: string;
  corporateEmails?: string[];
  contacts?: DirectoryContact[];
  paymentTerms?: string;
  commercialNotes?: string;
  salesChannel?: string;
  priceListId?: string;
  routeZone?: string;
  visitDays?: string[];
  assignedSellerName?: string;
  creditLimitUsd?: number;
  creditDays?: number;
  currentBalanceUsd?: number;
  creditBlocked?: boolean;
}

export interface KardexMovement {
  id: string;
  userId: string;
  companyId: string;
  productId: string;
  productSku: string;
  productName: string;
  movementType:
    | 'ENTRADA_COMPRA'
    | 'SALIDA_ENTREGA'
    | 'AJUSTE_POSITIVO'
    | 'AJUSTE_NEGATIVO'
    | 'RETORNO'
    | 'REVERSO_ANULACION'
    | 'SALIDA_PRODUCCION'
    | 'ENTRADA_PRODUCCION'
    | 'TRASLADO_SALIDA'
    | 'TRASLADO_ENTRADA'
    | 'DESPACHO_RUTA'
    | 'RETORNO_RUTA'
    | 'MERMA_CUARENTENA'
    | 'SALIDA_POS'
    | 'SALIDA_RECETA_POS'
    | 'REVERSO_POS'
    | string;
  documentRef: string;
  quantity: number;
  unitCostUsd: number;
  resultingStock: number;
  notes: string;
  actorName: string;
  warehouseId?: string;
  batchCode?: string;
  createdAt?: unknown;
}

export interface DocumentLineItem {
  productId: string;
  sku: string;
  description: string;
  uom: string;
  quantity: number;
  unitCostUsd: number;
  ivaPercent?: number;
  rubro?: string;
  operationMode?: string;
  inventorySource?: string;
  itemObservation?: string;
  nonReturnedQty?: number;
  closedWithoutReturn?: boolean;
  nonReturnReason?: string;
}

export interface DeliveryNote {
  id: string;
  userId: string;
  companyId: string;
  controlNumber: string;
  noteType?: 'ENTREGA' | 'RETORNO';
  noteScope?: 'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO';
  serviceType?: 'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL';
  specialServiceId?: string;
  specialServiceCode?: string;
  specialServiceName?: string;
  returnReason?: string;
  referenceNoteCode?: string;
  linkedSourceNoteId?: string;
  workerName?: string;
  workerCedula?: string;
  assignedWorkers?: AssignedWorkerRef[];
  clientId: string;
  clientName: string;
  receiverName: string;
  carrierName: string;
  dispatcherName: string;
  notes: string;
  status: 'EMITIDA' | 'ANULADA';
  dispatchStatus?: 'SIN_DESPACHO' | 'PROGRAMADA' | 'EN_RUTA' | 'ENTREGADA' | 'REPROGRAMAR';
  voidReason: string;
  items: DocumentLineItem[];
  totalUsd: number;
  bcvRateAtIssue: number;
  transportTripId?: string;
  transportTripCode?: string;
  createdAt?: unknown;
}

export interface PurchaseRequest {
  id: string;
  userId: string;
  companyId: string;
  requestCode: string;
  title: string;
  requesterName: string;
  supplierId: string;
  supplierName: string;
  urgency: 'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA';
  status: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA' | 'RECIBIDA';
  justification: string;
  items: DocumentLineItem[];
  subtotalUsd: number;
  ivaUsd: number;
  withholdingUsd: number;
  totalUsd: number;
  aiRecommendation?: string;
  aiRecommendedSupplier?: string;
  aiDecisionScore?: number;
  approverNotes: string;
  comparisonNotes?: string;
  selectedSupplierReason?: string;
  paymentMethod?: string;
  paymentReference?: string;
  paymentBank?: string;
  paymentDate?: string;
  paidAmountUsd?: number;
  refundUsd?: number;
  refundRef?: string;
  refundReason?: string;
  marketOrderId?: string;
  createdAt?: unknown;
}

export interface QuoteDraftItemPayload {
  productId: string;
  sku: string;
  description: string;
  uom: string;
  quantity: number;
  selectedSupplierId: string;
  selectedSupplierName?: string;
  unitBasePriceUsd: number;
  manualSelection?: boolean;
  observation?: string;
  presentation?: string;
  packUnits?: number;
  ivaPercent: number;
}

export interface QuoteDraftDocument {
  id: string;
  userId: string;
  companyId: string;
  quoteCode: string;
  title: string;
  status: 'EN_PROCESO' | 'POR_APROBACION' | 'APROBADA' | 'RECHAZADA' | 'CANCELADA';
  batchMode: string;
  requesterName: string;
  observation: string;
  items: QuoteDraftItemPayload[];
  subtotalUsd: number;
  ivaUsd: number;
  withholdingUsd: number;
  totalUsd: number;
  respectMinOrder: boolean;
  proximityWeight: number;
  approverNotes: string;
  rejectionReason: string;
  cancelReason: string;
  linkedPurchaseCodes: string[];
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface SupplierPriceEntry {
  id: string;
  userId: string;
  productSku: string;
  productDescription: string;
  supplierId: string;
  supplierName: string;
  unitPriceUsd: number;
  includesIva: boolean;
  presentation: string;
  notes: string;
  updatedAt?: unknown;
}

export interface ClientDotationItem {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  productSku: string;
  productDescription: string;
  monthlyQuantity: number;
  frequency?: 'MENSUAL' | 'QUINCENAL' | 'SEMANAL' | 'TRIMESTRAL' | 'UNICO' | string;
  nextDeliveryDate?: string;
  uom?: string;
  notes?: string;
}

export interface VendorInvoice {
  id: string;
  userId: string;
  companyId: string;
  purchaseRequestId: string;
  purchaseRequestCode: string;
  supplierId: string;
  supplierName: string;
  supplierRif: string;
  invoiceNumber: string;
  controlNumber: string;
  issueDate: string;
  dueDate: string;
  subtotalUsd: number;
  ivaUsd: number;
  withholdingPercent: 0 | 75 | 100;
  withholdingUsd: number;
  withholdingVoucherNo: string;
  netPayableUsd: number;
  paidUsd: number;
  bcvRate: number;
  status: 'PENDIENTE' | 'ABONADA' | 'PAGADA' | 'ANULADA';
  workflowStage?: string;
  lastPaymentRef: string;
  paymentProofRef?: string;
  paymentBsAmount?: number;
  retencionSentAt?: string;
  refundUsd?: number;
  refundRef?: string;
  refundReason?: string;
  voidReason?: string;
  items?: DocumentLineItem[];
  notes: string;
  createdAt?: unknown;
}

export interface ClientInvoice {
  id: string;
  userId: string;
  companyId: string;
  invoiceNumber: string;
  controlNumber: string;
  salesOpportunityId?: string;
  salesProposalCode?: string;
  clientName: string;
  clientRif?: string;
  issueDate: string;
  dueDate?: string;
  items: Record<string, unknown>[];
  subtotalUsd: number;
  ivaPercent: 0 | 16;
  ivaUsd: number;
  totalUsd: number;
  collectedUsd: number;
  bcvRate: number;
  status: 'EMITIDA' | 'ABONADA' | 'COBRADA' | 'ANULADA';
  paymentMethod?: string;
  paymentRef?: string;
  notes: string;
  createdAt?: unknown;
}

export interface AccountingEntry {
  id: string;
  userId: string;
  companyId: string;
  entryDate: string;
  entryType: 'INGRESO' | 'EGRESO';
  category: string;
  concept: string;
  documentRef: string;
  paymentMethod: string;
  amountUsd: number;
  bcvRate: number;
  linkedServiceId: string;
  notes: string;
  createdAt?: unknown;
}

export interface CompanyFixedAsset {
  id: string;
  userId: string;
  companyId: string;
  assetCode: string;
  name: string;
  category: string;
  locationArea: string;
  assignedResponsible: string;
  brandModelSerial?: string;
  acquisitionDate?: string;
  acquisitionCostUsd: number;
  status: 'OPERATIVO' | 'EN_MANTENIMIENTO' | 'EN_RESGUARDO' | 'DESINCORPORADO';
  notes: string;
  vehiclePlate?: string;
  vehicleType?: string;
  vehicleBrand?: string;
  vehicleModel?: string;
  vehicleYear?: number;
  vehicleColor?: string;
  defaultDriverName?: string;
  currentOdometerKm?: number;
  insuranceExpiryDate?: string;
}

export interface Worker {
  id: string;
  userId: string;
  companyId: string;
  companyName: string;
  cedula: string;
  fullName: string;
  role: string;
  workCenter: string;
  status: 'ACTIVO' | 'RETIRADO';
  hireDate: string;
  exitDate: string;
  shirtSize: string;
  pantsSize: string;
  bootSize: string;
  workStartTime?: string;
  workEndTime?: string;
  workDaysPattern?: string;
  isInterdiario?: boolean;
}

export interface WorkerLoan {
  id: string;
  userId: string;
  workerId: string;
  workerName: string;
  workerCedula: string;
  workerRole: string;
  hiringCompanyId: string;
  hiringCompanyName: string;
  borrowingCompanyId: string;
  borrowingCompanyName: string;
  durationType: 'TEMPORAL' | 'POR_SERVICIO' | 'INDEFINIDO';
  indefiniteLoan: boolean;
  targetClientName: string;
  startDate: string;
  endDate: string;
  status: 'PENDIENTE' | 'ACTIVO' | 'RECHAZADO' | 'FINALIZADO';
  approvedBy?: string;
  rejectionReason?: string;
  notes: string;
  createdAt?: unknown;
}

export interface InterCompanyStockRequest {
  id: string;
  userId: string;
  requestCode: string;
  requestingCompanyId: string;
  requestingCompanyName: string;
  sourceCompanyId: string;
  sourceCompanyName: string;
  requesterName: string;
  approverName?: string;
  status: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA' | 'DESPACHADA';
  items: DocumentLineItem[];
  linkedDeliveryNoteId?: string;
  linkedDeliveryNoteCode?: string;
  notes: string;
  createdAt?: unknown;
}

export interface EppRecord {
  id: string;
  userId: string;
  companyId: string;
  controlNumber: string;
  recordType: 'ENTREGA' | 'RETORNO';
  workerId: string;
  workerCedula: string;
  workerName: string;
  workerRole: string;
  workCenter: string;
  productId: string;
  itemCode: string;
  itemDescription: string;
  size: string;
  quantity: number;
  reason: string;
  notes: string;
  deliveredBy: string;
  recordDate?: string;
  createdAt?: unknown;
}

export interface PayrollRecord {
  id: string;
  userId: string;
  companyId: string;
  workerId: string;
  workerCedula: string;
  workerName: string;
  role: string;
  workCenter: string;
  periodLabel: string;
  periodMonth?: string;
  baseSalaryUsd: number;
  cestaticketUsd?: number;
  nonSalaryBonusesUsd?: number;
  bonusesUsd: number;
  weekendHolidayBonusUsd?: number;
  weekendHolidayUsd?: number;
  vacationPayUsd?: number;
  vacationBonusUsd?: number;
  prestacionesUsd?: number;
  severanceUsd?: number;
  liquidationUsd?: number;
  weekendDaysWorked?: number;
  holidaysWorked?: number;
  deductionsUsd: number;
  netPayUsd: number;
  bcvRate: number;
  settlementReason?: 'REGULAR' | 'VACACIONES' | 'PRESTACIONES' | 'LIQUIDACION' | 'RENUNCIA' | 'REENGANCHE' | string;
  paymentRef: string;
  status: 'BORRADOR' | 'APROBADA' | 'PAGADA' | 'ANULADA';
  voidReason?: string;
  notes: string;
  createdAt?: unknown;
}

export interface RecruitmentCandidate {
  id: string;
  userId: string;
  companyId: string;
  fullName: string;
  cedula: string;
  phone: string;
  email: string;
  address?: string;
  targetRole: string;
  targetWorkCenter: string;
  stage:
    | 'POSTULADO'
    | 'ENTREVISTA'
    | 'PRUEBA_TECNICA'
    | 'EN_ESPERA'
    | 'POTENCIAL'
    | 'SELECCIONADO'
    | 'CONTRATADO'
    | 'NO_CALIFICO'
    | 'DESCARTADO';
  decisionReason?: string;
  interviewDate?: string;
  interviewNotes: string;
  salaryExpectationUsd: number;
  technicalTestScore?: number;
  technicalTestNotes?: string;
  medicalExamStatus?: string;
  medicalExamNotes?: string;
  declaredShirtSize?: string;
  declaredPantsSize?: string;
  declaredBootSize?: string;
  fittedShirtSize?: string;
  fittedPantsSize?: string;
  fittedBootSize?: string;
  uniformCondition?: 'NUEVO' | 'USADO' | string;
  uniformRequestedToWarehouse?: boolean;
  createdAt?: unknown;
}

export interface ReceptionLog {
  id: string;
  userId: string;
  companyId: string;
  logDate?: string;
  entryTime: string;
  exitTime?: string;
  logType: 'VISITANTE' | 'LLAMADA' | 'CORRESPONDENCIA' | 'PAQUETE' | 'CITA';
  direction?: 'ENTRADA' | 'SALIDA' | 'SEDE';
  linkedModule?: string;
  documentRef?: string;
  validated?: boolean;
  personName: string;
  organization: string;
  phone: string;
  targetPerson: string;
  subject: string;
  status: 'EN_ESPERA' | 'ATENDIDO' | 'ENTREGADO' | 'CERRADO';
  recordedBy: string;
  notes: string;
  createdAt?: unknown;
}

export interface TransportRouteStop {
  stopId: string;
  order: number;
  destinationType: 'CLIENTE' | 'PROVEEDOR' | 'SERVICIO_ESPECIAL' | 'OTRO' | string;
  destinationName: string;
  address: string;
  mapsUrl: string;
  latitude: number;
  longitude: number;
  linkedDeliveryNoteId: string;
  linkedDeliveryNoteCode: string;
  status: 'PENDIENTE' | 'EN_CURSO' | 'LLEGADO' | 'OMITIDA';
  arrivalTime: string;
  skipReason: string;
  notes: string;
}

export interface TransportTrip {
  id: string;
  userId: string;
  companyId: string;
  tripCode: string;
  driverName: string;
  vehicleName: string;
  vehiclePlate: string;
  originName: string;
  originAddress: string;
  originLat: number;
  originLng: number;
  destinationId?: string;
  destinationName: string;
  destinationAddress: string;
  destinationMapsUrl: string;
  destinationLat: number;
  destinationLng: number;
  purpose: string;
  linkedDocumentRef?: string;
  linkedDeliveryNoteIds?: string[];
  stops?: TransportRouteStop[];
  activeStopId?: string;
  tripDate?: string;
  departureTime: string;
  arrivalTime: string;
  returnTime: string;
  distanceKm: number;
  estimatedMinutes?: number;
  fuelCostUsd?: number;
  tollCostUsd?: number;
  odometerStartKm?: number;
  odometerEndKm?: number;
  driverLat?: number;
  driverLng?: number;
  driverLocationAddress?: string;
  driverLocationUpdatedAt?: string;
  driverUserId?: string;
  driverWorkerId?: string;
  status: 'PROGRAMADO' | 'EN_RUTA' | 'LLEGO' | 'RETORNANDO' | 'COMPLETADO' | 'CANCELADO';
  cancelReason?: string;
  earlyReturnReason?: string;
  notes: string;
  createdAt?: unknown;
}

export interface MachineryAsset {
  id: string;
  userId: string;
  companyId: string;
  code: string;
  previousCode: string;
  category: string;
  description: string;
  model: string;
  quantity: number;
  currentLocation: string;
  status: 'OPERATIVA' | 'POR_REPARAR' | 'SIN_REPARACION';
  photoUrl?: string;
  observations: string;
}

export interface MachineryMovement {
  id: string;
  userId: string;
  companyId: string;
  controlNumber: string;
  movementType: 'TRASLADO' | 'RETIRO';
  assetId: string;
  assetCode: string;
  assetDescription: string;
  originLocation: string;
  destinationLocation: string;
  resultingStatus: 'OPERATIVA' | 'POR_REPARAR' | 'SIN_REPARACION';
  transportName: string;
  receiverName: string;
  dispatcherName: string;
  reason: string;
  evidenceUrl?: string;
  notes: string;
  createdAt?: unknown;
}

export interface MaintenanceTask {
  id: string;
  userId: string;
  companyId: string;
  assetId: string;
  assetCode: string;
  assetDescription: string;
  location: string;
  technicianName: string;
  frequency: 'MENSUAL' | 'QUINCENAL' | 'CORRECTIVO';
  shift: 'MAÑANA' | 'TARDE';
  scheduledDate: string;
  status: 'PENDIENTE' | 'EJECUTADA' | 'REPROGRAMADA' | 'NO_EJECUTADA';
  notes: string;
}

export interface MachineryTechnician {
  id: string;
  userId: string;
  companyId: string;
  fullName: string;
  phone: string;
  specialty: string;
  active: boolean;
  availableWeekdays: number[];
  allowWeekends: boolean;
  printSymbol: string;
  notes: string;
}

export interface OperationSupervision {
  id: string;
  userId: string;
  companyId: string;
  leaderName: string;
  leaderPhone: string;
  clientId: string;
  clientName: string;
  assignedLeaderUid?: string;
  reportDate: string;
  shift: string;
  assignedOperators: number;
  presentOperators: number;
  serviceStatus: 'CONFORME' | 'OBSERVACION' | 'NOVEDAD_CRITICA';
  checklistSummary: string;
  incidents: string;
  actionsTaken: string;
  createdAt?: unknown;
}

export interface WorkerAttendanceEntry {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  assignedLeaderUid?: string;
  leaderName?: string;
  workerId: string;
  workerName: string;
  workerCedula: string;
  workerCompanyName: string;
  isBackup: boolean;
  attendanceDate: string;
  checkInTime: string;
  checkOutTime: string;
  status: 'PRESENTE' | 'RETARDO' | 'AUSENTE' | 'PERMISO' | 'BACKUP_CUBIERTO';
  notes: string;
  createdAt?: unknown;
}

export interface CleaningScheduleItem {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  assignedLeaderUid?: string;
  leaderName: string;
  areaName: string;
  taskDescription: string;
  activityType?: 'INSPECCION' | 'SEGUIMIENTO' | 'ENTREGA_PRODUCTOS' | 'ADMINISTRATIVO' | string;
  frequency: 'DIARIA' | 'INTERDIARIA' | 'SEMANAL' | 'QUINCENAL' | 'MENSUAL' | 'PROFUNDA';
  dayOfWeek: string;
  selectedWeekdays?: number[];
  weeklyFrequencyCount?: number;
  monthlyFrequencyCount?: number;
  shift: string;
  assignedOperatorNames: string;
  coverageStatus:
    | 'ASIGNADO'
    | 'FALTA_CUBIERTA_BACKUP'
    | 'FALTA_NO_CUBIERTA'
    | 'VACANTE_CUBIERTA_BACKUP'
    | 'VACANTE_NO_CUBIERTA';
  backupWorkerName?: string;
  workWeekends?: boolean;
  workHolidays?: boolean;
  leaderVisitMode?: 'TRANSPORTE_PUBLICO' | 'CHOFER_ASIGNADO' | string;
  leaderDriverName?: string;
  scheduledVisitDate?: string;
  scheduledTimeRange?: string;
  estimatedTransitMinutes?: number;
  status: 'PENDIENTE' | 'EN_PROCESO' | 'EJECUTADO';
  notes: string;
}

export interface SpecialService {
  id: string;
  userId: string;
  companyId: string;
  serviceCode: string;
  clientName: string;
  siteLocation: string;
  siteMapsUrl?: string;
  siteLatitude?: number;
  siteLongitude?: number;
  serviceDescription: string;
  scheduledDate: string;
  durationDays?: number;
  endDate?: string;
  supervisorName: string;
  linkedSalesId?: string;
  linkedSalesCode?: string;
  transportModality?: string;
  estimatedCostUsd: number;
  billedAmountUsd: number;
  assignedWorkers?: AssignedWorkerRef[];
  externalWorkersSummary?: string;
  assignedMachineryIds?: string[];
  assignedMachinerySummary?: string;
  reconciliationNotes?: string;
  closedAt?: string;
  status: 'COTIZADO' | 'PROGRAMADO' | 'EN_EJECUCION' | 'COMPLETADO' | 'FACTURADO' | 'CANCELADO';
  notes: string;
}

export interface SpecialServiceInventoryItem {
  id: string;
  userId: string;
  companyId: string;
  code: string;
  name: string;
  category: string;
  uom: string;
  totalQuantity: number;
  availableQuantity: number;
  unitValueUsd: number;
  conditionStatus: 'DISPONIBLE' | 'EN_SERVICIO' | 'EN_REVISION';
  notes: string;
}

export interface SalesOpportunity {
  id: string;
  userId: string;
  companyId: string;
  proposalCode: string;
  clientName: string;
  contactName: string;
  contactPhone: string;
  opportunityType: 'SERVICIO_FIJO' | 'SERVICIO_ESPECIAL' | 'LICITACION' | 'VENTA_PRODUCTOS';
  stage: 'PROSPECTO' | 'COTIZADO' | 'NEGOCIACION' | 'GANADO' | 'PERDIDO';
  estimatedAmountUsd: number;
  monthlyRecurringUsd: number;
  probabilityPercent: number;
  expectedCloseDate: string;
  scopeDescription: string;
  costBaseUsd?: number;
  marginPercent?: number;
  pricingMode?: string;
  linkedQuoteTitle?: string;
  selectedSupplierId?: string;
  selectedSupplierName?: string;
  linkedQuoteRequestId?: string;
  linkedQuoteRequestCode?: string;
  linkedRfqId?: string;
  linkedRfqCode?: string;
  clientId?: string;
  clientRif?: string;
  clientLegalName?: string;
  clientAddress?: string;
  clientMapsUrl?: string;
  corporateEmails?: string[];
  contacts?: DirectoryContact[];
  paymentTerms?: string;
  billingNotified?: boolean;
  warehouseNotified?: boolean;
  transportNotified?: boolean;
  recruitmentNotified?: boolean;
  quotedItems?: Array<{
    sku: string;
    description: string;
    specs?: string;
    uom: string;
    quantity: number;
    unitCostUsd: number;
    saleUnitUsd: number;
    marginPercent?: number;
    manualOverride?: boolean;
    manualPriceOverride?: boolean;
    uncataloged?: boolean;
    isUncoded?: boolean;
    selectedSupplierId?: string;
    selectedSupplierName?: string;
  }>;
  items?: Array<Record<string, unknown>>;
  notes: string;
  createdAt?: unknown;
}

export interface ServiceCleaningPlan {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  assignedLeaderUid?: string;
  assignedLeaderName?: string;
  leaderName: string;
  areaZone: string;
  areaName?: string;
  taskTitle: string;
  taskChecklist?: string;
  checklistItems?: string;
  frequency: 'DIARIA' | 'INTERDIARIA' | 'SEMANAL' | 'QUINCENAL' | 'MENSUAL' | 'PROFUNDA' | string;
  daysOfWeek?: string;
  shift: string;
  assignedOperators?: string;
  assignedWorkerNames?: string;
  requiredSupplies?: string;
  status: 'PENDIENTE' | 'EN_PROCESO' | 'CUMPLIDO' | 'OBSERVACION' | string;
  lastVerifiedDate?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export type SslRecordCategory =
  | 'RIESGO_NOTIFICACION'
  | 'EXAMEN_MEDICO'
  | 'INDUCCION_CHARLA'
  | 'ACCIDENTE_INCIDENTE'
  | 'CSSL_ACTA'
  | 'DELEGADO_PREVENCION'
  | 'VIGENCIA_EPP';

export interface SslRecord {
  id: string;
  userId: string;
  companyId: string;
  category: SslRecordCategory | string;
  recordType?: SslRecordCategory | string;
  recordCode?: string;
  title: string;
  workerId?: string;
  workerName?: string;
  workerCedula?: string;
  workCenter?: string;
  clientName?: string;
  eventDate: string;
  recordDate?: string;
  expiryDate?: string;
  dueDate?: string;
  severity?: 'LEVE' | 'MODERADO' | 'GRAVE' | 'MUY_GRAVE' | 'MORTAL' | 'NA' | string;
  status: 'VIGENTE' | 'POR_VENCER' | 'VENCIDO' | 'PENDIENTE_INPSASEL' | 'NOTIFICADO_60M' | 'DECLARADO_24H' | 'CERRADO' | string;
  inpsasel60MinDone?: boolean;
  inpsasel60MinNotified?: boolean;
  inpsasel24HrDone?: boolean;
  inpsasel24hDeclared?: boolean;
  inpsaselRefCode?: string;
  inpsaselCode?: string;
  medicalResult?: 'APTO' | 'APTO_CON_RESTRICCIONES' | 'NO_APTO' | 'PENDIENTE' | string;
  medicalFitness?: 'APTO' | 'APTO_CON_RESTRICCIONES' | 'NO_APTO' | 'PENDIENTE' | string;
  responsibleName?: string;
  details?: string;
  findings?: string;
  correctiveActions?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface SalesQuoteSupplierOffer {
  supplierId: string;
  supplierName: string;
  unitCostUsd: number;
  includesIva: boolean;
  deliveryDays?: number;
  notes?: string;
}

export interface SalesQuoteRequestItem {
  tempId: string;
  id?: string;
  sku?: string;
  description: string;
  specs: string;
  uom: string;
  quantity: number;
  uncataloged: boolean;
  offers: SalesQuoteSupplierOffer[];
  supplierOffers?: SalesQuoteSupplierOffer[];
  selectedSupplierId?: string;
  selectedSupplierName?: string;
  selectedUnitCostUsd?: number;
}

export interface SalesQuoteRequest {
  id: string;
  userId: string;
  companyId: string;
  requestCode: string;
  salesOpportunityId?: string;
  linkedProposalId?: string;
  salesProposalCode?: string;
  linkedProposalCode?: string;
  clientName: string;
  requestedByUid?: string;
  requestedByName: string;
  requestDate?: string;
  status: 'PENDIENTE_COMPRAS' | 'EN_COTIZACION' | 'COTIZADO_PARA_VENTAS' | 'APLICADO_EN_VENTAS' | 'APLICADO_VENTAS' | 'CANCELADA' | string;
  items: SalesQuoteRequestItem[];
  notes?: string;
  purchasesNotes?: string;
  respondedByName?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export type NoteTemplateType =
  | 'NOTA_ENTREGA'
  | 'NOTA_RETORNO'
  | 'SERVICIO_ESPECIAL'
  | 'ACTA_EPP'
  | 'MAQUINARIA_TR_RT'
  | 'CRONOGRAMA_MAQUINARIA'
  | 'COTIZACION_COMPRA'
  | 'ORDEN_COMPRA'
  | 'PROPUESTA_VENTAS'
  | 'RECIBO_NOMINA'
  | 'CRONOGRAMA_OPERACIONES'
  | 'HOJA_RUTA_TRANSPORTE';

export const NOTE_TEMPLATE_TYPES: Array<{ code: NoteTemplateType; label: string; defaultTitle: string }> = [
  { code: 'NOTA_ENTREGA', label: 'Nota de Entrega', defaultTitle: 'NOTA DE ENTREGA DE PRODUCTOS Y MATERIALES' },
  { code: 'NOTA_RETORNO', label: 'Nota de Retorno', defaultTitle: 'NOTA DE RETORNO A ALMACÉN' },
  { code: 'SERVICIO_ESPECIAL', label: 'Nota Servicio Especial', defaultTitle: 'NOTA DE ENTREGA — SERVICIO ESPECIAL' },
  { code: 'ACTA_EPP', label: 'Acta EPP / Uniformes (LOPCYMAT)', defaultTitle: 'ACTA DE ENTREGA DE EPP Y UNIFORMES' },
  { code: 'MAQUINARIA_TR_RT', label: 'Nota Maquinaria (TR / RT)', defaultTitle: 'NOTA DE ENTREGA (TRASLADO / RETIRO)' },
  { code: 'CRONOGRAMA_MAQUINARIA', label: 'Cronograma Maquinaria', defaultTitle: 'CRONOGRAMA DE MANTENIMIENTO PREVENTIVO' },
  { code: 'COTIZACION_COMPRA', label: 'Cotización Gerencial', defaultTitle: 'ANÁLISIS DE COTIZACIÓN PARA GERENCIA' },
  { code: 'ORDEN_COMPRA', label: 'Orden de Compra Proveedor', defaultTitle: 'ORDEN DE COMPRA' },
  { code: 'PROPUESTA_VENTAS', label: 'Propuesta Comercial / Ventas', defaultTitle: 'PROPUESTA COMERCIAL Y SERVICIOS' },
  { code: 'RECIBO_NOMINA', label: 'Recibo de Nómina', defaultTitle: 'RECIBO DE PAGO DE NÓMINA' },
  { code: 'CRONOGRAMA_OPERACIONES', label: 'Cronograma de Operaciones', defaultTitle: 'CRONOGRAMA DE SUPERVISIÓN Y OPERACIONES' },
  { code: 'HOJA_RUTA_TRANSPORTE', label: 'Hoja de Ruta / Transporte', defaultTitle: 'HOJA DE RUTA Y DESPACHO DE TRANSPORTE' },
];

export interface NoteTemplateConfig {
  id: string;
  userId: string;
  companyId: string;
  templateType: NoteTemplateType | string;
  customTitle: string;
  customSubtitle: string;
  headerNote: string;
  introText: string;
  legalClause: string;
  footerNote: string;
  signatureLeftLabel: string;
  signatureCenterLabel: string;
  signatureRightLabel: string;
  logoPosition: 'LEFT' | 'CENTER' | 'RIGHT';
  logoScale: number;
  fontScale: number;
  primaryColorHex: string;
  accentColorHex: string;
  showPrices: boolean;
  showCodes: boolean;
  showSignatures: boolean;
}

export interface WorkspaceInviteCode {
  id: string;
  code: string;
  workspaceId: string;
  workspaceName: string;
  companyId?: string;
  companyName?: string;
  ownerUid: string;
  assignedRole: ErpRole;
  label: string;
  areaPosition?: string;
  active: boolean;
  maxUses: number;
  usedCount: number;
  createdAt?: unknown;
}

export interface WorkspaceAccessRequest {
  id: string;
  workspaceId: string;
  workspaceName: string;
  companyId?: string;
  companyName?: string;
  ownerUid: string;
  applicantUid: string;
  applicantEmail: string;
  applicantName: string;
  inviteCode: string;
  requestedRole: ErpRole;
  status: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA';
  assignedUsername?: string;
  rejectionReason?: string;
  createdAt?: unknown;
}

export interface WorkspaceMemberCredential {
  id: string;
  workspaceId: string;
  companyId?: string;
  companyName?: string;
  memberUid: string;
  memberEmail: string;
  memberName: string;
  username: string;
  passwordSalt: string;
  passwordHash: string;
  assignedRole: ErpRole;
  active: boolean;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface AuditLogEntry {
  id: string;
  userId: string;
  companyId: string;
  module: string;
  action: string;
  documentRef: string;
  summary: string;
  actorName: string;
  actorRole: ErpRole;
  snapshotCollection?: string;
  snapshotDocId?: string;
  snapshotJson?: string;
  restorable?: boolean;
  restoredAt?: string;
  restoredBy?: string;
  createdAt?: unknown;
}

export interface MarketVendor {
  id: string;
  ownerUid: string;
  linkedWorkspaceId?: string;
  companyName: string;
  rif: string;
  vendorType: 'PRODUCTOS' | 'SERVICIOS' | 'MAQUINARIA' | 'MIXTO';
  categories: string[];
  description: string;
  phone: string;
  emails: string[];
  address: string;
  mapsUrl: string;
  latitude: number;
  longitude: number;
  coverageZones: string[];
  logisticsMode: 'DELIVERY_GRATIS' | 'RETIRO_PROPIO' | 'FLETE_FIJO' | 'A_CONVENIR';
  minOrderUsd: number;
  fixedFreightUsd: number;
  paymentTerms: string;
  verifiedStatus: 'PENDIENTE' | 'VERIFICADO' | 'SUSPENDIDO';
  trustScore: number;
  completedOrdersCount: number;
  onTimeRatePercent: number;
  planTier: 'FREE' | 'PRO' | 'ENTERPRISE';
  active: boolean;
}

export interface MarketConnection {
  id: string;
  buyerWorkspaceId: string;
  buyerName: string;
  vendorId: string;
  vendorOwnerUid: string;
  vendorName: string;
  localSupplierId: string;
  status: 'CONECTADO' | 'SOLICITUD_VIP' | 'VIP_APROBADO' | 'BLOQUEADO';
  vipDiscountPercent: number;
  approvedCreditDays: number;
  autoSyncPrices: boolean;
  customPrices?: Record<string, number>;
}

export interface MarketListing {
  id: string;
  vendorId: string;
  ownerUid?: string;
  vendorName: string;
  vendorVerified: boolean;
  itemType: 'PRODUCTO' | 'SERVICIO' | 'ALQUILER_MAQUINARIA';
  sku: string;
  title: string;
  description: string;
  category: string;
  uom: string;
  priceMode: 'PRECIO_FIJO' | 'SOLO_COTIZAR';
  publicPriceUsd: number;
  includesIva?: boolean;
  minQty?: number;
  availability: 'EN_STOCK' | 'BAJO_PEDIDO' | 'AGOTADO';
  priceValidUntil?: string;
  linkedProductId?: string;
  imageUrl?: string;
  salesUom?: string;
  tierPricing?: Array<{ minQty: number; unitPriceUsd: number }>;
  requiresReturnableContainer?: boolean;
  returnableContainerSku?: string;
  active?: boolean;
  updatedAt?: unknown;
}

export interface MarketRfqQuote {
  id: string;
  rfqId: string;
  vendorId: string;
  vendorOwnerUid?: string;
  vendorName: string;
  items: Array<{
    sku: string;
    description: string;
    uom: string;
    quantity: number;
    unitPriceUsd: number;
    includesIva?: boolean;
  }>;
  subtotalUsd: number;
  ivaUsd: number;
  freightUsd: number;
  totalUsd: number;
  deliveryDays: number;
  paymentTerms: string;
  validUntil: string;
  notes: string;
  status: 'ENVIADA' | 'ADJUDICADA' | 'NO_SELECCIONADA' | string;
  updatedAt?: unknown;
}

export interface MarketRfq {
  id: string;
  rfqCode?: string;
  buyerWorkspaceId?: string;
  buyerOwnerUid?: string;
  title?: string;
  category?: string;
  deliveryZone?: string;
  requiredDate?: string;
  sourceModule?: string;
  companyId?: string;
  buyerName?: string;
  status?: string;
  isOpenMarket?: boolean;
  invitedVendorIds?: string[];
  invitedVendorOwnerUids?: string[];
  awardedVendorId?: string;
  awardedVendorName?: string;
  notes?: string;
  totalEstimatedUsd?: number;
  items?: Array<Record<string, unknown>>;
  createdAt?: unknown;
}

export interface MarketOrder {
  id: string;
  orderCode?: string;
  buyerWorkspaceId?: string;
  buyerName?: string;
  buyerRif?: string;
  buyerPurchaseRequestId?: string;
  vendorId?: string;
  vendorOwnerUid?: string;
  vendorName?: string;
  companyId?: string;
  status?: string;
  items?: Array<{
    sku?: string;
    description?: string;
    uom?: string;
    quantity?: number;
    unitPriceUsd?: number;
  }>;
  subtotalUsd?: number;
  ivaUsd?: number;
  freightUsd?: number;
  totalUsd?: number;
  deliveryAddress?: string;
  deliveryMapsUrl?: string;
  paymentTerms?: string;
  vendorInvoiceNumber?: string;
  vendorControlNumber?: string;
  buyerRating?: number;
  buyerRatingNotes?: string;
  vendorPaymentRating?: 'A_TIEMPO' | 'TARDE';
  notes?: string;
  createdAt?: unknown;
}

export type ImportEntityType =
  | 'PRODUCTS'
  | 'SUPPLIER_PRICES'
  | 'SUPPLIERS'
  | 'CLIENT_DOTATIONS'
  | 'WORKERS'
  | 'MACHINERY';

export interface ErpSnapshot {
  workspace: SharedWorkspace | null;
  settings: WorkspaceSettings | null;
  companies: Company[];
  activeCompany: Company | null;
  products: Product[];
  suppliers: Supplier[];
  clients: ClientSite[];
  kardex: KardexMovement[];
  deliveryNotes: DeliveryNote[];
  purchaseRequests: PurchaseRequest[];
  quoteDrafts: QuoteDraftDocument[];
  supplierPrices: SupplierPriceEntry[];
  clientDotations: ClientDotationItem[];
  vendorInvoices: VendorInvoice[];
  clientInvoices: ClientInvoice[];
  accountingEntries: AccountingEntry[];
  fixedAssets: CompanyFixedAsset[];
  workers: Worker[];
  workerLoans: WorkerLoan[];
  interCompanyRequests: InterCompanyStockRequest[];
  eppRecords: EppRecord[];
  payrollRecords: PayrollRecord[];
  candidates: RecruitmentCandidate[];
  receptionLogs: ReceptionLog[];
  transportTrips: TransportTrip[];
  machineryAssets: MachineryAsset[];
  machineryMovements: MachineryMovement[];
  maintenanceTasks: MaintenanceTask[];
  machineryTechnicians: MachineryTechnician[];
  supervisions: OperationSupervision[];
  workerAttendance: WorkerAttendanceEntry[];
  cleaningSchedules: CleaningScheduleItem[];
  serviceCleaningPlans: ServiceCleaningPlan[];
  sslRecords: SslRecord[];
  salesQuoteRequests: SalesQuoteRequest[];
  specialServices: SpecialService[];
  specialServiceInventory: SpecialServiceInventoryItem[];
  salesOpportunities: SalesOpportunity[];
  noteTemplates: NoteTemplateConfig[];
  memberCredentials: WorkspaceMemberCredential[];
  inviteCodes: WorkspaceInviteCode[];
  accessRequests: WorkspaceAccessRequest[];
  auditLogs: AuditLogEntry[];
  marketVendors: MarketVendor[];
  marketConnections: MarketConnection[];
  marketListings: MarketListing[];
  marketRfqs: MarketRfq[];
  marketOrders: MarketOrder[];
  warehouses: import('../types/industrial').Warehouse[];
  warehouseTransfers: import('../types/industrial').WarehouseTransfer[];
  inventoryBatches: import('../types/industrial').InventoryBatch[];
  bomFormulas: import('../types/industrial').BomFormula[];
  productionOrders: import('../types/industrial').ProductionOrder[];
  qaInspections: import('../types/industrial').QaInspection[];
  priceLists?: import('../types/distribution').PriceList[];
  salesOrders?: import('../types/distribution').SalesOrder[];
  dispatchLoads?: import('../types/distribution').DispatchLoad[];
  returnableContainers?: import('../types/distribution').ReturnableContainerAccount[];
  containerMovements?: import('../types/distribution').ContainerMovement[];
  comodatoAssets?: import('../types/distribution').ComodatoAsset[];
  posShifts?: import('../types/pos').PosShift[];
  posOrders?: import('../types/pos').PosOrder[];
  posTables?: import('../types/pos').PosTable[];
}
