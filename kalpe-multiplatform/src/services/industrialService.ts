import type { User } from 'firebase/auth';
import {
  collection,
  doc,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  type Firestore,
} from 'firebase/firestore';
import { getDownloadURL, ref, uploadBytes } from 'firebase/storage';
import { getNextAtomicCorrelativeCloud } from '../lib/cloudFunctionsService';
import { getKalpeFirebase } from '../lib/firebase';
import { makeSafeId, printHtmlDocument, todayIso, escapeHtml } from '../lib/formatters';
import { stripUndefinedDeep } from '../lib/permissions';
import type {
  Company,
  ErpRole,
  KardexMovement,
  Product,
} from '../lib/types';
import {
  allocateBatchesFefo,
  calculateBomTheoreticalCost,
  convertToBaseQty,
  detectChemicalIncompatibilities,
  requiresScrapDeviationReason,
  type BatchQaStatus,
  type BatchSourceType,
  type BomFormula,
  type BomIngredient,
  type InventoryBatch,
  type ProductionConsumedBatch,
  type ProductionOrder,
  type QaInspection,
  type QaParameterMeasurement,
  type Warehouse,
  type WarehouseTransfer,
  type WarehouseTransferItem,
} from '../types/industrial';

function wsCol(db: Firestore, workspaceId: string, colName: string) {
  return collection(db, 'workspaces', workspaceId, colName);
}

function wsDoc(db: Firestore, workspaceId: string, colName: string, docId: string) {
  return doc(db, 'workspaces', workspaceId, colName, docId);
}

function actorOf(user: User): string {
  return (user.displayName || user.email || 'Usuario').slice(0, 100);
}

function fallbackDocCode(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 4).toUpperCase();
  return `${prefix}-${todayIso().slice(0, 4)}-${Date.now().toString(36).slice(-5).toUpperCase()}${rand}`;
}

// ---------- STORAGE UPLOAD (MSDS / COA PDFs) ----------

export async function uploadIndustrialPdf(
  workspaceId: string,
  companyId: string,
  folder: 'msds' | 'coa',
  codeSlug: string,
  file: File
): Promise<string> {
  const fb = getKalpeFirebase();
  if (!fb) throw new Error('Firebase no inicializado.');
  const isPdf =
    file.type === 'application/pdf' ||
    (!file.type && file.name.toLowerCase().endsWith('.pdf'));
  if (!isPdf) {
    throw new Error('Solo se permiten documentos PDF (.pdf) para MSDS/COA.');
  }
  if (file.size > 5 * 1024 * 1024) {
    throw new Error('El documento PDF supera el límite permitido de 5 MB.');
  }
  const cleanSlug = codeSlug.replace(/[^A-Za-z0-9_-]/g, '_').slice(0, 40) || 'doc';
  const path = `workspaces/${workspaceId}/companies/${companyId}/${folder}/${cleanSlug}_${Date.now()}.pdf`;
  const storageRef = ref(fb.storage, path);
  await uploadBytes(storageRef, file, {
    contentType: 'application/pdf',
  });
  return getDownloadURL(storageRef);
}

// ---------- I1: WAREHOUSES ----------

