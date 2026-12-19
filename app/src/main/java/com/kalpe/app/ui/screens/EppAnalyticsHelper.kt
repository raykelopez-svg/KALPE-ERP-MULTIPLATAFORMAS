package com.kalpe.app.ui.screens

import com.kalpe.app.data.model.EppCatalogData
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.EppRenewalStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerActiveEquipment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class EppGroupedNote(
    val key: String,
    val controlNumber: String,
    val recordType: EppRecordType,
    val dateIso: String,
    val workerId: String,
    val workerCedula: String,
    val workerName: String,
    val workerRole: String,
    val workCenter: String,
    val deliveredBy: String,
    val lines: List<EppRecord>
) {
    val totalUnits: Double get() = lines.sumOf { it.quantity }
    val isDelivery: Boolean get() = recordType == EppRecordType.ENTREGA
}

data class EppInventoryDashboardRow(
    val description: String,
    val itemCode: String,
    val size: String,
    val totalQty: Double,
    val movementsCount: Int
)

object EppAnalyticsHelper {

    val MONTH_OPTIONS = listOf(
        0 to "Todos",
        1 to "Enero",
        2 to "Febrero",
        3 to "Marzo",
        4 to "Abril",
        5 to "Mayo",
        6 to "Junio",
        7 to "Julio",
        8 to "Agosto",
        9 to "Septiembre",
        10 to "Octubre",
        11 to "Noviembre",
        12 to "Diciembre"
    )

    fun normalizeCedulaDigits(raw: String): String =
        raw.filter { it.isDigit() }.ifEmpty { raw.trim().uppercase(Locale.ROOT) }

    fun workerRecords(worker: Worker, companyRecords: List<EppRecord>): List<EppRecord> {
        val targetDigits = normalizeCedulaDigits(worker.cedula)
        return companyRecords.filter { rec ->
            rec.workerId == worker.id ||
                (targetDigits.length >= 4 && normalizeCedulaDigits(rec.workerCedula) == targetDigits)
        }
    }

