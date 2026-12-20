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
  | string;

export type ErpModuleId =
  | 'dashboard'
  | 'deliveries'
  | 'purchases'
  | 'catalogs'
  | 'finance'
  | 'operations'
  | 'transport'
  | 'machinery'
  | 'hr'
  | 'reception'
  | 'sales'
  | 'team';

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
  lastJoinCode: string;
  active: boolean;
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
}

export interface Company {
  id: string;
  userId: string;
  name: string;
  shortName: string;
  rif: string;
  fiscalAddress: string;
  mapsUrl?: string;
  withholdingAgent: boolean;
  withholdingPercent: 0 | 75 | 100;
  warehouseName: string;
  prefixOc: string;
  prefixNe: string;
  nextNeNumber: number;
  nextOcNumber: number;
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
  address?: string;
  mapsUrl?: string;
  contactName?: string;
  category?: string;
}

export interface ClientSite {
  id: string;
  userId: string;
  companyId: string;
  name: string;
  address: string;
  mapsUrl?: string;
  active?: boolean;
  contactName: string;
  contactPhone: string;
  dotationSummary: string;
  rif?: string;
  operatorCount?: number;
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
    | 'REVERSO_ANULACION';
  documentRef: string;
  quantity: number;
  unitCostUsd: number;
  resultingStock: number;
  notes: string;
  actorName: string;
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
}

export interface DeliveryNote {
  id: string;
  userId: string;
  companyId: string;
  controlNumber: string;
  noteType?: 'ENTREGA' | 'RETORNO';
  noteScope?: 'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO';
  serviceType?: 'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL';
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
  aiRecommendation: string;
  aiRecommendedSupplier: string;
  aiDecisionScore: number;
  approverNotes: string;
  paymentMethod?: string;
  paymentReference?: string;
  paidAmountUsd?: number;
  createdAt?: unknown;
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
  notes: string;
}

export interface ClientInvoice {
  id: string;
  userId: string;
  companyId: string;
  invoiceNumber: string;
  controlNumber: string;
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
  notes: string;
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
  baseSalaryUsd: number;
  bonusesUsd: number;
  deductionsUsd: number;
  netPayUsd: number;
  bcvRate: number;
  paymentRef: string;
  status: 'BORRADOR' | 'APROBADA' | 'PAGADA' | 'ANULADA';
  notes: string;
}

export interface RecruitmentCandidate {
  id: string;
  userId: string;
  companyId: string;
  fullName: string;
  cedula: string;
  phone: string;
  email: string;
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
  interviewNotes: string;
  salaryExpectationUsd: number;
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
  personName: string;
  organization: string;
  phone: string;
  targetPerson: string;
  subject: string;
  status: 'EN_ESPERA' | 'ATENDIDO' | 'ENTREGADO' | 'CERRADO';
  recordedBy: string;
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
  destinationName: string;
  destinationAddress: string;
  destinationMapsUrl: string;
  destinationLat: number;
  destinationLng: number;
  purpose: string;
  tripDate?: string;
  departureTime: string;
  arrivalTime: string;
  returnTime: string;
  distanceKm: number;
  fuelCostUsd?: number;
  tollCostUsd?: number;
  status: 'PROGRAMADO' | 'EN_RUTA' | 'LLEGO' | 'RETORNANDO' | 'COMPLETADO' | 'CANCELADO';
  notes: string;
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
  observations: string;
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

export interface OperationSupervision {
  id: string;
  userId: string;
  companyId: string;
  leaderName: string;
  leaderPhone: string;
  clientId: string;
  clientName: string;
  reportDate: string;
  shift: string;
  assignedOperators: number;
  presentOperators: number;
  serviceStatus: 'CONFORME' | 'OBSERVACION' | 'NOVEDAD_CRITICA';
  checklistSummary: string;
  incidents: string;
  actionsTaken: string;
}

export interface SpecialService {
  id: string;
  userId: string;
  companyId: string;
  serviceCode: string;
  clientName: string;
  siteLocation: string;
  serviceDescription: string;
  scheduledDate: string;
  supervisorName: string;
  estimatedCostUsd: number;
  billedAmountUsd: number;
  status: 'COTIZADO' | 'PROGRAMADO' | 'EN_EJECUCION' | 'COMPLETADO' | 'FACTURADO' | 'CANCELADO';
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
  notes: string;
}

export interface WorkspaceInviteCode {
  id: string;
  code: string;
  workspaceId: string;
  workspaceName: string;
  ownerUid: string;
  assignedRole: ErpRole;
  label: string;
  areaPosition?: string;
  active: boolean;
  maxUses: number;
  usedCount: number;
}

export interface WorkspaceAccessRequest {
  id: string;
  workspaceId: string;
  workspaceName: string;
  ownerUid: string;
  applicantUid: string;
  applicantEmail: string;
  applicantName: string;
  inviteCode: string;
  requestedRole: ErpRole;
  status: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA';
  assignedUsername?: string;
  rejectionReason?: string;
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
  createdAt?: unknown;
}

export interface MarketListing {
  id: string;
  vendorId: string;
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
  availability: 'EN_STOCK' | 'BAJO_PEDIDO' | 'AGOTADO';
}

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
  supplierPrices: SupplierPriceEntry[];
  vendorInvoices: VendorInvoice[];
  clientInvoices: ClientInvoice[];
  accountingEntries: AccountingEntry[];
  fixedAssets: CompanyFixedAsset[];
  workers: Worker[];
  workerLoans: WorkerLoan[];
  eppRecords: EppRecord[];
  payrollRecords: PayrollRecord[];
  candidates: RecruitmentCandidate[];
  receptionLogs: ReceptionLog[];
  transportTrips: TransportTrip[];
  machineryAssets: MachineryAsset[];
  maintenanceTasks: MaintenanceTask[];
  supervisions: OperationSupervision[];
  specialServices: SpecialService[];
  salesOpportunities: SalesOpportunity[];
  inviteCodes: WorkspaceInviteCode[];
  accessRequests: WorkspaceAccessRequest[];
  auditLogs: AuditLogEntry[];
  marketListings: MarketListing[];
}
