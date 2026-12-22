package com.kalpe.app.viewmodel

import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.CleaningCoverageStatus
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.InterCompanyRequestStatus
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.InvoiceWorkflowStage
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.SalesOpportunityType
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.SupervisionStatus
import com.kalpe.app.data.industrial.BatchExpirySemaphore
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.ProductionOrder
import com.kalpe.app.data.industrial.ProductionOrderStatus
import com.kalpe.app.data.distribution.ComodatoAsset
import com.kalpe.app.data.distribution.ComodatoStatus
import com.kalpe.app.data.distribution.DispatchLoad
import com.kalpe.app.data.distribution.DispatchLoadStatus
import com.kalpe.app.data.distribution.ReturnableContainerAccount
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.distribution.SalesOrderStatus
import com.kalpe.app.data.model.WorkspaceAccessRequest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ErpAlertSeverity(val rank: Int, val label: String) {
    CRITICA(0, "Crítica"),
    ALTA(1, "Urgente"),
    INFO(2, "Pendiente")
}

enum class ErpAlertCategory(val label: String) {
    TODAS("Todas"),
    CRITICAS("Críticas"),
    COMPRAS_CXP("Compras y Cuentas por Pagar"),
    OPERACIONES_STOCK("Operaciones y Stock"),
    RRHH_FLOTA("Talento Humano y Flota")
}

data class ErpAlertItem(
    val id: String,
    val severity: ErpAlertSeverity,
    val category: ErpAlertCategory,
    val title: String,
    val detail: String,
    val companyName: String,
    val targetDestination: ErpDestination,
    val targetPurchasesSubTab: Int? = null,
    val actionLabel: String = "Ir a resolver"
)

object ErpAlertsEngine {

