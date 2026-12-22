package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AttendanceStatus
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.NoteTemplateConfig
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.ReceptionLogEntry
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.ServiceCleaningPlan
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.model.WorkerAttendanceEntry
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Repository for Kálpe v3 operational modules:
 * - Worker Attendance (Entradas y Salidas por cliente + Backups)
 * - Cleaning Schedules (Cronogramas de limpieza por cliente)
 * - Receptionist Desk (Recepción: visitas, llamadas, correspondencia, paquetería, citas)
 * - Transport & Drivers with Google Maps (Viajes y choferes)
 * - Note & PDF Template Studio (Centro de Notas editable por empresa)
 * - Machinery Technicians (Técnicos editables de mantenimiento)
 */
@OptIn(ExperimentalCoroutinesApi::class)
class V3OperationsRepository private constructor(
    private val dbProvider: Lazy<FirebaseFirestore>,
    private val workspaceSession: WorkspaceSession
) {
    constructor(db: FirebaseFirestore, workspaceSession: WorkspaceSession) : this(
        lazyOf(db),
        workspaceSession
    )

    constructor(context: Context, workspaceSession: WorkspaceSession) : this(
        lazy { com.kalpe.app.data.firebase.FirestoreProvider.get(context) },
        workspaceSession
    )

    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder al ERP.")

    private fun root(uid: String) = workspaceSession.resolveRoot(db, uid)

    private fun <T> observeCollection(subcollection: String, clazz: Class<T>): Flow<List<T>> =
        workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
            flow {
                val uid = requireUserId()
                val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/$subcollection"
                emitAll(
                    workspaceSession.resolveRoot(db, uid, wsId).collection(subcollection)
                        .snapshots()
                        .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        .catch { err ->
                            val fsError = generateSequence(err) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fsError == null && err is CancellationException) throw err
                            val ex = fsError ?: (err as? Exception)
                            if (ex != null && auth.currentUser?.uid == uid) {
                                handleFirestoreError(ex, OperationType.LIST, path)
                            }
                            throw err
                        }
                )
            }
        }.flowOn(Dispatchers.IO)

    fun observeWorkerAttendance(): Flow<List<WorkerAttendanceEntry>> =
        observeCollection("worker_attendance", WorkerAttendanceEntry::class.java)

    fun observeCleaningSchedules(): Flow<List<CleaningScheduleItem>> =
        observeCollection("cleaning_schedules", CleaningScheduleItem::class.java)

    fun observeReceptionLogs(): Flow<List<ReceptionLogEntry>> =
        observeCollection("reception_logs", ReceptionLogEntry::class.java)

    fun observeTransportTrips(): Flow<List<TransportTrip>> =
        observeCollection("transport_trips", TransportTrip::class.java)

    fun observeNoteTemplates(): Flow<List<NoteTemplateConfig>> =
        observeCollection("note_templates", NoteTemplateConfig::class.java)

    fun observeMachineryTechnicians(): Flow<List<MachineryTechnician>> =
        observeCollection("machinery_technicians", MachineryTechnician::class.java)

    fun observeServiceCleaningPlans(): Flow<List<ServiceCleaningPlan>> =
        observeCollection("service_cleaning_plans", ServiceCleaningPlan::class.java)

    // --- 1. WORKER ATTENDANCE ---

    suspend fun saveWorkerAttendance(
        existingId: String?,
        companyId: String,
        workerId: String,
        workerCedula: String,
        workerName: String,
        hiringCompanyName: String,
        isBackup: Boolean,
        clientId: String,
        clientName: String,
        leaderName: String,
        attendanceDate: String,
        checkInTime: String,
        checkOutTime: String,
        status: AttendanceStatus,
        notes: String,
        assignedLeaderUid: String = ""
    ): Result<Unit> = runFirestoreWrite("worker_attendance", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(workerName.trim().length >= 2) { "Selecciona o indica el operario." }
        require(clientName.trim().length >= 2) { "Selecciona el servicio / cliente." }
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "workerId" to workerId.take(128),
            "workerCedula" to workerCedula.trim().take(30),
            "workerName" to workerName.trim().take(120),
            "workerCompanyName" to hiringCompanyName.trim().take(120),
            "isBackup" to isBackup,
            "clientId" to clientId.take(128),
            "clientName" to clientName.trim().take(120),
            "assignedLeaderUid" to assignedLeaderUid.trim().take(128),
            "leaderName" to leaderName.trim().take(120),
            "attendanceDate" to attendanceDate.trim().ifBlank { "2026-01-01" }.take(30),
            "checkInTime" to checkInTime.trim().take(20),
            "checkOutTime" to checkOutTime.trim().take(20),
            "status" to status.code,
            "notes" to notes.trim().take(300),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteWorkerAttendance(id: String): Result<Unit> = deleteDoc("worker_attendance", id)

    // --- 2. CLEANING SCHEDULES ---

    suspend fun saveCleaningSchedule(
        existingId: String?,
        companyId: String,
        clientId: String,
        clientName: String,
        leaderName: String,
        areaZone: String,
        taskDescription: String,
        frequency: CleaningFrequency,
        scheduledDays: String,
        shift: String,
        assignedWorkers: String,
        status: CleaningTaskStatus,
        notes: String,
        coverageStatus: com.kalpe.app.data.model.CleaningCoverageStatus = com.kalpe.app.data.model.CleaningCoverageStatus.ASIGNADO,
        backupWorkerName: String = "",
        workWeekends: Boolean = false,
        workHolidays: Boolean = false,
        leaderVisitMode: com.kalpe.app.data.model.LeaderVisitTransportMode = com.kalpe.app.data.model.LeaderVisitTransportMode.TRANSPORTE_PUBLICO,
        leaderDriverName: String = "",
        scheduledVisitDate: String = "",
        activityType: com.kalpe.app.data.model.CleaningActivityType = com.kalpe.app.data.model.CleaningActivityType.INSPECCION,
        selectedWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
        weeklyFrequencyCount: Int = 1,
        monthlyFrequencyCount: Int = 4,
        scheduledTimeRange: String = "",
        estimatedTransitMinutes: Int = 0,
        assignedLeaderUid: String = ""
    ): Result<Unit> = runFirestoreWrite("cleaning_schedules", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(clientName.trim().length >= 2) { "Selecciona el cliente / estructura." }
        require(areaZone.trim().length >= 2) { "Indica el área o zona de limpieza." }
        require(taskDescription.trim().length >= 2) { "Describe la actividad operativa." }
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "clientId" to clientId.take(128),
            "clientName" to clientName.trim().take(120),
            "assignedLeaderUid" to assignedLeaderUid.trim().take(128),
            "leaderName" to leaderName.trim().take(120),
            "areaName" to areaZone.trim().take(120),
            "taskDescription" to taskDescription.trim().take(240),
            "activityType" to activityType.code,
            "frequency" to frequency.code,
            "dayOfWeek" to scheduledDays.trim().ifBlank { "Lun-Vie" }.take(80),
            "selectedWeekdays" to selectedWeekdays.filter { it in 1..7 }.distinct().take(7),
            "weeklyFrequencyCount" to weeklyFrequencyCount.coerceIn(0, 7),
            "monthlyFrequencyCount" to monthlyFrequencyCount.coerceIn(0, 31),
            "shift" to shift.trim().ifBlank { "Diurno" }.take(40),
            "assignedOperatorNames" to assignedWorkers.trim().take(240),
            "coverageStatus" to coverageStatus.code,
            "backupWorkerName" to backupWorkerName.trim().take(120),
            "workWeekends" to workWeekends,
            "workHolidays" to workHolidays,
            "leaderVisitMode" to leaderVisitMode.code,
            "leaderDriverName" to leaderDriverName.trim().take(120),
            "scheduledVisitDate" to scheduledVisitDate.trim().take(30),
            "scheduledTimeRange" to scheduledTimeRange.trim().take(40),
            "estimatedTransitMinutes" to estimatedTransitMinutes.coerceIn(0, 1440),
            "status" to status.code,
            "notes" to notes.trim().take(300),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteCleaningSchedule(id: String): Result<Unit> = deleteDoc("cleaning_schedules", id)

    // --- 2B. SERVICE CLEANING PLANS (CRONOGRAMA DE LIMPIEZA POR SERVICIO) ---

    suspend fun saveServiceCleaningPlan(
        existingId: String?,
        companyId: String,
        clientId: String,
        clientName: String,
        assignedLeaderUid: String,
        leaderName: String,
        areaZone: String,
        taskTitle: String,
        taskChecklist: String,
        frequency: String,
        daysOfWeek: String,
        shift: String,
        assignedOperators: String,
        requiredSupplies: String,
        status: String,
        lastVerifiedDate: String = "",
        notes: String = ""
    ): Result<Unit> = runFirestoreWrite("service_cleaning_plans", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(clientName.trim().length >= 2) { "Selecciona el servicio / cliente." }
        require(areaZone.trim().length >= 2) { "Indica el área o zona de limpieza." }
        require(taskTitle.trim().length >= 2) { "Indica el título de la tarea de limpieza." }
        val cleanArea = areaZone.trim().take(120)
        val cleanChecklist = taskChecklist.trim().take(600)
        val cleanOps = assignedOperators.trim().take(240)
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "clientId" to clientId.trim().take(128),
            "clientName" to clientName.trim().take(140),
            "assignedLeaderUid" to assignedLeaderUid.trim().take(128),
            "leaderName" to leaderName.trim().take(120),
            "areaZone" to cleanArea,
            "areaName" to cleanArea,
            "taskTitle" to taskTitle.trim().take(180),
            "taskChecklist" to cleanChecklist,
            "checklistItems" to cleanChecklist,
            "frequency" to frequency.trim().ifBlank { "DIARIA" }.take(40),
            "daysOfWeek" to daysOfWeek.trim().ifBlank { "Lun-Vie" }.take(80),
            "shift" to shift.trim().ifBlank { "MAÑANA" }.take(40),
            "assignedOperators" to cleanOps,
            "assignedWorkerNames" to cleanOps,
            "requiredSupplies" to requiredSupplies.trim().take(300),
            "status" to status.trim().ifBlank { "PENDIENTE" }.take(40),
            "lastVerifiedDate" to lastVerifiedDate.trim().take(30),
            "notes" to notes.trim().take(400),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteServiceCleaningPlan(id: String): Result<Unit> =
        deleteDoc("service_cleaning_plans", id)

    suspend fun deleteCleaningSchedulesForMonth(
        companyId: String,
        yearMonth: String,
        leaderName: String? = null
    ): Result<Int> {
        var path = "cleaning_schedules"
        return try {
            val uid = requireUserId()
            val cleanYm = yearMonth.trim()
            require(companyId.isNotBlank() && Regex("^\\d{4}-\\d{2}$").matches(cleanYm)) {
                "Empresa y periodo AAAA-MM requeridos."
            }
            val col = root(uid).collection("cleaning_schedules")
            path = col.path
            val snap = col.whereEqualTo("companyId", companyId).get().await()
            val cleanLeader = leaderName?.trim().orEmpty()
            val targets = snap.documents.filter { doc ->
                val visitDate = doc.getString("scheduledVisitDate").orEmpty().trim()
                val docLeader = doc.getString("leaderName").orEmpty().trim()
                visitDate.startsWith("$cleanYm-") &&
                    (cleanLeader.isBlank() || docLeader.equals(cleanLeader, ignoreCase = true))
            }
            var batch = db.batch()
            var count = 0
            val batches = mutableListOf<com.google.firebase.firestore.WriteBatch>()
            targets.forEach { doc ->
                batch.delete(doc.reference)
                count++
                if (count >= 400) {
                    batches.add(batch)
                    batch = db.batch()
                    count = 0
                }
            }
            if (count > 0) batches.add(batch)
            batches.forEach { it.commit().await() }
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. RECEPTIONIST DESK ---

    suspend fun saveReceptionLog(
        existingId: String?,
        companyId: String,
        logDate: String,
        logTime: String,
        entryType: ReceptionLogType,
        personName: String,
        organization: String,
        phone: String,
        targetDepartment: String,
        subject: String,
        status: ReceptionStatus,
        handledBy: String,
        notes: String,
        direction: com.kalpe.app.data.model.ReceptionLogDirection = com.kalpe.app.data.model.ReceptionLogDirection.SEDE,
        linkedModule: String = "",
        documentRef: String = "",
        validated: Boolean = false
    ): Result<Unit> = runFirestoreWrite("reception_logs", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(personName.trim().length >= 2) { "Indica el nombre del visitante o remitente." }
        require(subject.trim().length >= 2) { "Indica el asunto o motivo." }
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "logDate" to logDate.trim().ifBlank { "2026-01-01" }.take(30),
            "entryTime" to logTime.trim().take(20),
            "exitTime" to "",
            "logType" to entryType.code,
            "direction" to direction.code,
            "linkedModule" to linkedModule.trim().take(60),
            "documentRef" to documentRef.trim().take(60),
            "validated" to validated,
            "personName" to personName.trim().take(120),
            "organization" to organization.trim().take(120),
            "phone" to phone.trim().take(40),
            "targetPerson" to targetDepartment.trim().ifBlank { "Administración" }.take(80),
            "subject" to subject.trim().take(240),
            "status" to status.code,
            "recordedBy" to handledBy.trim().ifBlank { "Recepción" }.take(100),
            "notes" to notes.trim().take(300),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun toggleReceptionValidated(entry: ReceptionLogEntry, validated: Boolean): Result<Unit> =
        runFirestoreWrite("reception_logs", entry.id) { _, col, ts ->
            val targetStatus = if (validated) ReceptionStatus.ENTREGADO.code else entry.status
            col.document(entry.id).update(
                mapOf(
                    "validated" to validated,
                    "status" to targetStatus,
                    "updatedAt" to ts
                )
            ).await()
        }

    suspend fun deleteReceptionLog(id: String): Result<Unit> = deleteDoc("reception_logs", id)

    // --- 4. TRANSPORT TRIPS ---

    suspend fun saveTransportTrip(
        existingId: String?,
        companyId: String,
        tripCode: String,
        driverName: String,
        vehicleName: String,
        vehiclePlate: String,
        originName: String,
        originAddress: String,
        originLat: Double,
        originLng: Double,
        destinationName: String,
        destinationAddress: String,
        destinationMapsUrl: String,
        destinationLat: Double,
        destinationLng: Double,
        purpose: String,
        tripDate: String,
        departureTime: String,
        arrivalTime: String,
        returnTime: String,
        distanceKm: Double,
        estimatedMinutes: Int,
        status: TransportTripStatus,
        notes: String,
        linkedDocumentRef: String = "",
        linkedDeliveryNoteIds: List<String> = emptyList(),
        stops: List<com.kalpe.app.data.model.TransportRouteStop> = emptyList(),
        activeStopId: String = "",
        odometerStartKm: Double = 0.0,
        odometerEndKm: Double = 0.0,
        fuelCostUsd: Double = 0.0,
        tollCostUsd: Double = 0.0,
        cancelReason: String = "",
        earlyReturnReason: String = "",
        requestNonce: String = "",
        driverUserId: String = "",
        driverWorkerId: String = "",
        driverLat: Double = 0.0,
        driverLng: Double = 0.0,
        driverLocationAddress: String = "",
        driverLocationUpdatedAt: String = ""
    ): Result<Unit> = runFirestoreWrite("transport_trips", existingId) { uid, col, ts ->
        fun Double.safeFinite(default: Double = 0.0): Double = if (this.isFinite()) this else default

        require(companyId.isNotBlank() && companyId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
            "Identificador de empresa no válido ($companyId)."
        }
        require(driverName.trim().length >= 2) { "Indica el nombre del chofer (mínimo 2 caracteres)." }
        require(vehicleName.trim().length >= 2) { "Indica el vehículo utilizado (mínimo 2 caracteres)." }
        val normalizedStops = stops.mapIndexed { idx, s ->
            s.copy(
                stopId = s.stopId.ifBlank { "stop_${idx + 1}" },
                order = idx + 1,
                latitude = s.latitude.safeFinite(0.0).coerceIn(-90.0, 90.0),
                longitude = s.longitude.safeFinite(0.0).coerceIn(-180.0, 180.0)
            )
        }
        val firstStop = normalizedStops.firstOrNull()
        val effectiveDestName = destinationName.trim().ifBlank { firstStop?.destinationName.orEmpty().trim() }
        require(effectiveDestName.length >= 2) { "Indica el destino o agrega al menos una parada." }

        val effectiveDestAddr = destinationAddress.trim().ifBlank { firstStop?.address.orEmpty().trim() }
        val effectiveDestUrl = destinationMapsUrl.trim().ifBlank { firstStop?.mapsUrl.orEmpty().trim() }
        val rawDestLat = if (destinationLat.safeFinite() != 0.0 || destinationLng.safeFinite() != 0.0) {
            destinationLat.safeFinite()
        } else {
            firstStop?.latitude?.safeFinite() ?: 0.0
        }
        val rawDestLng = if (destinationLat.safeFinite() != 0.0 || destinationLng.safeFinite() != 0.0) {
            destinationLng.safeFinite()
        } else {
            firstStop?.longitude?.safeFinite() ?: 0.0
        }
        val safeOriginLat = originLat.safeFinite(0.0).coerceIn(-90.0, 90.0)
        val safeOriginLng = originLng.safeFinite(0.0).coerceIn(-180.0, 180.0)
        val safeDestLat = rawDestLat.coerceIn(-90.0, 90.0)
        val safeDestLng = rawDestLng.coerceIn(-180.0, 180.0)
        val safeDriverLat = driverLat.safeFinite(0.0).coerceIn(-90.0, 90.0)
        val safeDriverLng = driverLng.safeFinite(0.0).coerceIn(-180.0, 180.0)
        val safeDistanceKm = distanceKm.safeFinite(0.0).coerceIn(0.0, 10000.0)
        val safeEstMinutes = estimatedMinutes.coerceIn(0, 10000)
        val safeOdoStart = odometerStartKm.safeFinite(0.0).coerceIn(0.0, 10000000.0)
        val safeOdoEnd = odometerEndKm.safeFinite(0.0).coerceIn(0.0, 10000000.0)
        val safeFuelCost = fuelCostUsd.safeFinite(0.0).coerceIn(0.0, 1000000.0)
        val safeTollCost = tollCostUsd.safeFinite(0.0).coerceIn(0.0, 1000000.0)

        val effectiveNoteIds = (linkedDeliveryNoteIds + normalizedStops.map { it.linkedDeliveryNoteId })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val effectiveDocRef = linkedDocumentRef.trim().ifBlank {
            normalizedStops.map { it.linkedDeliveryNoteCode.trim() }.filter { it.isNotBlank() }.joinToString(", ")
        }.take(60)
        val cleanCode = tripCode.trim().ifBlank { "VIA-${System.currentTimeMillis() % 10000}" }.take(40)
        require(cleanCode.length >= 2) { "El código del viaje debe tener al menos 2 caracteres." }

        val effectiveActiveStopId = activeStopId.trim().ifBlank {
            normalizedStops.firstOrNull { it.statusEnum() == com.kalpe.app.data.model.TransportStopStatus.EN_CURSO }?.stopId
                ?: normalizedStops.firstOrNull { it.statusEnum() == com.kalpe.app.data.model.TransportStopStatus.PENDIENTE }?.stopId
                ?: normalizedStops.firstOrNull()?.stopId.orEmpty()
        }.take(60)

        val userRoot = root(uid)
        val notesCol = userRoot.collection("delivery_notes")
        val tripRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        val activeWsId = workspaceSession.activeWorkspaceId.value

        try {
            db.runTransaction { tx ->
                // Read previous trip to release previously locked notes if removed or cancelled
                val prevSnap = if (!existingId.isNullOrBlank()) tx.get(tripRef) else null
                val prevNoteIds: List<String> = if (prevSnap != null && prevSnap.exists()) {
                    val rawIds = (prevSnap.get("linkedDeliveryNoteIds") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val rawStops = (prevSnap.get("stops") as? List<*>)
                        ?.mapNotNull { (it as? Map<*, *>)?.get("linkedDeliveryNoteId") as? String }
                        .orEmpty()
                    (rawIds + rawStops).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                } else emptyList()

                // Read all affected DeliveryNotes before any writes (Firestore transaction rule)
                val allNoteIdsToRead = (prevNoteIds + effectiveNoteIds).distinct()
                val noteSnaps = allNoteIdsToRead.associateWith { nId -> tx.get(notesCol.document(nId)) }

                // Strict 1:1 Dispatch Lock validation for every note attached to this trip
                val isCancelling = status == TransportTripStatus.CANCELADO
                val stopByNoteId = normalizedStops
                    .filter { it.linkedDeliveryNoteId.isNotBlank() }
                    .associateBy { it.linkedDeliveryNoteId.trim() }

                if (!isCancelling) {
                    effectiveNoteIds.forEach { nId ->
                        val nSnap = noteSnaps[nId]
                        if (nSnap != null && nSnap.exists()) {
                            val noteStatus = nSnap.getString("status").orEmpty()
                            val noteCtrl = nSnap.getString("controlNumber").orEmpty().ifBlank { nId }
                            require(!noteStatus.equals("ANULADA", ignoreCase = true)) {
                                "La nota $noteCtrl está ANULADA y no puede despacharse."
                            }
                            if (noteStatus.isNotBlank() && !noteStatus.equals("EMITIDA", ignoreCase = true)) {
                                throw IllegalStateException(
                                    "La nota vinculada $noteCtrl tiene estado '$noteStatus'. Solo las notas en estado EMITIDA pueden vincularse a un viaje."
                                )
                            }
                            val noteTripId = nSnap.getString("transportTripId").orEmpty()
                            val noteDispatchStatus = nSnap.getString("dispatchStatus").orEmpty()
                            val stopStatus = stopByNoteId[nId]?.statusEnum()
                            // Block if locked by a DIFFERENT active trip (unless that stop is being skipped)
                            if (noteTripId.isNotBlank() &&
                                noteTripId != tripRef.id &&
                                noteDispatchStatus != "REPROGRAMAR" &&
                                noteDispatchStatus != "SIN_DESPACHO" &&
                                stopStatus != com.kalpe.app.data.model.TransportStopStatus.OMITIDA
                            ) {
                                val otherCode = nSnap.getString("transportTripCode").orEmpty().ifBlank { noteTripId }
                                throw IllegalStateException(
                                    "Candado 1:1: La nota $noteCtrl ya tiene un despacho asignado ($otherCode). Cancela u omite esa parada antes de reasignar."
                                )
                            }
                        }
                    }
                }

                // Prepare trip payload
                val payload = mutableMapOf<String, Any>(
                    "companyId" to companyId,
                    "tripCode" to cleanCode,
                    "driverName" to driverName.trim().take(100),
                    "vehicleName" to vehicleName.trim().take(100),
                    "vehiclePlate" to vehiclePlate.trim().uppercase().take(30),
                    "originName" to originName.trim().ifBlank { "Sede Principal" }.take(140),
                    "originAddress" to originAddress.trim().take(250),
                    "originLat" to safeOriginLat,
                    "originLng" to safeOriginLng,
                    "destinationName" to effectiveDestName.take(140),
                    "destinationAddress" to effectiveDestAddr.take(250),
                    "destinationMapsUrl" to effectiveDestUrl.take(350),
                    "destinationLat" to safeDestLat,
                    "destinationLng" to safeDestLng,
                    "purpose" to purpose.trim().take(240),
                    "tripDate" to tripDate.trim().ifBlank { "2026-01-01" }.take(30),
                    "departureTime" to departureTime.trim().take(20),
                    "arrivalTime" to arrivalTime.trim().take(20),
                    "returnTime" to returnTime.trim().take(20),
                    "distanceKm" to safeDistanceKm,
                    "estimatedMinutes" to safeEstMinutes,
                    "status" to status.code,
                    "notes" to notes.trim().take(300),
                    "linkedDocumentRef" to effectiveDocRef,
                    "linkedDeliveryNoteIds" to effectiveNoteIds.take(30),
                    "stops" to normalizedStops.take(25).map { it.toMap() },
                    "activeStopId" to effectiveActiveStopId,
                    "odometerStartKm" to safeOdoStart,
                    "odometerEndKm" to safeOdoEnd,
                    "fuelCostUsd" to safeFuelCost,
                    "tollCostUsd" to safeTollCost,
                    "cancelReason" to cancelReason.trim().take(240),
                    "earlyReturnReason" to earlyReturnReason.trim().take(240),
                    "requestNonce" to requestNonce.trim().take(80),
                    "driverUserId" to driverUserId.trim().take(128),
                    "driverWorkerId" to driverWorkerId.trim().take(128),
                    "driverLat" to safeDriverLat,
                    "driverLng" to safeDriverLng,
                    "driverLocationAddress" to driverLocationAddress.trim().take(250),
                    "driverLocationUpdatedAt" to driverLocationUpdatedAt.trim().take(40),
                    "updatedAt" to ts
                )

                if (prevSnap == null || !prevSnap.exists()) {
                    payload["userId"] = uid
                    payload["createdAt"] = ts
                    tx.set(tripRef, payload)
                } else {
                    val existingOwner = prevSnap.getString("userId").orEmpty()
                    if (existingOwner.isBlank()) {
                        // Repair legacy records created without userId
                        payload["userId"] = uid
                    } else if (activeWsId.isNullOrBlank() && existingOwner != uid) {
                        throw IllegalStateException(
                            "Este viaje pertenece a otro usuario ($existingOwner) y no puede modificarse desde tu espacio personal. Cambia al proyecto compartido correspondiente."
                        )
                    }
                    if (prevSnap.getTimestamp("createdAt") == null) {
                        payload["createdAt"] = ts
                    }
                    tx.update(tripRef, payload)
                }

                // Release notes that were detached from this trip
                val detachedIds = prevNoteIds.filter { it !in effectiveNoteIds }
                detachedIds.forEach { nId ->
                    val nSnap = noteSnaps[nId]
                    if (nSnap != null && nSnap.exists() && nSnap.getString("transportTripId") == tripRef.id) {
                        tx.update(
                            notesCol.document(nId),
                            mapOf(
                                "transportTripId" to "",
                                "transportTripCode" to "",
                                "dispatchStatus" to "SIN_DESPACHO",
                                "updatedAt" to ts
                            )
                        )
                    }
                }

                // Sync dispatchStatus on every note linked to this trip
                effectiveNoteIds.forEach { nId ->
                    val nSnap = noteSnaps[nId]
                    if (nSnap != null && nSnap.exists()) {
                        val stopStatus = stopByNoteId[nId]?.statusEnum()
                        val (newDispatchStatus, keepTripLink) = when {
                            isCancelling -> "REPROGRAMAR" to false
                            stopStatus == com.kalpe.app.data.model.TransportStopStatus.OMITIDA -> "REPROGRAMAR" to false
                            stopStatus == com.kalpe.app.data.model.TransportStopStatus.LLEGADO -> "ENTREGADA" to true
                            status == TransportTripStatus.COMPLETADO -> "ENTREGADA" to true
                            status == TransportTripStatus.EN_RUTA ||
                                status == TransportTripStatus.LLEGO ||
                                status == TransportTripStatus.RETORNANDO -> "EN_RUTA" to true
                            else -> "PROGRAMADA" to true
                        }
                        val targetTripId = if (keepTripLink) tripRef.id else ""
                        val targetTripCode = if (keepTripLink) cleanCode else ""
                        val curTripId = nSnap.getString("transportTripId").orEmpty()
                        val curTripCode = nSnap.getString("transportTripCode").orEmpty()
                        val curDispatch = nSnap.getString("dispatchStatus").orEmpty()
                        // Avoid unnecessary cross-document writes when nothing on the note actually changed
                        if (curTripId != targetTripId || curTripCode != targetTripCode || curDispatch != newDispatchStatus) {
                            tx.update(
                                notesCol.document(nId),
                                mapOf(
                                    "transportTripId" to targetTripId,
                                    "transportTripCode" to targetTripCode,
                                    "dispatchStatus" to newDispatchStatus,
                                    "updatedAt" to ts
                                )
                            )
                        }
                    }
                }
            }.await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                val diagnostic = buildTransportPermissionDiagnostic(
                    uid = uid,
                    workspaceId = activeWsId,
                    tripRef = tripRef,
                    notesCol = notesCol,
                    noteIds = effectiveNoteIds
                )
                throw IllegalStateException(
                    "No se pudo actualizar el viaje $cleanCode (permiso denegado).\n" +
                        "Causa: $diagnostic\n" +
                        "Solución: Revisa el dato indicado, confirma tu rol en Equipo y Auditoría o vuelve a iniciar sesión con Google.",
                    e
                )
            }
            throw e
        }
    }

    suspend fun updateTransportDriverLocationLive(
        tripId: String,
        driverLat: Double,
        driverLng: Double,
        driverLocationAddress: String,
        driverLocationUpdatedAt: String
    ): Result<Unit> = runFirestoreWrite("transport_trips", tripId) { _, col, ts ->
        require(tripId.isNotBlank()) { "Identificador de viaje requerido." }
        val safeLat = (if (driverLat.isFinite()) driverLat else 0.0).coerceIn(-90.0, 90.0)
        val safeLng = (if (driverLng.isFinite()) driverLng else 0.0).coerceIn(-180.0, 180.0)
        col.document(tripId).update(
            mapOf(
                "driverLat" to safeLat,
                "driverLng" to safeLng,
                "driverLocationAddress" to driverLocationAddress.trim().take(250),
                "driverLocationUpdatedAt" to driverLocationUpdatedAt.trim().take(40),
                "updatedAt" to ts
            )
        ).await()
    }

    private suspend fun buildTransportPermissionDiagnostic(
        uid: String,
        workspaceId: String?,
        tripRef: com.google.firebase.firestore.DocumentReference,
        notesCol: com.google.firebase.firestore.CollectionReference,
        noteIds: List<String>
    ): String {
        val reasons = mutableListOf<String>()
        if (!workspaceId.isNullOrBlank()) {
            val wsSnap = runCatching { db.collection("workspaces").document(workspaceId).get().await() }.getOrNull()
            if (wsSnap == null) {
                reasons += "No se pudo verificar tu membresía en el proyecto compartido ($workspaceId)."
            } else if (!wsSnap.exists()) {
                reasons += "El proyecto compartido ($workspaceId) ya no existe."
            } else {
                val memberUids = (wsSnap.get("memberUids") as? List<*>).orEmpty()
                val blockedUids = (wsSnap.get("blockedUids") as? List<*>).orEmpty()
                val roles = (wsSnap.get("memberRoles") as? Map<*, *>).orEmpty()
                when {
                    uid in blockedUids -> reasons += "Tu usuario está bloqueado en este proyecto compartido."
                    uid !in memberUids -> reasons += "Tu usuario ($uid) no aparece en la lista de miembros activos del proyecto."
                    else -> {
                        val role = roles[uid]?.toString().orEmpty().ifBlank { "SIN_ROL" }
                        reasons += "Miembro activo con rol $role."
                    }
                }
            }
        }
        val tripSnap = runCatching { tripRef.get().await() }.getOrNull()
        if (tripSnap != null && tripSnap.exists()) {
            val owner = tripSnap.getString("userId").orEmpty()
            val compId = tripSnap.getString("companyId").orEmpty()
            val createdObj = tripSnap.get("createdAt")
            val createdTs = tripSnap.getTimestamp("createdAt")
            val stopsRaw = tripSnap.get("stops") as? List<*>
            val notesRaw = tripSnap.get("notes") as? String
            if (owner.isBlank()) reasons += "El viaje guardado no tiene propietario (userId vacío)."
            else if (workspaceId.isNullOrBlank() && owner != uid) reasons += "El viaje pertenece a otro usuario ($owner)."
            if (compId.isBlank()) reasons += "El viaje guardado no tiene empresa válida (companyId)."
            if (createdObj == null) reasons += "El viaje guardado tiene fecha de creación (createdAt) nula o faltante."
            else if (createdTs == null) reasons += "El campo createdAt tiene un formato inválido (${createdObj.javaClass.simpleName})."
            if (stopsRaw != null && stopsRaw.size > 30) reasons += "El viaje supera el máximo permitido de 30 paradas."
            if (notesRaw != null && notesRaw.length > 300) reasons += "El campo observaciones supera 300 caracteres."
        }
        if (noteIds.isNotEmpty()) {
            val problematicNotes = mutableListOf<String>()
            noteIds.take(5).forEach { nId ->
                val nSnap = runCatching { notesCol.document(nId).get().await() }.getOrNull()
                if (nSnap != null && nSnap.exists()) {
                    val ctrl = nSnap.getString("controlNumber").orEmpty().ifBlank { nId }
                    val st = nSnap.getString("status").orEmpty()
                    val nCreated = nSnap.getTimestamp("createdAt")
                    val nOwner = nSnap.getString("userId").orEmpty()
                    if (!st.equals("EMITIDA", ignoreCase = true)) problematicNotes += "$ctrl (estado $st)"
                    else if (nCreated == null) problematicNotes += "$ctrl (sin fecha createdAt)"
                    else if (nOwner.isBlank()) problematicNotes += "$ctrl (sin propietario)"
                }
            }
            if (problematicNotes.isNotEmpty()) {
                reasons += "Notas vinculadas con incompatibilidad: ${problematicNotes.joinToString(", ")}."
            } else {
                reasons += "Viaje con ${noteIds.size} nota(s) vinculada(s)."
            }
        }
        if (reasons.isEmpty()) {
            return "El servidor rechazó la escritura de transporte en ${tripRef.path} por reglas de seguridad."
        }
        return reasons.joinToString(" ")
    }

    suspend fun deleteTransportTrip(id: String): Result<Unit> {
        var path = "transport_trips/$id"
        return try {
            val uid = requireUserId()
            val userRoot = root(uid)
            val tripRef = userRoot.collection("transport_trips").document(id)
            val notesCol = userRoot.collection("delivery_notes")
            path = tripRef.path
            val ts = FieldValue.serverTimestamp()
            db.runTransaction { tx ->
                val snap = tx.get(tripRef)
                if (snap.exists()) {
                    val rawIds = (snap.get("linkedDeliveryNoteIds") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val rawStops = (snap.get("stops") as? List<*>)
                        ?.mapNotNull { (it as? Map<*, *>)?.get("linkedDeliveryNoteId") as? String }
                        .orEmpty()
                    val noteIds = (rawIds + rawStops).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    val noteSnaps = noteIds.associateWith { tx.get(notesCol.document(it)) }
                    noteIds.forEach { nId ->
                        val nSnap = noteSnaps[nId]
                        if (nSnap != null && nSnap.exists() && nSnap.getString("transportTripId") == id) {
                            tx.update(
                                notesCol.document(nId),
                                mapOf(
                                    "transportTripId" to "",
                                    "transportTripCode" to "",
                                    "dispatchStatus" to "SIN_DESPACHO",
                                    "updatedAt" to ts
                                )
                            )
                        }
                    }
                    tx.delete(tripRef)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 5. NOTE & PDF TEMPLATES ---

    suspend fun saveNoteTemplate(
        existingId: String?,
        companyId: String,
        templateType: NoteTemplateType,
        customTitle: String,
        customSubtitle: String = "",
        headerNote: String,
        introParagraph: String,
        legalClause: String = "",
        footerNote: String,
        signatureLeftLabel: String,
        signatureCenterLabel: String = "TRANSPORTADO POR",
        signatureRightLabel: String,
        logoPosition: String = "LEFT",
        logoScale: Double = 1.0,
        fontScale: Double = 1.0,
        primaryColorHex: String = "",
        accentColorHex: String = "",
        showPrices: Boolean = true,
        showCodes: Boolean = true,
        showSignatures: Boolean = true
    ): Result<Unit> = runFirestoreWrite("note_templates", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "${companyId}_${templateType.code}".take(120)
        val cleanLogoPos = when (logoPosition.trim().uppercase(java.util.Locale.ROOT)) {
            "CENTER", "RIGHT" -> logoPosition.trim().uppercase(java.util.Locale.ROOT)
            else -> "LEFT"
        }
        val cleanPrimaryHex = primaryColorHex.trim().take(12).let { raw ->
            if (raw.matches(Regex("^#[0-9A-Fa-f]{6}$"))) raw.uppercase(java.util.Locale.ROOT) else ""
        }
        val cleanAccentHex = accentColorHex.trim().take(12).let { raw ->
            if (raw.matches(Regex("^#[0-9A-Fa-f]{6}$"))) raw.uppercase(java.util.Locale.ROOT) else ""
        }
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "templateType" to templateType.code,
            "customTitle" to customTitle.trim().take(140),
            "customSubtitle" to customSubtitle.trim().take(160),
            "headerNote" to headerNote.trim().take(400),
            "introText" to introParagraph.trim().take(1000),
            "legalClause" to legalClause.trim().take(600),
            "footerNote" to footerNote.trim().take(500),
            "signatureLeftLabel" to signatureLeftLabel.trim().take(100),
            "signatureCenterLabel" to signatureCenterLabel.trim().take(100),
            "signatureRightLabel" to signatureRightLabel.trim().take(100),
            "logoPosition" to cleanLogoPos,
            "logoScale" to logoScale.coerceIn(0.6, 1.4),
            "fontScale" to fontScale.coerceIn(0.8, 1.25),
            "primaryColorHex" to cleanPrimaryHex,
            "accentColorHex" to cleanAccentHex,
            "showPrices" to showPrices,
            "showCodes" to showCodes,
            "showSignatures" to showSignatures,
            "updatedAt" to ts
        )
        val existingSnap = col.document(docId).get().await()
        if (existingSnap.exists()) {
            col.document(docId).update(payload).await()
        } else {
            payload["userId"] = uid
            payload["createdAt"] = ts
            col.document(docId).set(payload).await()
        }
    }

    suspend fun deleteNoteTemplate(id: String): Result<Unit> = deleteDoc("note_templates", id)

    // --- 6. MACHINERY TECHNICIANS ---

    suspend fun saveMachineryTechnician(
        existingId: String?,
        companyId: String,
        fullName: String,
        phone: String,
        specialty: String,
        zone: String,
        active: Boolean,
        availableWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
        allowWeekends: Boolean = false,
        printSymbol: String = "●"
    ): Result<Unit> = runFirestoreWrite("machinery_technicians", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(fullName.trim().length >= 2) { "Indica el nombre del técnico." }
        val cleanWeekdays = availableWeekdays.filter { it in 1..7 }.distinct().sorted().ifEmpty { listOf(1, 2, 3, 4, 5) }
        val cleanSymbol = printSymbol.trim().ifBlank { "●" }.take(4)
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "fullName" to fullName.trim().take(120),
            "phone" to phone.trim().take(40),
            "specialty" to specialty.trim().ifBlank { "Mantenimiento Maquinaria" }.take(100),
            "notes" to zone.trim().take(200),
            "active" to active,
            "availableWeekdays" to cleanWeekdays,
            "allowWeekends" to allowWeekends,
            "printSymbol" to cleanSymbol,
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteMachineryTechnician(id: String): Result<Unit> = deleteDoc("machinery_technicians", id)

    // --- SHARED HELPERS ---

    private suspend fun upsert(
        col: com.google.firebase.firestore.CollectionReference,
        existingId: String?,
        uid: String,
        ts: FieldValue,
        payload: MutableMap<String, Any>
    ) {
        if (existingId.isNullOrBlank()) {
            payload["userId"] = uid
            payload["createdAt"] = ts
            col.document().set(payload).await()
        } else {
            col.document(existingId).update(payload).await()
        }
    }

    private suspend fun runFirestoreWrite(
        collection: String,
        existingId: String?,
        block: suspend (String, com.google.firebase.firestore.CollectionReference, FieldValue) -> Unit
    ): Result<Unit> {
        var path = collection
        return try {
            val uid = requireUserId()
            val col = root(uid).collection(collection)
            path = if (existingId.isNullOrBlank()) col.path else "${col.path}/$existingId"
            block(uid, col, FieldValue.serverTimestamp())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteDoc(collection: String, docId: String): Result<Unit> {
        var path = "$collection/$docId"
        return try {
            val uid = requireUserId()
            val ref = root(uid).collection(collection).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
