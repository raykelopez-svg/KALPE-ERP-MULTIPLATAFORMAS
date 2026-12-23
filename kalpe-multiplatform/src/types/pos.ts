export type PosBusinessSubtype =
  | 'LICORERIA_BODEGON'
  | 'CAFETERIA_RESTAURANTE'
  | 'PANADERIA_PASTELERIA'
  | 'COMERCIO_RAPIDO';

export type PosShiftStatus = 'ABIERTA' | 'CERRADA';
export type PosOrderChannel = 'MOSTRADOR' | 'MESA' | 'PARA_LLEVAR' | 'DELIVERY';
export type PosOrderStatus = 'ABIERTA' | 'EN_COCINA' | 'COBRADA' | 'ANULADA';
export type PosKdsStation = 'COCINA' | 'BARRA' | 'CAJA';
export type PosKdsItemStatus = 'PENDIENTE' | 'PREPARANDO' | 'LISTO' | 'ENTREGADO';
export type PosPaymentMethod =
  | 'EFECTIVO_USD'
  | 'EFECTIVO_BS'
  | 'PAGO_MOVIL'
  | 'PUNTO_BS'
  | 'ZELLE'
  | 'BIOPAGO'
  | 'CREDITO';
export type PosTableZone = 'SALON' | 'TERRAZA' | 'BARRA' | 'VIP';
export type PosTableStatus = 'LIBRE' | 'OCUPADA' | 'POR_COBRAR' | 'RESERVADA';

export const POS_NON_FISCAL_LEGEND =
  'DOCUMENTO NO FISCAL — NOTA DE CONSUMO / CONTROL INTERNO';

export const POS_BUSINESS_SUBTYPES: Array<{
  code: PosBusinessSubtype;
  label: string;
  summary: string;
  defaultModules: string[];
  enableTablesAndKds: boolean;
  autoDeductBom: boolean;
}> = [
  {
    code: 'LICORERIA_BODEGON',
    label: 'Licorería / Bodegón',
    summary: 'Caja rápida bimoneda, lotes FEFO, gaveras/envases retornables y compras B2B.',
    defaultModules: ['CORE_ERP', 'POS_HORECA', 'MULTIALMACEN_FEFO', 'ENVASES_COMODATO', 'KALPE_MARKET'],
    enableTablesAndKds: false,
    autoDeductBom: false,
  },
  {
    code: 'CAFETERIA_RESTAURANTE',
    label: 'Cafetería / Restaurante',
    summary: 'Mapa de mesas, comandas KDS Cocina/Barra y descuento automático de recetas BOM.',
    defaultModules: ['CORE_ERP', 'POS_HORECA', 'MULTIALMACEN_FEFO', 'MANUFACTURA_QA', 'KALPE_MARKET'],
    enableTablesAndKds: true,
    autoDeductBom: true,
  },
  {
    code: 'PANADERIA_PASTELERIA',
    label: 'Panadería / Pastelería',
    summary: 'Mostrador ágil, recetas/horneadas con merma, multialmacén FEFO y despacho DSD.',
    defaultModules: [
      'CORE_ERP',
      'POS_HORECA',
      'MULTIALMACEN_FEFO',
      'MANUFACTURA_QA',
      'DISTRIBUCION_DSD',
      'KALPE_MARKET',
    ],
    enableTablesAndKds: false,
    autoDeductBom: true,
  },
  {
    code: 'COMERCIO_RAPIDO',
    label: 'Comercio Rápido',
    summary: 'Venta directa en mostrador bimoneda con control estricto de stock y Cierre Z.',
    defaultModules: ['CORE_ERP', 'POS_HORECA', 'MULTIALMACEN_FEFO', 'KALPE_MARKET'],
    enableTablesAndKds: false,
    autoDeductBom: false,
  },
];

export const POS_PAYMENT_METHODS: Array<{
  code: PosPaymentMethod;
  label: string;
  isBolivarMethod: boolean;
  requiresReference: boolean;
}> = [
  { code: 'EFECTIVO_USD', label: 'Efectivo USD', isBolivarMethod: false, requiresReference: false },
  { code: 'EFECTIVO_BS', label: 'Efectivo Bs.', isBolivarMethod: true, requiresReference: false },
  { code: 'PAGO_MOVIL', label: 'Pago Móvil', isBolivarMethod: true, requiresReference: true },
  { code: 'PUNTO_BS', label: 'Punto de Venta Bs.', isBolivarMethod: true, requiresReference: true },
  { code: 'ZELLE', label: 'Zelle USD', isBolivarMethod: false, requiresReference: true },
  { code: 'BIOPAGO', label: 'Biopago Bs.', isBolivarMethod: true, requiresReference: true },
  { code: 'CREDITO', label: 'Crédito Cliente', isBolivarMethod: false, requiresReference: false },
];

export const POS_TABLE_ZONES: Array<{ code: PosTableZone; label: string }> = [
  { code: 'SALON', label: 'Salón' },
  { code: 'TERRAZA', label: 'Terraza' },
  { code: 'BARRA', label: 'Barra' },
  { code: 'VIP', label: 'VIP' },
];

export interface PosOrderItem {
  productId: string;
  sku: string;
  description: string;
  quantity: number;
  unitPriceUsd: number;
  ivaPercent: number;
  discountPercent: number;
  modifiers: string[];
  station: PosKdsStation | string;
  kdsStatus: PosKdsItemStatus | string;
  bomId: string;
  lineTotalUsd: number;
  returnableQty?: number;
  returnableSku?: string;
}

export interface PosPaymentLine {
  method: PosPaymentMethod | string;
  amountUsd: number;
  amountBs: number;
  reference: string;
}

export interface PosShift {
  id: string;
  userId: string;
  companyId: string;
  shiftCode: string;
  registerName: string;
  cashierUid: string;
  cashierName: string;
  bcvRateAtOpen: number;
  openingCashUsd: number;
  openingCashBs: number;
  status: PosShiftStatus | string;
  expectedTotals: Record<string, number>;
  declaredTotals: Record<string, number>;
  differenceUsd: number;
  differenceBs: number;
  ticketsCount: number;
  voidedCount: number;
  openedAt: string;
  closedAt: string;
  notes: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface PosOrder {
  id: string;
  userId: string;
  companyId: string;
  shiftId: string;
  ticketCode: string;
  orderChannel: PosOrderChannel | string;
  tableId: string;
  tableName: string;
  cashierName: string;
  waiterName: string;
  customerName: string;
  customerRif: string;
  creditClientId?: string;
  items: PosOrderItem[];
  subtotalUsd: number;
  ivaUsd: number;
  tipUsd: number;
  totalUsd: number;
  bcvRate: number;
  payments: PosPaymentLine[];
  changeUsd: number;
  changeBs: number;
  status: PosOrderStatus | string;
  voidReason: string;
  isNonFiscalNotice: boolean;
  notes: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface PosTable {
  id: string;
  userId: string;
  companyId: string;
  tableCode: string;
  name: string;
  zone: PosTableZone | string;
  capacity: number;
  status: PosTableStatus | string;
  activeOrderId: string;
  activeOrderTotalUsd: number;
  notes: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}
