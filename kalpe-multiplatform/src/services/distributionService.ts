import type { User } from 'firebase/auth';
import {
  collection,
  doc,
  getDoc,
  getDocs,
  limit,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Firestore,
} from 'firebase/firestore';
import { getDownloadURL, ref, uploadBytes } from 'firebase/storage';
import { getNextAtomicCorrelativeCloud, prepareUploadImage } from '../lib/cloudFunctionsService';
import { getKalpeFirebase } from '../lib/firebase';
import { escapeHtml, makeSafeId, printHtmlDocument, todayIso } from '../lib/formatters';
import { stripUndefinedDeep } from '../lib/permissions';
import type { ClientInvoice, ClientSite, Company, ErpRole, MarketOrder, Product, SharedWorkspace } from '../lib/types';
import { allocateBatchesFefo, convertToBaseQty, factorToBase, type InventoryBatch } from '../types/industrial';
import {
  calculateDsdSettlement,
  calculateLoadWeightKg,
  checkClientCredit,
  type ComodatoAsset,
  type ComodatoStatus,
  type ContainerMovement,
  type ContainerMovementType,
  type DispatchLoad,
  type DispatchLoadItem,
  type DispatchLoadType,
  type PriceList,
  type PriceListItem,
  type ReturnableContainerAccount,
  type SalesChannel,
  type SalesOrder,
  type SalesOrderItem,
  type SalesOrderStatus,
} from '../types/distribution';

function wsDoc(db: Firestore, workspaceId: string, colName: string, docId: string) {
  return doc(db, 'workspaces', workspaceId, colName, docId);
}

function actorOf(user: User): string {
  return (user.displayName || user.email || 'Distribución').slice(0, 100);
}

function fallbackDocCode(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 4).toUpperCase();
  return `${prefix}-${todayIso().slice(0, 4)}-${Date.now().toString(36).slice(-5).toUpperCase()}${rand}`;
}

function sanitizeSkuId(sku: string): string {
  return sku.trim().toUpperCase().replace(/[^A-Za-z0-9_-]/g, '_').slice(0, 40) || 'ENV';
}

function applyIntegerContainerDelta(curBal: number, movementType: ContainerMovementType, qty: number): number {
  switch (movementType) {
    case 'ENTREGA_LLENO':
      return curBal + qty;
    case 'RETORNO_VACIO':
    case 'AJUSTE_ROTURA':
    case 'COBRO_DEPOSITO':
      return curBal - qty;
    default:
      return curBal - qty;
  }
}

