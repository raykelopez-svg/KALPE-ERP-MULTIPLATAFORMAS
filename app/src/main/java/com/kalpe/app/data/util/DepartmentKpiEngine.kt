package com.kalpe.app.data.util

import com.kalpe.app.data.model.AttendanceStatus
import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.model.SupervisionStatus
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.viewmodel.ErpDestination
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

enum class KpiTone { EMERALD, AMBER, CRIMSON, PRIMARY }

enum class DepartmentKpiId {
    PURCHASES,
    OPERATIONS,
    CATALOGS,
    TRANSPORT,
    MACHINERY,
    FINANCE,
    HR,
    SALES,
    RECEPTION
}

data class DepartmentSubMetric(
    val label: String,
    val value: String,
    val tone: KpiTone? = null
)

data class DepartmentKpiItem(
    val id: DepartmentKpiId,
    val destination: ErpDestination,
    val title: String,
    val efficiencyPct: Int,
    val tone: KpiTone,
    val headline: String,
    val trendLabel: String = "",
    val trendTone: KpiTone = tone,
    val hasActivity: Boolean = true,
    val metrics: List<DepartmentSubMetric> = emptyList()
)

data class LeaderKpiRow(
    val leaderName: String,
    val assignedSites: Int,
    val visitsTotal: Int,
    val visitsDone: Int,
    val cleaningTotal: Int,
    val cleaningDone: Int,
    val supervisionsCount: Int,
    val conformeCount: Int,
    val attendanceTotal: Int,
    val attendancePresent: Int,
    val efficiencyPct: Int,
    val tone: KpiTone
)

data class PurchasePriceComparisonSummary(
    val comparedSkus: Int,
    val variancePct: Double?,
    val estimatedDeltaUsd: Double,
    val verdictLabel: String,
    val tone: KpiTone,
    val cheaperCount: Int,
    val pricierCount: Int
)

data class CompanyKpiReport(
    val yearMonth: String,
    val prevYearMonth: String,
    val globalEfficiencyPct: Int,
    val globalTone: KpiTone,
    val departments: List<DepartmentKpiItem>,
    val leaders: List<LeaderKpiRow>,
    val purchasePriceSummary: PurchasePriceComparisonSummary
)

