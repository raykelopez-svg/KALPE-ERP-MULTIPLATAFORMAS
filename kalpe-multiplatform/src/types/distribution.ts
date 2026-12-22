import type { ClientInvoice, ClientSite, Product } from '../lib/types';
import { convertToBaseQty } from './industrial';

export type SalesChannel = 'MAYORISTA' | 'DETAL' | 'CADENA_SUPERMERCADO' | 'INSTITUCIONAL';

export const SALES_CHANNELS: Array<{ code: SalesChannel; label: string }> = [
  { code: 'MAYORISTA', label: 'Mayorista / Distribuidor' },
  { code: 'DETAL', label: 'Detal / Bodega' },
  { code: 'CADENA_SUPERMERCADO', label: 'Cadena / Supermercado' },
  { code: 'INSTITUCIONAL', label: 'Institucional / HORECA' },
];

export type OrderMode = 'PREVENTA' | 'AUTOVENTA' | 'MARKET_B2B';

export type SalesOrderStatus =
  | 'BORRADOR'
  | 'CONFIRMADO'
  | 'ASIGNADO_CARGA'
  | 'EN_RUTA'
  | 'ENTREGADO'
  | 'ENTREGADO_PARCIAL'
  | 'RECHAZADO'
  | 'CANCELADO';

export type DispatchLoadType = 'DESPACHO_PREVENTA' | 'AUTOVENTA_LIBRE';

export type DispatchLoadStatus =
  | 'ARMANDO_CARGA'
  | 'EN_RUTA'
  | 'PENDIENTE_LIQUIDACION'
  | 'LIQUIDADA'
  | 'CANCELADA';

export type ContainerMovementType =
  | 'ENTREGA_LLENO'
  | 'RETORNO_VACIO'
  | 'AJUSTE_ROTURA'
  | 'COBRO_DEPOSITO';

export type ComodatoStatus = 'INSTALADO' | 'MANTENIMIENTO' | 'RETIRADO';

export interface PromoRule {
  minQty: number;
  unitPriceUsd: number;
  bonusQty: number;
}

export interface PriceListItem {
  productId: string;
  productSku: string;
  productName: string;
  salesUom: string;
  basePriceUsd: number;
  promoRules: PromoRule[];
}