function addDaysIso(isoDate: string, days: number): string {
  const safeDays = Math.max(0, Math.round(days || 0));
  if (!safeDays) return isoDate;
  const parsed = new Date(`${isoDate}T12:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return isoDate;
  parsed.setUTCDate(parsed.getUTCDate() + safeDays);
  return parsed.toISOString().slice(0, 10);
}

export async function uploadComodatoAuditPhoto(
  workspaceId: string,
  companyId: string,
  assetCode: string,
  file: File
): Promise<string> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const { blob, contentType } = await prepareUploadImage(file, 5 * 1024 * 1024);
  const ext = contentType === 'image/webp' ? 'webp' : contentType === 'image/png' ? 'png' : 'jpg';
  const cleanCode = assetCode.replace(/[^A-Za-z0-9_-]/g, '_').slice(0, 40) || 'comodato';
  const path = `workspaces/${workspaceId}/companies/${companyId}/comodatos/${cleanCode}_${Date.now()}.${ext}`;
  const storageRef = ref(fb.storage, path);
  await uploadBytes(storageRef, blob, { contentType });
  return getDownloadURL(storageRef);
}

export async function savePriceListRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    id?: string;
    name: string;
    channel: SalesChannel | string;
    currency: 'USD' | 'VES' | string;
    items: PriceListItem[];
    active: boolean;
  }
): Promise<string> {
  const id = input.id?.trim() || makeSafeId('plist');
  const payload = stripUndefinedDeep({
    companyId,
    name: input.name.trim().slice(0, 100),
    channel: input.channel || 'MAYORISTA',
    currency: input.currency === 'VES' ? 'VES' : 'USD',
    items: (input.items || []).slice(0, 500),
    active: input.active !== false,
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'price_lists', id), payload);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'price_lists', id), {
      userId: user.uid,
      ...payload,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

export async function createSalesOrderRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    client: ClientSite;
    clientInvoices: ClientInvoice[];
    priceListId: string;
    orderMode: 'PREVENTA' | 'AUTOVENTA' | 'MARKET_B2B';
    items: SalesOrderItem[];
    paymentType: 'CONTADO' | 'CREDITO';
    deliveryDate: string;
    notes?: string;
    existingOrdersCount: number;
    role: ErpRole;
    creditOverrideApproved: boolean;
    sourceMarketOrderId?: string;
  }
): Promise<string> {
  if (!input.items || input.items.length === 0) {
    throw new Error('Agrega al menos un producto al pedido.');
  }
  const subtotalUsd = input.items.reduce((acc, i) => acc + i.quantity * i.unitPriceUsd, 0);
  const ivaUsd = input.items.reduce((acc, i) => acc + i.quantity * i.unitPriceUsd * (i.ivaPercent / 100), 0);
  const totalUsd = subtotalUsd + ivaUsd;
  const isCash = input.paymentType === 'CONTADO';
  const canOverride = input.role === 'GERENCIA' || input.role === 'ADMINISTRACION';
  const effectiveOverride = Boolean(input.creditOverrideApproved && canOverride);

  const check = checkClientCredit(
    input.client,
    input.clientInvoices,
    totalUsd,
    todayIso(),
    isCash,
    effectiveOverride
  );
  if (!check.allowed) {
    throw new Error(check.reason);
  }

  const today = todayIso();
  const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'SALES_ORDER', 'PED');
  const orderCode = (correlative?.code || fallbackDocCode('PED')).slice(0, 40);
  const id = makeSafeId('ped');

  await setDoc(
    wsDoc(db, workspaceId, 'sales_orders', id),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      orderCode,
      clientId: input.client.id,
      clientName: input.client.name.trim().slice(0, 120),
      sellerName: (input.client.assignedSellerName || actorOf(user)).slice(0, 100),
      routeZone: (input.client.routeZone || '').slice(0, 80),
      priceListId: input.priceListId || '',
      orderMode: input.orderMode,
      items: input.items.slice(0, 200),
      subtotalUsd: Number(subtotalUsd.toFixed(2)),
      ivaUsd: Number(ivaUsd.toFixed(2)),
      totalUsd: Number(totalUsd.toFixed(2)),
      paymentType: isCash ? 'CONTADO' : 'CREDITO',
      creditOverrideApproved: effectiveOverride,
      creditOverrideBy: effectiveOverride ? actorOf(user) : '',
      dispatchLoadId: '',
      deliveryDate: input.deliveryDate || today,
      status: 'CONFIRMADO',
      sourceMarketOrderId: input.sourceMarketOrderId || '',
      notes: (input.notes || '').trim().slice(0, 400),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  return orderCode;
}

export async function updateSalesOrderStatus(
  db: Firestore,
  workspaceId: string,
  orderId: string,
  status: SalesOrderStatus
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'sales_orders', orderId), {
    status,
    updatedAt: serverTimestamp(),
  });
}

export async function createDispatchLoadAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    sourceWarehouseId: string;
    sourceWarehouseName: string;
    loadType: DispatchLoadType;
    driverName: string;
    sellerName: string;
    vehiclePlate: string;
    vehicleName: string;
    maxCapacityKg: number;
    selectedOrders: SalesOrder[];
    requestedLines: DispatchLoadItem[];
    productsById: Record<string, Product>;
    availableBatches: InventoryBatch[];
    existingLoadsCount: number;
    notes?: string;
  }
): Promise<string> {
  const totalLoadedKg = calculateLoadWeightKg(input.requestedLines, input.productsById);
  if (input.maxCapacityKg > 0 && totalLoadedKg > input.maxCapacityKg + 0.05) {
    throw new Error(`Exceso de peso: ${totalLoadedKg.toFixed(1)} kg supera capacidad máxima de ${input.maxCapacityKg.toFixed(1)} kg.`);
  }
  const today = todayIso();
  const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'DISPATCH_LOAD', 'CARGA');
  const loadCode = (correlative?.code || fallbackDocCode('CARGA')).slice(0, 40);
  const loadId = makeSafeId('load');

  const picks: Array<{ batch: InventoryBatch; baseQty: number }> = [];
  const finalItems: DispatchLoadItem[] = [];
  for (const req of input.requestedLines) {
    const prod = input.productsById[req.productId];
    const baseNeeded = prod ? convertToBaseQty(req.loadedQty, req.uom, prod) : req.loadedQty;
    const whBatches = input.availableBatches.filter(
      (b) => b.companyId === companyId && b.warehouseId === input.sourceWarehouseId && b.productId === req.productId && b.qaStatus === 'APROBADO'
    );
    const totalAvail = whBatches.reduce((acc, b) => acc + Number(b.availableQty || 0), 0);
    if (totalAvail >= baseNeeded - 0.001) {
      const fefoRes = allocateBatchesFefo(whBatches, req.productId, baseNeeded, input.sourceWarehouseId, today);
      const factor = prod ? Math.max(0.0001, factorToBase(req.uom, prod)) : 1;
      for (const a of fefoRes.allocations) {
        picks.push({ batch: a.batch, baseQty: a.takeBaseQty });
        finalItems.push({
          ...req,
          batchId: a.batch.id,
          batchCode: a.batch.batchCode.trim().slice(0, 64),
          loadedQty: Number((a.takeBaseQty / factor).toFixed(4)),
        });
      }
    } else {
      finalItems.push(req);
    }
  }

  await runTransaction(db, async (tx) => {
    const prodSnaps: Record<string, number> = {};
    const baseOutByProd: Record<string, number> = {};
    for (const item of finalItems) {
      const prod = input.productsById[item.productId];
      const baseQty = prod ? convertToBaseQty(item.loadedQty, item.uom, prod) : item.loadedQty;
      baseOutByProd[item.productId] = (baseOutByProd[item.productId] || 0) + baseQty;
    }

    for (const pid of Object.keys(baseOutByProd)) {
      const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', pid));
      prodSnaps[pid] = Number(pSnap.data()?.currentStock ?? input.productsById[pid]?.currentStock ?? 0);
    }
    const batchSnaps: Record<string, number> = {};
    for (const p of picks) {
      if (!(p.batch.id in batchSnaps)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', p.batch.id));
        if (!bSnap.exists()) {
          throw new Error(`El lote ${p.batch.batchCode} ya no existe.`);
        }
        const bData = bSnap.data();
        const qaStatus = String(bData?.qaStatus || '');
        if (qaStatus !== 'APROBADO') {
          throw new Error(`Bloqueo QA: El lote ${p.batch.batchCode} está en estado ${qaStatus || 'NO APROBADO'}.`);
        }
        const exp = String(bData?.expirationDate || '').trim();
        if (exp && exp < today) {
          throw new Error(`El lote ${p.batch.batchCode} venció el ${exp}.`);
        }
        batchSnaps[p.batch.id] = Number(bData?.availableQty ?? 0);
      }
    }

    for (const p of picks) {
      const avail = batchSnaps[p.batch.id] ?? 0;
      if (avail + 0.0001 < p.baseQty) {
        throw new Error(`Stock insuficiente en lote ${p.batch.batchCode} (disponible ${avail.toFixed(2)}, requerido ${p.baseQty.toFixed(2)}).`);
      }
      const next = Math.max(0, Number((avail - p.baseQty).toFixed(4)));
      batchSnaps[p.batch.id] = next;
      tx.update(wsDoc(db, workspaceId, 'inventory_batches', p.batch.id), {
        availableQty: next,
        updatedAt: serverTimestamp(),
      });
    }

    for (const [pid, qtyOut] of Object.entries(baseOutByProd)) {
      const prod = input.productsById[pid];
      if (!prod) continue;
      const curStock = prodSnaps[pid] ?? 0;
      if (curStock + 0.0001 < qtyOut) {
        throw new Error(`Stock insuficiente para ${prod.sku} (${prod.description}): disponible ${curStock.toFixed(2)}, requerido ${qtyOut.toFixed(2)}.`);
      }
      const nextStock = Math.max(0, Number((curStock - qtyOut).toFixed(4)));
      tx.update(wsDoc(db, workspaceId, 'products', pid), {
        currentStock: nextStock,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId,
          productId: pid,
          productSku: prod.sku,
          productName: prod.description,
          movementType: 'DESPACHO_RUTA',
          documentRef: loadCode,
          quantity: qtyOut,
          unitCostUsd: Number(prod.averageCostUsd || 0),
          resultingStock: nextStock,
          warehouseId: input.sourceWarehouseId,
          notes: `Carga DSD ${loadCode} (${input.vehiclePlate.toUpperCase()})`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    for (const ord of input.selectedOrders) {
      tx.update(wsDoc(db, workspaceId, 'sales_orders', ord.id), {
        status: 'EN_RUTA',
        dispatchLoadId: loadId,
        updatedAt: serverTimestamp(),
      });
    }

    tx.set(
      wsDoc(db, workspaceId, 'dispatch_loads', loadId),
      stripUndefinedDeep({
        userId: user.uid,
        companyId,
        loadCode,
        sourceWarehouseId: input.sourceWarehouseId,
        sourceWarehouseName: input.sourceWarehouseName.slice(0, 100),
        loadType: input.loadType,
        driverName: input.driverName.trim().slice(0, 120),
        sellerName: (input.sellerName || input.driverName).trim().slice(0, 120),
        vehiclePlate: input.vehiclePlate.trim().toUpperCase().slice(0, 32),
        vehicleName: input.vehicleName.trim().slice(0, 100),
        maxCapacityKg: Math.max(0, input.maxCapacityKg),
        totalLoadedKg,
        salesOrderIds: input.selectedOrders.map((o) => o.id),
        items: finalItems.slice(0, 300),
        cashCollectedUsd: 0,
        transferCollectedUsd: 0,
        posCollectedUsd: 0,
        creditAssignedUsd: 0,
        differenceUsd: 0,
        settlementDate: '',
        settledByName: '',
        status: 'EN_RUTA',
        notes: (input.notes || '').trim().slice(0, 400),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
  });

  return loadCode;
}

export async function settleDispatchLoadAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  load: DispatchLoad,
  input: {
    settledItems: DispatchLoadItem[];
    linkedOrders: SalesOrder[];
    clientsById: Record<string, ClientSite>;
    productsById: Record<string, Product>;
    bcvRate: number;
    cashCollectedUsd: number;
    transferCollectedUsd: number;
    posCollectedUsd: number;
    creditAssignedUsd: number;
    returnableClient?: ClientSite | null;
    returnableSku?: string;
    returnableName?: string;
    returnableDeliveredQty?: number;
    returnableCollectedQty?: number;
    returnableDepositUsd?: number;
    existingAccounts: ReturnableContainerAccount[];
    existingInvoicesCount: number;
    orderStatusOverrides?: Record<string, SalesOrderStatus>;
    notes?: string;
  }
) {
  if (load.status === 'LIQUIDADA') {
    throw new Error('La carga ya fue liquidada y es inmutable.');
  }
  const breakdown = calculateDsdSettlement(
    input.settledItems,
    input.cashCollectedUsd,
    input.transferCollectedUsd,
    input.posCollectedUsd,
    input.creditAssignedUsd
  );
  const today = todayIso();
  const loadRef = wsDoc(db, workspaceId, 'dispatch_loads', load.id);

  const retCli = input.returnableClient;
  const retSku = (input.returnableSku || '').trim().toUpperCase().slice(0, 40);
  const delivInt = Math.max(0, Math.round(input.returnableDeliveredQty || 0));
  const collInt = Math.max(0, Math.round(input.returnableCollectedQty || 0));
  const existingRetAcc =
    retCli && retSku
      ? input.existingAccounts.find(
          (a) => a.companyId === load.companyId && a.clientId === retCli.id && a.containerSku.toUpperCase() === retSku
        )
      : undefined;
  const retAccDocId =
    retCli && retSku ? existingRetAcc?.id || `${retCli.id}_${sanitizeSkuId(retSku)}` : '';

  const returnedProductIds = new Set(
    input.settledItems
      .filter((i) => Number(i.returnedGoodQty || 0) > 0 || Number(i.damagedQty || 0) > 0)
      .map((i) => i.productId)
  );

  // Pre-fetch atomic invoice codes for eligible credit orders outside runTransaction
  const invoiceCodesByOrderId: Record<string, string> = {};
  for (const ord of input.linkedOrders) {
    const ordHasReturns = (ord.items || []).some((it) => returnedProductIds.has(it.productId));
    const plannedStatus: SalesOrderStatus =
      input.orderStatusOverrides?.[ord.id] || (ordHasReturns ? 'ENTREGADO_PARCIAL' : 'ENTREGADO');
    if (
      ord.paymentType !== 'CONTADO' &&
      plannedStatus !== 'RECHAZADO' &&
      ord.totalUsd > 0 &&
      breakdown.expectedBillableUsd > 0
    ) {
      const corr = await getNextAtomicCorrelativeCloud(workspaceId, 'CLIENT_INVOICE', 'FACDSD');
      invoiceCodesByOrderId[ord.id] = (corr?.code || fallbackDocCode('FACDSD')).slice(0, 40);
    }
  }

  await runTransaction(db, async (tx) => {
    const curSnap = await tx.get(loadRef);
    if (curSnap.data()?.status === 'LIQUIDADA') {
      throw new Error('Esta carga ya fue liquidada por otro usuario.');
    }

    const prodStocks: Record<string, number> = {};
    for (const item of input.settledItems) {
      if (!(item.productId in prodStocks)) {
        const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', item.productId));
        prodStocks[item.productId] = Number(pSnap.data()?.currentStock ?? input.productsById[item.productId]?.currentStock ?? 0);
      }
    }
    const clientBals: Record<string, number> = {};
    for (const ord of input.linkedOrders) {
      if (!(ord.clientId in clientBals)) {
        const cSnap = await tx.get(wsDoc(db, workspaceId, 'clients', ord.clientId));
        clientBals[ord.clientId] = Number(cSnap.data()?.currentBalanceUsd ?? input.clientsById[ord.clientId]?.currentBalanceUsd ?? 0);
      }
    }

    const batchAvail: Record<string, number> = {};
    for (const item of input.settledItems) {
      if (item.batchId && !(item.batchId in batchAvail)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', item.batchId));
        if (bSnap.exists()) {
          batchAvail[item.batchId] = Number(bSnap.data()?.availableQty || 0);
        }
      }
    }

    const retAccRef =
      retCli && retSku && (delivInt > 0 || collInt > 0) && retAccDocId
        ? wsDoc(db, workspaceId, 'returnable_containers', retAccDocId)
        : null;
    const retAccSnap = retAccRef ? await tx.get(retAccRef) : null;

    const retByProd: Record<string, number> = {};
    const dmgByProd: Record<string, number> = {};
    for (const item of input.settledItems) {
      const prod = input.productsById[item.productId];
      const goodBase = prod ? convertToBaseQty(item.returnedGoodQty, item.uom, prod) : item.returnedGoodQty;
      const dmgBase = prod ? convertToBaseQty(item.damagedQty, item.uom, prod) : item.damagedQty;
      if (goodBase > 0) {
        retByProd[item.productId] = (retByProd[item.productId] || 0) + goodBase;
        if (item.batchId && item.batchId in batchAvail) {
          batchAvail[item.batchId] += goodBase;
          tx.update(wsDoc(db, workspaceId, 'inventory_batches', item.batchId), {
            availableQty: batchAvail[item.batchId],
            updatedAt: serverTimestamp(),
          });
        }
      }
      if (dmgBase > 0) {
        dmgByProd[item.productId] = (dmgByProd[item.productId] || 0) + dmgBase;
        tx.set(
          wsDoc(db, workspaceId, 'inventory_batches', makeSafeId('batch')),
          stripUndefinedDeep({
            userId: user.uid,
            companyId: load.companyId,
            warehouseId: load.sourceWarehouseId,
            warehouseName: load.sourceWarehouseName.slice(0, 100),
            productId: item.productId,
            productSku: item.productSku,
            productName: item.productName,
            batchCode: `${item.batchCode || load.loadCode}-DMG`.slice(0, 64),
            sourceType: 'AJUSTE',
            sourceDocRef: load.loadCode.slice(0, 60),
            manufactureDate: today,
            expirationDate: '',
            initialQty: dmgBase,
            availableQty: dmgBase,
            unitCostUsd: Number(prod?.averageCostUsd || 0),
            qaStatus: 'CUARENTENA',
            notes: `Avería en ruta ${load.loadCode}`.slice(0, 300),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          })
        );
      }
    }

    for (const [pid, qtyIn] of Object.entries(retByProd)) {
      const prod = input.productsById[pid];
      if (!prod) continue;
      const nextStock = (prodStocks[pid] || 0) + qtyIn;
      prodStocks[pid] = nextStock;
      tx.update(wsDoc(db, workspaceId, 'products', pid), {
        currentStock: nextStock,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: load.companyId,
          productId: pid,
          productSku: prod.sku,
          productName: prod.description,
          movementType: 'RETORNO_RUTA',
          documentRef: load.loadCode.slice(0, 60),
          quantity: qtyIn,
          unitCostUsd: Number(prod.averageCostUsd || 0),
          resultingStock: nextStock,
          warehouseId: load.sourceWarehouseId,
          notes: `Retorno bueno ruta ${load.loadCode}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    for (const [pid, qtyDmg] of Object.entries(dmgByProd)) {
      const prod = input.productsById[pid];
      if (!prod) continue;
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: load.companyId,
          productId: pid,
          productSku: prod.sku,
          productName: prod.description,
          movementType: 'MERMA_CUARENTENA',
          documentRef: load.loadCode.slice(0, 60),
          quantity: qtyDmg,
          unitCostUsd: Number(prod.averageCostUsd || 0),
          resultingStock: prodStocks[pid] || 0,
          warehouseId: load.sourceWarehouseId,
          notes: `Producto dañado ruta ${load.loadCode} en Cuarentena`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    const cashIn = Math.max(0, input.cashCollectedUsd) + Math.max(0, input.transferCollectedUsd) + Math.max(0, input.posCollectedUsd);
    if (cashIn > 0) {
      tx.set(
        wsDoc(db, workspaceId, 'accounting_entries', makeSafeId('acc')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: load.companyId,
          entryDate: today,
          entryType: 'INGRESO',
          category: 'VENTA_DSD',
          concept: `Liquidación Ruta DSD ${load.loadCode} (${load.driverName})`.slice(0, 200),
          documentRef: load.loadCode.slice(0, 60),
          paymentMethod: 'EFECTIVO_TRANSF_POS',
          amountUsd: Number(cashIn.toFixed(2)),
          bcvRate: Math.max(1, input.bcvRate || 45),
          linkedServiceId: load.id,
          notes: (input.notes || '').slice(0, 300),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        })
      );
    }

    for (const ord of input.linkedOrders) {
      const ordHasReturns = (ord.items || []).some((it) => returnedProductIds.has(it.productId));
      const nextStatus: SalesOrderStatus =
        input.orderStatusOverrides?.[ord.id] || (ordHasReturns ? 'ENTREGADO_PARCIAL' : 'ENTREGADO');
      tx.update(wsDoc(db, workspaceId, 'sales_orders', ord.id), {
        status: nextStatus,
        updatedAt: serverTimestamp(),
      });
      if (
        ord.paymentType !== 'CONTADO' &&
        nextStatus !== 'RECHAZADO' &&
        ord.totalUsd > 0 &&
        breakdown.expectedBillableUsd > 0
      ) {
        const cli = input.clientsById[ord.clientId];
        const nextBal = (clientBals[ord.clientId] || 0) + ord.totalUsd;
        clientBals[ord.clientId] = nextBal;
        tx.update(wsDoc(db, workspaceId, 'clients', ord.clientId), {
          currentBalanceUsd: nextBal,
          updatedAt: serverTimestamp(),
        });
        const invNumber = invoiceCodesByOrderId[ord.id] || fallbackDocCode('FACDSD').slice(0, 40);
        tx.set(
          wsDoc(db, workspaceId, 'client_invoices', makeSafeId('cinv')),
          stripUndefinedDeep({
            userId: user.uid,
            companyId: load.companyId,
            invoiceNumber: invNumber,
            controlNumber: `CTRL-${load.loadCode}`.slice(0, 40),
            salesOpportunityId: ord.id,
            salesProposalCode: ord.orderCode,
            clientName: ord.clientName,
            clientRif: cli?.rif || '',
            issueDate: today,
            dueDate: addDaysIso(today, cli?.creditDays || 0),
            items: ord.items,
            subtotalUsd: ord.subtotalUsd,
            ivaPercent: 16,
            ivaUsd: ord.ivaUsd,
            totalUsd: ord.totalUsd,
            collectedUsd: 0,
            bcvRate: Math.max(1, input.bcvRate || 45),
            status: 'EMITIDA',
            paymentMethod: 'CREDITO_DSD',
            paymentRef: load.loadCode.slice(0, 60),
            notes: `Facturada al liquidar ${load.loadCode}`.slice(0, 300),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          })
        );
      }
    }

    if (retCli && retSku && (delivInt > 0 || collInt > 0) && retAccRef && retAccSnap) {
      let bal = retAccSnap.exists()
        ? Math.round(Number(retAccSnap.data()?.balanceQty ?? 0))
        : 0;
      const depUnit = Math.max(0, Number(input.returnableDepositUsd || 0));
      if (delivInt > 0) {
        bal = applyIntegerContainerDelta(bal, 'ENTREGA_LLENO', delivInt);
        tx.set(
          wsDoc(db, workspaceId, 'container_movements', makeSafeId('cmov')),
          stripUndefinedDeep({
            userId: user.uid,
            companyId: load.companyId,
            clientId: retCli.id,
            clientName: retCli.name.trim().slice(0, 120),
            containerSku: retSku,
            containerName: (input.returnableName || retSku).trim().slice(0, 120),
            movementType: 'ENTREGA_LLENO',
            quantity: delivInt,
            unitDepositUsd: depUnit,
            totalDepositUsd: delivInt * depUnit,
            documentRef: load.loadCode.slice(0, 60),
            actorName: actorOf(user),
            notes: `Entrega envases ruta ${load.loadCode}`.slice(0, 300),
            createdAt: serverTimestamp(),
          })
        );
      }
      if (collInt > 0) {
        bal = applyIntegerContainerDelta(bal, 'RETORNO_VACIO', collInt);
        tx.set(
          wsDoc(db, workspaceId, 'container_movements', makeSafeId('cmov')),
          stripUndefinedDeep({
            userId: user.uid,
            companyId: load.companyId,
            clientId: retCli.id,
            clientName: retCli.name.trim().slice(0, 120),
            containerSku: retSku,
            containerName: (input.returnableName || retSku).trim().slice(0, 120),
            movementType: 'RETORNO_VACIO',
            quantity: collInt,
            unitDepositUsd: depUnit,
            totalDepositUsd: collInt * depUnit,
            documentRef: load.loadCode.slice(0, 60),
            actorName: actorOf(user),
            notes: `Retorno envases ruta ${load.loadCode}`.slice(0, 300),
            createdAt: serverTimestamp(),
          })
        );
      }
      if (bal < -100000 || bal > 100000) {
        throw new Error('Saldo de envases fuera del rango permitido.');
      }
      if (retAccSnap.exists()) {
        tx.update(
          retAccRef,
          stripUndefinedDeep({
            balanceQty: bal,
            ...(depUnit > 0 ? { unitDepositUsd: depUnit } : {}),
            updatedAt: serverTimestamp(),
          })
        );
      } else {
        tx.set(
          retAccRef,
          stripUndefinedDeep({
            userId: user.uid,
            companyId: load.companyId,
            clientId: retCli.id,
            clientName: retCli.name.trim().slice(0, 120),
            containerSku: retSku,
            containerName: (input.returnableName || retSku).trim().slice(0, 120),
            balanceQty: bal,
            unitDepositUsd: depUnit,
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          })
        );
      }
    }

    tx.update(
      loadRef,
      stripUndefinedDeep({
        items: input.settledItems.map((i) => ({
          ...i,
          deliveredQty: Math.max(0, i.loadedQty - i.returnedGoodQty - i.damagedQty),
        })),
        cashCollectedUsd: Math.max(0, input.cashCollectedUsd),
        transferCollectedUsd: Math.max(0, input.transferCollectedUsd),
        posCollectedUsd: Math.max(0, input.posCollectedUsd),
        creditAssignedUsd: Math.max(0, input.creditAssignedUsd),
        differenceUsd: breakdown.cashDifferenceUsd,
        settlementDate: today,
        settledByName: actorOf(user),
        status: 'LIQUIDADA',
        notes: (input.notes || '').trim().slice(0, 400),
        updatedAt: serverTimestamp(),
      })
    );
  });

  return breakdown;
}

