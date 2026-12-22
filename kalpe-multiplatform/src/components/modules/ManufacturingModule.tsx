import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import jsQR from 'jsqr';
import {
  AlertTriangle,
  CheckCircle2,
  FlaskConical,
  Play,
  Plus,
  Printer,
  QrCode,
  Search,
  ShieldCheck,
  ShoppingCart,
  Trash2,
  Upload,
} from 'lucide-react';
import { formatQty, formatUsd, todayIso } from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import type { ErpRole, ErpSnapshot, Product } from '../../lib/types';
import {
  allocateBatchesFefo,
  calculateBomTheoreticalCost,
  convertToBaseQty,
  detectChemicalIncompatibilities,
  requiresScrapDeviationReason,
  type BomFormula,
  type BomIngredient,
  type InventoryBatch,
  type ProductionOrder,
  type QaInspection,
} from '../../types/industrial';
import {
  completeProductionOrderAtomic,
  createProductionOrderRecord,
  generateMrpShortagePurchaseRequest,
  printManufacturingOrderDocument,
  printRecallTraceabilityDocument,
  recordQaInspectionAtomic,
  saveBomFormula,
  startProductionOrderAtomic,
  uploadIndustrialPdf,
} from '../../services/industrialService';
import {
  EmptyState,
  Field,
  ModalDialog,
  SectionHeader,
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

export const ManufacturingModule: React.FC<Props> = ({
  db,
  user,
  snapshot,
  onNotify,
}) => {
  const wsId = snapshot.workspace?.id || '';
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const today = todayIso();

  const [tab, setTab] = useState<'bom' | 'orders' | 'qa' | 'recall'>('bom');
  const [busy, setBusy] = useState(false);

  const products = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );
  const productsById = useMemo(() => {
    const map: Record<string, Product> = {};
    for (const p of products) map[p.id] = p;
    return map;
  }, [products]);
  const warehouses = useMemo(
    () => (snapshot.warehouses || []).filter((w) => w.companyId === cid),
    [snapshot.warehouses, cid]
  );
  const batches = useMemo(
    () => (snapshot.inventoryBatches || []).filter((b) => b.companyId === cid),
    [snapshot.inventoryBatches, cid]
  );
  const boms = useMemo(
    () => (snapshot.bomFormulas || []).filter((b) => b.companyId === cid),
    [snapshot.bomFormulas, cid]
  );
  const bomsById = useMemo(() => {
    const map: Record<string, BomFormula> = {};
    for (const b of boms) map[b.id] = b;
    return map;
  }, [boms]);
  const orders = useMemo(
    () => (snapshot.productionOrders || []).filter((o) => o.companyId === cid),
    [snapshot.productionOrders, cid]
  );
  const qaList = useMemo(
    () => (snapshot.qaInspections || []).filter((q) => q.companyId === cid),
    [snapshot.qaInspections, cid]
  );
  const quarantineBatches = useMemo(
    () => batches.filter((b) => b.qaStatus === 'CUARENTENA' && Number(b.availableQty || 0) > 0),
    [batches]
  );

  // BOM modal state
  const [bomModal, setBomModal] = useState(false);
  const [editBom, setEditBom] = useState<BomFormula | null>(null);
  const [bomCode, setBomCode] = useState('BOM-001');
  const [bomVer, setBomVer] = useState('1');
  const [bomOutProdId, setBomOutProdId] = useState('');
  const [bomOutQty, setBomOutQty] = useState('100');
  const [bomOutUom, setBomOutUom] = useState('L');
  const [bomYieldPct, setBomYieldPct] = useState('98');
  const [bomLabor, setBomLabor] = useState('0');
  const [bomOverhead, setBomOverhead] = useState('0');
  const [bomSteps, setBomSteps] = useState('');
  const [bomPpe, setBomPpe] = useState('');
  const [bomIngredients, setBomIngredients] = useState<BomIngredient[]>([]);
  const [ingProdId, setIngProdId] = useState('');
  const [ingQty, setIngQty] = useState('10');
  const [ingUom, setIngUom] = useState('KG');
  const [ingScrap, setIngScrap] = useState('2');

  // Create OP modal
  const [opModal, setOpModal] = useState(false);
  const [opBomId, setOpBomId] = useState('');
  const [opSrcWhId, setOpSrcWhId] = useState('');
  const [opTgtWhId, setOpTgtWhId] = useState('');
  const [opPlannedQty, setOpPlannedQty] = useState('100');
  const [opBatchCode, setOpBatchCode] = useState('');
  const [opExpDate, setOpExpDate] = useState('');
  const [opOperator, setOpOperator] = useState(user.displayName || user.email || '');
  const [opNotes, setOpNotes] = useState('');

  // Complete OP modal
  const [compOp, setCompOp] = useState<ProductionOrder | null>(null);
  const [compActualQty, setCompActualQty] = useState('');
  const [compScrapQty, setCompScrapQty] = useState('0');
  const [compLabor, setCompLabor] = useState('0');
  const [compOverhead, setCompOverhead] = useState('0');
  const [compReason, setCompReason] = useState('');
  const [compToQa, setCompToQa] = useState(true);
  const [compExpDate, setCompExpDate] = useState('');

  // QA Inspection modal
  const [qaBatch, setQaBatch] = useState<InventoryBatch | null>(null);
  const [qaCode, setQaCode] = useState('');
  const [qaParam, setQaParam] = useState('pH / Viscosidad / Pureza');
  const [qaSpec, setQaSpec] = useState('6.5 - 7.5 / Conforme');
  const [qaMeasured, setQaMeasured] = useState('7.0 / Conforme');
  const [qaPassed, setQaPassed] = useState(true);
  const [qaDecision, setQaDecision] = useState<'APROBADO' | 'RETENIDO' | 'RECHAZADO'>('APROBADO');
  const [qaCoaFile, setQaCoaFile] = useState<File | null>(null);
  const [qaNotes, setQaNotes] = useState('');

  // Recall 360 state
  const [recallQuery, setRecallQuery] = useState('');
  const [recallExecutedQuery, setRecallExecutedQuery] = useState('');

  const bomWarnings = useMemo(
    () => detectChemicalIncompatibilities(bomIngredients, productsById),
    [bomIngredients, productsById]
  );

  const openBomEditor = (existing?: BomFormula | null) => {
    setEditBom(existing || null);
    const defaultProd = products[0];
    setBomCode(existing?.bomCode || `BOM-${String(boms.length + 1).padStart(3, '0')}`);
    setBomVer(String(existing?.version || 1));
    setBomOutProdId(existing?.outputProductId || defaultProd?.id || '');
    setBomOutQty(String(existing?.outputQty || 100));
    setBomOutUom(existing?.outputUom || defaultProd?.baseUom || defaultProd?.uom || 'L');
    setBomYieldPct(String(existing?.expectedYieldPercent || 98));
    setBomLabor(String(existing?.estimatedLaborCostUsd || 0));
    setBomOverhead(String(existing?.estimatedOverheadCostUsd || 0));
    setBomSteps((existing?.processSteps || []).join('\n'));
    setBomPpe(existing?.safetyPpeNotes || '');
    setBomIngredients(existing?.ingredients ? [...existing.ingredients] : []);
    setIngProdId(defaultProd?.id || '');
    setIngUom(defaultProd?.baseUom || defaultProd?.uom || 'KG');
    setBomModal(true);
  };

  const openCreateOpModal = (presetBom?: BomFormula) => {
    const b = presetBom || boms[0];
    if (!b || warehouses.length === 0) {
      onNotify('Crea primero al menos una Fórmula BOM y un Almacén.', 'error');
      return;
    }
    setOpBomId(b.id);
    setOpSrcWhId(warehouses[0]?.id || '');
    setOpTgtWhId((warehouses[1] || warehouses[0])?.id || '');
    setOpPlannedQty(String(b.outputQty || 100));
    setOpBatchCode(`PT-${String(Date.now()).slice(-5)}`);
    setOpExpDate('');
    setOpNotes('');
    setOpModal(true);
  };

  const handleSaveBom = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const outProd = productsById[bomOutProdId];
    if (!outProd || bomIngredients.length === 0) {
      onNotify('Selecciona el producto de salida y al menos un ingrediente.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveBomFormula(db, wsId, user, cid, {
        id: editBom?.id,
        bomCode,
        version: Math.max(1, Number(bomVer) || 1),
        outputProductId: outProd.id,
        outputSku: outProd.sku,
        outputName: outProd.description,
        outputQty: Math.max(0.01, Number(bomOutQty) || 1),
        outputUom: bomOutUom,
        expectedYieldPercent: Math.max(1, Math.min(100, Number(bomYieldPct) || 98)),
        estimatedLaborCostUsd: Math.max(0, Number(bomLabor) || 0),
        estimatedOverheadCostUsd: Math.max(0, Number(bomOverhead) || 0),
        ingredients: bomIngredients,
        processSteps: bomSteps.split('\n').map((s) => s.trim()).filter(Boolean),
        safetyPpeNotes: bomPpe,
        active: true,
      });
      onNotify(`Fórmula BOM ${bomCode} guardada.`);
      setBomModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando fórmula BOM'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateOp = async (e: React.FormEvent) => {
    e.preventDefault();
    const bom = bomsById[opBomId];
    if (!wsId || !cid || !bom) return;
    setBusy(true);
    try {
      await createProductionOrderRecord(db, wsId, user, cid, bom, {
        sourceWarehouseId: opSrcWhId,
        targetWarehouseId: opTgtWhId,
        plannedQty: Math.max(0.01, Number(opPlannedQty) || 1),
        batchCode: opBatchCode,
        expirationDate: opExpDate,
        assignedOperatorName: opOperator,
        notes: opNotes,
        existingOrdersCount: orders.length,
        productsById,
      });
      onNotify(`Orden de Producción planificada (${bom.outputSku}).`);
      setOpModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error creando OP'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const computeShortagesForOrder = (op: ProductionOrder) => {
    const bom = bomsById[op.bomId];
    if (!bom) return [];
    const ratio = bom.outputQty > 0 ? op.plannedQty / bom.outputQty : 1;
    const out: Array<{ product: Product; shortageQty: number }> = [];
    for (const ing of bom.ingredients || []) {
      const prod = productsById[ing.productId];
      if (!prod) continue;
      const perBatchBase =
        Number(ing.baseQuantity || 0) > 0
          ? Number(ing.baseQuantity)
          : convertToBaseQty(ing.quantity, ing.uom, prod);
      const reqBase = perBatchBase * ratio * (1 + Math.max(0, Number(ing.scrapAllowancePercent || 0)) / 100);
      const alloc = allocateBatchesFefo(batches, ing.productId, reqBase, op.sourceWarehouseId, today);
      if (!alloc.fulfilled) {
        out.push({ product: prod, shortageQty: alloc.missingBaseQty });
      }
    }
    return out;
  };

  const handleCompleteOp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !compOp) return;
    const bom = bomsById[compOp.bomId];
    if (!bom) return;
    const targetWh = warehouses.find((w) => w.id === compOp.targetWarehouseId);
    setBusy(true);
    try {
      await completeProductionOrderAtomic(db, wsId, user, compOp, bom, {
        actualProducedQty: Number(compActualQty) || 0,
        scrapQty: Number(compScrapQty) || 0,
        laborCostUsd: Number(compLabor) || 0,
        overheadCostUsd: Number(compOverhead) || 0,
        deviationReason: compReason,
        sendToQuarantineQa: compToQa,
        targetWarehouseName: targetWh?.name || 'Almacén Producto Terminado',
        expirationDate: compExpDate,
      });
      onNotify(
        compToQa
          ? `OP ${compOp.orderCode} cerrada y enviada a Cuarentena QA.`
          : `OP ${compOp.orderCode} completada en stock.`
      );
      setCompOp(null);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error cerrando OP'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitQa = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid || !qaBatch) return;
    setBusy(true);
    try {
      let coaUrl = '';
      if (qaCoaFile) {
        coaUrl = await uploadIndustrialPdf(wsId, cid, 'coa', qaBatch.batchCode, qaCoaFile);
      }
      const linkedOp = orders.find(
        (o) => o.outputBatchId === qaBatch.id || o.orderCode === qaBatch.sourceDocRef
      );
      await recordQaInspectionAtomic(db, wsId, user, qaBatch, {
        inspectionCode: qaCode,
        parameters: [
          {
            parameterName: qaParam,
            expectedSpec: qaSpec,
            measuredValue: qaMeasured,
            passed: qaPassed,
          },
        ],
        decision: qaDecision,
        coaDocumentUrl: coaUrl,
        notes: qaNotes,
        linkedOrder: linkedOp,
      });
      onNotify(`Dictamen QA ${qaCode} (${qaDecision}) registrado.`);
      setQaBatch(null);
      setQaCoaFile(null);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error registrando inspección QA'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleRecallQrImage = (file: File) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const canvas = document.createElement('canvas');
        canvas.width = img.width;
        canvas.height = img.height;
        const ctx = canvas.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(img, 0, 0);
        const data = ctx.getImageData(0, 0, canvas.width, canvas.height);
        const qr = jsQR(data.data, data.width, data.height);
        if (qr?.data) {
          const clean = qr.data.trim().split('|').pop()?.trim() || qr.data.trim();
          setRecallQuery(clean);
          setRecallExecutedQuery(clean.toUpperCase());
        } else {
          onNotify('No se detectó un QR válido en la imagen.', 'error');
        }
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const recallResult = useMemo(() => {
    const q = recallExecutedQuery.trim().toUpperCase();
    if (!q) return null;
    const matchedBatches = batches.filter(
      (b) => b.batchCode.toUpperCase().includes(q) || (b.supplierBatchCode || '').toUpperCase().includes(q)
    );
    const matchedOrders = orders.filter(
      (o) =>
        (o.batchCode || '').toUpperCase().includes(q) ||
        (o.consumedBatches || []).some((c) => c.batchCode.toUpperCase().includes(q))
    );
    const matchedQa = qaList.filter((qa) => qa.batchCode.toUpperCase().includes(q));
    const matchedKdx = snapshot.kardex.filter(
      (k) =>
        k.companyId === cid &&
        ((k.batchCode || '').toUpperCase().includes(q) || k.notes.toUpperCase().includes(q))
    );
    return { q, matchedBatches, matchedOrders, matchedQa, matchedKdx };
  }, [recallExecutedQuery, batches, orders, qaList, snapshot.kardex, cid]);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Manufactura BOM, Costeo y Calidad QA"
        subtitle="Fórmulas con incompatibilidad química, Órdenes de Producción FEFO, Cuarentena QA/COA y Recall 360°."
        actions={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => openBomEditor(null)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-navy px-3.5 py-2 text-xs font-bold text-white hover:opacity-90"
            >
              <Plus className="h-4 w-4" /> Nueva Fórmula BOM
            </button>
            <button
              type="button"
              onClick={() => openCreateOpModal()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2 text-xs font-bold text-kalpe-ink hover:bg-kalpe-surfaceAlt"
            >
              <Plus className="h-4 w-4" /> Planificar OP
            </button>
          </div>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as 'bom' | 'orders' | 'qa' | 'recall')}
        tabs={[
          { id: 'bom', label: 'Fórmulas BOM', count: boms.length },
          { id: 'orders', label: 'Órdenes OP', count: orders.length },
          { id: 'qa', label: 'Calidad QA & COA', count: quarantineBatches.length },
          { id: 'recall', label: 'Recall 360°' },
        ]}
      />

      {tab === 'bom' && (
        boms.length === 0 ? (
          <EmptyState
            title="Sin fórmulas BOM registradas"
            subtitle="Crea fórmulas de manufactura con UOMs, % de merma, costos estimados y alerta química automática."
          />
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {boms.map((bom) => {
              const cost = calculateBomTheoreticalCost(bom, productsById);
              const unitCost = bom.outputQty > 0 ? cost / bom.outputQty : 0;
              const warnings = detectChemicalIncompatibilities(bom.ingredients || [], productsById);
              return (
                <div key={bom.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 shadow-sm space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <span className="font-mono text-xs font-bold text-kalpe-cyan">{bom.bomCode} · v{bom.version}</span>
                      <h3 className="text-sm font-bold text-kalpe-ink">{bom.outputSku} — {bom.outputName}</h3>
                    </div>
                    <StatusBadge label={bom.active ? 'ACTIVA' : 'INACTIVA'} tone={bom.active ? 'emerald' : 'neutral'} />
                  </div>
                  <p className="text-xs text-kalpe-inkMuted">
                    Batch: <strong>{formatQty(bom.outputQty)} {bom.outputUom}</strong> · Rendimiento est.: <strong>{bom.expectedYieldPercent}%</strong> · Costo teórico: <strong>{formatUsd(cost)}</strong> ({formatUsd(unitCost)}/{bom.outputUom})
                  </p>
                  {warnings.length > 0 && (
                    <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson/10 p-2 text-xs font-semibold text-kalpe-crimson flex items-start gap-2">
                      <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />
                      <span>{warnings[0]}</span>
                    </div>
                  )}
                  <div className="flex flex-wrap gap-2 pt-1">
                    <button
                      type="button"
                      onClick={() => openBomEditor(bom)}
                      className="rounded-lg border border-kalpe-border px-2.5 py-1.5 text-xs font-semibold hover:bg-kalpe-surfaceAlt"
                    >
                      Editar BOM
                    </button>
                    <button
                      type="button"
                      onClick={() => openCreateOpModal(bom)}
                      className="rounded-lg bg-kalpe-navy/10 px-2.5 py-1.5 text-xs font-bold text-kalpe-navy hover:bg-kalpe-navy/20"
                    >
                      Planificar OP
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {tab === 'orders' && (
        orders.length === 0 ? (
          <EmptyState
            title="Sin Órdenes de Producción"
            subtitle="Planifica una OP para validar faltantes MRP, descontar lotes FEFO y obtener vista previa PDF."
          />
        ) : (
          <div className="space-y-3">
            {orders.map((op) => {
              const bom = bomsById[op.bomId];
              const shortages = op.status === 'PLANIFICADA' ? computeShortagesForOrder(op) : [];
              const tone =
                op.status === 'COMPLETADA'
                  ? 'emerald'
                  : op.status === 'EN_PROCESO'
                    ? 'primary'
                    : op.status === 'EN_CUARENTENA_QA'
                      ? 'amber'
                      : op.status === 'CANCELADA'
                        ? 'crimson'
                        : 'neutral';
              return (
                <div key={op.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 shadow-sm space-y-2">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <span className="font-mono text-xs font-bold text-kalpe-navy">{op.orderCode} · Lote {op.batchCode || 'S/L'}</span>
                      <h3 className="text-sm font-bold text-kalpe-ink">{op.outputSku} — {op.outputName}</h3>
                    </div>
                    <StatusBadge label={op.status} tone={tone} />
                  </div>
                  <p className="text-xs text-kalpe-inkMuted">
                    Plan: <strong>{formatQty(op.plannedQty)}</strong> · Real: <strong>{formatQty(op.actualProducedQty)}</strong> · Merma: <strong>{formatQty(op.scrapQty)}</strong> · Costo Unit.: <strong>{formatUsd(op.actualUnitCostUsd)}</strong>
                  </p>
                  {shortages.length > 0 && (
                    <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-2 text-xs font-semibold text-amber-700 dark:text-amber-300">
                      Faltante MRP: {shortages.map((s) => `${s.product.sku} (-${formatQty(s.shortageQty)})`).join(', ')}
                    </div>
                  )}
                  <div className="flex flex-wrap gap-2 pt-1">
                    {op.status === 'PLANIFICADA' && bom && (
                      <>
                        {shortages.length > 0 && (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={async () => {
                              setBusy(true);
                              try {
                                const code = await generateMrpShortagePurchaseRequest(db, wsId, user, cid, op, shortages);
                                onNotify(`Solicitud de Compra ${code} enviada a Compras.`);
                              } catch (err) {
                                onNotify(formatFirestoreError(err, 'Error generando PR'), 'error');
                              } finally {
                                setBusy(false);
                              }
                            }}
                            className="inline-flex items-center gap-1 rounded-lg border border-amber-500/40 px-2.5 py-1.5 text-xs font-bold text-amber-700 dark:text-amber-300 hover:bg-amber-500/10"
                          >
                            <ShoppingCart className="h-3.5 w-3.5" /> Solicitar Faltantes a Compras
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={busy || shortages.length > 0}
                          onClick={async () => {
                            setBusy(true);
                            try {
                              await startProductionOrderAtomic(db, wsId, user, op, bom, productsById, batches);
                              onNotify(`OP ${op.orderCode} iniciada con descuento FEFO.`);
                            } catch (err) {
                              onNotify(formatFirestoreError(err, 'Error iniciando OP'), 'error');
                            } finally {
                              setBusy(false);
                            }
                          }}
                          className="inline-flex items-center gap-1 rounded-lg bg-kalpe-navy px-3 py-1.5 text-xs font-bold text-white disabled:opacity-40"
                        >
                          <Play className="h-3.5 w-3.5" /> Iniciar OP (FEFO)
                        </button>
                      </>
                    )}
                    {op.status === 'EN_PROCESO' && (
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => {
                          setCompOp(op);
                          setCompActualQty(String(op.plannedQty));
                          setCompScrapQty('0');
                          setCompLabor(String(op.laborCostUsd || 0));
                          setCompOverhead(String(op.overheadCostUsd || 0));
                          setCompReason('');
                          setCompToQa(true);
                          setCompExpDate(op.expirationDate || '');
                        }}
                        className="inline-flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 text-xs font-bold text-white"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Cerrar OP y Costeo
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => printManufacturingOrderDocument(company, op, bom, productsById)}
                      className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 text-xs font-semibold hover:bg-kalpe-surfaceAlt"
                    >
                      <Printer className="h-3.5 w-3.5" /> Vista Previa PDF
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {tab === 'qa' && (
        <div className="space-y-4">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-2">
            <h3 className="text-sm font-bold text-kalpe-ink">Lotes en Cuarentena QA ({quarantineBatches.length})</h3>
            {quarantineBatches.length === 0 ? (
              <p className="text-xs text-kalpe-emerald font-semibold">No hay lotes pendientes de liberación QA.</p>
            ) : (
              <div className="space-y-2">
                {quarantineBatches.map((b) => (
                  <div key={b.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-500/30 bg-amber-500/5 p-3">
                    <div>
                      <span className="font-mono text-xs font-bold text-amber-700 dark:text-amber-300">Lote {b.batchCode}</span>
                      <p className="text-xs font-bold text-kalpe-ink">{b.productSku} — {b.productName}</p>
                      <p className="text-[11px] text-kalpe-inkMuted">{b.warehouseName} · Cant: {formatQty(b.availableQty)}</p>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        setQaBatch(b);
                        setQaCode(`QA-${String(Date.now()).slice(-5)}`);
                        setQaDecision('APROBADO');
                        setQaCoaFile(null);
                        setQaNotes('');
                      }}
                      className="rounded-xl bg-kalpe-navy px-3 py-1.5 text-xs font-bold text-white"
                    >
                      Inspeccionar QA
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-2">
            <h3 className="text-sm font-bold text-kalpe-ink">Historial de Inspecciones QA y Certificados COA ({qaList.length})</h3>
            {qaList.length === 0 ? (
              <EmptyState title="Sin inspecciones QA" subtitle="Registra dictámenes de calidad y certificados COA en PDF para liberar lotes." />
            ) : (
              <div className="space-y-2">
                {qaList.map((qa) => (
                  <div key={qa.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border p-3">
                    <div>
                      <span className="font-mono text-xs font-bold">{qa.inspectionCode} · Lote {qa.batchCode}</span>
                      <p className="text-xs font-semibold">{qa.productSku} — {qa.productName}</p>
                      <p className="text-[11px] text-kalpe-inkMuted">Inspector: {qa.inspectorName} · Fecha: {qa.inspectionDate}</p>
                    </div>
                    <div className="flex items-center gap-2">
                      <StatusBadge
                        label={qa.decision}
                        tone={qa.decision === 'APROBADO' ? 'emerald' : qa.decision === 'RECHAZADO' ? 'crimson' : 'amber'}
                      />
                      {qa.coaDocumentUrl && (
                        <a
                          href={qa.coaDocumentUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="rounded-lg border border-kalpe-border px-2.5 py-1 text-xs font-bold text-kalpe-cyan hover:bg-kalpe-surfaceAlt"
                        >
                          Ver COA PDF
                        </a>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'recall' && (
        <div className="space-y-4">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-3">
            <h3 className="text-sm font-bold text-kalpe-ink">Auditoría y Recall 360° por Lote</h3>
            <div className="flex flex-wrap gap-2">
              <input
                type="text"
                value={recallQuery}
                onChange={(e) => setRecallQuery(e.target.value)}
                placeholder="Ej. PT-00123 o lote materia prima..."
                className={`${inputCls} max-w-sm`}
              />
              <button
                type="button"
                onClick={() => setRecallExecutedQuery(recallQuery)}
                disabled={!recallQuery.trim()}
                className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white disabled:opacity-40"
              >
                <Search className="h-4 w-4" /> Auditar Lote
              </button>
              <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-semibold hover:bg-kalpe-surfaceAlt">
                <QrCode className="h-4 w-4" /> Leer QR desde Imagen
                <input
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) handleRecallQrImage(f);
                  }}
                />
              </label>
              {recallResult && (
                <button
                  type="button"
                  onClick={() =>
                    printRecallTraceabilityDocument(
                      company,
                      recallResult.q,
                      recallResult.matchedBatches,
                      recallResult.matchedOrders,
                      recallResult.matchedQa,
                      recallResult.matchedKdx
                    )
                  }
                  className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold text-kalpe-navy hover:bg-kalpe-surfaceAlt"
                >
                  <Printer className="h-4 w-4" /> Vista Previa PDF Recall
                </button>
              )}
            </div>
          </div>

          {recallResult && (
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 space-y-2 text-xs">
              <h4 className="text-sm font-bold text-kalpe-navy">Trazabilidad para Lote «{recallResult.q}»</h4>
              <p>• <strong>Existencias en almacenes:</strong> {recallResult.matchedBatches.length} lote(s)</p>
              <p>• <strong>Órdenes de Producción vinculadas:</strong> {recallResult.matchedOrders.length} OP(s)</p>
              <p>• <strong>Inspecciones QA:</strong> {recallResult.matchedQa.length}</p>
              <p>• <strong>Movimientos Kardex y Despachos:</strong> {recallResult.matchedKdx.length}</p>
            </div>
          )}
        </div>
      )}

      {/* BOM Modal */}
      <ModalDialog
        open={bomModal}
        title={editBom ? `Editar Fórmula ${editBom.bomCode}` : 'Nueva Fórmula BOM'}
        onClose={() => setBomModal(false)}
        size="lg"
      >
        <form onSubmit={handleSaveBom} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código BOM">
              <input value={bomCode} onChange={(e) => setBomCode(e.target.value)} required className={inputCls} />
            </Field>
            <Field label="Versión">
              <input type="number" min="1" value={bomVer} onChange={(e) => setBomVer(e.target.value)} className={inputCls} />
            </Field>
            <Field label="% Rendimiento Esp.">
              <input type="number" step="0.1" value={bomYieldPct} onChange={(e) => setBomYieldPct(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Producto Terminado Salida">
              <select
                value={bomOutProdId}
                onChange={(e) => {
                  setBomOutProdId(e.target.value);
                  const p = productsById[e.target.value];
                  if (p) setBomOutUom(p.baseUom || p.uom);
                }}
                className={inputCls}
              >
                {products.map((p) => (
                  <option key={p.id} value={p.id}>{p.sku} — {p.description}</option>
                ))}
              </select>
            </Field>
            <Field label="Cant. Batch Salida">
              <input type="number" step="0.01" value={bomOutQty} onChange={(e) => setBomOutQty(e.target.value)} className={inputCls} />
            </Field>
            <Field label="UOM Salida">
              <input value={bomOutUom} onChange={(e) => setBomOutUom(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Mano de Obra Est. (USD)">
              <input type="number" step="0.01" value={bomLabor} onChange={(e) => setBomLabor(e.target.value)} className={inputCls} />
            </Field>
            <Field label="CIF / Energía Est. (USD)">
              <input type="number" step="0.01" value={bomOverhead} onChange={(e) => setBomOverhead(e.target.value)} className={inputCls} />
            </Field>
          </div>

          {bomWarnings.length > 0 && (
            <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson/10 p-2.5 text-xs font-bold text-kalpe-crimson">
              {bomWarnings.map((w) => <div key={w}>{w}</div>)}
            </div>
          )}

          <div className="rounded-xl border border-kalpe-border p-3 space-y-2">
            <p className="text-xs font-bold">Ingredientes ({bomIngredients.length})</p>
            {bomIngredients.map((ing, idx) => (
              <div key={`${ing.productId}_${idx}`} className="flex items-center justify-between text-xs">
                <span>{ing.productSku} · {formatQty(ing.quantity)} {ing.uom} (Base {formatQty(ing.baseQuantity)}) · Merma {ing.scrapAllowancePercent}%</span>
                <button type="button" onClick={() => setBomIngredients((prev) => prev.filter((_, i) => i !== idx))} className="text-kalpe-crimson">
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
            <div className="grid gap-2 sm:grid-cols-4 pt-2 border-t border-kalpe-border">
              <select
                value={ingProdId}
                onChange={(e) => {
                  setIngProdId(e.target.value);
                  const p = productsById[e.target.value];
                  if (p) setIngUom(p.baseUom || p.uom);
                }}
                className={inputCls}
              >
                {products.map((p) => (
                  <option key={p.id} value={p.id}>{p.sku} — {p.description}</option>
                ))}
              </select>
              <input type="number" step="0.01" value={ingQty} onChange={(e) => setIngQty(e.target.value)} placeholder="Cant." className={inputCls} />
              <input value={ingUom} onChange={(e) => setIngUom(e.target.value)} placeholder="UOM" className={inputCls} />
              <button
                type="button"
                onClick={() => {
                  const p = productsById[ingProdId];
                  const q = Number(ingQty) || 0;
                  if (!p || q <= 0) return;
                  setBomIngredients((prev) => [
                    ...prev,
                    {
                      productId: p.id,
                      productSku: p.sku,
                      productName: p.description,
                      quantity: q,
                      uom: ingUom.toUpperCase(),
                      baseQuantity: convertToBaseQty(q, ingUom, p),
                      scrapAllowancePercent: Math.max(0, Number(ingScrap) || 0),
                    },
                  ]);
                }}
                className="rounded-xl bg-kalpe-navy/10 px-3 py-2 text-xs font-bold text-kalpe-navy"
              >
                + Agregar
              </button>
            </div>
          </div>

          <Field label="Pasos de proceso (uno por línea)">
            <textarea rows={2} value={bomSteps} onChange={(e) => setBomSteps(e.target.value)} className={inputCls} />
          </Field>
          <Field label="EPP y seguridad química">
            <input value={bomPpe} onChange={(e) => setBomPpe(e.target.value)} className={inputCls} />
          </Field>

          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setBomModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white">Guardar Fórmula</button>
          </div>
        </form>
      </ModalDialog>

      {/* Create OP Modal */}
      <ModalDialog open={opModal} title="Planificar Orden de Producción (OP)" onClose={() => setOpModal(false)}>
        <form onSubmit={handleCreateOp} className="space-y-3">
          <Field label="Fórmula BOM">
            <select
              value={opBomId}
              onChange={(e) => {
                setOpBomId(e.target.value);
                const b = bomsById[e.target.value];
                if (b) setOpPlannedQty(String(b.outputQty));
              }}
              className={inputCls}
            >
              {boms.map((b) => (
                <option key={b.id} value={b.id}>{b.bomCode} v{b.version} — {b.outputName}</option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Almacén MP Origen">
              <select value={opSrcWhId} onChange={(e) => setOpSrcWhId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code} — {w.name}</option>)}
              </select>
            </Field>
            <Field label="Almacén PT Destino">
              <select value={opTgtWhId} onChange={(e) => setOpTgtWhId(e.target.value)} className={inputCls}>
                {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code} — {w.name}</option>)}
              </select>
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cantidad Planificada">
              <input type="number" step="0.01" value={opPlannedQty} onChange={(e) => setOpPlannedQty(e.target.value)} required className={inputCls} />
            </Field>
            <Field label="Lote PT Salida">
              <input value={opBatchCode} onChange={(e) => setOpBatchCode(e.target.value)} required className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Vencimiento Estimado">
              <input type="date" value={opExpDate} onChange={(e) => setOpExpDate(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Operador Asignado">
              <input value={opOperator} onChange={(e) => setOpOperator(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setOpModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white">Planificar OP</button>
          </div>
        </form>
      </ModalDialog>

      {/* Complete OP Modal */}
      <ModalDialog open={Boolean(compOp)} title={`Cerrar ${compOp?.orderCode || ''} y Costeo`} onClose={() => setCompOp(null)}>
        {compOp && (
          <form onSubmit={handleCompleteOp} className="space-y-3">
            <p className="text-xs font-bold text-kalpe-navy">Costo MP consumido (FEFO): {formatUsd(compOp.totalMaterialCostUsd)}</p>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Cantidad Real Producida">
                <input type="number" step="0.01" value={compActualQty} onChange={(e) => setCompActualQty(e.target.value)} required className={inputCls} />
              </Field>
              <Field label="Merma / Desperdicio">
                <input type="number" step="0.01" value={compScrapQty} onChange={(e) => setCompScrapQty(e.target.value)} className={inputCls} />
              </Field>
              <Field label="MO Real (USD)">
                <input type="number" step="0.01" value={compLabor} onChange={(e) => setCompLabor(e.target.value)} className={inputCls} />
              </Field>
              <Field label="CIF Real (USD)">
                <input type="number" step="0.01" value={compOverhead} onChange={(e) => setCompOverhead(e.target.value)} className={inputCls} />
              </Field>
            </div>
            {requiresScrapDeviationReason(compOp.plannedQty, Number(compActualQty) || 0, bomsById[compOp.bomId]?.expectedYieldPercent || 98) && (
              <Field label="Motivo de Desviación / Merma (Obligatorio)*">
                <textarea rows={2} value={compReason} onChange={(e) => setCompReason(e.target.value)} required className={inputCls} />
              </Field>
            )}
            <Field label="Vencimiento Lote PT">
              <input type="date" value={compExpDate} onChange={(e) => setCompExpDate(e.target.value)} className={inputCls} />
            </Field>
            <label className="flex items-center gap-2 text-xs font-semibold">
              <input type="checkbox" checked={compToQa} onChange={(e) => setCompToQa(e.target.checked)} />
              Enviar lote generado a Cuarentena QA antes de liberar
            </label>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setCompOp(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 text-xs font-bold text-white">Cerrar OP</button>
            </div>
          </form>
        )}
      </ModalDialog>

      {/* QA Inspection Modal */}
      <ModalDialog open={Boolean(qaBatch)} title={`Inspección QA · Lote ${qaBatch?.batchCode || ''}`} onClose={() => setQaBatch(null)}>
        {qaBatch && (
          <form onSubmit={handleSubmitQa} className="space-y-3">
            <Field label="Código de Inspección">
              <input value={qaCode} onChange={(e) => setQaCode(e.target.value)} required className={inputCls} />
            </Field>
            <Field label="Parámetro Evaluado">
              <input value={qaParam} onChange={(e) => setQaParam(e.target.value)} required className={inputCls} />
            </Field>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Especificación Esperada">
                <input value={qaSpec} onChange={(e) => setQaSpec(e.target.value)} required className={inputCls} />
              </Field>
              <Field label="Valor Medido">
                <input value={qaMeasured} onChange={(e) => setQaMeasured(e.target.value)} required className={inputCls} />
              </Field>
            </div>
            <label className="flex items-center gap-2 text-xs font-semibold">
              <input type="checkbox" checked={qaPassed} onChange={(e) => setQaPassed(e.target.checked)} />
              Dentro de especificación
            </label>
            <Field label="Dictamen Final">
              <select value={qaDecision} onChange={(e) => setQaDecision(e.target.value as 'APROBADO' | 'RETENIDO' | 'RECHAZADO')} className={inputCls}>
                <option value="APROBADO">APROBADO (Liberar Lote)</option>
                <option value="RETENIDO">RETENIDO (Seguir en Cuarentena)</option>
                <option value="RECHAZADO">RECHAZADO (Merma / Bloquear)</option>
              </select>
            </Field>
            <Field label="Certificado de Análisis COA (PDF)">
              <label className="flex cursor-pointer items-center gap-2 rounded-xl border border-dashed border-kalpe-border p-2.5 text-xs font-semibold hover:bg-kalpe-surfaceAlt">
                <Upload className="h-4 w-4 text-kalpe-cyan" />
                <span>{qaCoaFile ? qaCoaFile.name : 'Adjuntar PDF COA'}</span>
                <input type="file" accept="application/pdf" className="hidden" onChange={(e) => setQaCoaFile(e.target.files?.[0] || null)} />
              </label>
            </Field>
            <Field label="Notas de Laboratorio">
              <textarea rows={2} value={qaNotes} onChange={(e) => setQaNotes(e.target.value)} className={inputCls} />
            </Field>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setQaBatch(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white">Registrar Dictamen QA</button>
            </div>
          </form>
        )}
      </ModalDialog>
    </div>
  );
};
