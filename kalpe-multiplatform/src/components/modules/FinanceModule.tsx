import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Ban,
  CreditCard,
  Download,
  Edit3,
  FileText,
  Plus,
  Printer,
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
  updateGenericWorkspaceRecord,
  updateVendorInvoice,
  voidClientInvoice,
  voidVendorInvoice,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  exportSeniatBooksCsv,
  exportSeniatRetencionTxt,
  formatBs,
  formatUsd,
  normalizeSearch,
  printClientInvoiceDocument,
  printSeniatWithholdingVoucherPdf,
  todayIso,
} from '../../lib/formatters';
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
  const [payTarget, setPayTarget] = useState<VendorInvoice | null>(null);
  const [payAmount, setPayAmount] = useState('');
  const [payRef, setPayRef] = useState('');
  const [payVoucher, setPayVoucher] = useState('');
  const [payRecordLedger, setPayRecordLedger] = useState(true);
  const [voidApTarget, setVoidApTarget] = useState<VendorInvoice | null>(null);
  const [voidReason, setVoidReason] = useState('');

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

  // Asset modal
  const [assetModal, setAssetModal] = useState(false);
  const [editAsset, setEditAsset] = useState<CompanyFixedAsset | null>(null);
  const [delAsset, setDelAsset] = useState<CompanyFixedAsset | null>(null);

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

  const submitAp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const sup = snapshot.suppliers.find((s) => s.id === apSupId);
    setBusy(true);
    try {
      await createVendorInvoice(db, wsId, user, role, cid, bcvRate, {
        supplierId: sup?.id || '',
        supplierName: sup?.name || apSupName,
        supplierRif: sup?.rif || apRif,
        invoiceNumber: apNum,
        controlNumber: apCtrl,
        issueDate: apIssue,
        dueDate: apDue,
        subtotalUsd: parseFloat(apSub) || 0,
        ivaUsd: parseFloat(apIva) || 0,
        withholdingPercent: apWhPct,
        notes: apNotes,
      });
      onNotify('Factura por pagar registrada.');
      setApModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando CxP', 'error');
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

  const openAssetForm = (a?: CompanyFixedAsset) => {
    setEditAsset(a || null);
    setACode(a?.assetCode || '');
    setAName(a?.name || '');
    setACat(a?.category || 'OFICINA');
    setALoc(a?.locationArea || '');
    setAResp(a?.assignedResponsible || '');
    setASerial(a?.brandModelSerial || '');
    setACost(String(a?.acquisitionCostUsd ?? 0));
    setAStatus(a?.status || 'OPERATIVO');
    setANotes(a?.notes || '');
    setAssetModal(true);
  };

  const submitAsset = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const payload = {
        userId: user.uid,
        companyId: cid,
        assetCode: aCode.trim().toUpperCase(),
        name: aName.trim(),
        category: aCat.trim().toUpperCase(),
        locationArea: aLoc.trim(),
        assignedResponsible: aResp.trim(),
        brandModelSerial: aSerial.trim(),
        acquisitionCostUsd: Math.max(0, parseFloat(aCost) || 0),
        status: aStatus,
        notes: aNotes.trim(),
      };
      if (editAsset) await updateGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', editAsset.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', 'ast', payload);
      onNotify('Activo fijo guardado.');
      setAssetModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando activo', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCsv = () => {
    if (tab === 'ap') exportRowsToCsv(`cxp_${company?.shortName}.csv`, ['Factura', 'Proveedor', 'RIF', 'Emisión', 'Vence', 'Neto USD', 'Pagado', 'Estado'], filteredAp.map((i) => [i.invoiceNumber, i.supplierName, i.supplierRif, i.issueDate, i.dueDate, i.netPayableUsd.toFixed(2), i.paidUsd.toFixed(2), i.status]));
    else if (tab === 'ar') exportRowsToCsv(`facturacion_clientes_${company?.shortName}.csv`, ['Factura', 'Control', 'Cliente', 'RIF', 'Emisión', 'Total USD', 'Cobrado', 'Estado'], filteredAr.map((i) => [i.invoiceNumber, i.controlNumber, i.clientName, i.clientRif || '', i.issueDate, i.totalUsd.toFixed(2), i.collectedUsd.toFixed(2), i.status]));
    else if (tab === 'ledger') exportRowsToCsv(`libro_${company?.shortName}.csv`, ['Fecha', 'Tipo', 'Categoría', 'Concepto', 'Ref', 'Método', 'Monto USD'], filteredLed.map((e) => [e.entryDate, e.entryType, e.category, e.concept, e.documentRef, e.paymentMethod, e.amountUsd.toFixed(2)]));
    else exportRowsToCsv(`activos_${company?.shortName}.csv`, ['Código', 'Nombre', 'Categoría', 'Ubicación', 'Responsable', 'Costo USD', 'Estado'], filteredAssets.map((a) => [a.assetCode, a.name, a.category, a.locationArea, a.assignedResponsible, a.acquisitionCostUsd.toFixed(2), a.status]));
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Administración, Facturación y SENIAT"
        subtitle={`CxP, Declaraciones SENIAT (TXT/Libros), Facturación Clientes (CxC), Libro Diario y Mobiliario para ${company?.name || ''}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {tab !== 'seniat' && (
              <>
                <button type="button" onClick={exportCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
                <button
                  type="button"
                  data-tour-id="finance_add_fab"
                  onClick={() => {
                    if (tab === 'ap') setApModal(true);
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
                    </div>
                    <div className="text-sm font-bold">{inv.supplierName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">Emisión {inv.issueDate} · Vence {inv.dueDate} · Ret. {inv.withholdingPercent}% ({formatUsd(inv.withholdingUsd)})</div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="mr-2 text-right font-mono text-xs">
                      <div className="font-bold">Saldo {formatUsd(bal)}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">Neto {formatUsd(inv.netPayableUsd)} · Pag. {formatUsd(inv.paidUsd)}</div>
                    </div>
                    {inv.status !== 'PAGADA' && inv.status !== 'ANULADA' && (
                      <>
                        {inv.workflowStage === 'CARGADA_COMPRAS' && (
                          <button type="button" onClick={() => void updateVendorInvoice(db, wsId, inv.id, { workflowStage: 'SOLICITUD_PAGO_ADMIN' }).then(() => onNotify('Solicitud de pago enviada a Gerencia.'))} className="rounded-lg border border-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary">Solicitar Pago</button>
                        )}
                        <button type="button" onClick={() => { setPayTarget(inv); setPayAmount(bal.toFixed(2)); setPayRef(''); setPayVoucher(inv.withholdingVoucherNo || ''); }} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-[11px] font-bold text-white"><CreditCard className="h-3.5 w-3.5" /> Pagar / Abonar</button>
                        <button type="button" onClick={() => { setVoidApTarget(inv); setVoidReason(''); }} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Anular"><Ban className="h-3.5 w-3.5" /></button>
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
                      <button type="button" onClick={() => void updateVendorInvoice(db, wsId, inv.id, { workflowStage: 'RETENCION_ENVIADA', retencionSentAt: todayIso() }).then(() => onNotify('Comprobante de retención marcado como enviado.'))} className="rounded-lg border border-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-kalpe-emerald">Marcar Retención Enviada</button>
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
                onClick={() => {
                  exportSeniatRetencionTxt(company, seniatAp, seniatMonth, bcvRate);
                  onNotify(`Archivo TXT Providencia 0049 generado (${seniatAp.length} facturas).`);
                }}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
              >
                <FileText className="h-3.5 w-3.5" /> Descargar TXT Retención IVA ({seniatAp.length})
              </button>
              <button
                type="button"
                onClick={() => {
                  exportSeniatBooksCsv('COMPRA', company, seniatAp, seniatAr, bcvRate);
                  exportSeniatBooksCsv('VENTA', company, seniatAp, seniatAr, bcvRate);
                  onNotify('Libros de Compras y Ventas SENIAT descargados.');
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

      {/* 5. ASSETS */}
      {tab === 'assets' && (
        filteredAssets.length === 0 ? <EmptyState title="Sin activos fijos registrados" subtitle="Registra mobiliario, computadoras y equipos administrativos." /> : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredAssets.map((a) => (
              <div key={a.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div><div className="font-mono text-[11px] font-bold text-kalpe-primary">{a.assetCode}</div><div className="text-sm font-bold">{a.name}</div></div>
                  <StatusBadge label={a.status} tone={a.status === 'OPERATIVO' ? 'emerald' : a.status === 'DESINCORPORADO' ? 'crimson' : 'amber'} />
                </div>
                <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                  <div>{a.category} · {a.locationArea || '—'}</div>
                  <div>Responsable: {a.assignedResponsible || '—'}</div>
                  <div className="font-mono font-bold text-kalpe-ink">{formatUsd(a.acquisitionCostUsd)}</div>
                </div>
                <div className="mt-3 flex justify-end gap-1.5">
                  <button type="button" onClick={() => openAssetForm(a)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDelAsset(a)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* Modals (AP, Pay, Void AP) */}
      <ModalDialog open={apModal} title="Nueva Factura por Pagar (CxP)" size="md" onClose={() => setApModal(false)}>
        <form onSubmit={submitAp} className="space-y-3">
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
          <Field label="Retención IVA">
            <select value={apWhPct} onChange={(e) => setApWhPct(Number(e.target.value) as 0 | 75 | 100)} className={inputCls}><option value={0}>0%</option><option value={75}>75%</option><option value={100}>100%</option></select>
          </Field>
          <Field label="Notas"><input value={apNotes} onChange={(e) => setApNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setApModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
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
        <form onSubmit={(e) => { e.preventDefault(); if (!voidApTarget) return; setBusy(true); void voidVendorInvoice(db, wsId, user, role, voidApTarget, voidReason).then(() => { onNotify('Factura anulada.'); setVoidApTarget(null); }).finally(() => setBusy(false)); }} className="space-y-3">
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

      <ModalDialog open={assetModal} title={editAsset ? 'Editar Activo Fijo' : 'Nuevo Activo Fijo'} size="md" onClose={() => setAssetModal(false)}>
        <form onSubmit={submitAsset} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={aCode} onChange={(e) => setACode(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={aCat} onChange={(e) => setACat(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Nombre del bien *"><input required value={aName} onChange={(e) => setAName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Ubicación"><input value={aLoc} onChange={(e) => setALoc(e.target.value)} className={inputCls} /></Field>
            <Field label="Responsable"><input value={aResp} onChange={(e) => setAResp(e.target.value)} className={inputCls} /></Field>
            <Field label="Marca / Serial"><input value={aSerial} onChange={(e) => setASerial(e.target.value)} className={inputCls} /></Field>
            <Field label="Costo USD"><input type="number" step="0.01" value={aCost} onChange={(e) => setACost(e.target.value)} className={inputCls} /></Field>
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
            .finally(() => setBusy(false));
        }}
      />
      <ConfirmDialog open={Boolean(delLed)} title="Eliminar asiento" message={`¿Eliminar "${delLed?.concept || ''}"?`} danger busy={busy} onCancel={() => setDelLed(null)} onConfirm={() => { if (!delLed) return; setBusy(true); void deleteAccountingEntry(db, wsId, user, role, delLed).then(() => { onNotify('Asiento eliminado.'); setDelLed(null); }).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delAsset)} title="Eliminar activo fijo" message={`¿Eliminar ${delAsset?.name || ''}?`} danger busy={busy} onCancel={() => setDelAsset(null)} onConfirm={() => { if (!delAsset) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'company_fixed_assets', delAsset.id).then(() => { onNotify('Activo eliminado.'); setDelAsset(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