export async function saveWarehouseRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: Omit<Warehouse, 'id' | 'userId' | 'companyId' | 'createdAt' | 'updatedAt'> & { id?: string }
): Promise<string> {
  const id = input.id?.trim() || makeSafeId('wh');
  const payload = stripUndefinedDeep({
    companyId,
    code: input.code.trim().toUpperCase().slice(0, 32),
    name: input.name.trim().slice(0, 100),
    warehouseType: input.warehouseType || 'CEDI',
    hazardCompatibility: input.hazardCompatibility || 'GENERAL',
    temperatureControl: Boolean(input.temperatureControl),
    ...(typeof input.minTempC === 'number' && Number.isFinite(input.minTempC) ? { minTempC: input.minTempC } : {}),
    ...(typeof input.maxTempC === 'number' && Number.isFinite(input.maxTempC) ? { maxTempC: input.maxTempC } : {}),
    ...(typeof input.latitude === 'number' && Number.isFinite(input.latitude) ? { latitude: input.latitude } : {}),
    ...(typeof input.longitude === 'number' && Number.isFinite(input.longitude) ? { longitude: input.longitude } : {}),
    ...(input.vehicleAssetId ? { vehicleAssetId: input.vehicleAssetId.trim().slice(0, 128) } : {}),
    address: (input.address || '').trim().slice(0, 250),
    active: input.active !== false,
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'warehouses', id), payload);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'warehouses', id), {
      userId: user.uid,
      ...payload,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

// ---------- I1: ATOMIC INVENTORY BATCH REGISTRATION ----------

export async function registerInventoryBatchAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    productId: string;
    warehouse: Warehouse;
    batchCode: string;
    supplierBatchCode?: string;
    sourceType: BatchSourceType;
    sourceDocRef?: string;
    manufactureDate?: string;
    expirationDate?: string;
    qtyInSelectedUom: number;
    selectedUom: string;
    unitCostUsdInSelectedUom: number;
    qaStatus: BatchQaStatus;
    coaUrl?: string;
    storageTempC?: number | null;
    notes?: string;
  },
  productSnapshot: Product
): Promise<string> {
  const baseQty = convertToBaseQty(input.qtyInSelectedUom, input.selectedUom, productSnapshot);
  if (baseQty <= 0) throw new Error('La cantidad en unidad base debe ser mayor a cero.');
  const factor = input.qtyInSelectedUom > 0 ? baseQty / input.qtyInSelectedUom : 1;
  const baseUnitCost = factor > 0 ? Math.max(0, input.unitCostUsdInSelectedUom) / factor : Math.max(0, input.unitCostUsdInSelectedUom);

  const batchId = makeSafeId('lot');
  const kdxId = makeSafeId('kdx');
  const batchRef = wsDoc(db, workspaceId, 'inventory_batches', batchId);
  const prodRef = wsDoc(db, workspaceId, 'products', productSnapshot.id);
  const kdxRef = wsDoc(db, workspaceId, 'kardex', kdxId);

  const cleanBatchCode = input.batchCode.trim().toUpperCase().slice(0, 64);
  const safeWarehouseName = input.warehouse.name.trim().slice(0, 100);

  await runTransaction(db, async (tx) => {
    const pSnap = await tx.get(prodRef);
    const curStock = Number(pSnap.data()?.currentStock ?? productSnapshot.currentStock ?? 0);
    const curAvg = Number(pSnap.data()?.averageCostUsd ?? productSnapshot.averageCostUsd ?? 0);
    const isApproved = input.qaStatus === 'APROBADO';
    const nextStock = isApproved ? Number((curStock + baseQty).toFixed(4)) : curStock;
    const totalPrevVal = Math.max(0, curStock) * Math.max(0, curAvg);
    const nextAvg =
      isApproved && nextStock > 0 && baseUnitCost > 0
        ? (totalPrevVal + baseQty * baseUnitCost) / nextStock
        : curAvg;

    tx.set(
      batchRef,
      stripUndefinedDeep({
        userId: user.uid,
        companyId,
        productId: productSnapshot.id,
        productSku: productSnapshot.sku.trim().slice(0, 40),
        productName: productSnapshot.description.trim().slice(0, 160),
        warehouseId: input.warehouse.id,
        warehouseName: safeWarehouseName,
        batchCode: cleanBatchCode,
        supplierBatchCode: (input.supplierBatchCode || '').trim().toUpperCase().slice(0, 64),
        sourceType: input.sourceType,
        sourceDocRef: (input.sourceDocRef || '').trim().slice(0, 60),
        manufactureDate: (input.manufactureDate || '').trim().slice(0, 20),
        expirationDate: (input.expirationDate || '').trim().slice(0, 20),
        initialQty: baseQty,
        availableQty: baseQty,
        reservedQty: 0,
        unitCostUsd: baseUnitCost > 0 ? baseUnitCost : curAvg,
        qaStatus: input.qaStatus,
        coaUrl: (input.coaUrl || '').trim().slice(0, 600),
        ...(typeof input.storageTempC === 'number' && Number.isFinite(input.storageTempC)
          ? { storageTempC: input.storageTempC }
          : {}),
        notes: (input.notes || '').trim().slice(0, 300),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );

    if (isApproved) {
      tx.update(prodRef, {
        currentStock: nextStock,
        averageCostUsd: Number(nextAvg.toFixed(4)),
        updatedAt: serverTimestamp(),
      });

      tx.set(
        kdxRef,
        stripUndefinedDeep({
          userId: user.uid,
          companyId,
          productId: productSnapshot.id,
          productSku: productSnapshot.sku.trim().slice(0, 40),
          productName: productSnapshot.description.trim().slice(0, 160),
          movementType: input.sourceType === 'COMPRA' ? 'ENTRADA_COMPRA' : 'AJUSTE_POSITIVO',
          documentRef: (input.sourceDocRef || cleanBatchCode).trim().slice(0, 60),
          quantity: baseQty,
          unitCostUsd: baseUnitCost > 0 ? baseUnitCost : curAvg,
          resultingStock: nextStock,
          warehouseId: input.warehouse.id,
          batchCode: cleanBatchCode,
          notes: `Alta lote ${cleanBatchCode} (${input.qaStatus}) en ${safeWarehouseName}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }
  });

  return batchId;
}

// ---------- I1: ATOMIC WAREHOUSE TRANSFERS ----------

export async function createWarehouseTransferAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: {
    fromWarehouse: Warehouse;
    toWarehouse: Warehouse;
    lines: Array<{
      product: Product;
      qtyInUom: number;
      uom: string;
    }>;
    notes?: string;
    existingBatches: InventoryBatch[];
    existingTransfersCount: number;
  }
): Promise<string> {
  if (input.fromWarehouse.id === input.toWarehouse.id) {
    throw new Error('El almacén de origen y destino deben ser distintos.');
  }
  const today = todayIso();
  const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'WAREHOUSE_TRANSFER', 'TRS');
  const transferCode = (correlative?.code || fallbackDocCode('TRS')).slice(0, 40);
  const fromWhName = input.fromWarehouse.name.trim().slice(0, 100);
  const toWhName = input.toWarehouse.name.trim().slice(0, 100);
  const plannedItems: WarehouseTransferItem[] = [];

  for (const line of input.lines) {
    const reqBase = convertToBaseQty(line.qtyInUom, line.uom, line.product);
    if (reqBase <= 0) continue;
    const alloc = allocateBatchesFefo(
      input.existingBatches,
      line.product.id,
      reqBase,
      input.fromWarehouse.id,
      today
    );
    if (!alloc.fulfilled) {
      throw new Error(
        `Stock FEFO liberado insuficiente para ${line.product.sku} en ${fromWhName} (faltan ${alloc.missingBaseQty.toFixed(2)} ${line.product.baseUom || line.product.uom}).`
      );
    }
    for (const slice of alloc.allocations) {
      plannedItems.push({
        productId: line.product.id,
        productSku: line.product.sku,
        productName: line.product.description,
        batchId: slice.batch.id,
        batchCode: slice.batch.batchCode.trim().slice(0, 64),
        uom: line.product.baseUom || line.product.uom,
        quantity: slice.takeBaseQty,
        baseQuantity: slice.takeBaseQty,
        unitCostUsd: Number(slice.batch.unitCostUsd || line.product.averageCostUsd || 0),
      });
    }
  }

  if (plannedItems.length === 0) {
    throw new Error('Agrega al menos un producto válido para trasladar.');
  }

  const transferId = makeSafeId('trf');
  const transferRef = wsDoc(db, workspaceId, 'warehouse_transfers', transferId);

  await runTransaction(db, async (tx) => {
    const batchSnaps = new Map<string, { avail: number }>();
    const prodStocks = new Map<string, number>();

    for (const item of plannedItems) {
      if (!batchSnaps.has(item.batchId)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', item.batchId));
        if (!bSnap.exists()) {
          throw new Error(`El lote ${item.batchCode} ya no existe.`);
        }
        const bData = bSnap.data();
        const qaStatus = String(bData?.qaStatus || 'APROBADO');
        if (qaStatus !== 'APROBADO') {
          throw new Error(`Bloqueo QA: El lote ${item.batchCode} está en estado ${qaStatus}.`);
        }
        const exp = String(bData?.expirationDate || '').trim();
        if (exp && exp < today) {
          throw new Error(`El lote ${item.batchCode} venció el ${exp}.`);
        }
        batchSnaps.set(item.batchId, { avail: Number(bData?.availableQty ?? 0) });
      }
      if (!prodStocks.has(item.productId)) {
        const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', item.productId));
        prodStocks.set(item.productId, Number(pSnap.data()?.currentStock ?? 0));
      }
    }

    for (const item of plannedItems) {
      const cur = batchSnaps.get(item.batchId)!;
      if (cur.avail + 0.0001 < item.baseQuantity) {
        throw new Error(`El lote ${item.batchCode} ya no tiene saldo suficiente (${cur.avail.toFixed(2)}).`);
      }
      const nextAvail = Math.max(0, Number((cur.avail - item.baseQuantity).toFixed(4)));
      cur.avail = nextAvail;
      tx.update(wsDoc(db, workspaceId, 'inventory_batches', item.batchId), {
        availableQty: nextAvail,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId,
          productId: item.productId,
          productSku: item.productSku.trim().slice(0, 40),
          productName: item.productName.trim().slice(0, 160),
          movementType: 'TRASLADO_SALIDA',
          documentRef: transferCode.slice(0, 60),
          quantity: item.baseQuantity,
          unitCostUsd: item.unitCostUsd,
          resultingStock: Math.max(0, prodStocks.get(item.productId) ?? 0),
          warehouseId: input.fromWarehouse.id,
          batchCode: item.batchCode.trim().slice(0, 64),
          notes: `Salida traslado ${transferCode} hacia ${toWhName}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    tx.set(
      transferRef,
      stripUndefinedDeep({
        userId: user.uid,
        companyId,
        transferCode,
        fromWarehouseId: input.fromWarehouse.id,
        fromWarehouseName: fromWhName,
        toWarehouseId: input.toWarehouse.id,
        toWarehouseName: toWhName,
        status: 'EN_TRANSITO',
        items: plannedItems,
        actorName: actorOf(user),
        notes: (input.notes || '').trim().slice(0, 300),
        transferDate: today,
        receivedAt: '',
        receivedByName: '',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
  });

  return transferId;
}

export async function completeWarehouseTransferAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  transfer: WarehouseTransfer,
  allBatches: InventoryBatch[]
): Promise<void> {
  if (transfer.status !== 'EN_TRANSITO') return;
  const today = todayIso();
  const transferRef = wsDoc(db, workspaceId, 'warehouse_transfers', transfer.id);
  const toWhRef = wsDoc(db, workspaceId, 'warehouses', transfer.toWarehouseId);

  await runTransaction(db, async (tx) => {
    const tSnap = await tx.get(transferRef);
    if (tSnap.data()?.status !== 'EN_TRANSITO') {
      throw new Error('Este traslado ya fue procesado.');
    }

    const items = transfer.items || [];
    const toWhSnap = await tx.get(toWhRef);
    const originSnaps = new Map<string, Record<string, unknown> | null>();
    const prodStocks = new Map<string, number>();

    for (const item of items) {
      if (item.batchId && !originSnaps.has(item.batchId)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', item.batchId));
        originSnaps.set(item.batchId, bSnap.exists() ? (bSnap.data() as Record<string, unknown>) : null);
      }
      if (!prodStocks.has(item.productId)) {
        const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', item.productId));
        prodStocks.set(item.productId, Number(pSnap.data()?.currentStock ?? 0));
      }
    }

    const destWhType = String(toWhSnap.data()?.warehouseType || '');
    const safeToWhName = (transfer.toWarehouseName || '').trim().slice(0, 100);
    const safeFromWhName = (transfer.fromWarehouseName || '').trim().slice(0, 100);
    const isDestQuarantine =
      destWhType === 'CUARENTENA' || safeToWhName.toUpperCase().includes('CUARENTENA');

    for (const item of items) {
      const originBatch = allBatches.find((b) => b.id === item.batchId);
      const originData = item.batchId ? originSnaps.get(item.batchId) : null;
      const rawOriginQa = String(originData?.qaStatus || originBatch?.qaStatus || 'APROBADO');
      const resolvedQa: BatchQaStatus = isDestQuarantine
        ? 'CUARENTENA'
        : rawOriginQa === 'CUARENTENA' || rawOriginQa === 'RECHAZADO' || rawOriginQa === 'VENCIDO'
          ? (rawOriginQa as BatchQaStatus)
          : 'APROBADO';
      const rawSource = String(originData?.sourceType || originBatch?.sourceType || 'AJUSTE');
      const resolvedSource: BatchSourceType =
        rawSource === 'COMPRA' || rawSource === 'PRODUCCION' ? rawSource : 'AJUSTE';
      const cleanBatchCode = item.batchCode.trim().toUpperCase().slice(0, 64);

      const newBatchId = makeSafeId('lot');
      tx.set(
        wsDoc(db, workspaceId, 'inventory_batches', newBatchId),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: transfer.companyId,
          productId: item.productId,
          productSku: item.productSku.trim().slice(0, 40),
          productName: item.productName.trim().slice(0, 160),
          warehouseId: transfer.toWarehouseId,
          warehouseName: safeToWhName,
          batchCode: cleanBatchCode,
          supplierBatchCode: String(originData?.supplierBatchCode || originBatch?.supplierBatchCode || '').slice(0, 64),
          sourceType: resolvedSource,
          sourceDocRef: transfer.transferCode.slice(0, 60),
          manufactureDate: String(originData?.manufactureDate || originBatch?.manufactureDate || '').slice(0, 24),
          expirationDate: String(originData?.expirationDate || originBatch?.expirationDate || '').slice(0, 24),
          initialQty: item.baseQuantity,
          availableQty: item.baseQuantity,
          reservedQty: 0,
          unitCostUsd: item.unitCostUsd,
          qaStatus: resolvedQa,
          coaUrl: String(originData?.coaUrl || originBatch?.coaUrl || '').slice(0, 600),
          notes: `Recibido de ${safeFromWhName} (${transfer.transferCode})`.slice(0, 300),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        })
      );

      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: transfer.companyId,
          productId: item.productId,
          productSku: item.productSku.trim().slice(0, 40),
          productName: item.productName.trim().slice(0, 160),
          movementType: 'TRASLADO_ENTRADA',
          documentRef: transfer.transferCode.slice(0, 60),
          quantity: item.baseQuantity,
          unitCostUsd: item.unitCostUsd,
          resultingStock: Math.max(0, prodStocks.get(item.productId) ?? 0),
          warehouseId: transfer.toWarehouseId,
          batchCode: cleanBatchCode,
          notes: `Recepción traslado ${transfer.transferCode} en ${safeToWhName}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    tx.update(transferRef, {
      status: 'RECIBIDO',
      receivedAt: today,
      receivedByName: actorOf(user),
      updatedAt: serverTimestamp(),
    });
  });
}

export async function cancelWarehouseTransferAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  transfer: WarehouseTransfer
): Promise<void> {
  if (transfer.status !== 'EN_TRANSITO') return;
  const transferRef = wsDoc(db, workspaceId, 'warehouse_transfers', transfer.id);

  await runTransaction(db, async (tx) => {
    const tSnap = await tx.get(transferRef);
    if (tSnap.data()?.status !== 'EN_TRANSITO') {
      throw new Error('Solo se pueden cancelar traslados EN_TRANSITO.');
    }

    const batchReads = new Map<string, number>();
    const prodStocks = new Map<string, number>();
    for (const item of transfer.items || []) {
      if (!batchReads.has(item.batchId)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', item.batchId));
        batchReads.set(item.batchId, Number(bSnap.data()?.availableQty ?? 0));
      }
      if (!prodStocks.has(item.productId)) {
        const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', item.productId));
        prodStocks.set(item.productId, Number(pSnap.data()?.currentStock ?? 0));
      }
    }

    for (const item of transfer.items || []) {
      const prev = batchReads.get(item.batchId) ?? 0;
      const restored = Number((prev + item.baseQuantity).toFixed(4));
      batchReads.set(item.batchId, restored);
      tx.update(wsDoc(db, workspaceId, 'inventory_batches', item.batchId), {
        availableQty: restored,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: transfer.companyId,
          productId: item.productId,
          productSku: item.productSku.trim().slice(0, 40),
          productName: item.productName.trim().slice(0, 160),
          movementType: 'REVERSO_ANULACION',
          documentRef: transfer.transferCode.slice(0, 60),
          quantity: item.baseQuantity,
          unitCostUsd: item.unitCostUsd,
          resultingStock: Math.max(0, prodStocks.get(item.productId) ?? 0),
          warehouseId: transfer.fromWarehouseId,
          batchCode: item.batchCode.trim().slice(0, 64),
          notes: `Anulación traslado ${transfer.transferCode}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    tx.update(transferRef, {
      status: 'CANCELADO',
      updatedAt: serverTimestamp(),
    });
  });
}

// ---------- I2: BOM FORMULAS, PRODUCTION ORDERS & QA ----------

export async function saveBomFormula(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: Omit<BomFormula, 'id' | 'userId' | 'companyId' | 'createdAt' | 'updatedAt'> & { id?: string }
): Promise<string> {
  const id = input.id?.trim() || makeSafeId('bom');
  const payload = stripUndefinedDeep({
    companyId,
    bomCode: input.bomCode.trim().toUpperCase().slice(0, 40),
    version: Math.max(1, Math.round(Number(input.version || 1))),
    outputProductId: input.outputProductId,
    outputSku: input.outputSku.trim().toUpperCase().slice(0, 40),
    outputName: input.outputName.trim().slice(0, 140),
    outputQty: Math.max(0.01, Number(input.outputQty || 1)),
    outputUom: (input.outputUom || 'UND').trim().toUpperCase().slice(0, 16),
    expectedYieldPercent: Math.max(1, Math.min(100, Number(input.expectedYieldPercent || 98))),
    estimatedLaborCostUsd: Math.max(0, Number(input.estimatedLaborCostUsd || 0)),
    estimatedOverheadCostUsd: Math.max(0, Number(input.estimatedOverheadCostUsd || 0)),
    ingredients: (input.ingredients || []).slice(0, 100),
    processSteps: (input.processSteps || []).filter((s) => s.trim()).slice(0, 30),
    safetyPpeNotes: (input.safetyPpeNotes || '').trim().slice(0, 400),
    active: input.active !== false,
    updatedAt: serverTimestamp(),
  });
  if (input.id) {
    await updateDoc(wsDoc(db, workspaceId, 'bom_formulas', id), payload);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'bom_formulas', id), {
      userId: user.uid,
      ...payload,
      createdAt: serverTimestamp(),
    });
  }
  return id;
}

export async function createProductionOrderRecord(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  bom: BomFormula,
  input: {
    sourceWarehouseId: string;
    targetWarehouseId: string;
    plannedQty: number;
    batchCode: string;
    expirationDate?: string;
    assignedOperatorName?: string;
    notes?: string;
    existingOrdersCount: number;
    productsById: Record<string, Product>;
  }
): Promise<string> {
  const id = makeSafeId('op');
  const today = todayIso();
  const correlative = await getNextAtomicCorrelativeCloud(workspaceId, 'PRODUCTION_ORDER', 'OP');
  const orderCode = (correlative?.code || fallbackDocCode('OP')).slice(0, 40);
  const estTotalCost =
    bom.outputQty > 0
      ? calculateBomTheoreticalCost(bom, input.productsById) * (input.plannedQty / bom.outputQty)
      : 0;
  const ratio = bom.outputQty > 0 ? input.plannedQty / bom.outputQty : 1;

  await setDoc(
    wsDoc(db, workspaceId, 'production_orders', id),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      orderCode,
      bomId: bom.id,
      bomVersion: bom.version || 1,
      outputProductId: bom.outputProductId,
      outputSku: bom.outputSku,
      outputName: bom.outputName,
      sourceWarehouseId: input.sourceWarehouseId,
      targetWarehouseId: input.targetWarehouseId,
      plannedQty: Math.max(0.01, input.plannedQty),
      actualProducedQty: 0,
      scrapQty: 0,
      deviationReason: '',
      outputBatchId: '',
      batchCode: input.batchCode.trim().toUpperCase().slice(0, 64),
      expirationDate: (input.expirationDate || '').trim().slice(0, 20),
      status: 'PLANIFICADA',
      consumedBatches: [],
      totalMaterialCostUsd: Number(estTotalCost.toFixed(4)),
      laborCostUsd: Number(((bom.estimatedLaborCostUsd || 0) * ratio).toFixed(4)),
      overheadCostUsd: Number(((bom.estimatedOverheadCostUsd || 0) * ratio).toFixed(4)),
      actualUnitCostUsd: 0,
      plannedDate: today,
      startedAt: '',
      completedAt: '',
      assignedOperatorName: (input.assignedOperatorName || actorOf(user)).trim().slice(0, 100),
      notes: (input.notes || '').trim().slice(0, 300),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  return id;
}

export async function generateMrpShortagePurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  order: ProductionOrder,
  shortages: Array<{ product: Product; shortageQty: number }>
): Promise<string> {
  const valid = shortages.filter((s) => s.shortageQty > 0.0001);
  if (valid.length === 0) throw new Error('No hay faltantes MRP para solicitar compra.');
  const prId = makeSafeId('pr');
  const code = `PR-IND-${String(Date.now()).slice(-6)}`;
  const items = valid.map((s) => ({
    productId: s.product.id,
    sku: s.product.sku,
    description: s.product.description,
    uom: s.product.baseUom || s.product.uom,
    quantity: Number(s.shortageQty.toFixed(2)),
    unitCostUsd: Number(s.product.averageCostUsd || 0),
    ivaPercent: s.product.ivaPercent ?? 16,
  }));
  const subtotalUsd = items.reduce((acc, i) => acc + i.quantity * i.unitCostUsd, 0);
  const ivaUsd = items.reduce((acc, i) => acc + i.quantity * i.unitCostUsd * ((i.ivaPercent || 0) / 100), 0);

  await setDoc(
    wsDoc(db, workspaceId, 'purchase_requests', prId),
    stripUndefinedDeep({
      userId: user.uid,
      companyId,
      requestCode: code,
      title: `Reposición MRP ${order.orderCode} (${order.outputSku})`.slice(0, 120),
      requesterName: actorOf(user),
      supplierId: '',
      supplierName: 'Por Cotizar (MRP Planta)',
      urgency: 'ALTA',
      status: 'PENDIENTE',
      justification: `Faltantes de materia prima detectados para Orden de Producción ${order.orderCode}`,
      items,
      subtotalUsd: Number(subtotalUsd.toFixed(2)),
      ivaUsd: Number(ivaUsd.toFixed(2)),
      withholdingUsd: 0,
      totalUsd: Number((subtotalUsd + ivaUsd).toFixed(2)),
      aiRecommendation: '',
      aiRecommendedSupplier: '',
      aiDecisionScore: 0,
      approverNotes: '',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  return code;
}

export async function startProductionOrderAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  order: ProductionOrder,
  bom: BomFormula,
  productsById: Record<string, Product>,
  allBatches: InventoryBatch[]
): Promise<void> {
  if (order.status !== 'PLANIFICADA') {
    throw new Error('Solo pueden iniciarse órdenes en estado PLANIFICADA.');
  }
  const today = todayIso();
  const ratio = bom.outputQty > 0 ? order.plannedQty / bom.outputQty : 1;
  const consumed: ProductionConsumedBatch[] = [];

  for (const ing of bom.ingredients || []) {
    const prod = productsById[ing.productId];
    const perBatchBase =
      Number(ing.baseQuantity || 0) > 0
        ? Number(ing.baseQuantity)
        : prod
          ? convertToBaseQty(ing.quantity, ing.uom, prod)
          : ing.quantity;
    const reqBase = perBatchBase * ratio * (1 + Math.max(0, Number(ing.scrapAllowancePercent || 0)) / 100);
    const alloc = allocateBatchesFefo(allBatches, ing.productId, reqBase, order.sourceWarehouseId, today);
    if (!alloc.fulfilled) {
      throw new Error(
        `Falta stock FEFO aprobado de ${ing.productSku} (${alloc.missingBaseQty.toFixed(2)} ${ing.uom}).`
      );
    }
    for (const slice of alloc.allocations) {
      const unitCost = Number(slice.batch.unitCostUsd || prod?.averageCostUsd || 0);
      consumed.push({
        ingredientProductId: ing.productId,
        ingredientSku: ing.productSku,
        ingredientName: ing.productName,
        batchId: slice.batch.id,
        batchCode: slice.batch.batchCode,
        warehouseId: slice.batch.warehouseId,
        consumedBaseQty: slice.takeBaseQty,
        unitCostUsd: unitCost,
        totalCostUsd: Number((slice.takeBaseQty * unitCost).toFixed(4)),
      });
    }
  }

  const totalMaterialCost = consumed.reduce((acc, c) => acc + c.totalCostUsd, 0);
  const opRef = wsDoc(db, workspaceId, 'production_orders', order.id);

  await runTransaction(db, async (tx) => {
    const opSnap = await tx.get(opRef);
    if (opSnap.data()?.status !== 'PLANIFICADA') {
      throw new Error('La OP ya fue iniciada por otro operador.');
    }

    const batchStock = new Map<string, number>();
    const prodStock = new Map<string, number>();
    for (const c of consumed) {
      if (!batchStock.has(c.batchId)) {
        const bSnap = await tx.get(wsDoc(db, workspaceId, 'inventory_batches', c.batchId));
        if (!bSnap.exists()) {
          throw new Error(`El lote ${c.batchCode} ya no existe.`);
        }
        const bData = bSnap.data();
        const qaStatus = String(bData?.qaStatus || '');
        if (qaStatus !== 'APROBADO') {
          throw new Error(`Bloqueo QA: El lote ${c.batchCode} está en estado ${qaStatus || 'NO APROBADO'}.`);
        }
        const exp = String(bData?.expirationDate || '').trim();
        if (exp && exp < today) {
          throw new Error(`El lote ${c.batchCode} venció el ${exp}.`);
        }
        batchStock.set(c.batchId, Number(bData?.availableQty ?? 0));
      }
      if (!prodStock.has(c.ingredientProductId)) {
        const pSnap = await tx.get(wsDoc(db, workspaceId, 'products', c.ingredientProductId));
        prodStock.set(c.ingredientProductId, Number(pSnap.data()?.currentStock ?? 0));
      }
    }

    for (const c of consumed) {
      const bAvail = batchStock.get(c.batchId) ?? 0;
      if (bAvail + 0.0001 < c.consumedBaseQty) {
        throw new Error(`El lote ${c.batchCode} no tiene saldo suficiente.`);
      }
      const nextB = Math.max(0, Number((bAvail - c.consumedBaseQty).toFixed(4)));
      batchStock.set(c.batchId, nextB);
      tx.update(wsDoc(db, workspaceId, 'inventory_batches', c.batchId), {
        availableQty: nextB,
        updatedAt: serverTimestamp(),
      });

      const pCur = prodStock.get(c.ingredientProductId) ?? 0;
      const nextP = Math.max(0, Number((pCur - c.consumedBaseQty).toFixed(4)));
      prodStock.set(c.ingredientProductId, nextP);
      tx.update(wsDoc(db, workspaceId, 'products', c.ingredientProductId), {
        currentStock: nextP,
        updatedAt: serverTimestamp(),
      });

      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: order.companyId,
          productId: c.ingredientProductId,
          productSku: c.ingredientSku,
          productName: c.ingredientName,
          movementType: 'SALIDA_PRODUCCION',
          documentRef: order.orderCode.slice(0, 60),
          quantity: c.consumedBaseQty,
          unitCostUsd: c.unitCostUsd,
          resultingStock: nextP,
          warehouseId: c.warehouseId,
          batchCode: c.batchCode.trim().slice(0, 64),
          notes: `Consumo en OP ${order.orderCode} para ${order.outputSku}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    tx.update(opRef, {
      status: 'EN_PROCESO',
      startedAt: today,
      consumedBatches: consumed,
      totalMaterialCostUsd: Number(totalMaterialCost.toFixed(4)),
      updatedAt: serverTimestamp(),
    });
  });
}

export async function completeProductionOrderAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  order: ProductionOrder,
  bom: BomFormula,
  input: {
    actualProducedQty: number;
    scrapQty: number;
    laborCostUsd: number;
    overheadCostUsd: number;
    deviationReason?: string;
    sendToQuarantineQa: boolean;
    targetWarehouseName: string;
    expirationDate?: string;
  }
): Promise<string> {
  if (order.status !== 'EN_PROCESO') {
    throw new Error('Solo pueden cerrarse órdenes EN_PROCESO.');
  }
  if (input.actualProducedQty <= 0) {
    throw new Error('La cantidad producida real debe ser mayor a cero.');
  }
  if (
    requiresScrapDeviationReason(order.plannedQty, input.actualProducedQty, bom.expectedYieldPercent || 98) &&
    !(input.deviationReason || '').trim()
  ) {
    throw new Error('Debes indicar el motivo de desviación de rendimiento/merma.');
  }

  const today = todayIso();
  const totalCost =
    Math.max(0, Number(order.totalMaterialCostUsd || 0)) +
    Math.max(0, input.laborCostUsd) +
    Math.max(0, input.overheadCostUsd);
  const actualUnitCost = Number((totalCost / input.actualProducedQty).toFixed(4));
  const outBatchId = makeSafeId('lot');
  const finalBatchCode = (order.batchCode || `LOT-${order.orderCode}`).trim().toUpperCase().slice(0, 64);
  const safeTargetWarehouseName = (input.targetWarehouseName || 'Almacén Producto Terminado').trim().slice(0, 100);
  const opRef = wsDoc(db, workspaceId, 'production_orders', order.id);
  const prodRef = wsDoc(db, workspaceId, 'products', order.outputProductId);
  const batchRef = wsDoc(db, workspaceId, 'inventory_batches', outBatchId);

  await runTransaction(db, async (tx) => {
    const opSnap = await tx.get(opRef);
    if (opSnap.data()?.status !== 'EN_PROCESO') {
      throw new Error('La orden de producción ya fue cerrada o no está EN_PROCESO.');
    }
    const pSnap = await tx.get(prodRef);
    const curStock = Number(pSnap.data()?.currentStock ?? 0);
    const curAvg = Number(pSnap.data()?.averageCostUsd ?? 0);
    const qaStatus: BatchQaStatus = input.sendToQuarantineQa ? 'CUARENTENA' : 'APROBADO';

    tx.set(
      batchRef,
      stripUndefinedDeep({
        userId: user.uid,
        companyId: order.companyId,
        productId: order.outputProductId,
        productSku: order.outputSku,
        productName: order.outputName,
        warehouseId: order.targetWarehouseId,
        warehouseName: safeTargetWarehouseName,
        batchCode: finalBatchCode,
        supplierBatchCode: '',
        sourceType: 'PRODUCCION',
        sourceDocRef: order.orderCode.slice(0, 60),
        manufactureDate: today,
        expirationDate: (input.expirationDate || order.expirationDate || '').trim().slice(0, 20),
        initialQty: input.actualProducedQty,
        availableQty: input.actualProducedQty,
        reservedQty: 0,
        unitCostUsd: actualUnitCost,
        qaStatus,
        coaUrl: '',
        notes: `Producido en ${order.orderCode} · Merma: ${input.scrapQty}`.slice(0, 300),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );

    if (!input.sendToQuarantineQa) {
      const nextStock = Number((curStock + input.actualProducedQty).toFixed(4));
      const nextAvg =
        nextStock > 0
          ? Number(
              (
                (Math.max(0, curStock) * Math.max(0, curAvg) +
                  input.actualProducedQty * actualUnitCost) /
                nextStock
              ).toFixed(4)
            )
          : actualUnitCost;
      tx.update(prodRef, {
        currentStock: nextStock,
        averageCostUsd: nextAvg,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: order.companyId,
          productId: order.outputProductId,
          productSku: order.outputSku,
          productName: order.outputName,
          movementType: 'ENTRADA_PRODUCCION',
          documentRef: order.orderCode.slice(0, 60),
          quantity: input.actualProducedQty,
          unitCostUsd: actualUnitCost,
          resultingStock: nextStock,
          warehouseId: order.targetWarehouseId,
          batchCode: finalBatchCode,
          notes: `Ingreso producto terminado ${order.orderCode}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    tx.update(
      opRef,
      stripUndefinedDeep({
        status: input.sendToQuarantineQa ? 'EN_CUARENTENA_QA' : 'COMPLETADA',
        actualProducedQty: input.actualProducedQty,
        scrapQty: Math.max(0, input.scrapQty),
        deviationReason: (input.deviationReason || '').trim().slice(0, 240),
        laborCostUsd: Math.max(0, input.laborCostUsd),
        overheadCostUsd: Math.max(0, input.overheadCostUsd),
        actualUnitCostUsd: actualUnitCost,
        outputBatchId: outBatchId,
        batchCode: finalBatchCode,
        completedAt: today,
        updatedAt: serverTimestamp(),
      })
    );
  });

  return outBatchId;
}

export async function recordQaInspectionAtomic(
  db: Firestore,
  workspaceId: string,
  user: User,
  batch: InventoryBatch,
  input: {
    inspectionCode: string;
    parameters: QaParameterMeasurement[];
    decision: 'APROBADO' | 'RETENIDO' | 'RECHAZADO';
    coaDocumentUrl?: string;
    notes?: string;
    linkedOrder?: ProductionOrder | null;
  }
): Promise<string> {
  if (!input.parameters || input.parameters.length === 0) {
    throw new Error('Agrega al menos un parámetro de control QA.');
  }
  const today = todayIso();
  const qaId = makeSafeId('qa');
  const batchRef = wsDoc(db, workspaceId, 'inventory_batches', batch.id);
  const prodRef = wsDoc(db, workspaceId, 'products', batch.productId);
  const qaRef = wsDoc(db, workspaceId, 'qa_inspections', qaId);
  const linkedOpRef = input.linkedOrder ? wsDoc(db, workspaceId, 'production_orders', input.linkedOrder.id) : null;
  const safeBatchCode = batch.batchCode.trim().toUpperCase().slice(0, 64);

  await runTransaction(db, async (tx) => {
    const bSnap = await tx.get(batchRef);
    const prevQa = String(bSnap.data()?.qaStatus || batch.qaStatus || 'CUARENTENA');
    const avail = Number(bSnap.data()?.availableQty ?? batch.availableQty ?? 0);
    const pSnap = await tx.get(prodRef);
    const curStock = Number(pSnap.data()?.currentStock ?? 0);
    const curAvg = Number(pSnap.data()?.averageCostUsd ?? 0);
    const linkedOpSnap = linkedOpRef ? await tx.get(linkedOpRef) : null;
    const resolvedUnitCost = Number(bSnap.data()?.unitCostUsd ?? batch.unitCostUsd ?? curAvg ?? 0);

    const newBatchQa: BatchQaStatus =
      input.decision === 'APROBADO'
        ? 'APROBADO'
        : input.decision === 'RECHAZADO'
          ? 'RECHAZADO'
          : 'CUARENTENA';

    tx.update(
      batchRef,
      stripUndefinedDeep({
        qaStatus: newBatchQa,
        ...(input.coaDocumentUrl ? { coaUrl: input.coaDocumentUrl.trim().slice(0, 600) } : {}),
        ...(input.decision === 'RECHAZADO' ? { availableQty: 0 } : {}),
        updatedAt: serverTimestamp(),
      })
    );

    if (input.decision === 'APROBADO' && prevQa !== 'APROBADO' && avail > 0) {
      const nextStock = Number((curStock + avail).toFixed(4));
      const unitCost = resolvedUnitCost > 0 ? resolvedUnitCost : curAvg;
      const nextAvg =
        nextStock > 0 && unitCost > 0
          ? Number(((Math.max(0, curStock) * Math.max(0, curAvg) + avail * unitCost) / nextStock).toFixed(4))
          : curAvg;
      tx.update(prodRef, {
        currentStock: nextStock,
        averageCostUsd: nextAvg,
        updatedAt: serverTimestamp(),
      });
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: batch.companyId,
          productId: batch.productId,
          productSku: batch.productSku,
          productName: batch.productName,
          movementType: batch.sourceType === 'PRODUCCION' ? 'ENTRADA_PRODUCCION' : 'AJUSTE_POSITIVO',
          documentRef: input.inspectionCode.trim().slice(0, 60),
          quantity: avail,
          unitCostUsd: unitCost,
          resultingStock: nextStock,
          warehouseId: batch.warehouseId,
          batchCode: safeBatchCode,
          notes: `Liberación QA ${input.inspectionCode} lote ${safeBatchCode}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    } else if (input.decision === 'RECHAZADO' && avail > 0) {
      const nextStock = prevQa === 'APROBADO' ? Math.max(0, Number((curStock - avail).toFixed(4))) : curStock;
      if (prevQa === 'APROBADO') {
        tx.update(prodRef, {
          currentStock: nextStock,
          updatedAt: serverTimestamp(),
        });
      }
      tx.set(
        wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')),
        stripUndefinedDeep({
          userId: user.uid,
          companyId: batch.companyId,
          productId: batch.productId,
          productSku: batch.productSku,
          productName: batch.productName,
          movementType: 'MERMA_CUARENTENA',
          documentRef: input.inspectionCode.trim().slice(0, 60),
          quantity: avail,
          unitCostUsd: resolvedUnitCost,
          resultingStock: nextStock,
          warehouseId: batch.warehouseId,
          batchCode: safeBatchCode,
          notes: `Rechazo QA ${input.inspectionCode}: ${(input.notes || '').trim()}`.slice(0, 240),
          actorName: actorOf(user),
          createdAt: serverTimestamp(),
        })
      );
    }

    if (linkedOpRef && linkedOpSnap?.exists() && linkedOpSnap.data()?.status === 'EN_CUARENTENA_QA') {
      tx.update(linkedOpRef, {
        status: input.decision === 'APROBADO' ? 'COMPLETADA' : input.decision === 'RECHAZADO' ? 'CANCELADA' : 'EN_CUARENTENA_QA',
        updatedAt: serverTimestamp(),
      });
    }

    tx.set(
      qaRef,
      stripUndefinedDeep({
        userId: user.uid,
        companyId: batch.companyId,
        inspectionCode: input.inspectionCode.trim().toUpperCase().slice(0, 40),
        batchId: batch.id,
        batchCode: safeBatchCode,
        productId: batch.productId,
        productSku: batch.productSku,
        productName: batch.productName,
        productionOrderId: input.linkedOrder?.id || '',
        productionOrderCode: input.linkedOrder?.orderCode || '',
        inspectorName: actorOf(user),
        inspectionDate: today,
        parameters: input.parameters,
        decision: input.decision,
        coaDocumentUrl: (input.coaDocumentUrl || '').trim().slice(0, 600),
        notes: (input.notes || '').trim().slice(0, 300),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
  });

  return qaId;
}

// ---------- PRINTABLE PDF PREVIEW REPORTS (USING printHtmlDocument) ----------

export function printFefoPickingDocument(
  company: Company | null,
  warehouseName: string,
  batches: InventoryBatch[]
): void {
  const rows = batches
    .map(
      (b, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td style="font-family:monospace;font-weight:700">${escapeHtml(b.batchCode)}</td>
        <td><strong>${escapeHtml(b.productSku)}</strong> · ${escapeHtml(b.productName)}</td>
        <td>${escapeHtml(b.warehouseName)}</td>
        <td>${escapeHtml(b.expirationDate || 'Sin venc.')}</td>
        <td style="text-align:right;font-family:monospace;font-weight:700">${Number(b.availableQty || 0).toFixed(2)}</td>
        <td>${escapeHtml(b.qaStatus)}</td>
      </tr>`
    )
    .join('');

  printHtmlDocument(
    `Picking FEFO - ${warehouseName}`,
    `
    <div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="display:flex;justify-content:space-between;align-items:flex-start;border-bottom:2px solid #0f172a;padding-bottom:10px;margin-bottom:14px;">
        <div>
          <h2 style="margin:0;font-size:18px;color:#0f172a;">LISTA DE PICKING Y DESPACHO FEFO</h2>
          <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · RIF ${escapeHtml(company?.rif || '')}</p>
        </div>
        <div style="text-align:right;font-size:11px;color:#334155;">
          <div><strong>Almacén:</strong> ${escapeHtml(warehouseName)}</div>
          <div><strong>Fecha:</strong> ${escapeHtml(todayIso())}</div>
        </div>
      </div>
      <table style="width:100%;border-collapse:collapse;font-size:11px;">
        <thead>
          <tr style="background:#f1f5f9;text-align:left;">
            <th style="padding:6px;border:1px solid #cbd5e1;">#</th>
            <th style="padding:6px;border:1px solid #cbd5e1;">Lote</th>
            <th style="padding:6px;border:1px solid #cbd5e1;">SKU / Producto</th>
            <th style="padding:6px;border:1px solid #cbd5e1;">Almacén</th>
            <th style="padding:6px;border:1px solid #cbd5e1;">Vencimiento (FEFO)</th>
            <th style="padding:6px;border:1px solid #cbd5e1;text-align:right;">Disponible</th>
            <th style="padding:6px;border:1px solid #cbd5e1;">QA</th>
          </tr>
        </thead>
        <tbody>${rows || '<tr><td colspan="7" style="padding:12px;text-align:center;">Sin lotes disponibles</td></tr>'}</tbody>
      </table>
    </div>`
  );
}

export function printManufacturingOrderDocument(
  company: Company | null,
  order: ProductionOrder,
  bom: BomFormula | undefined,
  productsById: Record<string, Product>
): void {
  const warnings = bom ? detectChemicalIncompatibilities(bom.ingredients || [], productsById) : [];
  const ratio = bom && bom.outputQty > 0 ? order.plannedQty / bom.outputQty : 1;
  const ingRows = (bom?.ingredients || [])
    .map((ing) => {
      const qty = (ing.quantity * ratio).toFixed(2);
      return `<tr>
        <td style="padding:6px;border:1px solid #cbd5e1;font-family:monospace;">${escapeHtml(ing.productSku)}</td>
        <td style="padding:6px;border:1px solid #cbd5e1;">${escapeHtml(ing.productName)}</td>
        <td style="padding:6px;border:1px solid #cbd5e1;text-align:right;font-family:monospace;font-weight:700;">${qty} ${escapeHtml(ing.uom)}</td>
        <td style="padding:6px;border:1px solid #cbd5e1;text-align:right;">${Number(ing.scrapAllowancePercent || 0)}%</td>
      </tr>`;
    })
    .join('');

  printHtmlDocument(
    `Orden de Produccion ${order.orderCode}`,
    `
    <div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="display:flex;justify-content:space-between;border-bottom:2px solid #0f172a;padding-bottom:10px;margin-bottom:12px;">
        <div>
          <h2 style="margin:0;font-size:18px;">ORDEN DE PRODUCCIÓN · ${escapeHtml(order.orderCode)}</h2>
          <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · Estado: <strong>${escapeHtml(order.status)}</strong></p>
        </div>
        <div style="text-align:right;font-size:11px;">
          <div><strong>Lote Salida:</strong> ${escapeHtml(order.batchCode || 'Por asignar')}</div>
          <div><strong>Operador:</strong> ${escapeHtml(order.assignedOperatorName || 'Planta')}</div>
        </div>
      </div>
      <div style="background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;padding:10px;margin-bottom:12px;font-size:12px;">
        <strong>Producto Terminado:</strong> [${escapeHtml(order.outputSku)}] ${escapeHtml(order.outputName)} ·
        <strong>Planificado:</strong> ${order.plannedQty} · <strong>Producido Real:</strong> ${order.actualProducedQty} ·
        <strong>Costo Unit. Real:</strong> $${Number(order.actualUnitCostUsd || 0).toFixed(4)}
      </div>
      ${
        warnings.length > 0
          ? `<div style="background:#fef2f2;border:1px solid #ef4444;color:#b91c1c;padding:8px;border-radius:8px;font-size:11px;margin-bottom:12px;">${warnings.map(escapeHtml).join('<br/>')}</div>`
          : ''
      }
      <h4 style="margin:8px 0 4px;font-size:12px;">Formulación e Ingredientes (Fórmula v${order.bomVersion})</h4>
      <table style="width:100%;border-collapse:collapse;font-size:11px;">
        <thead><tr style="background:#f1f5f9;text-align:left;">
          <th style="padding:6px;border:1px solid #cbd5e1;">SKU</th>
          <th style="padding:6px;border:1px solid #cbd5e1;">Ingrediente</th>
          <th style="padding:6px;border:1px solid #cbd5e1;text-align:right;">Cantidad Requerida</th>
          <th style="padding:6px;border:1px solid #cbd5e1;text-align:right;">Merma Est.</th>
        </tr></thead>
        <tbody>${ingRows}</tbody>
      </table>
      ${
        bom?.safetyPpeNotes
          ? `<p style="margin-top:12px;font-size:11px;color:#334155;"><strong>EPP y Seguridad:</strong> ${escapeHtml(bom.safetyPpeNotes)}</p>`
          : ''
      }
    </div>`
  );
}

export function printRecallTraceabilityDocument(
  company: Company | null,
  batchCode: string,
  batches: InventoryBatch[],
  orders: ProductionOrder[],
  qaRecords: QaInspection[],
  kardex: KardexMovement[]
): void {
  const kdxRows = kardex
    .slice(0, 40)
    .map(
      (k) => `<tr>
        <td style="padding:5px;border:1px solid #cbd5e1;font-family:monospace;">${escapeHtml(k.documentRef)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(k.movementType)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(k.productSku)} · ${escapeHtml(k.productName)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;text-align:right;font-family:monospace;">${Number(k.quantity || 0).toFixed(2)}</td>
        <td style="padding:5px;border:1px solid #cbd5e1;">${escapeHtml(k.notes)}</td>
      </tr>`
    )
    .join('');

  printHtmlDocument(
    `Recall 360 Lote ${batchCode}`,
    `
    <div style="font-family:Inter,Arial,sans-serif;padding:12px;">
      <div style="border-bottom:2px solid #0f172a;padding-bottom:8px;margin-bottom:12px;">
        <h2 style="margin:0;font-size:18px;">INFORME DE TRAZABILIDAD Y RECALL 360° · LOTE ${escapeHtml(batchCode)}</h2>
        <p style="margin:4px 0 0;font-size:12px;color:#475569;">${escapeHtml(company?.name || 'Kálpe ERP')} · Emitido ${escapeHtml(todayIso())}</p>
      </div>
      <p style="font-size:12px;"><strong>Lotes hallados:</strong> ${batches.length} · <strong>Órdenes OP vinculadas:</strong> ${orders.length} · <strong>Inspecciones QA:</strong> ${qaRecords.length}</p>
      <h4 style="margin:10px 0 4px;font-size:12px;">Movimientos Kardex y Trazabilidad de Lote</h4>
      <table style="width:100%;border-collapse:collapse;font-size:11px;">
        <thead><tr style="background:#f1f5f9;text-align:left;">
          <th style="padding:5px;border:1px solid #cbd5e1;">Ref.</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Tipo</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Producto</th>
          <th style="padding:5px;border:1px solid #cbd5e1;text-align:right;">Cantidad</th>
          <th style="padding:5px;border:1px solid #cbd5e1;">Detalle</th>
        </tr></thead>
        <tbody>${kdxRows || '<tr><td colspan="5" style="padding:10px;text-align:center;">Sin movimientos Kardex para este lote</td></tr>'}</tbody>
      </table>
    </div>`
  );
}