export async function recordContainerMovementAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    client: ClientSite;
    containerSku: string;
    containerName: string;
    movementType: ContainerMovementType;
    quantity: number;
    unitDepositUsd: number;
    documentRef?: string;
    notes?: string;
    bcvRate: number;
    existingAccounts: ReturnableContainerAccount[];
  }
): Promise<number> {
  const qty = Math.round(Number(input.quantity || 0));
  if (qty <= 0) throw new Error('La cantidad de envases debe ser un entero positivo.');
  const sku = input.containerSku.trim().toUpperCase().slice(0, 40);
  const existing = input.existingAccounts.find(
    (a) => a.companyId === companyId && a.clientId === input.client.id && a.containerSku.toUpperCase() === sku
  );
  const accDocId = existing?.id || `${input.client.id}_${sanitizeSkuId(sku)}`;
  const accRef = wsDoc(db, workspaceId, 'returnable_containers', accDocId);
  const safeDep = Math.max(0, Number(input.unitDepositUsd || 0));
  let nextBalance = 0;

  await runTransaction(db, async (tx) => {
    const accSnap = await tx.get(accRef);
    const curBal = accSnap.exists() ? Math.round(Number(accSnap.data()?.balanceQty ?? 0)) : 0;
    nextBalance = Math.round(applyIntegerContainerDelta(curBal, input.movementType, qty));
    if (nextBalance < -100000 || nextBalance > 100000) {
      throw new Error('Saldo de envases fuera del rango permitido.');
    }

    if (accSnap.exists()) {
      tx.update(
        accRef,
        stripUndefinedDeep({
          balanceQty: nextBalance,
          ...(safeDep > 0 ? { unitDepositUsd: safeDep } : {}),
          updatedAt: serverTimestamp(),
        })
      );
    } else {
      tx.set(
        accRef,
        stripUndefinedDeep({
          userId: user.uid,
          companyId,
          clientId: input.client.id,
          clientName: input.client.name.trim().slice(0, 120),
          containerSku: sku,
          containerName: input.containerName.trim().slice(0, 120),
          balanceQty: nextBalance,
          unitDepositUsd: safeDep,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        })
      );
    }

    const totalDepositUsd = qty * safeDep;
    tx.set(
      wsDoc(db, workspaceId, 'container_movements', makeSafeId('cmov')),
      stripUndefinedDeep({
        userId: user.uid,
        companyId,
        clientId: input.client.id,
        clientName: input.client.name.trim().slice(0, 120),
        containerSku: sku,
        containerName: input.containerName.trim().slice(0, 120),
        movementType: input.movementType,
        quantity: qty,
        unitDepositUsd: safeDep,
        totalDepositUsd,
        documentRef: (input.documentRef || '').trim().slice(0, 60),
        actorName: actorOf(user),
        notes: (input.notes || '').trim().slice(0, 300),
        createdAt: serverTimestamp(),
      })
    );

    if (input.movementType === 'COBRO_DEPOSITO' && totalDepositUsd > 0) {
      tx.set(
        wsDoc(db, workspaceId, 'accounting_entries', makeSafeId('acc')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId,
          entryDate: todayIso(),
          entryType: 'INGRESO',
          category: 'DEPOSITO_ENVASES',
          concept: `Cobro depósito envases ${sku} x${qty} — ${input.client.name}`.slice(0, 200),
          documentRef: (input.documentRef || sku).trim().slice(0, 60),
          paymentMethod: 'GARANTIA_ENVASE',
          amountUsd: totalDepositUsd,
          bcvRate: Math.max(1, input.bcvRate || 45),
          linkedServiceId: input.client.id,
          notes: (input.notes || '').trim().slice(0, 300),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        })
      );
    }
  });

  return nextBalance;
}

