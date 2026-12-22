import type {
  Company,
  ErpModuleId,
  ErpSnapshot,
  PurchaseRequest,
} from './types';
import {
  formatUsd,
  getCompanyScopedWorkers,
  printHtmlDocument,
  resolveCompanyLogoSrc,
  todayIso,
} from './formatters';

export type KpiTone = 'emerald' | 'amber' | 'crimson' | 'primary';

export interface DepartmentSubMetric {
  label: string;
  value: string;
  tone?: KpiTone;
}

export interface DepartmentKpiItem {
  id:
    | 'purchases'
    | 'operations'
    | 'catalogs'
    | 'transport'
    | 'machinery'
    | 'finance'
    | 'hr'
    | 'sales'
    | 'reception';
  moduleId: ErpModuleId;
  title: string;
  efficiencyPct: number; // 0..100
  tone: KpiTone;
  headline: string;
  trendLabel?: string;
  trendTone?: KpiTone;
  hasActivity: boolean;
  metrics: DepartmentSubMetric[];
}

export interface LeaderKpiRow {
  leaderName: string;
  assignedSites: number;
  visitsTotal: number;
  visitsDone: number;
  cleaningTotal: number;
  cleaningDone: number;
  supervisionsCount: number;
  conformeCount: number;
  attendanceTotal: number;
  attendancePresent: number;
  efficiencyPct: number;
  tone: KpiTone;
}

export interface PurchasePriceComparisonSummary {
  comparedSkus: number;
  variancePct: number | null; // negative = cheaper (good), positive = more expensive
  estimatedDeltaUsd: number; // negative = savings, positive = extra cost
  verdictLabel: string;
  tone: KpiTone;
  cheaperCount: number;
  pricierCount: number;
}

export interface CompanyKpiReport {
  yearMonth: string;
  prevYearMonth: string;
  globalEfficiencyPct: number;
  globalTone: KpiTone;
  departments: DepartmentKpiItem[];
  leaders: LeaderKpiRow[];
  purchasePriceSummary: PurchasePriceComparisonSummary;
}

const MONTH_NAMES_ES = [
  'Enero',
  'Febrero',
  'Marzo',
  'Abril',
  'Mayo',
  'Junio',
  'Julio',
  'Agosto',
  'Septiembre',
  'Octubre',
  'Noviembre',
  'Diciembre',
];

