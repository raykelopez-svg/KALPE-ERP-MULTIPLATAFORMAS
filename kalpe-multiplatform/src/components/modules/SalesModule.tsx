import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  CheckCircle2,
  ClipboardList,
  Download,
  Edit3,
  Globe2,
  MapPin,
  PackagePlus,
  Plus,
  Printer,
  Receipt,
  Send,
  Sparkles,
  Trash2,
  Zap,
} from 'lucide-react';
import type {
  DirectoryContact,
  ErpModuleId,
  ErpRole,
  ErpSnapshot,
  Product,
  SalesOpportunity,
  SalesQuoteRequest,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  createMarketRfq,
  deleteGenericWorkspaceRecord,
  deleteSalesQuoteRequest,
  executeSalesWonWorkflow,
  saveQuoteDraft,
  saveSalesQuoteRequest,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  formatUsd,
  normalizeSearch,
  printSalesProposalDocument,
  todayIso,
} from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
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
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onNavigate?: (id: ErpModuleId) => void;
}

type QuotedLine = NonNullable<SalesOpportunity['quotedItems']>[number];

export const SalesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onNavigate }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [salesTab, setSalesTab] = useState<'proposals' | 'quote_requests'>('proposals');
  const [search, setSearch] = useState('');
  const [stageFilter, setStageFilter] = useState('TODOS');
  const [modalOpen, setModalOpen] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);
  const [mapPickerOpen, setMapPickerOpen] = useState(false);
  const [editing, setEditing] = useState<SalesOpportunity | null>(null);
  const [previewOpp, setPreviewOpp] = useState<SalesOpportunity | null>(null);
  const [pvPaymentTerms, setPvPaymentTerms] = useState('');
  const [pvCloseDate, setPvCloseDate] = useState('');
  const [pvScope, setPvScope] = useState('');
  const [pvNotes, setPvNotes] = useState('');
  const [deleteTarget, setDeleteTarget] = useState<SalesOpportunity | null>(null);
  const [busy, setBusy] = useState(false);

  // Uncoded item mini-form (Sales adds description + specs ONLY — Warehouse owns SKU coding)
  const [uncDesc, setUncDesc] = useState('');
  const [uncSpecs, setUncSpecs] = useState('');
  const [uncQty, setUncQty] = useState('1');
  const [uncUom, setUncUom] = useState('UND');

  // Evaluate returned Purchases quote request modal
  const [evalReq, setEvalReq] = useState<SalesQuoteRequest | null>(null);
  const [evalSelections, setEvalSelections] = useState<Record<string, { supplierId: string; supplierName: string; unitCostUsd: number; saleUnitUsd: number }>>({});

  // Opportunity core & SalesClientDirectoryInput fields
  const [code, setCode] = useState('');
  const [clientId, setClientId] = useState('');
  const [client, setClient] = useState('');
  const [clientRif, setClientRif] = useState('');
  const [clientLegalName, setClientLegalName] = useState('');
  const [clientAddress, setClientAddress] = useState('');
  const [clientMapsUrl, setClientMapsUrl] = useState('');
  const [paymentTerms, setPaymentTerms] = useState('CONTADO');
  const [corporateEmailsText, setCorporateEmailsText] = useState('');
  const [contacts, setContacts] = useState<DirectoryContact[]>([]);
  const [contact, setContact] = useState('');
  const [phone, setPhone] = useState('');
  const [type, setType] = useState<SalesOpportunity['opportunityType']>('SERVICIO_FIJO');
  const [stage, setStage] = useState<SalesOpportunity['stage']>('PROSPECTO');
  const [marginPct, setMarginPct] = useState('30');
  const [manualPrice, setManualPrice] = useState('0');
  const [autoMargin, setAutoMargin] = useState(true);
  const [mrr, setMrr] = useState('0');
  const [prob, setProb] = useState('50');
  const [closeDate, setCloseDate] = useState(todayIso());
  const [desc, setDesc] = useState('');
  const [notes, setNotes] = useState('');
  const [quotedItems, setQuotedItems] = useState<QuotedLine[]>([]);
  const [skuSearch, setSkuSearch] = useState('');

  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const allQuotableProducts = useMemo(() => {
    const bySku = new Map<string, Product>();
    for (const p of companyProducts) bySku.set(p.sku.toUpperCase(), p);
    for (const p of snapshot.products) {
      const k = p.sku.toUpperCase();
      if (!bySku.has(k)) bySku.set(k, { ...p, currentStock: 0 });
    }
    for (const sp of snapshot.supplierPrices) {
      const k = sp.productSku.toUpperCase();
      if (!bySku.has(k)) {
        bySku.set(k, {
          id: `sp_${k}`,
          userId: sp.userId || user.uid,
          companyId: cid,
          sku: k,
          category: 'PROVEEDORES',
          description: sp.productDescription || k,
          uom: 'UND',
          ivaPercent: 16,
          averageCostUsd: sp.includesIva ? Number((sp.unitPriceUsd / 1.16).toFixed(2)) : sp.unitPriceUsd,
          minStock: 0,
          currentStock: 0,
          specs: sp.presentation || '',
        });
      }
    }
    return Array.from(bySku.values()).sort((a, b) => a.description.localeCompare(b.description));
  }, [companyProducts, snapshot.products, snapshot.supplierPrices, cid, user.uid]);
  const opps = useMemo(() => snapshot.salesOpportunities.filter((o) => o.companyId === cid), [snapshot.salesOpportunities, cid]);
  const companyQuoteRequests = useMemo(
    () => snapshot.salesQuoteRequests.filter((r) => !r.companyId || r.companyId === cid),
    [snapshot.salesQuoteRequests, cid]
  );
  const readyQuotesCount = useMemo(
    () => companyQuoteRequests.filter((r) => r.status === 'COTIZADO_PARA_VENTAS').length,
    [companyQuoteRequests]
  );

  // Helper: collect all supplier price references (ERP SupplierPrices + Market B2B listings) for an item
  const getSupplierOptionsForLine = (line: QuotedLine) => {
    const opts: Array<{ id: string; name: string; unitCostUsd: number; source: 'ERP' | 'MARKET' }> = [];
    const normSku = (line.sku || '').trim().toUpperCase();
    const normDesc = normalizeSearch(line.description);
    if (normSku && normSku !== 'SIN_CODIFICAR') {
      for (const sp of snapshot.supplierPrices) {
        if (sp.productSku.trim().toUpperCase() === normSku) {
          const baseUsd = sp.includesIva ? Number((sp.unitPriceUsd / 1.16).toFixed(2)) : sp.unitPriceUsd;
          opts.push({
            id: sp.supplierId || sp.id,
            name: sp.supplierName,
            unitCostUsd: baseUsd,
            source: 'ERP',
          });
        }
      }
    }
    for (const ml of snapshot.marketListings) {
      if (!ml.active || ml.publicPriceUsd <= 0) continue;
      const matchSku = normSku && normSku !== 'SIN_CODIFICAR' && (ml.sku || '').trim().toUpperCase() === normSku;
      const matchTitle = normDesc.length >= 4 && normalizeSearch(ml.title).includes(normDesc);
      if (matchSku || matchTitle) {
        const baseUsd = ml.includesIva ? Number((ml.publicPriceUsd / 1.16).toFixed(2)) : ml.publicPriceUsd;
        opts.push({
          id: `mkt_${ml.vendorId}`,
          name: `${ml.vendorName} (Market B2B)`,
          unitCostUsd: baseUsd,
          source: 'MARKET',
        });
      }
    }
    return opts.sort((a, b) => a.unitCostUsd - b.unitCostUsd);
  };

  const filteredOpps = useMemo(() => {
    const q = normalizeSearch(search);
    return opps.filter((o) => (stageFilter === 'TODOS' || o.stage === stageFilter) && (!q || normalizeSearch(`${o.proposalCode} ${o.clientName} ${o.clientRif || ''} ${o.contactName} ${o.scopeDescription}`).includes(q)));
  }, [opps, search, stageFilter]);

  const countShortageSkus = (o: SalesOpportunity): number => {
    const items = o.quotedItems || [];
    if (items.length === 0) return 0;
    return items.filter((it) => {
      const p = companyProducts.find((prod) => prod.sku.toUpperCase() === it.sku.toUpperCase());
      return !p || p.currentStock < it.quantity;
    }).length;
  };

  const costBase = useMemo(
    () => Number(quotedItems.reduce((s, i) => s + i.quantity * i.unitCostUsd, 0).toFixed(2)),
    [quotedItems]
  );
  const computedEstimatedUsd = useMemo(() => {
    if (!autoMargin) return parseFloat(manualPrice) || 0;
    if (quotedItems.length > 0) {
      return Number(quotedItems.reduce((s, i) => s + i.quantity * i.saleUnitUsd, 0).toFixed(2));
    }
    return parseFloat(manualPrice) || 0;
  }, [autoMargin, manualPrice, quotedItems]);

  const pipelineTotal = opps.filter((o) => o.stage !== 'PERDIDO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const wonTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + o.estimatedAmountUsd, 0);
  const mrrTotal = opps.filter((o) => o.stage === 'GANADO').reduce((s, o) => s + (o.monthlyRecurringUsd || 0), 0);

  const openForm = (o?: SalesOpportunity) => {
    setEditing(o || null);
    setCode(o?.proposalCode || `PROP-${String(opps.length + 1).padStart(3, '0')}`);
    setClientId(o?.clientId || '');
    setClient(o?.clientName || '');
    setClientRif(o?.clientRif || '');
    setClientLegalName(o?.clientLegalName || '');
    setClientAddress(o?.clientAddress || '');
    setClientMapsUrl(o?.clientMapsUrl || '');
    setPaymentTerms(o?.paymentTerms || 'CONTADO');
    setCorporateEmailsText((o?.corporateEmails || []).join(', '));
    setContacts(o?.contacts || []);
    setContact(o?.contactName || '');
    setPhone(o?.contactPhone || '');
    setType(o?.opportunityType || 'SERVICIO_FIJO');
    setStage(o?.stage || 'PROSPECTO');
    setMarginPct(String(o?.marginPercent ?? 30));
    setManualPrice(String(o?.estimatedAmountUsd ?? 0));
    setAutoMargin(!o?.quotedItems?.length ? false : true);
    setMrr(String(o?.monthlyRecurringUsd ?? 0));
    setProb(String(o?.probabilityPercent ?? 50));
    setCloseDate(o?.expectedCloseDate || todayIso());
    setDesc(o?.scopeDescription || '');
    setNotes(o?.notes || '');
    setQuotedItems(o?.quotedItems || []);
    setModalOpen(true);
  };

  const applyRegisteredClient = (cidSel: string) => {
    setClientId(cidSel);
    const cl = companyClients.find((x) => x.id === cidSel);
    if (!cl) return;
    setClient(cl.name);
    setClientRif(cl.rif || '');
    setClientLegalName(cl.legalName || cl.name);
    setClientAddress(cl.fiscalAddress || cl.address || '');
    setClientMapsUrl(cl.mapsUrl || '');
    setPaymentTerms(cl.paymentTerms || 'CONTADO');
    setCorporateEmailsText((cl.corporateEmails || []).join(', '));
    setContacts(cl.contacts || []);
    setContact(cl.contactName || cl.contacts?.[0]?.name || '');
    setPhone(cl.contactPhone || cl.contacts?.[0]?.phone || '');
  };

  const addItem = (p: Product) => {
    const m = Math.max(0, parseFloat(marginPct) || 0);
    // Find best ERP/Market supplier reference automatically if available
    const supMatches = snapshot.supplierPrices
      .filter((sp) => sp.productSku.trim().toUpperCase() === p.sku.trim().toUpperCase())
      .map((sp) => ({
        supplierId: sp.supplierId || sp.id,
        supplierName: sp.supplierName,
        baseUsd: sp.includesIva ? Number((sp.unitPriceUsd / 1.16).toFixed(2)) : sp.unitPriceUsd,
      }))
      .sort((a, b) => a.baseUsd - b.baseUsd);
    const bestSup = supMatches[0];
    const refCost = bestSup ? bestSup.baseUsd : p.averageCostUsd;
    const saleUnit = Number((refCost * (1 + m / 100)).toFixed(2));
    setAutoMargin(true);
    setQuotedItems((prev) => [
      ...prev,
      {
        sku: p.sku,
        description: p.description,
        specs: p.specs || '',
        uom: p.uom,
        quantity: 1,
        unitCostUsd: refCost,
        saleUnitUsd: saleUnit,
        selectedSupplierId: bestSup?.supplierId || '',
        selectedSupplierName: bestSup?.supplierName || 'Almacén / Costo Maestro',
        manualPriceOverride: false,
        isUncoded: false,
      },
    ]);
  };

  const addUncodedItem = () => {
    if (!uncDesc.trim()) {
      onNotify('Ingresa la descripción del ítem sin codificar.', 'error');
      return;
    }
    setAutoMargin(true);
    setQuotedItems((prev) => [
      ...prev,
      {
        sku: 'SIN_CODIFICAR',
        description: uncDesc.trim(),
        specs: uncSpecs.trim(),
        uom: uncUom.trim().toUpperCase() || 'UND',
        quantity: Math.max(0.1, parseFloat(uncQty) || 1),
        unitCostUsd: 0,
        saleUnitUsd: 0,
        selectedSupplierId: '',
        selectedSupplierName: 'Pendiente cotizar en Compras',
        manualPriceOverride: true,
        isUncoded: true,
      },
    ]);
    setUncDesc('');
    setUncSpecs('');
    setUncQty('1');
    setUncUom('UND');
  };

  const sendUncodedToPurchases = async () => {
    if (!wsId || !cid) return;
    const uncodedLines = quotedItems.filter((i) => i.isUncoded || i.sku === 'SIN_CODIFICAR' || i.unitCostUsd <= 0);
    if (uncodedLines.length === 0) {
      onNotify('Agrega al menos 1 ítem sin codificar (o sin costo) para solicitar cotización a Compras.', 'error');
      return;
    }
    setBusy(true);
    try {
      const reqCode = `SOL-VTA-${String(Date.now()).slice(-5)}`;
      await saveSalesQuoteRequest(db, wsId, user, {
        companyId: cid,
        requestCode: reqCode,
        linkedProposalId: editing?.id || '',
        linkedProposalCode: code.toUpperCase() || 'BORRADOR',
        clientName: client.trim() || 'Prospecto en cotización',
        requestedByUid: user.uid,
        requestedByName: user.displayName || user.email || 'Ventas',
        requestDate: todayIso(),
        status: 'PENDIENTE_COMPRAS',
        notes: `Solicitud de cotización de ítems no codificados para propuesta ${code.toUpperCase()} (${type}). Almacén codificará solo si se concreta compra.`,
        items: uncodedLines.map((l, idx) => {
          const tid = `ui_${idx}_${Date.now()}`;
          return {
            tempId: tid,
            id: tid,
            description: l.description,
            specs: l.specs || '',
            quantity: l.quantity,
            uom: l.uom || 'UND',
            uncataloged: true,
            offers: [],
            supplierOffers: [],
          };
        }),
      });
      onNotify(`Solicitud ${reqCode} (${uncodedLines.length} ítem(s)) enviada a Compras para buscar proveedores y precios.`);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const openEvaluateQuote = (req: SalesQuoteRequest) => {
    const init: Record<string, { supplierId: string; supplierName: string; unitCostUsd: number; saleUnitUsd: number }> = {};
    const m = Math.max(0, parseFloat(marginPct) || 30);
    req.items.forEach((it, idx) => {
      const key = it.tempId || it.id || `item_${idx}`;
      const offersList = (it.offers && it.offers.length > 0 ? it.offers : it.supplierOffers || []);
      const best = [...offersList].sort((a, b) => a.unitCostUsd - b.unitCostUsd)[0];
      if (best) {
        init[key] = {
          supplierId: best.supplierId,
          supplierName: best.supplierName,
          unitCostUsd: best.unitCostUsd,
          saleUnitUsd: Number((best.unitCostUsd * (1 + m / 100)).toFixed(2)),
        };
      }
    });
    setEvalSelections(init);
    setEvalReq(req);
  };

  const applyEvaluatedQuoteToProposal = async () => {
    if (!evalReq || !wsId) return;
    const importedLines: QuotedLine[] = evalReq.items.map((it, idx) => {
      const key = it.tempId || it.id || `item_${idx}`;
      const pick = evalSelections[key];
      const cost = pick?.unitCostUsd ?? 0;
      const sale = pick?.saleUnitUsd ?? cost;
      return {
        sku: 'SIN_CODIFICAR',
        description: it.description,
        specs: it.specs || '',
        uom: it.uom || 'UND',
        quantity: it.quantity,
        unitCostUsd: cost,
        saleUnitUsd: sale,
        selectedSupplierId: pick?.supplierId || '',
        selectedSupplierName: pick?.supplierName || 'Sin proveedor seleccionado',
        manualPriceOverride: true,
        isUncoded: true,
      };
    });
    const linkedOpp = opps.find(
      (o) =>
        ((evalReq.salesOpportunityId || evalReq.linkedProposalId) && o.id === (evalReq.salesOpportunityId || evalReq.linkedProposalId)) ||
        ((evalReq.salesProposalCode || evalReq.linkedProposalCode) &&
          o.proposalCode.toUpperCase() === (evalReq.salesProposalCode || evalReq.linkedProposalCode || '').toUpperCase())
    );
    setBusy(true);
    try {
      await saveSalesQuoteRequest(db, wsId, user, {
        ...evalReq,
        status: 'APLICADO_VENTAS',
        items: evalReq.items.map((it, idx) => {
          const key = it.tempId || it.id || `item_${idx}`;
          return {
            ...it,
            selectedSupplierId: evalSelections[key]?.supplierId || '',
            selectedSupplierName: evalSelections[key]?.supplierName || '',
            selectedUnitCostUsd: evalSelections[key]?.unitCostUsd || 0,
          };
        }),
      });
      if (linkedOpp) {
        const existing = linkedOpp.quotedItems || [];
        const merged = [...existing];
        for (const nl of importedLines) {
          const idx = merged.findIndex(
            (x) => normalizeSearch(x.description) === normalizeSearch(nl.description)
          );
          if (idx >= 0) merged[idx] = { ...merged[idx], ...nl };
          else merged.push(nl);
        }
        const nextCost = Number(merged.reduce((s, x) => s + x.quantity * x.unitCostUsd, 0).toFixed(2));
        const nextTotal = Number(merged.reduce((s, x) => s + x.quantity * x.saleUnitUsd, 0).toFixed(2));
        await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', linkedOpp.id, {
          quotedItems: merged,
          costBaseUsd: nextCost,
          estimatedAmountUsd: nextTotal,
          linkedQuoteRequestId: evalReq.id,
          linkedQuoteRequestCode: evalReq.requestCode,
        });
        onNotify(`Proveedores seleccionados cargados en la propuesta ${linkedOpp.proposalCode} (sin alterar precios maestros).`);
      } else {
        openForm();
        setClient(evalReq.clientName);
        setQuotedItems(importedLines);
        setSalesTab('proposals');
        onNotify(`Precios de ${evalReq.requestCode} cargados en nueva propuesta.`);
      }
      setEvalReq(null);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const applyMarginToItems = (nextMarginStr: string) => {
    setMarginPct(nextMarginStr);
    const m = parseFloat(nextMarginStr) || 0;
    setQuotedItems((prev) =>
      prev.map((it) =>
        it.manualPriceOverride
          ? it
          : { ...it, saleUnitUsd: Number((it.unitCostUsd * (1 + m / 100)).toFixed(2)) }
      )
    );
  };

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const corporateEmails = corporateEmailsText
      .split(/[,;\n]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    const cleanContacts = contacts.filter((c) => c.name.trim() || c.phone.trim() || c.email.trim());
    const payload = {
      userId: user.uid,
      companyId: cid,
      proposalCode: code.toUpperCase(),
      clientId,
      clientName: client.trim(),
      clientRif: clientRif.trim().toUpperCase(),
      clientLegalName: clientLegalName.trim(),
      clientAddress: clientAddress.trim(),
      clientMapsUrl: clientMapsUrl.trim(),
      paymentTerms: paymentTerms.trim(),
      corporateEmails,
      contacts: cleanContacts,
      contactName: contact.trim() || cleanContacts[0]?.name || '',
      contactPhone: phone.trim() || cleanContacts[0]?.phone || '',
      opportunityType: type,
      stage,
      estimatedAmountUsd: computedEstimatedUsd,
      monthlyRecurringUsd: parseFloat(mrr) || 0,
      probabilityPercent: parseInt(prob, 10) || 50,
      expectedCloseDate: closeDate,
      scopeDescription: desc.trim(),
      costBaseUsd: costBase,
      marginPercent: parseFloat(marginPct) || 0,
      pricingMode: autoMargin && quotedItems.length > 0 ? 'AUTO_MARGIN' : 'MANUAL_PRICE',
      quotedItems,
      notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'sales_opportunities', 'opp', payload);
      onNotify('Propuesta comercial guardada.');
      setModalOpen(false);
    } finally {
      setBusy(false);
    }
  };

  const sendToPurchases = async (o: SalesOpportunity) => {
    if (!wsId || !cid) return;
    const lines = (o.quotedItems || []).map((i) => ({
      productId: i.sku,
      sku: i.sku,
      description: i.description,
      uom: i.uom,
      quantity: i.quantity,
      selectedSupplierId: i.selectedSupplierId || '',
      selectedSupplierName: i.selectedSupplierName || 'Por cotizar',
      unitBasePriceUsd: i.unitCostUsd,
      ivaPercent: 16,
    }));
    if (lines.length === 0) {
      onNotify('Esta propuesta no tiene ítems de inventario cargados.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveQuoteDraft(db, wsId, user, role, {
        companyId: cid,
        title: `Requerimiento Ventas ${o.proposalCode} — ${o.clientName}`,
        status: 'EN_PROCESO',
        batchMode: 'PUNTUAL',
        observation: `Enviado desde Ventas (${o.proposalCode})`,
        items: lines,
        subtotalUsd: o.costBaseUsd || 0,
        totalUsd: o.costBaseUsd || 0,
      });
      onNotify(`Requerimiento de ${o.proposalCode} enviado a Compras y Cotizador.`);
    } finally {
      setBusy(false);
    }
  };

  const requestMarketRfqForOpp = async (o: SalesOpportunity) => {
    if (!wsId || !company) return;
    const shortageItems = (o.quotedItems || []).filter((it) => {
      const p = companyProducts.find((prod) => prod.sku.toUpperCase() === it.sku.toUpperCase());
      return !p || p.currentStock < it.quantity;
    });
    const rfqItems = (shortageItems.length > 0 ? shortageItems : o.quotedItems || []).map((i) => ({
      sku: i.sku,
      description: i.description,
      uom: i.uom,
      quantity: i.quantity,
    }));
    if (rfqItems.length === 0) {
      onNotify('Agrega al menos 1 ítem a la propuesta para solicitar cotización RFQ en Market.', 'error');
      return;
    }
    setBusy(true);
    try {
      const rfqCode = await createMarketRfq(db, user, wsId, company.name, {
        title: `Licitación / Requerimiento ${o.proposalCode} (${o.clientName})`,
        category: 'INSUMOS Y LIMPIEZA',
        deliveryZone: o.clientAddress || company.fiscalAddress || 'Venezuela',
        requiredDate: o.expectedCloseDate || todayIso(),
        notes: `Solicitado desde Ventas (${o.proposalCode}): ${o.scopeDescription}`,
        sourceModule: 'VENTAS',
        items: rfqItems,
      });
      await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', o.id, { linkedRfqCode: rfqCode });
      onNotify(`RFQ ${rfqCode} publicado en Kalpe Market B2B para recibir ofertas.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error creando RFQ', 'error');
    } finally {
      setBusy(false);
    }
  };

  const runWonWorkflow = async (o: SalesOpportunity) => {
    if (!wsId || !company) return;
    setBusy(true);
    try {
      await executeSalesWonWorkflow(db, wsId, user, role, company, o, bcvRate);
      onNotify(`Flujo Post-Cierre ejecutado: Administración, Almacén, Transporte y RRHH notificados para ${o.proposalCode}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error ejecutando flujo post-cierre', 'error');
    } finally {
      setBusy(false);
    }
  };

  const sendToSpecialService = async (o: SalesOpportunity) => {
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const srvCode = `SE-${String(Date.now()).slice(-5)}`;
      await createGenericWorkspaceRecord(db, wsId, 'special_services', 'srv', {
        userId: user.uid,
        companyId: cid,
        serviceCode: srvCode,
        clientName: o.clientName,
        siteLocation: o.clientAddress || 'Por definir con cliente',
        siteMapsUrl: o.clientMapsUrl || '',
        serviceDescription: o.scopeDescription || `Servicio derivado de ${o.proposalCode}`,
        scheduledDate: o.expectedCloseDate || todayIso(),
        durationDays: 1,
        supervisorName: user.displayName || 'Operaciones',
        linkedSalesId: o.id,
        linkedSalesCode: o.proposalCode,
        estimatedCostUsd: o.costBaseUsd || 0,
        billedAmountUsd: o.estimatedAmountUsd,
        status: 'PROGRAMADO',
        notes: `Generado desde Ventas ${o.proposalCode}`,
      });
      onNotify(`Servicio Especial ${srvCode} creado en Operaciones / Notas.`);
    } finally {
      setBusy(false);
    }
  };

  const openPdfPreview = (o: SalesOpportunity) => {
    setPreviewOpp(o);
    setPvPaymentTerms(o.paymentTerms || 'CONTADO');
    setPvCloseDate(o.expectedCloseDate || todayIso());
    setPvScope(o.scopeDescription || '');
    setPvNotes(o.notes || '');
  };

  const handleConfirmPdfPrint = async (saveChanges: boolean) => {
    if (!previewOpp) return;
    const updatedOpp: SalesOpportunity = {
      ...previewOpp,
      paymentTerms: pvPaymentTerms.trim(),
      expectedCloseDate: pvCloseDate,
      scopeDescription: pvScope.trim(),
      notes: pvNotes.trim(),
    };
    if (saveChanges && wsId) {
      setBusy(true);
      try {
        await updateGenericWorkspaceRecord(db, wsId, 'sales_opportunities', previewOpp.id, {
          paymentTerms: updatedOpp.paymentTerms,
          expectedCloseDate: updatedOpp.expectedCloseDate,
          scopeDescription: updatedOpp.scopeDescription,
          notes: updatedOpp.notes,
        });
        onNotify(`Condiciones de ${previewOpp.proposalCode} guardadas.`);
      } finally {
        setBusy(false);
      }
    }
    printSalesProposalDocument(updatedOpp, company, bcvRate, snapshot.noteTemplates);
    setPreviewOpp(null);
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Ventas, Cotizaciones Comerciales y Licitaciones"
        subtitle={`Propuestas con directorio B2B, alertas de faltante de stock, RFQ a Market y coordinación post-cierre en 4 áreas para ${company?.name || ''}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> Exportar
            </button>
            <button
              type="button"
              data-tour-id="sales_add_fab"
              onClick={() => openForm()}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nueva Propuesta Comercial
            </button>
          </div>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Embudo Activo" value={formatUsd(pipelineTotal)} tone="primary" />
        <StatTile label="Cerrado Ganado" value={formatUsd(wonTotal)} tone="emerald" />
        <StatTile label="MRR Recurrente" value={formatUsd(mrrTotal)} />
        <StatTile
          label="Cotizaciones de Compras"
          value={String(companyQuoteRequests.length)}
          tone={readyQuotesCount > 0 ? 'emerald' : 'primary'}
          helper={readyQuotesCount > 0 ? `${readyQuotesCount} lista(s) para evaluar` : 'Ítems sin codificar'}
          onClick={() => setSalesTab('quote_requests')}
        />
      </div>

      <TabPills
        active={salesTab}
        onChange={(id) => setSalesTab(id as typeof salesTab)}
        tabs={[
          { id: 'proposals', label: 'Propuestas Comerciales', count: opps.length },
          {
            id: 'quote_requests',
            label: readyQuotesCount > 0 ? `Cotizaciones de Compras (${readyQuotesCount} nuevas)` : 'Cotizaciones de Compras',
            count: companyQuoteRequests.length,
            icon: <ClipboardList className="h-3.5 w-3.5" />,
          },
        ]}
      />

      {salesTab === 'quote_requests' && (
        <div className="space-y-3">
          {companyQuoteRequests.length === 0 ? (
            <EmptyState
              title="Sin solicitudes enviadas a Compras"
              subtitle="Al crear una propuesta puedes añadir ítems sin codificar (solo descripción y especificación) y enviarlos a Compras para que busque proveedores y te devuelva precios."
            />
          ) : (
            companyQuoteRequests.map((req) => (
              <div key={req.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{req.requestCode}</span>
                    <StatusBadge
                      label={req.status}
                      tone={req.status === 'COTIZADO_PARA_VENTAS' ? 'emerald' : req.status === 'APLICADO_VENTAS' ? 'primary' : 'amber'}
                    />
                    {req.linkedProposalCode && <span className="rounded bg-kalpe-surfaceAlt px-2 py-0.5 font-mono text-[10px]">{req.linkedProposalCode}</span>}
                    <span className="text-kalpe-inkMuted">{req.requestDate} · {req.clientName}</span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {req.status === 'COTIZADO_PARA_VENTAS' && (
                      <button
                        type="button"
                        onClick={() => openEvaluateQuote(req)}
                        className="rounded-xl bg-kalpe-emerald px-3 py-1.5 font-bold text-white"
                      >
                        Evaluar Proveedores y Cargar a Propuesta
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() =>
                        void deleteSalesQuoteRequest(db, wsId, req.id)
                          .then(() => onNotify('Solicitud eliminada.'))
                          .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                      }
                      className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
                <div className="grid gap-1.5 sm:grid-cols-2">
                  {req.items.map((it, itemIdx) => {
                    const offersList = it.offers && it.offers.length > 0 ? it.offers : it.supplierOffers || [];
                    return (
                      <div key={it.tempId || it.id || itemIdx} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
                        <div className="font-bold">{it.description} <span className="font-mono text-kalpe-primary">×{it.quantity} {it.uom}</span></div>
                        {it.specs && <div className="text-[10px] text-kalpe-inkMuted">{it.specs}</div>}
                        {offersList.length > 0 ? (
                          <div className="mt-1 space-y-0.5 text-[11px]">
                            {offersList.map((of, i) => (
                              <div key={i} className="flex items-center justify-between">
                                <span>{of.supplierName}</span>
                                <span className="font-mono font-bold text-kalpe-emerald">{formatUsd(of.unitCostUsd)}</span>
                              </div>
                            ))}
                          </div>
                        ) : (
                          <div className="mt-1 text-[10px] text-kalpe-amber">Esperando precios de proveedores desde Compras...</div>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {salesTab === 'proposals' && (
        <>
          <div data-tour-id="sales_search_input">
            <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar cliente, RIF, código, alcance...">
              <select value={stageFilter} onChange={(e) => setStageFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Etapa: Todas</option><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option>
              </select>
            </SearchFilterBar>
          </div>

      {filteredOpps.length === 0 ? (
        <EmptyState title="Sin propuestas comerciales" subtitle="Registra propuestas con directorio completo, verifica stock en almacén y ejecuta cierres GANADO en 4 departamentos." />
      ) : (
        <div className="space-y-2.5">
          {filteredOpps.map((o) => {
            const missingSkus = countShortageSkus(o);
            return (
              <div key={o.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs lg:flex-row lg:items-center">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{o.proposalCode}</span>
                    <StatusBadge label={o.stage} tone={o.stage === 'GANADO' ? 'emerald' : o.stage === 'PERDIDO' ? 'crimson' : 'primary'} />
                    <StatusBadge label={o.opportunityType} tone="neutral" />
                    {missingSkus > 0 && (
                      <span className="inline-flex items-center gap-1 rounded-full bg-kalpe-amber-soft px-2 py-0.5 font-mono text-[10px] font-bold text-kalpe-amber">
                        <AlertTriangle className="h-3 w-3" /> {missingSkus} SKUs sin stock
                      </span>
                    )}
                    {o.linkedRfqCode && <StatusBadge label={`RFQ ${o.linkedRfqCode}`} tone="primary" />}
                  </div>
                  <div className="text-sm font-bold">
                    {o.clientName} {o.clientRif ? <span className="font-mono text-[11px] font-normal text-kalpe-inkMuted">({o.clientRif})</span> : ''}
                  </div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    {o.scopeDescription || '—'} · Cierre: {o.expectedCloseDate} · Prob: {o.probabilityPercent}% {o.marginPercent ? `· Margen ${o.marginPercent}%` : ''} {o.paymentTerms ? `· ${o.paymentTerms}` : ''}
                  </div>
                  {(o.billingNotified || o.warehouseNotified || o.transportNotified || o.recruitmentNotified || o.stage === 'GANADO') && (
                    <div className="flex flex-wrap gap-1.5 pt-1">
                      {[
                        { label: 'Administración', ok: Boolean(o.billingNotified) },
                        { label: 'Almacén', ok: Boolean(o.warehouseNotified) },
                        { label: 'Transporte', ok: Boolean(o.transportNotified) },
                        { label: 'RRHH', ok: Boolean(o.recruitmentNotified) },
                      ].map((pill) => (
                        <span
                          key={pill.label}
                          className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold ${
                            pill.ok ? 'bg-kalpe-emerald-soft text-kalpe-emerald' : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                          }`}
                        >
                          <CheckCircle2 className="h-2.5 w-2.5" /> {pill.label}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <div className="mr-2 text-right font-mono">
                    <div className="text-sm font-bold">{formatUsd(o.estimatedAmountUsd)}</div>
                    {o.monthlyRecurringUsd > 0 && <div className="text-[10px] text-kalpe-emerald">MRR {formatUsd(o.monthlyRecurringUsd)}</div>}
                  </div>
                  <button type="button" onClick={() => openPdfPreview(o)} className="rounded-lg border border-kalpe-border p-1.5" title="Vista Previa Editable / PDF"><Printer className="h-3.5 w-3.5" /></button>
                  {(o.quotedItems?.length || 0) > 0 && (
                    <>
                      <button type="button" disabled={busy} onClick={() => void sendToPurchases(o)} className="flex items-center gap-1 rounded-lg border border-kalpe-primary px-2 py-1.5 text-[11px] font-bold text-kalpe-primary" title="Enviar a Compras"><Send className="h-3 w-3" /> Compras</button>
                      <button type="button" disabled={busy} onClick={() => void requestMarketRfqForOpp(o)} className="flex items-center gap-1 rounded-lg border border-kalpe-amber/60 px-2 py-1.5 text-[11px] font-bold text-kalpe-amber" title="Solicitar Cotización RFQ a Market"><Globe2 className="h-3 w-3" /> RFQ Market</button>
                    </>
                  )}
                  {(o.stage === 'GANADO' || o.stage === 'NEGOCIACION') && !(o.billingNotified && o.warehouseNotified && o.transportNotified && o.recruitmentNotified) && (
                    <button type="button" disabled={busy} onClick={() => void runWonWorkflow(o)} className="flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk" title="Notificar 4 Departamentos y Pre-Facturar">
                      <Zap className="h-3 w-3" /> Ejecutar Cierre (4 Áreas)
                    </button>
                  )}
                  {o.stage === 'GANADO' && (
                    <>
                      {onNavigate && (
                        <button type="button" onClick={() => onNavigate('finance')} className="flex items-center gap-1 rounded-lg border border-kalpe-emerald/60 bg-kalpe-surface px-2 py-1.5 text-[11px] font-bold text-kalpe-emerald" title="Abrir Facturación CxC en Administración">
                          <Receipt className="h-3 w-3" /> Facturar en Admin.
                        </button>
                      )}
                      <button type="button" disabled={busy} onClick={() => void sendToSpecialService(o)} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2 py-1.5 text-[11px] font-bold text-white" title="Crear Servicio Especial"><Sparkles className="h-3 w-3" /> Serv. Especial</button>
                    </>
                  )}
                  <button type="button" onClick={() => openForm(o)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget(o)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            );
          })}
        </div>
      )}
        </>
      )}

      <ModalDialog open={modalOpen} title={editing ? `Editar ${editing.proposalCode}` : 'Nueva Propuesta Comercial'} size="xl" onClose={() => setModalOpen(false)}>
        <form onSubmit={save} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código *"><input required value={code} onChange={(e) => setCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Sede registrada (autocompleta)">
              <select value={clientId} onChange={(e) => applyRegisteredClient(e.target.value)} className={inputCls}>
                <option value="">-- Prospecto / Cliente manual --</option>
                {companyClients.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Cliente / Prospecto *"><input required value={client} onChange={(e) => setClient(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF Cliente"><input value={clientRif} onChange={(e) => setClientRif(e.target.value)} placeholder="J-12345678-9" className={inputCls} /></Field>
            <Field label="Razón Social"><input value={clientLegalName} onChange={(e) => setClientLegalName(e.target.value)} className={inputCls} /></Field>
            <Field label="Condiciones de Pago"><input value={paymentTerms} onChange={(e) => setPaymentTerms(e.target.value)} placeholder="Contado / Crédito 15 días" className={inputCls} /></Field>
            <Field label="Contacto Principal"><input value={contact} onChange={(e) => setContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Correos Corporativos (sep. coma)"><input value={corporateEmailsText} onChange={(e) => setCorporateEmailsText(e.target.value)} placeholder="compras@cliente.com, admin@..." className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Dirección Fiscal / Sede"><input value={clientAddress} onChange={(e) => setClientAddress(e.target.value)} className={inputCls} /></Field>
            <Field label="Pin Google Maps">
              <div className="flex gap-1.5">
                <input value={clientMapsUrl} onChange={(e) => setClientMapsUrl(e.target.value)} placeholder="https://maps.google.com/..." className={inputCls} />
                <button type="button" onClick={() => setMapPickerOpen(true)} className="shrink-0 rounded-xl border border-kalpe-border px-2.5 py-2 font-bold hover:border-kalpe-primary" title="Ubicar en Mapa">
                  <MapPin className="h-3.5 w-3.5" />
                </button>
              </div>
            </Field>
          </div>

          {/* Multi-contact Directory Editor */}
          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="flex items-center justify-between">
              <span className="font-bold">Directorio de Contactos del Cliente ({contacts.length})</span>
              <button
                type="button"
                onClick={() => setContacts((prev) => [...prev, { name: '', role: '', phone: '', email: '' }])}
                className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-bold"
              >
                + Agregar Contacto
              </button>
            </div>
            {contacts.map((ct, idx) => (
              <div key={idx} className="grid gap-1.5 sm:grid-cols-5 items-center">
                <input value={ct.name} onChange={(e) => setContacts((prev) => prev.map((x, i) => i === idx ? { ...x, name: e.target.value } : x))} placeholder="Nombre" className={inputCls} />
                <input value={ct.role} onChange={(e) => setContacts((prev) => prev.map((x, i) => i === idx ? { ...x, role: e.target.value } : x))} placeholder="Cargo" className={inputCls} />
                <input value={ct.phone} onChange={(e) => setContacts((prev) => prev.map((x, i) => i === idx ? { ...x, phone: e.target.value } : x))} placeholder="Teléfono" className={inputCls} />
                <input value={ct.email} onChange={(e) => setContacts((prev) => prev.map((x, i) => i === idx ? { ...x, email: e.target.value } : x))} placeholder="Email" className={inputCls} />
                <button type="button" onClick={() => setContacts((prev) => prev.filter((_, i) => i !== idx))} className="justify-self-end text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
              </div>
            ))}
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo"><select value={type} onChange={(e) => setType(e.target.value as SalesOpportunity['opportunityType'])} className={inputCls}><option value="SERVICIO_FIJO">Servicio fijo</option><option value="SERVICIO_ESPECIAL">Servicio especial</option><option value="LICITACION">Licitación</option><option value="VENTA_PRODUCTOS">Venta productos</option></select></Field>
            <Field label="Etapa"><select value={stage} onChange={(e) => setStage(e.target.value as SalesOpportunity['stage'])} className={inputCls}><option value="PROSPECTO">Prospecto</option><option value="COTIZADO">Cotizado</option><option value="NEGOCIACION">Negociación</option><option value="GANADO">Ganado</option><option value="PERDIDO">Perdido</option></select></Field>
            <Field label="Margen objetivo %"><input type="number" step="1" value={marginPct} onChange={(e) => applyMarginToItems(e.target.value)} className={inputCls} /></Field>
            <Field label="Monto Venta USD"><input type="number" step="0.01" disabled={autoMargin && quotedItems.length > 0} value={autoMargin && quotedItems.length > 0 ? computedEstimatedUsd : manualPrice} onChange={(e) => { setAutoMargin(false); setManualPrice(e.target.value); }} className={inputCls} /></Field>
            <Field label="Recurrente mensual USD"><input type="number" step="0.01" value={mrr} onChange={(e) => setMrr(e.target.value)} className={inputCls} /></Field>
            <Field label="Probabilidad %"><input type="number" min="0" max="100" value={prob} onChange={(e) => setProb(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha cierre"><input type="date" value={closeDate} onChange={(e) => setCloseDate(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 lg:grid-cols-2">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="flex items-center justify-between font-bold">
                <span>Agregar Productos / Insumos (Catálogo + Proveedores + Market)</span>
                <span className="font-mono text-[10px] text-kalpe-inkMuted">{allQuotableProducts.length} SKUs</span>
              </div>
              <input value={skuSearch} onChange={(e) => setSkuSearch(e.target.value)} placeholder="Buscar SKU o descripción..." className={inputCls} />
              <div className="max-h-36 space-y-1 overflow-y-auto">
                {allQuotableProducts
                  .filter((p) => !skuSearch || normalizeSearch(`${p.sku} ${p.description} ${p.category}`).includes(normalizeSearch(skuSearch)))
                  .slice(0, 60)
                  .map((p) => (
                    <button key={p.id} type="button" onClick={() => addItem(p)} className="flex w-full items-center justify-between gap-2 rounded-lg border border-kalpe-border px-2 py-1 text-left hover:border-kalpe-primary">
                      <span className="truncate">
                        <strong className="font-mono text-kalpe-primary">{p.sku}</strong> — {p.description}{' '}
                        <span className={`text-[10px] font-bold ${p.currentStock > 0 ? 'text-kalpe-emerald' : 'text-kalpe-amber'}`}>
                          (Stock: {p.currentStock})
                        </span>
                      </span>
                      <span className="shrink-0 font-mono font-bold text-kalpe-primary">+</span>
                    </button>
                  ))}
              </div>

              {/* Uncoded Item Mini-Form (No SKU — Almacén owns SKU coding) */}
              <div className="mt-2 space-y-1.5 rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft/15 p-2.5">
                <div className="flex items-center justify-between">
                  <span className="flex items-center gap-1 font-bold text-kalpe-amber">
                    <PackagePlus className="h-3.5 w-3.5" /> Ítem sin codificar (Cotizar en Compras)
                  </span>
                  <span className="text-[10px] text-kalpe-inkMuted">Sin código SKU (solo Almacén codifica)</span>
                </div>
                <input value={uncDesc} onChange={(e) => setUncDesc(e.target.value)} placeholder="Descripción del producto o servicio nuevo..." className={inputCls} />
                <div className="grid grid-cols-12 gap-1.5">
                  <input value={uncSpecs} onChange={(e) => setUncSpecs(e.target.value)} placeholder="Especificaciones técnicas / marca" className={`${inputCls} col-span-6`} />
                  <input type="number" step="0.1" min="0.1" value={uncQty} onChange={(e) => setUncQty(e.target.value)} placeholder="Cant." className={`${inputCls} col-span-2`} />
                  <input value={uncUom} onChange={(e) => setUncUom(e.target.value)} placeholder="UND" className={`${inputCls} col-span-2`} />
                  <button type="button" onClick={addUncodedItem} className="col-span-2 rounded-xl bg-kalpe-amber px-2 py-1.5 font-bold text-white">+ Añadir</button>
                </div>
              </div>
            </div>

            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="flex flex-wrap items-center justify-between gap-1 font-bold">
                <span>Ítems en propuesta ({quotedItems.length})</span>
                <span className="font-mono text-kalpe-inkMuted">Costo interno: {formatUsd(costBase)} · Oferta: <strong className="text-kalpe-emerald">{formatUsd(computedEstimatedUsd)}</strong></span>
              </div>
              <div className="rounded-lg bg-kalpe-primary-soft/15 px-2.5 py-1.5 text-[10px] text-kalpe-inkMuted">
                El proveedor seleccionado y cualquier aumento manual de precio aplican <strong>solo a esta propuesta comercial</strong> (no modifican precios maestros ni de proveedores). El PDF al cliente oculta costos, proveedor y margen.
              </div>
              <div className="max-h-56 space-y-2 overflow-y-auto pr-0.5">
                {quotedItems.map((it, idx) => {
                  const supOptions = getSupplierOptionsForLine(it);
                  const lineMarginPct = it.unitCostUsd > 0 ? Math.round(((it.saleUnitUsd - it.unitCostUsd) / it.unitCostUsd) * 100) : 0;
                  return (
                    <div key={`${it.sku}_${idx}`} className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/35 p-2">
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0 flex-1">
                          <div className="truncate font-bold">
                            {it.isUncoded || it.sku === 'SIN_CODIFICAR' ? (
                              <span className="mr-1 rounded bg-kalpe-amber/20 px-1.5 py-0.5 text-[9px] text-kalpe-amber">SIN CODIFICAR</span>
                            ) : (
                              <span className="mr-1 font-mono text-[10px] text-kalpe-primary">{it.sku}</span>
                            )}
                            {it.description}
                          </div>
                          {it.specs && <div className="truncate text-[10px] text-kalpe-inkMuted">{it.specs}</div>}
                        </div>
                        <button type="button" onClick={() => setQuotedItems((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson">
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                      <div className="grid grid-cols-12 items-center gap-1.5 text-[11px]">
                        <div className="col-span-6">
                          <select
                            value={it.selectedSupplierId || ''}
                            onChange={(e) => {
                              const pickedId = e.target.value;
                              const picked = supOptions.find((o) => o.id === pickedId);
                              const m = Math.max(0, parseFloat(marginPct) || 0);
                              setQuotedItems((prev) =>
                                prev.map((x, i) => {
                                  if (i !== idx) return x;
                                  if (!picked) return { ...x, selectedSupplierId: '', selectedSupplierName: 'Almacén / Manual' };
                                  const nextSale = x.manualPriceOverride
                                    ? x.saleUnitUsd
                                    : Number((picked.unitCostUsd * (1 + m / 100)).toFixed(2));
                                  return {
                                    ...x,
                                    selectedSupplierId: picked.id,
                                    selectedSupplierName: picked.name,
                                    unitCostUsd: picked.unitCostUsd,
                                    saleUnitUsd: nextSale,
                                  };
                                })
                              );
                            }}
                            className="w-full rounded-lg border border-kalpe-border bg-kalpe-bg px-1.5 py-1 text-[10px]"
                            title="Proveedor de referencia para Compras"
                          >
                            <option value="">{it.selectedSupplierName || 'Proveedor ref. (Almacén/Manual)'}</option>
                            {supOptions.map((op) => (
                              <option key={`${op.source}_${op.id}`} value={op.id}>
                                {op.name} — {formatUsd(op.unitCostUsd)}
                              </option>
                            ))}
                          </select>
                        </div>
                        <div className="col-span-2">
                          <input
                            type="number"
                            step="0.1"
                            min="0.1"
                            value={it.quantity}
                            onChange={(e) => setQuotedItems((prev) => prev.map((x, i) => i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x))}
                            className="w-full rounded-lg border border-kalpe-border bg-kalpe-bg px-1.5 py-1 text-right font-mono text-[11px]"
                            title="Cantidad"
                          />
                        </div>
                        <div className="col-span-4 flex items-center gap-1">
                          <input
                            type="number"
                            step="0.01"
                            value={it.saleUnitUsd}
                            onChange={(e) =>
                              setQuotedItems((prev) =>
                                prev.map((x, i) =>
                                  i === idx ? { ...x, saleUnitUsd: parseFloat(e.target.value) || 0, manualPriceOverride: true } : x
                                )
                              )
                            }
                            className="w-full rounded-lg border border-kalpe-emerald/50 bg-kalpe-bg px-1.5 py-1 text-right font-mono text-[11px] font-bold text-kalpe-emerald"
                            title="Precio Venta Unitario USD (ajuste manual aislado)"
                          />
                          <span className="shrink-0 font-mono text-[9px] text-kalpe-inkMuted" title={`Costo ref. ${formatUsd(it.unitCostUsd)}`}>
                            {it.unitCostUsd > 0 ? `+${lineMarginPct}%` : 'Man.'}
                          </span>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
              {quotedItems.some((i) => i.isUncoded || i.sku === 'SIN_CODIFICAR' || i.unitCostUsd <= 0) && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void sendUncodedToPurchases()}
                  className="flex w-full items-center justify-center gap-1.5 rounded-xl border border-kalpe-amber bg-kalpe-amber/15 py-2 text-xs font-bold text-kalpe-amber hover:bg-kalpe-amber/25"
                >
                  <Send className="h-3.5 w-3.5" /> Solicitar Cotización de Ítems sin Codificar a Compras
                </button>
              )}
            </div>
          </div>

          <Field label="Alcance comercial"><input value={desc} onChange={(e) => setDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar Propuesta</button>
          </div>
        </form>
      </ModalDialog>

      <LocationPinPickerModal
        open={mapPickerOpen}
        title="Ubicación del Cliente / Sede"
        initialAddress={clientAddress}
        initialMapsUrl={clientMapsUrl}
        onClose={() => setMapPickerOpen(false)}
        onConfirm={(picked) => {
          if (picked.address) setClientAddress(picked.address);
          setClientMapsUrl(picked.mapsUrl);
          setMapPickerOpen(false);
        }}
      />

      {/* Editable PDF Preview Modal */}
      <ModalDialog
        open={Boolean(previewOpp)}
        title={`Vista Previa PDF Editable — ${previewOpp?.proposalCode || ''}`}
        subtitle={previewOpp ? `${previewOpp.clientName} · Total ${formatUsd(previewOpp.estimatedAmountUsd)}` : ''}
        size="md"
        onClose={() => setPreviewOpp(null)}
      >
        {previewOpp && (
          <div className="space-y-3 text-xs">
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Condiciones de Pago">
                <input value={pvPaymentTerms} onChange={(e) => setPvPaymentTerms(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Vigencia / Fecha de Cierre">
                <input type="date" value={pvCloseDate} onChange={(e) => setPvCloseDate(e.target.value)} className={inputCls} />
              </Field>
            </div>
            <Field label="Alcance Comercial en PDF">
              <textarea rows={2} value={pvScope} onChange={(e) => setPvScope(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Notas / Cláusulas de la Propuesta">
              <textarea rows={2} value={pvNotes} onChange={(e) => setPvNotes(e.target.value)} className={inputCls} />
            </Field>
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 text-[11px]">
              <div><strong>Ítems incluidos:</strong> {previewOpp.quotedItems?.length || 0} líneas</div>
              <div><strong>Monto Oferta:</strong> {formatUsd(previewOpp.estimatedAmountUsd)} {previewOpp.monthlyRecurringUsd > 0 ? `· MRR ${formatUsd(previewOpp.monthlyRecurringUsd)}` : ''}</div>
            </div>
            <div className="flex flex-wrap justify-end gap-2">
              <button type="button" onClick={() => setPreviewOpp(null)} className="rounded-xl border border-kalpe-border px-3.5 py-2">Cancelar</button>
              <button type="button" disabled={busy} onClick={() => void handleConfirmPdfPrint(false)} className="rounded-xl border border-kalpe-primary px-3.5 py-2 font-bold text-kalpe-primary">Solo Imprimir PDF</button>
              <button type="button" disabled={busy} onClick={() => void handleConfirmPdfPrint(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
                <Printer className="h-3.5 w-3.5" /> Guardar y Generar PDF
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        title="Exportación de Ventas y Licitaciones"
        subtitle={`Propuestas comerciales, márgenes, MRR y pipeline activo de ${company?.name || ''}`}
        company={company}
        fileBaseName={`ventas_${company?.shortName || 'kalpe'}`}
        headers={['Código', 'Cliente', 'RIF', 'Tipo', 'Etapa', 'Monto USD', 'Costo Base USD', 'Margen %', 'MRR USD', 'Prob. %', 'Condiciones', 'Cierre Est.']}
        rows={filteredOpps.map((o) => [
          o.proposalCode,
          o.clientName,
          o.clientRif || '',
          o.opportunityType,
          o.stage,
          Number(o.estimatedAmountUsd.toFixed(2)),
          Number((o.costBaseUsd || 0).toFixed(2)),
          o.marginPercent ?? 0,
          Number((o.monthlyRecurringUsd || 0).toFixed(2)),
          o.probabilityPercent,
          o.paymentTerms || '',
          o.expectedCloseDate || '',
        ])}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />

      {/* Evaluate Purchases Quote Offers Modal */}
      <ModalDialog
        open={Boolean(evalReq)}
        title={`Evaluar Proveedores Cotizados — ${evalReq?.requestCode || ''}`}
        subtitle={evalReq ? `Cliente: ${evalReq.clientName} · Propuesta: ${evalReq.linkedProposalCode || 'Nueva'}` : ''}
        size="lg"
        onClose={() => setEvalReq(null)}
      >
        {evalReq && (
          <div className="space-y-3 text-xs">
            <div className="rounded-xl bg-kalpe-primary-soft/15 p-3 text-[11px] text-kalpe-inkMuted">
              Elige el proveedor de compra para cada ítem y ajusta manualmente el precio de venta al cliente (proceso interno de Ventas; nunca modifica costos maestros).
            </div>
            <div className="max-h-[55vh] space-y-2.5 overflow-y-auto pr-1">
              {evalReq.items.map((it, itemIdx) => {
                const key = it.tempId || it.id || `item_${itemIdx}`;
                const offersList = it.offers && it.offers.length > 0 ? it.offers : it.supplierOffers || [];
                const picked = evalSelections[key];
                return (
                  <div key={key} className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
                    <div className="font-bold">{it.description} <span className="font-mono text-kalpe-primary">×{it.quantity} {it.uom}</span></div>
                    {it.specs && <div className="text-[10px] text-kalpe-inkMuted">{it.specs}</div>}
                    <div className="flex flex-wrap gap-1.5">
                      {offersList.map((of, i) => {
                        const active = picked?.supplierName === of.supplierName && picked?.unitCostUsd === of.unitCostUsd;
                        return (
                          <button
                            key={i}
                            type="button"
                            onClick={() => {
                              const m = Math.max(0, parseFloat(marginPct) || 30);
                              setEvalSelections((prev) => ({
                                ...prev,
                                [key]: {
                                  supplierId: of.supplierId,
                                  supplierName: of.supplierName,
                                  unitCostUsd: of.unitCostUsd,
                                  saleUnitUsd: Number((of.unitCostUsd * (1 + m / 100)).toFixed(2)),
                                },
                              }));
                            }}
                            className={`rounded-xl border px-2.5 py-1.5 text-left transition ${
                              active ? 'border-kalpe-emerald bg-kalpe-emerald/15 font-bold text-kalpe-emerald' : 'border-kalpe-border bg-kalpe-surface'
                            }`}
                          >
                            <div>{of.supplierName}</div>
                            <div className="font-mono text-[11px]">Costo: {formatUsd(of.unitCostUsd)} {of.deliveryDays ? `· ${of.deliveryDays}d` : ''}</div>
                          </button>
                        );
                      })}
                    </div>
                    {picked && (
                      <div className="grid gap-2 sm:grid-cols-2 pt-1">
                        <div className="rounded-lg bg-kalpe-surface px-2.5 py-1.5">
                          <span className="text-kalpe-inkMuted">Proveedor elegido:</span> <strong>{picked.supplierName}</strong> ({formatUsd(picked.unitCostUsd)})
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="shrink-0 font-bold text-kalpe-emerald">Precio Venta USD:</span>
                          <input
                            type="number"
                            step="0.01"
                            value={picked.saleUnitUsd}
                            onChange={(e) =>
                              setEvalSelections((prev) => ({
                                ...prev,
                                [key]: { ...picked, saleUnitUsd: parseFloat(e.target.value) || 0 },
                              }))
                            }
                            className="w-28 rounded-lg border border-kalpe-emerald/50 bg-kalpe-surface px-2 py-1 text-right font-mono font-bold text-kalpe-emerald"
                          />
                        </div>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setEvalReq(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="button" disabled={busy} onClick={() => void applyEvaluatedQuoteToProposal()} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">
                Cargar Proveedores y Precios en Propuesta
              </button>
            </div>
          </div>
        )}
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar propuesta" message={`¿Eliminar ${deleteTarget?.proposalCode || ''}?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'sales_opportunities', deleteTarget.id).then(() => { onNotify('Eliminada.'); setDeleteTarget(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />
    </div>
  );
};
