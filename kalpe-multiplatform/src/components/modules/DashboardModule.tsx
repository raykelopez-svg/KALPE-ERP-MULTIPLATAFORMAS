import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  BarChart3,
  Bot,
  Building2,
  CheckCircle2,
  ClipboardList,
  Download,
  FileSpreadsheet,
  FileText,
  HardHat,
  Landmark,
  Paperclip,
  Printer,
  QrCode,
  Send,
  ShoppingCart,
  Sparkles,
  Truck,
  Users,
  Wrench,
  X,
} from 'lucide-react';
import type { Company, DocumentLineItem, ErpModuleId, ErpRole, ErpSnapshot, ImportEntityType } from '../../lib/types';
import { createPurchaseRequest } from '../../lib/erpService';
import {
  type AttachedAiDocument,
  type ExecutiveAiMode,
  prepareAttachedAiDocument,
  streamExecutiveBriefing,
  type UserEnergyLevel,
} from '../../lib/aiService';
import {
  belongsToCompanyAccessRequest,
  buildInventoryPreviewSheets,
  classifyProductRubro,
  exportInventoryXlsx,
  exportRowsToCsv,
  formatBs,
  formatQty,
  formatUsd,
  getCompanyScopedWorkers,
  INVENTORY_EXPORT_GROUPS,
  type InventoryExportGroup,
  printExecutiveSummaryPdf,
  todayIso,
} from '../../lib/formatters';
import { APK_DEPARTMENT_ORDER, getAllowedNavItems } from '../AppShell';
import { CompanyLogoBadge, InlineBarChart, ModalDialog, StatTile, StatusBadge } from '../UiPrimitives';
import { buildOperationalAlerts } from '../../lib/alertsEngine';
import { UniversalExportModal, type UniversalExportDataset } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onNavigate: (id: ErpModuleId) => void;
  onRequestSwitchCompany?: (company: Company) => Promise<void>;
  onOpenQrScanner?: () => void;
  onOpenImport?: (entity: ImportEntityType) => void;
}

