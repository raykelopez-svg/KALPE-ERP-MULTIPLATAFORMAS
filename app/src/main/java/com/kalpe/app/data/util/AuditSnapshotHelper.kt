package com.kalpe.app.data.util

import org.json.JSONArray
import org.json.JSONObject

/**
 * Serializes deleted Firestore documents into a readable, restorable JSON snapshot
 * stored inside audit logs so users can inspect full record contents and restore them.
 */
object AuditSnapshotHelper {

    private const val MAX_SNAPSHOT_CHARS = 22_000

    private val IGNORED_SYSTEM_KEYS = setOf("createdAt", "updatedAt", "userId")

    private val FIELD_LABELS_ES: Map<String, String> = mapOf(
        "companyId" to "Empresa",
        "code" to "Código",
        "assetCode" to "Código de Activo",
        "sku" to "SKU",
        "tripCode" to "Código de Viaje",
        "controlNumber" to "Número de Control",
        "requestCode" to "Código de Solicitud",
        "proposalCode" to "Código de Propuesta",
        "invoiceNumber" to "Número de Factura",
        "name" to "Nombre",
        "fullName" to "Nombre Completo",
        "title" to "Título",
        "description" to "Descripción",
        "category" to "Categoría",
        "subCategory" to "Subcategoría",
        "uom" to "Unidad de Medida",
        "quantity" to "Cantidad",
        "totalQuantity" to "Cantidad Total",
        "availableQuantity" to "Cantidad Disponible",
        "currentStock" to "Existencia Actual",
        "minStock" to "Stock Mínimo",
        "unitCostUsd" to "Costo Unitario (USD)",
        "unitValueUsd" to "Valor Unitario (USD)",
        "acquisitionCostUsd" to "Costo de Adquisición (USD)",
        "amountUsd" to "Monto (USD)",
        "subtotalUsd" to "Subtotal (USD)",
        "ivaUsd" to "IVA (USD)",
        "totalUsd" to "Total (USD)",
        "netPayableUsd" to "Neto por Pagar (USD)",
        "paidUsd" to "Pagado (USD)",
        "baseSalaryUsd" to "Salario Base (USD)",
        "fuelCostUsd" to "Combustible (USD)",
        "tollCostUsd" to "Peaje (USD)",
        "status" to "Estado",
        "conditionStatus" to "Condición",
        "active" to "Activo",
        "location" to "Ubicación",
        "locationArea" to "Área / Ubicación",
        "currentLocation" to "Ubicación Actual",
        "workCenter" to "Centro de Trabajo",
        "assignedResponsible" to "Responsable Asignado",
        "brandModelSerial" to "Marca / Modelo / Serial",
        "model" to "Modelo",
        "acquisitionDate" to "Fecha de Adquisición",
        "tripDate" to "Fecha del Viaje",
        "entryDate" to "Fecha del Asiento",
        "issueDate" to "Fecha de Emisión",
        "dueDate" to "Fecha de Vencimiento",
        "scheduledDate" to "Fecha Programada",
        "attendanceDate" to "Fecha de Asistencia",
        "logDate" to "Fecha de Registro",
        "departureTime" to "Hora de Salida",
        "arrivalTime" to "Hora de Llegada",
        "returnTime" to "Hora de Retorno",
        "checkInTime" to "Hora de Entrada",
        "checkOutTime" to "Hora de Salida",
        "driverName" to "Chofer",
        "vehicleName" to "Vehículo",
        "vehiclePlate" to "Placa",
        "originName" to "Origen",
        "originAddress" to "Dirección de Origen",
        "destinationName" to "Destino",
        "destinationAddress" to "Dirección de Destino",
        "destinationMapsUrl" to "Enlace de Mapa",
        "purpose" to "Motivo",
        "distanceKm" to "Distancia (km)",
        "estimatedMinutes" to "Tiempo Estimado (min)",
        "odometerStartKm" to "Odómetro Inicial (km)",
        "odometerEndKm" to "Odómetro Final (km)",
        "clientName" to "Cliente",
        "supplierName" to "Proveedor",
        "supplierRif" to "RIF del Proveedor",
        "workerName" to "Trabajador",
        "workerCedula" to "Cédula",
        "cedula" to "Cédula",
        "role" to "Cargo",
        "specialty" to "Especialidad",
        "phone" to "Teléfono",
        "email" to "Correo Electrónico",
        "personName" to "Persona",
        "organization" to "Organización",
        "targetPerson" to "Persona / Área Destino",
        "subject" to "Asunto",
        "concept" to "Concepto",
        "entryType" to "Tipo de Asiento",
        "paymentMethod" to "Método de Pago",
        "documentRef" to "Documento de Referencia",
        "linkedDocumentRef" to "Referencia Vinculada",
        "periodLabel" to "Período",
        "areaName" to "Área",
        "taskDescription" to "Descripción de Tarea",
        "frequency" to "Frecuencia",
        "shift" to "Turno",
        "notes" to "Observaciones",
        "observations" to "Observaciones",
        "cancelReason" to "Motivo de Cancelación",
        "voidReason" to "Motivo de Anulación",
        "earlyReturnReason" to "Motivo de Retorno Anticipado",
        "stops" to "Paradas de Ruta",
        "items" to "Artículos",
        "linkedDeliveryNoteIds" to "Notas Vinculadas"
    )

