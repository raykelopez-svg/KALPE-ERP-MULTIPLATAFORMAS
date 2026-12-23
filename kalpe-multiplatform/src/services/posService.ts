import type { User } from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  getDocs,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Firestore,
} from 'firebase/firestore';
import { getNextAtomicCorrelativeCloud } from '../lib/cloudFunctionsService';
import { escapeHtml, printHtmlDocument, todayIso } from '../lib/formatters';
import type { ClientSite, Company, Product } from '../lib/types';
import { allocateBatchesFefo, type BomFormula, type InventoryBatch } from '../types/industrial';
import {
  POS_NON_FISCAL_LEGEND,
  POS_PAYMENT_METHODS,
  type PosKdsItemStatus,
  type PosKdsStation,
  type PosOrder,
  type PosOrderChannel,
  type PosOrderItem,
  type PosPaymentLine,
  type PosShift,
  type PosTable,
  type PosTableZone,
} from '../types/pos';
import {
  computeLineNetUsd,
  computeMixedPayments,
  computeOrderTotals,
  computeShiftCloseSummary,
  explodeOrderStockDeductions,
  isBolivarPaymentMethod,
  round2,
  type PosShiftCloseSummary,
} from '../utils/posCalculator';

function wsDoc(db: Firestore, workspaceId: string, colName: string, docId: string) {
  return doc(db, 'workspaces', workspaceId, colName, docId);
}

function wsCol(db: Firestore, workspaceId: string, colName: string) {
  return collection(db, 'workspaces', workspaceId, colName);
}

function actorOf(user: User): string {
  return (user.displayName || user.email || 'Caja POS').slice(0, 100);
}

function addDaysIso(isoDate: string, days: number): string {
  const safeDays = Math.max(0, Math.round(days || 0));
  if (safeDays === 0) return isoDate;
  const [y, m, d] = isoDate.split('-').map((n) => parseInt(n, 10));
  if (!y || !m || !d) return isoDate;
  return new Date(Date.UTC(y, m - 1, d + safeDays)).toISOString().slice(0, 10);
}

function fallbackPosCode(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 4).toUpperCase();
  return `${prefix}-${todayIso().slice(0, 4)}-${Date.now().toString(36).slice(-5).toUpperCase()}${rand}`.slice(0, 40);
}

function sanitizeReturnableSkuId(sku: string): string {
  return sku.trim().toUpperCase().replace(/[^A-Za-z0-9_-]/g, '_') || 'ENV';
}

export async function openPosShift(
  db: Firestore,
  workspaceId: string,
  user: User,
  input: {
    companyId: string;
    registerName: string;
    bcvRate: number;
    openingCashUsd: number;
    openingCashBs: number;
    existingShiftsCount: number;
    notes?: string;
  }
): Promise<PosShift> {
  if (!input.companyId) throw new Error('Empresa activa requerida.');
  if (input.bcvRate <= 0) throw new Error('Tasa BCV debe ser mayor a cero.');
  const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'POS_SHIFT', 'CAJA');
  const shiftCode = (correlative?.code || fallbackPosCode('CAJA')).slice(0, 40);
  const ref = doc(wsCol(db, workspaceId, 'pos_shifts'));
  const openedAt = new Date().toISOString();
  const cashierName = actorOf(user);
  const registerName = (input.registerName || 'Caja 1').trim().slice(0, 60);

  const payload = {
    userId: user.uid,
    companyId: input.companyId,
    shiftCode,
    registerName,
    cashierUid: user.uid,
    cashierName,
    bcvRateAtOpen: input.bcvRate,
    openingCashUsd: round2(Math.max(0, input.openingCashUsd)),
    openingCashBs: round2(Math.max(0, input.openingCashBs)),
    status: 'ABIERTA',
    expectedTotals: {},
    declaredTotals: {},
    differenceUsd: 0,
    differenceBs: 0,
    ticketsCount: 0,
    voidedCount: 0,
    openedAt,
    closedAt: '',
    notes: (input.notes || '').trim().slice(0, 300),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  await setDoc(ref, payload);
  return { id: ref.id, ...payload };
}

