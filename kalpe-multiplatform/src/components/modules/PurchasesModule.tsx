import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  Ban,
  Brain,
  CheckCircle2,
  CreditCard,
  Download,
  Edit3,
  ExternalLink,
  Eye,
  FileSpreadsheet,
  Globe2,
  MapPin,
  PackageCheck,
  Plus,
  Printer,
  Route,
  Send,
  Sparkles,
  Store,
  Tag,
  Trash2,
  Truck,
  XCircle,
} from 'lucide-react';
import type {
  DocumentLineItem,
  ErpRole,
  ErpSnapshot,
  MarketVendor,
  Product,
  PurchaseRequest,
  QuoteDraftDocument,
  QuoteDraftItemPayload,
  SalesQuoteRequest,
  SalesQuoteRequestItem,
  SalesQuoteSupplierOffer,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  createMarketRfq,
  createOrUpdateSupplierPrice,
  createPurchaseRequest,
  decidePurchaseRequest,
  deletePurchaseRequest,
  deleteQuoteDraft,
  deleteSalesQuoteRequest,
  receivePurchaseRequest,
  saveQuoteDraft,
  saveSalesQuoteRequest,
  sendPurchaseRequestToMarket,
  updatePurchaseRequestGerencia,
  updatePurchaseRequestPaymentRefund,
  updateQuoteDraftStatus,
} from '../../lib/erpService';
import {
  analyzePurchaseRequestWithAi,
  optimizeQuoteWithAi,
  type AiPurchaseDecision,
  type AiQuoteOptimization,
} from '../../lib/aiService';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  buildGoogleMapsDirectionsUrl,
  formatQty,
  formatUsd,
  normalizeSearch,
  printPurchaseOrderDocument,
  printQuoteDraftDocument,
  todayIso,
} from '../../lib/formatters';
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
import { InteractiveRouteWebMap, type MapMarkerPoint } from '../tools/InteractiveMapComponents';
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const DRAFT_STATUS_FILTERS = ['TODOS', 'EN_PROCESO', 'POR_APROBACION', 'APROBADA', 'RECHAZADA', 'CANCELADA'] as const;