    /**
     * Replicates Archivo 3's 03_BUSQUEDA_TRABAJADOR sheet:
     * Calculates net currently held equipment, elapsed days since delivery, and renewal status
     * (Vigente / Próximo / Vencido) using work center & item renewal cycles.
     */
    fun computeWorkerActiveEquipment(
        worker: Worker,
        workerRecords: List<EppRecord>,
        catalogs: EppCatalogData,
        nowMillis: Long = System.currentTimeMillis()
    ): List<WorkerActiveEquipment> {
        val wcFreq = catalogs.workCenters
            .firstOrNull { it.name.equals(worker.workCenter.trim(), ignoreCase = true) }
            ?.frequency
            ?.uppercase(Locale.ROOT)
            ?: "SEMESTRAL"

        // Track remaining delivered quantities per (controlNumber, desc, code, size)
        val returnsByControlKey = mutableMapOf<String, Double>()
        val returnsByItemKey = mutableMapOf<String, Double>()

        workerRecords.filter { !it.isDelivery() }.forEach { ret ->
            val ctrlKey = "${ret.controlNumber.trim().uppercase(Locale.ROOT)}|${ret.itemDescription.trim().uppercase(Locale.ROOT)}|${ret.itemCode.trim().uppercase(Locale.ROOT)}|${ret.size.trim().uppercase(Locale.ROOT)}"
            returnsByControlKey[ctrlKey] = (returnsByControlKey[ctrlKey] ?: 0.0) + ret.quantity
            val itemKey = "${ret.itemDescription.trim().uppercase(Locale.ROOT)}|${ret.size.trim().uppercase(Locale.ROOT)}"
            returnsByItemKey[itemKey] = (returnsByItemKey[itemKey] ?: 0.0) + ret.quantity
        }

        // First deduct exact control-number matches, then FIFO remaining returns by item+size
        val deliveriesOldestFirst = workerRecords
            .filter { it.isDelivery() }
            .sortedBy { it.sortEpochSeconds() }

        val remainingByDelivery = LinkedHashMap<EppRecord, Double>(deliveriesOldestFirst.size)
        for (del in deliveriesOldestFirst) {
            val ctrlKey = "${del.controlNumber.trim().uppercase(Locale.ROOT)}|${del.itemDescription.trim().uppercase(Locale.ROOT)}|${del.itemCode.trim().uppercase(Locale.ROOT)}|${del.size.trim().uppercase(Locale.ROOT)}"
            val itemKey = "${del.itemDescription.trim().uppercase(Locale.ROOT)}|${del.size.trim().uppercase(Locale.ROOT)}"
            val matchedCtrl = (returnsByControlKey[ctrlKey] ?: 0.0).coerceAtMost(del.quantity)
            if (matchedCtrl > 0.0) {
                returnsByControlKey[ctrlKey] = ((returnsByControlKey[ctrlKey] ?: 0.0) - matchedCtrl).coerceAtLeast(0.0)
                returnsByItemKey[itemKey] = ((returnsByItemKey[itemKey] ?: 0.0) - matchedCtrl).coerceAtLeast(0.0)
            }
            remainingByDelivery[del] = (del.quantity - matchedCtrl).coerceAtLeast(0.0)
        }

        // FIFO pass for any returns whose control number didn't match an exact delivery control
        for (del in deliveriesOldestFirst) {
            val left = remainingByDelivery[del] ?: 0.0
            if (left <= 0.0) continue
            val itemKey = "${del.itemDescription.trim().uppercase(Locale.ROOT)}|${del.size.trim().uppercase(Locale.ROOT)}"
            val unallocatedRet = returnsByItemKey[itemKey] ?: 0.0
            if (unallocatedRet > 0.0) {
                val deduct = unallocatedRet.coerceAtMost(left)
                remainingByDelivery[del] = (left - deduct).coerceAtLeast(0.0)
                returnsByItemKey[itemKey] = (unallocatedRet - deduct).coerceAtLeast(0.0)
            }
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return remainingByDelivery.entries
            .filter { it.value > 0.001 }
            .map { (del, netQty) ->
                val dateIso = del.effectiveDateIso()
                val daysElapsed = runCatching {
                    val d = sdf.parse(dateIso)
                    if (d != null) TimeUnit.MILLISECONDS.toDays((nowMillis - d.time).coerceAtLeast(0L)).toInt() else 0
                }.getOrDefault(0)
                val cycleDays = inferRenewalCycleDays(del.itemDescription, del.reason, wcFreq)
                val status = when {
                    daysElapsed >= cycleDays -> EppRenewalStatus.VENCIDO
                    daysElapsed >= (cycleDays - 20).coerceAtLeast(1) -> EppRenewalStatus.PROXIMO
                    else -> EppRenewalStatus.VIGENTE
                }
                WorkerActiveEquipment(
                    controlNumber = del.controlNumber,
                    deliveryDateIso = dateIso,
                    itemCode = del.itemCode,
                    itemDescription = del.itemDescription,
                    size = del.size,
                    netQuantity = netQty,
                    reason = del.reason,
                    notes = del.notes,
                    daysElapsed = daysElapsed,
                    renewalCycleDays = cycleDays,
                    renewalStatus = status
                )
            }
            .sortedWith(
                compareBy<WorkerActiveEquipment> {
                    when (it.renewalStatus) {
                        EppRenewalStatus.VENCIDO -> 0
                        EppRenewalStatus.PROXIMO -> 1
                        EppRenewalStatus.VIGENTE -> 2
                    }
                }.thenByDescending { it.daysElapsed }
            )
    }

    private fun inferRenewalCycleDays(description: String, reason: String, workCenterFreq: String): Int {
        val descU = description.uppercase(Locale.ROOT)
        val reasonU = reason.uppercase(Locale.ROOT)
        return when {
            reasonU.contains("MENSUAL") || descU.contains("GUANTE") || descU.contains("TAPA BOCA") || descU.contains("TAPABOCA") || descU.contains("MASCARILLA") -> 30
            reasonU.contains("BIMESTRAL") -> 60
            reasonU.contains("TRIMESTRAL") -> 90
            reasonU.contains("ANUAL") || descU.contains("BOTA") || descU.contains("CALZADO") || descU.contains("CASCO") -> 365
            reasonU.contains("SEMESTRAL") -> 180
            workCenterFreq.contains("ANUAL") -> 365
            else -> 180
        }
    }

    fun groupRecordsIntoNotes(records: List<EppRecord>): List<EppGroupedNote> {
        val map = LinkedHashMap<String, MutableList<EppRecord>>()
        for (rec in records) {
            val dateIso = rec.effectiveDateIso()
            val key = "${rec.recordType}|${rec.controlNumber.trim()}|${normalizeCedulaDigits(rec.workerCedula)}|$dateIso"
            map.getOrPut(key) { mutableListOf() }.add(rec)
        }
        return map.entries.map { (key, list) ->
            val head = list.first()
            EppGroupedNote(
                key = key,
                controlNumber = head.controlNumber,
                recordType = head.typeEnum(),
                dateIso = head.effectiveDateIso(),
                workerId = head.workerId,
                workerCedula = head.workerCedula,
                workerName = head.workerName,
                workerRole = head.workerRole,
                workCenter = head.workCenter,
                deliveredBy = head.deliveredBy,
                lines = list
            )
        }
    }

    /**
     * Replicates Archivo 3's 07_DASHBOARD_INVENTARIO sheet:
     * Aggregates Entregados or Retornados for the active company by Descripción × Código (UN24/UM24) × Talla,
     * filtered by Year and Month.
     */
    fun computeInventoryDashboardRows(
        companyRecords: List<EppRecord>,
        mode: EppRecordType,
        selectedYear: Int,   // 0 = Todos
        selectedMonth: Int   // 0 = Todos, 1..12 = Ene..Dic
    ): List<EppInventoryDashboardRow> {
        val filtered = companyRecords.filter { rec ->
            if (rec.typeEnum() != mode) return@filter false
            val iso = rec.effectiveDateIso()
            if (selectedYear > 0) {
                val y = iso.take(4).toIntOrNull() ?: return@filter false
                if (y != selectedYear) return@filter false
            }
            if (selectedMonth in 1..12) {
                val m = iso.drop(5).take(2).toIntOrNull() ?: return@filter false
                if (m != selectedMonth) return@filter false
            }
            true
        }
        val grouped = LinkedHashMap<Triple<String, String, String>, Pair<Double, Int>>()
        for (rec in filtered) {
            val key = Triple(
                rec.itemDescription.trim().uppercase(Locale.ROOT),
                rec.itemCode.trim().uppercase(Locale.ROOT),
                rec.size.trim().uppercase(Locale.ROOT)
            )
            val prev = grouped[key] ?: (0.0 to 0)
            grouped[key] = (prev.first + rec.quantity) to (prev.second + 1)
        }
        return grouped.entries.map { (k, v) ->
            EppInventoryDashboardRow(
                description = k.first,
                itemCode = k.second,
                size = k.third,
                totalQty = v.first,
                movementsCount = v.second
            )
        }.sortedWith(
            compareByDescending<EppInventoryDashboardRow> { it.totalQty }
                .thenBy { it.description }
                .thenBy { it.itemCode }
                .thenBy { it.size }
        )
    }

    fun availableYears(records: List<EppRecord>): List<Int> {
        val years = records.mapNotNull { it.effectiveDateIso().take(4).toIntOrNull() }
            .distinct()
            .sortedDescending()
        return if (years.isEmpty()) listOf(2026) else years
    }
}