    private val COLLECTION_LABELS_ES: Map<String, String> = mapOf(
        "products" to "Productos y Materiales",
        "clients" to "Clientes y Sedes",
        "suppliers" to "Proveedores",
        "supplier_prices" to "Matriz de Precios",
        "client_dotations" to "Dotaciones de Cliente",
        "special_services" to "Servicios Especiales",
        "special_service_inventory" to "Inventario Retornable",
        "workers" to "Trabajadores",
        "machinery_assets" to "Maquinaria y Equipos",
        "maintenance_tasks" to "Mantenimiento",
        "machinery_technicians" to "Técnicos",
        "vendor_invoices" to "Facturas por Pagar",
        "client_invoices" to "Facturas de Cliente",
        "payroll_records" to "Nómina",
        "recruitment_candidates" to "Postulantes",
        "operation_supervisions" to "Supervisión",
        "sales_opportunities" to "Ventas y Cotizaciones",
        "accounting_entries" to "Asientos Contables",
        "company_fixed_assets" to "Mobiliario y Equipos",
        "worker_attendance" to "Asistencia",
        "cleaning_schedules" to "Cronogramas de Limpieza",
        "reception_logs" to "Recepción",
        "transport_trips" to "Viajes de Transporte",
        "note_templates" to "Plantillas de Notas",
        "worker_loans" to "Préstamos de Personal",
        "quote_drafts" to "Borradores de Cotización"
    )

    fun collectionLabel(collection: String): String =
        COLLECTION_LABELS_ES[collection.trim()] ?: collection.replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun fieldLabel(key: String): String =
        FIELD_LABELS_ES[key] ?: key.replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }

    fun serializeMap(data: Map<String, Any?>?): String {
        if (data.isNullOrEmpty()) return ""
        val root = JSONObject()
        data.forEach { (key, value) ->
            if (key == "createdAt" || key == "updatedAt") return@forEach
            runCatching {
                root.put(key, toJsonValue(value))
            }
        }
        val raw = root.toString()
        return if (raw.length <= MAX_SNAPSHOT_CHARS) raw else ""
    }

    private fun toJsonValue(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is Boolean, is Int, is Long, is Double, is String -> value
        is Number -> value.toDouble()
        is com.google.firebase.Timestamp -> value.toDate().toString()
        is Map<*, *> -> JSONObject().apply {
            value.forEach { (k, v) ->
                if (k is String) put(k, toJsonValue(v))
            }
        }
        is List<*> -> JSONArray().apply {
            value.forEach { put(toJsonValue(it)) }
        }
        else -> value.toString().take(500)
    }

    /**
     * Converts a stored snapshot JSON string back to a Firestore-compatible Map
     * (excluding system timestamps/userId which are re-applied securely on restore).
     */
    fun toRestoreMap(json: String): Map<String, Any> {
        if (json.isBlank()) return emptyMap()
        val obj = JSONObject(json)
        val result = linkedMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key in IGNORED_SYSTEM_KEYS) continue
            val value = fromJsonValue(obj.opt(key))
            if (value != null) {
                result[key] = value
            }
        }
        return result
    }

    private fun fromJsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is Boolean, is Int, is Long, is Double, is String -> value
        is Number -> value.toDouble()
        is JSONObject -> {
            val map = linkedMapOf<String, Any>()
            val keys = value.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                fromJsonValue(value.opt(k))?.let { map[k] = it }
            }
            map
        }
        is JSONArray -> {
            val list = mutableListOf<Any>()
            for (i in 0 until value.length()) {
                fromJsonValue(value.opt(i))?.let { list.add(it) }
            }
            list
        }
        else -> value.toString()
    }

    /**
     * Formats stored snapshot JSON into clean human-readable (Spanish label, value) pairs
     * for display inside the Audit Log detail modal.
     */
    fun toDisplayPairs(json: String): List<Pair<String, String>> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val obj = JSONObject(json)
            val pairs = mutableListOf<Pair<String, String>>()
            val keys = obj.keys().asSequence().toList()
                .filter { it !in setOf("userId", "companyId", "requestNonce", "originLat", "originLng", "destinationLat", "destinationLng") }
                .sortedBy { if (it in listOf("code", "assetCode", "sku", "tripCode", "controlNumber", "name", "fullName", "description", "title", "status")) 0 else 1 }
            keys.forEach { key ->
                val formatted = formatDisplayValue(obj.opt(key))
                if (formatted.isNotBlank()) {
                    pairs.add(fieldLabel(key) to formatted)
                }
            }
            pairs
        }.getOrDefault(emptyList())
    }

    private fun formatDisplayValue(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is Boolean -> if (value) "Sí" else "No"
        is String -> value.trim()
        is Number -> {
            val d = value.toDouble()
            if (d == d.toLong().toDouble()) d.toLong().toString() else "%.2f".format(d)
        }
        is JSONArray -> {
            if (value.length() == 0) ""
            else buildString {
                for (i in 0 until value.length()) {
                    val elem = value.opt(i)
                    if (elem is JSONObject) {
                        val lineTitle = listOf("destinationName", "description", "name", "sku", "controlNumber")
                            .firstNotNullOfOrNull { k -> elem.optString(k).takeIf { it.isNotBlank() } }
                            ?: "Elemento ${i + 1}"
                        val qty = if (elem.has("quantity")) " (${formatDisplayValue(elem.opt("quantity"))})" else ""
                        val st = elem.optString("status").takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        if (isNotEmpty()) append('\n')
                        append("• $lineTitle$qty$st")
                    } else {
                        val txt = formatDisplayValue(elem)
                        if (txt.isNotBlank()) {
                            if (isNotEmpty()) append(", ")
                            append(txt)
                        }
                    }
                }
            }
        }
        is JSONObject -> {
            val parts = mutableListOf<String>()
            val keys = value.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = formatDisplayValue(value.opt(k))
                if (v.isNotBlank()) parts.add("${fieldLabel(k)}: $v")
            }
            parts.joinToString(" • ")
        }
        else -> value.toString()
    }
}
