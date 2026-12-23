import type { Product } from '../lib/types';
import { convertToBaseQty, type BomFormula } from '../types/industrial';
import {
  POS_PAYMENT_METHODS,
  type PosOrder,
  type PosOrderItem,
  type PosPaymentLine,
  type PosPaymentMethod,
  type PosShift,
} from '../types/pos';

export interface PosOrderTotals {
  subtotalUsd: number;
  discountUsd: number;
  ivaUsd: number;
  tipUsd: number;
  totalUsd: number;
  totalBs: number;
}

export interface PosPaymentSettlement {
  normalizedPayments: PosPaymentLine[];
  totalDueUsd: number;
  totalDueBs: number;
  paidUsd: number;
  paidBs: number;
  remainingUsd: number;
  remainingBs: number;
  changeUsd: number;
  changeBs: number;
  creditAmountUsd: number;
  isFullyPaid: boolean;
}

export interface PosStockDeduction {
  productId: string;
  sku: string;
  description: string;
  baseQty: number;
  movementType: 'SALIDA_POS' | 'SALIDA_RECETA_POS';
  sourceBomCode: string;
}

export interface PosShiftCloseSummary {
  expectedTotals: Record<string, number>;
  declaredTotals: Record<string, number>;
  expectedCashUsdDrawer: number;
  expectedCashBsDrawer: number;
  differenceUsd: number;
  differenceBs: number;
  grossSalesUsd: number;
  ticketsCount: number;
  voidedCount: number;
}

export function round2(v: number): number {
  return Math.round(v * 100) / 100;
}

export function round4(v: number): number {
  return Math.round(v * 10000) / 10000;
}

export function computeLineNetUsd(item: PosOrderItem): number {
  const gross = Math.max(0, item.quantity) * Math.max(0, item.unitPriceUsd);
  const disc = Math.min(100, Math.max(0, item.discountPercent || 0)) / 100;
  return round2(gross * (1 - disc));
}

export function computeOrderTotals(
  items: PosOrderItem[],
  ticketDiscountPercent = 0,
  tipPercent = 0,
  bcvRate = 1
): PosOrderTotals {
  const safeRate = Math.max(0.01, bcvRate || 1);
  const safeDisc = Math.min(100, Math.max(0, ticketDiscountPercent)) / 100;
  let rawSub = 0;
  let subAfter = 0;
  let iva = 0;

  for (const item of items) {
    if (item.quantity <= 0) continue;
    const lineNet = computeLineNetUsd(item);
    rawSub += lineNet;
    const discounted = lineNet * (1 - safeDisc);
    subAfter += discounted;
    const rate = Math.min(100, Math.max(0, item.ivaPercent ?? 16)) / 100;
    iva += discounted * rate;
  }

  const sub = round2(subAfter);
  const discountUsd = round2(Math.max(0, rawSub - subAfter));
  const cleanIva = round2(iva);
  const tipUsd = round2(sub * (Math.max(0, tipPercent) / 100));
  const totalUsd = round2(sub + cleanIva + tipUsd);
  return {
    subtotalUsd: sub,
    discountUsd,
    ivaUsd: cleanIva,
    tipUsd,
    totalUsd,
    totalBs: round2(totalUsd * safeRate),
  };
}

export function isBolivarPaymentMethod(method: string): boolean {
  return POS_PAYMENT_METHODS.find((m) => m.code === method)?.isBolivarMethod ?? false;
}