export interface PriceList {
  id: string;
  userId: string;
  companyId: string;
  name: string;
  channel: SalesChannel | string;
  currency: 'USD' | 'VES' | string;
  items: PriceListItem[];
  active: boolean;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface SalesOrderItem {
  productId: string;
  productSku: string;
  productName: string;
  uom: string;
  quantity: number;
  bonusQty: number;
  unitPriceUsd: number;
  ivaPercent: number;
  lineTotalUsd: number;
}

export interface SalesOrder {
  id: string;
  userId: string;
  companyId: string;
  orderCode: string;
  clientId: string;
  clientName: string;
  sellerName: string;
  routeZone: string;
  priceListId: string;
  orderMode: OrderMode | string;
  items: SalesOrderItem[];
  subtotalUsd: number;
  ivaUsd: number;
  totalUsd: number;
  paymentType: 'CONTADO' | 'CREDITO' | string;
  creditOverrideApproved: boolean;
  creditOverrideBy?: string;
  dispatchLoadId?: string;
  deliveryDate: string;
  status: SalesOrderStatus | string;
  sourceMarketOrderId?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface DispatchLoadItem {
  productId: string;
  productSku: string;
  productName: string;
  batchId?: string;
  batchCode?: string;
  uom: string;
  loadedQty: number;
  returnedGoodQty: number;
  damagedQty: number;
  deliveredQty: number;
  unitWeightKg: number;
  unitPriceUsd: number;
}

export interface DispatchLoad {
  id: string;
  userId: string;
  companyId: string;
  loadCode: string;
  sourceWarehouseId: string;
  sourceWarehouseName: string;
  loadType: DispatchLoadType | string;
  driverName: string;
  sellerName: string;
  vehiclePlate: string;
  vehicleName: string;
  maxCapacityKg: number;
  totalLoadedKg: number;
  salesOrderIds: string[];
  items: DispatchLoadItem[];
  cashCollectedUsd: number;
  transferCollectedUsd: number;
  posCollectedUsd: number;
  creditAssignedUsd: number;
  differenceUsd: number;
  settlementDate?: string;
  settledByName?: string;
  status: DispatchLoadStatus | string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface ReturnableContainerAccount {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  containerSku: string;
  containerName: string;
  balanceQty: number;
  unitDepositUsd: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface ContainerMovement {
  id: string;
  userId: string;
  companyId: string;
  clientId: string;
  clientName: string;
  containerSku: string;
  containerName: string;
  movementType: ContainerMovementType | string;
  quantity: number;
  unitDepositUsd: number;
  totalDepositUsd: number;
  documentRef?: string;
  actorName: string;
  notes?: string;
  createdAt?: unknown;
}

export interface ComodatoAsset {
  id: string;
  userId: string;
  companyId: string;
  assetCode: string;
  assetName: string;
  serialNumber?: string;
  clientId: string;
  clientName: string;
  installedDate?: string;
  minMonthlyPurchaseUsd: number;
  status: ComodatoStatus | string;
  lastAuditDate?: string;
  photoAuditUrl?: string;
  notes?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

function round2(v: number): number {
  return Math.round(v * 100) / 100;
}

export function resolvePriceForQty(
  item: PriceListItem | undefined,
  qty: number,
  fallbackPriceUsd: number
): { unitPriceUsd: number; bonusQty: number; promoLabel: string } {
  const safeQty = Math.max(0, Number(qty || 0));
  if (!item) {
    return { unitPriceUsd: round2(Math.max(0, fallbackPriceUsd)), bonusQty: 0, promoLabel: '' };
  }
  const bestPromo = [...(item.promoRules || [])]
    .filter((r) => r.minQty > 0 && safeQty >= r.minQty)
    .sort((a, b) => b.minQty - a.minQty)[0];

  if (!bestPromo) {
    return { unitPriceUsd: round2(item.basePriceUsd), bonusQty: 0, promoLabel: 'Tarifa base' };
  }
  const unitPriceUsd = bestPromo.unitPriceUsd > 0 ? bestPromo.unitPriceUsd : item.basePriceUsd;
  const times = bestPromo.bonusQty > 0 && bestPromo.minQty > 0 ? Math.floor(safeQty / bestPromo.minQty) : 0;
  const bonusQty = round2(times * bestPromo.bonusQty);
  return {
    unitPriceUsd: round2(unitPriceUsd),
    bonusQty,
    promoLabel: `Escala >= ${bestPromo.minQty}${bonusQty > 0 ? ` (+${bonusQty} bonif.)` : ''}`,
  };
}

export function checkClientCredit(
  client: ClientSite,
  clientInvoices: ClientInvoice[],
  newOrderTotalUsd: number,
  today: string,
  isCashOrder: boolean,
  creditOverrideApproved: boolean
): { allowed: boolean; reason: string; overdueCount: number; projectedBalanceUsd: number } {
  const matching = clientInvoices.filter(
    (inv) =>
      inv.status !== 'ANULADA' &&
      inv.status !== 'COBRADA' &&
      inv.clientName.trim().toLowerCase() === client.name.trim().toLowerCase()
  );
  const overdueCount = matching.filter(
    (inv) => Boolean(inv.dueDate) && (inv.dueDate || '') < today && Number(inv.totalUsd || 0) - Number(inv.collectedUsd || 0) > 0.01
  ).length;
  const pendingInv = matching.reduce(
    (acc, inv) => acc + Math.max(0, Number(inv.totalUsd || 0) - Number(inv.collectedUsd || 0)),
    0
  );
  const baseBal = Math.max(Number(client.currentBalanceUsd || 0), pendingInv);
  const projected = round2(baseBal + (isCashOrder ? 0 : newOrderTotalUsd));

  if (isCashOrder) {
    return { allowed: true, reason: '', overdueCount, projectedBalanceUsd: baseBal };
  }
  if (client.creditBlocked && !creditOverrideApproved) {
    return {
      allowed: false,
      reason: 'Cliente bloqueado por crédito. Requiere autorización de Gerencia.',
      overdueCount,
      projectedBalanceUsd: projected,
    };
  }
  if (overdueCount > 0 && !creditOverrideApproved) {
    return {
      allowed: false,
      reason: `Tiene ${overdueCount} factura(s) vencida(s). Requiere pago o excepción Gerencial.`,
      overdueCount,
      projectedBalanceUsd: projected,
    };
  }
  const limit = Number(client.creditLimitUsd || 0);
  if (limit > 0 && projected > limit + 0.01 && !creditOverrideApproved) {
    return {
      allowed: false,
      reason: `Supera límite de crédito ($${round2(limit)} vs proy. $${projected}).`,
      overdueCount,
      projectedBalanceUsd: projected,
    };
  }
  return { allowed: true, reason: '', overdueCount, projectedBalanceUsd: projected };
}

export function calculateLoadWeightKg(
  items: DispatchLoadItem[],
  productsById: Record<string, Product>
): number {
  return round2(
    items.reduce((acc, item) => {
      const prod = productsById[item.productId];
      const w = item.unitWeightKg > 0 ? item.unitWeightKg : Number(prod?.unitWeightKg || 0);
      const baseQty = prod ? convertToBaseQty(item.loadedQty, item.uom, prod) : item.loadedQty;
      return acc + baseQty * w;
    }, 0)
  );
}

export function calculateDsdSettlement(
  items: DispatchLoadItem[],
  cashCollectedUsd: number,
  transferCollectedUsd: number,
  posCollectedUsd: number,
  creditAssignedUsd: number
) {
  const expectedBillableUsd = round2(
    items.reduce((acc, item) => {
      const sold = Math.max(0, Number(item.loadedQty || 0) - Number(item.returnedGoodQty || 0) - Number(item.damagedQty || 0));
      const eff = item.deliveredQty > 0 ? item.deliveredQty : sold;
      return acc + eff * Number(item.unitPriceUsd || 0);
    }, 0)
  );
  const totalCollectedAndCreditUsd = round2(
    Math.max(0, cashCollectedUsd) +
      Math.max(0, transferCollectedUsd) +
      Math.max(0, posCollectedUsd) +
      Math.max(0, creditAssignedUsd)
  );
  const cashDifferenceUsd = round2(totalCollectedAndCreditUsd - expectedBillableUsd);
  return {
    expectedBillableUsd,
    totalCollectedAndCreditUsd,
    cashDifferenceUsd,
    balanced: Math.abs(cashDifferenceUsd) <= 0.05,
  };
}