object DepartmentKpiEngine {
    private val monthNamesEs = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    fun currentYearMonth(): String {
        val cal = Calendar.getInstance()
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun shiftYearMonth(ym: String, deltaMonths: Int): String {
        val parts = ym.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatMonthLabel(ym: String): String {
        val parts = ym.split("-")
        val y = parts.getOrNull(0).orEmpty()
        val mIdx = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        return "${monthNamesEs[mIdx]} $y"
    }

    private fun pctTone(pct: Int): KpiTone = when {
        pct >= 85 -> KpiTone.EMERALD
        pct >= 65 -> KpiTone.AMBER
        else -> KpiTone.CRIMSON
    }

    private fun clampPct(v: Double): Int =
        if (v.isNaN() || v.isInfinite()) 0 else v.roundToInt().coerceIn(0, 100)

    private fun isoFromDate(d: Date?): String {
        if (d == null) return ""
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
    }

    private fun inMonth(dateIso: String, ym: String): Boolean =
        dateIso.isNotBlank() && dateIso.startsWith(ym)

    private data class SkuCostAgg(var totalQty: Double = 0.0, var totalCost: Double = 0.0) {
        val avg: Double get() = if (totalQty > 0.0) totalCost / totalQty else 0.0
    }

    private fun buildSkuAvgUnitCosts(requests: List<PurchaseRequest>): Map<String, SkuCostAgg> {
        val map = linkedMapOf<String, SkuCostAgg>()
        for (req in requests) {
            if (req.statusEnum() == PurchaseStatus.RECHAZADA) continue
            for (item in req.parsedItems()) {
                val key = item.sku.ifBlank { item.description }.trim().uppercase(Locale.ROOT)
                if (key.isBlank() || item.unitCostUsd <= 0.0 || item.quantity <= 0.0) continue
                val agg = map.getOrPut(key) { SkuCostAgg() }
                agg.totalQty += item.quantity
                agg.totalCost += item.quantity * item.unitCostUsd
            }
        }
        return map
    }

    fun compute(
        snapshot: ErpWorkspaceSnapshot,
        yearMonth: String = currentYearMonth()
    ): CompanyKpiReport {
        val prevYm = shiftYearMonth(yearMonth, -1)

        // 1. COMPRAS — Variación mensual de precios (más barato vs más caro)
        val curPurchases = snapshot.purchaseRequests.filter { r ->
            val dt = isoFromDate(r.createdAt?.toDate()).ifBlank { r.paymentDate }
            inMonth(dt, yearMonth)
        }
        val prevPurchases = snapshot.purchaseRequests.filter { r ->
            val dt = isoFromDate(r.createdAt?.toDate()).ifBlank { r.paymentDate }
            inMonth(dt, prevYm)
        }
        val effectiveCurPurchases = curPurchases.ifEmpty { snapshot.purchaseRequests }

        val curCosts = buildSkuAvgUnitCosts(effectiveCurPurchases)
        val prevCosts = buildSkuAvgUnitCosts(prevPurchases)
        val catalogCostBySku = hashMapOf<String, Double>()
        for (p in snapshot.products) {
            if (p.averageCostUsd > 0.0) {
                catalogCostBySku[p.sku.trim().uppercase(Locale.ROOT)] = p.averageCostUsd
                catalogCostBySku[p.description.trim().uppercase(Locale.ROOT)] = p.averageCostUsd
            }
        }

        var baseTotalUsd = 0.0
        var curTotalUsd = 0.0
        var comparedSkus = 0
        var cheaperCount = 0
        var pricierCount = 0
        for ((sku, cur) in curCosts) {
            val refAvg = prevCosts[sku]?.avg ?: catalogCostBySku[sku] ?: 0.0
            if (refAvg <= 0.0) continue
            comparedSkus++
            baseTotalUsd += refAvg * cur.totalQty
            curTotalUsd += cur.totalCost
            if (cur.avg < refAvg * 0.995) cheaperCount++
            else if (cur.avg > refAvg * 1.005) pricierCount++
        }

        val variancePct = if (baseTotalUsd > 0.0) ((curTotalUsd - baseTotalUsd) / baseTotalUsd) * 100.0 else null
        val estimatedDeltaUsd = curTotalUsd - baseTotalUsd
        val priceVerdict: String
        val priceTone: KpiTone
        val priceScore: Int
        when {
            variancePct == null -> {
                priceVerdict = "Sin historial comparable"
                priceTone = KpiTone.PRIMARY
                priceScore = 80
            }
            variancePct <= -1.0 -> {
                priceVerdict = String.format(
                    Locale.US,
                    "Compró %.1f%% más barato (Ahorro $%.2f)",
                    abs(variancePct),
                    abs(estimatedDeltaUsd)
                )
                priceTone = KpiTone.EMERALD
                priceScore = clampPct(92.0 + min(8.0, abs(variancePct)))
            }
            variancePct >= 1.0 -> {
                priceVerdict = String.format(
                    Locale.US,
                    "Compró %.1f%% más caro (+$%.2f)",
                    variancePct,
                    estimatedDeltaUsd
                )
                priceTone = if (variancePct >= 6.0) KpiTone.CRIMSON else KpiTone.AMBER
                priceScore = clampPct(85.0 - variancePct * 2.5)
            }
            else -> {
                priceVerdict = "Precios estables (±1% vs mes anterior)"
                priceTone = KpiTone.EMERALD
                priceScore = 90
            }
        }

        val purchasePriceSummary = PurchasePriceComparisonSummary(
            comparedSkus = comparedSkus,
            variancePct = variancePct,
            estimatedDeltaUsd = estimatedDeltaUsd,
            verdictLabel = priceVerdict,
            tone = priceTone,
            cheaperCount = cheaperCount,
            pricierCount = pricierCount
        )

        val approvedOrRec = effectiveCurPurchases.count {
            it.statusEnum() == PurchaseStatus.APROBADA || it.statusEnum() == PurchaseStatus.RECIBIDA
        }
        val purchaseClosurePct = if (effectiveCurPurchases.isNotEmpty()) {
            clampPct(approvedOrRec * 100.0 / effectiveCurPurchases.size)
        } else 100
        val freeDelSupIds = snapshot.suppliers
            .filter { it.logisticsMode.equals(LogisticsMode.DELIVERY_GRATIS.code, ignoreCase = true) }
            .map { it.id }
            .toSet()
        val freeDelOrders = effectiveCurPurchases.count { it.supplierId in freeDelSupIds }
        val freeDelPct = if (effectiveCurPurchases.isNotEmpty()) {
            clampPct(freeDelOrders * 100.0 / effectiveCurPurchases.size)
        } else 0
        val purchasesEff = if (effectiveCurPurchases.isEmpty()) 100 else clampPct(priceScore * 0.6 + purchaseClosurePct * 0.4)

        // 2. OPERACIONES Y LÍDERES
        val monthSchedules = snapshot.cleaningSchedules.filter { inMonth(it.scheduledVisitDate, yearMonth) }
        val activeSchedules = monthSchedules.ifEmpty { snapshot.cleaningSchedules }
        val visitsDone = activeSchedules.count {
            it.status.equals("EJECUTADO", true) || it.status.equals("CUMPLIDA", true)
        }
        val visitsPct = if (activeSchedules.isNotEmpty()) clampPct(visitsDone * 100.0 / activeSchedules.size) else 100

        val plans = snapshot.serviceCleaningPlans
        val plansDone = plans.count {
            it.status.equals("CUMPLIDA", true) || it.status.equals("EJECUTADO", true)
        }
        val plansPct = if (plans.isNotEmpty()) clampPct(plansDone * 100.0 / plans.size) else 100

        val monthSup = snapshot.operationSupervisions.filter { inMonth(it.reportDate, yearMonth) }
        val activeSup = monthSup.ifEmpty { snapshot.operationSupervisions }
        val supOk = activeSup.count { it.statusEnum() == SupervisionStatus.CONFORME }
        val supPct = if (activeSup.isNotEmpty()) clampPct(supOk * 100.0 / activeSup.size) else 100

        val monthAtt = snapshot.workerAttendance.filter { inMonth(it.attendanceDate, yearMonth) }
        val activeAtt = monthAtt.ifEmpty { snapshot.workerAttendance }
        val attOk = activeAtt.count {
            val s = it.statusEnum()
            s == AttendanceStatus.PRESENTE || s == AttendanceStatus.BACKUP_CUBIERTO || s == AttendanceStatus.RETARDO
        }
        val attPct = if (activeAtt.isNotEmpty()) clampPct(attOk * 100.0 / activeAtt.size) else 100

        val opsComponents = buildList {
            if (activeSchedules.isNotEmpty()) add(visitsPct)
            if (plans.isNotEmpty()) add(plansPct)
            if (activeSup.isNotEmpty()) add(supPct)
            if (activeAtt.isNotEmpty()) add(attPct)
        }
        val operationsEff = if (opsComponents.isNotEmpty()) clampPct(opsComponents.average()) else 100

        val leaderNames = linkedSetOf<String>()
        snapshot.clients.forEach { if (it.assignedLeaderName.isNotBlank()) leaderNames.add(it.assignedLeaderName.trim()) }
        activeSchedules.forEach { if (it.leaderName.isNotBlank()) leaderNames.add(it.leaderName.trim()) }
        plans.forEach { if (it.leaderName.isNotBlank()) leaderNames.add(it.leaderName.trim()) }
        activeSup.forEach { if (it.leaderName.isNotBlank()) leaderNames.add(it.leaderName.trim()) }

        val leaders = leaderNames.map { lName ->
            val sites = snapshot.clients.count { it.assignedLeaderName.trim().equals(lName, true) }
            val lv = activeSchedules.filter { it.leaderName.trim().equals(lName, true) }
            val lvDone = lv.count { it.status.equals("EJECUTADO", true) || it.status.equals("CUMPLIDA", true) }
            val lp = plans.filter { it.leaderName.trim().equals(lName, true) }
            val lpDone = lp.count { it.status.equals("CUMPLIDA", true) || it.status.equals("EJECUTADO", true) }
            val ls = activeSup.filter { it.leaderName.trim().equals(lName, true) }
            val lsOk = ls.count { it.statusEnum() == SupervisionStatus.CONFORME }
            val la = activeAtt.filter { it.leaderName.trim().equals(lName, true) }
            val laOk = la.count {
                val s = it.statusEnum()
                s == AttendanceStatus.PRESENTE || s == AttendanceStatus.BACKUP_CUBIERTO || s == AttendanceStatus.RETARDO
            }
            val sc = buildList {
                if (lv.isNotEmpty()) add(lvDone * 100.0 / lv.size)
                if (lp.isNotEmpty()) add(lpDone * 100.0 / lp.size)
                if (ls.isNotEmpty()) add(lsOk * 100.0 / ls.size)
                if (la.isNotEmpty()) add(laOk * 100.0 / la.size)
            }
            val eff = if (sc.isNotEmpty()) clampPct(sc.average()) else 0
            LeaderKpiRow(
                leaderName = lName,
                assignedSites = sites,
                visitsTotal = lv.size,
                visitsDone = lvDone,
                cleaningTotal = lp.size,
                cleaningDone = lpDone,
                supervisionsCount = ls.size,
                conformeCount = lsOk,
                attendanceTotal = la.size,
                attendancePresent = laOk,
                efficiencyPct = eff,
                tone = if (sc.isEmpty()) KpiTone.AMBER else pctTone(eff)
            )
        }.sortedByDescending { it.efficiencyPct }

        // 3. ALMACÉN E INVENTARIO
        val healthyStock = snapshot.products.count { !it.belowMinimum() }
        val stockPct = if (snapshot.products.isNotEmpty()) clampPct(healthyStock * 100.0 / snapshot.products.size) else 100
        val cleanNotes = snapshot.deliveryNotes.count { !it.voided() }
        val notesPct = if (snapshot.deliveryNotes.isNotEmpty()) clampPct(cleanNotes * 100.0 / snapshot.deliveryNotes.size) else 100
        val retAvail = snapshot.specialServiceInventory.count { it.statusEnum() == SpecialInventoryStatus.DISPONIBLE }
        val retPct = if (snapshot.specialServiceInventory.isNotEmpty()) clampPct(retAvail * 100.0 / snapshot.specialServiceInventory.size) else 100
        val catalogsEff = clampPct(stockPct * 0.65 + notesPct * 0.35)

        // 4. TRANSPORTE Y RUTAS
        val monthTrips = snapshot.transportTrips.filter { inMonth(it.tripDate, yearMonth) }
        val activeTrips = monthTrips.ifEmpty { snapshot.transportTrips }
        val completedTrips = activeTrips.count { it.statusEnum() == TransportTripStatus.COMPLETADO }
        val tripPct = if (activeTrips.isNotEmpty()) clampPct(completedTrips * 100.0 / activeTrips.size) else 100
        val allStops = activeTrips.filter { it.statusEnum() != TransportTripStatus.CANCELADO }.flatMap { it.parsedStops() }
        val doneStops = allStops.count {
            it.status.equals("LLEGADO", true) || it.status.equals("ENTREGADA", true)
        }
        val stopPct = if (allStops.isNotEmpty()) clampPct(doneStops * 100.0 / allStops.size) else tripPct
        val queuedNotes = snapshot.deliveryNotes.count { n ->
            !n.voided() && n.transportTripId.isBlank() &&
                (n.dispatchStatus.equals("PROGRAMADA", true) ||
                    n.dispatchStatus.equals("EN_RUTA", true) ||
                    n.dispatchStatus.equals("REPROGRAMAR", true))
        }
        val transportEff = if (activeTrips.isEmpty() && queuedNotes == 0) 100
        else clampPct(tripPct * 0.55 + stopPct * 0.45 - min(20, queuedNotes * 4))

        // 5. MAQUINARIAS Y MANTENIMIENTO
        val machOk = snapshot.machineryAssets.count { it.statusEnum() == MachineryStatus.OPERATIVA }
        val machAvailPct = if (snapshot.machineryAssets.isNotEmpty()) clampPct(machOk * 100.0 / snapshot.machineryAssets.size) else 100
        val monthMaint = snapshot.maintenanceTasks.filter { inMonth(it.scheduledDate, yearMonth) }
        val activeMaint = monthMaint.ifEmpty { snapshot.maintenanceTasks }
        val maintDone = activeMaint.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
        val maintPct = if (activeMaint.isNotEmpty()) clampPct(maintDone * 100.0 / activeMaint.size) else 100
        val machineryEff = if (snapshot.machineryAssets.isEmpty() && activeMaint.isEmpty()) 100
        else clampPct(machAvailPct * 0.6 + maintPct * 0.4)

        // 6. FINANZAS Y SENIAT
        val activeVInv = snapshot.vendorInvoices.filter { it.status != InvoiceStatus.ANULADA.code }
        val paidVInv = activeVInv.count { it.status == InvoiceStatus.PAGADA.code }
        val cxpPct = if (activeVInv.isNotEmpty()) clampPct(paidVInv * 100.0 / activeVInv.size) else 100
        val retReq = activeVInv.filter { it.withholdingUsd > 0.0 }
        val retDone = retReq.count { it.withholdingVoucherNo.isNotBlank() || it.workflowStage.equals("RETENCION_ENVIADA", true) }
        val seniatPct = if (retReq.isNotEmpty()) clampPct(retDone * 100.0 / retReq.size) else 100
        val activeCInv = snapshot.clientInvoices.filter { !it.status.equals("ANULADA", true) }
        val cxcCol = activeCInv.sumOf { it.collectedUsd }
        val cxcTot = activeCInv.sumOf { it.totalUsd }
        val cxcPct = if (cxcTot > 0.0) clampPct(cxcCol * 100.0 / cxcTot) else 100
        val financeEff = clampPct(cxpPct * 0.4 + seniatPct * 0.35 + cxcPct * 0.25)

        // 7. TALENTO HUMANO, NÓMINA Y EPP
        val activeWorkers = snapshot.workers.filter { it.isActive() }
        val lastDelByKey = hashMapOf<String, String>()
        for (r in snapshot.eppRecords) {
            if (!r.isDelivery() || r.recordDate.isBlank()) continue
            listOf(r.workerId, r.workerCedula.uppercase(Locale.ROOT)).filter { it.isNotBlank() }.forEach { k ->
                if (r.recordDate > (lastDelByKey[k] ?: "")) lastDelByKey[k] = r.recordDate
            }
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val nowMs = System.currentTimeMillis()
        val validEppCount = activeWorkers.count { w ->
            val dt = lastDelByKey[w.id] ?: lastDelByKey[w.cedula.uppercase(Locale.ROOT)] ?: return@count false
            val parsed = runCatching { sdf.parse(dt.take(10))?.time }.getOrNull() ?: return@count false
            ((nowMs - parsed) / 86_400_000L) <= 180L
        }
        val eppPct = if (activeWorkers.isNotEmpty()) clampPct(validEppCount * 100.0 / activeWorkers.size) else 100
        val activePayroll = snapshot.payrollRecords.filter { it.statusEnum() != PayrollStatus.ANULADA }
        val paidPayroll = activePayroll.count {
            it.statusEnum() == PayrollStatus.PAGADA || it.statusEnum() == PayrollStatus.APROBADA
        }
        val payrollPct = if (activePayroll.isNotEmpty()) clampPct(paidPayroll * 100.0 / activePayroll.size) else 100
        val hiredCands = snapshot.recruitmentCandidates.count {
            it.stageEnum() == CandidateStage.CONTRATADO || it.stageEnum() == CandidateStage.SELECCIONADO
        }
        val hrEff = if (activeWorkers.isEmpty() && activePayroll.isEmpty()) 100
        else clampPct(eppPct * 0.6 + payrollPct * 0.4)

        // 8. VENTAS
        val closedSales = snapshot.salesOpportunities.filter {
            it.stageEnum() == SalesStage.GANADO || it.stageEnum() == SalesStage.PERDIDO
        }
        val wonSales = closedSales.count { it.stageEnum() == SalesStage.GANADO }
        val winPct = if (closedSales.isNotEmpty()) clampPct(wonSales * 100.0 / closedSales.size)
        else if (snapshot.salesOpportunities.isNotEmpty()) 75 else 100
        val doneSpecial = snapshot.specialServices.count {
            it.statusEnum() == SpecialServiceStatus.COMPLETADO || it.statusEnum() == SpecialServiceStatus.FACTURADO
        }
        val specialPct = if (snapshot.specialServices.isNotEmpty()) clampPct(doneSpecial * 100.0 / snapshot.specialServices.size) else 100
        val salesEff = clampPct(winPct * 0.6 + specialPct * 0.4)

        // 9. RECEPCIÓN
        val attRec = snapshot.receptionLogs.count { it.statusEnum() != ReceptionStatus.EN_ESPERA }
        val receptionEff = if (snapshot.receptionLogs.isNotEmpty()) clampPct(attRec * 100.0 / snapshot.receptionLogs.size) else 100

        val departments = listOf(
            DepartmentKpiItem(
                id = DepartmentKpiId.PURCHASES,
                destination = ErpDestination.PURCHASES,
                title = "Compras y Cotizador",
                efficiencyPct = purchasesEff,
                tone = pctTone(purchasesEff),
                headline = priceVerdict,
                trendLabel = when {
                    variancePct == null -> "Sin variación"
                    variancePct <= 0.0 -> String.format(Locale.US, "%.1f%% más barato", abs(variancePct))
                    else -> String.format(Locale.US, "+%.1f%% más caro", variancePct)
                },
                trendTone = priceTone,
                hasActivity = effectiveCurPurchases.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("SKUs comparados", "$comparedSkus ($cheaperCount ↓ / $pricierCount ↑)", priceTone),
                    DepartmentSubMetric("OC cerradas", "$purchaseClosurePct% ($approvedOrRec/${effectiveCurPurchases.size})"),
                    DepartmentSubMetric("Delivery Gratis", "$freeDelPct%")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.OPERATIONS,
                destination = ErpDestination.OPERATIONS,
                title = "Operaciones y Líderes",
                efficiencyPct = operationsEff,
                tone = pctTone(operationsEff),
                headline = "${leaders.size} líder(es) · $visitsPct% visitas · $plansPct% limpieza",
                trendLabel = "$visitsDone/${activeSchedules.size} visitas",
                trendTone = pctTone(visitsPct),
                hasActivity = opsComponents.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Visitas cumplidas", "$visitsPct% ($visitsDone/${activeSchedules.size})", pctTone(visitsPct)),
                    DepartmentSubMetric("Limpieza servicio", "$plansPct% ($plansDone/${plans.size})", pctTone(plansPct)),
                    DepartmentSubMetric("Sup. / Asistencia", "$supPct% / $attPct%")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.CATALOGS,
                destination = ErpDestination.CATALOGS,
                title = "Almacén e Inventario",
                efficiencyPct = catalogsEff,
                tone = pctTone(catalogsEff),
                headline = "$healthyStock/${snapshot.products.size} SKUs sobre mínimo · $notesPct% notas limpias",
                trendLabel = "${snapshot.products.size - healthyStock} críticos",
                trendTone = if (snapshot.products.size - healthyStock > 0) KpiTone.AMBER else KpiTone.EMERALD,
                hasActivity = snapshot.products.isNotEmpty() || snapshot.deliveryNotes.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Stock saludable", "$stockPct% ($healthyStock/${snapshot.products.size})", pctTone(stockPct)),
                    DepartmentSubMetric("Notas emitidas", "$notesPct% ($cleanNotes/${snapshot.deliveryNotes.size})"),
                    DepartmentSubMetric("Retornables disp.", "$retPct%")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.TRANSPORT,
                destination = ErpDestination.TRANSPORT,
                title = "Transporte y Rutas",
                efficiencyPct = transportEff,
                tone = pctTone(transportEff),
                headline = if (queuedNotes > 0) "$queuedNotes nota(s) en cola · $stopPct% entregas"
                else "$completedTrips/${activeTrips.size} viajes · $stopPct% paradas",
                trendLabel = if (queuedNotes > 0) "$queuedNotes en cola" else "Cola al día",
                trendTone = if (queuedNotes > 0) KpiTone.AMBER else KpiTone.EMERALD,
                hasActivity = activeTrips.isNotEmpty() || queuedNotes > 0,
                metrics = listOf(
                    DepartmentSubMetric("Viajes completados", "$tripPct% ($completedTrips/${activeTrips.size})"),
                    DepartmentSubMetric("Paradas entregadas", "$stopPct% ($doneStops/${allStops.size})"),
                    DepartmentSubMetric("Solicitudes en cola", "$queuedNotes", if (queuedNotes > 0) KpiTone.AMBER else KpiTone.EMERALD)
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.MACHINERY,
                destination = ErpDestination.MACHINERY,
                title = "Maquinarias y Flota",
                efficiencyPct = machineryEff,
                tone = pctTone(machineryEff),
                headline = "$machOk/${snapshot.machineryAssets.size} operativas · $maintPct% preventivo",
                trendLabel = "${snapshot.machineryAssets.size - machOk} en taller",
                trendTone = if (snapshot.machineryAssets.size - machOk > 0) KpiTone.AMBER else KpiTone.EMERALD,
                hasActivity = snapshot.machineryAssets.isNotEmpty() || activeMaint.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Flota operativa", "$machAvailPct% ($machOk/${snapshot.machineryAssets.size})", pctTone(machAvailPct)),
                    DepartmentSubMetric("Preventivo ejecutado", "$maintPct% ($maintDone/${activeMaint.size})", pctTone(maintPct)),
                    DepartmentSubMetric("Por reparar", "${snapshot.machineryAssets.count { it.statusEnum() == MachineryStatus.POR_REPARAR }}")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.FINANCE,
                destination = ErpDestination.FINANCE,
                title = "Administración y SENIAT",
                efficiencyPct = financeEff,
                tone = pctTone(financeEff),
                headline = "$cxpPct% CxP pagadas · $seniatPct% retenciones IVA al día",
                trendLabel = "$cxcPct% CxC",
                trendTone = pctTone(seniatPct),
                hasActivity = activeVInv.isNotEmpty() || activeCInv.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("CxP pagadas", "$cxpPct% ($paidVInv/${activeVInv.size})"),
                    DepartmentSubMetric("Retenciones IVA", "$seniatPct% ($retDone/${retReq.size})", pctTone(seniatPct)),
                    DepartmentSubMetric("Cobranza CxC", "$cxcPct%")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.HR,
                destination = ErpDestination.EPP,
                title = "Talento Humano y EPP",
                efficiencyPct = hrEff,
                tone = pctTone(hrEff),
                headline = "$eppPct% EPP vigente (<180d) · $payrollPct% nómina",
                trendLabel = "$validEppCount/${activeWorkers.size} dotados",
                trendTone = pctTone(eppPct),
                hasActivity = activeWorkers.isNotEmpty() || activePayroll.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Vigencia LOPCYMAT", "$eppPct% ($validEppCount/${activeWorkers.size})", pctTone(eppPct)),
                    DepartmentSubMetric("Nómina al día", "$payrollPct% ($paidPayroll/${activePayroll.size})"),
                    DepartmentSubMetric("Selección/Altas", "$hiredCands/${snapshot.recruitmentCandidates.size}")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.SALES,
                destination = ErpDestination.SALES,
                title = "Ventas y Serv. Especiales",
                efficiencyPct = salesEff,
                tone = pctTone(salesEff),
                headline = "$winPct% cierre comercial · $specialPct% serv. especiales",
                trendLabel = "${snapshot.salesOpportunities.size} oport.",
                trendTone = pctTone(salesEff),
                hasActivity = snapshot.salesOpportunities.isNotEmpty() || snapshot.specialServices.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Cierre ganado", "$winPct% ($wonSales/${closedSales.size})"),
                    DepartmentSubMetric("Serv. Especiales", "$specialPct% ($doneSpecial/${snapshot.specialServices.size})"),
                    DepartmentSubMetric("Abiertas", "${snapshot.salesOpportunities.count { it.stageEnum() != SalesStage.GANADO && it.stageEnum() != SalesStage.PERDIDO }}")
                )
            ),
            DepartmentKpiItem(
                id = DepartmentKpiId.RECEPTION,
                destination = ErpDestination.RECEPTION,
                title = "Recepción y Vigilancia",
                efficiencyPct = receptionEff,
                tone = pctTone(receptionEff),
                headline = "$attRec/${snapshot.receptionLogs.size} novedades atendidas/cerradas",
                trendLabel = "${snapshot.receptionLogs.size - attRec} en espera",
                trendTone = if (snapshot.receptionLogs.size - attRec > 0) KpiTone.AMBER else KpiTone.EMERALD,
                hasActivity = snapshot.receptionLogs.isNotEmpty(),
                metrics = listOf(
                    DepartmentSubMetric("Atendidos", "$attRec/${snapshot.receptionLogs.size}"),
                    DepartmentSubMetric("En espera", "${snapshot.receptionLogs.size - attRec}"),
                    DepartmentSubMetric("Eficiencia", "$receptionEff%")
                )
            )
        )

        val scored = departments.filter { it.hasActivity }.ifEmpty { departments }
        val globalEff = clampPct(scored.map { it.efficiencyPct }.average())

        return CompanyKpiReport(
            yearMonth = yearMonth,
            prevYearMonth = prevYm,
            globalEfficiencyPct = globalEff,
            globalTone = pctTone(globalEff),
            departments = departments,
            leaders = leaders,
            purchasePriceSummary = purchasePriceSummary
        )
    }

    fun toPdfTable(report: CompanyKpiReport): Pair<List<String>, List<List<String>>> {
        val headers = listOf("Departamento", "Eficiencia %", "Tendencia", "Resumen", "Detalle KPI")
        val rows = report.departments.map { d ->
            listOf(
                d.title,
                "${d.efficiencyPct}%",
                d.trendLabel.ifBlank { "-" },
                d.headline,
                d.metrics.joinToString(" | ") { "${it.label}: ${it.value}" }
            )
        } + report.leaders.map { l ->
            listOf(
                "Líder: ${l.leaderName}",
                "${l.efficiencyPct}%",
                "${l.assignedSites} sedes",
                "Visitas ${l.visitsDone}/${l.visitsTotal} · Limp. ${l.cleaningDone}/${l.cleaningTotal}",
                "Sup OK ${l.conformeCount}/${l.supervisionsCount} · Asist ${l.attendancePresent}/${l.attendanceTotal}"
            )
        }
        return headers to rows
    }
}