export async function saveComodatoAssetRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    id?: string;
    assetCode: string;
    assetName: string;
    serialNumber?: string;
    client: ClientSite;
    installedDate?: string;
    minMonthlyPurchaseUsd: number;
    status: ComodatoStatus;
    lastAuditDate?: string;
    photoAuditUrl?: string;
    notes?: string;
  }
): Promise<string> {
  const id = input.id?.trim() || makeSafeId('com');
  const payload = stripUndefinedDeep({
    companyId,
    assetCode: input.assetCode.trim().toUpperCase().slice(0, 40),
    assetName: input.assetName.trim().slice(0, 120),
    serialNumber: (input.serialNumber || '').trim().slice(0, 80),
    clientId: input.client.id,
    clientName: input.client.name.trim().slice(0, 120),
    installedDate: input.installedDate || todayIso(),
    minMonthlyPurchaseUsd: Math.max(0, Number(input.minMonthlyPurchaseUsd || 0)),
    status: input.status,
    lastAuditDate: input.lastAuditDate || todayIso(),
    photoAuditUrl: (input.photoAuditUrl || '').trim().slice(0, 600),
    notes: (input.notes || '').trim().slice(0, 400),
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'comodato_assets', id), payload);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'comodato_assets', id), {
      userId: user.uid,
      ...payload,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

export async function scheduleComodatoMaintenanceRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  asset: ComodatoAsset
): Promise<string> {
  const id = makeSafeId('maint');
  await setDoc(
    wsDoc(db, workspaceId, 'maintenance_tasks', id),
    stripUndefinedDeep({
      userId: user.uid,
      companyId: asset.companyId,
      assetId: asset.id,
      assetCode: asset.assetCode,
      assetDescription: `${asset.assetName} (Comodato)`,
      location: asset.clientName,
      technicianName: 'Técnico de Campo',
      frequency: 'MENSUAL',
      shift: 'MAÑANA',
      scheduledDate: todayIso(),
      status: 'PENDIENTE',
      notes: `Mantenimiento preventivo comodato ${asset.assetCode}`,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  return id;
}

export async function convertMarketOrderToDsdOrder(
  db: Firestore,
  user: User,
  workspace: SharedWorkspace,
  order: MarketOrder
): Promise<string> {
  const items = Array.isArray(order.items) ? order.items : [];
  if (items.length === 0) {
    throw new Error('El pedido B2B no contiene ítems.');
  }
  const settingsSnap = await getDoc(wsDoc(db, workspace.id, 'settings', 'global'));
  let companyId = String(settingsSnap.data()?.activeCompanyId || '').trim();
  if (!companyId) {
    const companiesSnap = await getDocs(query(collection(db, 'workspaces', workspace.id, 'companies'), limit(1)));
    companyId = companiesSnap.docs[0]?.id || '';
  }
  if (!companyId) {
    throw new Error('No se encontró una empresa activa en el espacio vinculado.');
  }

  const productsSnap = await getDocs(
    query(collection(db, 'workspaces', workspace.id, 'products'), where('companyId', '==', companyId))
  );
  const productBySku = new Map<string, { id: string; ivaPercent: number }>();
  productsSnap.docs.forEach((d) => {
    const data = d.data();
    const sku = String(data.sku || '').trim().toUpperCase();
    if (sku) {
      const rawIva = Number(data.ivaPercent ?? 16);
      const safeIva = Number.isFinite(rawIva) && rawIva >= 0 && rawIva <= 100 ? rawIva : 16;
      productBySku.set(sku, { id: d.id, ivaPercent: safeIva });
    }
  });

  const missingSkus: string[] = [];
  const mappedItems = items.slice(0, 200).map((it) => {
    const sku = String(it.sku || '').trim().toUpperCase().slice(0, 40);
    const prodMatch = productBySku.get(sku);
    const resolvedProductId = prodMatch?.id || '';
    if (!resolvedProductId) {
      missingSkus.push(sku || String(it.description || 'SIN-SKU').slice(0, 30));
    }
    const qty = Math.max(0.01, Number(it.quantity || 1));
    const unitPrice = Math.max(0, Number(it.unitPriceUsd || 0));
    return {
      productId: resolvedProductId,
      productSku: sku || 'MKT-ITEM',
      productName: String(it.description || sku || 'Producto Market').trim().slice(0, 140),
      uom: String(it.uom || 'UND').trim().toUpperCase().slice(0, 20),
      quantity: qty,
      bonusQty: 0,
      unitPriceUsd: unitPrice,
      ivaPercent: prodMatch ? prodMatch.ivaPercent : 16,
      lineTotalUsd: Number((qty * unitPrice).toFixed(2)),
    };
  });
  if (missingSkus.length > 0) {
    const uniqueMissing = Array.from(new Set(missingSkus));
    throw new Error(
      `No se pudo importar el pedido Market B2B porque los siguientes SKUs no existen en tu catálogo de Productos: ${uniqueMissing.join(', ')}. Regístralos en Productos antes de convertir a pedido DSD.`
    );
  }

  const clientsSnap = await getDocs(collection(db, 'workspaces', workspace.id, 'clients'));
  const buyerRif = (order.buyerRif || '').trim().toLowerCase();
  const buyerName = (order.buyerName || '').trim();
  const matchedClient = clientsSnap.docs.find((d) => {
    const rif = String(d.data().rif || '').trim().toLowerCase();
    const name = String(d.data().name || '').trim().toLowerCase();
    return (buyerRif && rif === buyerRif) || (buyerName && name === buyerName.toLowerCase());
  });

  let safeClientId = matchedClient?.id || '';
  const safeClientName = (
    String(matchedClient?.data().name || '').trim() ||
    buyerName ||
    'Cliente Market B2B'
  ).slice(0, 120);

  if (!safeClientId) {
    safeClientId = makeSafeId('cli');
    const rawAddr = String(order.deliveryAddress || '').trim();
    const safeAddr = (rawAddr.length >= 2 ? rawAddr : 'Dirección por confirmar').slice(0, 250);
    await setDoc(
      wsDoc(db, workspace.id, 'clients', safeClientId),
      stripUndefinedDeep({
        userId: user.uid,
        companyId,
        name: safeClientName.length >= 2 ? safeClientName : 'Cliente Market B2B',
        rif: (order.buyerRif || '').trim().toUpperCase().slice(0, 30),
        address: safeAddr,
        mapsUrl: (order.deliveryMapsUrl || '').trim().slice(0, 350),
        active: true,
        contactName: (buyerName || safeClientName).slice(0, 100),
        contactPhone: '',
        dotationSummary: 'Cliente Kálpe Market B2B',
        salesChannel: 'MAYORISTA',
        routeZone: 'Kálpe Market B2B',
        creditLimitUsd: 0,
        creditDays: 0,
        currentBalanceUsd: 0,
        creditBlocked: false,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
  }

  const today = todayIso();
  const correlative = await getNextAtomicCorrelativeCloud(workspace.id, 'SALES_ORDER', 'PED');
  const orderCode = (correlative?.code || fallbackDocCode('PED')).slice(0, 40);
  const orderId = makeSafeId('ped');

  await setDoc(
    wsDoc(db, workspace.id, 'sales_orders', orderId),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      orderCode,
      clientId: safeClientId,
      clientName: safeClientName,
      sellerName: actorOf(user),
      routeZone: 'Kálpe Market B2B',
      priceListId: '',
      orderMode: 'MARKET_B2B',
      items: mappedItems,
      subtotalUsd: Math.max(0, Number(order.subtotalUsd || 0)),
      ivaUsd: Math.max(0, Number(order.ivaUsd || 0)),
      totalUsd: Math.max(0, Number(order.totalUsd || 0)),
      paymentType: (order.paymentTerms || '').toUpperCase().includes('CONTAD') ? 'CONTADO' : 'CREDITO',
      creditOverrideApproved: false,
      creditOverrideBy: '',
      dispatchLoadId: '',
      deliveryDate: today,
      status: 'CONFIRMADO',
      sourceMarketOrderId: order.id,
      notes: `Importado desde Kálpe Market (${order.orderCode || order.id})`.slice(0, 400),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  if (order.status === 'ENVIADA') {
    await updateDoc(doc(db, 'market_orders', order.id), {
      status: 'ACEPTADA_PROVEEDOR',
      updatedAt: serverTimestamp(),
    });
  }

  return orderCode;
}

// ---------- PRINT PREVIEWS (MANDATORY PRINTPREVIEWMODAL) ----------

export function printConsolidatedLoadDocument(
  company: Company | null,
  load: DispatchLoad,
  orders: SalesOrder[]
): void {
  const rows = (load.items || [])
    .map(
      (i) => `<tr>
        <td style="padding:5px;border:1px solid #cbd5e1;font-family:monospace;">${escapeHtml(i.productSku)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(i.productName)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;font-family:monospace;">${escapeHtml(i.batchCode || 'GENERAL')}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">${Number(i.loadedQty).toFixed(2)} ${escapeHtml(i.uom)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">$${Number(i.unitPriceUsd).toFixed(2)}</td>
      </tr>`
    )
    .join('');

  printHtmlDocument(
    `Picking Carga ${load.loadCode}`,
    `<div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="border-bottom:2px solid #0f172a;padding-bottom:8px;margin-bottom:12px;">
        <h2 style="margin:0;font-size:18px;">PICKING CONSOLIDADO DE CARGA DSD · ${escapeHtml(load.loadCode)}</h2>
        <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · Unidad: ${escapeHtml(load.vehicleName)} (${escapeHtml(load.vehiclePlate)}) · Chofer: ${escapeHtml(load.driverName)}</p>
      </div>
      <p style="font-size:12px;"><strong>Almacén:</strong> ${escapeHtml(load.sourceWarehouseName)} · <strong>Peso:</strong> ${Number(load.totalLoadedKg || 0).toFixed(1)} / ${Number(load.maxCapacityKg || 0).toFixed(0)} kg · <strong>Pedidos:</strong> ${orders.length}</p>
      <table style="width:100%;border-collapse:collapse;font-size:11px;margin-top:8px;">
        <thead><tr style="background:#f1f5f9;text-align:left;">
          <th style="padding:5px;border:1px solid #cbd5e1;">SKU</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Producto</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Lote FEFO</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Cargado</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Precio USD</th>
        </tr></thead>
        <tbody>${rows}</tbody>
      </table>
    </div>`
  );
}

export function printDsdSettlementDocument(company: Company | null, load: DispatchLoad): void {
  const breakdown = calculateDsdSettlement(
    load.items || [],
    load.cashCollectedUsd,
    load.transferCollectedUsd,
    load.posCollectedUsd,
    load.creditAssignedUsd
  );
  const rows = (load.items || [])
    .map((i) => {
      const sold = Math.max(0, Number(i.loadedQty) - Number(i.returnedGoodQty) - Number(i.damagedQty));
      return `<tr>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(i.productSku)} · ${escapeHtml(i.productName)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">${Number(i.loadedQty).toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">${Number(i.returnedGoodQty).toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">${Number(i.damagedQty).toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">${sold.toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;font-weight:700;">$${(sold * Number(i.unitPriceUsd)).toFixed(2)}</td>
      </tr>`;
    })
    .join('');

  printHtmlDocument(
    `Acta Liquidacion ${load.loadCode}`,
    `<div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="border-bottom:2px solid #0f172a;padding-bottom:8px;margin-bottom:12px;">
        <h2 style="margin:0;font-size:18px;">ACTA DE LIQUIDACIÓN DE RUTA DSD · ${escapeHtml(load.loadCode)}</h2>
        <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · Chofer: ${escapeHtml(load.driverName)} (${escapeHtml(load.vehiclePlate)}) · Estado: ${escapeHtml(load.status)}</p>
      </div>
      <p style="font-size:12px;"><strong>Facturable Neto:</strong> $${breakdown.expectedBillableUsd.toFixed(2)} · <strong>Recaudado + Crédito:</strong> $${breakdown.totalCollectedAndCreditUsd.toFixed(2)} · <strong>Diferencia:</strong> $${Number(load.differenceUsd || 0).toFixed(2)}</p>
      <p style="font-size:11px;color:#334155;">Efectivo: $${Number(load.cashCollectedUsd).toFixed(2)} | Transf: $${Number(load.transferCollectedUsd).toFixed(2)} | POS: $${Number(load.posCollectedUsd).toFixed(2)} | Crédito: $${Number(load.creditAssignedUsd).toFixed(2)}</p>
      <table style="width:100%;border-collapse:collapse;font-size:11px;margin-top:8px;">
        <thead><tr style="background:#f1f5f9;text-align:left;">
          <th style="padding:5px;border:1px solid #cbd5e1;">Producto</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Cargado</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Ret. Bueno</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Dañado</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Entregado</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Total USD</th>
        </tr></thead>
        <tbody>${rows}</tbody>
      </table>
    </div>`
  );
}

export function printReturnablesStatementDocument(
  company: Company | null,
  client: ClientSite,
  accounts: ReturnableContainerAccount[],
  movements: ContainerMovement[],
  comodatos: ComodatoAsset[]
): void {
  const accRows = accounts
    .map(
      (a) => `<tr>
        <td style="padding:5px;border:1px solid #cbd5e1;font-family:monospace;">${escapeHtml(a.containerSku)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(a.containerName)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;font-weight:700;">${a.balanceQty} und</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">$${Number(a.unitDepositUsd).toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;">$${(Math.max(0, a.balanceQty) * Number(a.unitDepositUsd)).toFixed(2)}</td>
      </tr>`
    )
    .join('');

  printHtmlDocument(
    `Estado Envases ${client.name}`,
    `<div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="border-bottom:2px solid #0f172a;padding-bottom:8px;margin-bottom:12px;">
        <h2 style="margin:0;font-size:18px;">ESTADO DE CUENTA: ENVASES Y COMODATOS</h2>
        <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · Cliente: ${escapeHtml(client.name)} · RIF ${escapeHtml(client.rif || '-')}</p>
      </div>
      <table style="width:100%;border-collapse:collapse;font-size:11px;">
        <thead><tr style="background:#f1f5f9;text-align:left;">
          <th style="padding:5px;border:1px solid #cbd5e1;">SKU Envase</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Descripción</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Saldo</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Depósito Unit.</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Garantía USD</th>
        </tr></thead>
        <tbody>${accRows || '<tr><td colspan="5" style="padding:10px;text-align:center;">Sin envases pendientes</td></tr>'}</tbody>
      </table>
      <p style="margin-top:12px;font-size:11px;"><strong>Comodatos asignados:</strong> ${comodatos.length} · <strong>Movimientos registrados:</strong> ${movements.length}</p>
    </div>`
  );
}
