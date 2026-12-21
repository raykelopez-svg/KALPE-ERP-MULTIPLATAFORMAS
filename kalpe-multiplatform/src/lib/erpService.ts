import {
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
  writeBatch,
  type Firestore,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import type {
  AccountingEntry,
  ClientInvoice,
  ClientSite,
  Company,
  DeliveryNote,
  DocumentLineItem,
  ErpRole,
  InterCompanyStockRequest,
  MachineryAsset,
  MachineryMovement,
  Product,
  PurchaseRequest,
  RecruitmentCandidate,
  Supplier,
  SupplierPriceEntry,
  VendorInvoice,
  Worker,
  WorkerLoan,
  WorkspaceAccessRequest,
} from './types';
import { companyCodeTag, makeSafeId, todayIso } from './formatters';

function wsDoc(db: Firestore, workspaceId: string, col: string, id: string) {
  return doc(db, 'workspaces', workspaceId, col, id);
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
  summary: string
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
  }
): Promise<string> {
  const workspaceId = makeSafeId('ws');
  const companyId = makeSafeId('cmp');
  const displayName = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);

  batch.set(doc(db, 'workspaces', workspaceId), {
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  batch.set(wsDoc(db, workspaceId, 'companies', companyId), {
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  // Always match Android's canonical settings/global document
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
  patch: { bcvRate?: number; activeCompanyId?: string }
): Promise<void> {
  // Android always reads & writes workspaces/{wsId}/settings/global
  const ref = wsDoc(db, workspaceId, 'settings', 'global');
  const existing = await getDoc(ref);
  if (!existing.exists()) {
    await setDoc(ref, {
      userId: user.uid,
      bcvRate: patch.bcvRate ?? 45,
      bcvLastSyncDate: todayIso(),
      bcvSource: 'MANUAL',
      activeCompanyId: patch.activeCompanyId ?? '',
      seeded: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    return;
  }
  await updateDoc(ref, {
    ...patch,
    ...(patch.bcvRate ? { bcvLastSyncDate: todayIso(), bcvSource: 'MANUAL' } : {}),
    updatedAt: serverTimestamp(),
  });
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
    pdfHeaderNote?: string;
    pdfFooterNote?: string;
  }
): Promise<string> {
  const id = makeSafeId('cmp');
  await setDoc(wsDoc(db, workspaceId, 'companies', id), {
    userId: user.uid,
    name: input.name.trim(),
    shortName: input.shortName.trim().toUpperCase(),
    rif: input.rif.trim().toUpperCase(),
    fiscalAddress: input.fiscalAddress.trim(),
    withholdingAgent: input.withholdingPercent > 0,
    withholdingPercent: input.withholdingPercent,
    warehouseName: input.warehouseName.trim() || 'Almacén Principal',
    prefixOc: (input.prefixOc || 'OC').trim().toUpperCase(),
    prefixNe: (input.prefixNe || 'NE').trim().toUpperCase(),
    nextNeNumber: 1,
    nextOcNumber: 1,
    pdfHeaderNote: (input.pdfHeaderNote || '').trim(),
    pdfFooterNote: (input.pdfFooterNote || '').trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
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
  const clean: Record<string, unknown> = { ...patch, updatedAt: serverTimestamp() };
  delete clean.id;
  delete clean.userId;
  if (typeof patch.withholdingPercent === 'number') {
    clean.withholdingAgent = patch.withholdingPercent > 0;
  }
  await updateDoc(wsDoc(db, workspaceId, 'companies', companyId), clean);
  await logAudit(db, workspaceId, user, companyId, role, 'CATALOGS', 'EDITAR_EMPRESA', patch.rif || companyId, `Datos fiscales actualizados: ${patch.name || companyId}`);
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
  }
): Promise<void> {
  const id = makeSafeId('prd');
  await setDoc(wsDoc(db, workspaceId, 'products', id), {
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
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
  await updateDoc(wsDoc(db, workspaceId, 'products', product.id), {
    sku: (patch.sku ?? product.sku).trim().toUpperCase(),
    category: (patch.category ?? product.category).trim() || 'GENERAL',
    description: (patch.description ?? product.description).trim(),
    uom: (patch.uom ?? product.uom).trim().toUpperCase() || 'UND',
    ivaPercent: patch.ivaPercent ?? product.ivaPercent,
    averageCostUsd: Math.max(0, Number(patch.averageCostUsd ?? product.averageCostUsd)),
    minStock: Math.max(0, Number(patch.minStock ?? product.minStock)),
    specs: (patch.specs ?? product.specs).trim(),
    updatedAt: serverTimestamp(),
  });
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
    notes: reason.trim() || 'Ajuste manual de stock desde escritorio',
    actorName: (user.displayName || user.email || 'Usuario').slice(0, 100),
    createdAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(
    db,
    workspaceId,
    user,
    product.companyId,
    role,
    'KARDEX',
    'AJUSTE_STOCK',
    product.sku,
    `Ajuste ${delta >= 0 ? '+' : ''}${delta} en ${product.description} (Stock: ${nextStock})`
  );
}

// ---------- CLIENTS ----------
export async function createClientSite(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: Partial<ClientSite> & { name: string }
): Promise<void> {
  await setDoc(wsDoc(db, workspaceId, 'clients', makeSafeId('cli')), {
    userId: user.uid,
    companyId,
    name: input.name.trim(),
    address: (input.address || '').trim(),
    mapsUrl: (input.mapsUrl || '').trim(),
    active: input.active ?? true,
    contactName: (input.contactName || '').trim(),
    contactPhone: (input.contactPhone || '').trim(),
    dotationSummary: (input.dotationSummary || '').trim(),
    assignedLeaderName: (input.assignedLeaderName || '').trim(),
    operatorCount: Number(input.operatorCount || 0),
    utilityCount: Number(input.utilityCount || 0),
    vacationerCount: Number(input.vacationerCount || 0),
    uniformType: (input.uniformType || '').trim(),
    eppFrequency: (input.eppFrequency || '').trim(),
    workStartTime: (input.workStartTime || '').trim(),
    workEndTime: (input.workEndTime || '').trim(),
    workDaysPattern: (input.workDaysPattern || '').trim(),
    rif: (input.rif || '').trim().toUpperCase(),
    legalName: (input.legalName || '').trim(),
    paymentTerms: (input.paymentTerms || '').trim(),
    commercialNotes: (input.commercialNotes || '').trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function updateClientSite(
  db: Firestore,
  workspaceId: string,
  clientId: string,
  patch: Partial<ClientSite>
): Promise<void> {
  const clean: Record<string, unknown> = { ...patch, updatedAt: serverTimestamp() };
  delete clean.id;
  delete clean.userId;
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
  await setDoc(wsDoc(db, workspaceId, 'suppliers', makeSafeId('sup')), {
    userId: user.uid,
    name: input.name.trim(),
    rif: (input.rif || '').trim().toUpperCase(),
    paymentTerms: (input.paymentTerms || 'CONTADO').trim(),
    pricesIncludeIva: Boolean(input.pricesIncludeIva),
    minOrderUsd: Math.max(0, Number(input.minOrderUsd || 0)),
    logisticsMode: input.logisticsMode || 'DELIVERY_GRATIS',
    fixedFreightUsd: Math.max(0, Number(input.fixedFreightUsd || 0)),
    corridor: (input.corridor || '').trim(),
    distanceKm: Number(input.distanceKm || 0),
    travelMinutes: Number(input.travelMinutes || 0),
    phone: (input.phone || '').trim(),
    whatsapp: (input.whatsapp || '').trim(),
    address: (input.address || '').trim(),
    mapsUrl: (input.mapsUrl || '').trim(),
    contactName: (input.contactName || '').trim(),
    category: (input.category || '').trim(),
    bankDetails: (input.bankDetails || '').trim(),
    notes: (input.notes || '').trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function updateSupplier(
  db: Firestore,
  workspaceId: string,
  supplierId: string,
  patch: Partial<Supplier>
): Promise<void> {
  const clean: Record<string, unknown> = { ...patch, updatedAt: serverTimestamp() };
  delete clean.id;
  delete clean.userId;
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
  const payload = {
    userId: user.uid,
    productSku: entry.productSku.trim().toUpperCase(),
    productDescription: entry.productDescription.trim(),
    supplierId: entry.supplierId,
    supplierName: entry.supplierName,
    unitPriceUsd: Math.max(0, Number(entry.unitPriceUsd)),
    includesIva: Boolean(entry.includesIva),
    presentation: (entry.presentation || '').trim(),
    notes: (entry.notes || '').trim(),
    updatedAt: serverTimestamp(),
  };
  if (entry.id) {
    await updateDoc(wsDoc(db, workspaceId, 'supplier_prices', id), payload);
  } else {
    await setDoc(wsDoc(db, workspaceId, 'supplier_prices', id), {
      ...payload,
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
    items: Array<{ product: Product; quantity: number }>;
  }
): Promise<string> {
  const controlNumber = `${company.prefixNe || 'NE'}-${String(company.nextNeNumber || 1).padStart(5, '0')}`;
  const noteId = makeSafeId('ne');
  const docItems: DocumentLineItem[] = input.items.map(({ product, quantity }) => ({
    productId: product.id,
    sku: product.sku,
    description: product.description,
    uom: product.uom,
    quantity,
    unitCostUsd: product.averageCostUsd,
    ivaPercent: product.ivaPercent,
  }));
  const totalUsd = Number(
    docItems.reduce((acc, it) => acc + it.quantity * it.unitCostUsd, 0).toFixed(2)
  );
  const actor = (user.displayName || user.email || 'Almacén').slice(0, 100);
  const batch = writeBatch(db);

  batch.set(wsDoc(db, workspaceId, 'delivery_notes', noteId), {
    userId: user.uid,
    companyId: company.id,
    controlNumber,
    noteType: input.noteType,
    noteScope: input.noteScope || 'MATERIALES',
    serviceType: input.serviceType || 'FIJO',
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
    nextNeNumber: (company.nextNeNumber || 1) + 1,
    updatedAt: serverTimestamp(),
  });

  for (const { product, quantity } of input.items) {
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

  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'NOTES', 'EMITIR_NOTA', controlNumber, `${input.noteType} emitida a ${input.clientName} por $${totalUsd}`);
  return controlNumber;
}

export async function updateDeliveryNote(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  note: DeliveryNote,
  patch: Partial<Pick<DeliveryNote, 'receiverName' | 'carrierName' | 'notes' | 'dispatchStatus' | 'transportTripCode'>>
): Promise<void> {
  await updateDoc(wsDoc(db, workspaceId, 'delivery_notes', note.id), {
    ...patch,
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, note.companyId, role, 'NOTES', 'EDITAR_NOTA', note.controlNumber, `Actualizada nota ${note.controlNumber} (${patch.dispatchStatus || note.dispatchStatus})`);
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
  const actor = (user.displayName || user.email || 'Gerencia').slice(0, 100);
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'delivery_notes', note.id), {
    status: 'ANULADA',
    voidReason: reason.trim(),
    updatedAt: serverTimestamp(),
  });
  for (const item of note.items) {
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

// ---------- PURCHASES ----------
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
  }
): Promise<string> {
  const requestCode = `${company.prefixOc || 'OC'}-${String(company.nextOcNumber || 1).padStart(5, '0')}`;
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
    title: input.title.trim(),
    requesterName: (user.displayName || user.email || 'Compras').slice(0, 100),
    supplierId: input.supplierId,
    supplierName: input.supplierName,
    urgency: input.urgency,
    status: 'PENDIENTE',
    justification: input.justification.trim(),
    items: input.items,
    subtotalUsd,
    ivaUsd,
    withholdingUsd,
    totalUsd,
    aiRecommendation: '',
    aiRecommendedSupplier: input.supplierName,
    aiDecisionScore: 80,
    approverNotes: '',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'companies', company.id), {
    nextOcNumber: (company.nextOcNumber || 1) + 1,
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
  await updateDoc(wsDoc(db, workspaceId, 'purchase_requests', req.id), {
    status: decision,
    approverNotes: notes.trim(),
    supplierId: req.supplierId,
    supplierName: req.supplierName,
    selectedSupplierReason: notes.trim() || 'Decisión de Gerencia',
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, req.companyId, role, 'PURCHASES', decision, req.requestCode, `${decision} por Gerencia: ${notes || req.title}`);
}

export async function receivePurchaseRequest(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  req: PurchaseRequest,
  products: Product[]
): Promise<void> {
  const actor = (user.displayName || user.email || 'Almacén').slice(0, 100);
  const batch = writeBatch(db);
  batch.update(wsDoc(db, workspaceId, 'purchase_requests', req.id), {
    status: 'RECIBIDA',
    approverNotes: req.approverNotes || 'Recibida en almacén',
    updatedAt: serverTimestamp(),
  });
  for (const item of req.items) {
    const prod = products.find((p) => p.id === item.productId || p.sku === item.sku);
    if (!prod) continue;
    const nextStock = Number((prod.currentStock + item.quantity).toFixed(2));
    batch.update(wsDoc(db, workspaceId, 'products', prod.id), {
      currentStock: nextStock,
      averageCostUsd: item.unitCostUsd > 0 ? item.unitCostUsd : prod.averageCostUsd,
      updatedAt: serverTimestamp(),
    });
    batch.set(wsDoc(db, workspaceId, 'kardex', makeSafeId('kdx')), {
      userId: user.uid,
      companyId: req.companyId,
      productId: prod.id,
      productSku: prod.sku,
      productName: prod.description,
      movementType: 'ENTRADA_COMPRA',
      documentRef: req.requestCode,
      quantity: item.quantity,
      unitCostUsd: item.unitCostUsd,
      resultingStock: nextStock,
      notes: `Recepción OC ${req.requestCode} — ${req.supplierName}`,
      actorName: actor,
      createdAt: serverTimestamp(),
    });
  }
  await batch.commit();
  await logAudit(db, workspaceId, user, req.companyId, role, 'PURCHASES', 'RECIBIR_OC', req.requestCode, `Mercancía ingresada al almacén`);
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
    workflowStage: 'REGISTRADA_ADMIN',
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
  const clean: Record<string, unknown> = { ...patch, updatedAt: serverTimestamp() };
  delete clean.id;
  delete clean.userId;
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
  await updateDoc(wsDoc(db, workspaceId, 'vendor_invoices', inv.id), {
    status: 'ANULADA',
    voidReason: reason.trim(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'ANULAR_CXP', inv.invoiceNumber, `Anulada CxP: ${reason}`);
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
      notes: `Auto-registrado desde CxP`,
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
  }
): Promise<void> {
  const ivaUsd = Number(((input.subtotalUsd * input.ivaPercent) / 100).toFixed(2));
  const totalUsd = Number((input.subtotalUsd + ivaUsd).toFixed(2));
  await setDoc(wsDoc(db, workspaceId, 'client_invoices', makeSafeId('cinv')), {
    userId: user.uid,
    companyId,
    invoiceNumber: input.invoiceNumber.trim(),
    controlNumber: input.controlNumber.trim(),
    clientName: input.clientName.trim(),
    clientRif: input.clientRif.trim().toUpperCase(),
    issueDate: input.issueDate || todayIso(),
    dueDate: input.dueDate || todayIso(),
    items: [],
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
      notes: `Auto-registrado desde CxC`,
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

// ---------- MACHINERY MOVEMENTS (ATOMIC TR / RT) ----------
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
    notes: string;
  }
): Promise<string> {
  const prefix = input.movementType === 'RETIRO' ? 'RT' : 'TR';
  const controlNumber = `${prefix}-${company.shortName || 'KP'}-${String(Date.now()).slice(-5)}`;
  const actor = (user.displayName || user.email || 'Mantenimiento').slice(0, 100);
  const batch = writeBatch(db);
  batch.set(wsDoc(db, workspaceId, 'machinery_movements', makeSafeId('mmv')), {
    userId: user.uid,
    companyId: company.id,
    controlNumber,
    movementType: input.movementType,
    assetId: asset.id,
    assetCode: asset.code,
    assetDescription: asset.description,
    originLocation: asset.currentLocation || 'Almacén',
    destinationLocation: input.destinationLocation.trim(),
    resultingStatus: input.resultingStatus,
    transportName: input.transportName.trim(),
    receiverName: input.receiverName.trim(),
    dispatcherName: actor,
    reason: input.reason.trim(),
    notes: input.notes.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.update(wsDoc(db, workspaceId, 'machinery_assets', asset.id), {
    currentLocation: input.destinationLocation.trim(),
    status: input.resultingStatus,
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
  await logAudit(db, workspaceId, user, company.id, role, 'MACHINERY', input.movementType, controlNumber, `${asset.code} movido a ${input.destinationLocation}`);
  return controlNumber;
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
    status: 'PENDIENTE',
    items: input.items,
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
    shirtSize: candidate.declaredShirtSize || '',
    pantsSize: candidate.declaredPantsSize || '',
    bootSize: candidate.declaredBootSize || '',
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
  await setDoc(wsDoc(db, workspaceId, collectionName, id), {
    ...payload,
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
  await updateDoc(wsDoc(db, workspaceId, collectionName, docId), {
    ...patch,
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

// ---------- TEAM, INVITE CODES & WORKSPACE MEMBERS ----------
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

  // Strictly matches firestore.rules hasOnly(...) — DO NOT include companyId/companyName on create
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
  // Strictly respects firestore.rules owner affectedKeys()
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
