import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Ban,
  CreditCard,
  Download,
  Edit3,
  Eye,
  FileText,
  Mail,
  Plus,
  Printer,
  RotateCcw,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type {
  AccountingEntry,
  ClientInvoice,
  CompanyFixedAsset,
  ErpRole,
  ErpSnapshot,
  SalesOpportunity,
  VendorInvoice,
} from '../../lib/types';
import {
  createClientInvoice,
  createGenericWorkspaceRecord,
  createVendorInvoice,
  deleteAccountingEntry,
  deleteClientInvoice,
  deleteGenericWorkspaceRecord,
  registerClientInvoiceCollection,
  registerVendorInvoicePayment,
  registerVendorInvoiceRefund,
  updateGenericWorkspaceRecord,
  updateVendorInvoice,
  voidClientInvoice,
  voidVendorInvoice,
} from '../../lib/erpService';
import {
  exportSeniatBooksCsv,
  exportSeniatRetencionTxt,
  formatBs,
  formatUsd,
  normalizeSearch,
  printClientInvoiceDocument,
  printSeniatWithholdingVoucherPdf,
  todayIso,
} from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  InlineBarChart,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  TabPills,
  inputCls,
} from '../UiPrimitives';
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

interface InvoiceDraftLine {
  description: string;
  uom: string;
  quantity: number;
  unitPriceUsd: number;
}

const COLLECTION_METHODS = ['TRANSFERENCIA', 'PAGO_MOVIL', 'ZELLE', 'EFECTIVO_USD', 'EFECTIVO_BS', 'DEPOSITO'] as const;

