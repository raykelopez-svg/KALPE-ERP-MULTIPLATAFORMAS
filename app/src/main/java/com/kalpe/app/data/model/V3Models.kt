package com.kalpe.app.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.util.Calendar

object ProjectSecurityHelper {
    fun hashPin(workspaceId: String, rawPin: String): String {
        val input = "${workspaceId.trim()}|NEXUSERP_PIN_V3|${rawPin.trim()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun isValidPinFormat(rawPin: String): Boolean {
        val clean = rawPin.trim()
        return clean.length in 4..6 && clean.all { it.isDigit() }
    }

    fun normalizeUsername(raw: String): String =
        raw.trim().lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9._\\-]"), "")

    fun isValidUsername(raw: String): Boolean {
        val trimmed = raw.trim().lowercase(java.util.Locale.US)
        val normalized = normalizeUsername(raw)
        return normalized.length in 3..32 && normalized == trimmed
    }

    fun isValidPassword(raw: String): Boolean = raw.trim().length in 4..32

    fun generateSalt(): String {
        val bytes = ByteArray(12)
        java.security.SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashMemberPassword(salt: String, rawPassword: String): String {
        val input = "${salt.trim()}|NEXUSERP_MEMBER_V1|${rawPassword.trim()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

// --- OPERATIONS: LEADER ATTENDANCE (ENTRADAS / SALIDAS) & CLEANING SCHEDULE ---

enum class AttendanceStatus(val code: String, val label: String) {
    PRESENTE("PRESENTE", "Presente"),
    RETARDO("RETARDO", "Retardo"),
    AUSENTE("AUSENTE", "Ausente"),
    PERMISO("PERMISO", "Permiso / Reposo"),
    BACKUP_CUBIERTO("BACKUP_CUBIERTO", "Cubierto por Backup");

    companion object {
        fun fromCode(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PRESENTE
    }
}

@Keep
@IgnoreExtraProperties
data class WorkerAttendanceEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val assignedLeaderUid: String = "",
    val leaderWorkerId: String = "",
    val leaderName: String = "",
    val workerId: String = "",
    val workerName: String = "",
    val workerCedula: String = "",
    val workerCompanyName: String = "",
    @get:PropertyName("isBackup") @PropertyName("isBackup") val isBackup: Boolean = false,
    val attendanceDate: String = "",
    val checkInTime: String = "",
    val checkOutTime: String = "",
    val status: String = AttendanceStatus.PRESENTE.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AttendanceStatus = AttendanceStatus.fromCode(status)
}

enum class CleaningFrequency(val code: String, val label: String) {
    DIARIA("DIARIA", "Diaria"),
    INTERDIARIA("INTERDIARIA", "Interdiaria"),
    SEMANAL("SEMANAL", "Semanal"),
    QUINCENAL("QUINCENAL", "Quincenal"),
    MENSUAL("MENSUAL", "Mensual"),
    PROFUNDA("PROFUNDA", "Limpieza Profunda");

    companion object {
        fun fromCode(raw: String?): CleaningFrequency =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DIARIA
    }
}

enum class CleaningTaskStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    EN_PROCESO("EN_PROCESO", "En Proceso"),
    EJECUTADO("EJECUTADO", "Ejecutado");

    companion object {
        fun fromCode(raw: String?): CleaningTaskStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

enum class CleaningCoverageStatus(val code: String, val label: String) {
    ASIGNADO("ASIGNADO", "Asignado Fijo"),
    FALTA_CUBIERTA_BACKUP("FALTA_CUBIERTA_BACKUP", "Falta Cubierta (Backup)"),
    FALTA_NO_CUBIERTA("FALTA_NO_CUBIERTA", "Falta No Cubierta"),
    VACANTE_CUBIERTA_BACKUP("VACANTE_CUBIERTA_BACKUP", "Vacante Cubierta (Backup)"),
    VACANTE_NO_CUBIERTA("VACANTE_NO_CUBIERTA", "Vacante No Cubierta");

    companion object {
        fun fromCode(raw: String?): CleaningCoverageStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ASIGNADO
    }
}

enum class LeaderVisitTransportMode(val code: String, val label: String) {
    TRANSPORTE_PUBLICO("TRANSPORTE_PUBLICO", "Transporte Público"),
    CHOFER_ASIGNADO("CHOFER_ASIGNADO", "Con Chofer Asignado");

    companion object {
        fun fromCode(raw: String?): LeaderVisitTransportMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: TRANSPORTE_PUBLICO
    }
}

enum class CleaningActivityType(val code: String, val label: String) {
    INSPECCION("INSPECCION", "Inspección de Servicio"),
    SEGUIMIENTO("SEGUIMIENTO", "Seguimiento Operativo"),
    ENTREGA_PRODUCTOS("ENTREGA_PRODUCTOS", "Entrega de Productos / Dotación"),
    ADMINISTRATIVO("ADMINISTRATIVO", "Administrativo (Oficina / Doc.)");

    companion object {
        fun fromCode(raw: String?): CleaningActivityType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: INSPECCION
    }
}

@Keep
@IgnoreExtraProperties
data class CleaningScheduleItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val assignedLeaderUid: String = "",
    val leaderName: String = "",
    val areaName: String = "",
    val taskDescription: String = "",
    val activityType: String = CleaningActivityType.INSPECCION.code,
    val frequency: String = CleaningFrequency.DIARIA.code,
    val dayOfWeek: String = "Lunes a Viernes",
    val selectedWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
    val weeklyFrequencyCount: Int = 1,
    val monthlyFrequencyCount: Int = 4,
    val shift: String = "Diurno",
    val assignedOperatorNames: String = "",
    val coverageStatus: String = CleaningCoverageStatus.ASIGNADO.code,
    val backupWorkerName: String = "",
    val workWeekends: Boolean = false,
    val workHolidays: Boolean = false,
    val leaderVisitMode: String = LeaderVisitTransportMode.TRANSPORTE_PUBLICO.code,
    val leaderDriverName: String = "",
    val scheduledVisitDate: String = "",
    val scheduledTimeRange: String = "",
    val estimatedTransitMinutes: Int = 0,
    val status: String = CleaningTaskStatus.PENDIENTE.code,
    val lastExecutedDate: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun activityEnum(): CleaningActivityType = CleaningActivityType.fromCode(activityType)
    fun frequencyEnum(): CleaningFrequency = CleaningFrequency.fromCode(frequency)
    fun statusEnum(): CleaningTaskStatus = CleaningTaskStatus.fromCode(status)
    fun coverageEnum(): CleaningCoverageStatus = CleaningCoverageStatus.fromCode(coverageStatus)
    fun leaderTransportEnum(): LeaderVisitTransportMode = LeaderVisitTransportMode.fromCode(leaderVisitMode)
}

// --- HR / PAYROLL: RECEPTIONIST MODULE ---

enum class ReceptionLogType(val code: String, val label: String) {
    VISITANTE("VISITANTE", "Visitante"),
    LLAMADA("LLAMADA", "Llamada / Recado"),
    CORRESPONDENCIA("CORRESPONDENCIA", "Correspondencia / Factura"),
    PAQUETE("PAQUETE", "Paquete / Encomienda"),
    CITA("CITA", "Cita / Entrevista");

    companion object {
        fun fromCode(raw: String?): ReceptionLogType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: VISITANTE
    }
}

enum class ReceptionLogDirection(val code: String, val label: String) {
    ENTRADA("ENTRADA", "Entrada / Recepción"),
    SALIDA("SALIDA", "Salida / Despacho"),
    SEDE("SEDE", "Atención en Sede");

    companion object {
        fun fromCode(raw: String?): ReceptionLogDirection =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SEDE
    }
}

enum class ReceptionStatus(val code: String, val label: String) {
    EN_ESPERA("EN_ESPERA", "En Espera"),
    ATENDIDO("ATENDIDO", "Atendido"),
    ENTREGADO("ENTREGADO", "Entregado"),
    CERRADO("CERRADO", "Cerrado");

    companion object {
        fun fromCode(raw: String?): ReceptionStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EN_ESPERA
    }
}

@Keep
@IgnoreExtraProperties
data class ReceptionLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val logDate: String = "",
    val logType: String = ReceptionLogType.VISITANTE.code,
    val direction: String = ReceptionLogDirection.SEDE.code,
    val linkedModule: String = "",
    val documentRef: String = "",
    val validated: Boolean = false,
    val personName: String = "",
    val organization: String = "",
    val phone: String = "",
    val targetPerson: String = "",
    val subject: String = "",
    val entryTime: String = "",
    val exitTime: String = "",
    val status: String = ReceptionStatus.EN_ESPERA.code,
    val notes: String = "",
    val recordedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): ReceptionLogType = ReceptionLogType.fromCode(logType)
    fun directionEnum(): ReceptionLogDirection = ReceptionLogDirection.fromCode(direction)
    fun statusEnum(): ReceptionStatus = ReceptionStatus.fromCode(status)
}