export const DashboardModule: React.FC<Props> = ({
  db,
  user,
  role,
  snapshot,
  onNotify,
  onNavigate,
  onOpenQrScanner,
  onOpenImport,
}) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wid = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const [creatingCriticalOc, setCreatingCriticalOc] = useState(false);

  // Multi-sheet Excel export modal state
  const [exportModalOpen, setExportModalOpen] = useState(false);
  const [universalExportOpen, setUniversalExportOpen] = useState(false);
  const [exportGroup, setExportGroup] = useState<InventoryExportGroup>('ALL_SEPARATED');
  const [previewSheetIdx, setPreviewSheetIdx] = useState(0);

  // Asesor Gerencial IA 3-en-1 modal state
  const [aiModalOpen, setAiModalOpen] = useState(false);
  const [aiMode, setAiMode] = useState<ExecutiveAiMode>('INTEGRAL_3_EN_1');
  const [aiEnergy, setAiEnergy] = useState<UserEnergyLevel>('ESTABLE');
  const [aiQuestion, setAiQuestion] = useState('');
  const [aiAttachment, setAiAttachment] = useState<AttachedAiDocument | null>(null);
  const [aiOutput, setAiOutput] = useState('');
  const [aiStreaming, setAiStreaming] = useState(false);
  const [aiError, setAiError] = useState('');

  const data = useMemo(() => {
    const products = snapshot.products.filter((p) => p.companyId === cid);
    const inventoryValue = products.reduce((s, p) => s + p.currentStock * p.averageCostUsd, 0);
    const lowStock = products.filter((p) => p.currentStock <= p.minStock);

    const notes = snapshot.deliveryNotes.filter((n) => n.companyId === cid);
    const issuedNotes = notes.filter((n) => n.status === 'EMITIDA');

    const purchases = snapshot.purchaseRequests.filter((r) => r.companyId === cid);
    const pendingPurchases = purchases.filter((r) => r.status === 'PENDIENTE');

    const vInvoices = snapshot.vendorInvoices.filter((i) => i.companyId === cid && i.status !== 'ANULADA');
    const apTotal = vInvoices.reduce((s, i) => s + Math.max(0, i.netPayableUsd - i.paidUsd), 0);
    const seniatRetainedUsd = vInvoices.reduce((s, i) => s + (i.withholdingUsd || 0), 0);

    const cInvoices = snapshot.clientInvoices.filter((i) => i.companyId === cid && i.status !== 'ANULADA');
    const arTotal = cInvoices.reduce((s, i) => s + Math.max(0, i.totalUsd - i.collectedUsd), 0);

    const ledger = snapshot.accountingEntries.filter((e) => e.companyId === cid);
    const income = ledger.filter((e) => e.entryType === 'INGRESO').reduce((s, e) => s + e.amountUsd, 0);
    const expense = ledger.filter((e) => e.entryType === 'EGRESO').reduce((s, e) => s + e.amountUsd, 0);

    const workers = getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid);
    const activeWorkers = workers.filter((w) => w.status === 'ACTIVO');
    const retiredWorkers = workers.filter((w) => w.status === 'RETIRADO');

    const machinery = snapshot.machineryAssets.filter((m) => m.companyId === cid);
    const machOk = machinery.filter((m) => m.status === 'OPERATIVA').length;
    const machRepair = machinery.filter((m) => m.status === 'POR_REPARAR').length;
    const pendingMaint = snapshot.maintenanceTasks.filter(
      (t) => t.companyId === cid && t.status === 'PENDIENTE'
    ).length;

    const trips = snapshot.transportTrips.filter((t) => t.companyId === cid);
    const activeTrips = trips.filter((t) =>
      ['PROGRAMADO', 'EN_RUTA', 'LLEGO', 'RETORNANDO'].includes(t.status)
    );

    const pendingLoans = snapshot.workerLoans.filter(
      (l) => l.status === 'PENDIENTE' && (l.hiringCompanyId === cid || l.borrowingCompanyId === cid)
    );
    const activeLoans = snapshot.workerLoans.filter(
      (l) => l.status === 'ACTIVO' && (l.hiringCompanyId === cid || l.borrowingCompanyId === cid)
    );
    const pendingInter = snapshot.interCompanyRequests.filter(
      (r) => r.status === 'PENDIENTE' && (r.sourceCompanyId === cid || r.requestingCompanyId === cid)
    );
    const pendingAccess = snapshot.accessRequests.filter(
      (r) => r.status === 'PENDIENTE' && belongsToCompanyAccessRequest(r, company, snapshot.inviteCodes)
    );

    const eppRecords = snapshot.eppRecords.filter((e) => e.companyId === cid);
    const kardexCount = snapshot.kardex.filter((k) => k.companyId === cid).length;
    const dotationsCount = snapshot.clientDotations.filter((d) => d.companyId === cid).length;
    const receptionOpen = snapshot.receptionLogs.filter(
      (r) => r.companyId === cid && r.status === 'EN_ESPERA'
    ).length;
    const supervisionsCount = snapshot.supervisions.filter((s) => s.companyId === cid).length;
    const salesOps = snapshot.salesOpportunities.filter((s) => s.companyId === cid);
    const pipelineUsd = salesOps
      .filter((s) => s.stage !== 'PERDIDO')
      .reduce((s, o) => s + (o.estimatedAmountUsd || o.monthlyRecurringUsd || 0), 0);
    const templatesCount = snapshot.noteTemplates.filter((t) => t.companyId === cid).length;
    const marketCount = snapshot.marketListings.length + snapshot.marketOrders.length;

    const rubroBuckets: Record<string, number> = {
      'Uniformes y EPP': 0,
      'Productos Limpieza': 0,
      'Materiales Limpieza': 0,
      Maquinaria: 0,
    };
    for (const p of products) {
      const r = classifyProductRubro(p);
      rubroBuckets[r.label] = (rubroBuckets[r.label] || 0) + p.currentStock * p.averageCostUsd;
    }

    const moduleBadges: Partial<Record<ErpModuleId, string>> = {
      catalogs: `${products.length} SKUs`,
      deliveries: `${issuedNotes.length} emit.`,
      transport: `${activeTrips.length} activ.`,
      group_loans: `${activeLoans.length} prést.`,
      mrp: `${dotationsCount} dot.`,
      kardex: `${kardexCount} mov.`,
      purchases: `${pendingPurchases.length} pend.`,
      market: `${marketCount} reg.`,
      finance: `${vInvoices.length} fact.`,
      operations: `${supervisionsCount} sup.`,
      epp: `${eppRecords.length} actas`,
      machinery: `${machinery.length} eq.`,
      hr: `${activeWorkers.length} act.`,
      reception: `${receptionOpen} esp.`,
      sales: `${salesOps.length} op.`,
      note_editor: `${templatesCount || 12} fmt.`,
      team: `${pendingAccess.length} sol.`,
    };

    return {
      products,
      inventoryValue,
      lowStock,
      notes,
      issuedNotes,
      purchases,
      pendingPurchases,
      apTotal,
      arTotal,
      seniatRetainedUsd,
      income,
      expense,
      activeWorkers,
      retiredWorkers,
      machinery,
      machOk,
      machRepair,
      pendingMaint,
      activeTrips,
      pendingLoans,
      activeLoans,
      pendingInter,
      pendingAccess,
      eppRecords,
      dotationsCount,
      pipelineUsd,
      rubroBuckets,
      moduleBadges,
    };
  }, [snapshot, cid, company]);

  const allowedNav = useMemo(() => getAllowedNavItems(snapshot, role), [snapshot, role]);
  const allowedIds = useMemo(() => new Set(allowedNav.map((n) => n.id)), [allowedNav]);
  const departmentSections = useMemo(
    () =>
      APK_DEPARTMENT_ORDER.filter((g) => g !== 'Principal')
        .map((group) => ({
          group,
          items: allowedNav.filter((i) => i.group === group),
        }))
        .filter((s) => s.items.length > 0),
    [allowedNav]
  );

  const operationalAlerts = useMemo(() => buildOperationalAlerts(snapshot), [snapshot]);
  const totalAlertCount = Math.max(
    operationalAlerts.length,
    data.lowStock.length +
      data.pendingPurchases.length +
      data.machRepair +
      data.pendingLoans.length +
      data.pendingInter.length +
      data.pendingAccess.length
  );

  const universalDatasets: UniversalExportDataset[] = useMemo(() => {
    if (!universalExportOpen) return [];
    return [
      {
        id: 'inventario',
        label: 'Inventario SKUs',
        headers: ['SKU', 'Descripción', 'Categoría', 'UOM', 'Stock', 'Mínimo', 'Costo USD', 'Valor USD'],
        rows: data.products.map((p) => [
          p.sku,
          p.description,
          p.category,
          p.uom,
          p.currentStock,
          p.minStock,
          p.averageCostUsd.toFixed(2),
          (p.currentStock * p.averageCostUsd).toFixed(2),
        ]),
      },
      {
        id: 'notas',
        label: 'Notas de Entrega',
        headers: ['Control', 'Tipo', 'Cliente', 'Receptor', 'Estado', 'Despacho', 'Total USD'],
        rows: data.notes.map((n) => [
          n.controlNumber,
          n.noteType || 'ENTREGA',
          n.clientName,
          n.receiverName,
          n.status,
          n.dispatchStatus || 'SIN_DESPACHO',
          n.totalUsd.toFixed(2),
        ]),
      },
      {
        id: 'compras',
        label: 'Compras / OC',
        headers: ['Código', 'Título', 'Proveedor', 'Urgencia', 'Estado', 'Total USD'],
        rows: data.purchases.map((r) => [
          r.requestCode,
          r.title,
          r.supplierName,
          r.urgency,
          r.status,
          r.totalUsd.toFixed(2),
        ]),
      },
      {
        id: 'personal',
        label: 'Personal Activo',
        headers: ['Cédula', 'Nombre', 'Cargo', 'Sede', 'Camisa', 'Pantalón', 'Bota'],
        rows: data.activeWorkers.map((w) => [
          w.cedula,
          w.fullName,
          w.role,
          w.workCenter,
          w.shirtSize || '—',
          w.pantsSize || '—',
          w.bootSize || '—',
        ]),
      },
      {
        id: 'maquinaria',
        label: 'Flota Maquinaria',
        headers: ['Código', 'Equipo', 'Categoría/Modelo', 'Sede', 'Estado'],
        rows: data.machinery.map((m) => [
          m.code,
          m.description,
          `${m.category || ''} ${m.model || ''}`.trim(),
          m.currentLocation || 'Almacén',
          m.status,
        ]),
      },
    ];
  }, [universalExportOpen, data]);

  const handleExportInventoryCsv = () => {
    exportRowsToCsv(
      `Inventario_${company?.shortName || 'Kalpe'}_${todayIso()}.csv`,
      ['SKU', 'Descripción', 'Categoría', 'UOM', 'Stock Actual', 'Stock Mínimo', 'Costo Prom USD', 'Valor USD', 'Especificaciones'],
      data.products.map((p) => [
        p.sku,
        p.description,
        p.category,
        p.uom,
        p.currentStock,
        p.minStock,
        p.averageCostUsd.toFixed(2),
        (p.currentStock * p.averageCostUsd).toFixed(2),
        p.specs || '',
      ])
    );
    onNotify(`Inventario CSV exportado (${data.products.length} SKUs).`);
  };

  const companySpecialServices = useMemo(
    () => snapshot.specialServices.filter((s) => s.companyId === cid),
    [snapshot.specialServices, cid]
  );

  const exportPreviewSheets = useMemo(
    () =>
      exportModalOpen
        ? buildInventoryPreviewSheets(
            company,
            bcvRate,
            data.products,
            data.machinery,
            companySpecialServices,
            exportGroup
          )
        : [],
    [exportModalOpen, company, bcvRate, data.products, data.machinery, companySpecialServices, exportGroup]
  );

  const handleExportXlsx = () => {
    const filename = exportInventoryXlsx(
      company,
      bcvRate,
      data.products,
      data.machinery,
      companySpecialServices,
      exportGroup
    );
    onNotify(`Archivo ${filename} exportado.`);
    setExportModalOpen(false);
  };

  const handleAttachAiFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const prepared = await prepareAttachedAiDocument(file);
      setAiAttachment(prepared);
      onNotify(`Documento adjunto: ${prepared.fileName}`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'No se pudo adjuntar archivo', 'error');
    }
  };

  const handleRunExecutiveAi = async (overrideQuestion?: string) => {
    if (!company || aiStreaming) return;
    setAiStreaming(true);
    setAiError('');
    setAiOutput('');
    try {
      await streamExecutiveBriefing({
        company,
        products: data.products,
        pendingRequests: data.pendingPurchases,
        suppliers: snapshot.suppliers,
        vendorInvoices: snapshot.vendorInvoices.filter((i) => i.companyId === cid),
        workers: data.activeWorkers,
        machineryAssets: data.machinery,
        maintenanceTasks: snapshot.maintenanceTasks.filter((t) => t.companyId === cid),
        specialServices: companySpecialServices,
        salesOpportunities: snapshot.salesOpportunities.filter((s) => s.companyId === cid),
        bcvRate,
        mode: aiMode,
        energyLevel: aiEnergy,
        customQuestion: overrideQuestion ?? aiQuestion,
        attachedDocument: aiAttachment,
        onChunk: (txt) => setAiOutput(txt),
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'No se pudo consultar al Asesor IA';
      setAiError(msg);
      onNotify(msg, 'error');
    } finally {
      setAiStreaming(false);
    }
  };

  const printAiBriefWindow = () => {
    if (!aiOutput.trim()) return;
    const win = window.open('', '_blank', 'width=860,height=720');
    if (!win) {
      window.print();
      return;
    }
    const escaped = aiOutput
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/\n/g, '<br/>');
    win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>Briefing IA — ${company?.shortName || 'Kalpe'}</title><style>body{font-family:'Plus Jakarta Sans',system-ui,sans-serif;padding:28px 36px;color:#111827;line-height:1.55;}h1{color:#1B365D;border-bottom:2px solid #1B365D;padding-bottom:8px;font-size:18px;}</style></head><body><h1>Asesor Gerencial IA — ${company?.name || 'Kalpe'} (${todayIso()})</h1><p><strong>Modo:</strong> ${aiMode} · <strong>Energía:</strong> ${aiEnergy} · <strong>Tasa BCV:</strong> Bs. ${bcvRate.toFixed(2)}</p><div>${escaped}</div><script>window.onload=()=>window.print();</script></body></html>`);
    win.document.close();
  };

  const handleGenerateCriticalPurchase = async () => {
    if (!company || !wid || data.lowStock.length === 0) return;
    setCreatingCriticalOc(true);
    try {
      const lines: DocumentLineItem[] = data.lowStock.slice(0, 35).map((p) => {
        const needed = Math.max(1, Math.ceil(Math.max(p.minStock * 2 - p.currentStock, 1)));
        const price = p.averageCostUsd > 0 ? p.averageCostUsd : 1;
        return {
          productId: p.id,
          sku: p.sku,
          description: p.description,
          uom: p.uom,
          quantity: needed,
          unitCostUsd: price,
          ivaPercent: p.ivaPercent,
        };
      });
      await createPurchaseRequest(db, wid, user, role, company, {
        title: `Reposición Stock Crítico (${todayIso()})`,
        supplierId: '',
        supplierName: 'Por Cotizar (Reposición Stock Crítico)',
        urgency: 'CRITICA',
        justification: `Generada automáticamente desde Centro de Alertas (${lines.length} SKUs bajo mínimo).`,
        items: lines,
      });
      onNotify(`Solicitud de reposición generada (${lines.length} SKUs críticos).`);
      onNavigate('purchases');
    } catch (err) {
      onNotify(`Error generando solicitud: ${(err as Error).message}`, 'error');
    } finally {
      setCreatingCriticalOc(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Executive Company Banner (1:1 Android DashboardScreen) */}
      <div className="rounded-2xl bg-gradient-to-r from-[#0F2442] via-[#1B365D] to-[#1E4E79] p-5 text-white shadow-lg">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex min-w-0 items-center gap-3.5">
            <CompanyLogoBadge
              company={company}
              fallbackName={company?.shortName || company?.name || 'Kalpe'}
              size={54}
            />
            <div className="min-w-0">
              <h2 className="truncate text-lg font-extrabold text-white">
                {company?.name || 'Sin empresa activa'}
              </h2>
              <p className="mt-0.5 text-xs text-slate-200/90">
                RIF {company?.rif || '—'} • {company?.warehouseName || 'Almacén Principal'} • Tasa BCV Bs. {bcvRate.toFixed(2)}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {company && (
              <span className="rounded-full bg-white/15 px-3 py-1 font-mono text-[11px] font-bold text-white">
                {company.withholdingAgent
                  ? `Retención IVA ${company.withholdingPercent}%`
                  : 'No Retiene IVA'}
              </span>
            )}
            <button
              type="button"
              onClick={() =>
                printExecutiveSummaryPdf(company, bcvRate, {
                  inventoryValUsd: data.inventoryValue,
                  lowStockCount: data.lowStock.length,
                  activeWorkers: data.activeWorkers.length,
                  pendingPurchases: data.pendingPurchases.length,
                  openPayablesUsd: data.apTotal,
                  openReceivablesUsd: data.arTotal,
                  machineryOperative: data.machOk,
                  machineryTotal: data.machinery.length,
                  activeTrips: data.activeTrips.length,
                  pipelineUsd: data.pipelineUsd,
                })
              }
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3 py-1.5 text-xs font-bold text-white transition hover:bg-white/25"
            >
              <Printer className="h-3.5 w-3.5" /> Dossier Ejecutivo PDF
            </button>
          </div>
        </div>

        {/* Quick Actions Strip matching APK */}
        <div data-tour-id="dashboard_quick_actions" className="mt-4 flex flex-wrap gap-2">
          <button
            type="button"
            data-tour-id="dashboard_ai_advisor_btn"
            onClick={() => setAiModalOpen(true)}
            className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#7C3AED] to-[#2563EB] px-3.5 py-2 text-xs font-extrabold text-white shadow-sm hover:opacity-95"
          >
            <Sparkles className="h-3.5 w-3.5" /> Asesor Gerencial IA (3-en-1)
          </button>
          {onOpenImport && (
            <button
              type="button"
              onClick={() => onOpenImport('PRODUCTS')}
              className="flex items-center gap-1.5 rounded-xl bg-[#0EA5E9] px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:opacity-95"
            >
              <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Archivo
            </button>
          )}
          <button
            type="button"
            data-tour-id="dashboard_export_xlsx_btn"
            onClick={() => { setPreviewSheetIdx(0); setExportModalOpen(true); }}
            className="flex items-center gap-1.5 rounded-xl bg-[#10B981] px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:opacity-95"
          >
            <Download className="h-3.5 w-3.5" /> Exportar Excel / CSV
          </button>
          <button
            type="button"
            onClick={() => setUniversalExportOpen(true)}
            className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
          >
            <Printer className="h-3.5 w-3.5" /> Reportes PDF/Excel
          </button>
          {allowedIds.has('mrp') && (
            <button
              type="button"
              onClick={() => onNavigate('mrp')}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <BarChart3 className="h-3.5 w-3.5" /> Proyección MRP
            </button>
          )}
          {allowedIds.has('deliveries') && (
            <button
              type="button"
              onClick={() => onNavigate('deliveries')}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <FileText className="h-3.5 w-3.5" /> Entregas
            </button>
          )}
          {allowedIds.has('epp') && (
            <button
              type="button"
              onClick={() => onNavigate('epp')}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <HardHat className="h-3.5 w-3.5" /> EPP y Uniformes
            </button>
          )}
          {allowedIds.has('machinery') && (
            <button
              type="button"
              onClick={() => onNavigate('machinery')}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <Wrench className="h-3.5 w-3.5" /> Maquinarias
            </button>
          )}
          {allowedIds.has('finance') && (
            <button
              type="button"
              onClick={() => onNavigate('finance')}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <Landmark className="h-3.5 w-3.5" /> Administración y Contabilidad
            </button>
          )}
          {onOpenQrScanner && (
            <button
              type="button"
              onClick={onOpenQrScanner}
              className="flex items-center gap-1.5 rounded-xl bg-white/15 px-3.5 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <QrCode className="h-3.5 w-3.5" /> Escáner QR
            </button>
          )}
        </div>
      </div>

      {/* Daily Operational Alerts Banner (1:1 ErpAlertsEngine) */}
      <div
        className={`space-y-3 rounded-2xl border p-4 ${
          totalAlertCount > 0
            ? 'border-kalpe-amber/50 bg-kalpe-amber/10'
            : 'border-kalpe-emerald/40 bg-kalpe-emerald-soft/40'
        }`}
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            {totalAlertCount > 0 ? (
              <AlertTriangle className="h-5 w-5 shrink-0 text-kalpe-amber" />
            ) : (
              <CheckCircle2 className="h-5 w-5 shrink-0 text-kalpe-emerald" />
            )}
            <div>
              <div className="text-xs font-extrabold text-kalpe-ink">
                {totalAlertCount > 0
                  ? `Centro de Alertas Diarias: ${operationalAlerts.length || totalAlertCount} alertas activas en ${company?.shortName || 'Empresa'}`
                  : `Operación al día en ${company?.shortName || 'Empresa'}`}
              </div>
              <div className="text-[11px] text-kalpe-inkMuted">
                {data.lowStock.length} stock crítico · {data.pendingPurchases.length} OC por aprobar · {data.machRepair} equipos por reparar · {data.pendingLoans.length + data.pendingInter.length} interempresa · {data.pendingAccess.length} ingresos equipo
              </div>
            </div>
          </div>
          {data.lowStock.length > 0 && allowedIds.has('purchases') && (
            <button
              type="button"
              disabled={creatingCriticalOc}
              onClick={handleGenerateCriticalPurchase}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-60"
            >
              <ShoppingCart className="h-3.5 w-3.5" />
              {creatingCriticalOc ? 'Creando OC...' : 'Crear OC Stock Crítico'}
            </button>
          )}
        </div>
        {operationalAlerts.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {operationalAlerts.slice(0, 8).map((al) => (
              <button
                key={al.id}
                type="button"
                onClick={() => onNavigate(al.moduleId)}
                className={`inline-flex items-center gap-1.5 rounded-xl border px-2.5 py-1 text-[11px] font-bold transition hover:opacity-90 ${
                  al.severity === 'CRITICA'
                    ? 'border-kalpe-crimson/50 bg-kalpe-crimson-soft text-kalpe-crimson'
                    : al.severity === 'MEDIA'
                      ? 'border-kalpe-amber/50 bg-kalpe-surface text-kalpe-amber'
                      : 'border-kalpe-primary/30 bg-kalpe-surface text-kalpe-primary'
                }`}
                title={al.detail}
              >
                <span>{al.title}</span>
              </button>
            ))}
          </div>
        )}
      </div>

      {/* 8 Clickable Executive KPI Cards */}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile
          label="Valor Inventario"
          value={formatUsd(data.inventoryValue)}
          helper={`${data.products.length} SKUs · ${formatBs(data.inventoryValue, bcvRate)}`}
          tone="primary"
          onClick={() => onNavigate('catalogs')}
        />
        <StatTile
          label="Stock Crítico"
          value={`${data.lowStock.length} ítems`}
          helper={`De ${data.products.length} códigos SKU`}
          tone={data.lowStock.length > 0 ? 'crimson' : 'emerald'}
          onClick={() => onNavigate('catalogs')}
        />
        <StatTile
          label="Notas Emitidas"
          value={String(data.issuedNotes.length)}
          helper={`${data.dotationsCount} dotaciones MRP · ${data.notes.length} totales`}
          onClick={() => onNavigate('deliveries')}
        />
        <StatTile
          label="Por Aprobar"
          value={`${data.pendingPurchases.length} órdenes`}
          helper={`${data.purchases.length} solicitudes OC`}
          tone={data.pendingPurchases.length > 0 ? 'amber' : 'emerald'}
          onClick={() => onNavigate('purchases')}
        />
        <StatTile
          label="Personal EPP"
          value={`${data.activeWorkers.length} activos`}
          helper={`${data.eppRecords.length} actas LOPCYMAT`}
          tone="emerald"
          onClick={() => onNavigate('epp')}
        />
        <StatTile
          label="Flota Equipos"
          value={`${data.machOk} / ${data.machinery.length}`}
          helper={`${data.pendingMaint} visitas pendientes · ${data.machRepair} por reparar`}
          tone="primary"
          onClick={() => onNavigate('machinery')}
        />
        <StatTile
          label="Cuentas por Pagar"
          value={formatUsd(data.apTotal)}
          helper={`CxC ${formatUsd(data.arTotal)}`}
          tone={data.apTotal > 0 ? 'amber' : 'emerald'}
          onClick={() => onNavigate('finance')}
        />
        <StatTile
          label="Retenciones SENIAT"
          value={formatUsd(data.seniatRetainedUsd)}
          helper={formatBs(data.seniatRetainedUsd, bcvRate)}
          onClick={() => onNavigate('finance')}
        />
      </div>

      {/* Exact 5 APK Departments Hub Grid */}
      <div className="space-y-4">
        <div>
          <h3 className="text-sm font-extrabold uppercase tracking-wide text-kalpe-ink">
            Departamentos y Módulos Kalpe ({allowedNav.length})
          </h3>
          <p className="text-xs text-kalpe-inkMuted">
            Estructura exacta de los 5 departamentos operativos de la aplicación
          </p>
        </div>
        <div className="grid gap-4 lg:grid-cols-2">
          {departmentSections.map((sec) => (
            <div
              key={sec.group}
              className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4"
            >
              <div className="mb-3 flex items-center justify-between border-b border-kalpe-border pb-2">
                <h4 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-primary">
                  {sec.group}
                </h4>
                <StatusBadge label={`${sec.items.length} mód.`} tone="neutral" />
              </div>
              <div className="grid gap-2 sm:grid-cols-2">
                {sec.items.map((item) => {
                  const Icon = item.icon;
                  const badge = data.moduleBadges[item.id];
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => onNavigate(item.id)}
                      className="group flex items-start gap-3 rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3 text-left transition hover:border-kalpe-primary hover:bg-kalpe-surfaceAlt/60"
                    >
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-kalpe-primary-soft text-kalpe-primary">
                        <Icon className="h-4 w-4" />
                      </div>
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between gap-1">
                          <span className="truncate text-xs font-bold text-kalpe-ink group-hover:text-kalpe-primary">
                            {item.label}
                          </span>
                          {badge && (
                            <span className="shrink-0 font-mono text-[10px] font-bold text-kalpe-inkMuted">
                              {badge}
                            </span>
                          )}
                        </div>
                        <p className="mt-0.5 line-clamp-1 text-[11px] text-kalpe-inkMuted">
                          {item.description}
                        </p>
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Visual Breakdown Charts */}
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Inventario por Rubro (USD)</h3>
            <button
              type="button"
              onClick={() => onNavigate('catalogs')}
              className="text-[11px] font-semibold text-kalpe-primary hover:underline"
            >
              Ver catálogo
            </button>
          </div>
          <InlineBarChart
            items={[
              {
                label: 'Uniformes y EPP',
                value: data.rubroBuckets['Uniformes y EPP'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Uniformes y EPP'] || 0),
                colorClass: 'bg-kalpe-primary',
              },
              {
                label: 'Productos de Limpieza',
                value: data.rubroBuckets['Productos Limpieza'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Productos Limpieza'] || 0),
                colorClass: 'bg-kalpe-emerald',
              },
              {
                label: 'Materiales de Limpieza',
                value: data.rubroBuckets['Materiales Limpieza'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Materiales Limpieza'] || 0),
                colorClass: 'bg-kalpe-amber',
              },
              {
                label: 'Maquinaria en Stock',
                value: data.rubroBuckets['Maquinaria'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Maquinaria'] || 0),
                colorClass: 'bg-slate-400',
              },
            ]}
          />
        </div>

        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Resumen Operativo y Financiero</h3>
            <span className="font-mono text-[11px] text-kalpe-inkMuted">{company?.shortName}</span>
          </div>
          <InlineBarChart
            items={[
              {
                label: 'Ingresos Libro Contable',
                value: data.income,
                displayValue: formatUsd(data.income),
                colorClass: 'bg-kalpe-emerald',
              },
              {
                label: 'Egresos Libro Contable',
                value: data.expense,
                displayValue: formatUsd(data.expense),
                colorClass: 'bg-kalpe-crimson',
              },
              {
                label: `Maquinaria Operativa (${data.machOk})`,
                value: data.machOk,
                displayValue: `${data.machOk} / ${data.machinery.length}`,
                colorClass: 'bg-kalpe-primary',
              },
              {
                label: `Personal Activo (${data.activeWorkers.length})`,
                value: data.activeWorkers.length,
                displayValue: `${data.activeWorkers.length} act. / ${data.retiredWorkers.length} ret.`,
                colorClass: 'bg-kalpe-emerald',
              },
            ]}
          />
        </div>
      </div>

      {/* Smart Alerts + Recent Activity */}
      <div className="grid gap-4 lg:grid-cols-3">
        {/* Alerts Center */}
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 text-sm font-bold">
              <AlertTriangle className="h-4 w-4 text-kalpe-amber" /> Alertas de Stock Mínimo
            </h3>
            <StatusBadge
              label={`${data.lowStock.length}`}
              tone={data.lowStock.length > 0 ? 'crimson' : 'emerald'}
            />
          </div>
          {data.lowStock.length === 0 ? (
            <p className="text-xs text-kalpe-inkMuted">
              Todos los productos de {company?.shortName} están sobre su stock mínimo.
            </p>
          ) : (
            <div className="max-h-64 space-y-2 overflow-y-auto text-xs">
              {data.lowStock.slice(0, 12).map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => onNavigate('catalogs')}
                  className="flex w-full items-center justify-between rounded-xl border border-kalpe-crimson/30 bg-kalpe-bg/50 px-3 py-2 text-left transition hover:border-kalpe-primary"
                >
                  <div className="min-w-0 pr-2">
                    <div className="truncate font-bold text-kalpe-ink">{p.description}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">{p.sku} · {p.category}</div>
                  </div>
                  <StatusBadge
                    label={`${formatQty(p.currentStock)} / ${formatQty(p.minStock)}`}
                    tone="crimson"
                  />
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Recent Delivery Notes */}
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 text-sm font-bold">
              <ClipboardList className="h-4 w-4 text-kalpe-primary" /> Últimas Notas
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('deliveries')}
              className="text-[11px] font-semibold text-kalpe-primary hover:underline"
            >
              Ver todas
            </button>
          </div>
          {data.notes.length === 0 ? (
            <p className="text-xs text-kalpe-inkMuted">Aún no hay notas emitidas para {company?.shortName}.</p>
          ) : (
            <div className="space-y-2">
              {data.notes.slice(0, 6).map((n) => (
                <div
                  key={n.id}
                  onClick={() => onNavigate('deliveries')}
                  className="flex cursor-pointer items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 hover:border-kalpe-primary/60"
                >
                  <div className="min-w-0 pr-2">
                    <div className="font-mono text-xs font-bold text-kalpe-ink">{n.controlNumber}</div>
                    <div className="truncate text-[11px] text-kalpe-inkMuted">{n.clientName}</div>
                  </div>
                  <div className="text-right">
                    <div className="font-mono text-xs font-bold">{formatUsd(n.totalUsd)}</div>
                    <StatusBadge
                      label={n.status}
                      tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Active Loans & Trips */}
        <div className="space-y-4">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-sm font-bold">
                <Users className="h-4 w-4 text-kalpe-emerald" /> Préstamos Activos
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('group_loans')}
                className="text-[11px] font-semibold text-kalpe-primary hover:underline"
              >
                Gestionar
              </button>
            </div>
            {data.activeLoans.length === 0 ? (
              <p className="text-xs text-kalpe-inkMuted">Sin personal en préstamo activo.</p>
            ) : (
              <div className="space-y-2">
                {data.activeLoans.slice(0, 4).map((l) => (
                  <div key={l.id} className="rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 text-xs">
                    <div className="font-bold">{l.workerName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      {l.hiringCompanyName} → {l.borrowingCompanyName}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-sm font-bold">
                <Truck className="h-4 w-4 text-kalpe-primary" /> Viajes Activos ({data.activeTrips.length})
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('transport')}
                className="text-[11px] font-semibold text-kalpe-primary hover:underline"
              >
                Ver rutas
              </button>
            </div>
            {data.activeTrips.length === 0 ? (
              <p className="text-xs text-kalpe-inkMuted">No hay viajes en ruta en este momento.</p>
            ) : (
              <div className="space-y-2">
                {data.activeTrips.slice(0, 3).map((t) => (
                  <div key={t.id} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 text-xs">
                    <div className="min-w-0 pr-2">
                      <div className="font-mono font-bold">{t.tripCode}</div>
                      <div className="truncate text-[11px] text-kalpe-inkMuted">{t.destinationName}</div>
                    </div>
                    <StatusBadge label={t.status} tone="primary" />
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Quick Company Group Summary with CompanyLogoBadge */}
      <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
        <div className="mb-3 flex items-center justify-between">
          <h3 className="flex items-center gap-2 text-sm font-bold">
            <Building2 className="h-4 w-4 text-kalpe-primary" /> Estado de Empresas del Grupo ({snapshot.companies.length})
          </h3>
          <button
            type="button"
            onClick={() => onNavigate('catalogs')}
            className="text-[11px] font-semibold text-kalpe-primary hover:underline"
          >
            Administrar empresas y logos
          </button>
        </div>
        <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
          {snapshot.companies.map((c) => {
            const cProds = snapshot.products.filter((p) => p.companyId === c.id).length;
            const cWorkers = snapshot.workers.filter((w) => w.companyId === c.id && w.status === 'ACTIVO').length;
            const cMach = snapshot.machineryAssets.filter((m) => m.companyId === c.id).length;
            const isAct = c.id === cid;
            return (
              <div
                key={c.id}
                className={`rounded-xl border p-3 ${
                  isAct ? 'border-kalpe-primary bg-kalpe-primary-soft/30' : 'border-kalpe-border bg-kalpe-bg/40'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2">
                    <CompanyLogoBadge company={c} size={28} />
                    <div className="truncate text-xs font-bold">{c.shortName}</div>
                  </div>
                  {isAct && <StatusBadge label="ACTIVA" tone="primary" />}
                </div>
                <div className="mt-1 truncate font-mono text-[10px] text-kalpe-inkMuted">{c.rif}</div>
                <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] text-kalpe-inkMuted">
                  <span>{cProds} SKUs</span>
                  <span>{cWorkers} pers.</span>
                  <span className="flex items-center gap-1"><Wrench className="h-3 w-3" />{cMach}</span>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      <UniversalExportModal
        open={universalExportOpen}
        title="Centro de Reportes Corporativos"
        subtitle={`Previsualiza y exporta en PDF, Excel multi-hoja o CSV — ${company?.name || ''}`}
        company={company}
        fileBaseName={`Kalpe_Reportes_${company?.shortName || 'Empresa'}`}
        datasets={universalDatasets}
        onClose={() => setUniversalExportOpen(false)}
        onNotify={onNotify}
      />

      {/* Multi-sheet Excel (.xlsx) Export Modal (1:1 APK InventoryExcelExporter) */}
      <ModalDialog
        open={exportModalOpen}
        title="Exportador Multi-Hoja Excel (.xlsx) y CSV"
        subtitle={`Selecciona el formato de libro Excel para ${company?.name || 'la empresa activa'}`}
        size="xl"
        onClose={() => setExportModalOpen(false)}
      >
        <div className="space-y-4 text-xs">
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {INVENTORY_EXPORT_GROUPS.map((g) => (
              <button
                key={g.code}
                type="button"
                onClick={() => { setExportGroup(g.code); setPreviewSheetIdx(0); }}
                className={`rounded-xl border p-3 text-left transition ${
                  exportGroup === g.code
                    ? 'border-kalpe-primary bg-kalpe-primary-soft/40'
                    : 'border-kalpe-border bg-kalpe-bg/40 hover:border-kalpe-primary/60'
                }`}
              >
                <div className="font-bold text-kalpe-ink">{g.label}</div>
                <div className="mt-0.5 line-clamp-2 text-[11px] text-kalpe-inkMuted">{g.subtitle}</div>
              </button>
            ))}
          </div>

          {exportPreviewSheets.length > 0 && (
            <div className="space-y-2 rounded-2xl border border-kalpe-border bg-kalpe-bg/40 p-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="font-bold">Vista Previa ({exportPreviewSheets.length} hoja(s))</span>
                <div className="flex flex-wrap gap-1">
                  {exportPreviewSheets.map((sh, idx) => (
                    <button
                      key={sh.sheetName}
                      type="button"
                      onClick={() => setPreviewSheetIdx(idx)}
                      className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                        previewSheetIdx === idx
                          ? 'bg-kalpe-primary text-kalpe-primaryInk'
                          : 'border border-kalpe-border bg-kalpe-surface'
                      }`}
                    >
                      {sh.sheetName} ({sh.rows.length})
                    </button>
                  ))}
                </div>
              </div>
              {(() => {
                const activeSheet = exportPreviewSheets[previewSheetIdx] || exportPreviewSheets[0];
                if (!activeSheet) return null;
                return (
                  <div className="max-h-56 overflow-auto rounded-xl border border-kalpe-border bg-kalpe-surface">
                    <table className="w-full text-left text-[11px]">
                      <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                        <tr>
                          {activeSheet.headers.map((h) => (
                            <th key={h} className="whitespace-nowrap px-2.5 py-1.5">{h}</th>
                          ))}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-kalpe-border">
                        {activeSheet.rows.slice(0, 12).map((row, ri) => (
                          <tr key={ri}>
                            {row.map((cell, ci) => (
                              <td key={ci} className="whitespace-nowrap px-2.5 py-1.5">{cell}</td>
                            ))}
                          </tr>
                        ))}
                        {activeSheet.rows.length === 0 && (
                          <tr>
                            <td colSpan={activeSheet.headers.length} className="py-6 text-center text-kalpe-inkMuted">
                              Sin registros en esta hoja para el grupo elegido.
                            </td>
                          </tr>
                        )}
                      </tbody>
                    </table>
                  </div>
                );
              })()}
            </div>
          )}

          <div className="flex flex-wrap items-center justify-end gap-2">
            <button type="button" onClick={() => setExportModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">
              Cerrar
            </button>
            <button type="button" onClick={handleExportInventoryCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-4 py-2 font-bold">
              <Download className="h-3.5 w-3.5" /> Descargar CSV Simple
            </button>
            <button type="button" onClick={handleExportXlsx} className="flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">
              <FileSpreadsheet className="h-3.5 w-3.5" /> Descargar Excel (.xlsx)
            </button>
          </div>
        </div>
      </ModalDialog>

      {/* Asesor Gerencial IA 3-en-1 Modal (1:1 APK ExecutiveAiAdvisorSheet) */}
      <ModalDialog
        open={aiModalOpen}
        title="Asesor Gerencial IA Unificado (3-en-1)"
        subtitle={`CEO Crítico + Enfoque de Energía + Ideas Frescas con datos en vivo de ${company?.shortName || 'Empresa'}`}
        size="xl"
        onClose={() => setAiModalOpen(false)}
      >
        <div className="space-y-4 text-xs">
          <div className="grid gap-3 md:grid-cols-2">
            <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Modo Estratégico</div>
              <div className="flex flex-wrap gap-1.5">
                {([
                  { id: 'INTEGRAL_3_EN_1', label: '3-en-1 Integral' },
                  { id: 'CEO_CRITICO', label: 'CEO Crítico' },
                  { id: 'ENFOQUE_ENERGIA', label: 'Enfoque Energía' },
                  { id: 'IDEAS_FRESCAS', label: '5 Ideas Frescas' },
                ] as Array<{ id: ExecutiveAiMode; label: string }>).map((m) => (
                  <button
                    key={m.id}
                    type="button"
                    onClick={() => setAiMode(m.id)}
                    className={`rounded-full px-3 py-1 font-bold transition ${
                      aiMode === m.id
                        ? 'bg-kalpe-primary text-kalpe-primaryInk'
                        : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted'
                    }`}
                  >
                    {m.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Nivel de Energía Directivo</div>
              <div className="flex flex-wrap gap-1.5">
                {([
                  { id: 'AGUDO', label: '🔴 Agudo (Alta)' },
                  { id: 'ESTABLE', label: '🟡 Estable (Media)' },
                  { id: 'AGOTADO', label: '🟢 Agotado (Baja)' },
                ] as Array<{ id: UserEnergyLevel; label: string }>).map((en) => (
                  <button
                    key={en.id}
                    type="button"
                    onClick={() => setAiEnergy(en.id)}
                    className={`rounded-full px-3 py-1 font-bold transition ${
                      aiEnergy === en.id
                        ? 'bg-kalpe-emerald text-white'
                        : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted'
                    }`}
                  >
                    {en.label}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {[
              'Auditar flujo de caja, CxP y retenciones SENIAT',
              'Plan de reposición urgente para stock crítico',
              'Prioridades operativas de flota y personal hoy',
              'Ideas frescas para subir rentabilidad comercial',
            ].map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => {
                  setAiQuestion(preset);
                  void handleRunExecutiveAi(preset);
                }}
                disabled={aiStreaming}
                className="rounded-full border border-kalpe-primary/40 bg-kalpe-primary-soft/30 px-3 py-1 text-[11px] font-semibold text-kalpe-primary hover:bg-kalpe-primary-soft/60 disabled:opacity-50"
              >
                {preset}
              </button>
            ))}
          </div>

          <div className="space-y-2">
            <textarea
              rows={2}
              value={aiQuestion}
              onChange={(e) => setAiQuestion(e.target.value)}
              placeholder="Pregunta o instrucción directa al Asesor IA (opcional — si la dejas vacía genera el briefing general en vivo)..."
              className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt p-3 text-xs text-kalpe-ink focus:border-kalpe-primary focus:outline-none"
            />
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2">
                <label className="flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 font-bold hover:border-kalpe-primary">
                  <Paperclip className="h-3.5 w-3.5 text-kalpe-primary" />
                  Adjuntar PDF / Excel / Foto
                  <input
                    type="file"
                    accept=".xlsx,.xls,.csv,.pdf,.png,.jpg,.jpeg,.webp,.txt"
                    className="hidden"
                    onChange={handleAttachAiFile}
                  />
                </label>
                {aiAttachment && (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-kalpe-primary-soft/50 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">
                    {aiAttachment.fileName}
                    <button type="button" onClick={() => setAiAttachment(null)} aria-label="Quitar adjunto">
                      <X className="h-3 w-3 text-kalpe-crimson" />
                    </button>
                  </span>
                )}
              </div>

              <div className="flex items-center gap-2">
                {aiOutput && (
                  <button
                    type="button"
                    onClick={printAiBriefWindow}
                    className="flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 font-bold"
                  >
                    <Printer className="h-3.5 w-3.5" /> Imprimir Brief
                  </button>
                )}
                <button
                  type="button"
                  disabled={aiStreaming}
                  onClick={() => void handleRunExecutiveAi()}
                  className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#7C3AED] to-[#2563EB] px-4 py-2 font-bold text-white disabled:opacity-60"
                >
                  <Send className="h-3.5 w-3.5" />
                  {aiStreaming ? 'Analizando ERP...' : 'Generar Análisis IA'}
                </button>
              </div>
            </div>
          </div>

          {aiError && (
            <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson/10 p-3 text-xs text-kalpe-crimson">
              {aiError}
            </div>
          )}

          <div className="min-h-[200px] max-h-[340px] overflow-y-auto rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-4">
            {!aiOutput && !aiStreaming ? (
              <div className="flex flex-col items-center justify-center py-10 text-center text-kalpe-inkMuted">
                <Bot className="mb-2 h-8 w-8 text-kalpe-primary" />
                <div className="font-bold text-kalpe-ink">Listo para auditar {company?.name || 'tu empresa'}</div>
                <p className="mt-1 max-w-md text-[11px]">
                  Selecciona tu nivel de energía, elige un enfoque o adjunta un presupuesto/factura/Excel y presiona «Generar Análisis IA».
                </p>
              </div>
            ) : (
              <pre className="whitespace-pre-wrap font-sans text-xs leading-relaxed text-kalpe-ink">
                {aiOutput}
                {aiStreaming ? ' ▌' : ''}
              </pre>
            )}
          </div>
        </div>
      </ModalDialog>
    </div>
  );
};