export const FinanceModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'ap' | 'seniat' | 'ar' | 'ledger' | 'assets'>('ap');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [seniatMonth, setSeniatMonth] = useState(todayIso().slice(0, 7));
  const [busy, setBusy] = useState(false);

  // Vendor invoice modals
  const [apModal, setApModal] = useState(false);
  const [editApTarget, setEditApTarget] = useState<VendorInvoice | null>(null);
  const [apLines, setApLines] = useState<InvoiceDraftLine[]>([]);
  const [payTarget, setPayTarget] = useState<VendorInvoice | null>(null);
  const [payAmount, setPayAmount] = useState('');
  const [payRef, setPayRef] = useState('');
  const [payVoucher, setPayVoucher] = useState('');
  const [payRecordLedger, setPayRecordLedger] = useState(true);
  const [refundTarget, setRefundTarget] = useState<VendorInvoice | null>(null);
  const [refundAmount, setRefundAmount] = useState('');
  const [refundRef, setRefundRef] = useState('');
  const [refundReason, setRefundReason] = useState('');
  const [voidApTarget, setVoidApTarget] = useState<VendorInvoice | null>(null);
  const [voidReason, setVoidReason] = useState('');
  const [seniatPreviewOpen, setSeniatPreviewOpen] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);

  // Client invoice modals (1:1 APK ClientBillingTab)
  const [arModal, setArModal] = useState(false);
  const [collectTarget, setCollectTarget] = useState<ClientInvoice | null>(null);
  const [collectAmount, setCollectAmount] = useState('');
  const [collectMethod, setCollectMethod] = useState<string>('TRANSFERENCIA');
  const [collectRef, setCollectRef] = useState('');
  const [collectRecordLedger, setCollectRecordLedger] = useState(true);
  const [voidArTarget, setVoidArTarget] = useState<ClientInvoice | null>(null);
  const [voidArReason, setVoidArReason] = useState('');
  const [delArTarget, setDelArTarget] = useState<ClientInvoice | null>(null);

  // Ledger modal
  const [ledModal, setLedModal] = useState(false);
  const [editLed, setEditLed] = useState<AccountingEntry | null>(null);
  const [delLed, setDelLed] = useState<AccountingEntry | null>(null);

  // Asset modal & Vehicle fields
  const [assetModal, setAssetModal] = useState(false);
  const [assetCategoryFilter, setAssetCategoryFilter] = useState<'TODOS' | 'VEHICULOS' | 'MOBILIARIO'>('TODOS');
  const [editAsset, setEditAsset] = useState<CompanyFixedAsset | null>(null);
  const [delAsset, setDelAsset] = useState<CompanyFixedAsset | null>(null);
  const [aPlate, setAPlate] = useState('');
  const [aVehType, setAVehType] = useState('CAMIONETA');
  const [aVehBrand, setAVehBrand] = useState('');
  const [aVehModel, setAVehModel] = useState('');
  const [aVehYear, setAVehYear] = useState('');
  const [aVehColor, setAVehColor] = useState('');
  const [aDriver, setADriver] = useState('');
  const [aOdoKm, setAOdoKm] = useState('');
  const [aInsuranceExp, setAInsuranceExp] = useState('');

  // Forms: AP
  const [apSupId, setApSupId] = useState('');
  const [apSupName, setApSupName] = useState('');
  const [apRif, setApRif] = useState('');
  const [apNum, setApNum] = useState('');
  const [apCtrl, setApCtrl] = useState('');
  const [apIssue, setApIssue] = useState(todayIso());
  const [apDue, setApDue] = useState(todayIso());
  const [apSub, setApSub] = useState('0');
  const [apIva, setApIva] = useState('0');
  const [apWhPct, setApWhPct] = useState<0 | 75 | 100>(company?.withholdingPercent ?? 75);
  const [apNotes, setApNotes] = useState('');

  // Forms: AR (Facturación Clientes)
  const [arOppId, setArOppId] = useState('');
  const [arOppCode, setArOppCode] = useState('');
  const [arClient, setArClient] = useState('');
  const [arRif, setArRif] = useState('');
  const [arNum, setArNum] = useState('');
  const [arCtrl, setArCtrl] = useState('');
  const [arIssue, setArIssue] = useState(todayIso());
  const [arDue, setArDue] = useState(todayIso());
  const [arLines, setArLines] = useState<InvoiceDraftLine[]>([]);
  const [arSubOverride, setArSubOverride] = useState('');
  const [arIvaPct, setArIvaPct] = useState<0 | 16>(16);
  const [arNotes, setArNotes] = useState('');

  // Forms: Ledger
  const [lDate, setLDate] = useState(todayIso());
  const [lType, setLType] = useState<'INGRESO' | 'EGRESO'>('EGRESO');
  const [lCat, setLCat] = useState('OPERATIVO');
  const [lConcept, setLConcept] = useState('');
  const [lRef, setLRef] = useState('');
  const [lMethod, setLMethod] = useState('TRANSFERENCIA');
  const [lAmount, setLAmount] = useState('0');
  const [lNotes, setLNotes] = useState('');

  // Forms: Fixed Asset
  const [aCode, setACode] = useState('');
  const [aName, setAName] = useState('');
  const [aCat, setACat] = useState('OFICINA');
  const [aLoc, setALoc] = useState('');
  const [aResp, setAResp] = useState('');
  const [aSerial, setASerial] = useState('');
  const [aCost, setACost] = useState('0');
  const [aStatus, setAStatus] = useState<CompanyFixedAsset['status']>('OPERATIVO');
  const [aNotes, setANotes] = useState('');

  const apList = useMemo(() => snapshot.vendorInvoices.filter((i) => i.companyId === cid), [snapshot.vendorInvoices, cid]);
  const arList = useMemo(() => snapshot.clientInvoices.filter((i) => i.companyId === cid), [snapshot.clientInvoices, cid]);
  const ledList = useMemo(() => snapshot.accountingEntries.filter((e) => e.companyId === cid), [snapshot.accountingEntries, cid]);
  const assetList = useMemo(() => snapshot.fixedAssets.filter((a) => a.companyId === cid), [snapshot.fixedAssets, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyOpps = useMemo(() => snapshot.salesOpportunities.filter((o) => o.companyId === cid), [snapshot.salesOpportunities, cid]);

  // Ventas ganadas sin facturar (1:1 APK)
  const pendingWonSales = useMemo(() => {
    const billedIds = new Set(
      arList.filter((inv) => inv.status !== 'ANULADA' && inv.salesOpportunityId).map((inv) => inv.salesOpportunityId)
    );
    const q = normalizeSearch(search);
    return companyOpps.filter(
      (opp) =>
        opp.stage === 'GANADO' &&
        !billedIds.has(opp.id) &&
        (!q || normalizeSearch(`${opp.proposalCode} ${opp.clientName} ${opp.scopeDescription}`).includes(q))
    );
  }, [companyOpps, arList, search]);

  const seniatAp = useMemo(
    () => apList.filter((i) => i.status !== 'ANULADA' && (!seniatMonth || i.issueDate.startsWith(seniatMonth))),
    [apList, seniatMonth]
  );
  const seniatAr = useMemo(
    () => arList.filter((i) => i.status !== 'ANULADA' && (!seniatMonth || i.issueDate.startsWith(seniatMonth))),
    [arList, seniatMonth]
  );

  const filteredAp = useMemo(() => {
    const q = normalizeSearch(search);
    return apList.filter((i) => {
      if (statusFilter !== 'TODOS' && i.status !== statusFilter) return false;
      return !q || normalizeSearch(`${i.invoiceNumber} ${i.supplierName} ${i.supplierRif} ${i.purchaseRequestCode}`).includes(q);
    });
  }, [apList, search, statusFilter]);

  const filteredAr = useMemo(() => {
    const q = normalizeSearch(search);
    return arList.filter((i) => {
      if (statusFilter !== 'TODOS' && i.status !== statusFilter) return false;
      return !q || normalizeSearch(`${i.invoiceNumber} ${i.controlNumber} ${i.clientName} ${i.clientRif || ''} ${i.salesProposalCode || ''} ${i.notes}`).includes(q);
    });
  }, [arList, search, statusFilter]);

  const filteredLed = useMemo(() => {
    const q = normalizeSearch(search);
    return ledList.filter((e) => {
      if (statusFilter !== 'TODOS' && e.entryType !== statusFilter) return false;
      return !q || normalizeSearch(`${e.concept} ${e.category} ${e.documentRef} ${e.notes}`).includes(q);
    });
  }, [ledList, search, statusFilter]);

  const filteredAssets = useMemo(() => {
    const q = normalizeSearch(search);
    return assetList.filter((a) => {
      if (statusFilter !== 'TODOS' && a.status !== statusFilter) return false;
      return !q || normalizeSearch(`${a.assetCode} ${a.name} ${a.category} ${a.locationArea} ${a.assignedResponsible}`).includes(q);
    });
  }, [assetList, search, statusFilter]);

  const totals = useMemo(() => {
    const apPending = apList.filter((i) => i.status !== 'ANULADA').reduce((s, i) => s + Math.max(0, i.netPayableUsd - i.paidUsd), 0);
    const arBilled = arList.filter((i) => i.status !== 'ANULADA').reduce((s, i) => s + i.totalUsd, 0);
    const arCollected = arList.filter((i) => i.status !== 'ANULADA').reduce((s, i) => s + i.collectedUsd, 0);
    const arPending = arList.filter((i) => i.status !== 'ANULADA').reduce((s, i) => s + Math.max(0, i.totalUsd - i.collectedUsd), 0);
    const income = ledList.filter((e) => e.entryType === 'INGRESO').reduce((s, e) => s + e.amountUsd, 0);
    const expense = ledList.filter((e) => e.entryType === 'EGRESO').reduce((s, e) => s + e.amountUsd, 0);
    const assetValue = assetList.filter((a) => a.status !== 'DESINCORPORADO').reduce((s, a) => s + a.acquisitionCostUsd, 0);
    return { apPending, arBilled, arCollected, arPending, income, expense, net: income - expense, assetValue };
  }, [apList, arList, ledList, assetList]);

  const arComputedSub = useMemo(() => {
    const override = parseFloat(arSubOverride);
    if (arSubOverride.trim() !== '' && Number.isFinite(override) && override >= 0) return override;
    return Number(arLines.reduce((s, l) => s + l.quantity * l.unitPriceUsd, 0).toFixed(2));
  }, [arLines, arSubOverride]);

  const openArModal = (opp?: SalesOpportunity) => {
    const stamp = String(arList.length + 1).padStart(4, '0');
    setArNum(`FAC-${new Date().getFullYear()}-${stamp}`);
    setArCtrl(`00-${stamp}`);
    setArIssue(todayIso());
    setArDue(todayIso());
    setArIvaPct(16);
    if (opp) {
      setArOppId(opp.id);
      setArOppCode(opp.proposalCode);
      setArClient(opp.clientName);
      setArRif(opp.clientRif || '');
      const oppLines: InvoiceDraftLine[] = (opp.quotedItems || []).map((q) => ({
        description: `${q.sku} — ${q.description}`,
        uom: q.uom || 'UND',
        quantity: q.quantity,
        unitPriceUsd: q.saleUnitUsd,
      }));
      if (oppLines.length > 0) {
        setArLines(oppLines);
        setArSubOverride('');
      } else {
        setArLines([{ description: opp.scopeDescription || `Servicio comercial ${opp.proposalCode}`, uom: 'SERV', quantity: 1, unitPriceUsd: opp.estimatedAmountUsd }]);
        setArSubOverride('');
      }
      setArNotes(`Facturación automática desde Ventas (${opp.proposalCode})`);
    } else {
      setArOppId('');
      setArOppCode('');
      setArClient('');
      setArRif('');
      setArLines([{ description: 'Servicio / Suministro corporativo', uom: 'SERV', quantity: 1, unitPriceUsd: 0 }]);
      setArSubOverride('');
      setArNotes('');
    }
    setArModal(true);
  };

  const openApModal = (inv?: VendorInvoice) => {
    setEditApTarget(inv || null);
    setApSupId(inv?.supplierId || '');
    setApSupName(inv?.supplierName || '');
    setApRif(inv?.supplierRif || '');
    setApNum(inv?.invoiceNumber || '');
    setApCtrl(inv?.controlNumber || '');
    setApIssue(inv?.issueDate || todayIso());
    setApDue(inv?.dueDate || todayIso());
    setApSub(String(inv?.subtotalUsd ?? 0));
    setApIva(String(inv?.ivaUsd ?? 0));
    setApWhPct((inv?.withholdingPercent ?? company?.withholdingPercent ?? 75) as 0 | 75 | 100);
    setApNotes(inv?.notes || '');
    setApLines(
      (inv?.items || []).map((it) => ({
        description: it.description,
        uom: it.uom || 'UND',
        quantity: it.quantity,
        unitPriceUsd: it.unitCostUsd,
      }))
    );
    setApModal(true);
  };

  const submitAp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const sup = snapshot.suppliers.find((s) => s.id === apSupId);
    const sub = apLines.length > 0
      ? Number(apLines.reduce((s, l) => s + l.quantity * l.unitPriceUsd, 0).toFixed(2))
      : parseFloat(apSub) || 0;
    const iva = parseFloat(apIva) || 0;
    const whUsd = Number((iva * (apWhPct / 100)).toFixed(2));
    const totalUsd = Number((sub + iva).toFixed(2));
    const netPayableUsd = Number(Math.max(0, totalUsd - whUsd).toFixed(2));
    const mappedItems = apLines
      .filter((l) => l.description.trim())
      .map((l, idx) => ({
        productId: '',
        sku: `LINE-${idx + 1}`,
        description: l.description.trim(),
        uom: l.uom || 'UND',
        quantity: l.quantity,
        unitCostUsd: l.unitPriceUsd,
        ivaPercent: 16,
      }));
    setBusy(true);
    try {
      if (editApTarget) {
        await updateVendorInvoice(db, wsId, editApTarget.id, {
          supplierId: sup?.id || editApTarget.supplierId,
          supplierName: sup?.name || apSupName,
          supplierRif: sup?.rif || apRif,
          invoiceNumber: apNum,
          controlNumber: apCtrl,
          issueDate: apIssue,
          dueDate: apDue,
          subtotalUsd: sub,
          ivaUsd: iva,
          withholdingPercent: apWhPct,
          withholdingUsd: whUsd,
          netPayableUsd: Math.max(0, Number((netPayableUsd - (editApTarget.refundUsd || 0)).toFixed(2))),
          items: mappedItems,
          notes: apNotes,
        });
        onNotify(`Factura CxP ${apNum} actualizada.`);
        setEditApTarget(null);
      } else {
        await createVendorInvoice(db, wsId, user, role, cid, bcvRate, {
          supplierId: sup?.id || '',
          supplierName: sup?.name || apSupName,
          supplierRif: sup?.rif || apRif,
          invoiceNumber: apNum,
          controlNumber: apCtrl,
          issueDate: apIssue,
          dueDate: apDue,
          subtotalUsd: sub,
          ivaUsd: iva,
          withholdingPercent: apWhPct,
          notes: apNotes,
        });
        onNotify('Factura por pagar registrada.');
      }
      setApModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando CxP', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitRefundAp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!refundTarget || !wsId) return;
    const amt = parseFloat(refundAmount);
    if (!Number.isFinite(amt) || amt <= 0) return;
    setBusy(true);
    try {
      await registerVendorInvoiceRefund(db, wsId, user, role, refundTarget, amt, refundRef, refundReason);
      onNotify(`Reintegro / Nota de Crédito de ${formatUsd(amt)} aplicado a Fac. ${refundTarget.invoiceNumber}.`);
      setRefundTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando reintegro', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitPay = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!payTarget || !wsId) return;
    const amt = parseFloat(payAmount);
    if (!Number.isFinite(amt) || amt <= 0) return;
    setBusy(true);
    try {
      await registerVendorInvoicePayment(db, wsId, user, role, payTarget, amt, payRef, {
        voucherNo: payVoucher,
        recordLedger: payRecordLedger,
        bcvRate,
      });
      onNotify('Pago aplicado correctamente.');
      setPayTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error aplicando pago', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitAr = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid || arComputedSub <= 0) {
      onNotify('Agrega al menos un concepto con monto mayor a $0.', 'error');
      return;
    }
    setBusy(true);
    try {
      await createClientInvoice(db, wsId, user, role, cid, bcvRate, {
        invoiceNumber: arNum,
        controlNumber: arCtrl,
        clientName: arClient,
        clientRif: arRif,
        issueDate: arIssue,
        dueDate: arDue,
        subtotalUsd: arComputedSub,
        ivaPercent: arIvaPct,
        notes: arNotes,
        items: arLines.map((l) => ({
          description: l.description,
          uom: l.uom,
          quantity: l.quantity,
          unitPriceUsd: l.unitPriceUsd,
        })),
        salesOpportunityId: arOppId || undefined,
        salesProposalCode: arOppCode || undefined,
      });
      onNotify('Factura a cliente emitida correctamente.');
      setArModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando factura cliente', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitCollect = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!collectTarget || !wsId) return;
    const amt = parseFloat(collectAmount);
    if (!Number.isFinite(amt) || amt <= 0) return;
    setBusy(true);
    try {
      await registerClientInvoiceCollection(
        db,
        wsId,
        user,
        role,
        collectTarget,
        amt,
        `${collectMethod}${collectRef.trim() ? `: ${collectRef.trim()}` : ''}`,
        collectRecordLedger
      );
      onNotify(collectRecordLedger ? 'Cobro registrado y asiento agregado al libro.' : 'Cobro registrado en CxC.');
      setCollectTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando cobro', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openLedForm = (entry?: AccountingEntry) => {
    setEditLed(entry || null);
    setLDate(entry?.entryDate || todayIso());
    setLType(entry?.entryType || 'EGRESO');
    setLCat(entry?.category || 'OPERATIVO');
    setLConcept(entry?.concept || '');
    setLRef(entry?.documentRef || '');
    setLMethod(entry?.paymentMethod || 'TRANSFERENCIA');
    setLAmount(String(entry?.amountUsd ?? 0));
    setLNotes(entry?.notes || '');
    setLedModal(true);
  };

  const submitLed = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const payload = {
        userId: user.uid,
        companyId: cid,
        entryDate: lDate,
        entryType: lType,
        category: lCat.trim().toUpperCase(),
        concept: lConcept.trim(),
        documentRef: lRef.trim(),
        paymentMethod: lMethod,
        amountUsd: Math.max(0.01, parseFloat(lAmount) || 0.01),
        bcvRate,
        linkedServiceId: '',
        notes: lNotes.trim(),
      };
      if (editLed) await updateGenericWorkspaceRecord(db, wsId, 'accounting_entries', editLed.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'accounting_entries', 'acc', payload);
      onNotify('Asiento guardado.');
      setLedModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando asiento', 'error');
    } finally {
      setBusy(false);
    }
  };

  const isVehicleAsset = (a: { category?: string; vehiclePlate?: string }) =>
    (a.category || '').toUpperCase().includes('VEHIC') || Boolean((a.vehiclePlate || '').trim());

  const openAssetForm = (a?: CompanyFixedAsset, presetCategory?: string) => {
    setEditAsset(a || null);
    setACode(a?.assetCode || (presetCategory === 'VEHICULO' ? `VEH-${String(assetList.filter(isVehicleAsset).length + 1).padStart(3, '0')}` : ''));
    setAName(a?.name || '');
    setACat(a?.category || presetCategory || 'OFICINA');
    setALoc(a?.locationArea || (presetCategory === 'VEHICULO' ? 'Flota Corporativa' : ''));
    setAResp(a?.assignedResponsible || '');
    setASerial(a?.brandModelSerial || '');
    setACost(String(a?.acquisitionCostUsd ?? 0));
    setAStatus(a?.status || 'OPERATIVO');
    setANotes(a?.notes || '');
    setAPlate(a?.vehiclePlate || '');
    setAVehType(a?.vehicleType || 'CAMIONETA');
    setAVehBrand(a?.vehicleBrand || '');
    setAVehModel(a?.vehicleModel || '');
    setAVehYear(a?.vehicleYear ? String(a.vehicleYear) : '');
    setAVehColor(a?.vehicleColor || '');
    setADriver(a?.defaultDriverName || '');
    setAOdoKm(a?.currentOdometerKm ? String(a.currentOdometerKm) : '');
    setAInsuranceExp(a?.insuranceExpiryDate || '');
    setAssetModal(true);
  };

  const submitAsset = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const catUpper = aCat.trim().toUpperCase() || 'OFICINA';
      const isVeh = catUpper.includes('VEHIC') || Boolean(aPlate.trim());
      const payload: Record<string, unknown> = {
        userId: user.uid,
        companyId: cid,
        assetCode: aCode.trim().toUpperCase(),
        name: aName.trim(),
        category: catUpper,
        locationArea: aLoc.trim(),
        assignedResponsible: aResp.trim() || aDriver.trim(),
        brandModelSerial: aSerial.trim() || (isVeh ? `${aVehBrand} ${aVehModel} ${aVehYear}`.trim() : ''),
        acquisitionCostUsd: Math.max(0, parseFloat(aCost) || 0),
        status: aStatus,
        notes: aNotes.trim(),
      };
      if (isVeh) {
        payload.vehiclePlate = aPlate.trim().toUpperCase().slice(0, 24);
        payload.vehicleType = aVehType.trim().slice(0, 40);
        payload.vehicleBrand = aVehBrand.trim().slice(0, 60);
        payload.vehicleModel = aVehModel.trim().slice(0, 60);
        if (aVehYear.trim()) payload.vehicleYear = Math.max(1950, Math.min(2100, parseInt(aVehYear, 10) || 2024));
        payload.vehicleColor = aVehColor.trim().slice(0, 40);
        payload.defaultDriverName = aDriver.trim().slice(0, 120);
        if (aOdoKm.trim()) payload.currentOdometerKm = Math.max(0, parseFloat(aOdoKm) || 0);
        payload.insuranceExpiryDate = aInsuranceExp.trim().slice(0, 30);
      }
      if (editAsset) await updateGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', editAsset.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', 'ast', payload);
      onNotify(isVeh ? 'Vehículo de empresa guardado (disponible en Transporte).' : 'Activo fijo guardado.');
      setAssetModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando activo'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const seniatTxtLines = useMemo(() => {
    const compRif = (company?.rif || 'J000000000').replace(/[^A-Za-z0-9]/g, '').toUpperCase();
    const period = (seniatMonth || todayIso().slice(0, 7)).replace('-', '');
    return seniatAp
      .filter((i) => i.withholdingUsd > 0)
      .map((i, idx) => {
        const supRif = (i.supplierRif || 'J000000000').replace(/[^A-Za-z0-9]/g, '').toUpperCase();
        const rate = i.bcvRate > 0 ? i.bcvRate : bcvRate;
        const totalBs = ((i.subtotalUsd + i.ivaUsd) * rate).toFixed(2);
        const baseBs = (i.subtotalUsd * rate).toFixed(2);
        const whBs = (i.withholdingUsd * rate).toFixed(2);
        const voucher = i.withholdingVoucherNo || `${period}${String(idx + 1).padStart(8, '0')}`;
        return `${compRif}\t${period}\t${i.issueDate}\tC\t01\t${supRif}\t${i.invoiceNumber}\t${i.controlNumber || '00-000000'}\t${totalBs}\t${baseBs}\t${whBs}\t0\t${voucher}\t0.00\t16.00\t0`;
      });
  }, [seniatAp, company?.rif, seniatMonth, bcvRate]);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Administración, Facturación y SENIAT"
        subtitle={`CxP, Declaraciones SENIAT (TXT/Libros), Facturación Clientes (CxC), Libro Diario y Mobiliario para ${company?.name || ''}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {tab !== 'seniat' && (
              <>
                <button type="button" onClick={() => setExportOpen(true)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"><Download className="h-3.5 w-3.5" /> Exportar Excel / PDF</button>
                <button
                  type="button"
                  data-tour-id="finance_add_fab"
                  onClick={() => {
                    if (tab === 'ap') openApModal();
                    else if (tab === 'ar') openArModal();
                    else if (tab === 'ledger') openLedForm();
                    else openAssetForm();
                  }}
                  className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
                >
                  <Plus className="h-3.5 w-3.5" /> {tab === 'ar' ? 'Emitir Factura Cliente' : 'Nuevo registro'}
                </button>
              </>
            )}
          </div>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="CxP Abiertas" value={formatUsd(totals.apPending)} helper={formatBs(totals.apPending, bcvRate)} tone={totals.apPending > 0 ? 'amber' : 'emerald'} />
        <StatTile label="Facturación Clientes (CxC)" value={formatUsd(totals.arPending)} helper={`Facturado ${formatUsd(totals.arBilled)} · Cobrado ${formatUsd(totals.arCollected)}`} tone="primary" />
        <StatTile label="Balance Libro" value={formatUsd(totals.net)} helper={`Ing ${formatUsd(totals.income)} · Egr ${formatUsd(totals.expense)}`} tone={totals.net >= 0 ? 'emerald' : 'crimson'} />
        <StatTile label="Valor Activos Fijos" value={formatUsd(totals.assetValue)} helper={`${assetList.length} bienes`} />
      </div>

      <div data-tour-id="finance_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => { setTab(id as typeof tab); setSearch(''); setStatusFilter('TODOS'); }}
          tabs={[
            { id: 'ap', label: 'Cuentas por Pagar', count: apList.length },
            { id: 'seniat', label: 'SENIAT (TXT / Libros)', count: seniatAp.length + seniatAr.length },
            { id: 'ar', label: 'Facturación Clientes (CxC)', count: arList.length },
            { id: 'ledger', label: 'Libro Contable', count: ledList.length },
            { id: 'assets', label: 'Mobiliario / Activos', count: assetList.length },
          ]}
        />
      </div>

      {tab === 'ledger' && (
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
          <InlineBarChart
            items={[
              { label: 'Total Ingresos', value: totals.income, displayValue: formatUsd(totals.income), colorClass: 'bg-kalpe-emerald' },
              { label: 'Total Egresos', value: totals.expense, displayValue: formatUsd(totals.expense), colorClass: 'bg-kalpe-crimson' },
            ]}
          />
        </div>
      )}

      {tab !== 'seniat' && (
        <div data-tour-id="finance_cxp_search_input">
          <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar factura, cliente, proveedor, RIF, concepto...">
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Todos</option>
              {tab === 'ap' && <><option value="PENDIENTE">Pendiente</option><option value="ABONADA">Abonada</option><option value="PAGADA">Pagada</option><option value="ANULADA">Anulada</option></>}
              {tab === 'ar' && <><option value="EMITIDA">Emitida</option><option value="ABONADA">Abonada</option><option value="COBRADA">Cobrada</option><option value="ANULADA">Anulada</option></>}
              {tab === 'ledger' && <><option value="INGRESO">Ingreso</option><option value="EGRESO">Egreso</option></>}
              {tab === 'assets' && <><option value="OPERATIVO">Operativo</option><option value="EN_MANTENIMIENTO">En mant.</option><option value="EN_RESGUARDO">En resguardo</option><option value="DESINCORPORADO">Desincorporado</option></>}
            </select>
          </SearchFilterBar>
        </div>
      )}

      {/* 1. AP */}
      {tab === 'ap' && (
        filteredAp.length === 0 ? <EmptyState title="Sin facturas por pagar" subtitle="Registra facturas de proveedores para controlar pagos, etapas y retenciones." /> : (
          <div className="space-y-2.5">
            {filteredAp.map((inv) => {
              const bal = Math.max(0, inv.netPayableUsd - inv.paidUsd);
              return (
                <div key={inv.id} className="flex flex-col justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 sm:flex-row sm:items-center">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-bold text-kalpe-primary">Fac. {inv.invoiceNumber}</span>
                      <StatusBadge label={inv.status} tone={inv.status === 'PAGADA' ? 'emerald' : inv.status === 'ANULADA' ? 'crimson' : 'amber'} />
                      {inv.workflowStage && <StatusBadge label={inv.workflowStage} tone="neutral" />}
                      {inv.withholdingVoucherNo && <StatusBadge label={`RET ${inv.withholdingVoucherNo}`} tone="primary" />}
                      {inv.refundUsd ? <StatusBadge label={`NC/Reintegro -${formatUsd(inv.refundUsd)}`} tone="amber" /> : null}
                    </div>
                    <div className="text-sm font-bold">{inv.supplierName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      Emisión {inv.issueDate} · Vence {inv.dueDate} · Ret. {inv.withholdingPercent}% ({formatUsd(inv.withholdingUsd)})
                      {inv.items?.length ? ` · ${inv.items.length} ítem(s)` : ''}
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="mr-2 text-right font-mono text-xs">
                      <div className="font-bold">Saldo {formatUsd(bal)}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">Neto {formatUsd(inv.netPayableUsd)} · Pag. {formatUsd(inv.paidUsd)}</div>
                    </div>
                    {inv.status !== 'ANULADA' && (
                      <>
                        <button type="button" onClick={() => openApModal(inv)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Editar Factura CxP e ítems"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button
                          type="button"
                          onClick={() => { setRefundTarget(inv); setRefundAmount(''); setRefundRef(''); setRefundReason(''); }}
                          className="flex items-center gap-1 rounded-lg border border-kalpe-amber/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-amber"
                          title="Nota de Crédito / Reintegro"
                        >
                          <RotateCcw className="h-3.5 w-3.5" /> NC / Reintegro
                        </button>
                      </>
                    )}
                    {inv.status !== 'PAGADA' && inv.status !== 'ANULADA' && (
                      <>
                        {inv.workflowStage === 'CARGADA_COMPRAS' && (
                          <button type="button" onClick={() => void updateVendorInvoice(db, wsId, inv.id, { workflowStage: 'SOLICITUD_PAGO_ADMIN' }).then(() => onNotify('Solicitud de pago enviada a Gerencia.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary">Solicitar Pago</button>
                        )}
                        {getRoleCapabilities(snapshot.workspace, user.uid, role).canPayInvoices && (
                          <>
                            <button type="button" onClick={() => { setPayTarget(inv); setPayAmount(bal.toFixed(2)); setPayRef(''); setPayVoucher(inv.withholdingVoucherNo || ''); }} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"><CreditCard className="h-3.5 w-3.5" /> Pagar / Abonar</button>
                            <button type="button" onClick={() => { setVoidApTarget(inv); setVoidReason(''); }} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Anular"><Ban className="h-3.5 w-3.5" /></button>
                          </>
                        )}
                      </>
                    )}
                    {inv.withholdingUsd > 0 && inv.status !== 'ANULADA' && (
                      <button
                        type="button"
                        onClick={() => printSeniatWithholdingVoucherPdf(inv, company, bcvRate)}
                        className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                        title="Comprobante Retención IVA SENIAT PDF"
                      >
                        <Printer className="h-3.5 w-3.5" /> Comprobante Ret. PDF
                      </button>
                    )}
                    {inv.status === 'PAGADA' && inv.workflowStage !== 'RETENCION_ENVIADA' && (
                      <button
                        type="button"
                        onClick={() => {
                          const sup = snapshot.suppliers.find((s) => s.id === inv.supplierId);
                          const email = sup?.emails?.[0] || '';
                          if (inv.withholdingUsd > 0) printSeniatWithholdingVoucherPdf(inv, company, bcvRate);
                          if (email) {
                            const subject = encodeURIComponent(`Comprobante Retención IVA Fac. ${inv.invoiceNumber} — ${company?.name || ''}`);
                            const body = encodeURIComponent(`Estimados ${inv.supplierName},\n\nAdjuntamos comprobante de retención IVA correspondiente a la factura ${inv.invoiceNumber} (${inv.issueDate}).\nMonto retenido: ${formatUsd(inv.withholdingUsd)} (${inv.withholdingPercent}%).\n\nSaludos,\n${company?.name || ''}`);
                            window.open(`mailto:${email}?subject=${subject}&body=${body}`, '_blank');
                          }
                          void updateVendorInvoice(db, wsId, inv.id, { workflowStage: 'RETENCION_ENVIADA', retencionSentAt: todayIso() })
                            .then(() => onNotify('Comprobante emitido y retención marcada como enviada.'))
                            .catch((err) => onNotify(formatFirestoreError(err), 'error'));
                        }}
                        className="flex items-center gap-1 rounded-lg border border-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-kalpe-emerald"
                      >
                        <Mail className="h-3.5 w-3.5" /> Enviar Comprobante PDF/Correo
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 2. SENIAT */}
      {tab === 'seniat' && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <div className="flex items-center gap-3">
              <Field label="Período fiscal (YYYY-MM)">
                <input type="month" value={seniatMonth} onChange={(e) => setSeniatMonth(e.target.value)} className={inputCls} />
              </Field>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setSeniatPreviewOpen(true)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2 font-bold hover:border-kalpe-primary"
              >
                <Eye className="h-3.5 w-3.5" /> Vista Previa TXT / Libros
              </button>
              <button
                type="button"
                onClick={() => {
                  const eligibleCount = seniatAp.filter((i) => i.status !== 'ANULADA' && i.withholdingUsd > 0).length;
                  if (eligibleCount === 0) {
                    onNotify(`No hay facturas con retención IVA > 0 en el período ${seniatMonth}.`, 'error');
                    return;
                  }
                  exportSeniatRetencionTxt(company, seniatAp, seniatMonth, bcvRate);
                  onNotify(`Archivo TXT Providencia 0049 generado (${eligibleCount} comprobantes).`);
                }}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
              >
                <FileText className="h-3.5 w-3.5" /> Descargar TXT Retención IVA ({seniatAp.length})
              </button>
              <button
                type="button"
                onClick={() => {
                  if (seniatAp.length === 0 && seniatAr.length === 0) {
                    onNotify(`Sin facturas registradas en Compras ni Ventas para el período ${seniatMonth}.`, 'error');
                    return;
                  }
                  exportSeniatBooksCsv('COMPRA', company, seniatAp, seniatAr, bcvRate);
                  window.setTimeout(() => {
                    exportSeniatBooksCsv('VENTA', company, seniatAp, seniatAr, bcvRate);
                  }, 500);
                  onNotify('Exportando Libros de Compras y Ventas SENIAT (.csv).');
                }}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white"
              >
                <Download className="h-3.5 w-3.5" /> Libros Compra & Venta CSV
              </button>
            </div>
          </div>

          <div className="grid gap-3 md:grid-cols-2">
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <h3 className="mb-2 font-bold">Libro de Compras del Período ({seniatAp.length})</h3>
              <div className="space-y-1.5">
                {seniatAp.slice(0, 30).map((i) => (
                  <div key={i.id} className="flex items-center justify-between gap-2 border-b border-kalpe-border py-1.5">
                    <span className="truncate">{i.issueDate} · {i.invoiceNumber} ({i.supplierName})</span>
                    <div className="flex shrink-0 items-center gap-2">
                      <span className="font-mono">Ret: {formatUsd(i.withholdingUsd)}</span>
                      {i.withholdingUsd > 0 && (
                        <button
                          type="button"
                          onClick={() => printSeniatWithholdingVoucherPdf(i, company, bcvRate)}
                          className="rounded-lg border border-kalpe-border px-2 py-1 text-[10px] font-bold hover:border-kalpe-primary"
                        >
                          Comprobante PDF
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <h3 className="mb-2 font-bold">Libro de Ventas del Período ({seniatAr.length})</h3>
              <div className="space-y-1.5">
                {seniatAr.slice(0, 20).map((i) => (
                  <div key={i.id} className="flex justify-between border-b border-kalpe-border py-1.5">
                    <span>{i.issueDate} · {i.invoiceNumber} ({i.clientName})</span>
                    <span className="font-mono">IVA: {formatUsd(i.ivaUsd)}</span>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* 3. AR — Facturación Clientes (1:1 APK ClientBillingTab) */}
      {tab === 'ar' && (
        <div className="space-y-3">
          {pendingWonSales.length > 0 && (
            <div className="space-y-2 rounded-2xl border border-kalpe-emerald/40 bg-kalpe-emerald-soft/40 p-4 text-xs">
              <div className="flex items-center gap-1.5 font-extrabold text-kalpe-emerald">
                <Sparkles className="h-4 w-4" /> Ventas Aprobadas / Ganadas por Facturar ({pendingWonSales.length})
              </div>
              <div className="space-y-2">
                {pendingWonSales.map((opp) => (
                  <div key={opp.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surface p-2.5">
                    <div className="min-w-0">
                      <div className="font-bold">{opp.proposalCode} · {opp.clientName}</div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        {opp.opportunityType} · {formatUsd(opp.estimatedAmountUsd)} ({formatBs(opp.estimatedAmountUsd, bcvRate)})
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => openArModal(opp)}
                      className="rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"
                    >
                      Facturar Venta
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {filteredAr.length === 0 ? (
            <EmptyState
              title="Sin facturas emitidas a clientes"
              subtitle="Emite facturas desde una propuesta ganada de Ventas o directamente con el botón 'Emitir Factura Cliente'."
            />
          ) : (
            <div className="space-y-2.5">
              {filteredAr.map((inv) => {
                const bal = Math.max(0, inv.totalUsd - inv.collectedUsd);
                const pct = inv.totalUsd > 0 ? Math.min(100, Math.round((inv.collectedUsd / inv.totalUsd) * 100)) : 100;
                const effRate = inv.bcvRate > 0 ? inv.bcvRate : bcvRate;
                return (
                  <div key={inv.id} className="space-y-2.5 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                    <div className="flex flex-col justify-between gap-2 sm:flex-row sm:items-start">
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono font-extrabold text-kalpe-primary">Fac. {inv.invoiceNumber}</span>
                          <StatusBadge
                            label={inv.status}
                            tone={inv.status === 'COBRADA' ? 'emerald' : inv.status === 'ANULADA' ? 'crimson' : inv.status === 'ABONADA' ? 'amber' : 'primary'}
                          />
                          {inv.salesProposalCode && <StatusBadge label={`Origen Ventas: ${inv.salesProposalCode}`} tone="emerald" />}
                        </div>
                        <div className="text-sm font-bold">{inv.clientName}</div>
                        <div className="text-[11px] text-kalpe-inkMuted">
                          Control {inv.controlNumber || 'S/N'} · RIF {inv.clientRif || '—'} · Emisión {inv.issueDate} {inv.dueDate ? `· Vence ${inv.dueDate}` : ''}
                        </div>
                      </div>
                      <div className="grid grid-cols-3 gap-4 text-right font-mono">
                        <div>
                          <div className="text-[10px] text-kalpe-inkMuted">Sub + IVA {inv.ivaPercent}%</div>
                          <div className="font-semibold">{formatUsd(inv.subtotalUsd)} + {formatUsd(inv.ivaUsd)}</div>
                        </div>
                        <div>
                          <div className="text-[10px] text-kalpe-inkMuted">Total Factura</div>
                          <div className="font-bold text-kalpe-primary">{formatUsd(inv.totalUsd)}</div>
                        </div>
                        <div>
                          <div className="text-[10px] text-kalpe-inkMuted">Saldo</div>
                          <div className={`font-bold ${bal > 0.01 && inv.status !== 'ANULADA' ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>{formatUsd(bal)}</div>
                        </div>
                      </div>
                    </div>

                    <div className="space-y-1">
                      <div className="h-1.5 w-full overflow-hidden rounded-full bg-kalpe-border">
                        <div className={`h-full ${inv.status === 'COBRADA' ? 'bg-kalpe-emerald' : 'bg-kalpe-primary'}`} style={{ width: `${pct}%` }} />
                      </div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Cobrado: {formatUsd(inv.collectedUsd)} · Equiv. Total: {formatBs(inv.totalUsd, effRate)}
                        {inv.paymentRef ? ` · Ref: ${inv.paymentRef}` : ''}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2 border-t border-kalpe-border/70 pt-2">
                      <button
                        type="button"
                        onClick={() => printClientInvoiceDocument(inv, company, bcvRate, snapshot.noteTemplates)}
                        className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                      >
                        <Printer className="h-3.5 w-3.5" /> Vista Previa PDF
                      </button>
                      {inv.status !== 'COBRADA' && inv.status !== 'ANULADA' && (
                        <>
                          <button
                            type="button"
                            onClick={() => { setCollectTarget(inv); setCollectAmount(bal.toFixed(2)); setCollectMethod('TRANSFERENCIA'); setCollectRef(''); setCollectRecordLedger(true); }}
                            className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"
                          >
                            <CreditCard className="h-3.5 w-3.5" /> Cobrar / Abonar
                          </button>
                          <button
                            type="button"
                            onClick={() => { setVoidArTarget(inv); setVoidArReason(''); }}
                            className="flex items-center gap-1 rounded-lg border border-kalpe-amber/60 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-amber"
                          >
                            <Ban className="h-3.5 w-3.5" /> Anular
                          </button>
                        </>
                      )}
                      {(inv.collectedUsd <= 0 || role === 'GERENCIA') && (
                        <button
                          type="button"
                          onClick={() => setDelArTarget(inv)}
                          className="ml-auto rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                          title="Eliminar factura"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* 4. LEDGER */}
      {tab === 'ledger' && (
        filteredLed.length === 0 ? <EmptyState title="Sin asientos contables" subtitle="Registra ingresos y egresos para el control financiero." /> : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Fecha</th><th className="px-4 py-3">Tipo</th><th className="px-4 py-3">Concepto</th><th className="px-4 py-3">Ref / Método</th><th className="px-4 py-3 text-right">USD</th><th className="px-4 py-3 text-right">Acciones</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredLed.map((e) => (
                  <tr key={e.id}>
                    <td className="px-4 py-2.5 font-mono">{e.entryDate}</td>
                    <td className="px-4 py-2.5"><StatusBadge label={e.entryType} tone={e.entryType === 'INGRESO' ? 'emerald' : 'crimson'} /></td>
                    <td className="px-4 py-2.5"><div className="font-semibold">{e.concept}</div><div className="text-[10px] text-kalpe-inkMuted">{e.category}</div></td>
                    <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{e.documentRef || '—'} · {e.paymentMethod}</td>
                    <td className={`px-4 py-2.5 text-right font-mono font-bold ${e.entryType === 'INGRESO' ? 'text-kalpe-emerald' : 'text-kalpe-crimson'}`}>{formatUsd(e.amountUsd)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="flex justify-end gap-1">
                        <button type="button" onClick={() => openLedForm(e)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => setDelLed(e)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {/* 5. ASSETS & COMPANY VEHICLES */}
      {tab === 'assets' && (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 text-xs">
            <div className="flex flex-wrap items-center gap-1.5">
              {([
                { id: 'TODOS', label: `Todos (${filteredAssets.length})` },
                { id: 'VEHICULOS', label: `Vehículos de Empresa (${filteredAssets.filter(isVehicleAsset).length})` },
                { id: 'MOBILIARIO', label: `Mobiliario y Equipos (${filteredAssets.filter((a) => !isVehicleAsset(a)).length})` },
              ] as const).map((f) => (
                <button
                  key={f.id}
                  type="button"
                  onClick={() => setAssetCategoryFilter(f.id)}
                  className={`rounded-xl px-3 py-1.5 text-[11px] font-bold transition ${
                    assetCategoryFilter === f.id
                      ? 'bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:text-kalpe-ink'
                  }`}
                >
                  {f.label}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={() => openAssetForm(undefined, 'VEHICULO')}
              className="rounded-xl bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"
            >
              + Registrar Vehículo de Empresa
            </button>
          </div>
          {(() => {
            const visibleAssets = filteredAssets.filter((a) =>
              assetCategoryFilter === 'VEHICULOS'
                ? isVehicleAsset(a)
                : assetCategoryFilter === 'MOBILIARIO'
                ? !isVehicleAsset(a)
                : true
            );
            return visibleAssets.length === 0 ? (
              <EmptyState
                title={assetCategoryFilter === 'VEHICULOS' ? 'Sin vehículos registrados para esta empresa' : 'Sin activos fijos registrados'}
                subtitle={assetCategoryFilter === 'VEHICULOS' ? 'Registra los vehículos de la empresa aquí para seleccionarlos automáticamente en Transporte.' : 'Registra mobiliario, computadoras, equipos administrativos y vehículos.'}
              />
            ) : (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {visibleAssets.map((a) => {
                  const veh = isVehicleAsset(a);
                  return (
                    <div key={a.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="font-mono text-[11px] font-bold text-kalpe-primary">{a.assetCode}</span>
                            {veh && a.vehiclePlate && (
                              <span className="rounded bg-kalpe-primary/15 px-1.5 py-0.5 font-mono text-[10px] font-extrabold text-kalpe-primary">
                                {a.vehiclePlate}
                              </span>
                            )}
                          </div>
                          <div className="text-sm font-bold">{a.name}</div>
                        </div>
                        <StatusBadge label={a.status} tone={a.status === 'OPERATIVO' ? 'emerald' : a.status === 'DESINCORPORADO' ? 'crimson' : 'amber'} />
                      </div>
                      <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                        <div>{a.category} · {a.locationArea || '—'}</div>
                        {veh && (a.vehicleBrand || a.vehicleModel || a.vehicleType) && (
                          <div className="text-kalpe-ink">
                            {[a.vehicleType, a.vehicleBrand, a.vehicleModel, a.vehicleYear, a.vehicleColor].filter(Boolean).join(' · ')}
                          </div>
                        )}
                        <div>{veh ? 'Conductor habitual' : 'Responsable'}: {a.defaultDriverName || a.assignedResponsible || '—'}</div>
                        {veh && (a.currentOdometerKm || a.insuranceExpiryDate) && (
                          <div className="text-[10px]">
                            {a.currentOdometerKm ? `Odómetro: ${a.currentOdometerKm} km` : ''}{' '}
                            {a.insuranceExpiryDate ? `· Seguro/RCV: ${a.insuranceExpiryDate}` : ''}
                          </div>
                        )}
                        <div className="font-mono font-bold text-kalpe-ink">{formatUsd(a.acquisitionCostUsd)}</div>
                      </div>
                      <div className="mt-3 flex justify-end gap-1.5">
                        <button type="button" onClick={() => openAssetForm(a)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => setDelAsset(a)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                    </div>
                  );
                })}
              </div>
            );
          })()}
        </div>
      )}

      {/* Modals (AP Create/Edit with Line Items, Pay, Refund, Void AP) */}
      <ModalDialog open={apModal} title={editApTarget ? `Editar Factura CxP — ${editApTarget.invoiceNumber}` : 'Nueva Factura por Pagar (CxP)'} size="lg" onClose={() => { setApModal(false); setEditApTarget(null); }}>
        <form onSubmit={submitAp} className="space-y-3 text-xs">
          <Field label="Proveedor">
            <select value={apSupId} onChange={(e) => { setApSupId(e.target.value); const s = snapshot.suppliers.find((x) => x.id === e.target.value); if (s) { setApSupName(s.name); setApRif(s.rif); } }} className={inputCls}>
              <option value="">-- Seleccionar o escribir --</option>
              {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Razón social *"><input required value={apSupName} onChange={(e) => setApSupName(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF"><input value={apRif} onChange={(e) => setApRif(e.target.value)} className={inputCls} /></Field>
            <Field label="Nro. Factura *"><input required value={apNum} onChange={(e) => setApNum(e.target.value)} className={inputCls} /></Field>
            <Field label="Nro. Control"><input value={apCtrl} onChange={(e) => setApCtrl(e.target.value)} className={inputCls} /></Field>
            <Field label="Emisión"><input type="date" value={apIssue} onChange={(e) => setApIssue(e.target.value)} className={inputCls} /></Field>
            <Field label="Vencimiento"><input type="date" value={apDue} onChange={(e) => setApDue(e.target.value)} className={inputCls} /></Field>
            <Field label="Subtotal USD *"><input required type="number" step="0.01" value={apSub} onChange={(e) => { setApSub(e.target.value); const sub = parseFloat(e.target.value) || 0; setApIva((sub * 0.16).toFixed(2)); }} className={inputCls} /></Field>
            <Field label="IVA USD"><input type="number" step="0.01" value={apIva} onChange={(e) => setApIva(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="flex items-center justify-between">
              <span className="font-bold">Líneas de ítems detalladas (opcional: {apLines.length})</span>
              <button
                type="button"
                onClick={() => setApLines((prev) => [...prev, { description: '', uom: 'UND', quantity: 1, unitPriceUsd: 0 }])}
                className="rounded-lg border border-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primary"
              >
                + Línea de Factura
              </button>
            </div>
            {apLines.map((line, idx) => (
              <div key={idx} className="grid items-center gap-2 sm:grid-cols-12">
                <input value={line.description} onChange={(e) => setApLines((prev) => prev.map((x, i) => (i === idx ? { ...x, description: e.target.value } : x)))} placeholder="Descripción" className={`${inputCls} sm:col-span-6`} />
                <input value={line.uom} onChange={(e) => setApLines((prev) => prev.map((x, i) => (i === idx ? { ...x, uom: e.target.value } : x)))} placeholder="UND" className={`${inputCls} sm:col-span-2`} />
                <input type="number" step="0.1" value={line.quantity} onChange={(e) => {
                  const next = apLines.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x));
                  setApLines(next);
                  const sub = next.reduce((s, l) => s + l.quantity * l.unitPriceUsd, 0);
                  setApSub(sub.toFixed(2));
                  setApIva((sub * 0.16).toFixed(2));
                }} className={`${inputCls} text-right font-mono sm:col-span-1`} />
                <input type="number" step="0.01" value={line.unitPriceUsd} onChange={(e) => {
                  const next = apLines.map((x, i) => (i === idx ? { ...x, unitPriceUsd: parseFloat(e.target.value) || 0 } : x));
                  setApLines(next);
                  const sub = next.reduce((s, l) => s + l.quantity * l.unitPriceUsd, 0);
                  setApSub(sub.toFixed(2));
                  setApIva((sub * 0.16).toFixed(2));
                }} className={`${inputCls} text-right font-mono sm:col-span-2`} />
                <button type="button" onClick={() => setApLines((prev) => prev.filter((_, i) => i !== idx))} className="justify-self-end text-kalpe-crimson sm:col-span-1"><Trash2 className="h-4 w-4" /></button>
              </div>
            ))}
          </div>
          <Field label="Retención IVA">
            <select value={apWhPct} onChange={(e) => setApWhPct(Number(e.target.value) as 0 | 75 | 100)} className={inputCls}><option value={0}>0%</option><option value={75}>75%</option><option value={100}>100%</option></select>
          </Field>
          <Field label="Notas"><input value={apNotes} onChange={(e) => setApNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => { setApModal(false); setEditApTarget(null); }} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(refundTarget)} title={`Nota de Crédito / Reintegro — Fac. ${refundTarget?.invoiceNumber || ''}`} size="sm" onClose={() => setRefundTarget(null)}>
        {refundTarget && (
          <form onSubmit={submitRefundAp} className="space-y-3 text-xs">
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-2.5">
              Proveedor: <strong>{refundTarget.supplierName}</strong> · Neto actual: <strong>{formatUsd(refundTarget.netPayableUsd)}</strong>
            </div>
            <Field label="Monto Reintegro / NC USD *"><input required type="number" step="0.01" min="0.01" value={refundAmount} onChange={(e) => setRefundAmount(e.target.value)} className={inputCls} /></Field>
            <Field label="Nro. Nota de Crédito / Ref"><input value={refundRef} onChange={(e) => setRefundRef(e.target.value)} placeholder="NC-00012" className={inputCls} /></Field>
            <Field label="Motivo *"><input required value={refundReason} onChange={(e) => setRefundReason(e.target.value)} placeholder="Devolución de mercancía / ajuste factura" className={inputCls} /></Field>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setRefundTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-amber px-4 py-2 font-bold text-slate-950">Aplicar Nota de Crédito</button>
            </div>
          </form>
        )}
      </ModalDialog>

      <ModalDialog open={seniatPreviewOpen} title={`Vista Previa SENIAT — Período ${seniatMonth}`} size="xl" onClose={() => setSeniatPreviewOpen(false)}>
        <div className="space-y-4 text-xs">
          <div className="space-y-1.5">
            <div className="flex items-center justify-between font-bold">
              <span>Archivo TXT Providencia 0049 ({seniatTxtLines.length} registros)</span>
              <button
                type="button"
                onClick={() => {
                  if (seniatTxtLines.length === 0) {
                    onNotify(`No hay facturas con retención IVA > 0 en el período ${seniatMonth}.`, 'error');
                    return;
                  }
                  exportSeniatRetencionTxt(company, seniatAp, seniatMonth, bcvRate);
                  onNotify(`Archivo TXT descargado (${seniatTxtLines.length} líneas).`);
                }}
                className="rounded-lg bg-kalpe-primary px-3 py-1 text-[11px] font-bold text-kalpe-primaryInk"
              >
                Descargar TXT
              </button>
            </div>
            <pre className="max-h-48 overflow-auto rounded-xl border border-kalpe-border bg-slate-950 p-3 font-mono text-[10px] text-emerald-300">
              {seniatTxtLines.length > 0 ? seniatTxtLines.join('\n') : 'Sin facturas con retención IVA en este período.'}
            </pre>
          </div>
          <div className="grid gap-3 md:grid-cols-2">
            <div className="rounded-xl border border-kalpe-border p-3">
              <div className="mb-1.5 font-bold">Resumen Libro de Compras ({seniatAp.length})</div>
              <div className="font-mono text-[11px]">Base: {formatUsd(seniatAp.reduce((s, i) => s + i.subtotalUsd, 0))} · IVA: {formatUsd(seniatAp.reduce((s, i) => s + i.ivaUsd, 0))} · Ret: {formatUsd(seniatAp.reduce((s, i) => s + i.withholdingUsd, 0))}</div>
            </div>
            <div className="rounded-xl border border-kalpe-border p-3">
              <div className="mb-1.5 font-bold">Resumen Libro de Ventas ({seniatAr.length})</div>
              <div className="font-mono text-[11px]">Base: {formatUsd(seniatAr.reduce((s, i) => s + i.subtotalUsd, 0))} · IVA: {formatUsd(seniatAr.reduce((s, i) => s + i.ivaUsd, 0))} · Total: {formatUsd(seniatAr.reduce((s, i) => s + i.totalUsd, 0))}</div>
            </div>
          </div>
        </div>
      </ModalDialog>

      <ModalDialog open={Boolean(payTarget)} title={`Pagar Fac. ${payTarget?.invoiceNumber || ''}`} size="sm" onClose={() => setPayTarget(null)}>
        <form onSubmit={submitPay} className="space-y-3">
          <Field label="Monto USD *"><input required type="number" step="0.01" value={payAmount} onChange={(e) => setPayAmount(e.target.value)} className={inputCls} /></Field>
          <Field label="Referencia bancaria *"><input required value={payRef} onChange={(e) => setPayRef(e.target.value)} className={inputCls} /></Field>
          <Field label="Comprobante retención IVA"><input value={payVoucher} onChange={(e) => setPayVoucher(e.target.value)} placeholder="Opcional" className={inputCls} /></Field>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={payRecordLedger} onChange={(e) => setPayRecordLedger(e.target.checked)} /> Registrar egreso en Libro Contable</label>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setPayTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 text-xs font-bold text-white">Aplicar pago</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(voidApTarget)} title={`Anular Fac. ${voidApTarget?.invoiceNumber || ''}`} size="sm" onClose={() => setVoidApTarget(null)}>
        <form onSubmit={(e) => { e.preventDefault(); if (!voidApTarget) return; setBusy(true); void voidVendorInvoice(db, wsId, user, role, voidApTarget, voidReason).then(() => { onNotify('Factura anulada.'); setVoidApTarget(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} className="space-y-3">
          <Field label="Motivo *"><input required value={voidReason} onChange={(e) => setVoidReason(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setVoidApTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">Anular</button></div>
        </form>
      </ModalDialog>

      {/* Emit Client Invoice Modal (1:1 APK) */}
      <ModalDialog open={arModal} title={arOppCode ? `Facturar Propuesta ${arOppCode}` : 'Emitir Factura a Cliente (CxC)'} size="xl" onClose={() => setArModal(false)}>
        <form onSubmit={submitAr} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Vincular Venta Ganada (opcional)">
              <select
                value={arOppId}
                onChange={(e) => {
                  const opp = companyOpps.find((o) => o.id === e.target.value);
                  if (opp) openArModal(opp);
                  else { setArOppId(''); setArOppCode(''); }
                }}
                className={inputCls}
              >
                <option value="">-- Factura directa / manual --</option>
                {pendingWonSales.map((o) => (
                  <option key={o.id} value={o.id}>{o.proposalCode} · {o.clientName} ({formatUsd(o.estimatedAmountUsd)})</option>
                ))}
              </select>
            </Field>
            <Field label="Autocompletar Cliente del Catálogo">
              <select
                value=""
                onChange={(e) => {
                  const cl = companyClients.find((c) => c.id === e.target.value);
                  if (!cl) return;
                  setArClient(cl.legalName || cl.name);
                  setArRif(cl.rif || '');
                }}
                className={inputCls}
              >
                <option value="">-- Elegir sede / cliente --</option>
                {companyClients.map((c) => (
                  <option key={c.id} value={c.id}>{c.name} ({c.rif || 'Sin RIF'})</option>
                ))}
              </select>
            </Field>
            <Field label="Razón Social / Cliente *"><input required value={arClient} onChange={(e) => setArClient(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF Cliente"><input value={arRif} onChange={(e) => setArRif(e.target.value)} placeholder="J-12345678-9" className={inputCls} /></Field>
            <Field label="Nro. Factura *"><input required value={arNum} onChange={(e) => setArNum(e.target.value)} className={inputCls} /></Field>
            <Field label="Nro. Control"><input value={arCtrl} onChange={(e) => setArCtrl(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha Emisión"><input type="date" value={arIssue} onChange={(e) => setArIssue(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha Vencimiento"><input type="date" value={arDue} onChange={(e) => setArDue(e.target.value)} className={inputCls} /></Field>
          </div>

          <div className="space-y-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
            <div className="flex items-center justify-between">
              <span className="font-bold">Conceptos / Líneas de Factura ({arLines.length})</span>
              <button
                type="button"
                onClick={() => setArLines((prev) => [...prev, { description: '', uom: 'SERV', quantity: 1, unitPriceUsd: 0 }])}
                className="rounded-lg border border-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primary"
              >
                + Agregar Concepto
              </button>
            </div>
            {arLines.map((line, idx) => (
              <div key={idx} className="grid items-center gap-2 sm:grid-cols-12">
                <input
                  value={line.description}
                  onChange={(e) => setArLines((prev) => prev.map((x, i) => (i === idx ? { ...x, description: e.target.value } : x)))}
                  placeholder="Descripción del servicio / producto"
                  className={`${inputCls} sm:col-span-6`}
                />
                <input
                  value={line.uom}
                  onChange={(e) => setArLines((prev) => prev.map((x, i) => (i === idx ? { ...x, uom: e.target.value } : x)))}
                  placeholder="UND"
                  className={`${inputCls} sm:col-span-2`}
                />
                <input
                  type="number"
                  step="0.1"
                  min="0.1"
                  value={line.quantity}
                  onChange={(e) => setArLines((prev) => prev.map((x, i) => (i === idx ? { ...x, quantity: parseFloat(e.target.value) || 0 } : x)))}
                  className={`${inputCls} text-right font-mono sm:col-span-1`}
                />
                <input
                  type="number"
                  step="0.01"
                  value={line.unitPriceUsd}
                  onChange={(e) => setArLines((prev) => prev.map((x, i) => (i === idx ? { ...x, unitPriceUsd: parseFloat(e.target.value) || 0 } : x)))}
                  className={`${inputCls} text-right font-mono sm:col-span-2`}
                />
                <button
                  type="button"
                  onClick={() => setArLines((prev) => prev.filter((_, i) => i !== idx))}
                  className="justify-self-end text-kalpe-crimson sm:col-span-1"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </div>

          <div className="grid items-end gap-3 sm:grid-cols-3">
            <Field label="Subtotal Manual Override (opcional)"><input type="number" step="0.01" value={arSubOverride} onChange={(e) => setArSubOverride(e.target.value)} placeholder="Auto según líneas" className={inputCls} /></Field>
            <Field label="Aplicar IVA">
              <select value={arIvaPct} onChange={(e) => setArIvaPct(Number(e.target.value) as 0 | 16)} className={inputCls}>
                <option value={16}>IVA 16% (Gravada)</option>
                <option value={0}>0% (Exenta / No sujeta)</option>
              </select>
            </Field>
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt p-2.5 text-right font-mono">
              <div className="text-[10px] text-kalpe-inkMuted">Base {formatUsd(arComputedSub)} + IVA {formatUsd(arComputedSub * (arIvaPct / 100))}</div>
              <div className="text-sm font-extrabold text-kalpe-primary">
                Total: {formatUsd(arComputedSub * (1 + arIvaPct / 100))}
              </div>
              <div className="text-[10px] text-kalpe-inkMuted">{formatBs(arComputedSub * (1 + arIvaPct / 100), bcvRate)}</div>
            </div>
          </div>

          <Field label="Notas / Condiciones"><input value={arNotes} onChange={(e) => setArNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setArModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Emitir Factura</button>
          </div>
        </form>
      </ModalDialog>

      {/* Collect Client Invoice Modal with Payment Instrument chips */}
      <ModalDialog open={Boolean(collectTarget)} title={`Cobrar Fac. ${collectTarget?.invoiceNumber || ''}`} size="sm" onClose={() => setCollectTarget(null)}>
        <form onSubmit={submitCollect} className="space-y-3 text-xs">
          <Field label="Monto recibido USD *"><input required type="number" step="0.01" value={collectAmount} onChange={(e) => setCollectAmount(e.target.value)} className={inputCls} /></Field>
          <Field label="Instrumento de Cobro">
            <div className="flex flex-wrap gap-1.5">
              {COLLECTION_METHODS.map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setCollectMethod(m)}
                  className={`rounded-lg border px-2 py-1 text-[10px] font-bold ${
                    collectMethod === m ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'
                  }`}
                >
                  {m.replace('_', ' ')}
                </button>
              ))}
            </div>
          </Field>
          <Field label="Referencia / Confirmación *"><input required value={collectRef} onChange={(e) => setCollectRef(e.target.value)} className={inputCls} /></Field>
          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={collectRecordLedger} onChange={(e) => setCollectRecordLedger(e.target.checked)} />
            Registrar ingreso automáticamente en Libro Contable
          </label>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setCollectTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 text-xs font-bold text-white">Registrar cobro</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(voidArTarget)} title={`Anular Fac. ${voidArTarget?.invoiceNumber || ''}`} size="sm" onClose={() => setVoidArTarget(null)}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!voidArTarget) return;
            setBusy(true);
            void voidClientInvoice(db, wsId, user, role, voidArTarget, voidArReason)
              .then(() => {
                onNotify('Factura de cliente anulada.');
                setVoidArTarget(null);
              })
              .catch((err) => onNotify(formatFirestoreError(err), 'error'))
              .finally(() => setBusy(false));
          }}
          className="space-y-3"
        >
          <Field label="Motivo de anulación *"><input required value={voidArReason} onChange={(e) => setVoidArReason(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setVoidArTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">Anular Factura</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={ledModal} title={editLed ? 'Editar Asiento' : 'Nuevo Asiento Contable'} size="md" onClose={() => setLedModal(false)}>
        <form onSubmit={submitLed} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Fecha"><input type="date" value={lDate} onChange={(e) => setLDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Tipo"><select value={lType} onChange={(e) => setLType(e.target.value as 'INGRESO' | 'EGRESO')} className={inputCls}><option value="INGRESO">Ingreso</option><option value="EGRESO">Egreso</option></select></Field>
            <Field label="Categoría"><input value={lCat} onChange={(e) => setLCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Método"><input value={lMethod} onChange={(e) => setLMethod(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Concepto *"><input required value={lConcept} onChange={(e) => setLConcept(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Referencia"><input value={lRef} onChange={(e) => setLRef(e.target.value)} className={inputCls} /></Field>
            <Field label="Monto USD *"><input required type="number" step="0.01" min="0.01" value={lAmount} onChange={(e) => setLAmount(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Notas"><input value={lNotes} onChange={(e) => setLNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setLedModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={assetModal} title={editAsset ? 'Editar Activo Fijo / Vehículo' : 'Nuevo Activo Fijo / Vehículo de Empresa'} size="lg" onClose={() => setAssetModal(false)}>
        <form onSubmit={submitAsset} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={aCode} onChange={(e) => setACode(e.target.value)} placeholder="VEH-001 / MOB-001" className={inputCls} /></Field>
            <Field label="Categoría *">
              <select value={aCat} onChange={(e) => setACat(e.target.value)} className={inputCls}>
                <option value="VEHICULO">VEHICULO (Flota de Empresa → Transporte)</option>
                <option value="OFICINA">OFICINA</option>
                <option value="MOBILIARIO">MOBILIARIO</option>
                <option value="COMPUTACION">COMPUTACION</option>
                <option value="EQUIPO DE CAMPO">EQUIPO DE CAMPO</option>
                <option value="OTRO">OTRO</option>
              </select>
            </Field>
          </div>
          <Field label="Nombre / Descripción del bien o vehículo *"><input required value={aName} onChange={(e) => setAName(e.target.value)} placeholder={aCat.toUpperCase().includes('VEHIC') ? 'Ej: Camioneta Hilux 4x4 Blanca' : 'Ej: Escritorio Ejecutivo'} className={inputCls} /></Field>

          {aCat.toUpperCase().includes('VEHIC') && (
            <div className="space-y-2.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft/15 p-3">
              <div className="font-bold text-kalpe-primary">Ficha de Vehículo de Empresa (visible automáticamente en Transporte)</div>
              <div className="grid gap-3 sm:grid-cols-3">
                <Field label="Placa *"><input required value={aPlate} onChange={(e) => setAPlate(e.target.value)} placeholder="AB123CD" className={`${inputCls} font-mono uppercase`} /></Field>
                <Field label="Tipo de Vehículo">
                  <select value={aVehType} onChange={(e) => setAVehType(e.target.value)} className={inputCls}>
                    <option value="CAMIONETA">Camioneta / Pick-up</option>
                    <option value="CAMION">Camión / 350 / NPR</option>
                    <option value="VAN">Van / Panel</option>
                    <option value="SEDAN">Sedán / Automóvil</option>
                    <option value="MOTO">Motocicleta</option>
                    <option value="OTRO">Otro</option>
                  </select>
                </Field>
                <Field label="Año"><input type="number" min="1950" max="2035" value={aVehYear} onChange={(e) => setAVehYear(e.target.value)} placeholder="2023" className={inputCls} /></Field>
                <Field label="Marca"><input value={aVehBrand} onChange={(e) => setAVehBrand(e.target.value)} placeholder="Toyota / Ford / Chevrolet" className={inputCls} /></Field>
                <Field label="Modelo"><input value={aVehModel} onChange={(e) => setAVehModel(e.target.value)} placeholder="Hilux / N300 / NPR" className={inputCls} /></Field>
                <Field label="Color"><input value={aVehColor} onChange={(e) => setAVehColor(e.target.value)} placeholder="Blanco / Plata" className={inputCls} /></Field>
                <Field label="Conductor Habitual"><input value={aDriver} onChange={(e) => setADriver(e.target.value)} placeholder="Nombre del chofer" className={inputCls} /></Field>
                <Field label="Odómetro Actual (km)"><input type="number" min="0" value={aOdoKm} onChange={(e) => setAOdoKm(e.target.value)} placeholder="0" className={inputCls} /></Field>
                <Field label="Vencimiento Seguro / RCV"><input type="date" value={aInsuranceExp} onChange={(e) => setAInsuranceExp(e.target.value)} className={inputCls} /></Field>
              </div>
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Ubicación / Sede"><input value={aLoc} onChange={(e) => setALoc(e.target.value)} className={inputCls} /></Field>
            <Field label="Responsable"><input value={aResp} onChange={(e) => setAResp(e.target.value)} className={inputCls} /></Field>
            <Field label="Marca / Serial / Chasis"><input value={aSerial} onChange={(e) => setASerial(e.target.value)} className={inputCls} /></Field>
            <Field label="Costo Adquisición USD"><input type="number" step="0.01" value={aCost} onChange={(e) => setACost(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Estado">
            <select value={aStatus} onChange={(e) => setAStatus(e.target.value as CompanyFixedAsset['status'])} className={inputCls}><option value="OPERATIVO">Operativo</option><option value="EN_MANTENIMIENTO">En mantenimiento</option><option value="EN_RESGUARDO">En resguardo</option><option value="DESINCORPORADO">Desincorporado</option></select>
          </Field>
          <Field label="Notas"><input value={aNotes} onChange={(e) => setANotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setAssetModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(delArTarget)}
        title={`Eliminar Factura ${delArTarget?.invoiceNumber || ''}`}
        message="Esta acción eliminará la factura de cliente permanentemente."
        danger
        busy={busy}
        onCancel={() => setDelArTarget(null)}
        onConfirm={() => {
          if (!delArTarget) return;
          setBusy(true);
          void deleteClientInvoice(db, wsId, user, role, delArTarget)
            .then(() => { onNotify('Factura eliminada.'); setDelArTarget(null); })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />
      <ConfirmDialog open={Boolean(delLed)} title="Eliminar asiento" message={`¿Eliminar "${delLed?.concept || ''}"?`} danger busy={busy} onCancel={() => setDelLed(null)} onConfirm={() => { if (!delLed) return; setBusy(true); void deleteAccountingEntry(db, wsId, user, role, delLed).then(() => { onNotify('Asiento eliminado.'); setDelLed(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delAsset)} title="Eliminar activo fijo" message={`¿Eliminar ${delAsset?.name || ''}?`} danger busy={busy} onCancel={() => setDelAsset(null)} onConfirm={() => { if (!delAsset) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', delAsset.id).then(() => { onNotify('Activo eliminado.'); setDelAsset(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />

      <UniversalExportModal
        open={exportOpen}
        onClose={() => setExportOpen(false)}
        title={tab === 'ap' ? 'Cuentas por Pagar (CxP)' : tab === 'ar' ? 'Facturación Clientes (CxC)' : tab === 'ledger' ? 'Libro Contable' : 'Mobiliario y Activos Fijos'}
        subtitle={`Empresa: ${company?.name || ''}`}
        fileBaseName={`finanzas_${tab}_${company?.shortName || 'kalpe'}`}
        company={company}
        headers={
          tab === 'ap'
            ? ['Factura', 'Proveedor', 'RIF', 'Emisión', 'Vence', 'Neto USD', 'Pagado', 'Reintegro', 'Estado']
            : tab === 'ar'
              ? ['Factura', 'Control', 'Cliente', 'RIF', 'Emisión', 'Total USD', 'Cobrado', 'Estado']
              : tab === 'ledger'
                ? ['Fecha', 'Tipo', 'Categoría', 'Concepto', 'Ref', 'Método', 'Monto USD']
                : ['Código', 'Nombre', 'Categoría', 'Ubicación', 'Responsable', 'Costo USD', 'Estado']
        }
        rows={
          tab === 'ap'
            ? filteredAp.map((i) => [i.invoiceNumber, i.supplierName, i.supplierRif, i.issueDate, i.dueDate, i.netPayableUsd.toFixed(2), i.paidUsd.toFixed(2), (i.refundUsd || 0).toFixed(2), i.status])
            : tab === 'ar'
              ? filteredAr.map((i) => [i.invoiceNumber, i.controlNumber, i.clientName, i.clientRif || '', i.issueDate, i.totalUsd.toFixed(2), i.collectedUsd.toFixed(2), i.status])
              : tab === 'ledger'
                ? filteredLed.map((e) => [e.entryDate, e.entryType, e.category, e.concept, e.documentRef, e.paymentMethod, e.amountUsd.toFixed(2)])
                : filteredAssets.map((a) => [a.assetCode, a.name, a.category, a.locationArea, a.assignedResponsible, a.acquisitionCostUsd.toFixed(2), a.status])
        }
        multiSheets={[
          { name: 'CxP', headers: ['Factura', 'Proveedor', 'RIF', 'Emisión', 'Vence', 'Neto USD', 'Pagado', 'Estado'], rows: filteredAp.map((i) => [i.invoiceNumber, i.supplierName, i.supplierRif, i.issueDate, i.dueDate, i.netPayableUsd.toFixed(2), i.paidUsd.toFixed(2), i.status]) },
          { name: 'Facturacion_CxC', headers: ['Factura', 'Control', 'Cliente', 'RIF', 'Emisión', 'Total USD', 'Cobrado', 'Estado'], rows: filteredAr.map((i) => [i.invoiceNumber, i.controlNumber, i.clientName, i.clientRif || '', i.issueDate, i.totalUsd.toFixed(2), i.collectedUsd.toFixed(2), i.status]) },
          { name: 'Libro_Contable', headers: ['Fecha', 'Tipo', 'Categoría', 'Concepto', 'Ref', 'Método', 'Monto USD'], rows: filteredLed.map((e) => [e.entryDate, e.entryType, e.category, e.concept, e.documentRef, e.paymentMethod, e.amountUsd.toFixed(2)]) },
          { name: 'Activos_Fijos', headers: ['Código', 'Nombre', 'Categoría', 'Ubicación', 'Responsable', 'Costo USD', 'Estado'], rows: filteredAssets.map((a) => [a.assetCode, a.name, a.category, a.locationArea, a.assignedResponsible, a.acquisitionCostUsd.toFixed(2), a.status]) },
        ]}
      />
    </div>
  );
};