// --- TRANSPORT & DRIVERS WITH GOOGLE MAPS ---

enum class TransportTripStatus(val code: String, val label: String) {
    PROGRAMADO("PROGRAMADO", "Por Salir"),
    EN_RUTA("EN_RUTA", "En Ruta"),
    LLEGO("LLEGO", "En Destino"),
    RETORNANDO("RETORNANDO", "Retornando a Sede"),
    COMPLETADO("COMPLETADO", "Retorno Completado"),
    CANCELADO("CANCELADO", "Cancelado");

    fun isActiveTrip(): Boolean =
        this == PROGRAMADO || this == EN_RUTA || this == LLEGO || this == RETORNANDO

    fun occupiesResources(): Boolean =
        this == EN_RUTA || this == LLEGO || this == RETORNANDO

    companion object {
        fun fromCode(raw: String?): TransportTripStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PROGRAMADO
    }
}

enum class TransportStopStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    EN_CURSO("EN_CURSO", "En Curso"),
    LLEGADO("LLEGADO", "Llegado"),
    OMITIDA("OMITIDA", "Omitida");

    fun isTerminal(): Boolean = this == LLEGADO || this == OMITIDA

    companion object {
        fun fromCode(raw: String?): TransportStopStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

@Keep
@IgnoreExtraProperties
data class TransportRouteStop(
    val stopId: String = "",
    val order: Int = 1,
    val destinationType: String = "CLIENTE", // CLIENTE | PROVEEDOR | SERVICIO_ESPECIAL | OTRO
    val destinationName: String = "",
    val address: String = "",
    val mapsUrl: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val linkedDeliveryNoteId: String = "",
    val linkedDeliveryNoteCode: String = "",
    val status: String = TransportStopStatus.PENDIENTE.code,
    val arrivalTime: String = "",
    val skipReason: String = "",
    val notes: String = ""
) {
    fun statusEnum(): TransportStopStatus = TransportStopStatus.fromCode(status)

    fun toMap(): Map<String, Any> = mapOf(
        "stopId" to stopId.trim().take(60),
        "order" to order,
        "destinationType" to destinationType.trim().take(30),
        "destinationName" to destinationName.trim().take(140),
        "address" to address.trim().take(250),
        "mapsUrl" to mapsUrl.trim().take(350),
        "latitude" to latitude.coerceIn(-90.0, 90.0),
        "longitude" to longitude.coerceIn(-180.0, 180.0),
        "linkedDeliveryNoteId" to linkedDeliveryNoteId.trim().take(80),
        "linkedDeliveryNoteCode" to linkedDeliveryNoteCode.trim().take(40),
        "status" to status,
        "arrivalTime" to arrivalTime.trim().take(20),
        "skipReason" to skipReason.trim().take(240),
        "notes" to notes.trim().take(240)
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>, fallbackOrder: Int = 1): TransportRouteStop = TransportRouteStop(
            stopId = (raw["stopId"] as? String).orEmpty().ifBlank { "stop_$fallbackOrder" },
            order = (raw["order"] as? Number)?.toInt() ?: fallbackOrder,
            destinationType = (raw["destinationType"] as? String).orEmpty().ifBlank { "CLIENTE" },
            destinationName = (raw["destinationName"] as? String).orEmpty(),
            address = (raw["address"] as? String).orEmpty(),
            mapsUrl = (raw["mapsUrl"] as? String).orEmpty(),
            latitude = (raw["latitude"] as? Number)?.toDouble() ?: 0.0,
            longitude = (raw["longitude"] as? Number)?.toDouble() ?: 0.0,
            linkedDeliveryNoteId = (raw["linkedDeliveryNoteId"] as? String).orEmpty(),
            linkedDeliveryNoteCode = (raw["linkedDeliveryNoteCode"] as? String).orEmpty(),
            status = (raw["status"] as? String).orEmpty().ifBlank { TransportStopStatus.PENDIENTE.code },
            arrivalTime = (raw["arrivalTime"] as? String).orEmpty(),
            skipReason = (raw["skipReason"] as? String).orEmpty(),
            notes = (raw["notes"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class TransportTrip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val tripCode: String = "",
    val driverName: String = "",
    val vehicleName: String = "",
    val vehiclePlate: String = "",
    val originName: String = "Almacén Principal",
    val originAddress: String = "",
    val originLat: Double = 10.4806,
    val originLng: Double = -66.9036,
    val destinationId: String = "",
    val destinationName: String = "",
    val destinationAddress: String = "",
    val destinationMapsUrl: String = "",
    val destinationLat: Double = 0.0,
    val destinationLng: Double = 0.0,
    val distanceKm: Double = 0.0,
    val estimatedMinutes: Int = 0,
    val tripDate: String = "",
    val purpose: String = "",
    val linkedDocumentRef: String = "",
    val linkedDeliveryNoteIds: List<String> = emptyList(),
    val stops: List<Map<String, Any>> = emptyList(),
    val activeStopId: String = "",
    val odometerStartKm: Double = 0.0,
    val odometerEndKm: Double = 0.0,
    val fuelCostUsd: Double = 0.0,
    val tollCostUsd: Double = 0.0,
    val cancelReason: String = "",
    val earlyReturnReason: String = "",
    val requestNonce: String = "",
    val driverUserId: String = "",
    val driverWorkerId: String = "",
    val driverLat: Double = 0.0,
    val driverLng: Double = 0.0,
    val driverLocationAddress: String = "",
    val driverLocationUpdatedAt: String = "",
    val departureTime: String = "",
    val arrivalTime: String = "",
    val returnTime: String = "",
    val status: String = TransportTripStatus.PROGRAMADO.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasDriverGps(): Boolean =
        (driverLat != 0.0 || driverLng != 0.0) && driverLat in -90.0..90.0 && driverLng in -180.0..180.0

    fun statusEnum(): TransportTripStatus = TransportTripStatus.fromCode(status)

    fun parsedStops(): List<TransportRouteStop> {
        val raw = stops.mapIndexed { idx, map -> TransportRouteStop.fromRawMap(map, idx + 1) }
            .sortedBy { it.order }
        if (raw.isNotEmpty()) return raw
        if (destinationName.isBlank()) return emptyList()
        val legacyStatus = when (statusEnum()) {
            TransportTripStatus.PROGRAMADO -> TransportStopStatus.PENDIENTE
            TransportTripStatus.EN_RUTA -> TransportStopStatus.EN_CURSO
            TransportTripStatus.LLEGO, TransportTripStatus.RETORNANDO, TransportTripStatus.COMPLETADO -> TransportStopStatus.LLEGADO
            TransportTripStatus.CANCELADO -> TransportStopStatus.OMITIDA
        }
        return listOf(
            TransportRouteStop(
                stopId = "stop_1",
                order = 1,
                destinationType = "CLIENTE",
                destinationName = destinationName,
                address = destinationAddress,
                mapsUrl = destinationMapsUrl,
                latitude = destinationLat,
                longitude = destinationLng,
                linkedDeliveryNoteId = linkedDeliveryNoteIds.firstOrNull().orEmpty(),
                linkedDeliveryNoteCode = linkedDocumentRef,
                status = legacyStatus.code,
                arrivalTime = arrivalTime
            )
        )
    }

    fun activeStop(): TransportRouteStop? {
        val list = parsedStops()
        if (list.isEmpty()) return null
        return list.firstOrNull { it.stopId == activeStopId }
            ?: list.firstOrNull { it.statusEnum() == TransportStopStatus.EN_CURSO }
            ?: list.firstOrNull { it.statusEnum() == TransportStopStatus.PENDIENTE }
            ?: list.lastOrNull()
    }

    fun pendingStops(): List<TransportRouteStop> =
        parsedStops().filter { !it.statusEnum().isTerminal() }

    fun allStopsResolved(): Boolean =
        parsedStops().all { it.statusEnum().isTerminal() }

    fun effectiveLinkedNoteIds(): List<String> =
        (linkedDeliveryNoteIds + parsedStops().map { it.linkedDeliveryNoteId })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun normalizedPlate(): String =
        vehiclePlate.uppercase(java.util.Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

    fun isRouteDelayed(nowMinutesOfDay: Int): Boolean {
        if (statusEnum() != TransportTripStatus.EN_RUTA || estimatedMinutes <= 0) return false
        val parts = departureTime.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return false
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return false
        val depMins = h * 60 + m
        val elapsed = nowMinutesOfDay - depMins
        return elapsed > (estimatedMinutes * 1.5) && elapsed > 0
    }
}

// --- NOTE TEMPLATE STUDIO (CENTRO DE NOTAS Y PLANTILLAS) ---

enum class NoteTemplateType(val code: String, val label: String, val defaultTitle: String) {
    NOTA_ENTREGA("NOTA_ENTREGA", "Nota de Entrega", "NOTA DE ENTREGA DE PRODUCTOS Y MATERIALES"),
    NOTA_RETORNO("NOTA_RETORNO", "Nota de Retorno", "NOTA DE RETORNO A ALMACÉN"),
    SERVICIO_ESPECIAL("SERVICIO_ESPECIAL", "Nota Servicio Especial", "NOTA DE ENTREGA — SERVICIO ESPECIAL"),
    ACTA_EPP("ACTA_EPP", "Acta EPP / Uniformes (LOPCYMAT)", "ACTA DE ENTREGA DE EPP Y UNIFORMES"),
    MAQUINARIA_TR_RT("MAQUINARIA_TR_RT", "Nota Maquinaria (TR / RT)", "NOTA DE ENTREGA (TRASLADO / RETIRO)"),
    CRONOGRAMA_MAQUINARIA("CRONOGRAMA_MAQUINARIA", "Cronograma Maquinaria", "CRONOGRAMA DE MANTENIMIENTO PREVENTIVO"),
    COTIZACION_COMPRA("COTIZACION_COMPRA", "Cotización Gerencial", "ANÁLISIS DE COTIZACIÓN PARA GERENCIA"),
    ORDEN_COMPRA("ORDEN_COMPRA", "Orden de Compra Proveedor", "ORDEN DE COMPRA"),
    PROPUESTA_VENTAS("PROPUESTA_VENTAS", "Propuesta Comercial / Ventas", "PROPUESTA COMERCIAL Y SERVICIOS"),
    RECIBO_NOMINA("RECIBO_NOMINA", "Recibo de Nómina", "RECIBO DE PAGO DE NÓMINA"),
    CRONOGRAMA_OPERACIONES("CRONOGRAMA_OPERACIONES", "Cronograma de Operaciones", "CRONOGRAMA DE SUPERVISIÓN Y OPERACIONES"),
    HOJA_RUTA_TRANSPORTE("HOJA_RUTA_TRANSPORTE", "Hoja de Ruta / Transporte", "HOJA DE RUTA Y DESPACHO DE TRANSPORTE");

    companion object {
        fun fromCode(raw: String?): NoteTemplateType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: NOTA_ENTREGA
    }
}

@Keep
@IgnoreExtraProperties
data class NoteTemplateConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val templateType: String = NoteTemplateType.NOTA_ENTREGA.code,
    val customTitle: String = "",
    val customSubtitle: String = "",
    val headerNote: String = "",
    val introText: String = "",
    val legalClause: String = "",
    val footerNote: String = "",
    val signatureLeftLabel: String = "ENTREGADO POR",
    val signatureCenterLabel: String = "TRANSPORTADO POR",
    val signatureRightLabel: String = "RECIBIDO POR",
    val logoPosition: String = "LEFT",
    val logoScale: Double = 1.0,
    val fontScale: Double = 1.0,
    val primaryColorHex: String = "",
    val accentColorHex: String = "",
    val showPrices: Boolean = true,
    val showCodes: Boolean = true,
    val showSignatures: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): NoteTemplateType = NoteTemplateType.fromCode(templateType)
    fun toOverrides(): PdfTextOverrides = PdfTextOverrides(
        title = customTitle,
        subtitle = customSubtitle,
        headerNote = headerNote,
        introText = introText,
        observations = legalClause,
        footerNote = footerNote,
        signatureLeftLabel = signatureLeftLabel,
        signatureCenterLabel = signatureCenterLabel,
        signatureRightLabel = signatureRightLabel,
        logoPosition = logoPosition.ifBlank { "LEFT" },
        logoScale = logoScale.toFloat().coerceIn(0.6f, 1.4f),
        fontScale = fontScale.toFloat().coerceIn(0.8f, 1.25f),
        primaryColorHex = primaryColorHex,
        accentColorHex = accentColorHex,
        showPrices = showPrices,
        showCodes = showCodes,
        showSignatures = showSignatures
    )
}

// --- EDITABLE MACHINERY TECHNICIANS ---

@Keep
@IgnoreExtraProperties
data class MachineryTechnician(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val specialty: String = "Mantenimiento Preventivo y Correctivo",
    val active: Boolean = true,
    val availableWeekdays: List<Int> = listOf(1, 2, 3, 4, 5), // 1=Lun .. 5=Vie, 6=Sáb, 7=Dom
    val allowWeekends: Boolean = false,
    val printSymbol: String = "●",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveWeekdays(): List<Int> =
        availableWeekdays.filter { it in 1..7 }.distinct().ifEmpty { listOf(1, 2, 3, 4, 5) }

    fun allowsCalendarDayOfWeek(calendarDayOfWeek: Int): Boolean {
        val iso = calendarDayToIsoWeekday(calendarDayOfWeek)
        if (!allowWeekends && (iso == 6 || iso == 7)) return false
        return iso in effectiveWeekdays()
    }

    fun formattedWeekdays(): String {
        val labels = mapOf(1 to "Lun", 2 to "Mar", 3 to "Mié", 4 to "Jue", 5 to "Vie", 6 to "Sáb", 7 to "Dom")
        return effectiveWeekdays().sorted().mapNotNull { labels[it] }.joinToString(", ")
    }

    companion object {
        val PRINT_SYMBOLS = listOf("●", "▲", "■", "◆", "★", "✚")

        fun calendarDayToIsoWeekday(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }
}

// --- UNIFIED 3-IN-1 EXECUTIVE AI ADVISOR MODELS ---

enum class ExecutiveAiMode(val code: String, val label: String, val shortLabel: String, val description: String) {
    INTEGRAL_3_EN_1(
        code = "INTEGRAL_3_EN_1",
        label = "Integral 3-en-1",
        shortLabel = "Integral",
        description = "Auditoría CEO Crítica + Prioridad según tu Energía + 5 Ángulos de Crecimiento."
    ),
    CEO_CRITICO(
        code = "CEO_CRITICO",
        label = "CEO Estratégico Crítico",
        shortLabel = "CEO Crítico",
        description = "Auditoría sin anestesia: Veredicto, viabilidad técnica/legal, ruta al fracaso y contrapropuesta."
    ),
    ENFOQUE_ENERGIA(
        code = "ENFOQUE_ENERGIA",
        label = "Enfoque de Energía",
        shortLabel = "Energía",
        description = "Clasifica tus pendientes reales del ERP según tu nivel de energía actual (Hacer Ahora / Victoria Rápida)."
    ),
    IDEAS_FRESCAS(
        code = "IDEAS_FRESCAS",
        label = "Ideas Frescas (5 Lentes)",
        shortLabel = "5 Ideas",
        description = "Genera 5 ángulos estratégicos y comerciales nuevos sobre tu negocio o documento adjunto."
    )
}

enum class UserEnergyLevel(val code: String, val label: String) {
    AGUDO("AGUDO", "Agudo (Alta energía)"),
    ESTABLE("ESTABLE", "Estable (Energía media)"),
    AGOTADO("AGOTADO", "Agotado (Baja energía)")
}

data class AttachedAiDocument(
    val fileName: String,
    val mimeType: String,
    val rawBytes: ByteArray? = null,
    val extractedText: String? = null,
    val sizeBytes: Long = 0L
)

// --- SERVICE CLEANING PLANS (CRONOGRAMA DE LIMPIEZA POR SERVICIO) ---

@Keep
@IgnoreExtraProperties
data class ServiceCleaningPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val assignedLeaderUid: String = "",
    val leaderName: String = "",
    val areaZone: String = "",
    val areaName: String = "",
    val taskTitle: String = "",
    val taskChecklist: String = "",
    val checklistItems: String = "",
    val frequency: String = "DIARIA",
    val daysOfWeek: String = "Lun-Vie",
    val shift: String = "MAÑANA",
    val assignedOperators: String = "",
    val assignedWorkerNames: String = "",
    val requiredSupplies: String = "",
    val status: String = "PENDIENTE",
    val lastVerifiedDate: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveArea(): String = areaZone.ifBlank { areaName }
    fun effectiveChecklist(): String = taskChecklist.ifBlank { checklistItems }
    fun effectiveOperators(): String = assignedOperators.ifBlank { assignedWorkerNames }
}

// --- LOPCYMAT / INPSASEL SSL RECORDS ---

@Keep
@IgnoreExtraProperties
data class SslRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val category: String = "RIESGO_NOTIFICACION",
    val recordType: String = "",
    val recordCode: String = "",
    val title: String = "",
    val workerId: String = "",
    val workerName: String = "",
    val workerCedula: String = "",
    val workCenter: String = "",
    val clientName: String = "",
    val eventDate: String = "",
    val recordDate: String = "",
    val expiryDate: String = "",
    val dueDate: String = "",
    val severity: String = "NA",
    val status: String = "VIGENTE",
    val inpsasel60MinDone: Boolean = false,
    val inpsasel60MinNotified: Boolean = false,
    val inpsasel24HrDone: Boolean = false,
    val inpsasel24hDeclared: Boolean = false,
    val inpsaselRefCode: String = "",
    val inpsaselCode: String = "",
    val medicalResult: String = "",
    val medicalFitness: String = "",
    val responsibleName: String = "",
    val details: String = "",
    val findings: String = "",
    val correctiveActions: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveCategory(): String = category.ifBlank { recordType.ifBlank { "RIESGO_NOTIFICACION" } }
    fun effectiveDate(): String = eventDate.ifBlank { recordDate }
    fun effectiveExpiry(): String = expiryDate.ifBlank { dueDate }
    fun effectiveWorkCenter(): String = workCenter.ifBlank { clientName }
    fun effectiveInpsasel60(): Boolean = inpsasel60MinDone || inpsasel60MinNotified
    fun effectiveInpsasel24(): Boolean = inpsasel24HrDone || inpsasel24hDeclared
    fun effectiveInpsaselCode(): String = inpsaselRefCode.ifBlank { inpsaselCode }
    fun effectiveMedical(): String = medicalResult.ifBlank { medicalFitness }
    fun effectiveDetails(): String = details.ifBlank { findings }
}

// --- SALES -> PURCHASES QUOTATION REQUESTS (UNCODED ITEMS) ---

@Keep
@IgnoreExtraProperties
data class SalesQuoteSupplierOffer(
    val supplierId: String = "",
    val supplierName: String = "",
    val unitCostUsd: Double = 0.0,
    val includesIva: Boolean = false,
    val deliveryDays: Int = 0,
    val notes: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "supplierId" to supplierId.trim().take(128),
        "supplierName" to supplierName.trim().take(120),
        "unitCostUsd" to unitCostUsd.coerceAtLeast(0.0),
        "includesIva" to includesIva,
        "deliveryDays" to deliveryDays.coerceIn(0, 365),
        "notes" to notes.trim().take(240)
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): SalesQuoteSupplierOffer = SalesQuoteSupplierOffer(
            supplierId = (raw["supplierId"] as? String).orEmpty(),
            supplierName = (raw["supplierName"] as? String).orEmpty(),
            unitCostUsd = (raw["unitCostUsd"] as? Number)?.toDouble() ?: 0.0,
            includesIva = (raw["includesIva"] as? Boolean) ?: false,
            deliveryDays = (raw["deliveryDays"] as? Number)?.toInt() ?: 0,
            notes = (raw["notes"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SalesQuoteRequestItem(
    val tempId: String = "",
    val sku: String = "SIN_CODIFICAR",
    val description: String = "",
    val specs: String = "",
    val uom: String = "UND",
    val quantity: Double = 1.0,
    val uncataloged: Boolean = true,
    val offers: List<SalesQuoteSupplierOffer> = emptyList(),
    val selectedSupplierId: String = "",
    val selectedSupplierName: String = "",
    val selectedUnitCostUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> {
        val offerMaps = offers.map { it.toMap() }
        return mapOf(
            "tempId" to tempId.ifBlank { "itm_${System.currentTimeMillis()}" }.take(80),
            "id" to tempId.ifBlank { "itm_${System.currentTimeMillis()}" }.take(80),
            "sku" to sku.ifBlank { "SIN_CODIFICAR" }.take(40),
            "description" to description.trim().take(200),
            "specs" to specs.trim().take(300),
            "uom" to uom.trim().ifBlank { "UND" }.take(30),
            "quantity" to quantity.coerceAtLeast(0.01),
            "uncataloged" to uncataloged,
            "offers" to offerMaps,
            "supplierOffers" to offerMaps,
            "selectedSupplierId" to selectedSupplierId.trim().take(128),
            "selectedSupplierName" to selectedSupplierName.trim().take(120),
            "selectedUnitCostUsd" to selectedUnitCostUsd.coerceAtLeast(0.0)
        )
    }

    companion object {
        fun fromRawMap(raw: Map<*, *>, idx: Int = 0): SalesQuoteRequestItem {
            val rawOffers = (raw["offers"] as? List<*>)?.takeIf { it.isNotEmpty() }
                ?: (raw["supplierOffers"] as? List<*>)
                ?: emptyList<Any?>()
            return SalesQuoteRequestItem(
                tempId = (raw["tempId"] as? String)?.ifBlank { null }
                    ?: (raw["id"] as? String)?.ifBlank { null }
                    ?: "itm_$idx",
                sku = (raw["sku"] as? String).orEmpty().ifBlank { "SIN_CODIFICAR" },
                description = (raw["description"] as? String).orEmpty(),
                specs = (raw["specs"] as? String).orEmpty(),
                uom = (raw["uom"] as? String).orEmpty().ifBlank { "UND" },
                quantity = (raw["quantity"] as? Number)?.toDouble() ?: 1.0,
                uncataloged = (raw["uncataloged"] as? Boolean) ?: true,
                offers = rawOffers.mapNotNull { (it as? Map<*, *>)?.let(SalesQuoteSupplierOffer::fromRawMap) },
                selectedSupplierId = (raw["selectedSupplierId"] as? String).orEmpty(),
                selectedSupplierName = (raw["selectedSupplierName"] as? String).orEmpty(),
                selectedUnitCostUsd = (raw["selectedUnitCostUsd"] as? Number)?.toDouble() ?: 0.0
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SalesQuoteRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val requestCode: String = "",
    val salesOpportunityId: String = "",
    val linkedProposalId: String = "",
    val salesProposalCode: String = "",
    val linkedProposalCode: String = "",
    val clientName: String = "",
    val requestedByName: String = "",
    val requestDate: String = "",
    val status: String = "PENDIENTE_COMPRAS",
    val items: List<Map<String, Any>> = emptyList(),
    val notes: String = "",
    val purchasesNotes: String = "",
    val respondedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveProposalId(): String = salesOpportunityId.ifBlank { linkedProposalId }
    fun effectiveProposalCode(): String = salesProposalCode.ifBlank { linkedProposalCode }
    fun parsedItems(): List<SalesQuoteRequestItem> = items.mapIndexed { idx, m -> SalesQuoteRequestItem.fromRawMap(m, idx) }
}