export async function closePosShiftZ(
  db: Firestore,
  workspaceId: string,
  user: User,
  shift: PosShift,
  shiftOrders: PosOrder[],
  declaredTotals: Record<string, number>,
  bcvRate: number,
  notes = ''
): Promise<PosShiftCloseSummary> {
  if (shift.status !== 'ABIERTA') throw new Error('Este turno de caja ya fue cerrado.');
  const openOrders = shiftOrders.filter(
    (o) =>
      (o.shiftId === shift.id || !o.shiftId) &&
      (o.status === 'ABIERTA' || o.status === 'EN_COCINA')
  );
  if (openOrders.length > 0) {
    throw new Error(
      `No puedes cerrar la caja: quedan ${openOrders.length} ticket(s)/mesa(s) abierta(s) o en cocina por cobrar o cancelar.`
    );
  }
  const summary = computeShiftCloseSummary(shift, shiftOrders, declaredTotals);
  const creditSalesUsd = round2(summary.expectedTotals.CREDITO || 0);
  const cashAndBankSalesUsd = round2(Math.max(0, summary.grossSalesUsd - creditSalesUsd));
  const batch = writeBatch(db);
  const closedAt = new Date().toISOString();

  batch.update(wsDoc(db, workspaceId, 'pos_shifts', shift.id), {
    status: 'CERRADA',
    expectedTotals: summary.expectedTotals,
    declaredTotals: summary.declaredTotals,
    differenceUsd: summary.differenceUsd,
    differenceBs: summary.differenceBs,
    ticketsCount: summary.ticketsCount,
    voidedCount: summary.voidedCount,
    closedAt,
    notes: (notes || shift.notes || '').trim().slice(0, 300),
    updatedAt: serverTimestamp(),
  });

  if (cashAndBankSalesUsd > 0.009) {
    const accRef = doc(wsCol(db, workspaceId, 'accounting_entries'));
    batch.set(accRef, {
      userId: user.uid,
      companyId: shift.companyId,
      entryDate: todayIso(),
      entryType: 'INGRESO',
      category: 'VENTA_POS',
      concept: `Cierre Z ${shift.shiftCode} (${summary.ticketsCount} tickets contado)`.slice(0, 200),
      documentRef: shift.shiftCode,
      paymentMethod: 'MIXTO',
      amountUsd: cashAndBankSalesUsd,
      bcvRate: Math.max(0.01, bcvRate || 1),
      linkedServiceId: shift.id,
      notes: `Dif. USD ${summary.differenceUsd} / Dif. Bs ${summary.differenceBs}`.slice(0, 300),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  return summary;
}

export async function savePosTable(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    id?: string;
    tableCode: string;
    name: string;
    zone: PosTableZone;
    capacity: number;
    notes?: string;
  }
): Promise<string> {
  const cleanCode = input.tableCode.trim().toUpperCase().slice(0, 30);
  const cleanName = input.name.trim().slice(0, 60);
  if (!cleanCode || !cleanName) throw new Error('Código y nombre de mesa requeridos.');
  const capacity = Math.min(50, Math.max(1, Math.round(input.capacity || 4)));

  if (!input.id) {
    const ref = doc(wsCol(db, workspaceId, 'pos_tables'));
    await setDoc(ref, {
      userId: user.uid,
      companyId,
      tableCode: cleanCode,
      name: cleanName,
      zone: input.zone,
      capacity,
      status: 'LIBRE',
      activeOrderId: '',
      activeOrderTotalUsd: 0,
      notes: (input.notes || '').trim().slice(0, 240),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    return ref.id;
  }

  await updateDoc(wsDoc(db, workspaceId, 'pos_tables', input.id), {
    tableCode: cleanCode,
    name: cleanName,
    zone: input.zone,
    capacity,
    notes: (input.notes || '').trim().slice(0, 240),
    updatedAt: serverTimestamp(),
  });
  return input.id;
}

export async function deletePosTable(
  db: Firestore,
  workspaceId: string,
  table: PosTable
): Promise<void> {
  if (table.status !== 'LIBRE' || table.activeOrderId) {
    throw new Error('No puedes eliminar una mesa con cuenta activa.');
  }
  await deleteDoc(wsDoc(db, workspaceId, 'pos_tables', table.id));
}

export async function sendOrUpdateTableOrder(
  db: Firestore,
  workspaceId: string,
  user: User,
  input: {
    existingOrder?: PosOrder | null;
    companyId: string;
    shiftId: string;
    table?: PosTable | null;
    orderChannel: PosOrderChannel;
    customerName: string;
    customerRif: string;
    items: PosOrderItem[];
    ticketDiscountPercent: number;
    tipPercent: number;
    bcvRate: number;
    existingOrdersCount: number;
    sendToKitchen: boolean;
    notes?: string;
  }
): Promise<PosOrder> {
  if (!input.shiftId) throw new Error('Debes tener un Turno de Caja abierto.');
  if (!input.items.length) throw new Error('Agrega al menos un producto.');

  const prepared = input.items.map((it) => ({
    ...it,
    lineTotalUsd: computeLineNetUsd(it),
    kdsStatus: it.kdsStatus || 'PENDIENTE',
  }));
  const totals = computeOrderTotals(
    prepared,
    input.ticketDiscountPercent,
    input.tipPercent,
    input.bcvRate
  );
  const newStatus = input.sendToKitchen ? 'EN_COCINA' : 'ABIERTA';
  let ticketCode = input.existingOrder?.ticketCode || '';
  if (!ticketCode) {
    const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'POS_ORDER', 'TK');
    ticketCode = (correlative?.code || fallbackPosCode('TK')).slice(0, 40);
  }
  const actor = actorOf(user);
  const orderRef = input.existingOrder?.id
    ? wsDoc(db, workspaceId, 'pos_orders', input.existingOrder.id)
    : doc(wsCol(db, workspaceId, 'pos_orders'));

  const batch = writeBatch(db);
  const cleanCust = (input.customerName || 'Cliente Contado').trim().slice(0, 120);

  if (!input.existingOrder?.id) {
    batch.set(orderRef, {
      userId: user.uid,
      companyId: input.companyId,
      shiftId: input.shiftId,
      ticketCode,
      orderChannel: input.orderChannel,
      tableId: input.table?.id || '',
      tableName: input.table?.name || '',
      cashierName: actor,
      waiterName: actor,
      customerName: cleanCust,
      customerRif: (input.customerRif || '').trim().slice(0, 30),
      creditClientId: '',
      items: prepared,
      subtotalUsd: totals.subtotalUsd,
      ivaUsd: totals.ivaUsd,
      tipUsd: totals.tipUsd,
      totalUsd: totals.totalUsd,
      bcvRate: Math.max(0.01, input.bcvRate || 1),
      payments: [],
      changeUsd: 0,
      changeBs: 0,
      status: newStatus,
      voidReason: '',
      isNonFiscalNotice: true,
      notes: (input.notes || '').trim().slice(0, 300),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } else {
    batch.update(orderRef, {
      items: prepared,
      subtotalUsd: totals.subtotalUsd,
      ivaUsd: totals.ivaUsd,
      tipUsd: totals.tipUsd,
      totalUsd: totals.totalUsd,
      bcvRate: Math.max(0.01, input.bcvRate || 1),
      customerName: cleanCust,
      customerRif: (input.customerRif || '').trim().slice(0, 30),
      status: newStatus,
      notes: (input.notes || '').trim().slice(0, 300),
      updatedAt: serverTimestamp(),
    });
  }

  if (input.table?.id) {
    batch.update(wsDoc(db, workspaceId, 'pos_tables', input.table.id), {
      status: 'OCUPADA',
      activeOrderId: orderRef.id,
      activeOrderTotalUsd: totals.totalUsd,
      updatedAt: serverTimestamp(),
    });
  }

  await batch.commit();
  return {
    id: orderRef.id,
    userId: input.existingOrder?.userId || user.uid,
    companyId: input.companyId,
    shiftId: input.shiftId,
    ticketCode,
    orderChannel: input.orderChannel,
    tableId: input.table?.id || '',
    tableName: input.table?.name || '',
    cashierName: input.existingOrder?.cashierName || actor,
    waiterName: input.existingOrder?.waiterName || actor,
    customerName: cleanCust,
    customerRif: (input.customerRif || '').trim().slice(0, 30),
    items: prepared,
    subtotalUsd: totals.subtotalUsd,
    ivaUsd: totals.ivaUsd,
    tipUsd: totals.tipUsd,
    totalUsd: totals.totalUsd,
    bcvRate: Math.max(0.01, input.bcvRate || 1),
    payments: [],
    changeUsd: 0,
    changeBs: 0,
    status: newStatus,
    voidReason: '',
    isNonFiscalNotice: true,
    notes: (input.notes || '').trim().slice(0, 300),
  };
}

export async function advanceKdsItemStatus(
  db: Firestore,
  workspaceId: string,
  order: PosOrder,
  itemIndex: number,
  newStatus: PosKdsItemStatus
): Promise<void> {
  const nextItems = order.items.map((item, idx) =>
    idx === itemIndex ? { ...item, kdsStatus: newStatus } : item
  );
  await updateDoc(wsDoc(db, workspaceId, 'pos_orders', order.id), {
    items: nextItems,
    updatedAt: serverTimestamp(),
  });
}

export async function markTablePorCobrar(
  db: Firestore,
  workspaceId: string,
  tableId: string
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'pos_tables', tableId), {
    status: 'POR_COBRAR',
    updatedAt: serverTimestamp(),
  });
}

export async function checkoutPosOrderAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  input: {
    company: Company;
    shift: PosShift;
    existingOrder?: PosOrder | null;
    table?: PosTable | null;
    orderChannel: PosOrderChannel;
    customerName: string;
    customerRif: string;
    creditClient?: ClientSite | null;
    items: PosOrderItem[];
    ticketDiscountPercent: number;
    tipPercent: number;
    bcvRate: number;
    payments: PosPaymentLine[];
    preferredChangeCurrency: 'USD' | 'BS' | 'MIXTO';
    productsById: Record<string, Product>;
    bomsByProductId: Record<string, BomFormula>;
    allBatches: InventoryBatch[];
    returnableActive: boolean;
    existingOrdersCount: number;
    notes?: string;
  }
): Promise<PosOrder> {
  if (input.shift.status !== 'ABIERTA') throw new Error('Debes abrir un Turno de Caja antes de cobrar.');
  if (!input.items.length) throw new Error('El carrito está vacío.');

  const cleanItems = input.items.map((it) => ({ ...it, lineTotalUsd: computeLineNetUsd(it) }));
  const totals = computeOrderTotals(cleanItems, input.ticketDiscountPercent, input.tipPercent, input.bcvRate);
  const settlement = computeMixedPayments(
    totals.totalUsd,
    input.bcvRate,
    input.payments,
    input.preferredChangeCurrency
  );
  if (!settlement.isFullyPaid) {
    throw new Error(
      `El monto abonado ($${settlement.paidUsd.toFixed(2)}) no cubre el total ($${totals.totalUsd.toFixed(2)}).`
    );
  }

  if (settlement.creditAmountUsd > 0.009) {
    if (!input.creditClient?.id) throw new Error('Selecciona un cliente registrado para pagos a Crédito.');
    if (input.creditClient.creditBlocked) {
      throw new Error(`El cliente ${input.creditClient.name} tiene el crédito bloqueado.`);
    }
    if ((input.creditClient.creditLimitUsd || 0) > 0) {
      if (
        (input.creditClient.currentBalanceUsd || 0) + settlement.creditAmountUsd >
        (input.creditClient.creditLimitUsd || 0) + 0.01
      ) {
        throw new Error(`Límite de crédito excedido para ${input.creditClient.name}.`);
      }
    }
  }

  const deductions = explodeOrderStockDeductions(
    cleanItems,
    Boolean(input.company.posAutoDeductBom),
    input.bomsByProductId,
    input.productsById
  );

  const today = todayIso();
  const batchAllocations = new Map<string, Array<{ batchId: string; batchCode: string; availableQty: number; takeQty: number }>>();
  for (const ded of deductions) {
    const prod = input.productsById[ded.productId];
    if (prod?.requiresBatchControl && input.allBatches.some((b) => b.productId === ded.productId)) {
      const alloc = allocateBatchesFefo(input.allBatches, ded.productId, ded.baseQty, undefined, today);
      if (!input.company.posAllowNegativeStockOverride && alloc.missingBaseQty > 0.0001) {
        throw new Error(`Lote FEFO aprobado insuficiente para ${ded.sku} (faltan ${alloc.missingBaseQty.toFixed(2)}).`);
      }
      batchAllocations.set(
        ded.productId,
        alloc.allocations.map((s) => ({
          batchId: s.batch.id,
          batchCode: s.batch.batchCode,
          availableQty: s.batch.availableQty,
          takeQty: s.takeBaseQty,
        }))
      );
    }
  }

  let ticketCode = input.existingOrder?.ticketCode || '';
  if (!ticketCode) {
    const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'POS_ORDER', 'TK');
    ticketCode = (correlative?.code || fallbackPosCode('TK')).slice(0, 40);
  }
  const orderRef = input.existingOrder?.id
    ? wsDoc(db, workspaceId, 'pos_orders', input.existingOrder.id)
    : doc(wsCol(db, workspaceId, 'pos_orders'));
  const actor = actorOf(user);
  const cleanCust = (input.creditClient?.name || input.customerName || 'Cliente Contado').trim().slice(0, 120);
  const cleanRif = (input.creditClient?.rif || input.customerRif || '').trim().slice(0, 30);

  const batchTakeById = new Map<string, number>();
  for (const allocs of batchAllocations.values()) {
    for (const a of allocs) {
      batchTakeById.set(a.batchId, (batchTakeById.get(a.batchId) || 0) + a.takeQty);
    }
  }

  const groupedReturnables = new Map<string, number>();
  if (input.returnableActive && input.creditClient?.id) {
    for (const rItem of cleanItems) {
      const cleanSku = (rItem.returnableSku || '').trim().toUpperCase().slice(0, 40);
      const qty = Math.round(Number(rItem.returnableQty || 0));
      if (qty > 0 && cleanSku) {
        groupedReturnables.set(cleanSku, (groupedReturnables.get(cleanSku) || 0) + qty);
      }
    }
  }

  await runTransaction(db, async (tx) => {
    const prodSnaps = await Promise.all(
      deductions.map(async (ded) => ({
        ded,
        snap: await tx.get(wsDoc(db, workspaceId, 'products', ded.productId)),
      }))
    );

    const batchSnaps = await Promise.all(
      Array.from(batchTakeById.entries()).map(async ([batchId, takeQty]) => {
        const ref = wsDoc(db, workspaceId, 'inventory_batches', batchId);
        return { batchId, ref, takeQty, snap: await tx.get(ref) };
      })
    );

    const containerSnaps = await Promise.all(
      Array.from(groupedReturnables.entries()).map(async ([sku, totalQty]) => {
        const ref = wsDoc(
          db,
          workspaceId,
          'returnable_containers',
          `${input.creditClient!.id}_${sanitizeReturnableSkuId(sku)}`
        );
        return { sku, totalQty, ref, snap: await tx.get(ref) };
      })
    );

    const existingOrderSnap = input.existingOrder?.id ? await tx.get(orderRef) : null;

    const creditClientSnap =
      settlement.creditAmountUsd > 0.009 && input.creditClient?.id
        ? await tx.get(wsDoc(db, workspaceId, 'clients', input.creditClient.id))
        : null;

    if (existingOrderSnap) {
      if (!existingOrderSnap.exists()) {
        throw new Error('La orden POS ya no existe.');
      }
      const liveStatus = String(existingOrderSnap.data()?.status || '');
      if (liveStatus === 'COBRADA' || liveStatus === 'ANULADA') {
        throw new Error(`Esta orden POS ya fue procesada (${liveStatus}).`);
      }
    }

    if (creditClientSnap && input.creditClient) {
      const cData = creditClientSnap.data();
      const blocked = Boolean(cData?.creditBlocked ?? input.creditClient.creditBlocked);
      if (blocked) {
        throw new Error(`El cliente ${input.creditClient.name} tiene el crédito bloqueado.`);
      }
      const curBal = Number(cData?.currentBalanceUsd ?? input.creditClient.currentBalanceUsd ?? 0);
      const limit = Number(cData?.creditLimitUsd ?? input.creditClient.creditLimitUsd ?? 0);
      if (limit > 0 && curBal + settlement.creditAmountUsd > limit + 0.01) {
        throw new Error(`Límite de crédito excedido para ${input.creditClient.name}.`);
      }
    }

    for (const { ded, snap } of prodSnaps) {
      const curr = Number(snap.data()?.currentStock ?? 0);
      if (!input.company.posAllowNegativeStockOverride && curr + 0.0001 < ded.baseQty) {
        throw new Error(
          `Stock insuficiente para ${ded.sku} (${ded.description}): disponible ${curr.toFixed(2)}, requerido ${ded.baseQty.toFixed(2)}.`
        );
      }
    }

    const resolvedBatches = batchSnaps.map(({ batchId, ref, takeQty, snap }) => {
      if (!snap.exists()) throw new Error(`Lote ${batchId} ya no existe.`);
      const bData = snap.data() || {};
      const batchCode = String(bData.batchCode || batchId);
      const qa = String(bData.qaStatus || 'APROBADO');
      if (qa !== 'APROBADO') throw new Error(`Lote ${batchCode} no está APROBADO (${qa}).`);
      const exp = String(bData.expirationDate || '');
      if (exp && exp < today) throw new Error(`Lote ${batchCode} vencido (${exp}).`);
      const avail = Number(bData.availableQty ?? 0);
      if (!input.company.posAllowNegativeStockOverride && avail + 0.0001 < takeQty) {
        throw new Error(`Stock insuficiente en lote ${batchCode}.`);
      }
      return { ref, takeQty, avail };
    });

    for (const { ded, snap } of prodSnaps) {
      const curr = Number(snap.data()?.currentStock ?? 0);
      const unitCost = Number(snap.data()?.averageCostUsd ?? 0);
      const nextStock = Math.max(0, curr - ded.baseQty);
      tx.update(snap.ref, {
        currentStock: nextStock,
        updatedAt: serverTimestamp(),
      });

      const allocs = batchAllocations.get(ded.productId) || [];
      const kdxRef = doc(wsCol(db, workspaceId, 'kardex'));
      const batchCode = allocs.map((a) => a.batchCode).join(', ').slice(0, 80);
      tx.set(kdxRef, {
        userId: user.uid,
        companyId: input.company.id,
        productId: ded.productId,
        productSku: ded.sku,
        productName: ded.description.slice(0, 160),
        movementType: ded.movementType,
        documentRef: ticketCode,
        quantity: ded.baseQty,
        unitCostUsd: unitCost,
        resultingStock: nextStock,
        notes: (ded.sourceBomCode ? `POS receta ${ded.sourceBomCode}` : 'Venta POS').slice(0, 240),
        actorName: actor,
        ...(batchCode ? { batchCode } : {}),
        createdAt: serverTimestamp(),
      });
    }

    for (const { ref, takeQty, avail } of resolvedBatches) {
      tx.update(ref, {
        availableQty: Math.max(0, avail - takeQty),
        updatedAt: serverTimestamp(),
      });
    }

    for (const { sku, totalQty, ref, snap } of containerSnaps) {
      const client = input.creditClient!;
      const prevBal = snap.exists() ? Number(snap.data()?.balanceQty ?? 0) : 0;
      if (!snap.exists()) {
        tx.set(ref, {
          userId: user.uid,
          companyId: input.company.id,
          clientId: client.id,
          clientName: client.name.slice(0, 120),
          containerSku: sku,
          containerName: `Envase ${sku}`.slice(0, 120),
          balanceQty: Math.round(prevBal + totalQty),
          unitDepositUsd: 0,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      } else {
        tx.update(ref, { balanceQty: Math.round(prevBal + totalQty), updatedAt: serverTimestamp() });
      }
      const movRef = doc(wsCol(db, workspaceId, 'container_movements'));
      tx.set(movRef, {
        userId: user.uid,
        companyId: input.company.id,
        clientId: client.id,
        containerSku: sku,
        movementType: 'ENTREGA_LLENO',
        quantity: totalQty,
        createdAt: serverTimestamp(),
      });
    }

    if (settlement.creditAmountUsd > 0.009 && input.creditClient?.id && creditClientSnap) {
      const client = input.creditClient;
      const curBal = Number(creditClientSnap.data()?.currentBalanceUsd ?? client.currentBalanceUsd ?? 0);
      const creditUsd = round2(settlement.creditAmountUsd);
      const nextBal = round2(curBal + creditUsd);
      tx.update(creditClientSnap.ref, {
        currentBalanceUsd: nextBal,
        updatedAt: serverTimestamp(),
      });

      const invRef = doc(wsCol(db, workspaceId, 'client_invoices'));
      const invClientName = (client.name || cleanCust || 'Cliente POS').trim().slice(0, 120);
      tx.set(invRef, {
        userId: user.uid,
        companyId: input.company.id,
        invoiceNumber: `FAC-POS-${ticketCode}`.slice(0, 40),
        controlNumber: `CTRL-${ticketCode}`.slice(0, 40),
        salesOpportunityId: orderRef.id,
        salesProposalCode: ticketCode.slice(0, 40),
        clientName: invClientName.length >= 2 ? invClientName : 'Cliente POS',
        clientRif: (client.rif || cleanRif || '').trim().slice(0, 30),
        issueDate: today,
        dueDate: addDaysIso(today, client.creditDays || 0),
        items: cleanItems.slice(0, 200),
        subtotalUsd: creditUsd,
        ivaPercent: 0,
        ivaUsd: 0,
        totalUsd: creditUsd,
        collectedUsd: 0,
        bcvRate: Math.max(0.01, input.bcvRate || 1),
        status: 'EMITIDA',
        paymentMethod: 'CREDITO_POS',
        paymentRef: ticketCode.slice(0, 120),
        notes: `Crédito POS ${ticketCode}`.slice(0, 300),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    const creditClientIdToSave =
      settlement.creditAmountUsd > 0.009 && input.creditClient?.id ? input.creditClient.id : '';

    if (!input.existingOrder?.id) {
      tx.set(orderRef, {
        userId: user.uid,
        companyId: input.company.id,
        shiftId: input.shift.id,
        ticketCode,
        orderChannel: input.orderChannel,
        tableId: input.table?.id || '',
        tableName: input.table?.name || '',
        cashierName: actor,
        waiterName: actor,
        customerName: cleanCust,
        customerRif: cleanRif,
        creditClientId: creditClientIdToSave,
        items: cleanItems,
        subtotalUsd: totals.subtotalUsd,
        ivaUsd: totals.ivaUsd,
        tipUsd: totals.tipUsd,
        totalUsd: totals.totalUsd,
        bcvRate: Math.max(0.01, input.bcvRate || 1),
        payments: settlement.normalizedPayments,
        changeUsd: settlement.changeUsd,
        changeBs: settlement.changeBs,
        status: 'COBRADA',
        voidReason: '',
        isNonFiscalNotice: true,
        notes: (input.notes || '').trim().slice(0, 300),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      tx.update(orderRef, {
        items: cleanItems,
        subtotalUsd: totals.subtotalUsd,
        ivaUsd: totals.ivaUsd,
        tipUsd: totals.tipUsd,
        totalUsd: totals.totalUsd,
        bcvRate: Math.max(0.01, input.bcvRate || 1),
        customerName: cleanCust,
        customerRif: cleanRif,
        creditClientId: creditClientIdToSave,
        payments: settlement.normalizedPayments,
        changeUsd: settlement.changeUsd,
        changeBs: settlement.changeBs,
        status: 'COBRADA',
        isNonFiscalNotice: true,
        notes: (input.notes || '').trim().slice(0, 300),
        updatedAt: serverTimestamp(),
      });
    }

    if (input.table?.id) {
      tx.update(wsDoc(db, workspaceId, 'pos_tables', input.table.id), {
        status: 'LIBRE',
        activeOrderId: '',
        activeOrderTotalUsd: 0,
        updatedAt: serverTimestamp(),
      });
    }
  });

  return {
    id: orderRef.id,
    userId: input.existingOrder?.userId || user.uid,
    companyId: input.company.id,
    shiftId: input.shift.id,
    ticketCode,
    orderChannel: input.orderChannel,
    tableId: input.table?.id || '',
    tableName: input.table?.name || '',
    cashierName: actor,
    waiterName: input.existingOrder?.waiterName || actor,
    customerName: cleanCust,
    customerRif: cleanRif,
    creditClientId:
      settlement.creditAmountUsd > 0.009 && input.creditClient?.id ? input.creditClient.id : '',
    items: cleanItems,
    subtotalUsd: totals.subtotalUsd,
    ivaUsd: totals.ivaUsd,
    tipUsd: totals.tipUsd,
    totalUsd: totals.totalUsd,
    bcvRate: Math.max(0.01, input.bcvRate || 1),
    payments: settlement.normalizedPayments,
    changeUsd: settlement.changeUsd,
    changeBs: settlement.changeBs,
    status: 'COBRADA',
    voidReason: '',
    isNonFiscalNotice: true,
    notes: (input.notes || '').trim().slice(0, 300),
  };
}

export async function voidPaidPosOrderAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  company: Company,
  order: PosOrder,
  voidReason: string,
  productsById: Record<string, Product>,
  bomsByProductId: Record<string, BomFormula>
): Promise<void> {
  const cleanReason = voidReason.trim().slice(0, 240);
  if (cleanReason.length < 3) throw new Error('Indica el motivo de anulación (mínimo 3 caracteres).');
  if (order.status !== 'COBRADA') throw new Error('Solo se pueden anular tickets en estado COBRADA.');

  const deductions = explodeOrderStockDeductions(
    order.items,
    Boolean(company.posAutoDeductBom),
    bomsByProductId,
    productsById
  );
  const creditPaidUsd = round2(
    (order.payments || [])
      .filter((p) => p.method === 'CREDITO')
      .reduce((acc, p) => acc + Number(p.amountUsd || 0), 0)
  );
  let targetClientId = (order.creditClientId || '').trim();
  const invoiceIdsToVoid: string[] = [];

  if (creditPaidUsd > 0.009) {
    if (!targetClientId) {
      const clientsSnap = await getDocs(
        query(wsCol(db, workspaceId, 'clients'), where('companyId', '==', order.companyId))
      );
      const rifLower = (order.customerRif || '').trim().toLowerCase();
      const nameLower = (order.customerName || '').trim().toLowerCase();
      const matched = clientsSnap.docs.find((d) => {
        const dRif = String(d.data().rif || '').trim().toLowerCase();
        const dName = String(d.data().name || '').trim().toLowerCase();
        return (
          (rifLower && dRif === rifLower) ||
          (nameLower && nameLower !== 'cliente contado' && dName === nameLower)
        );
      });
      if (matched) targetClientId = matched.id;
    }

    const invSnap = await getDocs(
      query(wsCol(db, workspaceId, 'client_invoices'), where('paymentRef', '==', order.ticketCode))
    );
    invSnap.docs.forEach((d) => {
      const data = d.data();
      if (
        data.companyId === order.companyId &&
        data.paymentMethod === 'CREDITO_POS' &&
        data.paymentRef === order.ticketCode
      ) {
        const invStatus = String(data.status || '');
        const collected = Number(data.collectedUsd || 0);
        if (invStatus !== 'EMITIDA' || collected > 0.0001) {
          throw new Error(
            `No puedes anular el ticket ${order.ticketCode}: la factura a crédito POS asociada ya tiene abonos o cambió de estado (${invStatus}).`
          );
        }
        invoiceIdsToVoid.push(d.id);
      }
    });
  }

  const actor = actorOf(user);

  await runTransaction(db, async (tx) => {
    const orderRef = wsDoc(db, workspaceId, 'pos_orders', order.id);
    const orderSnap = await tx.get(orderRef);
    const snaps = await Promise.all(
      deductions.map(async (ded) => ({
        ded,
        snap: await tx.get(wsDoc(db, workspaceId, 'products', ded.productId)),
      }))
    );
    const invoiceSnaps = await Promise.all(
      invoiceIdsToVoid.map(async (invId) => ({
        invId,
        snap: await tx.get(wsDoc(db, workspaceId, 'client_invoices', invId)),
      }))
    );
    const clientSnap =
      creditPaidUsd > 0.009 && targetClientId
        ? await tx.get(wsDoc(db, workspaceId, 'clients', targetClientId))
        : null;

    if (!orderSnap.exists()) {
      throw new Error('La orden POS ya no existe.');
    }
    const liveStatus = String(orderSnap.data()?.status || '');
    if (liveStatus !== 'COBRADA') {
      throw new Error(`Solo se pueden anular tickets en estado COBRADA (estado actual: ${liveStatus}).`);
    }

    for (const { snap } of invoiceSnaps) {
      if (snap.exists()) {
        const data = snap.data() || {};
        const invStatus = String(data.status || '');
        const collected = Number(data.collectedUsd || 0);
        if (invStatus !== 'EMITIDA' || collected > 0.0001) {
          throw new Error(
            `No puedes anular el ticket ${order.ticketCode}: la factura a crédito POS asociada ya tiene abonos o cambió de estado (${invStatus}).`
          );
        }
      }
    }

    tx.update(orderRef, {
      status: 'ANULADA',
      voidReason: cleanReason,
      notes: `Anulado por ${actor}: ${cleanReason}`.slice(0, 300),
      updatedAt: serverTimestamp(),
    });

    if (clientSnap && clientSnap.exists()) {
      const curBal = Number(clientSnap.data()?.currentBalanceUsd ?? 0);
      const nextBal = Math.max(0, round2(curBal - creditPaidUsd));
      tx.update(clientSnap.ref, {
        currentBalanceUsd: nextBal,
        updatedAt: serverTimestamp(),
      });
    }

    for (const { invId } of invoiceSnaps) {
      tx.update(wsDoc(db, workspaceId, 'client_invoices', invId), {
        status: 'ANULADA',
        notes: `Anulada por reverso de ticket POS ${order.ticketCode}`.slice(0, 300),
        updatedAt: serverTimestamp(),
      });
    }

    for (const { ded, snap } of snaps) {
      if (!snap.exists()) continue;
      const curr = Number(snap.data()?.currentStock ?? 0);
      const unitCost = Number(snap.data()?.averageCostUsd ?? 0);
      const nextStock = curr + ded.baseQty;
      tx.update(snap.ref, { currentStock: nextStock, updatedAt: serverTimestamp() });
      const kdxRef = doc(wsCol(db, workspaceId, 'kardex'));
      tx.set(kdxRef, {
        userId: user.uid,
        companyId: order.companyId,
        productId: ded.productId,
        productSku: ded.sku,
        productName: ded.description.slice(0, 160),
        movementType: 'REVERSO_POS',
        documentRef: order.ticketCode,
        quantity: ded.baseQty,
        unitCostUsd: unitCost,
        resultingStock: nextStock,
        notes: `Anulación POS: ${cleanReason}`.slice(0, 240),
        actorName: actor,
        createdAt: serverTimestamp(),
      });
    }
  });
}

// ---------- THERMAL PRINTING (58mm / 80mm @media print) ----------

function thermalWrapper(widthMm: number, bodyHtml: string): string {
  const mm = widthMm === 58 ? 58 : 80;
  return `
    <style>
      @media print { @page { size: ${mm}mm auto; margin: 2mm; } }
      .thermal-doc { width: ${mm - 4}mm; margin: 0 auto; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: ${mm === 58 ? '10px' : '11px'}; line-height: 1.3; color: #000; }
      .t-center { text-align: center; }
      .t-bold { font-weight: 700; }
      .t-line { border-top: 1px dashed #000; margin: 6px 0; }
      .t-row { display: flex; justify-content: space-between; gap: 6px; }
      .t-legend { border: 1px solid #000; padding: 3px; font-size: 9px; font-weight: 700; text-align: center; margin: 4px 0; }
    </style>
    <div class="thermal-doc">${bodyHtml}</div>
  `;
}

export function printPosCustomerTicket(company: Company, order: PosOrder, isPrecheck = false): void {
  const mm = company.posThermalPaperWidthMm === 58 ? 58 : 80;
  const totalBs = round2(order.totalUsd * Math.max(0.01, order.bcvRate || 1));
  const itemsHtml = order.items
    .map((it) => {
      const mods = it.modifiers?.length
        ? `<div style="font-size:9px;padding-left:8px;">+ ${escapeHtml(it.modifiers.join(', '))}</div>`
        : '';
      return `<div><div class="t-row"><span class="t-bold">${it.quantity}x ${escapeHtml(it.description)}</span><span class="t-bold">$${it.lineTotalUsd.toFixed(2)}</span></div>${mods}</div>`;
    })
    .join('');

  const paymentsHtml = !isPrecheck && order.payments.length
    ? `<div class="t-line"></div><div class="t-bold">PAGOS RECIBIDOS:</div>` +
      order.payments
        .map((p) => {
          const label = POS_PAYMENT_METHODS.find((m) => m.code === p.method)?.label || p.method;
          const ref = p.reference ? ` #${escapeHtml(p.reference)}` : '';
          const val = isBolivarPaymentMethod(p.method) ? `Bs.${p.amountBs.toFixed(2)}` : `$${p.amountUsd.toFixed(2)}`;
          return `<div class="t-row"><span>${escapeHtml(label)}${ref}</span><span>${val}</span></div>`;
        })
        .join('') +
      (order.changeUsd > 0 || order.changeBs > 0
        ? `<div class="t-row t-bold"><span>Vuelto:</span><span>${order.changeUsd > 0 ? `$${order.changeUsd.toFixed(2)} ` : ''}${order.changeBs > 0 ? `Bs.${order.changeBs.toFixed(2)}` : ''}</span></div>`
        : '')
    : '';

  const html = thermalWrapper(
    mm,
    `
      <div class="t-legend">${escapeHtml(POS_NON_FISCAL_LEGEND)}</div>
      <div class="t-center t-bold">${escapeHtml(company.name)}</div>
      ${company.rif ? `<div class="t-center">RIF: ${escapeHtml(company.rif)}</div>` : ''}
      ${company.fiscalAddress ? `<div class="t-center" style="font-size:9px;">${escapeHtml(company.fiscalAddress)}</div>` : ''}
      <div class="t-line"></div>
      <div class="t-bold">${isPrecheck ? 'PRECUENTA DE MESA' : `NOTA DE CONSUMO: ${escapeHtml(order.ticketCode)}`}</div>
      <div>Fecha: ${escapeHtml(new Date().toLocaleString('es-VE'))}</div>
      <div>Tasa BCV: ${order.bcvRate.toFixed(2)} | Canal: ${escapeHtml(order.tableName || order.orderChannel)}</div>
      <div>Cliente: ${escapeHtml(order.customerName)}${order.customerRif ? ` (${escapeHtml(order.customerRif)})` : ''}</div>
      <div>Cajero: ${escapeHtml(order.cashierName)}</div>
      <div class="t-line"></div>
      ${itemsHtml}
      <div class="t-line"></div>
      <div class="t-row"><span>Subtotal:</span><span>$${order.subtotalUsd.toFixed(2)}</span></div>
      <div class="t-row"><span>IVA:</span><span>$${order.ivaUsd.toFixed(2)}</span></div>
      ${order.tipUsd > 0 ? `<div class="t-row"><span>Propina/Serv:</span><span>$${order.tipUsd.toFixed(2)}</span></div>` : ''}
      <div class="t-row t-bold" style="font-size:12px;"><span>TOTAL USD:</span><span>$${order.totalUsd.toFixed(2)}</span></div>
      <div class="t-row t-bold" style="font-size:12px;"><span>TOTAL Bs.:</span><span>Bs.${totalBs.toFixed(2)}</span></div>
      ${paymentsHtml}
      <div class="t-line"></div>
      <div class="t-legend">${escapeHtml(POS_NON_FISCAL_LEGEND)}</div>
    `
  );
  printHtmlDocument(`${isPrecheck ? 'Precuenta' : 'Ticket'}_${order.ticketCode}`, html);
}

export function printPosKitchenCommand(
  company: Company,
  order: PosOrder,
  stationFilter?: PosKdsStation
): void {
  const mm = company.posThermalPaperWidthMm === 58 ? 58 : 80;
  const items = order.items.filter((i) => !stationFilter || i.station === stationFilter);
  const itemsHtml = items
    .map((it) => {
      const mods = it.modifiers?.length
        ? `<div style="font-size:13px;font-weight:700;padding-left:8px;">&gt;&gt; ${escapeHtml(it.modifiers.join(' | '))}</div>`
        : '';
      return `<div style="margin:6px 0;"><div style="font-size:14px;font-weight:700;">[ ${it.quantity} ] ${escapeHtml(it.description)}</div>${mods}</div>`;
    })
    .join('');

  const html = thermalWrapper(
    mm,
    `
      <div class="t-center t-bold" style="font-size:14px;">COMANDA: ${escapeHtml(stationFilter || 'GENERAL')}</div>
      <div class="t-center t-bold">${escapeHtml(order.ticketCode)} • ${escapeHtml(order.tableName || order.orderChannel)}</div>
      <div class="t-center">${escapeHtml(new Date().toLocaleTimeString('es-VE'))} | Atiende: ${escapeHtml(order.waiterName || order.cashierName)}</div>
      <div class="t-line"></div>
      ${itemsHtml}
      <div class="t-line"></div>
    `
  );
  printHtmlDocument(`Comanda_${order.ticketCode}`, html);
}

export function printPosShiftCloseZ(
  company: Company,
  shift: PosShift,
  summary: PosShiftCloseSummary
): void {
  const mm = company.posThermalPaperWidthMm === 58 ? 58 : 80;
  const rows = POS_PAYMENT_METHODS.map((m) => {
    const exp = summary.expectedTotals[m.code] || 0;
    const decl = summary.declaredTotals[m.code] || 0;
    const prefix = m.isBolivarMethod ? 'Bs.' : '$';
    return `<div class="t-row"><span>${escapeHtml(m.label)}</span><span>${prefix}${exp.toFixed(2)} / ${prefix}${decl.toFixed(2)}</span></div>`;
  }).join('');

  const html = thermalWrapper(
    mm,
    `
      <div class="t-legend">${escapeHtml(POS_NON_FISCAL_LEGEND)}</div>
      <div class="t-center t-bold" style="font-size:13px;">REPORTE DE CIERRE Z</div>
      <div class="t-center">${escapeHtml(company.name)} (${escapeHtml(company.rif)})</div>
      <div class="t-line"></div>
      <div class="t-bold">Turno: ${escapeHtml(shift.shiftCode)} • ${escapeHtml(shift.registerName)}</div>
      <div>Cajero: ${escapeHtml(shift.cashierName)}</div>
      <div>Tickets cobrados: ${summary.ticketsCount} | Anulados: ${summary.voidedCount}</div>
      <div class="t-line"></div>
      <div class="t-row t-bold"><span>MÉTODO</span><span>ESP / DEC</span></div>
      ${rows}
      <div class="t-line"></div>
      <div class="t-row t-bold"><span>Ventas Brutas:</span><span>$${summary.grossSalesUsd.toFixed(2)}</span></div>
      <div class="t-row t-bold"><span>Dif. USD:</span><span>$${summary.differenceUsd.toFixed(2)}</span></div>
      <div class="t-row t-bold"><span>Dif. Bs.:</span><span>Bs.${summary.differenceBs.toFixed(2)}</span></div>
      <div class="t-line"></div>
      <div class="t-legend">${escapeHtml(POS_NON_FISCAL_LEGEND)}</div>
    `
  );
  printHtmlDocument(`CierreZ_${shift.shiftCode}`, html);
}