export function shiftKpiYearMonth(ym: string, delta: number): string {
  const [yStr, mStr] = ym.split('-');
  const d = new Date(Number(yStr) || new Date().getFullYear(), ((Number(mStr) || 1) - 1) + delta, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

export function formatKpiMonthLabel(ym: string): string {
  const [yStr, mStr] = ym.split('-');
  const mIdx = Math.max(0, Math.min(11, (Number(mStr) || 1) - 1));
  return `${MONTH_NAMES_ES[mIdx]} ${yStr}`;
}

function pctTone(pct: number): KpiTone {
  if (pct >= 85) return 'emerald';
  if (pct >= 65) return 'amber';
  return 'crimson';
}

function clampPct(v: number): number {
  if (!Number.isFinite(v)) return 0;
  return Math.max(0, Math.min(100, Math.round(v)));
}

function extractIsoDate(raw: unknown): string {
  if (!raw) return '';
  if (typeof raw === 'string') {
    const trimmed = raw.trim();
    if (/^\d{4}-\d{2}-\d{2}/.test(trimmed)) return trimmed.slice(0, 10);
    const parsed = Date.parse(trimmed);
    if (!Number.isNaN(parsed)) return new Date(parsed).toISOString().slice(0, 10);
    return '';
  }
  if (typeof raw === 'number' && Number.isFinite(raw)) {
    return new Date(raw).toISOString().slice(0, 10);
  }
  if (typeof raw === 'object') {
    const obj = raw as { toDate?: () => Date; seconds?: number };
    if (typeof obj.toDate === 'function') {
      try {
        return obj.toDate().toISOString().slice(0, 10);
      } catch {
        return '';
      }
    }
    if (typeof obj.seconds === 'number') {
      return new Date(obj.seconds * 1000).toISOString().slice(0, 10);
    }
  }
  return '';
}

function inMonth(dateIso: string, ym: string): boolean {
  return Boolean(dateIso) && dateIso.startsWith(ym);
}

function buildSkuAvgUnitCosts(requests: PurchaseRequest[]): Map<string, { totalQty: number; totalCost: number; avg: number }> {
  const map = new Map<string, { totalQty: number; totalCost: number; avg: number }>();
  for (const r of requests) {
    if (r.status === 'RECHAZADA') continue;
    for (const item of r.items || []) {
      const sku = (item.sku || item.description || '').trim().toUpperCase();
      if (!sku || item.unitCostUsd <= 0 || item.quantity <= 0) continue;
      const prev = map.get(sku) || { totalQty: 0, totalCost: 0, avg: 0 };
      prev.totalQty += item.quantity;
      prev.totalCost += item.quantity * item.unitCostUsd;
      prev.avg = prev.totalCost / prev.totalQty;
      map.set(sku, prev);
    }
  }
  return map;
}

export function computeCompanyDepartmentKpis(
  snapshot: ErpSnapshot,
  yearMonth: string = todayIso().slice(0, 7)
): CompanyKpiReport {
  const cid = snapshot.activeCompany?.id || '';
  const prevYm = shiftKpiYearMonth(yearMonth, -1);

  const products = snapshot.products.filter((p) => p.companyId === cid);
  const clients = snapshot.clients.filter((c) => c.companyId === cid);
  const notes = snapshot.deliveryNotes.filter((n) => n.companyId === cid);
  const purchases = snapshot.purchaseRequests.filter((r) => r.companyId === cid);
  const suppliers = snapshot.suppliers;
  const vendorInvoices = snapshot.vendorInvoices.filter((i) => i.companyId === cid);
  const clientInvoices = snapshot.clientInvoices.filter((i) => i.companyId === cid);
  const trips = snapshot.transportTrips.filter((t) => t.companyId === cid);
  const machinery = snapshot.machineryAssets.filter((m) => m.companyId === cid);
  const maintTasks = snapshot.maintenanceTasks.filter((t) => t.companyId === cid);
  const workers = getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid);
  const eppRecords = snapshot.eppRecords.filter((e) => e.companyId === cid);
  const payroll = snapshot.payrollRecords.filter((p) => p.companyId === cid);
  const candidates = snapshot.candidates.filter((c) => c.companyId === cid);
  const supervisions = snapshot.supervisions.filter((s) => s.companyId === cid);
  const attendance = (snapshot.workerAttendance || []).filter((a) => a.companyId === cid);
  const cleaningSchedules = snapshot.cleaningSchedules.filter((c) => c.companyId === cid);
  const servicePlans = snapshot.serviceCleaningPlans.filter((p) => p.companyId === cid);
  const salesOpps = snapshot.salesOpportunities.filter((o) => o.companyId === cid);
  const specialServices = snapshot.specialServices.filter((s) => s.companyId === cid);
  const receptionLogs = snapshot.receptionLogs.filter((r) => r.companyId === cid);
  const returnables = snapshot.specialServiceInventory.filter((r) => r.companyId === cid);

  // =========================================================================
  // 1. COMPRAS — Variación de precios mes vs mes anterior + cumplimiento OC
  // =========================================================================
  const curMonthPurchases = purchases.filter((r) => inMonth(extractIsoDate(r.createdAt) || r.paymentDate || '', yearMonth));
  const prevMonthPurchases = purchases.filter((r) => inMonth(extractIsoDate(r.createdAt) || r.paymentDate || '', prevYm));
  const effectiveCurPurchases = curMonthPurchases.length > 0 ? curMonthPurchases : purchases;

  const curCosts = buildSkuAvgUnitCosts(effectiveCurPurchases);
  const prevCosts = buildSkuAvgUnitCosts(prevMonthPurchases);
  const catalogCostBySku = new Map<string, number>();
  for (const p of products) {
    if (p.averageCostUsd > 0) {
      catalogCostBySku.set(p.sku.trim().toUpperCase(), p.averageCostUsd);
      catalogCostBySku.set(p.description.trim().toUpperCase(), p.averageCostUsd);
    }
  }

  let baseTotalUsd = 0;
  let curTotalUsd = 0;
  let comparedSkus = 0;
  let cheaperCount = 0;
  let pricierCount = 0;

  for (const [sku, cur] of curCosts.entries()) {
    const refAvg = prevCosts.get(sku)?.avg || catalogCostBySku.get(sku) || 0;
    if (refAvg <= 0) continue;
    comparedSkus++;
    const refVal = refAvg * cur.totalQty;
    baseTotalUsd += refVal;
    curTotalUsd += cur.totalCost;
    if (cur.avg < refAvg * 0.995) cheaperCount++;
    else if (cur.avg > refAvg * 1.005) pricierCount++;
  }

  const variancePct =
    baseTotalUsd > 0 ? Number((((curTotalUsd - baseTotalUsd) / baseTotalUsd) * 100).toFixed(1)) : null;
  const estimatedDeltaUsd = curTotalUsd - baseTotalUsd;

  let priceVerdict = 'Sin historial comparable';
  let priceTone: KpiTone = 'primary';
  let priceScore = 80;
  if (variancePct !== null) {
    if (variancePct <= -1) {
      priceVerdict = `Compró ${Math.abs(variancePct).toFixed(1)}% más barato (Ahorro ${formatUsd(Math.abs(estimatedDeltaUsd))})`;
      priceTone = 'emerald';
      priceScore = clampPct(92 + Math.min(8, Math.abs(variancePct)));
    } else if (variancePct >= 1) {
      priceVerdict = `Compró ${variancePct.toFixed(1)}% más caro (+${formatUsd(estimatedDeltaUsd)})`;
      priceTone = variancePct >= 6 ? 'crimson' : 'amber';
      priceScore = clampPct(85 - variancePct * 2.5);
    } else {
      priceVerdict = 'Precios estables (±1% vs mes anterior)';
      priceTone = 'emerald';
      priceScore = 90;
    }
  }

  const purchasePriceSummary: PurchasePriceComparisonSummary = {
    comparedSkus,
    variancePct,
    estimatedDeltaUsd,
    verdictLabel: priceVerdict,
    tone: priceTone,
    cheaperCount,
    pricierCount,
  };

  const approvedOrReceived = effectiveCurPurchases.filter((r) => r.status === 'APROBADA' || r.status === 'RECIBIDA').length;
  const purchaseClosurePct =
    effectiveCurPurchases.length > 0 ? clampPct((approvedOrReceived / effectiveCurPurchases.length) * 100) : 100;
  const freeDelSupIds = new Set(suppliers.filter((s) => s.logisticsMode === 'DELIVERY_GRATIS').map((s) => s.id));
  const freeDelOrders = effectiveCurPurchases.filter((r) => freeDelSupIds.has(r.supplierId)).length;
  const freeDelPct = effectiveCurPurchases.length > 0 ? clampPct((freeDelOrders / effectiveCurPurchases.length) * 100) : 0;
  const purchasesEff =
    effectiveCurPurchases.length === 0
      ? 100
      : clampPct(priceScore * 0.6 + purchaseClosurePct * 0.4);

  // =========================================================================
  // 2. OPERACIONES Y LÍDERES — Cumplimiento visitas, limpieza, supervisión, asistencia
  // =========================================================================
  const monthSchedules = cleaningSchedules.filter((c) => inMonth(c.scheduledVisitDate || '', yearMonth));
  const activeSchedules = monthSchedules.length > 0 ? monthSchedules : cleaningSchedules;
  const isScheduleDone = (st?: string) => st === 'CUMPLIDA' || st === 'EJECUTADO';
  const visitsDone = activeSchedules.filter((c) => isScheduleDone(c.status)).length;
  const visitsPct = activeSchedules.length > 0 ? clampPct((visitsDone / activeSchedules.length) * 100) : 100;

  const plansDone = servicePlans.filter((p) => isScheduleDone(p.status)).length;
  const plansPct = servicePlans.length > 0 ? clampPct((plansDone / servicePlans.length) * 100) : 100;

  const monthSup = supervisions.filter((s) => inMonth(s.reportDate || '', yearMonth));
  const activeSup = monthSup.length > 0 ? monthSup : supervisions;
  const supConforme = activeSup.filter((s) => s.serviceStatus === 'CONFORME').length;
  const supPct = activeSup.length > 0 ? clampPct((supConforme / activeSup.length) * 100) : 100;

  const monthAtt = attendance.filter((a) => inMonth(a.attendanceDate || '', yearMonth));
  const activeAtt = monthAtt.length > 0 ? monthAtt : attendance;
  const attPresent = activeAtt.filter((a) => a.status === 'PRESENTE' || a.status === 'BACKUP_CUBIERTO' || a.status === 'RETARDO').length;
  const attPct = activeAtt.length > 0 ? clampPct((attPresent / activeAtt.length) * 100) : 100;

  const opsHasData = activeSchedules.length + servicePlans.length + activeSup.length + activeAtt.length > 0;
  const opsComponents: number[] = [];
  if (activeSchedules.length > 0) opsComponents.push(visitsPct);
  if (servicePlans.length > 0) opsComponents.push(plansPct);
  if (activeSup.length > 0) opsComponents.push(supPct);
  if (activeAtt.length > 0) opsComponents.push(attPct);
  const operationsEff =
    opsComponents.length > 0
      ? clampPct(opsComponents.reduce((a, b) => a + b, 0) / opsComponents.length)
      : 100;

  // Desglose por Líder
  const leaderNamesSet = new Set<string>();
  clients.forEach((c) => {
    if (c.assignedLeaderName?.trim()) leaderNamesSet.add(c.assignedLeaderName.trim());
  });
  activeSchedules.forEach((c) => {
    if (c.leaderName?.trim()) leaderNamesSet.add(c.leaderName.trim());
  });
  servicePlans.forEach((p) => {
    if (p.leaderName?.trim()) leaderNamesSet.add(p.leaderName.trim());
  });
  activeSup.forEach((s) => {
    if (s.leaderName?.trim()) leaderNamesSet.add(s.leaderName.trim());
  });

  const leaders: LeaderKpiRow[] = Array.from(leaderNamesSet)
    .map((leaderName) => {
      const key = leaderName.toLowerCase();
      const assignedSites = clients.filter((c) => (c.assignedLeaderName || '').trim().toLowerCase() === key).length;
      const lVisits = activeSchedules.filter((c) => (c.leaderName || '').trim().toLowerCase() === key);
      const lVisitsDone = lVisits.filter((c) => isScheduleDone(c.status)).length;
      const lPlans = servicePlans.filter((p) => (p.leaderName || '').trim().toLowerCase() === key);
      const lPlansDone = lPlans.filter((p) => isScheduleDone(p.status)).length;
      const lSup = activeSup.filter((s) => (s.leaderName || '').trim().toLowerCase() === key);
      const lSupOk = lSup.filter((s) => s.serviceStatus === 'CONFORME').length;
      const lAtt = activeAtt.filter((a) => (a.leaderName || '').trim().toLowerCase() === key);
      const lAttOk = lAtt.filter((a) => a.status === 'PRESENTE' || a.status === 'BACKUP_CUBIERTO' || a.status === 'RETARDO').length;

      const scores: number[] = [];
      if (lVisits.length > 0) scores.push((lVisitsDone / lVisits.length) * 100);
      if (lPlans.length > 0) scores.push((lPlansDone / lPlans.length) * 100);
      if (lSup.length > 0) scores.push((lSupOk / lSup.length) * 100);
      if (lAtt.length > 0) scores.push((lAttOk / lAtt.length) * 100);
      const eff = scores.length > 0 ? clampPct(scores.reduce((a, b) => a + b, 0) / scores.length) : 0;

      return {
        leaderName,
        assignedSites,
        visitsTotal: lVisits.length,
        visitsDone: lVisitsDone,
        cleaningTotal: lPlans.length,
        cleaningDone: lPlansDone,
        supervisionsCount: lSup.length,
        conformeCount: lSupOk,
        attendanceTotal: lAtt.length,
        attendancePresent: lAttOk,
        efficiencyPct: eff,
        tone: scores.length === 0 ? 'amber' : pctTone(eff),
      };
    })
    .sort((a, b) => b.efficiencyPct - a.efficiencyPct);

  // =========================================================================
  // 3. ALMACÉN E INVENTARIO
  // =========================================================================
  const healthyStockCount = products.filter((p) => p.currentStock > p.minStock).length;
  const stockHealthPct = products.length > 0 ? clampPct((healthyStockCount / products.length) * 100) : 100;
  const cleanNotesCount = notes.filter((n) => n.status === 'EMITIDA').length;
  const notesCleanPct = notes.length > 0 ? clampPct((cleanNotesCount / notes.length) * 100) : 100;
  const retAvailPct =
    returnables.length > 0
      ? clampPct((returnables.filter((r) => r.conditionStatus === 'DISPONIBLE').length / returnables.length) * 100)
      : 100;
  const catalogsEff = clampPct(stockHealthPct * 0.65 + notesCleanPct * 0.35);

  // =========================================================================
  // 4. TRANSPORTE Y LOGÍSTICA
  // =========================================================================
  const monthTrips = trips.filter((t) => inMonth(t.tripDate || '', yearMonth));
  const activeTripsScope = monthTrips.length > 0 ? monthTrips : trips;
  const nonCancelledTrips = activeTripsScope.filter((t) => t.status !== 'CANCELADO');
  const completedTrips = activeTripsScope.filter((t) => t.status === 'COMPLETADO').length;
  const tripCompletionPct =
    activeTripsScope.length > 0 ? clampPct((completedTrips / activeTripsScope.length) * 100) : 100;
  const allStops = nonCancelledTrips.flatMap((t) => t.stops || []);
  const deliveredStops = allStops.filter((s) => s.status === 'LLEGADO' || (s.status as string) === 'ENTREGADA').length;
  const stopEffPct = allStops.length > 0 ? clampPct((deliveredStops / allStops.length) * 100) : tripCompletionPct;
  const pendingDispatchQueue = notes.filter(
    (n) =>
      n.status === 'EMITIDA' &&
      !n.transportTripId &&
      (n.dispatchStatus === 'PROGRAMADA' || n.dispatchStatus === 'EN_RUTA' || n.dispatchStatus === 'REPROGRAMAR')
  ).length;
  const transportEff =
    activeTripsScope.length === 0 && pendingDispatchQueue === 0
      ? 100
      : clampPct(tripCompletionPct * 0.55 + stopEffPct * 0.45 - Math.min(20, pendingDispatchQueue * 4));

  // =========================================================================
  // 5. MAQUINARIAS Y MANTENIMIENTO
  // =========================================================================
  const machOperational = machinery.filter((m) => m.status === 'OPERATIVA').length;
  const machAvailPct = machinery.length > 0 ? clampPct((machOperational / machinery.length) * 100) : 100;
  const monthMaint = maintTasks.filter((t) => inMonth(t.scheduledDate || '', yearMonth));
  const activeMaint = monthMaint.length > 0 ? monthMaint : maintTasks;
  const maintExecuted = activeMaint.filter((t) => t.status === 'EJECUTADA').length;
  const maintPct = activeMaint.length > 0 ? clampPct((maintExecuted / activeMaint.length) * 100) : 100;
  const machineryEff =
    machinery.length === 0 && activeMaint.length === 0
      ? 100
      : clampPct(machAvailPct * 0.6 + maintPct * 0.4);

  // =========================================================================
  // 6. ADMINISTRACIÓN Y FINANZAS (CxP / CxC / SENIAT)
  // =========================================================================
  const activeVInv = vendorInvoices.filter((i) => i.status !== 'ANULADA');
  const paidVInv = activeVInv.filter((i) => i.status === 'PAGADA').length;
  const cxpPaidPct = activeVInv.length > 0 ? clampPct((paidVInv / activeVInv.length) * 100) : 100;
  const retRequired = activeVInv.filter((i) => (i.withholdingUsd || 0) > 0);
  const retIssued = retRequired.filter((i) => Boolean(i.withholdingVoucherNo?.trim()) || i.workflowStage === 'RETENCION_ENVIADA').length;
  const seniatPct = retRequired.length > 0 ? clampPct((retIssued / retRequired.length) * 100) : 100;
  const activeCInv = clientInvoices.filter((i) => i.status !== 'ANULADA');
  const cxcCollected = activeCInv.reduce((s, i) => s + (i.collectedUsd || 0), 0);
  const cxcTotal = activeCInv.reduce((s, i) => s + (i.totalUsd || 0), 0);
  const cxcPct = cxcTotal > 0 ? clampPct((cxcCollected / cxcTotal) * 100) : 100;
  const financeEff = clampPct(cxpPaidPct * 0.4 + seniatPct * 0.35 + cxcPct * 0.25);

  // =========================================================================
  // 7. TALENTO HUMANO, NÓMINA Y EPP / LOPCYMAT
  // =========================================================================
  const activeWorkers = workers.filter((w) => w.status === 'ACTIVO');
  const lastDeliveryByWorker = new Map<string, string>();
  for (const r of eppRecords) {
    if (r.recordType !== 'ENTREGA' || !r.recordDate) continue;
    const keys = [r.workerId, (r.workerCedula || '').toUpperCase()].filter(Boolean);
    for (const k of keys) {
      if (r.recordDate > (lastDeliveryByWorker.get(k) || '')) {
        lastDeliveryByWorker.set(k, r.recordDate);
      }
    }
  }
  const nowMs = Date.now();
  const workersWithValidEpp = activeWorkers.filter((w) => {
    const dt = lastDeliveryByWorker.get(w.id) || lastDeliveryByWorker.get((w.cedula || '').toUpperCase());
    if (!dt) return false;
    const days = Math.floor((nowMs - new Date(dt).getTime()) / 86400000);
    return days <= 180;
  }).length;
  const eppCompliancePct =
    activeWorkers.length > 0 ? clampPct((workersWithValidEpp / activeWorkers.length) * 100) : 100;

  const activePayroll = payroll.filter((p) => p.status !== 'ANULADA');
  const paidPayroll = activePayroll.filter((p) => p.status === 'PAGADA' || p.status === 'APROBADA').length;
  const payrollPct = activePayroll.length > 0 ? clampPct((paidPayroll / activePayroll.length) * 100) : 100;
  const hiredCands = candidates.filter((c) => c.stage === 'CONTRATADO' || c.stage === 'SELECCIONADO').length;
  const hrEff =
    activeWorkers.length === 0 && activePayroll.length === 0
      ? 100
      : clampPct(eppCompliancePct * 0.6 + payrollPct * 0.4);

  // =========================================================================
  // 8. VENTAS Y COMERCIAL
  // =========================================================================
  const closedOpps = salesOpps.filter((o) => o.stage === 'GANADO' || o.stage === 'PERDIDO');
  const wonOpps = closedOpps.filter((o) => o.stage === 'GANADO').length;
  const winRatePct = closedOpps.length > 0 ? clampPct((wonOpps / closedOpps.length) * 100) : (salesOpps.length > 0 ? 75 : 100);
  const completedSpecial = specialServices.filter((s) => s.status === 'COMPLETADO' || s.status === 'FACTURADO').length;
  const specialPct = specialServices.length > 0 ? clampPct((completedSpecial / specialServices.length) * 100) : 100;
  const salesEff = clampPct(winRatePct * 0.6 + specialPct * 0.4);

  // =========================================================================
  // 9. RECEPCIÓN Y VIGILANCIA
  // =========================================================================
  const attendedReception = receptionLogs.filter((r) => r.status !== 'EN_ESPERA').length;
  const receptionEff = receptionLogs.length > 0 ? clampPct((attendedReception / receptionLogs.length) * 100) : 100;

  const departments: DepartmentKpiItem[] = [
    {
      id: 'purchases',
      moduleId: 'purchases',
      title: 'Compras y Cotizador',
      efficiencyPct: purchasesEff,
      tone: pctTone(purchasesEff),
      headline: priceVerdict,
      trendLabel:
        variancePct === null
          ? 'Sin variación'
          : variancePct <= 0
            ? `${Math.abs(variancePct).toFixed(1)}% más barato`
            : `+${variancePct.toFixed(1)}% más caro`,
      trendTone: priceTone,
      hasActivity: effectiveCurPurchases.length > 0,
      metrics: [
        { label: 'SKUs comparados', value: `${comparedSkus} (${cheaperCount} ↓ / ${pricierCount} ↑)`, tone: priceTone },
        { label: 'OC aprobadas/recibidas', value: `${purchaseClosurePct}% (${approvedOrReceived}/${effectiveCurPurchases.length})` },
        { label: 'Delivery Gratis', value: `${freeDelPct}%` },
      ],
    },
    {
      id: 'operations',
      moduleId: 'operations',
      title: 'Operaciones y Líderes',
      efficiencyPct: operationsEff,
      tone: pctTone(operationsEff),
      headline: `${leaders.length} líder(es) evaluados · ${visitsPct}% visitas · ${plansPct}% limpieza`,
      trendLabel: `${visitsDone}/${activeSchedules.length} visitas`,
      trendTone: pctTone(visitsPct),
      hasActivity: opsHasData,
      metrics: [
        { label: 'Visitas cumplidas', value: `${visitsPct}% (${visitsDone}/${activeSchedules.length})`, tone: pctTone(visitsPct) },
        { label: 'Limpieza por servicio', value: `${plansPct}% (${plansDone}/${servicePlans.length})`, tone: pctTone(plansPct) },
        { label: 'Supervisión / Asistencia', value: `${supPct}% / ${attPct}%` },
      ],
    },
    {
      id: 'catalogs',
      moduleId: 'catalogs',
      title: 'Almacén e Inventario',
      efficiencyPct: catalogsEff,
      tone: pctTone(catalogsEff),
      headline: `${healthyStockCount}/${products.length} SKUs sobre mínimo · ${notesCleanPct}% notas sin anulación`,
      trendLabel: `${products.length - healthyStockCount} críticos`,
      trendTone: products.length - healthyStockCount > 0 ? 'amber' : 'emerald',
      hasActivity: products.length > 0 || notes.length > 0,
      metrics: [
        { label: 'Stock saludable', value: `${stockHealthPct}% (${healthyStockCount}/${products.length})`, tone: pctTone(stockHealthPct) },
        { label: 'Notas limpias', value: `${notesCleanPct}% (${cleanNotesCount}/${notes.length})` },
        { label: 'Retornables disp.', value: `${retAvailPct}% (${returnables.length} reg.)` },
      ],
    },
    {
      id: 'transport',
      moduleId: 'transport',
      title: 'Transporte y Rutas',
      efficiencyPct: transportEff,
      tone: pctTone(transportEff),
      headline:
        pendingDispatchQueue > 0
          ? `${pendingDispatchQueue} nota(s) esperando ruta · ${stopEffPct}% entregas efectivas`
          : `${completedTrips}/${activeTripsScope.length} viajes completados · ${stopEffPct}% paradas`,
      trendLabel: pendingDispatchQueue > 0 ? `${pendingDispatchQueue} en cola` : 'Cola al día',
      trendTone: pendingDispatchQueue > 0 ? 'amber' : 'emerald',
      hasActivity: activeTripsScope.length > 0 || pendingDispatchQueue > 0,
      metrics: [
        { label: 'Viajes completados', value: `${tripCompletionPct}% (${completedTrips}/${activeTripsScope.length})` },
        { label: 'Paradas entregadas', value: `${stopEffPct}% (${deliveredStops}/${allStops.length})` },
        { label: 'Solicitudes en cola', value: `${pendingDispatchQueue}`, tone: pendingDispatchQueue > 0 ? 'amber' : 'emerald' },
      ],
    },
    {
      id: 'machinery',
      moduleId: 'machinery',
      title: 'Maquinarias y Flota',
      efficiencyPct: machineryEff,
      tone: pctTone(machineryEff),
      headline: `${machOperational}/${machinery.length} máquinas operativas · ${maintPct}% preventivo`,
      trendLabel: `${machinery.length - machOperational} en taller`,
      trendTone: machinery.length - machOperational > 0 ? 'amber' : 'emerald',
      hasActivity: machinery.length > 0 || activeMaint.length > 0,
      metrics: [
        { label: 'Flota operativa', value: `${machAvailPct}% (${machOperational}/${machinery.length})`, tone: pctTone(machAvailPct) },
        { label: 'Preventivo ejecutado', value: `${maintPct}% (${maintExecuted}/${activeMaint.length})`, tone: pctTone(maintPct) },
        { label: 'Equipos por reparar', value: `${machinery.filter((m) => m.status === 'POR_REPARAR').length}` },
      ],
    },
    {
      id: 'finance',
      moduleId: 'finance',
      title: 'Administración y SENIAT',
      efficiencyPct: financeEff,
      tone: pctTone(financeEff),
      headline: `${cxpPaidPct}% CxP pagadas · ${seniatPct}% retenciones IVA al día`,
      trendLabel: `${cxcPct}% cobranza CxC`,
      trendTone: pctTone(seniatPct),
      hasActivity: activeVInv.length > 0 || activeCInv.length > 0,
      metrics: [
        { label: 'CxP pagadas', value: `${cxpPaidPct}% (${paidVInv}/${activeVInv.length})` },
        { label: 'Retenciones SENIAT', value: `${seniatPct}% (${retIssued}/${retRequired.length})`, tone: pctTone(seniatPct) },
        { label: 'Cobranza CxC', value: `${cxcPct}%` },
      ],
    },
    {
      id: 'hr',
      moduleId: 'hr',
      title: 'Talento Humano y EPP',
      efficiencyPct: hrEff,
      tone: pctTone(hrEff),
      headline: `${eppCompliancePct}% personal con EPP vigente (<180d) · ${payrollPct}% nómina`,
      trendLabel: `${workersWithValidEpp}/${activeWorkers.length} dotados`,
      trendTone: pctTone(eppCompliancePct),
      hasActivity: activeWorkers.length > 0 || activePayroll.length > 0,
      metrics: [
        { label: 'Vigencia EPP LOPCYMAT', value: `${eppCompliancePct}% (${workersWithValidEpp}/${activeWorkers.length})`, tone: pctTone(eppCompliancePct) },
        { label: 'Nómina procesada', value: `${payrollPct}% (${paidPayroll}/${activePayroll.length})` },
        { label: 'Selección/Contratados', value: `${hiredCands}/${candidates.length}` },
      ],
    },
    {
      id: 'sales',
      moduleId: 'sales',
      title: 'Ventas y Servicios Esp.',
      efficiencyPct: salesEff,
      tone: pctTone(salesEff),
      headline: `${winRatePct}% tasa cierre comercial · ${specialPct}% servicios especiales`,
      trendLabel: `${salesOpps.length} oportunidades`,
      trendTone: pctTone(salesEff),
      hasActivity: salesOpps.length > 0 || specialServices.length > 0,
      metrics: [
        { label: 'Cierre ganado', value: `${winRatePct}% (${wonOpps}/${closedOpps.length})` },
        { label: 'Serv. Especiales', value: `${specialPct}% (${completedSpecial}/${specialServices.length})` },
        { label: 'Pipeline activo', value: `${salesOpps.filter((o) => o.stage !== 'GANADO' && o.stage !== 'PERDIDO').length} abiertas` },
      ],
    },
    {
      id: 'reception',
      moduleId: 'reception',
      title: 'Recepción y Vigilancia',
      efficiencyPct: receptionEff,
      tone: pctTone(receptionEff),
      headline: `${attendedReception}/${receptionLogs.length} registros atendidos/cerrados`,
      trendLabel: `${receptionLogs.length - attendedReception} en espera`,
      trendTone: receptionLogs.length - attendedReception > 0 ? 'amber' : 'emerald',
      hasActivity: receptionLogs.length > 0,
      metrics: [
        { label: 'Atendidos / Cerrados', value: `${attendedReception}/${receptionLogs.length}` },
        { label: 'En espera', value: `${receptionLogs.length - attendedReception}` },
        { label: 'Eficiencia atención', value: `${receptionEff}%` },
      ],
    },
  ];

  const activeDepts = departments.filter((d) => d.hasActivity);
  const scoredDepts = activeDepts.length > 0 ? activeDepts : departments;
  const globalEfficiencyPct = clampPct(
    scoredDepts.reduce((sum, d) => sum + d.efficiencyPct, 0) / scoredDepts.length
  );

  return {
    yearMonth,
    prevYearMonth: prevYm,
    globalEfficiencyPct,
    globalTone: pctTone(globalEfficiencyPct),
    departments,
    leaders,
    purchasePriceSummary,
  };
}

export function printDepartmentKpisReportPdf(
  report: CompanyKpiReport,
  company: Company | null
): void {
  const esc = (s: string) =>
    String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');
  const logo = company ? resolveCompanyLogoSrc(company) : '';
  const deptRows = report.departments
    .map(
      (d) => `<tr>
        <td><strong>${esc(d.title)}</strong></td>
        <td style="text-align:center;font-weight:800;">${d.efficiencyPct}%</td>
        <td>${esc(d.trendLabel || '—')}</td>
        <td>${esc(d.headline)}</td>
        <td>${d.metrics.map((m) => `${esc(m.label)}: ${esc(m.value)}`).join(' · ')}</td>
      </tr>`
    )
    .join('');

  const leaderRows =
    report.leaders.length === 0
      ? '<tr><td colspan="6" style="text-align:center;color:#64748b;">Sin líderes con actividades en el período.</td></tr>'
      : report.leaders
          .map(
            (l) => `<tr>
              <td><strong>${esc(l.leaderName)}</strong></td>
              <td style="text-align:center;">${l.assignedSites}</td>
              <td style="text-align:center;">${l.visitsDone}/${l.visitsTotal}</td>
              <td style="text-align:center;">${l.cleaningDone}/${l.cleaningTotal}</td>
              <td style="text-align:center;">${l.conformeCount}/${l.supervisionsCount}</td>
              <td style="text-align:center;font-weight:800;">${l.efficiencyPct}%</td>
            </tr>`
          )
          .join('');

  printHtmlDocument(
    `Indicadores de Gestión — ${company?.shortName || 'Empresa'} — ${formatKpiMonthLabel(report.yearMonth)}`,
    `<div style="font-family:Inter,Arial,sans-serif;color:#0f172a;padding:12px;">
      <div style="display:flex;align-items:center;justify-content:space-between;border-bottom:2px solid #0f2744;padding-bottom:10px;margin-bottom:14px;">
        <div style="display:flex;align-items:center;gap:10px;">
          ${logo ? `<img src="${logo}" style="height:44px;width:44px;object-fit:contain;" />` : ''}
          <div>
            <div style="font-size:16px;font-weight:800;color:#0f2744;">${esc(company?.name || 'Kalpe ERP')}</div>
            <div style="font-size:11px;color:#475569;">INFORME DE INDICADORES DE GESTIÓN Y EFICIENCIA DEPARTAMENTAL</div>
          </div>
        </div>
        <div style="text-align:right;">
          <div style="font-size:12px;font-weight:700;">Período: ${esc(formatKpiMonthLabel(report.yearMonth))}</div>
          <div style="font-size:20px;font-weight:900;color:#0f2744;">Eficiencia Global: ${report.globalEfficiencyPct}%</div>
        </div>
      </div>

      <div style="background:#f8fafc;border:1px solid #cbd5e1;border-radius:8px;padding:10px 12px;margin-bottom:14px;font-size:12px;">
        <strong>Gestión de Compras (${esc(formatKpiMonthLabel(report.yearMonth))} vs ${esc(formatKpiMonthLabel(report.prevYearMonth))}):</strong>
        ${esc(report.purchasePriceSummary.verdictLabel)}
      </div>

      <h3 style="font-size:13px;margin:0 0 6px;color:#0f2744;">Eficiencia por Departamento</h3>
      <table style="width:100%;border-collapse:collapse;font-size:11px;margin-bottom:16px;" border="1" cellpadding="6">
        <thead style="background:#0f2744;color:#fff;">
          <tr><th>Departamento</th><th>Eficiencia</th><th>Tendencia</th><th>Resumen</th><th>Detalle KPI</th></tr>
        </thead>
        <tbody>${deptRows}</tbody>
      </table>

      <h3 style="font-size:13px;margin:0 0 6px;color:#0f2744;">Desempeño Individual por Líder de Operaciones</h3>
      <table style="width:100%;border-collapse:collapse;font-size:11px;" border="1" cellpadding="6">
        <thead style="background:#1e3a5f;color:#fff;">
          <tr><th>Líder</th><th>Sedes</th><th>Visitas</th><th>Limpieza Serv.</th><th>Supervisiones OK</th><th>Eficiencia</th></tr>
        </thead>
        <tbody>${leaderRows}</tbody>
      </table>
    </div>`
  );
}