    fun compute(
        snapshot: ErpWorkspaceSnapshot?,
        allowedDestinations: Set<ErpDestination>,
        activeRole: ErpUserRole,
        pendingAccessRequests: List<WorkspaceAccessRequest> = emptyList(),
        canApprovePurchases: Boolean = activeRole == ErpUserRole.GERENCIA,
        canPayInvoices: Boolean = activeRole.canPayInvoices,
        batches: List<InventoryBatch> = emptyList(),
        productionOrders: List<ProductionOrder> = emptyList(),
        salesOrders: List<SalesOrder> = emptyList(),
        dispatchLoads: List<DispatchLoad> = emptyList(),
        returnableAccounts: List<ReturnableContainerAccount> = emptyList(),
        comodatoAssets: List<ComodatoAsset> = emptyList()
    ): List<ErpAlertItem> {
        if (snapshot == null) return emptyList()
        val companyName = snapshot.activeCompany?.shortName
            ?: snapshot.activeCompany?.name
            ?: "Empresa"
        val activeCompanyId = snapshot.activeCompany?.id.orEmpty()
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val alerts = mutableListOf<ErpAlertItem>()

        // 0. Solicitudes de acceso al proyecto pendientes de aprobación y usuario/clave por Gerencia
        if (pendingAccessRequests.isNotEmpty() && ErpDestination.TEAM_AUDIT in allowedDestinations) {
            val emailsPreview = pendingAccessRequests.take(3).joinToString(", ") {
                it.applicantEmail.ifBlank { it.applicantName }
            }
            alerts += ErpAlertItem(
                id = "alert_pending_access_requests",
                severity = ErpAlertSeverity.CRITICA,
                category = ErpAlertCategory.RRHH_FLOTA,
                title = "${pendingAccessRequests.size} solicitud(es) de ingreso al proyecto",
                detail = "$emailsPreview espera aprobación y asignación de su usuario y clave en Equipo y Roles.",
                companyName = companyName,
                targetDestination = ErpDestination.TEAM_AUDIT,
                actionLabel = "Aprobar y Asignar"
            )
        }

        // 1. Inventario en 0 o bajo mínimo
        val zeroStockCount = snapshot.products.count { it.currentStock <= 0.0 }
        val lowStockCount = snapshot.products.count { it.currentStock > 0.0 && it.belowMinimum() }
        if (zeroStockCount > 0 && (ErpDestination.PURCHASES in allowedDestinations || ErpDestination.GROUP_LOANS in allowedDestinations)) {
            val target = if (ErpDestination.PURCHASES in allowedDestinations) ErpDestination.PURCHASES else ErpDestination.GROUP_LOANS
            alerts += ErpAlertItem(
                id = "alert_stock_zero",
                severity = ErpAlertSeverity.CRITICA,
                category = ErpAlertCategory.OPERACIONES_STOCK,
                title = "$zeroStockCount producto(s) agotados (Stock 0)",
                detail = "Requieren reposición inmediata desde Cotizador de Compras o préstamo entre empresas del grupo.",
                companyName = companyName,
                targetDestination = target,
                targetPurchasesSubTab = if (target == ErpDestination.PURCHASES) 1 else null,
                actionLabel = if (target == ErpDestination.PURCHASES) "Cotizar ahora" else "Pedir a Grupo"
            )
        }
        if (lowStockCount > 0 && ErpDestination.PURCHASES in allowedDestinations) {
            alerts += ErpAlertItem(
                id = "alert_stock_low",
                severity = ErpAlertSeverity.ALTA,
                category = ErpAlertCategory.OPERACIONES_STOCK,
                title = "$lowStockCount ítem(s) en stock mínimo",
                detail = "Inventario por debajo del umbral de seguridad en $companyName.",
                companyName = companyName,
                targetDestination = ErpDestination.PURCHASES,
                targetPurchasesSubTab = 1,
                actionLabel = "Ver Cotizador"
            )
        }

        // 2. Cotizaciones en espera de aprobación
        val pendingQuotes = snapshot.quoteDrafts.filter {
            it.statusEnum() == com.kalpe.app.data.model.QuoteDraftStatus.POR_APROBACION
        }
        if (pendingQuotes.isNotEmpty() && ErpDestination.PURCHASES in allowedDestinations) {
            alerts += ErpAlertItem(
                id = "alert_quotes_approval",
                severity = if (canApprovePurchases) ErpAlertSeverity.CRITICA else ErpAlertSeverity.ALTA,
                category = ErpAlertCategory.COMPRAS_CXP,
                title = "${pendingQuotes.size} cotización(es) por aprobación",
                detail = if (canApprovePurchases) {
                    "Revisa las cotizaciones guardadas en revisión para aprobar, rechazar o devolver a proceso."
                } else {
                    "Cotizaciones enviadas a revisión en espera de aprobación."
                },
                companyName = companyName,
                targetDestination = ErpDestination.PURCHASES,
                targetPurchasesSubTab = 1,
                actionLabel = "Revisar Cotizaciones"
            )
        }

        // 2B. Órdenes de Compra pendientes de aprobación
        val pendingPos = snapshot.purchaseRequests.filter { it.statusEnum() == PurchaseStatus.PENDIENTE }
        if (pendingPos.isNotEmpty() && ErpDestination.PURCHASES in allowedDestinations) {
            alerts += ErpAlertItem(
                id = "alert_po_approval",
                severity = if (canApprovePurchases) ErpAlertSeverity.CRITICA else ErpAlertSeverity.ALTA,
                category = ErpAlertCategory.COMPRAS_CXP,
                title = "${pendingPos.size} Orden(es) de Compra por aprobar",
                detail = if (canApprovePurchases) {
                    "Revisa el comparativo de proveedores y aprueba o rechaza la solicitud."
                } else {
                    "En espera de firma y aprobación de Gerencia o rol autorizado."
                },
                companyName = companyName,
                targetDestination = ErpDestination.PURCHASES,
                targetPurchasesSubTab = 0,
                actionLabel = "Revisar Orden"
            )
        }

        // 3. Cuentas por Pagar (4 etapas: Carga Compras -> Sol. Pago Admin -> Pago Gerencia -> Retención SENIAT)
        if (ErpDestination.FINANCE in allowedDestinations) {
            val activeVendorInvoices = snapshot.vendorInvoices.filter { it.statusEnum() != InvoiceStatus.ANULADA }
            val loadedByCompras = activeVendorInvoices.filter {
                it.workflowStageEnum() == InvoiceWorkflowStage.CARGADA_COMPRAS && it.statusEnum() != InvoiceStatus.PAGADA
            }
            val awaitingGerenciaPay = activeVendorInvoices.filter {
                it.workflowStageEnum() == InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN && it.statusEnum() != InvoiceStatus.PAGADA
            }
            val pendingRetentionEmail = activeVendorInvoices.filter {
                it.workflowStageEnum() == InvoiceWorkflowStage.PAGADA_GERENCIA
            }
            val overdueInvoices = activeVendorInvoices.filter {
                it.statusEnum() != InvoiceStatus.PAGADA && it.dueDate.isNotBlank() && it.dueDate <= todayIso
            }

            if (overdueInvoices.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_cxp_overdue",
                    severity = ErpAlertSeverity.CRITICA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "${overdueInvoices.size} factura(s) de proveedor vencidas o vencen hoy",
                    detail = "Revisar saldo pendiente en Cuentas por Pagar para evitar retraso con proveedores.",
                    companyName = companyName,
                    targetDestination = ErpDestination.FINANCE,
                    actionLabel = "Abrir Cuentas por Pagar"
                )
            }
            if (loadedByCompras.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_cxp_admin_sol",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "${loadedByCompras.size} factura(s) cargadas esperan Solicitud de Pago",
                    detail = "Administración debe generar la solicitud de pago en bolívares (con o sin retención) hacia Gerencia.",
                    companyName = companyName,
                    targetDestination = ErpDestination.FINANCE,
                    actionLabel = "Generar Solicitud"
                )
            }
            if (awaitingGerenciaPay.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_cxp_gerencia_pay",
                    severity = if (canPayInvoices) ErpAlertSeverity.CRITICA else ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "${awaitingGerenciaPay.size} pago(s) a proveedores esperan comprobante de pago",
                    detail = "Gerencia o Tesorería debe cargar el comprobante de pago para liberar retención y notificación.",
                    companyName = companyName,
                    targetDestination = ErpDestination.FINANCE,
                    actionLabel = "Cargar Pago"
                )
            }
            if (pendingRetentionEmail.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_cxp_send_retention",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "${pendingRetentionEmail.size} retención(es)/comprobante listos para enviar",
                    detail = "Administración debe emitir el comprobante de retención y enviarlo a los correos del proveedor.",
                    companyName = companyName,
                    targetDestination = ErpDestination.FINANCE,
                    actionLabel = "Enviar Correos"
                )
            }
        }

        // 4. Ventas ganadas pendientes de facturación o reclutamiento
        if (ErpDestination.SALES in allowedDestinations) {
            val wonPendingBilling = snapshot.salesOpportunities.filter {
                it.stageEnum() == SalesStage.GANADO && !it.billingNotified
            }
            val wonPendingStaff = snapshot.salesOpportunities.filter {
                it.stageEnum() == SalesStage.GANADO &&
                    it.typeEnum() == SalesOpportunityType.SERVICIO_FIJO &&
                    !it.recruitmentNotified
            }
            if (wonPendingBilling.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_sales_billing",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "${wonPendingBilling.size} venta(s) ganadas sin enviar a Facturación",
                    detail = "Envía los ítems cerrados a Administración y Contabilidad para emitir factura y despachar.",
                    companyName = companyName,
                    targetDestination = ErpDestination.SALES,
                    actionLabel = "Ir a Ventas"
                )
            }
            if (wonPendingStaff.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_sales_recruit",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.RRHH_FLOTA,
                    title = "${wonPendingStaff.size} servicio(s) fijos ganados sin activar Reclutamiento",
                    detail = "Notifica a Selección para evaluar operarios, médicos y tallas reales si no hay plantilla.",
                    companyName = companyName,
                    targetDestination = ErpDestination.SALES,
                    actionLabel = "Activar Selección"
                )
            }
        }

        // 5. Solicitudes de Stock Inter-Empresas pendientes de despacho
        if (ErpDestination.GROUP_LOANS in allowedDestinations) {
            val incomingGroupReqs = snapshot.interCompanyRequests.filter {
                it.statusEnum() == InterCompanyRequestStatus.PENDIENTE &&
                    (activeCompanyId.isBlank() || it.sourceCompanyId == activeCompanyId)
            }
            val anyPendingGroupReqs = snapshot.interCompanyRequests.filter {
                it.statusEnum() == InterCompanyRequestStatus.PENDIENTE
            }
            val targetList = if (incomingGroupReqs.isNotEmpty()) incomingGroupReqs else anyPendingGroupReqs
            if (targetList.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_intercompany_stock",
                    severity = if (incomingGroupReqs.isNotEmpty()) ErpAlertSeverity.CRITICA else ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${targetList.size} pedido(s) de inventario entre empresas",
                    detail = if (incomingGroupReqs.isNotEmpty()) {
                        "Otra empresa del grupo solicita insumos desde $companyName para nota de entrega interna."
                    } else {
                        "Solicitudes interempresa pendientes de aprobación y nota interna."
                    },
                    companyName = companyName,
                    targetDestination = ErpDestination.GROUP_LOANS,
                    actionLabel = "Gestionar Pedido"
                )
            }
        }

        // 6. Maquinaria: mantenimientos vencidos o para hoy
        if (ErpDestination.MACHINERY in allowedDestinations) {
            val overdueMaint = snapshot.maintenanceTasks.filter {
                it.statusEnum() == MaintenanceStatus.PENDIENTE && it.scheduledDate.isNotBlank() && it.scheduledDate < todayIso
            }
            val todayMaint = snapshot.maintenanceTasks.filter {
                it.statusEnum() == MaintenanceStatus.PENDIENTE && it.scheduledDate == todayIso
            }
            if (overdueMaint.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_machinery_overdue",
                    severity = ErpAlertSeverity.CRITICA,
                    category = ErpAlertCategory.RRHH_FLOTA,
                    title = "${overdueMaint.size} visita(s) de maquinaria atrasadas",
                    detail = "Visitas preventivas/correctivas con fecha vencida pendientes de cierre o reprogramación.",
                    companyName = companyName,
                    targetDestination = ErpDestination.MACHINERY,
                    actionLabel = "Ver Cronograma"
                )
            }
            if (todayMaint.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_machinery_today",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.RRHH_FLOTA,
                    title = "${todayMaint.size} mantenimiento(s) de maquinaria hoy",
                    detail = "Técnicos asignados para atención hoy ($todayIso) según disponibilidad.",
                    companyName = companyName,
                    targetDestination = ErpDestination.MACHINERY,
                    actionLabel = "Abrir Maquinarias"
                )
            }
        }

        // 7. Operaciones: vacantes o faltas sin cobertura Backup / novedades críticas
        if (ErpDestination.OPERATIONS in allowedDestinations) {
            val uncoveredCleaning = snapshot.cleaningSchedules.filter {
                it.statusEnum() == CleaningTaskStatus.PENDIENTE &&
                    (it.coverageEnum() == CleaningCoverageStatus.FALTA_NO_CUBIERTA ||
                        it.coverageEnum() == CleaningCoverageStatus.VACANTE_NO_CUBIERTA)
            }
            val criticalSupervisions = snapshot.operationSupervisions.filter {
                it.statusEnum() == SupervisionStatus.NOVEDAD_CRITICA
            }
            if (uncoveredCleaning.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_ops_uncovered",
                    severity = ErpAlertSeverity.CRITICA,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${uncoveredCleaning.size} servicio(s) con falta o vacante sin cubrir",
                    detail = "Asigna un trabajador Backup o solicita apoyo interempresa para cubrir el puesto.",
                    companyName = companyName,
                    targetDestination = ErpDestination.OPERATIONS,
                    actionLabel = "Cubrir en Operaciones"
                )
            } else if (criticalSupervisions.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_ops_supervision",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${criticalSupervisions.size} novedad(es) críticas en supervisión",
                    detail = "Reportadas por líderes de proyecto en recorridos de campo.",
                    companyName = companyName,
                    targetDestination = ErpDestination.OPERATIONS,
                    actionLabel = "Revisar Novedad"
                )
            }
        }

        // 8. RRHH y Selección
        if (ErpDestination.HR_PAYROLL in allowedDestinations) {
            val selectedNoUniformReq = snapshot.recruitmentCandidates.filter {
                it.stageEnum() == CandidateStage.SELECCIONADO && !it.uniformRequestedToWarehouse
            }
            if (selectedNoUniformReq.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_hr_uniforms",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.RRHH_FLOTA,
                    title = "${selectedNoUniformReq.size} candidato(s) listos sin solicitud de uniforme",
                    detail = "Envía las tallas reales probadas (uniformes nuevos o usados) a Almacén para emitir nota de entrega.",
                    companyName = companyName,
                    targetDestination = ErpDestination.HR_PAYROLL,
                    actionLabel = "Ir a Selección"
                )
            }
        }

        // 9. Recepción y Vigilancia (módulo independiente)
        if (ErpDestination.RECEPTION in allowedDestinations) {
            val waitingReception = snapshot.receptionLogs.filter {
                !it.validated || it.statusEnum() == ReceptionStatus.EN_ESPERA
            }
            if (waitingReception.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_hr_reception",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.RRHH_FLOTA,
                    title = "${waitingReception.size} movimiento(s) en Recepción sin validar",
                    detail = "Visitas, salidas de despacho o entregas en espera de validación física en garita.",
                    companyName = companyName,
                    targetDestination = ErpDestination.RECEPTION,
                    actionLabel = "Validar Recepción"
                )
            }
        }

        // 10. Alertas Industriales FEFO, Cuarentena QA y Manufactura (solo si el perfil habilita el módulo)
        val companyBatches = batches.filter { activeCompanyId.isBlank() || it.companyId == activeCompanyId }
        if (ErpDestination.WAREHOUSES_BATCHES in allowedDestinations && companyBatches.isNotEmpty()) {
            val activeCompanyBatches = companyBatches.filter { it.availableQty > 0.0 }
            val expiredCount = activeCompanyBatches.count {
                FefoBatchEngine.evaluateSemaphore(it.expirationDate, todayIso) == BatchExpirySemaphore.VENCIDO
            }
            val critical30dCount = activeCompanyBatches.count {
                FefoBatchEngine.evaluateSemaphore(it.expirationDate, todayIso) == BatchExpirySemaphore.CRITICO_30D
            }
            if (expiredCount > 0 || critical30dCount > 0) {
                alerts += ErpAlertItem(
                    id = "alert_fefo_expiry",
                    severity = if (expiredCount > 0) ErpAlertSeverity.CRITICA else ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = if (expiredCount > 0) "$expiredCount lote(s) vencidos y $critical30dCount por vencer (<=30d)"
                    else "$critical30dCount lote(s) en alerta FEFO <= 30 días",
                    detail = "Revisa la pestaña Lotes FEFO para priorizar despacho o retirar productos caducados.",
                    companyName = companyName,
                    targetDestination = ErpDestination.WAREHOUSES_BATCHES,
                    actionLabel = "Ver Lotes FEFO"
                )
            }
        }
        if (ErpDestination.MANUFACTURING in allowedDestinations) {
            val qaBatches = companyBatches.filter { it.qaEnum() == BatchQaStatus.CUARENTENA && it.availableQty > 0.0 }
            if (qaBatches.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_qa_quarantine",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${qaBatches.size} lote(s) en Cuarentena QA",
                    detail = "Esperando inspección de Calidad y dictamen para liberar stock vendible.",
                    companyName = companyName,
                    targetDestination = ErpDestination.MANUFACTURING,
                    actionLabel = "Inspeccionar QA"
                )
            }
            val qaOps = productionOrders.filter {
                (activeCompanyId.isBlank() || it.companyId == activeCompanyId) &&
                    it.statusEnum() == ProductionOrderStatus.EN_CUARENTENA_QA
            }
            if (qaOps.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_mfg_op_qa",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${qaOps.size} Orden(es) de Producción esperando liberación QA",
                    detail = "Valida parámetros de laboratorio y adjunta certificado COA.",
                    companyName = companyName,
                    targetDestination = ErpDestination.MANUFACTURING,
                    actionLabel = "Abrir Manufactura"
                )
            }
        }

        // 11. Alertas Distribución DSD, Envases Retornables y Comodatos (solo si el perfil habilita el módulo)
        if (ErpDestination.DISTRIBUTION_DSD in allowedDestinations) {
            val openLoads = dispatchLoads.filter {
                (activeCompanyId.isBlank() || it.companyId == activeCompanyId) &&
                    (it.statusEnum() == DispatchLoadStatus.EN_RUTA || it.statusEnum() == DispatchLoadStatus.PENDIENTE_LIQUIDACION)
            }
            if (openLoads.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_dsd_open_loads",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${openLoads.size} carga(s) DSD en ruta sin liquidar",
                    detail = "Registra retornos buenos, averías y cuadre de cobranza al retorno del camión.",
                    companyName = companyName,
                    targetDestination = ErpDestination.DISTRIBUTION_DSD,
                    actionLabel = "Liquidar Rutas"
                )
            }
            val blockedClients = snapshot.clients.count {
                it.creditBlocked || (it.creditLimitUsd > 0.0 && it.currentBalanceUsd > it.creditLimitUsd)
            }
            if (blockedClients > 0) {
                alerts += ErpAlertItem(
                    id = "alert_dsd_credit_clients",
                    severity = ErpAlertSeverity.ALTA,
                    category = ErpAlertCategory.COMPRAS_CXP,
                    title = "$blockedClients cliente(s) con límite de crédito excedido o bloqueado",
                    detail = "Solo Gerencia/Administración puede autorizar excepciones de despacho.",
                    companyName = companyName,
                    targetDestination = ErpDestination.DISTRIBUTION_DSD,
                    actionLabel = "Ver Preventas"
                )
            }
        }
        if (ErpDestination.RETURNABLES_ASSETS in allowedDestinations) {
            val highEnvases = returnableAccounts.filter {
                (activeCompanyId.isBlank() || it.companyId == activeCompanyId) && it.balanceQty >= 20
            }
            if (highEnvases.isNotEmpty()) {
                alerts += ErpAlertItem(
                    id = "alert_returnables_high",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "${highEnvases.size} cliente(s) con >=20 envases retornables en calle",
                    detail = "Programa recolección de vacíos o cobro de depósito en garantía.",
                    companyName = companyName,
                    targetDestination = ErpDestination.RETURNABLES_ASSETS,
                    actionLabel = "Ver Envases"
                )
            }
            val monthPrefix = todayIso.take(7)
            val underTargetComodatos = comodatoAssets.count { asset ->
                (activeCompanyId.isBlank() || asset.companyId == activeCompanyId) &&
                    asset.statusEnum() == ComodatoStatus.INSTALADO &&
                    asset.minMonthlyPurchaseUsd > 0.0 &&
                    maxOf(
                        salesOrders.filter {
                            it.clientId == asset.clientId && it.deliveryDate.startsWith(monthPrefix) &&
                                it.statusEnum() != SalesOrderStatus.CANCELADO
                        }.sumOf { it.totalUsd },
                        snapshot.clientInvoices.filter {
                            it.clientName.equals(asset.clientName, ignoreCase = true) &&
                                it.issueDate.startsWith(monthPrefix) &&
                                it.statusEnum() != com.kalpe.app.data.model.ClientInvoiceStatus.ANULADA
                        }.sumOf { it.totalUsd }
                    ) < asset.minMonthlyPurchaseUsd
            }
            if (underTargetComodatos > 0) {
                alerts += ErpAlertItem(
                    id = "alert_comodato_goal",
                    severity = ErpAlertSeverity.INFO,
                    category = ErpAlertCategory.OPERACIONES_STOCK,
                    title = "$underTargetComodatos equipo(s) en comodato bajo meta mensual",
                    detail = "Revisa el cumplimiento de compra mínima mensual por cliente.",
                    companyName = companyName,
                    targetDestination = ErpDestination.RETURNABLES_ASSETS,
                    actionLabel = "Auditar Comodatos"
                )
            }
        }

        return alerts.sortedBy { it.severity.rank }
    }
}
