import {
  collection,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
  deleteDoc,
  writeBatch,
  type Firestore,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import type {
  Company,
  DeliveryNote,
  DocumentLineItem,
  ErpRole,
  Product,
  PurchaseRequest,
  VendorInvoice,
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

  batch.set(wsDoc(db, workspaceId, 'settings', 'main'), {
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
  const ref = wsDoc(db, workspaceId, 'settings', 'main');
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
    prefixOc: 'OC',
    prefixNe: 'NE',
    nextNeNumber: 1,
    nextOcNumber: 1,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, id, role, 'CATALOGS', 'CREAR_EMPRESA', input.rif, `Empresa creada: ${input.name}`);
  return id;
}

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

export async function createClientSite(
  db: Firestore,
  workspaceId: string,
  user: User,
  companyId: string,
  input: { name: string; address: string; contactName: string; contactPhone: string; dotationSummary: string; mapsUrl?: string }
): Promise<void> {
  await setDoc(wsDoc(db, workspaceId, 'clients', makeSafeId('cli')), {
    userId: user.uid,
    companyId,
    name: input.name.trim(),
    address: input.address.trim(),
    mapsUrl: (input.mapsUrl || '').trim(),
    active: true,
    contactName: input.contactName.trim(),
    contactPhone: input.contactPhone.trim(),
    dotationSummary: input.dotationSummary.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function createSupplier(
  db: Firestore,
  workspaceId: string,
  user: User,
  input: {
    name: string;
    rif: string;
    paymentTerms: string;
    pricesIncludeIva: boolean;
    minOrderUsd: number;
    logisticsMode: 'DELIVERY_GRATIS' | 'RETIRO_PROPIO' | 'FLETE_FIJO';
    fixedFreightUsd: number;
    corridor: string;
    phone: string;
  }
): Promise<void> {
  await setDoc(wsDoc(db, workspaceId, 'suppliers', makeSafeId('sup')), {
    userId: user.uid,
    name: input.name.trim(),
    rif: input.rif.trim().toUpperCase(),
    paymentTerms: input.paymentTerms.trim() || 'CONTADO',
    pricesIncludeIva: input.pricesIncludeIva,
    minOrderUsd: Math.max(0, input.minOrderUsd),
    logisticsMode: input.logisticsMode,
    fixedFreightUsd: Math.max(0, input.fixedFreightUsd),
    corridor: input.corridor.trim(),
    distanceKm: 0,
    travelMinutes: 0,
    phone: input.phone.trim(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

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
    noteScope: 'MATERIALES',
    serviceType: 'FIJO',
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

export async function registerVendorInvoicePayment(
  db: Firestore,
  workspaceId: string,
  user: User,
  role: ErpRole,
  inv: VendorInvoice,
  amountUsd: number,
  paymentRef: string
): Promise<void> {
  const nextPaid = Math.min(inv.netPayableUsd, Number((inv.paidUsd + amountUsd).toFixed(2)));
  const status = nextPaid >= inv.netPayableUsd - 0.01 ? 'PAGADA' : 'ABONADA';
  await updateDoc(wsDoc(db, workspaceId, 'vendor_invoices', inv.id), {
    paidUsd: nextPaid,
    status,
    workflowStage: status === 'PAGADA' ? 'PAGADA_GERENCIA' : 'SOLICITUD_PAGO_ADMIN',
    lastPaymentRef: paymentRef.trim(),
    paymentProofRef: paymentRef.trim(),
    updatedAt: serverTimestamp(),
  });
  await logAudit(db, workspaceId, user, inv.companyId, role, 'FINANCE', 'PAGO_PROVEEDOR', inv.invoiceNumber, `Pago $${amountUsd} (${status}) Ref: ${paymentRef}`);
}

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

export async function deleteGenericWorkspaceRecord(
  db: Firestore,
  workspaceId: string,
  collectionName: string,
  docId: string
): Promise<void> {
  await deleteDoc(wsDoc(db, workspaceId, collectionName, docId));
}