export function computeMixedPayments(
  totalDueUsd: number,
  bcvRate: number,
  payments: PosPaymentLine[],
  preferredChangeCurrency: 'USD' | 'BS' | 'MIXTO' = 'USD'
): PosPaymentSettlement {
  const safeDueUsd = round2(Math.max(0, totalDueUsd));
  const safeRate = Math.max(0.01, bcvRate || 1);
  const safeDueBs = round2(safeDueUsd * safeRate);

  const normalized: PosPaymentLine[] = [];
  for (const p of payments) {
    const isBs = isBolivarPaymentMethod(p.method);
    let cleanUsd = 0;
    let cleanBs = 0;
    if (isBs) {
      if (p.amountBs > 0) {
        cleanBs = round2(p.amountBs);
        cleanUsd = round4(cleanBs / safeRate);
      } else if (p.amountUsd > 0) {
        cleanUsd = round4(p.amountUsd);
        cleanBs = round2(cleanUsd * safeRate);
      } else {
        continue;
      }
    } else {
      if (p.amountUsd > 0) {
        cleanUsd = round2(p.amountUsd);
        cleanBs = p.amountBs > 0 ? round2(p.amountBs) : 0;
      } else if (p.amountBs > 0) {
        cleanBs = round2(p.amountBs);
        cleanUsd = round2(cleanBs / safeRate);
      } else {
        continue;
      }
    }
    normalized.push({
      method: p.method,
      amountUsd: cleanUsd,
      amountBs: cleanBs,
      reference: (p.reference || '').trim().slice(0, 60),
    });
  }

  const paidUsd = round2(normalized.reduce((acc, p) => acc + p.amountUsd, 0));
  const paidBs = round2(paidUsd * safeRate);
  const creditAmountUsd = round2(
    normalized.filter((p) => p.method === 'CREDITO').reduce((acc, p) => acc + p.amountUsd, 0)
  );
  const remainingUsd = round2(Math.max(0, safeDueUsd - paidUsd));
  const remainingBs = round2(remainingUsd * safeRate);
  const overpayUsd = round2(Math.max(0, paidUsd - safeDueUsd));

  let changeUsd = 0;
  let changeBs = 0;
  if (overpayUsd > 0.009) {
    if (preferredChangeCurrency === 'BS') {
      changeBs = round2(overpayUsd * safeRate);
    } else if (preferredChangeCurrency === 'MIXTO') {
      const whole = Math.floor(overpayUsd);
      changeUsd = round2(whole);
      changeBs = round2(Math.max(0, overpayUsd - whole) * safeRate);
    } else {
      changeUsd = overpayUsd;
    }
  }

  return {
    normalizedPayments: normalized,
    totalDueUsd: safeDueUsd,
    totalDueBs: safeDueBs,
    paidUsd,
    paidBs,
    remainingUsd,
    remainingBs,
    changeUsd,
    changeBs,
    creditAmountUsd,
    isFullyPaid: paidUsd + 0.009 >= safeDueUsd && normalized.length > 0,
  };
}

export function splitOrderEqual(
  order: PosOrder,
  parts: number,
  tipPercentOverride?: number
): Array<{ label: string; subtotalUsd: number; ivaUsd: number; tipUsd: number; totalUsd: number; totalBs: number }> {
  const safeParts = Math.min(20, Math.max(1, Math.floor(parts)));
  const totals =
    tipPercentOverride !== undefined
      ? computeOrderTotals(order.items, 0, tipPercentOverride, order.bcvRate)
      : {
          subtotalUsd: order.subtotalUsd,
          ivaUsd: order.ivaUsd,
          tipUsd: order.tipUsd,
          totalUsd: order.totalUsd,
        };
  const safeRate = Math.max(0.01, order.bcvRate || 1);
  const baseSub = round2(totals.subtotalUsd / safeParts);
  const baseIva = round2(totals.ivaUsd / safeParts);
  const baseTip = round2(totals.tipUsd / safeParts);

  return Array.from({ length: safeParts }, (_, idx) => {
    const isLast = idx === safeParts - 1;
    const sub = isLast ? round2(totals.subtotalUsd - baseSub * (safeParts - 1)) : baseSub;
    const iva = isLast ? round2(totals.ivaUsd - baseIva * (safeParts - 1)) : baseIva;
    const tip = isLast ? round2(totals.tipUsd - baseTip * (safeParts - 1)) : baseTip;
    const totalUsd = round2(sub + iva + tip);
    return {
      label: `Parte ${idx + 1} de ${safeParts}`,
      subtotalUsd: sub,
      ivaUsd: iva,
      tipUsd: tip,
      totalUsd,
      totalBs: round2(totalUsd * safeRate),
    };
  });
}

