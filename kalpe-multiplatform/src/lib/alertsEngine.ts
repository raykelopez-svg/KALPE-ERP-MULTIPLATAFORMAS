import type { ErpModuleId, ErpSnapshot } from './types';
import { belongsToCompanyAccessRequest, todayIso } from './formatters';
import { evaluateBatchSemaphore, resolveEnabledModules } from '../types/industrial';

export type AlertSeverity = 'CRITICA' | 'MEDIA' | 'INFO';

export interface ErpOperationalAlert {
  id: string;
  severity: AlertSeverity;
  title: string;
  detail: string;
  count: number;
  moduleId: ErpModuleId;
}

/**
 * 1:1 mirror of Android `ErpAlertsEngine`: computes prioritized daily operational
 * alerts scoped strictly to the active company.
 */
export function buildOperationalAlerts(snapshot: ErpSnapshot): ErpOperationalAlert[] {
  const company = snapshot.activeCompany;
  if (!company) return [];
  const cid = company.id;
  const today = todayIso();
  const alerts: ErpOperationalAlert[] = [];

  // 1. Stock crítico / agotado
  const lowStock = snapshot.products.filter((p) => p.companyId === cid && p.currentStock <= p.minStock);
  const zeroStock = lowStock.filter((p) => p.currentStock <= 0);
  if (lowStock.length > 0) {
    alerts.push({
      id: 'stock_min',
      severity: zeroStock.length > 0 ? 'CRITICA' : 'MEDIA',
      title: zeroStock.length > 0 ? 'Productos agotados / stock mínimo' : 'Productos en stock mínimo',
      detail: `${zeroStock.length} agotado(s) · ${lowStock.length} en punto de reposición`,
      count: lowStock.length,
      moduleId: 'catalogs',
    });
  }

  // 2. Compras pendientes de aprobación
  const pendingOc = snapshot.purchaseRequests.filter((p) => p.companyId === cid && p.status === 'PENDIENTE');
  if (pendingOc.length > 0) {
    alerts.push({
      id: 'pending_oc',
      severity: pendingOc.some((p) => p.urgency === 'CRITICA' || p.urgency === 'ALTA') ? 'CRITICA' : 'MEDIA',
      title: 'Órdenes de compra por aprobar',
      detail: `${pendingOc.length} solicitud(es) esperando decisión de Gerencia`,
      count: pendingOc.length,
      moduleId: 'purchases',
    });
  }

  // 3. Cotizaciones por aprobación
  const pendingQuotes = snapshot.quoteDrafts.filter((q) => q.companyId === cid && q.status === 'POR_APROBACION');
  if (pendingQuotes.length > 0) {
    alerts.push({
      id: 'pending_quotes',
      severity: 'MEDIA',
      title: 'Cotizaciones enviadas a aprobación',
      detail: `${pendingQuotes.length} lote(s) de cotización esperando revisión`,
      count: pendingQuotes.length,
      moduleId: 'purchases',
    });
  }

  // 4. Facturas CxP vencidas o abiertas
  const openCxp = snapshot.vendorInvoices.filter(
    (i) => i.companyId === cid && (i.status === 'PENDIENTE' || i.status === 'ABONADA')
  );
  const overdueCxp = openCxp.filter((i) => i.dueDate && i.dueDate < today);
  if (openCxp.length > 0) {
    alerts.push({
      id: 'open_cxp',
      severity: overdueCxp.length > 0 ? 'CRITICA' : 'MEDIA',
      title: overdueCxp.length > 0 ? 'Facturas CxP vencidas y abiertas' : 'Facturas CxP por pagar',
      detail:
        overdueCxp.length > 0
          ? `${overdueCxp.length} vencida(s) · ${openCxp.length} abiertas en total`
          : `${openCxp.length} factura(s) pendiente(s) de pago`,
      count: openCxp.length,
      moduleId: 'finance',
    });
  }

  // 5. Facturas Clientes CxC vencidas
  const openCxc = snapshot.clientInvoices.filter(
    (i) => i.companyId === cid && (i.status === 'EMITIDA' || i.status === 'ABONADA')
  );
  const overdueCxc = openCxc.filter((i) => i.dueDate && i.dueDate < today);
  if (overdueCxc.length > 0) {
    alerts.push({
      id: 'overdue_cxc',
      severity: 'CRITICA',
      title: 'Cuentas por Cobrar vencidas',
      detail: `${overdueCxc.length} factura(s) de clientes superaron la fecha de vencimiento`,
      count: overdueCxc.length,
      moduleId: 'finance',
    });
  }

  // 6. Maquinaria por reparar / mantenimientos vencidos
  const repairMach = snapshot.machineryAssets.filter((m) => m.companyId === cid && m.status === 'POR_REPARAR');
  const overdueMaint = snapshot.maintenanceTasks.filter(
    (t) => t.companyId === cid && t.status !== 'EJECUTADA' && t.scheduledDate && t.scheduledDate < today
  );
  if (repairMach.length > 0 || overdueMaint.length > 0) {
    alerts.push({
      id: 'machinery_alerts',
      severity: overdueMaint.length > 0 ? 'CRITICA' : 'MEDIA',
      title: 'Flota y mantenimientos atrasados',
      detail: `${repairMach.length} equipo(s) por reparar · ${overdueMaint.length} mantenimiento(s) vencido(s)`,
      count: repairMach.length + overdueMaint.length,
      moduleId: 'machinery',
    });
  }

  // 7. EPP / Uniformes con reposición vencida (> 180 días LOPCYMAT)
  const sixMonthsAgo = new Date(Date.now() - 180 * 86400000).toISOString().slice(0, 10);
  const overdueEpp = snapshot.eppRecords.filter(
    (e) => e.companyId === cid && e.recordType === 'ENTREGA' && Boolean(e.recordDate) && (e.recordDate || '') <= sixMonthsAgo
  );
  if (overdueEpp.length > 0) {
    alerts.push({
      id: 'overdue_epp',
      severity: 'MEDIA',
      title: 'Dotaciones EPP / Uniformes por renovar',
      detail: `${overdueEpp.length} registro(s) alcanzaron su fecha de reposición LOPCYMAT`,
      count: overdueEpp.length,
      moduleId: 'epp',
    });
  }

  // 8. Préstamos interempresa pendientes
  const pendingLoans =
    snapshot.workerLoans.filter(
      (l) => l.status === 'PENDIENTE' && (l.hiringCompanyId === cid || l.borrowingCompanyId === cid)
    ).length +
    snapshot.interCompanyRequests.filter(
      (r) => r.status === 'PENDIENTE' && (r.sourceCompanyId === cid || r.requestingCompanyId === cid)
    ).length;
  if (pendingLoans > 0) {
    alerts.push({
      id: 'group_loans',
      severity: 'MEDIA',
      title: 'Préstamos interempresa pendientes',
      detail: `${pendingLoans} solicitud(es) de personal o insumos entre empresas del grupo`,
      count: pendingLoans,
      moduleId: 'group_loans',
    });
  }

  // 9. Solicitudes de acceso del equipo
  const pendingAccess = snapshot.accessRequests.filter(
    (r) => r.status === 'PENDIENTE' && belongsToCompanyAccessRequest(r, company, snapshot.inviteCodes)
  );
  if (pendingAccess.length > 0) {
    alerts.push({
      id: 'access_requests',
      severity: 'INFO',
      title: 'Solicitudes de ingreso al equipo',
      detail: `${pendingAccess.length} colaborador(es) esperando aprobación para ${company.shortName}`,
      count: pendingAccess.length,
      moduleId: 'team',
    });
  }

  // 10. Recepción en espera
  const openReception = snapshot.receptionLogs.filter((r) => r.companyId === cid && r.status === 'EN_ESPERA');
  if (openReception.length > 0) {
    alerts.push({
      id: 'reception_wait',
      severity: 'INFO',
      title: 'Visitas / paquetes en espera en Recepción',
      detail: `${openReception.length} registro(s) sin salida confirmada en garita`,
      count: openReception.length,
      moduleId: 'reception',
    });
  }

  // 11. Servicios Especiales en ejecución
  const activeServices = snapshot.specialServices.filter(
    (s) => s.companyId === cid && (s.status === 'EN_EJECUCION' || s.status === 'PROGRAMADO')
  );
  if (activeServices.length > 0) {
    alerts.push({
      id: 'special_services',
      severity: 'INFO',
      title: 'Servicios Especiales activos / por cerrar',
      detail: `${activeServices.length} servicio(s) con insumos por conciliar al cierre`,
      count: activeServices.length,
      moduleId: 'deliveries',
    });
  }

  // 12. Alertas Industriales FEFO & Calidad QA (gated por Perfil de Industria)
  const enabledMods = resolveEnabledModules(company, snapshot.workspace);
  const compBatches = (snapshot.inventoryBatches || []).filter((b) => b.companyId === cid);
  if (enabledMods.has('MULTIALMACEN_FEFO') && compBatches.length > 0) {
    const activeBatches = compBatches.filter((b) => Number(b.availableQty || 0) > 0);
    const expiredCount = activeBatches.filter((b) => evaluateBatchSemaphore(b.expirationDate, today) === 'VENCIDO').length;
    const crit30Count = activeBatches.filter((b) => evaluateBatchSemaphore(b.expirationDate, today) === 'CRITICO_30D').length;
    if (expiredCount > 0 || crit30Count > 0) {
      alerts.push({
        id: 'fefo_batches_expiry',
        severity: expiredCount > 0 ? 'CRITICA' : 'MEDIA',
        title: expiredCount > 0 ? 'Lotes vencidos / por vencer FEFO' : 'Lotes por vencer <= 30 días',
        detail: `${expiredCount} vencido(s) · ${crit30Count} críticos en almacenes`,
        count: expiredCount + crit30Count,
        moduleId: 'warehouses_batches',
      });
    }
  }
  if (enabledMods.has('MANUFACTURA_QA')) {
    const qaQuarantine = compBatches.filter((b) => b.qaStatus === 'CUARENTENA' && Number(b.availableQty || 0) > 0);
    if (qaQuarantine.length > 0) {
      alerts.push({
        id: 'qa_quarantine',
        severity: 'MEDIA',
        title: 'Lotes en Cuarentena QA',
        detail: `${qaQuarantine.length} lote(s) esperando dictamen y certificado COA`,
        count: qaQuarantine.length,
        moduleId: 'manufacturing',
      });
    }
  }

  // 13. Alertas Distribución DSD y Envases/Comodatos (gated por Perfil de Industria)
  if (enabledMods.has('DISTRIBUCION_DSD')) {
    const openLoads = (snapshot.dispatchLoads || []).filter(
      (l) => l.companyId === cid && l.status !== 'LIQUIDADA' && l.status !== 'CANCELADA'
    );
    if (openLoads.length > 0) {
      alerts.push({
        id: 'dsd_open_loads',
        severity: 'MEDIA',
        title: 'Rutas DSD por liquidar',
        detail: `${openLoads.length} carga(s) de camión activas o pendientes de cierre`,
        count: openLoads.length,
        moduleId: 'distribution_dsd',
      });
    }
    const creditBlocked = snapshot.clients.filter(
      (c) =>
        c.companyId === cid &&
        (c.creditBlocked || (Number(c.creditLimitUsd || 0) > 0 && Number(c.currentBalanceUsd || 0) > Number(c.creditLimitUsd || 0)))
    );
    if (creditBlocked.length > 0) {
      alerts.push({
        id: 'dsd_credit_blocked',
        severity: 'CRITICA',
        title: 'Clientes bloqueados / límite crédito DSD',
        detail: `${creditBlocked.length} cliente(s) superaron su límite o tienen bloqueo de crédito`,
        count: creditBlocked.length,
        moduleId: 'distribution_dsd',
      });
    }
  }
  if (enabledMods.has('ENVASES_COMODATO')) {
    const highDebtContainers = (snapshot.returnableContainers || []).filter(
      (a) => a.companyId === cid && Number(a.balanceQty || 0) >= 20
    );
    if (highDebtContainers.length > 0) {
      alerts.push({
        id: 'high_returnables_debt',
        severity: 'MEDIA',
        title: 'Clientes con deuda alta de envases (>=20)',
        detail: `${highDebtContainers.length} cuenta(s) con 20 o más envases retornables en calle`,
        count: highDebtContainers.length,
        moduleId: 'returnables_assets',
      });
    }
    const currentMonth = today.slice(0, 7);
    const activeComodatos = (snapshot.comodatoAssets || []).filter(
      (a) => a.companyId === cid && a.status === 'INSTALADO' && Number(a.minMonthlyPurchaseUsd || 0) > 0
    );
    const underTargetComodatos = activeComodatos.filter((asset) => {
      const sales = snapshot.clientInvoices
        .filter((inv) => inv.companyId === cid && inv.status !== 'ANULADA' && (inv.issueDate || '').startsWith(currentMonth) && inv.clientName.trim().toLowerCase() === asset.clientName.trim().toLowerCase())
        .reduce((acc, i) => acc + Number(i.totalUsd || 0), 0);
      return sales < Number(asset.minMonthlyPurchaseUsd || 0);
    });
    if (underTargetComodatos.length > 0) {
      alerts.push({
        id: 'comodatos_under_target',
        severity: 'INFO',
        title: 'Comodatos bajo meta mensual de compra',
        detail: `${underTargetComodatos.length} equipo(s) comodato no alcanzan aún la cuota mensual`,
        count: underTargetComodatos.length,
        moduleId: 'returnables_assets',
      });
    }
  }

  const order: Record<AlertSeverity, number> = { CRITICA: 0, MEDIA: 1, INFO: 2 };
  return alerts.sort((a, b) => order[a.severity] - order[b.severity]);
}