export const PurchasesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const roleCaps = useMemo(() => getRoleCapabilities(snapshot.workspace, user.uid, role), [snapshot.workspace, user.uid, role]);

  const [tab, setTab] = useState<'requests' | 'quote_drafts' | 'sales_requests'>('requests');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [urgencyFilter, setUrgencyFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  // Sales Quote Request response modal (Purchases quotes uncoded items for Sales)
  const [activeSalesReq, setActiveSalesReq] = useState<SalesQuoteRequest | null>(null);
  const [srItems, setSrItems] = useState<SalesQuoteRequestItem[]>([]);
  const [srPurchasesNotes, setSrPurchasesNotes] = useState('');
  const [deleteSalesReqTarget, setDeleteSalesReqTarget] = useState<SalesQuoteRequest | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [detailReq, setDetailReq] = useState<PurchaseRequest | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<PurchaseRequest | null>(null);
  const [exportOpen, setExportOpen] = useState(false);

  // Payment / Refund OC modal
  const [payOcTarget, setPayOcTarget] = useState<PurchaseRequest | null>(null);
  const [payMethod, setPayMethod] = useState('TRANSFERENCIA');
  const [payBank, setPayBank] = useState('');
  const [payRef, setPayRef] = useState('');
  const [payDate, setPayDate] = useState(todayIso());
  const [payAmt, setPayAmt] = useState('0');
  const [payRefundUsd, setPayRefundUsd] = useState('0');
  const [payRefundRef, setPayRefundRef] = useState('');
  const [payRefundReason, setPayRefundReason] = useState('');

  // Edit OC (Gerencia) modal
  const [editOcTarget, setEditOcTarget] = useState<PurchaseRequest | null>(null);

  // Route planner modal inside Quote Draft
  const [routePlannerOpen, setRoutePlannerOpen] = useState(false);

  // Quick Supplier Price registration inside Quote Draft
  const [quickPriceOpen, setQuickPriceOpen] = useState(false);
  const [qpSku, setQpSku] = useState('');
  const [qpDesc, setQpDesc] = useState('');
  const [qpSupId, setQpSupId] = useState('');
  const [qpPrice, setQpPrice] = useState('');
  const [qpIva, setQpIva] = useState(false);
  const [qpPres, setQpPres] = useState('UND');

  // AI States
  const [aiReqBusy, setAiReqBusy] = useState(false);
  const [aiReqDecision, setAiReqDecision] = useState<AiPurchaseDecision | null>(null);
  const [aiDraftBusy, setAiDraftBusy] = useState(false);
  const [aiDraftResult, setAiDraftResult] = useState<AiQuoteOptimization | null>(null);

  // Reject Draft Modal
  const [rejectDraftTarget, setRejectDraftTarget] = useState<QuoteDraftDocument | null>(null);
  const [rejectDraftReason, setRejectDraftReason] = useState('');
  const [deleteDraftTarget, setDeleteDraftTarget] = useState<QuoteDraftDocument | null>(null);

  // Quote Draft builder modal
  const [draftModal, setDraftModal] = useState(false);
  const [editDraft, setEditDraft] = useState<QuoteDraftDocument | null>(null);
  const [dTitle, setDTitle] = useState('');
  const [dMode, setDMode] = useState('PUNTUAL');
  const [dObs, setDObs] = useState('');
  const [dProxWeight, setDProxWeight] = useState('0.3');
  const [dRespectMin, setDRespectMin] = useState(true);
  const [dItems, setDItems] = useState<QuoteDraftItemPayload[]>([]);
  const [dSkuSearch, setDSkuSearch] = useState('');

  // Create / Edit OC state
  const [ocTitle, setOcTitle] = useState('');
  const [ocSupplierId, setOcSupplierId] = useState('');
  const [ocUrgency, setOcUrgency] = useState<'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA'>('MEDIA');
  const [ocJust, setOcJust] = useState('');
  const [ocItems, setOcItems] = useState<DocumentLineItem[]>([]);
  const [pickerSku, setPickerSku] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyRequests = useMemo(() => snapshot.purchaseRequests.filter((r) => r.companyId === cid), [snapshot.purchaseRequests, cid]);
  const companyDrafts = useMemo(() => snapshot.quoteDrafts.filter((d) => d.companyId === cid), [snapshot.quoteDrafts, cid]);
  const companySalesQuoteReqs = useMemo(
    () => (snapshot.salesQuoteRequests || []).filter((q) => q.companyId === cid),
    [snapshot.salesQuoteRequests, cid]
  );

  // All quotable SKUs: Active company catalog + cross-company group catalog + price-list-only SKUs
  const allQuotableProducts = useMemo(() => {
    const bySku = new Map<string, Product>();
    for (const p of companyProducts) {
      bySku.set(p.sku.toUpperCase(), p);
    }
    for (const p of snapshot.products) {
      const k = p.sku.toUpperCase();
      if (!bySku.has(k)) bySku.set(k, p);
    }
    for (const sp of snapshot.supplierPrices) {
      const k = sp.productSku.toUpperCase();
      if (!bySku.has(k)) {
        bySku.set(k, {
          id: `sp_${k}`,
          userId: sp.userId || user.uid,
          companyId: cid,
          sku: sp.productSku.toUpperCase(),
          description: sp.productDescription || sp.productSku,
          category: 'LISTA PROVEEDORES',
          uom: 'UND',
          currentStock: 0,
          minStock: 0,
          averageCostUsd: sp.includesIva ? Number((sp.unitPriceUsd / 1.16).toFixed(2)) : sp.unitPriceUsd,
          ivaPercent: 16,
          specs: sp.presentation || '',
        });
      }
    }
    return Array.from(bySku.values()).sort((a, b) => a.description.localeCompare(b.description));
  }, [companyProducts, snapshot.products, snapshot.supplierPrices, cid, user.uid]);

  const filteredRequests = useMemo(() => {
    const q = normalizeSearch(search);
    return companyRequests.filter((r) => {
      if (statusFilter !== 'TODOS' && r.status !== statusFilter) return false;
      if (urgencyFilter !== 'TODOS' && r.urgency !== urgencyFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${r.requestCode} ${r.title} ${r.supplierName} ${r.requesterName} ${r.justification}`).includes(q);
    });
  }, [companyRequests, search, statusFilter, urgencyFilter]);

  const filteredDrafts = useMemo(() => {
    const q = normalizeSearch(search);
    return companyDrafts.filter(
      (d) =>
        (statusFilter === 'TODOS' || d.status === statusFilter) &&
        (!q || normalizeSearch(`${d.quoteCode} ${d.title} ${d.requesterName} ${d.observation}`).includes(q))
    );
  }, [companyDrafts, search, statusFilter]);

  const offerCandidatesForSku = (sku: string) => {
    const proxW = parseFloat(dProxWeight) || 0.3;
    return snapshot.supplierPrices
      .filter((sp) => sp.productSku.toUpperCase() === sku.toUpperCase())
      .map((sp) => {
        const sup = snapshot.suppliers.find((s) => s.id === sp.supplierId);
        const baseUnit = sp.includesIva ? Number((sp.unitPriceUsd / 1.16).toFixed(2)) : sp.unitPriceUsd;
        const netUnit = sp.includesIva ? sp.unitPriceUsd : sp.unitPriceUsd * 1.16;
        const freight = sup?.logisticsMode === 'FLETE_FIJO' ? sup.fixedFreightUsd : 0;
        const distPenalty = (sup?.distanceKm || 0) * proxW;
        const scoreCost = netUnit + freight * 0.05 + distPenalty * 0.1;
        return { sp, sup, baseUnit, netUnit, scoreCost };
      })
      .sort((a, b) => a.scoreCost - b.scoreCost);
  };

  const openDraftModal = (draft?: QuoteDraftDocument) => {
    setEditDraft(draft || null);
    setDTitle(draft?.title || `Cotización ${company?.shortName || ''} ${new Date().toLocaleDateString('es-VE')}`);
    setDMode(draft?.batchMode || 'PUNTUAL');
    setDObs(draft?.observation || '');
    setDProxWeight(String(draft?.proximityWeight ?? 0.3));
    setDRespectMin(draft?.respectMinOrder ?? true);
    setDItems(draft?.items ? [...draft.items] : []);
    setAiDraftResult(null);
    setDraftModal(true);
  };

  const addProductToDraft = (p: Product) => {
    const best = offerCandidatesForSku(p.sku)[0];
    setDItems((prev) => {
      const idx = prev.findIndex((x) => x.sku.toUpperCase() === p.sku.toUpperCase());
      if (idx >= 0) {
        return prev.map((x, i) => (i === idx ? { ...x, quantity: Number((x.quantity + 1).toFixed(2)) } : x));
      }
      return [
        ...prev,
        {
          productId: p.id,
          sku: p.sku,
          description: p.description,
          uom: p.uom,
          quantity: 1,
          selectedSupplierId: best?.sp.supplierId || '',
          selectedSupplierName: best?.sp.supplierName || 'Sin oferta',
          unitBasePriceUsd: best ? best.baseUnit : p.averageCostUsd,
          ivaPercent: p.ivaPercent ?? 16,
        },
      ];
    });
  };

  const fillLowStockToDraft = () => {
    const lowItems = companyProducts.filter((p) => p.currentStock <= p.minStock || p.currentStock <= 0);
    if (lowItems.length === 0) {
      onNotify('Todos los productos de la empresa están sobre su stock mínimo.', 'success');
      return;
    }
    const generated: QuoteDraftItemPayload[] = lowItems.map((p) => {
      const best = offerCandidatesForSku(p.sku)[0];
      const needed = Math.max(1, Number((Math.max(p.minStock * 1.5, p.minStock + 1) - p.currentStock).toFixed(2)));
      return {
        productId: p.id,
        sku: p.sku,
        description: p.description,
        uom: p.uom,
        quantity: needed,
        selectedSupplierId: best?.sp.supplierId || '',
        selectedSupplierName: best?.sp.supplierName || 'Sin oferta',
        unitBasePriceUsd: best ? best.baseUnit : p.averageCostUsd,
        ivaPercent: p.ivaPercent ?? 16,
      };
    });
    setDItems(generated);
    setDMode('MENSUAL');
    onNotify(`Cargados ${generated.length} SKUs con stock bajo real.`);
  };

  const optimizePricesInDraft = () => {
    if (dItems.length === 0) return;
    let updatedCount = 0;
    setDItems((prev) =>
      prev.map((it) => {
        const best = offerCandidatesForSku(it.sku)[0];
        if (!best) return it;
        updatedCount += 1;
        return {
          ...it,
          selectedSupplierId: best.sp.supplierId,
          selectedSupplierName: best.sp.supplierName,
          unitBasePriceUsd: best.baseUnit,
          manualSelection: false,
        };
      })
    );
    onNotify(`Precios optimizados en ${updatedCount} línea(s) según costo, flete y cercanía.`);
  };

  const consolidateSingleSupplierInDraft = () => {
    if (dItems.length === 0) return;
    const statsBySup = new Map<string, { covered: number; totalCost: number }>();
    for (const sup of snapshot.suppliers) {
      let covered = 0;
      let totalCost = sup.logisticsMode === 'FLETE_FIJO' ? sup.fixedFreightUsd || 0 : 0;
      for (const it of dItems) {
        const match = snapshot.supplierPrices.find(
          (sp) => sp.supplierId === sup.id && sp.productSku.toUpperCase() === it.sku.toUpperCase()
        );
        if (match) {
          covered += 1;
          const base = match.includesIva ? match.unitPriceUsd / 1.16 : match.unitPriceUsd;
          totalCost += base * it.quantity;
        }
      }
      if (covered > 0) statsBySup.set(sup.id, { covered, totalCost });
    }
    const winner = Array.from(statsBySup.entries()).sort((a, b) => {
      if (b[1].covered !== a[1].covered) return b[1].covered - a[1].covered;
      return a[1].totalCost - b[1].totalCost;
    })[0];
    if (!winner) {
      onNotify('No hay suficientes precios de proveedores para consolidar en proveedor único.', 'error');
      return;
    }
    const [winnerId, stat] = winner;
    const sup = snapshot.suppliers.find((s) => s.id === winnerId);
    setDItems((prev) =>
      prev.map((it) => {
        const match = snapshot.supplierPrices.find(
          (sp) => sp.supplierId === winnerId && sp.productSku.toUpperCase() === it.sku.toUpperCase()
        );
        if (!match) return it;
        const base = match.includesIva ? Number((match.unitPriceUsd / 1.16).toFixed(2)) : match.unitPriceUsd;
        return {
          ...it,
          selectedSupplierId: winnerId,
          selectedSupplierName: sup?.name || match.supplierName,
          unitBasePriceUsd: base,
          manualSelection: false,
        };
      })
    );
    onNotify(`Consolidado en proveedor único: ${sup?.name || winnerId} (${stat.covered}/${dItems.length} SKUs cubiertos).`);
  };

  const runDraftAiOptimization = async () => {
    if (!company || dItems.length === 0) {
      onNotify('Agrega al menos un producto antes de ejecutar el Optimizador IA.', 'error');
      return;
    }
    setAiDraftBusy(true);
    try {
      const res = await optimizeQuoteWithAi({
        company,
        lines: dItems,
        allPrices: snapshot.supplierPrices,
        suppliers: snapshot.suppliers,
        bcvRate,
      });
      setAiDraftResult(res);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error consultando Optimizador IA', 'error');
    } finally {
      setAiDraftBusy(false);
    }
  };

  const computeDraftTotals = (items: QuoteDraftItemPayload[]) => {
    const sub = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd, 0).toFixed(2));
    const iva = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd * ((i.ivaPercent ?? 16) / 100), 0).toFixed(2));
    const wh = company?.withholdingAgent ? Number((iva * (company.withholdingPercent / 100)).toFixed(2)) : 0;
    return { subtotalUsd: sub, ivaUsd: iva, withholdingUsd: wh, totalUsd: Number((sub + iva - wh).toFixed(2)) };
  };

  // Cuadro Comparativo Gerencial agrupado por proveedor
  const comparativeSummary = useMemo(() => {
    const bySup = new Map<
      string,
      { supId: string; supName: string; lines: number; subtotal: number; iva: number }
    >();
    for (const it of dItems) {
      const sid = it.selectedSupplierId || 'SIN_ASIGNAR';
      const sname = it.selectedSupplierName || 'Sin proveedor asignado';
      const prev = bySup.get(sid) || { supId: sid, supName: sname, lines: 0, subtotal: 0, iva: 0 };
      const lineSub = it.quantity * it.unitBasePriceUsd;
      const lineIva = lineSub * ((it.ivaPercent ?? 16) / 100);
      prev.lines += 1;
      prev.subtotal += lineSub;
      prev.iva += lineIva;
      bySup.set(sid, prev);
    }
    return Array.from(bySup.values()).map((grp) => {
      const sup = snapshot.suppliers.find((s) => s.id === grp.supId);
      const minOrder = sup?.minOrderUsd || 0;
      const mode = sup?.logisticsMode || 'RETIRO_TIENDA';
      const freeDelivery = mode === 'DELIVERY_GRATIS' && grp.subtotal >= minOrder;
      const missingForFree = mode === 'DELIVERY_GRATIS' ? Math.max(0, minOrder - grp.subtotal) : 0;
      const freight = mode === 'FLETE_FIJO' ? sup?.fixedFreightUsd || 0 : 0;
      const totalLanded = grp.subtotal + grp.iva + freight;
      return { ...grp, sup, minOrder, mode, freeDelivery, missingForFree, freight, totalLanded };
    });
  }, [dItems, snapshot.suppliers]);

  const handleSaveDraft = async (nextStatus: QuoteDraftDocument['status']) => {
    if (!wsId || !cid || dItems.length === 0) {
      onNotify('Agrega al menos un producto a la cotización.', 'error');
      return;
    }
    setBusy(true);
    const totals = computeDraftTotals(dItems);
    try {
      await saveQuoteDraft(db, wsId, user, role, {
        ...(editDraft ? { id: editDraft.id, quoteCode: editDraft.quoteCode } : {}),
        companyId: cid,
        title: dTitle,
        status: nextStatus,
        batchMode: dMode,
        observation: dObs,
        items: dItems,
        respectMinOrder: dRespectMin,
        proximityWeight: parseFloat(dProxWeight) || 0.3,
        ...totals,
      });
      onNotify(nextStatus === 'POR_APROBACION' ? 'Cotización enviada a aprobación gerencial.' : 'Borrador de cotización guardado.');
      setDraftModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando cotización', 'error');
    } finally {
      setBusy(false);
    }
  };

  const convertDraftToOcs = async (draft: QuoteDraftDocument) => {
    if (!company || !wsId) return;
    setBusy(true);
    try {
      const bySup = new Map<string, { supName: string; items: DocumentLineItem[] }>();
      for (const it of draft.items) {
        const sid = it.selectedSupplierId || 'SIN_PROVEEDOR';
        const sname = it.selectedSupplierName || 'Por definir';
        const grp = bySup.get(sid) || { supName: sname, items: [] };
        grp.items.push({
          productId: it.productId,
          sku: it.sku,
          description: it.description,
          uom: it.uom,
          quantity: it.quantity,
          unitCostUsd: it.unitBasePriceUsd,
          ivaPercent: it.ivaPercent,
        });
        bySup.set(sid, grp);
      }
      const createdCodes: string[] = [];
      for (const [sid, grp] of bySup.entries()) {
        const code = await createPurchaseRequest(db, wsId, user, role, company, {
          title: `${draft.title} (${grp.supName})`,
          supplierId: sid === 'SIN_PROVEEDOR' ? '' : sid,
          supplierName: grp.supName,
          urgency: 'ALTA',
          justification: `Generada desde Cotización ${draft.quoteCode}`,
          items: grp.items,
          autoApprove: draft.status === 'APROBADA',
        });
        createdCodes.push(code);
      }
      await updateQuoteDraftStatus(
        db,
        wsId,
        user,
        role,
        draft,
        'APROBADA',
        draft.approverNotes || 'Convertida a OCs',
        [...(draft.linkedPurchaseCodes || []), ...createdCodes]
      );
      onNotify(`OC generadas: ${createdCodes.join(', ')}`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando OCs', 'error');
    } finally {
      setBusy(false);
    }
  };

  const sendDraftToSales = async (draft: QuoteDraftDocument) => {
    if (!wsId || !cid || draft.items.length === 0) return;
    setBusy(true);
    try {
      const quotedItems = draft.items.map((it) => ({
        sku: it.sku,
        description: it.description,
        uom: it.uom,
        quantity: it.quantity,
        unitCostUsd: it.unitBasePriceUsd,
        saleUnitUsd: it.unitBasePriceUsd,
        marginPercent: 0,
        manualOverride: false,
        selectedSupplierId: it.selectedSupplierId || '',
        selectedSupplierName: it.selectedSupplierName || 'Por definir',
      }));
      const baseCostTotal = Number(
        quotedItems.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0).toFixed(2)
      );
      const primarySupplier = draft.items.find((i) => i.selectedSupplierId);
      const proposalCode = `VENT-${draft.quoteCode}`;
      await createGenericWorkspaceRecord(db, wsId, 'sales_opportunities', 'opp', {
        userId: user.uid,
        companyId: cid,
        proposalCode,
        clientId: '',
        clientName: 'Cliente por asignar (Ref. Compras)',
        clientRif: '',
        clientLegalName: '',
        clientAddress: '',
        clientMapsUrl: '',
        paymentTerms: 'CONTADO',
        corporateEmails: [],
        contacts: [],
        contactName: '',
        contactPhone: '',
        opportunityType: 'VENTA_PRODUCTOS',
        stage: 'COTIZADO',
        estimatedAmountUsd: baseCostTotal,
        monthlyRecurringUsd: 0,
        probabilityPercent: 60,
        expectedCloseDate: todayIso(),
        scopeDescription: `Referencia de costos desde Compras (${draft.quoteCode}): ${draft.title}`,
        costBaseUsd: draft.subtotalUsd,
        marginPercent: 0,
        pricingMode: 'MANUAL_VENTAS',
        selectedSupplierId: primarySupplier?.selectedSupplierId || '',
        selectedSupplierName: primarySupplier?.selectedSupplierName || '',
        quotedItems,
        notes: draft.observation || `Origen Compras: ${draft.quoteCode} (Ventas define margen/precio final)`,
      });
      onNotify(`Referencia de costos ${proposalCode} enviada a Ventas (sin alterar precios de compra).`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error enviando a Ventas'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const openSalesReqModal = (req: SalesQuoteRequest) => {
    setActiveSalesReq(req);
    setSrItems((req.items || []).map((it) => ({ ...it, offers: [...(it.offers || [])] })));
    setSrPurchasesNotes(req.purchasesNotes || '');
  };

  const addOfferToSalesReqItem = (idx: number) => {
    const firstSup = snapshot.suppliers[0];
    setSrItems((prev) =>
      prev.map((it, i) =>
        i === idx
          ? {
              ...it,
              offers: [
                ...(it.offers || []),
                {
                  supplierId: firstSup?.id || '',
                  supplierName: firstSup?.name || '',
                  unitCostUsd: 0,
                  includesIva: false,
                  deliveryDays: 2,
                  notes: '',
                },
              ],
            }
          : it
      )
    );
  };

  const updateOfferInSalesReqItem = (itemIdx: number, offerIdx: number, patch: Partial<SalesQuoteSupplierOffer>) => {
    setSrItems((prev) =>
      prev.map((it, i) =>
        i === itemIdx
          ? {
              ...it,
              offers: (it.offers || []).map((of, oi) => (oi === offerIdx ? { ...of, ...patch } : of)),
            }
          : it
      )
    );
  };

  const removeOfferInSalesReqItem = (itemIdx: number, offerIdx: number) => {
    setSrItems((prev) =>
      prev.map((it, i) =>
        i === itemIdx ? { ...it, offers: (it.offers || []).filter((_, oi) => oi !== offerIdx) } : it
      )
    );
  };

  const submitSalesQuoteResponse = async (nextStatus: 'EN_COTIZACION' | 'COTIZADO_PARA_VENTAS') => {
    if (!activeSalesReq || !wsId || !cid) return;
    setBusy(true);
    try {
      await saveSalesQuoteRequest(db, wsId, user, cid, {
        ...activeSalesReq,
        status: nextStatus,
        items: srItems,
        purchasesNotes: srPurchasesNotes,
        respondedByName: user.displayName || user.email || 'Compras',
      });
      onNotify(
        nextStatus === 'COTIZADO_PARA_VENTAS'
          ? `Cotización ${activeSalesReq.requestCode} devuelta a Ventas con precios de proveedores.`
          : `Avance de ${activeSalesReq.requestCode} guardado.`
      );
      setActiveSalesReq(null);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando respuesta a Ventas'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const tenderDraftInMarket = async (draft: QuoteDraftDocument) => {
    if (!wsId || !company || draft.items.length === 0) return;
    setBusy(true);
    try {
      const rfqCode = await createMarketRfq(db, user, wsId, company.name, {
        title: `Licitación Compras: ${draft.title}`,
        category: 'INSUMOS Y LIMPIEZA',
        deliveryZone: company.fiscalAddress || 'Venezuela',
        requiredDate: todayIso(),
        notes: `Licitación abierta desde Cotizador ${draft.quoteCode}. ${draft.observation || ''}`,
        sourceModule: 'COMPRAS',
        items: draft.items.map((it) => ({
          sku: it.sku,
          description: it.description,
          uom: it.uom,
          quantity: it.quantity,
        })),
      });
      onNotify(`Licitación ${rfqCode} publicada en Kálpe Market B2B.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error publicando licitación en Market', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleAnalyzeReqWithAi = async (req: PurchaseRequest) => {
    if (!company) return;
    setAiReqBusy(true);
    setAiReqDecision(null);
    try {
      const res = await analyzePurchaseRequestWithAi({
        company,
        request: req,
        suppliers: snapshot.suppliers,
        products: companyProducts,
        bcvRate,
      });
      setAiReqDecision(res);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error ejecutando análisis IA', 'error');
    } finally {
      setAiReqBusy(false);
    }
  };

  const addProductToOc = (p: Product) => {
    setOcItems((prev) => [
      ...prev,
      { productId: p.id, sku: p.sku, description: p.description, uom: p.uom, quantity: 1, unitCostUsd: p.averageCostUsd, ivaPercent: p.ivaPercent },
    ]);
  };

  const openEditOc = (req: PurchaseRequest) => {
    setEditOcTarget(req);
    setOcTitle(req.title);
    setOcSupplierId(req.supplierId || '');
    setOcUrgency(req.urgency);
    setOcJust(req.justification || '');
    setOcItems(req.items.map((x) => ({ ...x })));
    setCreateOpen(true);
  };

  const openPayOc = (req: PurchaseRequest) => {
    setPayOcTarget(req);
    setPayMethod(req.paymentMethod || 'TRANSFERENCIA');
    setPayBank(req.paymentBank || '');
    setPayRef(req.paymentReference || '');
    setPayDate(req.paymentDate || todayIso());
    setPayAmt(String(req.paidAmountUsd ?? req.totalUsd));
    setPayRefundUsd(String(req.refundUsd ?? 0));
    setPayRefundRef(req.refundRef || '');
    setPayRefundReason(req.refundReason || '');
  };

  const findMatchingMarketVendor = (req: PurchaseRequest): MarketVendor | undefined => {
    const localSup = snapshot.suppliers.find((s) => s.id === req.supplierId);
    const connectedIds = new Set(snapshot.marketConnections.map((c) => c.vendorId));
    return snapshot.marketVendors.find(
      (v) =>
        v.active &&
        (connectedIds.has(v.id) || v.id === req.supplierId) &&
        (v.id === req.supplierId ||
          (localSup?.rif && v.rif && localSup.rif.toUpperCase() === v.rif.toUpperCase()) ||
          v.companyName.toLowerCase() === req.supplierName.toLowerCase())
    );
  };

  const handleSendOcToMarket = async (req: PurchaseRequest, vendor: MarketVendor) => {
    if (!company || !wsId) return;
    setBusy(true);
    try {
      const orderCode = await sendPurchaseRequestToMarket(db, wsId, user, role, company, req, vendor);
      onNotify(`OC ${req.requestCode} enviada a Kálpe Market B2B (${orderCode}) para ${vendor.companyName}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error enviando OC a Market', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitPayOc = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!payOcTarget || !wsId) return;
    setBusy(true);
    try {
      await updatePurchaseRequestPaymentRefund(db, wsId, user, role, payOcTarget, {
        paymentMethod: payMethod,
        paymentBank: payBank,
        paymentReference: payRef,
        paymentDate: payDate,
        paidAmountUsd: parseFloat(payAmt) || 0,
        refundUsd: parseFloat(payRefundUsd) || 0,
        refundRef: payRefundRef,
        refundReason: payRefundReason,
      });
      onNotify(`Pago y reintegro registrados en ${payOcTarget.requestCode}.`);
      setPayOcTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando pago/reintegro', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitQuickSupplierPrice = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !qpSupId || !qpSku.trim()) return;
    const sup = snapshot.suppliers.find((s) => s.id === qpSupId);
    if (!sup) return;
    setBusy(true);
    try {
      const unitPrice = parseFloat(qpPrice) || 0;
      await createOrUpdateSupplierPrice(db, wsId, user, {
        productSku: qpSku.trim().toUpperCase(),
        productDescription: qpDesc.trim() || qpSku.trim().toUpperCase(),
        supplierId: sup.id,
        supplierName: sup.name,
        unitPriceUsd: unitPrice,
        includesIva: qpIva,
        presentation: qpPres || 'UND',
        notes: 'Registrado desde Cotizador de Compras',
      });
      onNotify(`Tarifa ${qpSku.toUpperCase()} (${sup.name}) guardada en lista de precios.`);
      setQuickPriceOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando tarifa proveedor', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitOc = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId || ocItems.length === 0) return;
    const sup = snapshot.suppliers.find((s) => s.id === ocSupplierId);
    setBusy(true);
    try {
      if (editOcTarget) {
        await updatePurchaseRequestGerencia(db, wsId, user, role, company, editOcTarget, {
          title: ocTitle,
          supplierId: sup?.id || editOcTarget.supplierId || '',
          supplierName: sup?.name || editOcTarget.supplierName || 'Por definir',
          urgency: ocUrgency,
          justification: ocJust,
          items: ocItems,
        });
        onNotify(`OC ${editOcTarget.requestCode} actualizada por Gerencia.`);
        setEditOcTarget(null);
      } else {
        const code = await createPurchaseRequest(db, wsId, user, role, company, {
          title: ocTitle,
          supplierId: sup?.id || '',
          supplierName: sup?.name || 'Por definir',
          urgency: ocUrgency,
          justification: ocJust,
          items: ocItems,
        });
        onNotify(`Solicitud ${code} creada.`);
      }
      setCreateOpen(false);
      setOcTitle('');
      setOcJust('');
      setOcItems([]);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando OC', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleDecide = async (req: PurchaseRequest, decision: 'APROBADA' | 'RECHAZADA') => {
    if (!wsId) return;
    setBusy(true);
    try {
      await decidePurchaseRequest(db, wsId, user, role, req, decision, decision === 'APROBADA' ? 'Aprobada desde escritorio' : 'Rechazada por Gerencia');
      onNotify(`OC ${req.requestCode} marcada como ${decision}.`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error actualizando OC'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleReceive = async (req: PurchaseRequest) => {
    if (!wsId) return;
    if (!roleCaps.canReceivePurchases) {
      onNotify('Solo Propietario, Gerencia, Almacén o Administración pueden recibir mercancía al Kardex.', 'error');
      return;
    }
    setBusy(true);
    try {
      await receivePurchaseRequest(db, wsId, user, role, req, companyProducts);
      onNotify(`OC ${req.requestCode} recibida e ingresada a Kardex.`);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error recibiendo OC'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const routeMapPoints: MapMarkerPoint[] = useMemo(() => {
    return comparativeSummary
      .filter((g) => g.sup && (Math.abs(g.sup.latitude || 0) > 0.0001 || Math.abs(g.sup.longitude || 0) > 0.0001))
      .map((g, idx) => ({
        id: g.supId,
        label: g.supName,
        subLabel: `${g.lines} ítem(s) · ${formatUsd(g.totalLanded)} · ${g.mode}`,
        lat: g.sup!.latitude ?? 0,
        lng: g.sup!.longitude ?? 0,
        tone: g.freeDelivery ? 'done' : 'active',
        orderNumber: idx + 1,
      }));
  }, [comparativeSummary]);

  const pendingCount = companyRequests.filter((r) => r.status === 'PENDIENTE').length;
  const approvedCount = companyRequests.filter((r) => r.status === 'APROBADA').length;
  const draftsPending = companyDrafts.filter((d) => d.status === 'EN_PROCESO' || d.status === 'POR_APROBACION').length;
  const totalCommitted = companyRequests.filter((r) => r.status !== 'RECHAZADA').reduce((s, r) => s + r.totalUsd, 0);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Compras y Cotizador Inteligente"
        subtitle={`Órdenes de compra con análisis IA gerencial y cotizador comparativo multi-proveedor para ${company?.name || ''}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
            >
              <Download className="h-3.5 w-3.5" /> Exportar Excel / PDF
            </button>
            <button
              type="button"
              onClick={() => openDraftModal()}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <FileSpreadsheet className="h-3.5 w-3.5" /> Nuevo Borrador Cotización
            </button>
            <button
              type="button"
              data-tour-id="purchases_add_fab"
              onClick={() => { setEditOcTarget(null); setOcTitle(''); setOcJust(''); setOcSupplierId(''); setOcUrgency('MEDIA'); setOcItems([]); setCreateOpen(true); }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nueva OC
            </button>
          </div>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="OC Pendientes" value={String(pendingCount)} tone={pendingCount > 0 ? 'amber' : 'emerald'} />
        <StatTile label="OC por Recibir" value={String(approvedCount)} tone="primary" />
        <StatTile label="Cotizaciones Activas" value={String(draftsPending)} tone="amber" />
        <StatTile label="Monto Comprometido" value={formatUsd(totalCommitted)} />
      </div>

      <div data-tour-id="purchases_tabs_bar" className="flex flex-wrap items-center justify-between gap-2">
        <TabPills
          active={tab}
          onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
          tabs={[
            { id: 'requests', label: 'Órdenes de Compra (OC)', count: companyRequests.length },
            { id: 'quote_drafts', label: 'Cotizador y Borradores', count: companyDrafts.length },
            {
              id: 'sales_requests',
              label: 'Solicitudes de Ventas',
              count: companySalesQuoteReqs.filter((q) => q.status === 'PENDIENTE_COMPRAS' || q.status === 'EN_COTIZACION').length || companySalesQuoteReqs.length,
            },
          ]}
        />
        <span className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/60 px-3 py-1.5 text-[11px] text-kalpe-inkMuted">
          <Store className="h-3.5 w-3.5 text-kalpe-primary" />
          Listas de precios gestionadas en <strong>Catálogos → Proveedores</strong> ({snapshot.supplierPrices.length} tarifas activas)
        </span>
      </div>

      <div data-tour-id="purchases_search_input">
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar código, título, proveedor, solicitante...">
          {tab === 'requests' ? (
            <>
              <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Estado: Todos</option><option value="PENDIENTE">Pendiente</option><option value="APROBADA">Aprobada</option><option value="RECIBIDA">Recibida</option><option value="RECHAZADA">Rechazada</option>
              </select>
              <select value={urgencyFilter} onChange={(e) => setUrgencyFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Urgencia: Todas</option><option value="CRITICA">Crítica</option><option value="ALTA">Alta</option><option value="MEDIA">Media</option><option value="BAJA">Baja</option>
              </select>
            </>
          ) : (
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              {DRAFT_STATUS_FILTERS.map((st) => (
                <option key={st} value={st}>{st === 'TODOS' ? 'Estado: Todos' : st.replace('_', ' ')}</option>
              ))}
            </select>
          )}
        </SearchFilterBar>
      </div>

      {/* TAB 1: OC REQUESTS */}
      {tab === 'requests' && (
        filteredRequests.length === 0 ? <EmptyState title="Sin órdenes de compra" subtitle="Crea una OC manual o genera una desde Cotizador / MRP." /> : (
          <div className="space-y-2.5">
            {filteredRequests.map((r) => {
              const matchedVendor = r.status === 'APROBADA' && !r.marketOrderId ? findMatchingMarketVendor(r) : undefined;
              return (
              <div key={r.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 lg:flex-row lg:items-center">
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-kalpe-primary">{r.requestCode}</span>
                    <StatusBadge label={r.status} tone={r.status === 'APROBADA' || r.status === 'RECIBIDA' ? 'emerald' : r.status === 'RECHAZADA' ? 'crimson' : 'amber'} />
                    <StatusBadge label={r.urgency} tone={r.urgency === 'CRITICA' ? 'crimson' : r.urgency === 'ALTA' ? 'amber' : 'neutral'} />
                    {r.paidAmountUsd ? <StatusBadge label={`Pagado ${formatUsd(r.paidAmountUsd)}`} tone="emerald" /> : null}
                    {r.refundUsd ? <StatusBadge label={`Reintegro -${formatUsd(r.refundUsd)}`} tone="amber" /> : null}
                    {r.marketOrderId ? <StatusBadge label="En Market B2B" tone="primary" /> : null}
                  </div>
                  <div className="truncate text-sm font-bold">{r.title}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Proveedor: <strong>{r.supplierName}</strong> · Solicita: {r.requesterName} · {r.items.length} ítem(s)
                    {r.paymentReference ? ` · Ref Pago: ${r.paymentReference}` : ''}
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="mr-2 text-right font-mono">
                    <div className="text-sm font-bold">{formatUsd(r.totalUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">IVA {formatUsd(r.ivaUsd)}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setDetailReq(r);
                      setAiReqDecision(null);
                    }}
                    className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                    title="Ver detalle y análisis IA"
                  >
                    <Eye className="h-3.5 w-3.5" /> Detalle / IA
                  </button>
                  {(r.status === 'PENDIENTE' || r.status === 'APROBADA') && roleCaps.canApprovePurchases && (
                    <button
                      type="button"
                      onClick={() => openEditOc(r)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                      title="Editar OC (Gerencia)"
                    >
                      <Edit3 className="h-3.5 w-3.5" /> Editar
                    </button>
                  )}
                  {r.status !== 'RECHAZADA' && roleCaps.canPayPurchaseOrders && (
                    <button
                      type="button"
                      onClick={() => openPayOc(r)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-emerald/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-emerald"
                      title="Registrar Pago o Reintegro"
                    >
                      <CreditCard className="h-3.5 w-3.5" /> Pago / Reintegro
                    </button>
                  )}
                  {matchedVendor && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleSendOcToMarket(r, matchedVendor)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-teal/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-teal"
                      title={`Enviar directamente a ${matchedVendor.companyName} en Kálpe Market`}
                    >
                      <Globe2 className="h-3.5 w-3.5" /> Enviar a Market
                    </button>
                  )}
                  <button type="button" onClick={() => printPurchaseOrderDocument(r, company, bcvRate, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-2" title="Imprimir OC"><Printer className="h-3.5 w-3.5" /></button>
                  {r.status === 'PENDIENTE' && roleCaps.canApprovePurchases && (
                    <>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'APROBADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Aprobar</button>
                      <button type="button" disabled={busy} onClick={() => void handleDecide(r, 'RECHAZADA')} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 text-[11px] font-bold text-white"><XCircle className="h-3.5 w-3.5" /> Rechazar</button>
                    </>
                  )}
                  {r.status === 'APROBADA' && roleCaps.canReceivePurchases && (
                    <button type="button" disabled={busy} onClick={() => void handleReceive(r)} className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk"><PackageCheck className="h-3.5 w-3.5" /> Recibir Stock</button>
                  )}
                  {roleCaps.canDeletePurchaseRequest(r.status) && (
                    <button type="button" onClick={() => setDeleteTarget(r)} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                  )}
                </div>
              </div>
            );})}
          </div>
        )
      )}

      {/* TAB 2: QUOTE DRAFTS */}
      {tab === 'quote_drafts' && (
        filteredDrafts.length === 0 ? (
          <EmptyState title="Sin borradores de cotización" subtitle="Crea un borrador para comparar todos los SKUs por proveedor, IVA, Delivery Gratis y cercanía antes de emitir OCs." />
        ) : (
          <div className="space-y-2.5">
            {filteredDrafts.map((d) => (
              <div key={d.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
                <div className="flex flex-col justify-between gap-3 lg:flex-row lg:items-center">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-bold text-kalpe-primary">{d.quoteCode}</span>
                      <StatusBadge
                        label={d.status}
                        tone={d.status === 'APROBADA' ? 'emerald' : d.status === 'POR_APROBACION' ? 'amber' : d.status === 'RECHAZADA' || d.status === 'CANCELADA' ? 'crimson' : 'primary'}
                      />
                      <StatusBadge label={d.batchMode} tone="neutral" />
                    </div>
                    <div className="text-sm font-bold">{d.title}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      {d.items.length} línea(s) · {d.requesterName} {d.linkedPurchaseCodes?.length ? `· OCs: ${d.linkedPurchaseCodes.join(', ')}` : ''}
                    </div>
                    {d.rejectionReason && <div className="text-[11px] text-kalpe-crimson">Motivo rechazo: {d.rejectionReason}</div>}
                    {d.cancelReason && <div className="text-[11px] text-kalpe-crimson">Cancelada: {d.cancelReason}</div>}
                  </div>
                  <div className="text-right font-mono">
                    <div className="text-sm font-bold text-kalpe-emerald">{formatUsd(d.totalUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">Sub {formatUsd(d.subtotalUsd)} · IVA {formatUsd(d.ivaUsd)}</div>
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-1.5 border-t border-kalpe-border/70 pt-2.5 text-[11px]">
                  <button type="button" onClick={() => printQuoteDraftDocument(d, company, bcvRate, snapshot.noteTemplates)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold"><Printer className="h-3.5 w-3.5" /> PDF</button>
                  <button type="button" onClick={() => openDraftModal(d)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold"><Edit3 className="h-3.5 w-3.5" /> Editar</button>

                  {(d.status === 'EN_PROCESO' || d.status === 'POR_APROBACION') && getRoleCapabilities(snapshot.workspace, user.uid, role).canApprovePurchases && (
                    <>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void updateQuoteDraftStatus(db, wsId, user, role, d, 'APROBADA', 'Aprobada por Gerencia').then(() => onNotify(`${d.quoteCode} aprobada.`)).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                        className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Aprobar
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => { setRejectDraftTarget(d); setRejectDraftReason(''); }}
                        className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-2.5 py-1.5 font-bold text-white"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Rechazar
                      </button>
                    </>
                  )}

                  {d.status !== 'CANCELADA' && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void convertDraftToOcs(d)}
                      className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 font-bold text-kalpe-primaryInk"
                    >
                      <Send className="h-3.5 w-3.5" /> Convertir a OC(s)
                    </button>
                  )}

                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void sendDraftToSales(d)}
                    className="flex items-center gap-1 rounded-lg border border-kalpe-teal/60 px-2.5 py-1.5 font-bold text-kalpe-teal"
                  >
                    <Sparkles className="h-3.5 w-3.5" /> Enviar a Ventas
                  </button>

                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void tenderDraftInMarket(d)}
                    className="flex items-center gap-1 rounded-lg border border-kalpe-amber/60 px-2.5 py-1.5 font-bold text-kalpe-amber"
                  >
                    <Globe2 className="h-3.5 w-3.5" /> Licitar en Market
                  </button>

                  {d.status !== 'CANCELADA' && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void updateQuoteDraftStatus(db, wsId, user, role, d, 'CANCELADA', 'Cancelada desde Compras').then(() => onNotify(`${d.quoteCode} cancelada.`)).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold text-kalpe-inkMuted"
                    >
                      <Ban className="h-3.5 w-3.5" /> Cancelar
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={() => setDeleteDraftTarget(d)}
                    className="ml-auto rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                    title="Eliminar cotización"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* TAB 3: SOLICITUDES DE COTIZACION DESDE VENTAS (ITEMS NO CODIFICADOS) */}
      {tab === 'sales_requests' && (
        companySalesQuoteReqs.length === 0 ? (
          <EmptyState
            title="Sin solicitudes de cotización desde Ventas"
            subtitle="Cuando Ventas agregue ítems no codificados a una propuesta y solicite cotización, aparecerán aquí para buscar proveedores y devolver precios de compra (sin alterar el catálogo maestro ni sugerir precios de venta)."
          />
        ) : (
          <div className="space-y-2.5">
            {companySalesQuoteReqs
              .filter((sq) => {
                const q = normalizeSearch(search);
                return !q || normalizeSearch(`${sq.requestCode} ${sq.clientName} ${sq.salesProposalCode || ''} ${sq.requestedByName}`).includes(q);
              })
              .map((sq) => (
                <div key={sq.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex flex-col justify-between gap-3 lg:flex-row lg:items-center">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono font-bold text-kalpe-primary">{sq.requestCode}</span>
                        <StatusBadge
                          label={sq.status.replace(/_/g, ' ')}
                          tone={
                            sq.status === 'COTIZADO_PARA_VENTAS' || sq.status === 'APLICADO_EN_VENTAS'
                              ? 'emerald'
                              : sq.status === 'CANCELADA'
                              ? 'crimson'
                              : 'amber'
                          }
                        />
                        {sq.salesProposalCode && <StatusBadge label={`Propuesta ${sq.salesProposalCode}`} tone="primary" />}
                      </div>
                      <div className="text-sm font-bold">{sq.clientName}</div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Solicitado por: <strong>{sq.requestedByName}</strong> · {(sq.items || []).length} ítem(s) por cotizar (sin codificar en almacén)
                      </div>
                      {sq.notes && <div className="text-[11px] text-kalpe-inkMuted">Nota Ventas: {sq.notes}</div>}
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={() => openSalesReqModal(sq)}
                        className="flex items-center gap-1 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
                      >
                        <Tag className="h-3.5 w-3.5" /> Cotizar Proveedores
                      </button>
                      {roleCaps.isAdminOrGerencia && (
                        <button
                          type="button"
                          onClick={() => setDeleteSalesReqTarget(sq)}
                          className="rounded-xl border border-kalpe-crimson/40 p-2 text-kalpe-crimson"
                          title="Eliminar solicitud"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                  <div className="mt-3 grid gap-2 sm:grid-cols-2">
                    {(sq.items || []).map((it, idx) => (
                      <div key={it.tempId || idx} className="rounded-xl border border-kalpe-border/70 bg-kalpe-surfaceAlt/40 p-2.5">
                        <div className="font-bold">{it.description} <span className="font-mono text-kalpe-primary">({formatQty(it.quantity)} {it.uom})</span></div>
                        {it.specs && <div className="text-[11px] text-kalpe-inkMuted">Espec.: {it.specs}</div>}
                        <div className="mt-1 text-[10px] font-semibold text-kalpe-emerald">
                          {(it.offers || []).length > 0
                            ? `${it.offers.length} oferta(s) de proveedor registradas — Mejor costo: ${formatUsd(Math.min(...it.offers.map((o) => o.unitCostUsd || 0)))}`
                            : 'Pendiente de cotizar con proveedores'}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              ))}
          </div>
        )
      )}

      {/* Quote Draft Builder Modal (1:1 APK Cotizador) */}
      <ModalDialog open={draftModal} title={editDraft ? `Cotizador — ${editDraft.quoteCode}` : 'Cotizador Comparativo Multi-Proveedor'} size="xl" onClose={() => setDraftModal(false)}>
        <div className="space-y-4 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Título cotización *"><input value={dTitle} onChange={(e) => setDTitle(e.target.value)} className={inputCls} /></Field>
            <Field label="Modalidad lote">
              <select value={dMode} onChange={(e) => setDMode(e.target.value)} className={inputCls}>
                <option value="PUNTUAL">Compra Puntual</option><option value="MENSUAL">Reposición Mensual</option><option value="URGENTE">Urgente</option>
              </select>
            </Field>
            <Field label="Peso Cercanía (0 - 1)"><input type="number" step="0.1" min="0" max="1" value={dProxWeight} onChange={(e) => setDProxWeight(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-2.5">
            <label className="flex items-center gap-2 font-semibold">
              <input type="checkbox" checked={dRespectMin} onChange={(e) => setDRespectMin(e.target.checked)} />
              Respetar pedido mínimo / Delivery Gratis por proveedor
            </label>
            <div className="flex flex-wrap gap-1.5">
              <button type="button" onClick={fillLowStockToDraft} className="rounded-lg border border-kalpe-amber/60 bg-kalpe-amber-soft px-2.5 py-1 font-bold text-kalpe-amber">
                Stock Bajo Real
              </button>
              <button type="button" onClick={optimizePricesInDraft} className="rounded-lg border border-kalpe-primary/60 bg-kalpe-primary-soft px-2.5 py-1 font-bold text-kalpe-primary">
                Optimizar Precios
              </button>
              <button type="button" onClick={consolidateSingleSupplierInDraft} className="rounded-lg border border-kalpe-teal/60 px-2.5 py-1 font-bold text-kalpe-teal">
                Proveedor Único
              </button>
              <button
                type="button"
                onClick={() => {
                  const firstItem = dItems[0];
                  setQpSku(firstItem?.sku || '');
                  setQpDesc(firstItem?.description || '');
                  setQpSupId(snapshot.suppliers[0]?.id || '');
                  setQpPrice('');
                  setQpIva(false);
                  setQpPres(firstItem?.uom || 'UND');
                  setQuickPriceOpen(true);
                }}
                className="flex items-center gap-1 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 font-bold hover:border-kalpe-primary"
              >
                <Tag className="h-3.5 w-3.5" /> + Precio Proveedor
              </button>
              <button
                type="button"
                disabled={comparativeSummary.length === 0}
                onClick={() => setRoutePlannerOpen(true)}
                className="flex items-center gap-1 rounded-lg border border-kalpe-emerald/60 px-2.5 py-1 font-bold text-kalpe-emerald disabled:opacity-50"
              >
                <Route className="h-3.5 w-3.5" /> Ruta de Compra
              </button>
              <button
                type="button"
                disabled={aiDraftBusy || dItems.length === 0}
                onClick={() => void runDraftAiOptimization()}
                className="flex items-center gap-1 rounded-lg bg-gradient-to-r from-kalpe-primary to-kalpe-teal px-3 py-1 font-bold text-white disabled:opacity-50"
              >
                <Brain className="h-3.5 w-3.5" /> {aiDraftBusy ? 'Analizando...' : 'Optimizador IA'}
              </button>
            </div>
          </div>

          {aiDraftResult && (
            <div className="space-y-2 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft/20 p-3">
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 font-extrabold text-kalpe-primary">
                  <Brain className="h-4 w-4" /> Recomendación del Director de Compras IA
                </span>
                <StatusBadge label={`Ahorro est.: ${formatUsd(aiDraftResult.estimatedSavingsUsd)}`} tone="emerald" />
              </div>
              <p className="text-[11px] leading-relaxed">{aiDraftResult.executiveSummary}</p>
              {aiDraftResult.consolidationTips.length > 0 && (
                <div className="text-[11px]">
                  <strong>Consolidación:</strong>
                  <ul className="list-disc pl-4">
                    {aiDraftResult.consolidationTips.map((tip, i) => <li key={i}>{tip}</li>)}
                  </ul>
                </div>
              )}
              {aiDraftResult.logisticsWarnings.length > 0 && (
                <div className="text-[11px] text-kalpe-amber">
                  <strong>Alertas logísticas:</strong> {aiDraftResult.logisticsWarnings.join(' · ')}
                </div>
              )}
            </div>
          )}

          <div className="grid gap-4 lg:grid-cols-3">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="flex items-center justify-between font-bold">
                <span>Todos los Ítems ({allQuotableProducts.length})</span>
              </div>
              <input value={dSkuSearch} onChange={(e) => setDSkuSearch(e.target.value)} placeholder="Buscar SKU o descripción..." className={inputCls} />
              <div className="max-h-72 space-y-1 overflow-y-auto">
                {allQuotableProducts
                  .filter((p) => !dSkuSearch || normalizeSearch(`${p.sku} ${p.description} ${p.category}`).includes(normalizeSearch(dSkuSearch)))
                  .map((p) => {
                    const best = offerCandidatesForSku(p.sku)[0];
                    return (
                      <button
                        key={p.id}
                        type="button"
                        onClick={() => addProductToDraft(p)}
                        className="flex w-full items-center justify-between gap-2 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-left hover:border-kalpe-primary"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="truncate font-semibold">{p.sku} — {p.description}</div>
                          <div className="text-[10px] text-kalpe-inkMuted">
                            Stock: {p.currentStock} · {best ? `Mejor: ${formatUsd(best.baseUnit)} (${best.sp.supplierName})` : `Base: ${formatUsd(p.averageCostUsd)}`}
                          </div>
                        </div>
                        <span className="font-bold text-kalpe-primary">+</span>
                      </button>
                    );
                  })}
              </div>
            </div>

            <div className="space-y-2 rounded-xl border border-kalpe-border p-3 lg:col-span-2">
              <div className="flex items-center justify-between font-bold">
                <span>Líneas en cotización ({dItems.length})</span>
                <span className="font-mono text-kalpe-emerald">Total Est: {formatUsd(computeDraftTotals(dItems).totalUsd)}</span>
              </div>
              <div className="max-h-72 space-y-2 overflow-y-auto">
                {dItems.length === 0 ? (
                  <div className="py-10 text-center text-kalpe-inkMuted">Selecciona productos a la izquierda o pulsa "Stock Bajo Real".</div>
                ) : dItems.map((it, idx) => {
                  const offers = offerCandidatesForSku(it.sku);
                  return (
                    <div key={`${it.sku}_${idx}`} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <div className="min-w-0 flex-1 font-semibold">{it.sku} · {it.description}</div>
                        <input
                          type="number"
                          step="0.1"
                          min="0.1"
                          value={it.quantity}
                          onChange={(e) => setDItems((prev) => prev.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x)))}
                          className="w-16 rounded-lg border border-kalpe-border bg-kalpe-bg px-1.5 py-1 text-right font-mono"
                        />
                        <button type="button" onClick={() => setDItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                      <div className="mt-1.5 flex flex-wrap items-center gap-2">
                        <select
                          value={it.selectedSupplierId}
                          onChange={(e) => {
                            const selSup = snapshot.suppliers.find((s) => s.id === e.target.value);
                            const matchOffer = offers.find((o) => o.sp.supplierId === e.target.value);
                            setDItems((prev) =>
                              prev.map((x, i) =>
                                i === idx
                                  ? {
                                      ...x,
                                      selectedSupplierId: e.target.value,
                                      selectedSupplierName: selSup?.name || 'Por definir',
                                      unitBasePriceUsd: matchOffer ? matchOffer.baseUnit : x.unitBasePriceUsd,
                                      manualSelection: true,
                                    }
                                  : x
                              )
                            );
                          }}
                          className="flex-1 rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-[11px]"
                        >
                          <option value="">-- Proveedor recomendado / manual --</option>
                          {offers.map((o, oi) => (
                            <option key={o.sp.id} value={o.sp.supplierId}>
                              {oi === 0 ? '★ MEJOR · ' : ''}{o.sp.supplierName} — {formatUsd(o.netUnit)} c/IVA ({o.sup?.distanceKm || 0}km)
                            </option>
                          ))}
                          {snapshot.suppliers.map((s) => (
                            <option key={s.id} value={s.id}>{s.name}</option>
                          ))}
                        </select>
                        <input
                          type="number"
                          step="0.01"
                          value={it.unitBasePriceUsd}
                          onChange={(e) => setDItems((prev) => prev.map((x, i) => (i === idx ? { ...x, unitBasePriceUsd: parseFloat(e.target.value) || 0 } : x)))}
                          className="w-20 rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-right font-mono"
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>

          {/* Cuadro Comparativo Gerencial */}
          {comparativeSummary.length > 0 && (
            <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/30 p-3">
              <div className="flex items-center gap-1.5 font-extrabold">
                <Truck className="h-4 w-4 text-kalpe-primary" /> Cuadro Comparativo Gerencial y Logística por Proveedor
              </div>
              <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
                {comparativeSummary.map((grp) => {
                  const pct = grp.minOrder > 0 ? Math.min(100, Math.round((grp.subtotal / grp.minOrder) * 100)) : 100;
                  return (
                    <div key={grp.supId} className="rounded-xl border border-kalpe-border bg-kalpe-surface p-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="truncate font-bold">{grp.supName}</span>
                        <span className="font-mono text-[10px] text-kalpe-inkMuted">{grp.lines} ítem(s)</span>
                      </div>
                      <div className="mt-1 flex justify-between font-mono text-[11px]">
                        <span>Sub: {formatUsd(grp.subtotal)}</span>
                        <span>Total Landed: <strong>{formatUsd(grp.totalLanded)}</strong></span>
                      </div>
                      {grp.mode === 'DELIVERY_GRATIS' && grp.minOrder > 0 ? (
                        <div className="mt-1.5 space-y-1">
                          <div className="h-1.5 w-full overflow-hidden rounded-full bg-kalpe-border">
                            <div className={`h-full ${grp.freeDelivery ? 'bg-kalpe-emerald' : 'bg-kalpe-amber'}`} style={{ width: `${pct}%` }} />
                          </div>
                          <div className={`text-[10px] font-bold ${grp.freeDelivery ? 'text-kalpe-emerald' : 'text-kalpe-amber'}`}>
                            {grp.freeDelivery ? '✓ DELIVERY GRATIS ALCANZADO' : `Faltan ${formatUsd(grp.missingForFree)} para Delivery Gratis (Mín ${formatUsd(grp.minOrder)})`}
                          </div>
                        </div>
                      ) : grp.freight > 0 ? (
                        <div className="mt-1 text-[10px] text-kalpe-amber">Flete fijo: {formatUsd(grp.freight)} · {grp.sup?.distanceKm || 0} km</div>
                      ) : (
                        <div className="mt-1 text-[10px] text-kalpe-inkMuted">{grp.mode} · {grp.sup?.distanceKm || 0} km</div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          <Field label="Observaciones"><input value={dObs} onChange={(e) => setDObs(e.target.value)} className={inputCls} /></Field>
          <div className="flex flex-wrap justify-end gap-2">
            <button type="button" onClick={() => setDraftModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
            <button type="button" disabled={busy} onClick={() => void handleSaveDraft('EN_PROCESO')} className="rounded-xl border border-kalpe-primary px-4 py-2 font-bold text-kalpe-primary">Guardar Borrador</button>
            <button type="button" disabled={busy} onClick={() => void handleSaveDraft('POR_APROBACION')} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Enviar a Aprobación Gerencial</button>
          </div>
        </div>
      </ModalDialog>

      {/* Detail OC Modal + Análisis IA Gerencial */}
      <ModalDialog open={Boolean(detailReq)} title={`Detalle ${detailReq?.requestCode || ''}`} subtitle={detailReq?.title} size="lg" onClose={() => setDetailReq(null)}>
        {detailReq && (
          <div className="space-y-3 text-xs">
            <div className="grid gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3 sm:grid-cols-3">
              <div><span className="text-kalpe-inkMuted">Proveedor:</span> <strong>{detailReq.supplierName}</strong></div>
              <div><span className="text-kalpe-inkMuted">Urgencia:</span> <strong>{detailReq.urgency}</strong></div>
              <div><span className="text-kalpe-inkMuted">Estado:</span> <StatusBadge label={detailReq.status} tone="primary" /></div>
              <div className="sm:col-span-3"><span className="text-kalpe-inkMuted">Justificación:</span> {detailReq.justification || '—'}</div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2">
              <button
                type="button"
                disabled={aiReqBusy}
                onClick={() => void handleAnalyzeReqWithAi(detailReq)}
                className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-kalpe-primary to-kalpe-teal px-3.5 py-2 font-bold text-white disabled:opacity-50"
              >
                <Brain className="h-4 w-4" /> {aiReqBusy ? 'Evaluando con Gemini IA...' : 'Análisis IA Gerencial'}
              </button>
              <button type="button" onClick={() => printPurchaseOrderDocument(detailReq, company, bcvRate, snapshot.noteTemplates)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 font-bold">
                <Printer className="h-3.5 w-3.5" /> Imprimir OC
              </button>
            </div>

            {aiReqDecision && (
              <div className="space-y-2 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft/20 p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-extrabold text-kalpe-primary">Dictamen IA ({aiReqDecision.decisionScore}/100)</span>
                  <div className="flex gap-1.5">
                    <StatusBadge
                      label={aiReqDecision.recommendedAction}
                      tone={aiReqDecision.recommendedAction === 'APROBAR' ? 'emerald' : aiReqDecision.recommendedAction === 'RECHAZAR' ? 'crimson' : 'amber'}
                    />
                    {aiReqDecision.recommendedSupplierName && <StatusBadge label={`Prov: ${aiReqDecision.recommendedSupplierName}`} tone="primary" />}
                  </div>
                </div>
                <p className="text-[11px] leading-relaxed">{aiReqDecision.executiveSummary}</p>
                {aiReqDecision.logisticsNotes && <div className="text-[11px] text-kalpe-inkMuted"><strong>Logística:</strong> {aiReqDecision.logisticsNotes}</div>}
                {aiReqDecision.riskAlerts.length > 0 && (
                  <div className="flex items-start gap-1.5 rounded-lg bg-kalpe-amber-soft px-2.5 py-1.5 text-[11px] text-kalpe-amber">
                    <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                    <span>{aiReqDecision.riskAlerts.join(' · ')}</span>
                  </div>
                )}
              </div>
            )}

            <div className="overflow-x-auto rounded-xl border border-kalpe-border">
              <table className="w-full text-left text-xs">
                <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr><th className="px-3 py-2">SKU</th><th className="px-3 py-2">Descripción</th><th className="px-3 py-2 text-right">Cant.</th><th className="px-3 py-2 text-right">Costo</th><th className="px-3 py-2 text-right">Total</th></tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {detailReq.items.map((it, idx) => (
                    <tr key={`${it.sku}_${idx}`}>
                      <td className="px-3 py-2 font-mono">{it.sku}</td>
                      <td className="px-3 py-2">{it.description}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatQty(it.quantity)} {it.uom}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatUsd(it.unitCostUsd)}</td>
                      <td className="px-3 py-2 text-right font-mono font-bold">{formatUsd(it.quantity * it.unitCostUsd)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex justify-end gap-4 font-mono">
              <span>Sub: {formatUsd(detailReq.subtotalUsd)}</span>
              <span>IVA: {formatUsd(detailReq.ivaUsd)}</span>
              <span>Ret: -{formatUsd(detailReq.withholdingUsd)}</span>
              <span className="font-bold text-kalpe-primary">Neto: {formatUsd(detailReq.totalUsd)}</span>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Create / Edit OC Modal */}
      <ModalDialog open={createOpen} title={editOcTarget ? `Editar OC (Gerencia) — ${editOcTarget.requestCode}` : 'Nueva Solicitud / Orden de Compra'} size="xl" onClose={() => { setCreateOpen(false); setEditOcTarget(null); }}>
        <form onSubmit={submitOc} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Título de la compra *"><input required value={ocTitle} onChange={(e) => setOcTitle(e.target.value)} className={inputCls} /></Field>
            <Field label="Proveedor">
              <select value={ocSupplierId} onChange={(e) => setOcSupplierId(e.target.value)} className={inputCls}>
                <option value="">-- Por definir --</option>
                {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
            <Field label="Urgencia">
              <select value={ocUrgency} onChange={(e) => setOcUrgency(e.target.value as typeof ocUrgency)} className={inputCls}>
                <option value="BAJA">Baja</option><option value="MEDIA">Media</option><option value="ALTA">Alta</option><option value="CRITICA">Crítica</option>
              </select>
            </Field>
          </div>
          <Field label="Justificación"><input value={ocJust} onChange={(e) => setOcJust(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <input value={pickerSku} onChange={(e) => setPickerSku(e.target.value)} placeholder="Buscar SKU para agregar..." className={inputCls} />
              <div className="max-h-48 space-y-1 overflow-y-auto">
                {allQuotableProducts.filter((p) => !pickerSku || normalizeSearch(`${p.sku} ${p.description}`).includes(normalizeSearch(pickerSku))).slice(0, 35).map((p) => (
                  <button key={p.id} type="button" onClick={() => addProductToOc(p)} className="flex w-full justify-between rounded-lg border border-kalpe-border px-2.5 py-1.5 text-left text-[11px] hover:border-kalpe-primary">
                    <span className="truncate">{p.sku} — {p.description}</span>
                    <span className="font-mono font-bold text-kalpe-primary">+</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="text-xs font-bold">Ítems ({ocItems.length})</div>
              <div className="max-h-48 space-y-2 overflow-y-auto">
                {ocItems.map((it, idx) => (
                  <div key={`${it.sku}_${idx}`} className="flex items-center gap-2 text-xs">
                    <span className="min-w-0 flex-1 truncate">{it.description}</span>
                    <input type="number" step="0.01" value={it.quantity} onChange={(e) => setOcItems((prev) => prev.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x)))} className="w-16 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-1.5 py-1 text-right font-mono text-xs" />
                    <input type="number" step="0.01" value={it.unitCostUsd} onChange={(e) => setOcItems((prev) => prev.map((x, i) => (i === idx ? { ...x, unitCostUsd: parseFloat(e.target.value) || 0 } : x)))} className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-1.5 py-1 text-right font-mono text-xs" />
                    <button type="button" onClick={() => setOcItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                ))}
              </div>
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => { setCreateOpen(false); setEditOcTarget(null); }} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">{busy ? 'Guardando...' : editOcTarget ? 'Guardar Cambios OC' : 'Crear Solicitud OC'}</button>
          </div>
        </form>
      </ModalDialog>

      {/* Pago / Reintegro OC Modal */}
      <ModalDialog open={Boolean(payOcTarget)} title={`Pago y Reintegro — ${payOcTarget?.requestCode || ''}`} size="md" onClose={() => setPayOcTarget(null)}>
        {payOcTarget && (
          <form onSubmit={submitPayOc} className="space-y-3 text-xs">
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-2.5">
              Proveedor: <strong>{payOcTarget.supplierName}</strong> · Total OC: <strong>{formatUsd(payOcTarget.totalUsd)}</strong>
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Método de Pago">
                <select value={payMethod} onChange={(e) => setPayMethod(e.target.value)} className={inputCls}>
                  <option value="TRANSFERENCIA">Transferencia</option>
                  <option value="PAGO_MOVIL">Pago Móvil</option>
                  <option value="ZELLE">Zelle</option>
                  <option value="EFECTIVO_USD">Efectivo USD</option>
                  <option value="EFECTIVO_BS">Efectivo Bs</option>
                </select>
              </Field>
              <Field label="Banco / Plataforma"><input value={payBank} onChange={(e) => setPayBank(e.target.value)} placeholder="Banesco / Mercantil / Zelle" className={inputCls} /></Field>
              <Field label="Referencia Pago"><input value={payRef} onChange={(e) => setPayRef(e.target.value)} className={inputCls} /></Field>
              <Field label="Fecha Pago"><input type="date" value={payDate} onChange={(e) => setPayDate(e.target.value)} className={inputCls} /></Field>
              <Field label="Monto Pagado USD"><input type="number" step="0.01" value={payAmt} onChange={(e) => setPayAmt(e.target.value)} className={inputCls} /></Field>
              <Field label="Reintegro / Devolución USD"><input type="number" step="0.01" value={payRefundUsd} onChange={(e) => setPayRefundUsd(e.target.value)} className={inputCls} /></Field>
              <Field label="Ref. Reintegro"><input value={payRefundRef} onChange={(e) => setPayRefundRef(e.target.value)} className={inputCls} /></Field>
              <Field label="Motivo Reintegro"><input value={payRefundReason} onChange={(e) => setPayRefundReason(e.target.value)} placeholder="Diferencia de precio / faltante" className={inputCls} /></Field>
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setPayOcTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">Guardar Pago / Reintegro</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* Quick Supplier Price Modal inside Quote Builder */}
      <ModalDialog open={quickPriceOpen} title="Registrar Precio de Proveedor Rápido" size="sm" onClose={() => setQuickPriceOpen(false)}>
        <form onSubmit={submitQuickSupplierPrice} className="space-y-3 text-xs">
          <Field label="SKU Producto *">
            <input required value={qpSku} onChange={(e) => { setQpSku(e.target.value); const p = allQuotableProducts.find((x) => x.sku.toUpperCase() === e.target.value.toUpperCase()); if (p) setQpDesc(p.description); }} list="kalpe_quotable_skus" className={inputCls} />
            <datalist id="kalpe_quotable_skus">
              {allQuotableProducts.map((p) => <option key={p.id} value={p.sku}>{p.description}</option>)}
            </datalist>
          </Field>
          <Field label="Descripción"><input value={qpDesc} onChange={(e) => setQpDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Proveedor *">
            <select required value={qpSupId} onChange={(e) => setQpSupId(e.target.value)} className={inputCls}>
              <option value="">-- Seleccionar proveedor --</option>
              {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Precio Unit. USD *"><input required type="number" step="0.0001" min="0.0001" value={qpPrice} onChange={(e) => setQpPrice(e.target.value)} className={inputCls} /></Field>
            <Field label="Presentación"><input value={qpPres} onChange={(e) => setQpPres(e.target.value)} className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2"><input type="checkbox" checked={qpIva} onChange={(e) => setQpIva(e.target.checked)} /> El precio incluye IVA (16%)</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setQuickPriceOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Tarifa</button>
          </div>
        </form>
      </ModalDialog>

      {/* Route Planner Modal for Quote Draft Suppliers */}
      <ModalDialog open={routePlannerOpen} title="Planificador de Ruta de Compra Multi-Proveedor" size="xl" onClose={() => setRoutePlannerOpen(false)}>
        <div className="space-y-3 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
            <div>
              <div className="font-bold">Proveedores en la cotización ({comparativeSummary.length}) · Georreferenciados ({routeMapPoints.length})</div>
              <div className="text-[11px] text-kalpe-inkMuted">Origen: {company?.name || 'Sede'} {company?.latitude ? `(${company.latitude.toFixed(4)}, ${(company.longitude ?? 0).toFixed(4)})` : '(Sin coordenadas sede)'}</div>
            </div>
            {routeMapPoints.length > 0 && (
              <a
                href={buildGoogleMapsDirectionsUrl(
                  company?.latitude || 0,
                  company?.longitude || 0,
                  routeMapPoints.map((pt) => ({ lat: pt.lat, lng: pt.lng, address: pt.label }))
                )}
                target="_blank"
                rel="noreferrer"
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 font-bold text-kalpe-primaryInk"
              >
                <ExternalLink className="h-3.5 w-3.5" /> Abrir Ruta en Google Maps
              </a>
            )}
          </div>
          {routeMapPoints.length > 0 ? (
            <InteractiveRouteWebMap
              originLat={company?.latitude || 0}
              originLng={company?.longitude || 0}
              originLabel={company?.name || 'Almacén'}
              points={routeMapPoints}
              heightClass="h-80"
            />
          ) : (
            <div className="rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft/30 p-4 text-center text-kalpe-amber">
              <MapPin className="mx-auto mb-1 h-5 w-5" />
              Ninguno de los proveedores asignados tiene coordenadas GPS guardadas. Edita el proveedor en Catálogos → Proveedores para fijar su Pin en el mapa.
            </div>
          )}
          <div className="grid gap-2 sm:grid-cols-2">
            {comparativeSummary.map((g, idx) => (
              <div key={g.supId} className="flex items-center justify-between rounded-xl border border-kalpe-border p-2.5">
                <div>
                  <div className="font-bold">{idx + 1}. {g.supName}</div>
                  <div className="text-[10px] text-kalpe-inkMuted">{g.sup?.address || 'Sin dirección'} · {g.mode} · {g.sup?.distanceKm || 0} km</div>
                </div>
                <div className="font-mono font-bold text-kalpe-primary">{formatUsd(g.totalLanded)}</div>
              </div>
            ))}
          </div>
        </div>
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        onClose={() => setExportOpen(false)}
        title={tab === 'requests' ? 'Órdenes de Compra (OC)' : 'Borradores de Cotización'}
        subtitle={`Empresa: ${company?.name || ''}`}
        fileBaseName={tab === 'requests' ? `compras_oc_${company?.shortName || 'kalpe'}` : `cotizaciones_${company?.shortName || 'kalpe'}`}
        company={company}
        headers={
          tab === 'requests'
            ? ['Código', 'Título', 'Proveedor', 'Urgencia', 'Estado', 'Subtotal USD', 'IVA USD', 'Total USD', 'Pagado USD']
            : ['Código', 'Título', 'Modalidad', 'Estado', 'Líneas', 'Subtotal USD', 'IVA USD', 'Total USD']
        }
        rows={
          tab === 'requests'
            ? filteredRequests.map((r) => [r.requestCode, r.title, r.supplierName, r.urgency, r.status, r.subtotalUsd.toFixed(2), r.ivaUsd.toFixed(2), r.totalUsd.toFixed(2), (r.paidAmountUsd || 0).toFixed(2)])
            : filteredDrafts.map((d) => [d.quoteCode, d.title, d.batchMode, d.status, d.items.length, d.subtotalUsd.toFixed(2), d.ivaUsd.toFixed(2), d.totalUsd.toFixed(2)])
        }
        multiSheets={[
          {
            name: 'Ordenes_Compra',
            headers: ['Código', 'Título', 'Proveedor', 'Urgencia', 'Estado', 'Subtotal USD', 'IVA USD', 'Total USD', 'Pagado USD'],
            rows: filteredRequests.map((r) => [r.requestCode, r.title, r.supplierName, r.urgency, r.status, r.subtotalUsd.toFixed(2), r.ivaUsd.toFixed(2), r.totalUsd.toFixed(2), (r.paidAmountUsd || 0).toFixed(2)]),
          },
          {
            name: 'Cotizaciones',
            headers: ['Código', 'Título', 'Modalidad', 'Estado', 'Líneas', 'Subtotal USD', 'IVA USD', 'Total USD'],
            rows: filteredDrafts.map((d) => [d.quoteCode, d.title, d.batchMode, d.status, d.items.length, d.subtotalUsd.toFixed(2), d.ivaUsd.toFixed(2), d.totalUsd.toFixed(2)]),
          },
        ]}
      />

      {/* Reject Quote Draft Reason Modal */}
      <ModalDialog open={Boolean(rejectDraftTarget)} title={`Rechazar ${rejectDraftTarget?.quoteCode || ''}`} size="sm" onClose={() => setRejectDraftTarget(null)}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!rejectDraftTarget) return;
            setBusy(true);
            void updateQuoteDraftStatus(db, wsId, user, role, rejectDraftTarget, 'RECHAZADA', rejectDraftReason)
              .then(() => {
                onNotify(`${rejectDraftTarget.quoteCode} rechazada.`);
                setRejectDraftTarget(null);
              })
              .catch((err) => onNotify(formatFirestoreError(err), 'error'))
              .finally(() => setBusy(false));
          }}
          className="space-y-3"
        >
          <Field label="Motivo del rechazo *">
            <input required value={rejectDraftReason} onChange={(e) => setRejectDraftReason(e.target.value)} className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRejectDraftTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">Rechazar Cotización</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title={`Eliminar ${deleteTarget?.requestCode || ''}`}
        message="Esta acción eliminará la solicitud de compra de forma permanente."
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deletePurchaseRequest(db, wsId, user, role, deleteTarget)
            .then(() => {
              onNotify('OC eliminada.');
              setDeleteTarget(null);
            })
            .catch((err) => onNotify(err.message, 'error'))
            .finally(() => setBusy(false));
        }}
      />

      <ConfirmDialog
        open={Boolean(deleteDraftTarget)}
        title={`Eliminar ${deleteDraftTarget?.quoteCode || ''}`}
        message="Esta acción eliminará el borrador de cotización de forma permanente."
        danger
        busy={busy}
        onCancel={() => setDeleteDraftTarget(null)}
        onConfirm={() => {
          if (!deleteDraftTarget) return;
          setBusy(true);
          void deleteQuoteDraft(db, wsId, user, role, deleteDraftTarget)
            .then(() => {
              onNotify('Cotización eliminada.');
              setDeleteDraftTarget(null);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />

      <ModalDialog
        open={Boolean(activeSalesReq)}
        title={`Cotizar Solicitud de Ventas — ${activeSalesReq?.requestCode || ''}`}
        subtitle={`Cliente: ${activeSalesReq?.clientName || ''} · Registra únicamente costos de compra por proveedor (sin codificar en almacén ni sugerir precio de venta)`}
        size="xl"
        onClose={() => setActiveSalesReq(null)}
      >
        {activeSalesReq && (
          <div className="space-y-4 text-xs">
            <div className="rounded-xl border border-kalpe-primary/30 bg-kalpe-primary-soft/20 p-3 text-[11px]">
              <strong>Regla de Compras ↔ Ventas:</strong> Aquí ingresas las opciones de proveedores y su costo real de compra. Ventas recibirá estas cotizaciones para elegir proveedor y fijar su propio margen/precio comercial interno sin alterar el maestro de precios.
            </div>
            <div className="space-y-3">
              {srItems.map((it, idx) => (
                <div key={it.tempId || idx} className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <div className="text-sm font-bold">{it.description}</div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Cantidad: <strong>{formatQty(it.quantity)} {it.uom}</strong> · Especificaciones: {it.specs || 'Sin especificaciones adicionales'}
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => addOfferToSalesReqItem(idx)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                    >
                      <Plus className="h-3.5 w-3.5" /> Agregar Oferta Proveedor
                    </button>
                  </div>
                  {(it.offers || []).length === 0 ? (
                    <div className="rounded-lg border border-dashed border-kalpe-border p-2.5 text-center text-[11px] text-kalpe-inkMuted">
                      Sin ofertas aún. Pulsa «Agregar Oferta Proveedor» para cargar cotizaciones comparativas.
                    </div>
                  ) : (
                    <div className="space-y-2">
                      {it.offers.map((of, oi) => (
                        <div key={oi} className="grid gap-2 rounded-lg border border-kalpe-border bg-kalpe-surface p-2.5 sm:grid-cols-12 sm:items-center">
                          <div className="sm:col-span-4">
                            <select
                              value={of.supplierId}
                              onChange={(e) => {
                                const sup = snapshot.suppliers.find((s) => s.id === e.target.value);
                                updateOfferInSalesReqItem(idx, oi, {
                                  supplierId: e.target.value,
                                  supplierName: sup ? sup.name : of.supplierName,
                                });
                              }}
                              className={inputCls}
                            >
                              <option value="">-- Proveedor externo / manual --</option>
                              {snapshot.suppliers.map((s) => (
                                <option key={s.id} value={s.id}>{s.name}</option>
                              ))}
                            </select>
                            {!of.supplierId && (
                              <input
                                value={of.supplierName}
                                onChange={(e) => updateOfferInSalesReqItem(idx, oi, { supplierName: e.target.value })}
                                placeholder="Nombre proveedor manual..."
                                className={`${inputCls} mt-1`}
                              />
                            )}
                          </div>
                          <div className="sm:col-span-2">
                            <input
                              type="number"
                              step="0.01"
                              min="0"
                              value={of.unitCostUsd}
                              onChange={(e) => updateOfferInSalesReqItem(idx, oi, { unitCostUsd: parseFloat(e.target.value) || 0 })}
                              placeholder="Costo USD"
                              className={`${inputCls} font-mono text-right`}
                            />
                          </div>
                          <div className="sm:col-span-2">
                            <label className="flex items-center gap-1.5 text-[11px]">
                              <input
                                type="checkbox"
                                checked={Boolean(of.includesIva)}
                                onChange={(e) => updateOfferInSalesReqItem(idx, oi, { includesIva: e.target.checked })}
                              />
                              Incl. IVA
                            </label>
                          </div>
                          <div className="sm:col-span-3">
                            <input
                              value={of.notes || ''}
                              onChange={(e) => updateOfferInSalesReqItem(idx, oi, { notes: e.target.value })}
                              placeholder="Entrega / garantía / nota"
                              className={inputCls}
                            />
                          </div>
                          <div className="flex justify-end sm:col-span-1">
                            <button type="button" onClick={() => removeOfferInSalesReqItem(idx, oi)} className="rounded-lg p-1.5 text-kalpe-crimson hover:bg-kalpe-crimson/10">
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
            <Field label="Observaciones de Compras para Ventas">
              <textarea
                rows={2}
                value={srPurchasesNotes}
                onChange={(e) => setSrPurchasesNotes(e.target.value)}
                placeholder="Condiciones de entrega, validez de precios, disponibilidad en proveedores..."
                className={inputCls}
              />
            </Field>
            <div className="flex flex-wrap justify-end gap-2">
              <button type="button" onClick={() => setActiveSalesReq(null)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
              <button type="button" disabled={busy} onClick={() => void submitSalesQuoteResponse('EN_COTIZACION')} className="rounded-xl border border-kalpe-primary px-4 py-2 font-bold text-kalpe-primary">
                Guardar Avance
              </button>
              <button type="button" disabled={busy} onClick={() => void submitSalesQuoteResponse('COTIZADO_PARA_VENTAS')} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">
                Devolver Cotización a Ventas
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteSalesReqTarget)}
        title={`Eliminar ${deleteSalesReqTarget?.requestCode || ''}`}
        message="Esta acción eliminará la solicitud de cotización de Ventas."
        danger
        busy={busy}
        onCancel={() => setDeleteSalesReqTarget(null)}
        onConfirm={() => {
          if (!deleteSalesReqTarget) return;
          setBusy(true);
          void deleteSalesQuoteRequest(db, wsId, deleteSalesReqTarget.id)
            .then(() => {
              onNotify('Solicitud eliminada.');
              setDeleteSalesReqTarget(null);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
