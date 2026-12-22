import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Ban,
  CheckCircle2,
  Download,
  Edit3,
  Eye,
  MapPin,
  Plus,
  Printer,
  QrCode,
  RotateCcw,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type {
  AssignedWorkerRef,
  DeliveryNote,
  ErpRole,
  ErpSnapshot,
  Product,
  SpecialService,
  SpecialServiceInventoryItem,
} from '../../lib/types';
import {
  closeSpecialServiceWithReconciliation,
  createGenericWorkspaceRecord,
  deleteDeliveryNoteGerencia,
  deleteGenericWorkspaceRecord,
  issueDeliveryNote,
  logAudit,
  updateDeliveryNoteDispatch,
  updateGenericWorkspaceRecord,
  voidDeliveryNote,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatBs,
  formatQty,
  formatTimestamp,
  formatUsd,
  getCompanyScopedWorkers,
  normalizeSearch,
  printDeliveryNoteDocument,
  todayIso,
} from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  TabPills,
  inputCls,
} from '../UiPrimitives';
import { LocationPinPickerModal } from '../tools/InteractiveMapComponents';
import { QrLabelModal } from '../tools/QrScannerModal';

const NON_RETURN_PRESETS = [
  'Consumido en servicio',
  'Dañado / Deteriorado',
  'Extraviado / Pérdida',
  'Permanece en sede',
  'Facturado al cliente',
] as const;

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const DeliveryNotesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'notes' | 'special_services'>('notes');
  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState<'TODOS' | 'ENTREGA' | 'RETORNO'>('TODOS');
  const [statusFilter, setStatusFilter] = useState<'TODOS' | 'EMITIDA' | 'ANULADA'>('TODOS');
  const [scopeFilter, setScopeFilter] = useState<string>('TODOS');
  const [dispatchFilter, setDispatchFilter] = useState<string>('TODOS');

  const roleCaps = useMemo(() => getRoleCapabilities(snapshot.workspace, user.uid, role), [snapshot.workspace, user.uid, role]);

  const [createOpen, setCreateOpen] = useState(false);
  const [detailNote, setDetailNote] = useState<DeliveryNote | null>(null);
  const [editNote, setEditNote] = useState<DeliveryNote | null>(null);
  const [voidTarget, setVoidTarget] = useState<DeliveryNote | null>(null);
  const [voidReason, setVoidReason] = useState('');
  const [deleteNoteTarget, setDeleteNoteTarget] = useState<DeliveryNote | null>(null);
  const [deleteNoteReason, setDeleteNoteReason] = useState('');
  const [qrNote, setQrNote] = useState<DeliveryNote | null>(null);
  const [busy, setBusy] = useState(false);

  // Create Note form
  const [noteType, setNoteType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [noteScope, setNoteScope] = useState<'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO'>('MATERIALES');
  const [serviceType, setServiceType] = useState<'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL'>('FIJO');
  const [specialServiceId, setSpecialServiceId] = useState('');
  const [returnReason, setReturnReason] = useState('');
  const [referenceNoteCode, setReferenceNoteCode] = useState('');
  const [sourceNoteId, setSourceNoteId] = useState('');
  const [clientId, setClientId] = useState('');
  const [customClientName, setCustomClientName] = useState('');
  const [receiverName, setReceiverName] = useState('');
  const [carrierName, setCarrierName] = useState('');
  const [notesText, setNotesText] = useState('');
  const [skuSearch, setSkuSearch] = useState('');
  const [pickerSource, setPickerSource] = useState<'PRINCIPAL' | 'RETORNABLE'>('PRINCIPAL');
  const [cart, setCart] = useState<Array<{ product: Product; quantity: number }>>([]);
  const [retCart, setRetCart] = useState<Array<{ item: SpecialServiceInventoryItem; quantity: number }>>([]);
  const [closedNoReturnByKey, setClosedNoReturnByKey] = useState<Record<string, boolean>>({});
  const [closeRemainderByKey, setCloseRemainderByKey] = useState<Record<string, boolean>>({});
  const [nonReturnReasonsByKey, setNonReturnReasonsByKey] = useState<Record<string, string>>({});
  const [selectedWorkers, setSelectedWorkers] = useState<AssignedWorkerRef[]>([]);
  const [workerSearch, setWorkerSearch] = useState('');

  // Editable 3-signature PDF preview modal
  const [pdfPreviewNote, setPdfPreviewNote] = useState<DeliveryNote | null>(null);
  const [pdfDispatcher, setPdfDispatcher] = useState('');
  const [pdfCarrier, setPdfCarrier] = useState('');
  const [pdfReceiver, setPdfReceiver] = useState('');

  // Dispatch edit (strictly allowed keys by firestore.rules)
  const [editDispatch, setEditDispatch] = useState<DeliveryNote['dispatchStatus']>('SIN_DESPACHO');

  // Special Service Modal (enriched 1:1 APK)
  const [ssModal, setSsModal] = useState(false);
  const [editSs, setEditSs] = useState<SpecialService | null>(null);
  const [delSs, setDelSs] = useState<SpecialService | null>(null);
  const [ssClient, setSsClient] = useState('');
  const [ssLoc, setSsLoc] = useState('');
  const [ssMaps, setSsMaps] = useState('');
  const [ssLat, setSsLat] = useState<number | undefined>(undefined);
  const [ssLng, setSsLng] = useState<number | undefined>(undefined);
  const [ssDesc, setSsDesc] = useState('');
  const [ssDate, setSsDate] = useState(todayIso());
  const [ssDays, setSsDays] = useState('1');
  const [ssSup, setSsSup] = useState('');
  const [ssCost, setSsCost] = useState('0');
  const [ssBilled, setSsBilled] = useState('0');
  const [ssStatus, setSsStatus] = useState<SpecialService['status']>('PROGRAMADO');
  const [ssNotes, setSsNotes] = useState('');
  const [ssAssignedWorkers, setSsAssignedWorkers] = useState<AssignedWorkerRef[]>([]);
  const [ssExternalWorkers, setSsExternalWorkers] = useState('');
  const [ssMachineryIds, setSsMachineryIds] = useState<string[]>([]);
  const [ssSalesOppId, setSsSalesOppId] = useState('');
  const [ssPinOpen, setSsPinOpen] = useState(false);

  // Special Service Close & Reconciliation modal
  const [reconcileSvc, setReconcileSvc] = useState<SpecialService | null>(null);
  const [reconcileLines, setReconcileLines] = useState<
    Array<{
      productId: string;
      sku: string;
      description: string;
      deliveredQty: number;
      returnedQty: number;
      destination: 'PRINCIPAL' | 'RETORNABLE';
    }>
  >([]);
  const [reconcileNotes, setReconcileNotes] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyNotes = useMemo(() => snapshot.deliveryNotes.filter((n) => n.companyId === cid), [snapshot.deliveryNotes, cid]);
  const companyServices = useMemo(() => snapshot.specialServices.filter((s) => s.companyId === cid), [snapshot.specialServices, cid]);
  const companyMachinery = useMemo(() => snapshot.machineryAssets.filter((m) => m.companyId === cid), [snapshot.machineryAssets, cid]);
  const companySales = useMemo(() => snapshot.salesOpportunities.filter((o) => o.companyId === cid), [snapshot.salesOpportunities, cid]);
  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid).filter((w) => w.status === 'ACTIVO'),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyReturnables = useMemo(
    () => snapshot.specialServiceInventory.filter((r) => r.companyId === cid),
    [snapshot.specialServiceInventory, cid]
  );

  const filteredNotes = useMemo(() => {
    const q = normalizeSearch(search);
    return companyNotes.filter((n) => {
      if (typeFilter !== 'TODOS' && (n.noteType || 'ENTREGA') !== typeFilter) return false;
      if (statusFilter !== 'TODOS' && n.status !== statusFilter) return false;
      if (scopeFilter !== 'TODOS' && (n.noteScope || 'MATERIALES') !== scopeFilter) return false;
      if (dispatchFilter !== 'TODOS' && (n.dispatchStatus || 'SIN_DESPACHO') !== dispatchFilter) return false;
      if (!q) return true;
      return normalizeSearch(
        `${n.controlNumber} ${n.clientName} ${n.receiverName} ${n.carrierName} ${n.dispatcherName} ${n.notes} ${n.specialServiceCode || ''}`
      ).includes(q);
    });
  }, [companyNotes, search, typeFilter, statusFilter, scopeFilter, dispatchFilter]);

  const filteredServices = useMemo(() => {
    const q = normalizeSearch(search);
    return companyServices.filter(
      (s) => !q || normalizeSearch(`${s.serviceCode} ${s.clientName} ${s.siteLocation} ${s.serviceDescription} ${s.supervisorName}`).includes(q)
    );
  }, [companyServices, search]);

  const pickerProducts = useMemo(() => {
    const q = normalizeSearch(skuSearch);
    return companyProducts.filter((p) => !q || normalizeSearch(`${p.sku} ${p.description} ${p.category}`).includes(q)).slice(0, 30);
  }, [companyProducts, skuSearch]);

  const pickerReturnables = useMemo(() => {
    const q = normalizeSearch(skuSearch);
    return companyReturnables.filter((r) => !q || normalizeSearch(`${r.code} ${r.name} ${r.category}`).includes(q)).slice(0, 30);
  }, [companyReturnables, skuSearch]);

  const stats = useMemo(() => {
    const issued = companyNotes.filter((n) => n.status === 'EMITIDA');
    const returns = companyNotes.filter((n) => n.noteType === 'RETORNO' && n.status === 'EMITIDA');
    const specialActive = companyServices.filter((s) => s.status !== 'CANCELADO' && s.status !== 'FACTURADO').length;
    const totalUsd = issued.reduce((s, n) => s + n.totalUsd, 0);
    return { issued: issued.length, returns: returns.length, specialActive, totalUsd };
  }, [companyNotes, companyServices]);

  const addToCart = (product: Product) => {
    setCart((prev) => {
      const idx = prev.findIndex((i) => i.product.id === product.id);
      if (idx >= 0) {
        const next = [...prev];
        next[idx] = { ...next[idx], quantity: next[idx].quantity + 1 };
        return next;
      }
      return [...prev, { product, quantity: 1 }];
    });
  };

  const addRetToCart = (item: SpecialServiceInventoryItem) => {
    setRetCart((prev) => {
      const idx = prev.findIndex((i) => i.item.id === item.id);
      if (idx >= 0) {
        const next = [...prev];
        next[idx] = { ...next[idx], quantity: next[idx].quantity + 1 };
        return next;
      }
      return [...prev, { item, quantity: 1 }];
    });
  };

  const openPdfSignaturePreview = (n: DeliveryNote) => {
    setPdfPreviewNote(n);
    setPdfDispatcher(n.dispatcherName || user.displayName || 'Almacén');
    setPdfCarrier(n.carrierName || '');
    setPdfReceiver(n.receiverName || '');
  };

  const outboundNotes = useMemo(
    () =>
      companyNotes.filter(
        (n) => n.status === 'EMITIDA' && (n.noteType || 'ENTREGA') === 'ENTREGA' && (n.items?.length || 0) > 0
      ),
    [companyNotes]
  );

  const selectedSourceNote = useMemo(
    () => outboundNotes.find((n) => n.id === sourceNoteId) || null,
    [outboundNotes, sourceNoteId]
  );

  const resetReturnClosureStates = () => {
    setClosedNoReturnByKey({});
    setCloseRemainderByKey({});
    setNonReturnReasonsByKey({});
  };

  const getReturnLineKey = (
    dItem: Pick<DeliveryNote['items'][number], 'inventorySource' | 'productId' | 'sku'>
  ): string =>
    `${dItem.inventorySource === 'RETORNABLE' ? 'RET' : 'PRI'}_${dItem.productId || dItem.sku.trim().toUpperCase()}`;

  const getSourceLineBalance = (
    src: DeliveryNote,
    dItem: DeliveryNote['items'][number]
  ): { alreadyReturned: number; alreadyClosed: number; remaining: number; priorReasons: string[] } => {
    const priorReturns = companyNotes.filter(
      (n) =>
        n.status === 'EMITIDA' &&
        n.noteType === 'RETORNO' &&
        ((n.linkedSourceNoteId && n.linkedSourceNoteId === src.id) ||
          (n.referenceNoteCode && n.referenceNoteCode.trim().toUpperCase() === src.controlNumber.trim().toUpperCase()))
    );
    let alreadyReturned = 0;
    let alreadyClosed = 0;
    const reasonsSet = new Set<string>();
    for (const rn of priorReturns) {
      for (const rItem of rn.items || []) {
        const sameProd =
          (dItem.productId && rItem.productId === dItem.productId) ||
          (dItem.sku && rItem.sku.trim().toUpperCase() === dItem.sku.trim().toUpperCase());
        if (sameProd) {
          alreadyReturned += rItem.quantity;
          if (rItem.closedWithoutReturn) {
            const closedPart =
              typeof rItem.nonReturnedQty === 'number' && rItem.nonReturnedQty > 0
                ? rItem.nonReturnedQty
                : Math.max(0, dItem.quantity - rItem.quantity);
            alreadyClosed += closedPart;
            if (rItem.nonReturnReason?.trim()) {
              reasonsSet.add(rItem.nonReturnReason.trim());
            }
          }
        }
      }
    }
    const remaining = Math.max(0, Number((dItem.quantity - alreadyReturned - alreadyClosed).toFixed(2)));
    return {
      alreadyReturned: Number(alreadyReturned.toFixed(2)),
      alreadyClosed: Number(alreadyClosed.toFixed(2)),
      remaining,
      priorReasons: Array.from(reasonsSet),
    };
  };

  const getSourceNoteLifecycle = (src: DeliveryNote) => {
    let totalReturned = 0;
    let totalClosed = 0;
    let totalPending = 0;
    let pendingLines = 0;
    for (const dItem of src.items || []) {
      const bal = getSourceLineBalance(src, dItem);
      totalReturned += bal.alreadyReturned;
      totalClosed += bal.alreadyClosed;
      totalPending += bal.remaining;
      if (bal.remaining > 0.0001) pendingLines += 1;
    }
    return {
      totalReturned: Number(totalReturned.toFixed(2)),
      totalClosed: Number(totalClosed.toFixed(2)),
      totalPending: Number(totalPending.toFixed(2)),
      pendingLines,
      hasClosures: totalClosed > 0.0001,
      hasReturns: totalReturned > 0.0001,
    };
  };

  const resolveProductForNoteItem = (item: DeliveryNote['items'][number]): Product =>
    companyProducts.find((p) => p.id === item.productId || p.sku === item.sku) ||
    ({
      id: item.productId,
      userId: user.uid,
      companyId: cid,
      sku: item.sku,
      category: 'GENERAL',
      description: item.description,
      uom: item.uom,
      ivaPercent: 16,
      averageCostUsd: item.unitCostUsd,
      minStock: 0,
      currentStock: 0,
      specs: '',
    } as Product);

  const selectSourceNoteForReturn = (src: DeliveryNote | null) => {
    resetReturnClosureStates();
    if (!src) {
      setSourceNoteId('');
      setReferenceNoteCode('');
      setCart([]);
      setRetCart([]);
      return;
    }
    setSourceNoteId(src.id);
    setReferenceNoteCode(src.controlNumber);
    setNoteScope(src.noteScope || 'MATERIALES');
    setServiceType(src.serviceType || 'FIJO');
    setSpecialServiceId(src.specialServiceId || '');
    setClientId(src.clientId && companyClients.some((c) => c.id === src.clientId) ? src.clientId : '');
    setCustomClientName(src.clientName);
    if (!receiverName.trim()) setReceiverName(src.receiverName || '');
    setCarrierName(src.carrierName || '');
    if (!returnReason.trim()) setReturnReason(`Retorno de entrega ${src.controlNumber}`);
    setSelectedWorkers(src.assignedWorkers || []);

    const matchedCart: Array<{ product: Product; quantity: number }> = [];
    const matchedRet: Array<{ item: SpecialServiceInventoryItem; quantity: number }> = [];
    for (const item of src.items || []) {
      const { remaining } = getSourceLineBalance(src, item);
      if (remaining <= 0.0001) continue;
      if (item.inventorySource === 'RETORNABLE') {
        const ret = companyReturnables.find((r) => r.id === item.productId || r.code === item.sku);
        if (ret) {
          matchedRet.push({ item: ret, quantity: remaining });
          continue;
        }
      }
      matchedCart.push({ product: resolveProductForNoteItem(item), quantity: remaining });
    }
    setCart(matchedCart);
    setRetCart(matchedRet);
  };

  const openReturnFromNote = (n: DeliveryNote) => {
    setNoteType('RETORNO');
    setReturnReason(`Retorno de entrega ${n.controlNumber}`);
    setReceiverName(n.receiverName || '');
    selectSourceNoteForReturn(n);
    setCreateOpen(true);
  };

  const handleIssue = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;

    let finalItems: Array<{
      product: Product;
      quantity: number;
      nonReturnedQty?: number;
      closedWithoutReturn?: boolean;
      nonReturnReason?: string;
    }> = cart.map((c) => ({ product: c.product, quantity: c.quantity }));
    let finalReturnables: Array<{
      item: SpecialServiceInventoryItem;
      quantity: number;
      nonReturnedQty?: number;
      closedWithoutReturn?: boolean;
      nonReturnReason?: string;
    }> = retCart.map((r) => ({ item: r.item, quantity: r.quantity }));

    if (noteType === 'RETORNO') {
      if (!selectedSourceNote) {
        onNotify('Debes seleccionar una Nota de Entrega de origen para registrar un retorno.', 'error');
        return;
      }
      if (returnReason.trim().length < 2) {
        onNotify('Indica el motivo general del retorno o cierre.', 'error');
        return;
      }

      const builtCart: typeof finalItems = [];
      for (const c of cart) {
        const srcLine = (selectedSourceNote.items || []).find(
          (d) =>
            (d.inventorySource || 'PRINCIPAL') !== 'RETORNABLE' &&
            ((d.productId && d.productId === c.product.id) || d.sku.trim().toUpperCase() === c.product.sku.trim().toUpperCase())
        );
        if (!srcLine) {
          onNotify(`"${c.product.description}" no pertenece a la nota origen ${selectedSourceNote.controlNumber}.`, 'error');
          return;
        }
        const { remaining } = getSourceLineBalance(selectedSourceNote, srcLine);
        if (c.quantity <= 0 || c.quantity > remaining + 0.0001) {
          onNotify(`La cantidad a retornar de "${c.product.description}" no puede exceder el pendiente (${formatQty(remaining)}).`, 'error');
          return;
        }
        const key = getReturnLineKey(srcLine);
        const diff = Number((remaining - c.quantity).toFixed(2));
        if (diff > 0.0001 && closeRemainderByKey[key]) {
          const reason = (nonReturnReasonsByKey[key] || '').trim();
          if (reason.length < 3) {
            onNotify(`Indica el motivo de no retorno para el faltante de "${c.product.description}" (mín. 3 letras).`, 'error');
            return;
          }
          builtCart.push({
            product: c.product,
            quantity: c.quantity,
            nonReturnedQty: diff,
            closedWithoutReturn: true,
            nonReturnReason: reason,
          });
        } else {
          builtCart.push({ product: c.product, quantity: c.quantity });
        }
      }

      const builtRet: typeof finalReturnables = [];
      for (const r of retCart) {
        const srcLine = (selectedSourceNote.items || []).find(
          (d) =>
            d.inventorySource === 'RETORNABLE' &&
            ((d.productId && d.productId === r.item.id) || d.sku.trim().toUpperCase() === r.item.code.trim().toUpperCase())
        );
        if (!srcLine) {
          onNotify(`"${r.item.name}" no pertenece a la nota origen ${selectedSourceNote.controlNumber}.`, 'error');
          return;
        }
        const { remaining } = getSourceLineBalance(selectedSourceNote, srcLine);
        if (r.quantity <= 0 || r.quantity > remaining + 0.0001) {
          onNotify(`La cantidad a retornar de "${r.item.name}" no puede exceder el pendiente (${formatQty(remaining)}).`, 'error');
          return;
        }
        const key = getReturnLineKey(srcLine);
        const diff = Number((remaining - r.quantity).toFixed(2));
        if (diff > 0.0001 && closeRemainderByKey[key]) {
          const reason = (nonReturnReasonsByKey[key] || '').trim();
          if (reason.length < 3) {
            onNotify(`Indica el motivo de no retorno para el faltante de "${r.item.name}" (mín. 3 letras).`, 'error');
            return;
          }
          builtRet.push({
            item: r.item,
            quantity: r.quantity,
            nonReturnedQty: diff,
            closedWithoutReturn: true,
            nonReturnReason: reason,
          });
        } else {
          builtRet.push({ item: r.item, quantity: r.quantity });
        }
      }

      for (const dItem of selectedSourceNote.items || []) {
        const { remaining } = getSourceLineBalance(selectedSourceNote, dItem);
        if (remaining <= 0.0001) continue;
        const key = getReturnLineKey(dItem);
        if (!closedNoReturnByKey[key]) continue;
        const reason = (nonReturnReasonsByKey[key] || '').trim();
        if (reason.length < 3) {
          onNotify(`Indica el motivo de no retorno para "${dItem.description || dItem.sku}" (mín. 3 letras).`, 'error');
          return;
        }
        const matchedRet =
          dItem.inventorySource === 'RETORNABLE'
            ? companyReturnables.find((r) => r.id === dItem.productId || r.code === dItem.sku)
            : undefined;
        if (matchedRet) {
          if (!builtRet.some((x) => x.item.id === matchedRet.id)) {
            builtRet.push({
              item: matchedRet,
              quantity: 0,
              nonReturnedQty: remaining,
              closedWithoutReturn: true,
              nonReturnReason: reason,
            });
          }
        } else {
          const prod = resolveProductForNoteItem(dItem);
          if (
            !builtCart.some(
              (x) =>
                x.product.id === prod.id ||
                x.product.sku.trim().toUpperCase() === prod.sku.trim().toUpperCase()
            )
          ) {
            builtCart.push({
              product: prod,
              quantity: 0,
              nonReturnedQty: remaining,
              closedWithoutReturn: true,
              nonReturnReason: reason,
            });
          }
        }
      }

      finalItems = builtCart;
      finalReturnables = builtRet;
      if (finalItems.length === 0 && finalReturnables.length === 0) {
        onNotify('Incluye al menos un artículo para retornar o marca "No retorna (Cerrar)" con su motivo.', 'error');
        return;
      }
    } else if (finalItems.length === 0 && finalReturnables.length === 0) {
      onNotify('Agrega al menos un producto o equipo retornable a la nota.', 'error');
      return;
    }

    const chosenClient = companyClients.find((c) => c.id === clientId);
    const linkedSs = serviceType === 'SERVICIO_ESPECIAL' ? companyServices.find((s) => s.id === specialServiceId) : undefined;
    const finalClientName = chosenClient?.name || linkedSs?.clientName || customClientName.trim();
    if (!finalClientName) {
      onNotify('Selecciona o escribe el cliente / sede.', 'error');
      return;
    }
    setBusy(true);
    try {
      const code = await issueDeliveryNote(db, wsId, user, role, company, bcvRate, {
        clientId: chosenClient?.id || linkedSs?.id || selectedSourceNote?.clientId || 'CLI-MANUAL',
        clientName: finalClientName,
        receiverName: receiverName.trim().length >= 2 ? receiverName.trim() : 'Receptor Sede',
        carrierName,
        notes: notesText,
        noteType,
        noteScope,
        serviceType,
        returnReason: noteType === 'RETORNO' ? returnReason : undefined,
        referenceNoteCode: noteType === 'RETORNO' ? selectedSourceNote?.controlNumber || referenceNoteCode : undefined,
        linkedSourceNoteId: noteType === 'RETORNO' ? selectedSourceNote?.id : undefined,
        specialServiceId: linkedSs?.id,
        specialServiceCode: linkedSs?.serviceCode,
        specialServiceName: linkedSs?.serviceDescription,
        assignedWorkers: noteScope !== 'MATERIALES' ? selectedWorkers : undefined,
        items: finalItems,
        returnableItems: finalReturnables.length > 0 ? finalReturnables : undefined,
      });
      onNotify(`Nota ${code} emitida correctamente.`);
      setCreateOpen(false);
      setCart([]);
      setRetCart([]);
      resetReturnClosureStates();
      setSelectedWorkers([]);
      setReceiverName('');
      setCarrierName('');
      setNotesText('');
      setCustomClientName('');
      setReturnReason('');
      setReferenceNoteCode('');
      setSourceNoteId('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error al emitir nota', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openEditDispatch = (n: DeliveryNote) => {
    setEditNote(n);
    setEditDispatch(n.dispatchStatus || 'SIN_DESPACHO');
  };

  const saveEditDispatch = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editNote || !wsId) return;
    setBusy(true);
    try {
      const clearTrip = editDispatch === 'SIN_DESPACHO' && !editNote.transportTripId;
      await updateDeliveryNoteDispatch(db, wsId, user, role, editNote, {
        dispatchStatus: editDispatch,
        ...(clearTrip ? { transportTripId: '', transportTripCode: '' } : {}),
      });
      const queued =
        !editNote.transportTripId &&
        (editDispatch === 'PROGRAMADA' || editDispatch === 'EN_RUTA' || editDispatch === 'REPROGRAMAR');
      onNotify(
        queued
          ? `Solicitud de ruta enviada a Transporte para ${editNote.controlNumber}. Asígnala en el módulo Transporte.`
          : `Estado de despacho de ${editNote.controlNumber} actualizado.`
      );
      setEditNote(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error actualizando despacho', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmVoid = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!voidTarget || !wsId) return;
    setBusy(true);
    try {
      await voidDeliveryNote(db, wsId, user, role, voidTarget, companyProducts, voidReason || 'Anulada desde escritorio');
      onNotify(`Nota ${voidTarget.controlNumber} anulada y stock revertido en Kardex.`);
      setVoidTarget(null);
      setVoidReason('');
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error anulando nota'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmDeleteNoteGerencia = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!deleteNoteTarget || !wsId) return;
    setBusy(true);
    try {
      const wasIssued = deleteNoteTarget.status === 'EMITIDA';
      await deleteDeliveryNoteGerencia(
        db,
        wsId,
        user,
        role,
        deleteNoteTarget,
        companyProducts,
        deleteNoteReason || 'Eliminada por Gerencia'
      );
      onNotify(
        wasIssued
          ? `Nota ${deleteNoteTarget.controlNumber} eliminada y stock revertido en Kardex (respaldo en Auditoría).`
          : `Nota ${deleteNoteTarget.controlNumber} eliminada permanentemente (respaldo en Auditoría).`
      );
      setDeleteNoteTarget(null);
      setDeleteNoteReason('');
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error eliminando nota'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const computeEndDate = (startIso: string, durationDays: number): string => {
    if (!startIso) return '';
    const d = new Date(`${startIso}T12:00:00`);
    if (Number.isNaN(d.getTime())) return startIso;
    d.setDate(d.getDate() + Math.max(0, durationDays - 1));
    return d.toISOString().slice(0, 10);
  };

  const openSpecialServiceForm = (s?: SpecialService) => {
    setEditSs(s || null);
    setSsClient(s?.clientName || companyClients[0]?.name || '');
    setSsLoc(s?.siteLocation || '');
    setSsMaps(s?.siteMapsUrl || '');
    setSsLat(s?.siteLatitude);
    setSsLng(s?.siteLongitude);
    setSsDesc(s?.serviceDescription || '');
    setSsDate(s?.scheduledDate || todayIso());
    setSsDays(String(s?.durationDays ?? 1));
    setSsSup(s?.supervisorName || user.displayName || '');
    setSsCost(String(s?.estimatedCostUsd ?? 0));
    setSsBilled(String(s?.billedAmountUsd ?? 0));
    setSsStatus(s?.status || 'PROGRAMADO');
    setSsNotes(s?.notes || '');
    setSsAssignedWorkers(s?.assignedWorkers || []);
    setSsExternalWorkers(s?.externalWorkersSummary || '');
    setSsMachineryIds(s?.assignedMachineryIds || []);
    setSsSalesOppId(s?.linkedSalesId || '');
    setSsModal(true);
  };

  const openReconcileModal = (svc: SpecialService) => {
    const linkedNotes = companyNotes.filter(
      (n) => n.status === 'EMITIDA' && n.specialServiceId === svc.id
    );
    const map = new Map<
      string,
      {
        productId: string;
        sku: string;
        description: string;
        deliveredQty: number;
        returnedQty: number;
        destination: 'PRINCIPAL' | 'RETORNABLE';
      }
    >();
    for (const n of linkedNotes) {
      const sign = n.noteType === 'RETORNO' ? -1 : 1;
      for (const it of n.items) {
        const key = `${it.inventorySource || 'PRINCIPAL'}_${it.productId || it.sku}`;
        const prev = map.get(key) || {
          productId: it.productId,
          sku: it.sku,
          description: it.description,
          deliveredQty: 0,
          returnedQty: 0,
          destination: it.inventorySource === 'RETORNABLE' ? 'RETORNABLE' : 'PRINCIPAL',
        };
        prev.deliveredQty = Math.max(0, Number((prev.deliveredQty + sign * it.quantity).toFixed(2)));
        prev.returnedQty = prev.destination === 'RETORNABLE' ? prev.deliveredQty : 0;
        map.set(key, prev);
      }
    }
    setReconcileSvc(svc);
    setReconcileLines(Array.from(map.values()).filter((l) => l.deliveredQty > 0));
    setReconcileNotes(svc.reconciliationNotes || '');
  };

  const handleConfirmReconcile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reconcileSvc || !wsId) return;
    setBusy(true);
    try {
      await closeSpecialServiceWithReconciliation(
        db,
        wsId,
        user,
        role,
        reconcileSvc,
        companyProducts,
        companyReturnables,
        reconcileLines,
        reconcileNotes
      );
      onNotify(`Servicio Especial ${reconcileSvc.serviceCode} cerrado y conciliado en Kardex.`);
      setReconcileSvc(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error cerrando servicio', 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveSpecialService = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const code = editSs?.serviceCode || `SE-${String(Date.now()).slice(-5)}`;
      const days = Math.max(1, parseInt(ssDays, 10) || 1);
      const endDate = computeEndDate(ssDate, days);
      const machSummary = companyMachinery
        .filter((m) => ssMachineryIds.includes(m.id))
        .map((m) => `${m.code} ${m.description}`)
        .join(', ');
      const payload = {
        userId: user.uid,
        companyId: cid,
        serviceCode: code,
        clientName: ssClient.trim(),
        siteLocation: ssLoc.trim(),
        ...(ssMaps ? { siteMapsUrl: ssMaps } : {}),
        ...(typeof ssLat === 'number' ? { siteLatitude: ssLat } : {}),
        ...(typeof ssLng === 'number' ? { siteLongitude: ssLng } : {}),
        serviceDescription: ssDesc.trim(),
        scheduledDate: ssDate,
        endDate,
        durationDays: days,
        supervisorName: ssSup.trim(),
        estimatedCostUsd: Math.max(0, parseFloat(ssCost) || 0),
        billedAmountUsd: Math.max(0, parseFloat(ssBilled) || 0),
        status: ssStatus,
        notes: ssNotes.trim(),
        assignedWorkers: ssAssignedWorkers,
        externalWorkersSummary: ssExternalWorkers.trim(),
        assignedMachineryIds: ssMachineryIds,
        assignedMachinerySummary: machSummary,
        ...(ssSalesOppId ? { linkedSalesId: ssSalesOppId } : {}),
      };
      if (editSs) {
        await updateGenericWorkspaceRecord(db, wsId, 'special_services', editSs.id, payload);
        onNotify(`Servicio Especial ${code} actualizado.`);
      } else {
        await createGenericWorkspaceRecord(db, wsId, 'special_services', 'srv', payload);
        await logAudit(db, wsId, user, cid, role, 'NOTES', 'CREAR_SERVICIO_ESPECIAL', code, `${ssClient}: ${ssDesc}`);
        onNotify(`Servicio Especial ${code} creado.`);
      }
      setSsModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando servicio especial', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCsv = () => {
    if (tab === 'notes') {
      exportRowsToCsv(
        `notas_entrega_${company?.shortName || 'kalpe'}.csv`,
        ['Control', 'Tipo', 'Alcance', 'Servicio', 'Cliente', 'Receptor', 'Transporte', 'Estado', 'Despacho', 'Total USD', 'BCV'],
        filteredNotes.map((n) => [
          n.controlNumber,
          n.noteType || 'ENTREGA',
          n.noteScope || 'MATERIALES',
          n.serviceType || 'FIJO',
          n.clientName,
          n.receiverName,
          n.carrierName,
          n.status,
          n.dispatchStatus || 'SIN_DESPACHO',
          n.totalUsd.toFixed(2),
          (n.bcvRateAtIssue || bcvRate).toFixed(2),
        ])
      );
    } else {
      exportRowsToCsv(
        `servicios_especiales_${company?.shortName || 'kalpe'}.csv`,
        ['Código', 'Cliente', 'Ubicación', 'Descripción', 'Fecha', 'Supervisor', 'Estado', 'Costo Est.', 'Facturado USD'],
        filteredServices.map((s) => [s.serviceCode, s.clientName, s.siteLocation, s.serviceDescription, s.scheduledDate, s.supervisorName, s.status, s.estimatedCostUsd.toFixed(2), s.billedAmountUsd.toFixed(2)])
      );
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Notas de Entrega, Retornos y Servicios Especiales"
        subtitle={`Control correlativo estricto para ${company?.name || ''} · Plantillas PDF corporativas`}
        actions={
          <>
            <button type="button" onClick={exportCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary">
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              data-tour-id="emit_delivery_note_fab"
              onClick={() => {
                if (tab === 'notes') {
                  setNoteType('ENTREGA');
                  setSourceNoteId('');
                  setReferenceNoteCode('');
                  setReturnReason('');
                  setCart([]);
                  setRetCart([]);
                  resetReturnClosureStates();
                  setCreateOpen(true);
                } else {
                  openSpecialServiceForm();
                }
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> {tab === 'notes' ? 'Emitir Nota' : 'Nuevo Servicio Especial'}
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Notas Emitidas" value={String(stats.issued)} tone="emerald" />
        <StatTile label="Retornos Activos" value={String(stats.returns)} tone="primary" />
        <StatTile label="Servicios Especiales" value={String(stats.specialActive)} tone="amber" />
        <StatTile label="Valor Emitido" value={formatUsd(stats.totalUsd)} helper={formatBs(stats.totalUsd, bcvRate)} />
      </div>

      <div data-tour-id="deliveries_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'notes', label: 'Notas de Entrega y Retorno', count: companyNotes.length },
            { id: 'special_services', label: 'Servicios Especiales', count: companyServices.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder={tab === 'notes' ? 'Buscar control, cliente, receptor...' : 'Buscar código, cliente o servicio...'} resultCount={tab === 'notes' ? filteredNotes.length : filteredServices.length}>
        {tab === 'notes' && (
          <>
            <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value as 'TODOS' | 'ENTREGA' | 'RETORNO')} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Tipo: Todos</option><option value="ENTREGA">Entregas</option><option value="RETORNO">Retornos</option>
            </select>
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value as 'TODOS' | 'EMITIDA' | 'ANULADA')} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Estado: Todos</option><option value="EMITIDA">Emitidas</option><option value="ANULADA">Anuladas</option>
            </select>
            <select value={scopeFilter} onChange={(e) => setScopeFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Alcance: Todos</option><option value="MATERIALES">Materiales</option><option value="EPP_UNIFORMES">EPP / Uniformes</option><option value="MIXTO">Mixto</option>
            </select>
            <select value={dispatchFilter} onChange={(e) => setDispatchFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Despacho: Todos</option><option value="SIN_DESPACHO">Sin despacho</option><option value="PROGRAMADA">Programada</option><option value="EN_RUTA">En ruta</option><option value="ENTREGADA">Entregada</option><option value="REPROGRAMAR">Reprogramar</option>
            </select>
          </>
        )}
      </SearchFilterBar>

      {/* TAB 1: NOTES */}
      {tab === 'notes' && (
        filteredNotes.length === 0 ? (
          <EmptyState title="Sin notas para los filtros actuales" subtitle="Ajusta los filtros o emite una nueva nota de entrega o retorno." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] font-bold uppercase tracking-wider text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Control</th>
                  <th className="px-4 py-3">Cliente / Sede</th>
                  <th className="px-4 py-3">Receptor</th>
                  <th className="px-4 py-3">Alcance / Despacho</th>
                  <th className="px-4 py-3 text-right">Total USD</th>
                  <th className="px-4 py-3">Estado</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredNotes.map((n) => {
                  const isOutbound = (n.noteType || 'ENTREGA') === 'ENTREGA';
                  const isReturn = n.noteType === 'RETORNO';
                  const life = n.status === 'EMITIDA' && isOutbound ? getSourceNoteLifecycle(n) : null;
                  const returnHasClosures = n.status === 'EMITIDA' && isReturn && (n.items || []).some((it) => it.closedWithoutReturn);
                  return (
                  <tr key={n.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-kalpe-ink">{n.controlNumber}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">
                        {n.noteType || 'ENTREGA'} · {n.items.length} ítems {n.specialServiceCode ? `· ${n.specialServiceCode}` : ''}
                      </div>
                    </td>
                    <td className="px-4 py-3 font-semibold">{n.clientName}</td>
                    <td className="px-4 py-3 text-kalpe-inkMuted">{n.receiverName || '—'}</td>
                    <td className="px-4 py-3">
                      <div className="text-[11px]">{n.noteScope || 'MATERIALES'}</div>
                      {n.status === 'EMITIDA' &&
                      (n.noteType || 'ENTREGA') !== 'RETORNO' &&
                      !n.transportTripId &&
                      (n.dispatchStatus === 'PROGRAMADA' ||
                        n.dispatchStatus === 'EN_RUTA' ||
                        n.dispatchStatus === 'REPROGRAMAR') ? (
                        <div className="mt-0.5">
                          <StatusBadge label="En cola de Transporte" tone="amber" />
                        </div>
                      ) : (
                        <div className="font-mono text-[10px] text-kalpe-inkMuted">
                          {n.dispatchStatus || 'SIN_DESPACHO'} {n.transportTripCode ? `(${n.transportTripCode})` : ''}
                        </div>
                      )}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="font-mono font-bold">{formatUsd(n.totalUsd)}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{formatBs(n.totalUsd, n.bcvRateAtIssue || bcvRate)}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap items-center gap-1">
                        <StatusBadge label={n.status} tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'} />
                        {life && life.totalPending <= 0.0001 && life.hasClosures && (
                          <StatusBadge label="Cerrada / Conciliada" tone="emerald" />
                        )}
                        {life && life.totalPending <= 0.0001 && !life.hasClosures && life.hasReturns && (
                          <StatusBadge label="Retornada 100%" tone="emerald" />
                        )}
                        {life && life.totalPending > 0.0001 && (life.hasReturns || life.hasClosures) && (
                          <StatusBadge label={`Retorno Parcial (${life.pendingLines} pend.)`} tone="amber" />
                        )}
                        {returnHasClosures && (
                          <StatusBadge label="Con Cierre / No Retorno" tone="amber" />
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center justify-end gap-1">
                        <button type="button" onClick={() => setDetailNote(n)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Ver detalle"><Eye className="h-3.5 w-3.5" /></button>
                        {n.status === 'EMITIDA' && isOutbound && (!life || life.totalPending > 0.0001) && (
                          <button type="button" onClick={() => openReturnFromNote(n)} className="rounded-lg border border-kalpe-primary/40 p-1.5 text-kalpe-primary hover:bg-kalpe-primary/10" title="Crear Retorno / Cierre"><RotateCcw className="h-3.5 w-3.5" /></button>
                        )}
                        <button type="button" onClick={() => openEditDispatch(n)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Estado despacho"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => setQrNote(n)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="QR"><QrCode className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => openPdfSignaturePreview(n)} className="rounded-lg border border-kalpe-border px-2 py-1.5 text-[11px] font-bold hover:border-kalpe-primary" title="Imprimir PDF con Firmas"><Printer className="inline h-3.5 w-3.5" /></button>
                        {n.status === 'EMITIDA' && roleCaps.canVoidNotes && (
                          <button type="button" onClick={() => { setVoidTarget(n); setVoidReason(''); }} className="rounded-lg border border-kalpe-amber/50 p-1.5 text-kalpe-amber hover:bg-kalpe-amber-soft" title="Anular y revertir stock"><Ban className="h-3.5 w-3.5" /></button>
                        )}
                        {roleCaps.canDeleteDeliveryNotes && (
                          <button
                            type="button"
                            onClick={() => { setDeleteNoteTarget(n); setDeleteNoteReason(''); }}
                            className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                            title="Eliminar nota (Gerencia)"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )
      )}

      {/* TAB 2: SPECIAL SERVICES */}
      {tab === 'special_services' && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-4 text-xs">
            <div>
              <div className="font-bold">Conciliación de Equipos Retornables de Servicios Especiales</div>
              <div className="text-[11px] text-kalpe-inkMuted">
                {companyReturnables.length} equipos registrados · Disponibles:{' '}
                <strong className="text-kalpe-emerald">{companyReturnables.reduce((s, r) => s + r.availableQuantity, 0)}</strong> / Total:{' '}
                <strong>{companyReturnables.reduce((s, r) => s + r.totalQuantity, 0)}</strong>
              </div>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {companyReturnables.filter((r) => r.availableQuantity < r.totalQuantity).slice(0, 5).map((r) => (
                <StatusBadge key={r.id} label={`${r.name}: ${r.totalQuantity - r.availableQuantity} en campo`} tone="amber" />
              ))}
            </div>
          </div>

        {filteredServices.length === 0 ? (
          <EmptyState title="Sin servicios especiales" subtitle="Registra operativos especiales y emite sus notas de materiales o maquinaria." />
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {filteredServices.map((s) => (
              <div key={s.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-2">
                      <Sparkles className="h-3.5 w-3.5 text-kalpe-amber" />
                      <span className="font-mono font-bold text-kalpe-primary">{s.serviceCode}</span>
                      <StatusBadge label={s.status} tone={s.status === 'COMPLETADO' || s.status === 'FACTURADO' ? 'emerald' : s.status === 'CANCELADO' ? 'crimson' : 'amber'} />
                    </div>
                    <div className="mt-1 text-sm font-bold">{s.clientName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{s.serviceDescription}</div>
                  </div>
                  <div className="text-right font-mono">
                    <div className="font-bold text-kalpe-emerald">{formatUsd(s.billedAmountUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">Costo est: {formatUsd(s.estimatedCostUsd)}</div>
                  </div>
                </div>
                <div className="mt-2 flex flex-wrap gap-3 text-[11px] text-kalpe-inkMuted">
                  <span>Fecha: {s.scheduledDate}{s.endDate ? ` → ${s.endDate}` : ''} ({s.durationDays || 1}d)</span>
                  <span>Supervisor: {s.supervisorName || '—'}</span>
                  {s.siteLocation && <span>Lugar: {s.siteLocation}</span>}
                </div>
                {((s.assignedWorkers?.length || 0) > 0 || s.assignedMachinerySummary || s.externalWorkersSummary) && (
                  <div className="mt-1.5 space-y-0.5 rounded-xl bg-kalpe-surfaceAlt/50 px-2.5 py-1.5 text-[10px] text-kalpe-inkMuted">
                    {(s.assignedWorkers?.length || 0) > 0 && <div>Personal nómina: <strong>{s.assignedWorkers!.map((w) => w.workerName).join(', ')}</strong></div>}
                    {s.externalWorkersSummary && <div>Personal externo: {s.externalWorkersSummary}</div>}
                    {s.assignedMachinerySummary && <div>Maquinaria: <strong>{s.assignedMachinerySummary}</strong></div>}
                  </div>
                )}
                <div className="mt-3 flex flex-wrap items-center justify-end gap-1.5">
                  <button
                    type="button"
                    onClick={() => {
                      setServiceType('SERVICIO_ESPECIAL');
                      setSpecialServiceId(s.id);
                      setCustomClientName(s.clientName);
                      setTab('notes');
                      setCreateOpen(true);
                    }}
                    className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"
                  >
                    + Emitir Nota Entrega
                  </button>
                  {s.status !== 'COMPLETADO' && s.status !== 'FACTURADO' && s.status !== 'CANCELADO' && (
                    <button
                      type="button"
                      onClick={() => openReconcileModal(s)}
                      className="inline-flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Cerrar y Conciliar
                    </button>
                  )}
                  <button type="button" onClick={() => openSpecialServiceForm(s)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDelSs(s)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )}
        </div>
      )}

      {/* Detail Modal */}
      <ModalDialog open={Boolean(detailNote)} title={`Detalle ${detailNote?.controlNumber || ''}`} subtitle={`${detailNote?.clientName || ''} · ${formatTimestamp(detailNote?.createdAt)}`} size="lg" onClose={() => setDetailNote(null)}>
        {detailNote && (
          <div className="space-y-4 text-xs">
            <div className="grid gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3 sm:grid-cols-3">
              <div><span className="text-kalpe-inkMuted">Tipo:</span> <strong>{detailNote.noteType || 'ENTREGA'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Alcance:</span> <strong>{detailNote.noteScope || 'MATERIALES'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Servicio:</span> <strong>{detailNote.serviceType || 'FIJO'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Recibe:</span> <strong>{detailNote.receiverName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Despacha:</span> <strong>{detailNote.dispatcherName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Transporte:</span> <strong>{detailNote.carrierName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Despacho:</span> <strong>{detailNote.dispatchStatus || 'SIN_DESPACHO'}</strong></div>
              <div><span className="text-kalpe-inkMuted">BCV:</span> <strong>Bs. {(detailNote.bcvRateAtIssue || bcvRate).toFixed(2)}</strong></div>
              <div><StatusBadge label={detailNote.status} tone={detailNote.status === 'ANULADA' ? 'crimson' : 'emerald'} /></div>
            </div>
            {detailNote.returnReason && (
              <div className="rounded-xl border border-kalpe-border p-3"><strong>Motivo retorno:</strong> {detailNote.returnReason} {detailNote.referenceNoteCode ? `(Ref: ${detailNote.referenceNoteCode})` : ''}</div>
            )}
            {detailNote.notes && (
              <div className="rounded-xl border border-kalpe-border p-3">
                <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Observaciones</div>
                <p className="mt-1">{detailNote.notes}</p>
              </div>
            )}
            {detailNote.voidReason && (
              <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3 text-kalpe-crimson">
                <strong>Motivo de anulación:</strong> {detailNote.voidReason}
              </div>
            )}
            <div className="overflow-x-auto rounded-xl border border-kalpe-border">
              <table className="w-full text-left text-xs">
                <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="px-3 py-2">SKU</th>
                    <th className="px-3 py-2">Descripción</th>
                    <th className="px-3 py-2 text-right">Cantidad</th>
                    <th className="px-3 py-2 text-right">Costo Unit.</th>
                    <th className="px-3 py-2 text-right">Subtotal</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {detailNote.items.map((it, idx) => (
                    <tr key={`${it.productId}_${idx}`}>
                      <td className="px-3 py-2 font-mono">{it.sku}</td>
                      <td className="px-3 py-2">
                        <div>{it.description}</div>
                        {it.closedWithoutReturn && (it.nonReturnedQty || 0) > 0.0001 && (
                          <div className="mt-0.5 text-[10px] font-semibold text-kalpe-amber">
                            No retornó ({formatQty(it.nonReturnedQty || 0)} {it.uom} cerradas) · Motivo: {it.nonReturnReason || 'Cierre definitivo'}
                          </div>
                        )}
                        {it.itemObservation && !it.closedWithoutReturn && (
                          <div className="mt-0.5 text-[10px] text-kalpe-inkMuted">Obs: {it.itemObservation}</div>
                        )}
                      </td>
                      <td className="px-3 py-2 text-right font-mono">
                        {it.quantity <= 0.0001 && it.closedWithoutReturn
                          ? `0 ${it.uom} (Cierre)`
                          : `${formatQty(it.quantity)} ${it.uom}`}
                      </td>
                      <td className="px-3 py-2 text-right font-mono">{formatUsd(it.unitCostUsd)}</td>
                      <td className="px-3 py-2 text-right font-mono font-bold">{formatUsd(it.quantity * it.unitCostUsd)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex items-center justify-between pt-2">
              <button type="button" onClick={() => printDeliveryNoteDocument(detailNote, company, bcvRate, snapshot.noteTemplates)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
                <Printer className="h-3.5 w-3.5" /> Imprimir PDF Corporativo
              </button>
              <div className="text-right">
                <div className="font-mono text-base font-bold">{formatUsd(detailNote.totalUsd)}</div>
                <div className="font-mono text-[11px] text-kalpe-inkMuted">{formatBs(detailNote.totalUsd, detailNote.bcvRateAtIssue || bcvRate)}</div>
              </div>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Edit Dispatch Status Modal */}
      <ModalDialog open={Boolean(editNote)} title={`Despacho y Transporte — ${editNote?.controlNumber || ''}`} size="sm" onClose={() => setEditNote(null)}>
        <form onSubmit={saveEditDispatch} className="space-y-3">
          <Field label="Estado de despacho">
            <select value={editDispatch || 'SIN_DESPACHO'} onChange={(e) => setEditDispatch(e.target.value as DeliveryNote['dispatchStatus'])} className={inputCls}>
              <option value="SIN_DESPACHO">Sin despacho</option>
              <option value="PROGRAMADA">Solicitar Ruta a Transporte (Programada)</option>
              <option value="EN_RUTA">Solicitar Despacho Inmediato (En Ruta)</option>
              <option value="REPROGRAMAR">Reprogramar (Enviar a cola Transporte)</option>
              <option value="ENTREGADA">Entregada (Directo sin flota)</option>
            </select>
          </Field>
          {(editDispatch === 'PROGRAMADA' || editDispatch === 'EN_RUTA' || editDispatch === 'REPROGRAMAR') && !editNote?.transportTripId && (
            <div className="rounded-xl border border-kalpe-amber/40 bg-kalpe-amber/10 p-2.5 text-[11px] text-kalpe-ink">
              Esta nota aparecerá automáticamente en <strong>Transporte → Solicitudes de Despacho Pendientes</strong> para asignarle chofer, vehículo y ruta.
            </div>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setEditNote(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">{busy ? 'Guardando...' : 'Actualizar despacho'}</button>
          </div>
        </form>
      </ModalDialog>

      {/* Void Modal */}
      <ModalDialog open={Boolean(voidTarget)} title={`Anular ${voidTarget?.controlNumber || ''}`} size="sm" onClose={() => setVoidTarget(null)}>
        <form onSubmit={confirmVoid} className="space-y-3">
          <p className="text-xs text-kalpe-inkMuted">Al anular esta nota, el sistema revertirá automáticamente las cantidades en el inventario y registrará el movimiento en Kardex.</p>
          <Field label="Motivo de anulación * (mín. 3 letras)">
            <input required minLength={3} value={voidReason} onChange={(e) => setVoidReason(e.target.value)} placeholder="Ej: Error en cantidades o devolución total" className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setVoidTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">{busy ? 'Anulando...' : 'Confirmar anulación'}</button>
          </div>
        </form>
      </ModalDialog>

      {/* Create Note Modal */}
      <ModalDialog open={createOpen} title={`Emitir Nota — ${company?.shortName || ''}`} size="xl" onClose={() => setCreateOpen(false)}>
        <form onSubmit={handleIssue} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo de documento">
              <select
                value={noteType}
                onChange={(e) => {
                  const next = e.target.value as 'ENTREGA' | 'RETORNO';
                  setNoteType(next);
                  if (next === 'RETORNO') {
                    const firstEligible =
                      outboundNotes.find((o) => getSourceNoteLifecycle(o).pendingLines > 0) || outboundNotes[0] || null;
                    selectSourceNoteForReturn(firstEligible);
                  } else {
                    setSourceNoteId('');
                    setReferenceNoteCode('');
                    setReturnReason('');
                    setCart([]);
                    setRetCart([]);
                    resetReturnClosureStates();
                  }
                }}
                className={inputCls}
              >
                <option value="ENTREGA">Nota de Entrega (Salida)</option>
                <option value="RETORNO">Nota de Retorno (Entrada)</option>
              </select>
            </Field>
            <Field label="Alcance">
              <select value={noteScope} onChange={(e) => setNoteScope(e.target.value as 'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO')} className={inputCls}>
                <option value="MATERIALES">Materiales / Insumos</option>
                <option value="EPP_UNIFORMES">EPP y Uniformes</option>
                <option value="MIXTO">Mixto</option>
              </select>
            </Field>
            <Field label="Tipo de servicio">
              <select value={serviceType} onChange={(e) => setServiceType(e.target.value as 'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL')} className={inputCls}>
                <option value="FIJO">Servicio Fijo</option>
                <option value="SERVICIO_NO_FIJO">No Fijo / Eventual</option>
                <option value="SERVICIO_ESPECIAL">Servicio Especial</option>
              </select>
            </Field>
          </div>

          {serviceType === 'SERVICIO_ESPECIAL' && companyServices.length > 0 && (
            <Field label="Vincular a Servicio Especial">
              <select value={specialServiceId} onChange={(e) => setSpecialServiceId(e.target.value)} className={inputCls}>
                <option value="">-- Ninguno / Manual --</option>
                {companyServices.map((s) => <option key={s.id} value={s.id}>{s.serviceCode} — {s.clientName} ({s.serviceDescription})</option>)}
              </select>
            </Field>
          )}

          {noteType === 'RETORNO' && (
            <div className="space-y-3 rounded-xl border border-kalpe-amber/40 bg-kalpe-amber/5 p-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Nota de Entrega Origen (Salida obligatoria) *">
                  <select
                    required
                    value={sourceNoteId}
                    onChange={(e) => {
                      const found = outboundNotes.find((o) => o.id === e.target.value) || null;
                      selectSourceNoteForReturn(found);
                    }}
                    className={inputCls}
                  >
                    <option value="">-- Selecciona la Nota de Entrega de origen --</option>
                    {outboundNotes.map((o) => {
                      const life = getSourceNoteLifecycle(o);
                      const statusSuffix =
                        life.pendingLines > 0
                          ? `${life.pendingLines} pend.`
                          : life.hasClosures
                            ? 'Cerrada (No retorno)'
                            : 'Completado';
                      return (
                        <option key={o.id} value={o.id}>
                          {o.controlNumber} — {o.clientName} ({statusSuffix})
                        </option>
                      );
                    })}
                  </select>
                </Field>
                <Field label="Motivo de retorno *">
                  <input required value={returnReason} onChange={(e) => setReturnReason(e.target.value)} placeholder="Sobrante de obra / Cambio talla / Fin operativo" className={inputCls} />
                </Field>
              </div>
              <div className="text-[11px] text-kalpe-inkMuted">
                Solo se pueden retornar artículos entregados previamente en la Nota de Entrega seleccionada. Para ajustes manuales de inventario usa <strong>Kardex Almacén</strong>.
              </div>
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente / Sede registrada">
              <select
                value={clientId}
                disabled={noteType === 'RETORNO'}
                onChange={(e) => setClientId(e.target.value)}
                className={inputCls}
              >
                <option value="">-- Seleccionar o escribir abajo --</option>
                {companyClients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="O nombre libre de cliente / sede">
              <input
                value={customClientName}
                readOnly={noteType === 'RETORNO'}
                onChange={(e) => setCustomClientName(e.target.value)}
                placeholder="Solo si no está en la lista"
                className={inputCls}
              />
            </Field>
            <Field label="Persona que recibe / devuelve *"><input required minLength={2} value={receiverName} onChange={(e) => setReceiverName(e.target.value)} className={inputCls} /></Field>
            <Field label="Transporte / Chofer"><input value={carrierName} onChange={(e) => setCarrierName(e.target.value)} placeholder="Opcional" className={inputCls} /></Field>
          </div>

          {noteScope !== 'MATERIALES' && (
            <div className="space-y-2 rounded-xl border border-kalpe-primary/30 bg-kalpe-primary/5 p-3">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs font-bold">
                <span>Trabajadores Asignados (Dotación EPP / Uniformes — {selectedWorkers.length})</span>
                <input
                  value={workerSearch}
                  onChange={(e) => setWorkerSearch(e.target.value)}
                  placeholder="Filtrar trabajador por nombre o cédula..."
                  className="w-64 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-normal"
                />
              </div>
              <div className="flex max-h-36 flex-wrap gap-1.5 overflow-y-auto">
                {scopedWorkers
                  .filter((w) => !workerSearch || normalizeSearch(`${w.fullName} ${w.cedula} ${w.workCenter}`).includes(normalizeSearch(workerSearch)))
                  .slice(0, 40)
                  .map((w) => {
                    const active = selectedWorkers.some((x) => x.workerId === w.id);
                    return (
                      <button
                        key={w.id}
                        type="button"
                        onClick={() =>
                          setSelectedWorkers((prev) =>
                            active
                              ? prev.filter((x) => x.workerId !== w.id)
                              : [...prev, { workerId: w.id, workerName: w.fullName, workerCedula: w.cedula }]
                          )
                        }
                        className={`rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                          active
                            ? 'bg-kalpe-primary text-kalpe-primaryInk'
                            : 'border border-kalpe-border bg-kalpe-surface text-kalpe-ink'
                        }`}
                      >
                        {w.fullName} ({w.cedula})
                      </button>
                    );
                  })}
              </div>
            </div>
          )}

          <div className="grid gap-4 lg:grid-cols-2">
            {noteType === 'RETORNO' ? (
              <div className="space-y-2 rounded-xl border border-kalpe-amber/40 bg-kalpe-amber/5 p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="text-xs font-bold">
                    {selectedSourceNote
                      ? `Artículos entregados en ${selectedSourceNote.controlNumber}`
                      : 'Selecciona una Nota de Entrega Origen'}
                  </div>
                  {selectedSourceNote && (
                    <button
                      type="button"
                      onClick={() => selectSourceNoteForReturn(selectedSourceNote)}
                      className="rounded-lg border border-kalpe-amber px-2.5 py-1 text-[10px] font-bold text-kalpe-amber hover:bg-kalpe-amber hover:text-white"
                    >
                      Incluir todo pendiente
                    </button>
                  )}
                </div>
                {!selectedSourceNote ? (
                  <div className="rounded-lg border border-dashed border-kalpe-crimson/40 bg-kalpe-surface p-4 text-center text-xs text-kalpe-crimson">
                    {outboundNotes.length === 0
                      ? 'No existen Notas de Entrega emitidas previas. Solo puedes registrar retornos sobre entregas ya emitidas.'
                      : 'Selecciona la Nota de Entrega de origen arriba para listar exclusivamente los artículos despachados.'}
                  </div>
                ) : (
                  <div className="max-h-72 space-y-2 overflow-y-auto pr-1">
                    {(selectedSourceNote.items || []).map((dItem, dIdx) => {
                      const { alreadyReturned, alreadyClosed, remaining, priorReasons } = getSourceLineBalance(selectedSourceNote, dItem);
                      const key = getReturnLineKey(dItem);
                      const isRetPool = dItem.inventorySource === 'RETORNABLE';
                      const matchedRet = isRetPool
                        ? companyReturnables.find((r) => r.id === dItem.productId || r.code === dItem.sku)
                        : undefined;
                      const isIncluded = matchedRet
                        ? retCart.some((r) => r.item.id === matchedRet.id)
                        : cart.some(
                            (c) =>
                              (dItem.productId && c.product.id === dItem.productId) ||
                              c.product.sku.trim().toUpperCase() === dItem.sku.trim().toUpperCase()
                          );
                      const isClosedNoReturn = Boolean(closedNoReturnByKey[key]) && remaining > 0.0001;
                      const currentReason = nonReturnReasonsByKey[key] || '';

                      const toggleSourceItem = () => {
                        if (remaining <= 0.0001) return;
                        setClosedNoReturnByKey((prev) => ({ ...prev, [key]: false }));
                        if (matchedRet) {
                          if (isIncluded) {
                            setRetCart((prev) => prev.filter((r) => r.item.id !== matchedRet.id));
                          } else {
                            setRetCart((prev) => [...prev, { item: matchedRet, quantity: remaining }]);
                          }
                        } else {
                          const prod = resolveProductForNoteItem(dItem);
                          if (isIncluded) {
                            setCart((prev) =>
                              prev.filter(
                                (c) =>
                                  c.product.id !== prod.id &&
                                  c.product.sku.trim().toUpperCase() !== prod.sku.trim().toUpperCase()
                              )
                            );
                          } else {
                            setCart((prev) => [...prev, { product: prod, quantity: remaining }]);
                          }
                        }
                      };

                      const toggleNoReturnClose = () => {
                        if (remaining <= 0.0001) return;
                        const nextClosed = !isClosedNoReturn;
                        setClosedNoReturnByKey((prev) => ({ ...prev, [key]: nextClosed }));
                        setCloseRemainderByKey((prev) => ({ ...prev, [key]: false }));
                        if (nextClosed) {
                          if (matchedRet) {
                            setRetCart((prev) => prev.filter((r) => r.item.id !== matchedRet.id));
                          } else {
                            const prod = resolveProductForNoteItem(dItem);
                            setCart((prev) =>
                              prev.filter(
                                (c) =>
                                  c.product.id !== prod.id &&
                                  c.product.sku.trim().toUpperCase() !== prod.sku.trim().toUpperCase()
                              )
                            );
                          }
                        }
                      };

                      return (
                        <div
                          key={`${dItem.productId || dItem.sku}_${dIdx}`}
                          className={`rounded-lg border px-2.5 py-2 text-[11px] transition ${
                            remaining <= 0.0001
                              ? 'border-kalpe-border bg-kalpe-surfaceAlt/50 opacity-70'
                              : isClosedNoReturn
                                ? 'border-kalpe-amber bg-kalpe-amber/10'
                                : isIncluded
                                  ? 'border-kalpe-emerald bg-kalpe-emerald/10'
                                  : 'border-kalpe-border bg-kalpe-surface'
                          }`}
                        >
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div className="min-w-0 flex-1">
                              <div className="truncate font-semibold">{dItem.description || dItem.sku}</div>
                              <div className="font-mono text-[10px] text-kalpe-inkMuted">
                                {dItem.sku} · Entregado: {formatQty(dItem.quantity)} · Ya ret.: {formatQty(alreadyReturned)}
                                {alreadyClosed > 0.0001 ? ` · Cerrado (No ret.): ${formatQty(alreadyClosed)}` : ''} ·{' '}
                                <strong className={remaining > 0 ? 'text-kalpe-primary' : 'text-kalpe-emerald'}>
                                  Pend.: {formatQty(remaining)} {dItem.uom}
                                </strong>
                              </div>
                              {priorReasons.length > 0 && (
                                <div className="mt-0.5 text-[10px] font-medium text-kalpe-amber">
                                  Cierres previos: {priorReasons.join(' | ')}
                                </div>
                              )}
                            </div>
                            {remaining <= 0.0001 ? (
                              <span className="shrink-0 rounded-md bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-bold text-kalpe-inkMuted">
                                {alreadyClosed > 0.0001 && alreadyReturned <= 0.0001 ? 'Cerrada (No ret.)' : 'Completado'}
                              </span>
                            ) : (
                              <div className="flex shrink-0 flex-wrap items-center gap-1.5">
                                <button
                                  type="button"
                                  onClick={toggleSourceItem}
                                  className={`rounded-md px-2 py-1 text-[10px] font-bold transition ${
                                    isIncluded
                                      ? 'bg-kalpe-emerald text-white'
                                      : 'border border-kalpe-primary text-kalpe-primary hover:bg-kalpe-primary/10'
                                  }`}
                                >
                                  {isIncluded ? '✓ Incluido' : '+ Incluir'}
                                </button>
                                <button
                                  type="button"
                                  onClick={toggleNoReturnClose}
                                  className={`rounded-md px-2 py-1 text-[10px] font-bold transition ${
                                    isClosedNoReturn
                                      ? 'bg-kalpe-amber text-white'
                                      : 'border border-kalpe-amber/60 text-kalpe-amber hover:bg-kalpe-amber/10'
                                  }`}
                                >
                                  {isClosedNoReturn ? '✓ No retorna (Cierre)' : 'No retorna (Cerrar)'}
                                </button>
                              </div>
                            )}
                          </div>

                          {isClosedNoReturn && (
                            <div className="mt-2 space-y-1.5 rounded-lg border border-kalpe-amber/40 bg-kalpe-surface p-2">
                              <div className="flex items-center justify-between text-[10px] font-bold text-kalpe-amber">
                                <span>Cierre definitivo: {formatQty(remaining)} {dItem.uom} no retornarán</span>
                                <span>Motivo obligatorio *</span>
                              </div>
                              <div className="flex flex-wrap gap-1">
                                {NON_RETURN_PRESETS.map((preset) => (
                                  <button
                                    key={preset}
                                    type="button"
                                    onClick={() => setNonReturnReasonsByKey((prev) => ({ ...prev, [key]: preset }))}
                                    className={`rounded-full px-2 py-0.5 text-[10px] font-semibold transition ${
                                      currentReason === preset
                                        ? 'bg-kalpe-amber text-white'
                                        : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:border-kalpe-amber'
                                    }`}
                                  >
                                    {preset}
                                  </button>
                                ))}
                              </div>
                              <input
                                value={currentReason}
                                onChange={(e) => setNonReturnReasonsByKey((prev) => ({ ...prev, [key]: e.target.value }))}
                                placeholder="Motivo de no retorno * (ej: Consumido en servicio, Extraviado)"
                                className="w-full rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-1.5 text-[11px] focus:border-kalpe-amber focus:outline-none"
                              />
                              {currentReason.trim().length < 3 && (
                                <div className="text-[10px] font-medium text-kalpe-crimson">
                                  Escribe o selecciona un motivo (mín. 3 letras) para dar cierre a este artículo.
                                </div>
                              )}
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            ) : (
              <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="text-xs font-bold">Origen del Inventario</div>
                  <div className="inline-flex rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt p-0.5 text-[11px]">
                    <button
                      type="button"
                      onClick={() => setPickerSource('PRINCIPAL')}
                      className={`rounded-md px-2.5 py-1 font-bold ${pickerSource === 'PRINCIPAL' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'text-kalpe-inkMuted'}`}
                    >
                      Principal ({companyProducts.length})
                    </button>
                    <button
                      type="button"
                      onClick={() => setPickerSource('RETORNABLE')}
                      className={`rounded-md px-2.5 py-1 font-bold ${pickerSource === 'RETORNABLE' ? 'bg-kalpe-amber text-white' : 'text-kalpe-inkMuted'}`}
                    >
                      Retornables ({companyReturnables.length})
                    </button>
                  </div>
                </div>
                <input value={skuSearch} onChange={(e) => setSkuSearch(e.target.value)} placeholder="Buscar SKU, código o descripción..." className={inputCls} />
                <div className="max-h-56 space-y-1 overflow-y-auto">
                  {pickerSource === 'PRINCIPAL'
                    ? pickerProducts.map((p) => (
                        <button key={p.id} type="button" onClick={() => addToCart(p)} className="flex w-full items-center justify-between rounded-lg border border-kalpe-border bg-kalpe-bg/40 px-2.5 py-1.5 text-left text-[11px] hover:border-kalpe-primary">
                          <div className="min-w-0 pr-2">
                            <div className="truncate font-semibold">{p.description}</div>
                            <div className="font-mono text-[10px] text-kalpe-inkMuted">{p.sku} · Stock: {formatQty(p.currentStock)} {p.uom}</div>
                          </div>
                          <span className="shrink-0 font-mono font-bold text-kalpe-primary">+ Agregar</span>
                        </button>
                      ))
                    : pickerReturnables.map((r) => (
                        <button key={r.id} type="button" onClick={() => addRetToCart(r)} className="flex w-full items-center justify-between rounded-lg border border-kalpe-amber/40 bg-kalpe-amber/5 px-2.5 py-1.5 text-left text-[11px] hover:border-kalpe-amber">
                          <div className="min-w-0 pr-2">
                            <div className="truncate font-semibold">{r.name}</div>
                            <div className="font-mono text-[10px] text-kalpe-inkMuted">{r.code} · Disp: {formatQty(r.availableQuantity)}/{formatQty(r.totalQuantity)} {r.uom}</div>
                          </div>
                          <span className="shrink-0 font-mono font-bold text-kalpe-amber">+ Retornable</span>
                        </button>
                      ))}
                </div>
              </div>
            )}

            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              {(() => {
                const closedCount =
                  noteType === 'RETORNO' && selectedSourceNote
                    ? (selectedSourceNote.items || []).filter(
                        (dItem) =>
                          getSourceLineBalance(selectedSourceNote, dItem).remaining > 0.0001 &&
                          closedNoReturnByKey[getReturnLineKey(dItem)]
                      ).length
                    : 0;
                return (
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs font-bold">
                    <span>
                      {noteType === 'RETORNO'
                        ? `Artículos a retornar (${cart.length + retCart.length}${closedCount > 0 ? ` · +${closedCount} cierre` : ''})`
                        : `Líneas en la nota (${cart.length + retCart.length})`}
                    </span>
                    <span className="font-mono text-kalpe-emerald">
                      {formatUsd(
                        cart.reduce((s, c) => s + c.quantity * c.product.averageCostUsd, 0) +
                          retCart.reduce((s, r) => s + r.quantity * r.item.unitValueUsd, 0)
                      )}
                    </span>
                  </div>
                );
              })()}
              {cart.length === 0 && retCart.length === 0 ? (
                <p className="py-8 text-center text-xs text-kalpe-inkMuted">
                  {noteType === 'RETORNO'
                    ? 'Selecciona "+ Incluir" para reingresar al almacén o "No retorna (Cerrar)" en los ítems que no volverán.'
                    : 'Haz clic en los productos o retornables de la izquierda para agregarlos.'}
                </p>
              ) : (
                <div className="max-h-72 space-y-2 overflow-y-auto">
                  {cart.map((c, idx) => {
                    const srcLine =
                      noteType === 'RETORNO' && selectedSourceNote
                        ? (selectedSourceNote.items || []).find(
                            (d) =>
                              (d.inventorySource || 'PRINCIPAL') !== 'RETORNABLE' &&
                              ((d.productId && d.productId === c.product.id) ||
                                d.sku.trim().toUpperCase() === c.product.sku.trim().toUpperCase())
                          )
                        : undefined;
                    const maxAllowed =
                      srcLine && selectedSourceNote
                        ? getSourceLineBalance(selectedSourceNote, srcLine).remaining
                        : undefined;
                    const lineKey = srcLine ? getReturnLineKey(srcLine) : c.product.id;
                    const partialDiff =
                      typeof maxAllowed === 'number' ? Math.max(0, Number((maxAllowed - c.quantity).toFixed(2))) : 0;
                    const closingRemainder = partialDiff > 0.0001 && Boolean(closeRemainderByKey[lineKey]);
                    const partialReason = nonReturnReasonsByKey[lineKey] || '';
                    return (
                      <div key={c.product.id} className="space-y-2 rounded-lg border border-kalpe-border bg-kalpe-bg/40 p-2 text-xs">
                        <div className="flex items-center gap-2">
                          <div className="min-w-0 flex-1">
                            <div className="truncate font-semibold">{c.product.description}</div>
                            <div className="font-mono text-[10px] text-kalpe-inkMuted">
                              {c.product.sku} · {formatUsd(c.product.averageCostUsd)}
                              {typeof maxAllowed === 'number' ? ` · Máx pend: ${formatQty(maxAllowed)}` : ''}
                            </div>
                          </div>
                          <input
                            type="number"
                            step="0.01"
                            min="0.01"
                            max={maxAllowed}
                            value={c.quantity}
                            onChange={(e) => {
                              const raw = Math.max(0.01, parseFloat(e.target.value) || 0.01);
                              const q = typeof maxAllowed === 'number' ? Math.min(maxAllowed, raw) : raw;
                              setCart((prev) => prev.map((it, i) => (i === idx ? { ...it, quantity: q } : it)));
                            }}
                            className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs"
                          />
                          <button
                            type="button"
                            onClick={() => {
                              setCloseRemainderByKey((prev) => ({ ...prev, [lineKey]: false }));
                              setCart((prev) => prev.filter((_, i) => i !== idx));
                            }}
                            className="rounded-lg p-1 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </div>
                        {noteType === 'RETORNO' && partialDiff > 0.0001 && (
                          <div className="space-y-1.5 rounded-lg border border-kalpe-amber/40 bg-kalpe-amber/5 p-2 text-[11px]">
                            <label className="flex cursor-pointer items-center gap-2 font-semibold text-kalpe-ink">
                              <input
                                type="checkbox"
                                checked={closingRemainder}
                                onChange={(e) =>
                                  setCloseRemainderByKey((prev) => ({ ...prev, [lineKey]: e.target.checked }))
                                }
                                className="h-3.5 w-3.5 accent-amber-600"
                              />
                              <span>
                                Dar cierre al faltante ({formatQty(partialDiff)} {c.product.uom} no retornan)
                              </span>
                            </label>
                            {closingRemainder && (
                              <>
                                <div className="flex flex-wrap gap-1">
                                  {NON_RETURN_PRESETS.map((preset) => (
                                    <button
                                      key={preset}
                                      type="button"
                                      onClick={() => setNonReturnReasonsByKey((prev) => ({ ...prev, [lineKey]: preset }))}
                                      className={`rounded-full px-2 py-0.5 text-[10px] font-semibold transition ${
                                        partialReason === preset
                                          ? 'bg-kalpe-amber text-white'
                                          : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-amber'
                                      }`}
                                    >
                                      {preset}
                                    </button>
                                  ))}
                                </div>
                                <input
                                  value={partialReason}
                                  onChange={(e) => setNonReturnReasonsByKey((prev) => ({ ...prev, [lineKey]: e.target.value }))}
                                  placeholder="Motivo de no retorno del faltante * (mín. 3 letras)"
                                  className="w-full rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px]"
                                />
                              </>
                            )}
                          </div>
                        )}
                      </div>
                    );
                  })}
                  {retCart.map((r, idx) => {
                    const srcLine =
                      noteType === 'RETORNO' && selectedSourceNote
                        ? (selectedSourceNote.items || []).find(
                            (d) =>
                              d.inventorySource === 'RETORNABLE' &&
                              ((d.productId && d.productId === r.item.id) ||
                                d.sku.trim().toUpperCase() === r.item.code.trim().toUpperCase())
                          )
                        : undefined;
                    const maxAllowed =
                      srcLine && selectedSourceNote
                        ? getSourceLineBalance(selectedSourceNote, srcLine).remaining
                        : undefined;
                    const lineKey = srcLine ? getReturnLineKey(srcLine) : r.item.id;
                    const partialDiff =
                      typeof maxAllowed === 'number' ? Math.max(0, Number((maxAllowed - r.quantity).toFixed(2))) : 0;
                    const closingRemainder = partialDiff > 0.0001 && Boolean(closeRemainderByKey[lineKey]);
                    const partialReason = nonReturnReasonsByKey[lineKey] || '';
                    return (
                      <div key={r.item.id} className="space-y-2 rounded-lg border border-kalpe-amber/40 bg-kalpe-amber/5 p-2 text-xs">
                        <div className="flex items-center gap-2">
                          <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-1.5">
                              <span className="rounded bg-kalpe-amber px-1.5 py-0.5 text-[9px] font-bold text-white">RET</span>
                              <span className="truncate font-semibold">{r.item.name}</span>
                            </div>
                            <div className="font-mono text-[10px] text-kalpe-inkMuted">
                              {r.item.code} · Val: {formatUsd(r.item.unitValueUsd)}
                              {typeof maxAllowed === 'number' ? ` · Máx pend: ${formatQty(maxAllowed)}` : ''}
                            </div>
                          </div>
                          <input
                            type="number"
                            step="1"
                            min="1"
                            max={maxAllowed}
                            value={r.quantity}
                            onChange={(e) => {
                              const raw = Math.max(1, parseFloat(e.target.value) || 1);
                              const q = typeof maxAllowed === 'number' ? Math.min(maxAllowed, raw) : raw;
                              setRetCart((prev) => prev.map((it, i) => (i === idx ? { ...it, quantity: q } : it)));
                            }}
                            className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs"
                          />
                          <button
                            type="button"
                            onClick={() => {
                              setCloseRemainderByKey((prev) => ({ ...prev, [lineKey]: false }));
                              setRetCart((prev) => prev.filter((_, i) => i !== idx));
                            }}
                            className="rounded-lg p-1 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </div>
                        {noteType === 'RETORNO' && partialDiff > 0.0001 && (
                          <div className="space-y-1.5 rounded-lg border border-kalpe-amber/40 bg-kalpe-surface p-2 text-[11px]">
                            <label className="flex cursor-pointer items-center gap-2 font-semibold text-kalpe-ink">
                              <input
                                type="checkbox"
                                checked={closingRemainder}
                                onChange={(e) =>
                                  setCloseRemainderByKey((prev) => ({ ...prev, [lineKey]: e.target.checked }))
                                }
                                className="h-3.5 w-3.5 accent-amber-600"
                              />
                              <span>
                                Dar cierre al faltante ({formatQty(partialDiff)} {r.item.uom} no retornan)
                              </span>
                            </label>
                            {closingRemainder && (
                              <>
                                <div className="flex flex-wrap gap-1">
                                  {NON_RETURN_PRESETS.map((preset) => (
                                    <button
                                      key={preset}
                                      type="button"
                                      onClick={() => setNonReturnReasonsByKey((prev) => ({ ...prev, [lineKey]: preset }))}
                                      className={`rounded-full px-2 py-0.5 text-[10px] font-semibold transition ${
                                        partialReason === preset
                                          ? 'bg-kalpe-amber text-white'
                                          : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:border-kalpe-amber'
                                      }`}
                                    >
                                      {preset}
                                    </button>
                                  ))}
                                </div>
                                <input
                                  value={partialReason}
                                  onChange={(e) => setNonReturnReasonsByKey((prev) => ({ ...prev, [lineKey]: e.target.value }))}
                                  placeholder="Motivo de no retorno del faltante * (mín. 3 letras)"
                                  className="w-full rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px]"
                                />
                              </>
                            )}
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>

          <Field label="Observaciones"><input value={notesText} onChange={(e) => setNotesText(e.target.value)} className={inputCls} /></Field>
          {(() => {
            const fullClosuresCount =
              noteType === 'RETORNO' && selectedSourceNote
                ? (selectedSourceNote.items || []).filter(
                    (dItem) =>
                      getSourceLineBalance(selectedSourceNote, dItem).remaining > 0.0001 &&
                      closedNoReturnByKey[getReturnLineKey(dItem)]
                  ).length
                : 0;
            const hasPartialClosures =
              noteType === 'RETORNO' &&
              Boolean(selectedSourceNote) &&
              (cart.some((c) => {
                const sLine = (selectedSourceNote?.items || []).find(
                  (d) =>
                    (d.inventorySource || 'PRINCIPAL') !== 'RETORNABLE' &&
                    ((d.productId && d.productId === c.product.id) ||
                      d.sku.trim().toUpperCase() === c.product.sku.trim().toUpperCase())
                );
                if (!sLine || !selectedSourceNote) return false;
                const rem = getSourceLineBalance(selectedSourceNote, sLine).remaining;
                return rem - c.quantity > 0.0001 && Boolean(closeRemainderByKey[getReturnLineKey(sLine)]);
              }) ||
                retCart.some((r) => {
                  const sLine = (selectedSourceNote?.items || []).find(
                    (d) =>
                      d.inventorySource === 'RETORNABLE' &&
                      ((d.productId && d.productId === r.item.id) ||
                        d.sku.trim().toUpperCase() === r.item.code.trim().toUpperCase())
                  );
                  if (!sLine || !selectedSourceNote) return false;
                  const rem = getSourceLineBalance(selectedSourceNote, sLine).remaining;
                  return rem - r.quantity > 0.0001 && Boolean(closeRemainderByKey[getReturnLineKey(sLine)]);
                }));
            const hasAnyReturnAction = cart.length > 0 || retCart.length > 0 || fullClosuresCount > 0;
            const submitLabel = busy
              ? 'Emitiendo...'
              : noteType !== 'RETORNO'
                ? 'Emitir y descontar Kardex'
                : cart.length === 0 && retCart.length === 0 && fullClosuresCount > 0
                  ? 'Registrar Cierre de Nota'
                  : fullClosuresCount > 0 || hasPartialClosures
                    ? 'Registrar Retorno y Cierre'
                    : 'Registrar Retorno y Sumar Kardex';
            return (
              <div className="flex justify-end gap-2">
                <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
                <button
                  type="submit"
                  disabled={busy || (noteType === 'RETORNO' && (!selectedSourceNote || !hasAnyReturnAction))}
                  className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-50"
                >
                  {submitLabel}
                </button>
              </div>
            );
          })()}
        </form>
      </ModalDialog>

      {/* Special Service Enriched Modal */}
      <ModalDialog open={ssModal} title={editSs ? `Editar ${editSs.serviceCode}` : 'Nuevo Servicio Especial'} size="lg" onClose={() => setSsModal(false)}>
        <form onSubmit={saveSpecialService} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente *"><input required value={ssClient} onChange={(e) => setSsClient(e.target.value)} className={inputCls} /></Field>
            <Field label="Supervisor"><input value={ssSup} onChange={(e) => setSsSup(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex gap-2">
            <div className="flex-1"><Field label="Ubicación"><input value={ssLoc} onChange={(e) => setSsLoc(e.target.value)} className={inputCls} /></Field></div>
            <button type="button" onClick={() => setSsPinOpen(true)} className="mt-5 flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primary"><MapPin className="h-3.5 w-3.5" /> Mapa</button>
          </div>
          <Field label="Descripción del servicio *"><input required value={ssDesc} onChange={(e) => setSsDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Fecha inicio"><input type="date" value={ssDate} onChange={(e) => setSsDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Días (Fin auto)">
              <input type="number" min="1" value={ssDays} onChange={(e) => setSsDays(e.target.value)} className={inputCls} />
              <div className="mt-0.5 text-[10px] text-kalpe-inkMuted">Fin: {computeEndDate(ssDate, Math.max(1, parseInt(ssDays, 10) || 1))}</div>
            </Field>
            <Field label="Costo Est. USD"><input type="number" step="0.01" value={ssCost} onChange={(e) => setSsCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Facturado USD"><input type="number" step="0.01" value={ssBilled} onChange={(e) => setSsBilled(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Estado">
              <select value={ssStatus} onChange={(e) => setSsStatus(e.target.value as SpecialService['status'])} className={inputCls}>
                <option value="COTIZADO">Cotizado</option><option value="PROGRAMADO">Programado</option><option value="EN_EJECUCION">En Ejecución</option><option value="COMPLETADO">Completado</option><option value="FACTURADO">Facturado</option><option value="CANCELADO">Cancelado</option>
              </select>
            </Field>
            <Field label="Propuesta Comercial Vinculada (Opcional)">
              <select value={ssSalesOppId} onChange={(e) => setSsSalesOppId(e.target.value)} className={inputCls}>
                <option value="">-- Ninguna --</option>
                {companySales.map((o) => (
                  <option key={o.id} value={o.id}>{o.proposalCode} — {o.clientName} ({o.scopeDescription})</option>
                ))}
              </select>
            </Field>
          </div>

          {/* Assigned Payroll Workers */}
          <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 text-xs">
            <div className="font-bold">Personal de Nómina Asignado ({ssAssignedWorkers.length})</div>
            <div className="flex max-h-28 flex-wrap gap-1.5 overflow-y-auto">
              {scopedWorkers.slice(0, 50).map((w) => {
                const active = ssAssignedWorkers.some((x) => x.workerId === w.id);
                return (
                  <button
                    key={w.id}
                    type="button"
                    onClick={() =>
                      setSsAssignedWorkers((prev) =>
                        active
                          ? prev.filter((x) => x.workerId !== w.id)
                          : [...prev, { workerId: w.id, workerName: w.fullName, workerCedula: w.cedula }]
                      )
                    }
                    className={`rounded-full px-2.5 py-1 text-[11px] font-semibold ${active ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surface'}`}
                  >
                    {w.fullName}
                  </button>
                );
              })}
            </div>
            <Field label="Personal externo / contratado (Opcional)">
              <input value={ssExternalWorkers} onChange={(e) => setSsExternalWorkers(e.target.value)} placeholder="Ej: 2 técnicos externos de altura" className={inputCls} />
            </Field>
          </div>

          {/* Assigned Machinery */}
          {companyMachinery.length > 0 && (
            <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 text-xs">
              <div className="font-bold">Maquinaria Asignada ({ssMachineryIds.length})</div>
              <div className="flex max-h-24 flex-wrap gap-1.5 overflow-y-auto">
                {companyMachinery.map((m) => {
                  const active = ssMachineryIds.includes(m.id);
                  return (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() =>
                        setSsMachineryIds((prev) => (active ? prev.filter((id) => id !== m.id) : [...prev, m.id]))
                      }
                      className={`rounded-full px-2.5 py-1 text-[11px] font-semibold ${active ? 'bg-kalpe-amber text-white' : 'border border-kalpe-border bg-kalpe-surface'}`}
                    >
                      {m.code} · {m.description}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          <Field label="Notas"><input value={ssNotes} onChange={(e) => setSsNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSsModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Close & Reconcile Special Service Modal */}
      <ModalDialog
        open={Boolean(reconcileSvc)}
        title={`Cerrar y Conciliar ${reconcileSvc?.serviceCode || ''}`}
        subtitle={reconcileSvc ? `${reconcileSvc.clientName} — ${reconcileSvc.serviceDescription}` : ''}
        size="lg"
        onClose={() => setReconcileSvc(null)}
      >
        <form onSubmit={handleConfirmReconcile} className="space-y-4 text-xs">
          <p className="text-kalpe-inkMuted">
            Indica cuántos equipos/materiales despachados en notas de este servicio retornan a almacén. El stock retornado se sumará automáticamente en Kardex.
          </p>
          {reconcileLines.length === 0 ? (
            <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-4 text-center text-kalpe-inkMuted">
              Este servicio no tiene notas de entrega pendientes por conciliar. Puedes cerrarlo directamente.
            </div>
          ) : (
            <div className="space-y-2">
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => setReconcileLines((prev) => prev.map((l) => ({ ...l, returnedQty: l.deliveredQty })))}
                  className="rounded-xl border border-kalpe-emerald/50 bg-kalpe-emerald-soft/40 px-3 py-1.5 text-[11px] font-bold text-kalpe-emerald"
                >
                  Todo Retornó (100%)
                </button>
                <button
                  type="button"
                  onClick={() => setReconcileLines((prev) => prev.map((l) => ({ ...l, returnedQty: 0 })))}
                  className="rounded-xl border border-kalpe-border px-3 py-1.5 text-[11px] font-bold text-kalpe-inkMuted"
                >
                  Todo Consumido (0)
                </button>
              </div>
              <div className="max-h-64 space-y-2 overflow-y-auto">
                {reconcileLines.map((line, idx) => (
                  <div key={`${line.productId}_${idx}`} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3">
                    <div className="min-w-0 flex-1">
                      <div className="font-bold">{line.description}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">
                        {line.sku} · Despachado neto: {formatQty(line.deliveredQty)}
                      </div>
                    </div>
                    <div className="flex items-center gap-2">
                      <select
                        value={line.destination}
                        onChange={(e) =>
                          setReconcileLines((prev) =>
                            prev.map((x, i) => (i === idx ? { ...x, destination: e.target.value as 'PRINCIPAL' | 'RETORNABLE' } : x))
                          )
                        }
                        className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                      >
                        <option value="PRINCIPAL">Principal</option>
                        <option value="RETORNABLE">Retornable</option>
                      </select>
                      <input
                        type="number"
                        step="0.01"
                        min="0"
                        max={line.deliveredQty}
                        value={line.returnedQty}
                        onChange={(e) => {
                          const v = Math.max(0, Math.min(line.deliveredQty, parseFloat(e.target.value) || 0));
                          setReconcileLines((prev) => prev.map((x, i) => (i === idx ? { ...x, returnedQty: v } : x)));
                        }}
                        className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono font-bold"
                      />
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
          <Field label="Observaciones de cierre y conciliación">
            <input value={reconcileNotes} onChange={(e) => setReconcileNotes(e.target.value)} placeholder="Equipos revisados sin novedades..." className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setReconcileSvc(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 text-xs font-bold text-white">
              {busy ? 'Conciliando...' : 'Cerrar Servicio y Reingresar Stock'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Editable 3-Signature PDF Preview Modal */}
      <ModalDialog
        open={Boolean(pdfPreviewNote)}
        title={`Firmas PDF — ${pdfPreviewNote?.controlNumber || ''}`}
        subtitle="Ajusta los nombres que aparecerán en las 3 firmas antes de imprimir o guardar el PDF"
        size="sm"
        onClose={() => setPdfPreviewNote(null)}
      >
        {pdfPreviewNote && (
          <div className="space-y-3 text-xs">
            <Field label="Firma 1: Despachado por">
              <input value={pdfDispatcher} onChange={(e) => setPdfDispatcher(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Firma 2: Transporte / Chofer">
              <input value={pdfCarrier} onChange={(e) => setPdfCarrier(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Firma 3: Recibido por (Cliente)">
              <input value={pdfReceiver} onChange={(e) => setPdfReceiver(e.target.value)} className={inputCls} />
            </Field>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setPdfPreviewNote(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
              <button
                type="button"
                onClick={() => {
                  printDeliveryNoteDocument(
                    {
                      ...pdfPreviewNote,
                      dispatcherName: pdfDispatcher,
                      carrierName: pdfCarrier,
                      receiverName: pdfReceiver,
                    },
                    company,
                    bcvRate,
                    snapshot.noteTemplates
                  );
                  setPdfPreviewNote(null);
                }}
                className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <Printer className="h-3.5 w-3.5" /> Imprimir PDF Corporativo
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      <ModalDialog
        open={Boolean(deleteNoteTarget)}
        title={`Eliminar Nota ${deleteNoteTarget?.controlNumber || ''} (Gerencia)`}
        subtitle="Acción exclusiva de Gerencia / Administrador del Proyecto"
        size="sm"
        onClose={() => setDeleteNoteTarget(null)}
      >
        {deleteNoteTarget && (
          <form onSubmit={confirmDeleteNoteGerencia} className="space-y-3 text-xs">
            <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft/40 p-3 text-kalpe-crimson">
              {deleteNoteTarget.status === 'EMITIDA' ? (
                <span>
                  Esta nota está <strong>EMITIDA</strong>. Al eliminarla, el sistema revertirá automáticamente el inventario en <strong>Kardex</strong> y guardará un respaldo restaurable en Auditoría.
                </span>
              ) : (
                <span>
                  Esta nota está <strong>ANULADA</strong>. Se eliminará del listado y quedará un respaldo restaurable en Auditoría.
                </span>
              )}
            </div>
            <Field label="Motivo de eliminación *">
              <input
                required
                value={deleteNoteReason}
                onChange={(e) => setDeleteNoteReason(e.target.value)}
                placeholder="Ej: Nota duplicada / prueba / corrección de correlativo"
                className={inputCls}
              />
            </Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setDeleteNoteTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 font-bold text-white">
                {busy ? 'Eliminando...' : 'Eliminar Definitivamente'}
              </button>
            </div>
          </form>
        )}
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(delSs)}
        title={`Eliminar ${delSs?.serviceCode || ''}`}
        message="¿Deseas eliminar este Servicio Especial? Las notas de entrega ya emitidas permanecerán intactas en el historial."
        confirmLabel="Eliminar servicio"
        danger
        onCancel={() => setDelSs(null)}
        onConfirm={() => {
          if (!delSs) return;
          void deleteGenericWorkspaceRecord(db, wsId, 'special_services', delSs.id)
            .then(() => {
              onNotify('Servicio especial eliminado.');
              setDelSs(null);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'));
        }}
      />

      <LocationPinPickerModal
        open={ssPinOpen}
        title="Ubicación de Servicio Especial"
        initialLat={ssLat}
        initialLng={ssLng}
        initialAddress={ssLoc}
        onClose={() => setSsPinOpen(false)}
        onSelect={(loc) => {
          setSsLat(loc.lat);
          setSsLng(loc.lng);
          setSsLoc(loc.address);
          setSsMaps(loc.mapsUrl);
          setSsPinOpen(false);
        }}
      />

      <QrLabelModal
        open={Boolean(qrNote)}
        code={qrNote?.controlNumber || ''}
        title={qrNote?.clientName || ''}
        subtitle={`${qrNote?.noteType || 'ENTREGA'} · ${qrNote?.items.length || 0} líneas`}
        onClose={() => setQrNote(null)}
      />
    </div>
  );
};