export function explodeOrderStockDeductions(
  items: PosOrderItem[],
  autoDeductBom: boolean,
  bomsByProductId: Record<string, BomFormula>,
  productsById: Record<string, Product>
): PosStockDeduction[] {
  const grouped = new Map<string, PosStockDeduction>();

  const add = (
    productId: string,
    sku: string,
    description: string,
    qty: number,
    movementType: 'SALIDA_POS' | 'SALIDA_RECETA_POS',
    sourceBomCode: string
  ) => {
    if (!productId || qty <= 0.00001) return;
    const prev = grouped.get(productId);
    if (!prev) {
      grouped.set(productId, {
        productId,
        sku,
        description,
        baseQty: round4(qty),
        movementType,
        sourceBomCode,
      });
    } else {
      const mergedMovementType = prev.movementType === 'SALIDA_POS' ? prev.movementType : movementType;
      const mergedBomCode = Array.from(
        new Set([prev.sourceBomCode, sourceBomCode].filter((c) => Boolean(c && c.trim())))
      )
        .join(', ')
        .slice(0, 40);
      grouped.set(productId, {
        ...prev,
        baseQty: round4(prev.baseQty + qty),
        movementType: mergedMovementType,
        sourceBomCode: mergedBomCode,
      });
    }
  };

  for (const item of items) {
    if (item.quantity <= 0.00001) continue;
    const bom = autoDeductBom ? bomsByProductId[item.productId] : undefined;
    if (bom && bom.active && bom.ingredients.length > 0) {
      const prod = productsById[item.productId];
      const salesFactor = prod?.salesToBaseFactor && prod.salesToBaseFactor > 0 ? prod.salesToBaseFactor : 1;
      const soldBase = item.quantity * salesFactor;
      const ratio = soldBase / Math.max(0.0001, bom.outputQty || 1);
      for (const ing of bom.ingredients) {
        const ingProd = productsById[ing.productId];
        const perBatchBase =
          ing.baseQuantity > 0
            ? ing.baseQuantity
            : ingProd
            ? convertToBaseQty(ing.quantity, ing.uom, ingProd)
            : ing.quantity;
        const scrap = 1 + Math.max(0, ing.scrapAllowancePercent || 0) / 100;
        add(
          ing.productId,
          ingProd?.sku || ing.productSku,
          ingProd?.description || ing.productName,
          perBatchBase * ratio * scrap,
          'SALIDA_RECETA_POS',
          bom.bomCode
        );
      }
    } else {
      const prod = productsById[item.productId];
      const salesFactor = prod?.salesToBaseFactor && prod.salesToBaseFactor > 0 ? prod.salesToBaseFactor : 1;
      add(
        item.productId,
        prod?.sku || item.sku,
        prod?.description || item.description,
        item.quantity * salesFactor,
        'SALIDA_POS',
        ''
      );
    }
  }

  return Array.from(grouped.values());
}

export function computeShiftCloseSummary(
  shift: PosShift,
  shiftOrders: PosOrder[],
  declaredTotals: Record<string, number>
): PosShiftCloseSummary {
  const paidOrders = shiftOrders.filter((o) => o.status === 'COBRADA');
  const voidedCount = shiftOrders.filter((o) => o.status === 'ANULADA').length;

  const usdByMethod: Record<string, number> = {};
  const bsByMethod: Record<string, number> = {};
  for (const m of POS_PAYMENT_METHODS) {
    usdByMethod[m.code] = 0;
    bsByMethod[m.code] = 0;
  }

  let changeGivenUsd = 0;
  let changeGivenBs = 0;
  let grossSalesUsd = 0;

  for (const order of paidOrders) {
    grossSalesUsd += order.totalUsd || 0;
    changeGivenUsd += order.changeUsd || 0;
    changeGivenBs += order.changeBs || 0;
    for (const pay of order.payments || []) {
      const code = pay.method as PosPaymentMethod;
      usdByMethod[code] = round2((usdByMethod[code] || 0) + (pay.amountUsd || 0));
      if (isBolivarPaymentMethod(code)) {
        const bsVal =
          pay.amountBs > 0 ? pay.amountBs : (pay.amountUsd || 0) * Math.max(0.01, order.bcvRate || 1);
        bsByMethod[code] = round2((bsByMethod[code] || 0) + bsVal);
      }
    }
  }

  const expectedCashUsdDrawer = round2(
    Math.max(0, (shift.openingCashUsd || 0) + (usdByMethod.EFECTIVO_USD || 0) - changeGivenUsd)
  );
  const expectedCashBsDrawer = round2(
    Math.max(0, (shift.openingCashBs || 0) + (bsByMethod.EFECTIVO_BS || 0) - changeGivenBs)
  );

  const expectedTotals: Record<string, number> = {
    EFECTIVO_USD: expectedCashUsdDrawer,
    EFECTIVO_BS: expectedCashBsDrawer,
    PAGO_MOVIL: round2(bsByMethod.PAGO_MOVIL || 0),
    PUNTO_BS: round2(bsByMethod.PUNTO_BS || 0),
    BIOPAGO: round2(bsByMethod.BIOPAGO || 0),
    ZELLE: round2(usdByMethod.ZELLE || 0),
    CREDITO: round2(usdByMethod.CREDITO || 0),
  };

  let diffUsd = 0;
  let diffBs = 0;
  const cleanDeclared: Record<string, number> = {};
  for (const m of POS_PAYMENT_METHODS) {
    const decl = round2(Math.max(0, declaredTotals[m.code] || 0));
    cleanDeclared[m.code] = decl;
    const exp = expectedTotals[m.code] || 0;
    if (m.isBolivarMethod) {
      diffBs += decl - exp;
    } else {
      diffUsd += decl - exp;
    }
  }

  return {
    expectedTotals,
    declaredTotals: cleanDeclared,
    expectedCashUsdDrawer,
    expectedCashBsDrawer,
    differenceUsd: round2(diffUsd),
    differenceBs: round2(diffBs),
    grossSalesUsd: round2(grossSalesUsd),
    ticketsCount: paidOrders.length,
    voidedCount,
  };
}
