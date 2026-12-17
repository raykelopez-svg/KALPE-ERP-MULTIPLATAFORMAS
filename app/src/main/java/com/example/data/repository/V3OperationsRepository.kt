package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AttendanceStatus
import com.example.data.model.CleaningFrequency
import com.example.data.model.CleaningScheduleItem
import com.example.data.model.CleaningTaskStatus
import com.example.data.model.MachineryTechnician
import com.example.data.model.NoteTemplateConfig
import com.example.data.model.NoteTemplateType
import com.example.data.model.ReceptionLogEntry
import com.example.data.model.ReceptionLogType
import com.example.data.model.ReceptionStatus
import com.example.data.model.TransportTrip
import com.example.data.model.TransportTripStatus
import com.example.data.model.WorkerAttendanceEntry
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
 * Repository for NexusERP v3 operational modules:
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
        lazy { com.example.data.firebase.FirestoreProvider.get(context) },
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
        notes: String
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
        coverageStatus: com.example.data.model.CleaningCoverageStatus = com.example.data.model.CleaningCoverageStatus.ASIGNADO,
        backupWorkerName: String = "",
        workWeekends: Boolean = false,
        workHolidays: Boolean = false,
        leaderVisitMode: com.example.data.model.LeaderVisitTransportMode = com.example.data.model.LeaderVisitTransportMode.TRANSPORTE_PUBLICO,
        leaderDriverName: String = "",
        scheduledVisitDate: String = ""
    ): Result<Unit> = runFirestoreWrite("cleaning_schedules", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(clientName.trim().length >= 2) { "Selecciona el cliente / estructura." }
        require(areaZone.trim().length >= 2) { "Indica el área o zona de limpieza." }
        require(taskDescription.trim().length >= 2) { "Describe la actividad de limpieza." }
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "clientId" to clientId.take(128),
            "clientName" to clientName.trim().take(120),
            "leaderName" to leaderName.trim().take(120),
            "areaName" to areaZone.trim().take(120),
            "taskDescription" to taskDescription.trim().take(240),
            "frequency" to frequency.code,
            "dayOfWeek" to scheduledDays.trim().ifBlank { "Lun-Vie" }.take(80),
            "shift" to shift.trim().ifBlank { "Diurno" }.take(40),
            "assignedOperatorNames" to assignedWorkers.trim().take(240),
            "coverageStatus" to coverageStatus.code,
            "backupWorkerName" to backupWorkerName.trim().take(120),
            "workWeekends" to workWeekends,
            "workHolidays" to workHolidays,
            "leaderVisitMode" to leaderVisitMode.code,
            "leaderDriverName" to leaderDriverName.trim().take(120),
            "scheduledVisitDate" to scheduledVisitDate.trim().take(30),
            "status" to status.code,
            "notes" to notes.trim().take(300),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteCleaningSchedule(id: String): Result<Unit> = deleteDoc("cleaning_schedules", id)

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
        direction: com.example.data.model.ReceptionLogDirection = com.example.data.model.ReceptionLogDirection.SEDE,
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
        notes: String
    ): Result<Unit> = runFirestoreWrite("transport_trips", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        require(driverName.trim().length >= 2) { "Indica el nombre del chofer." }
        require(vehicleName.trim().length >= 2) { "Indica el vehículo utilizado." }
        require(destinationName.trim().length >= 2) { "Indica el destino del viaje." }
        val cleanCode = tripCode.trim().ifBlank { "VIA-${System.currentTimeMillis() % 10000}" }.take(40)
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "tripCode" to cleanCode,
            "driverName" to driverName.trim().take(100),
            "vehicleName" to vehicleName.trim().take(100),
            "vehiclePlate" to vehiclePlate.trim().uppercase().take(30),
            "originName" to originName.trim().ifBlank { "Sede Principal" }.take(140),
            "originAddress" to originAddress.trim().take(250),
            "originLat" to originLat.coerceIn(-90.0, 90.0),
            "originLng" to originLng.coerceIn(-180.0, 180.0),
            "destinationName" to destinationName.trim().take(140),
            "destinationAddress" to destinationAddress.trim().take(250),
            "destinationMapsUrl" to destinationMapsUrl.trim().take(350),
            "destinationLat" to destinationLat.coerceIn(-90.0, 90.0),
            "destinationLng" to destinationLng.coerceIn(-180.0, 180.0),
            "purpose" to purpose.trim().take(240),
            "tripDate" to tripDate.trim().ifBlank { "2026-01-01" }.take(30),
            "departureTime" to departureTime.trim().take(20),
            "arrivalTime" to arrivalTime.trim().take(20),
            "returnTime" to returnTime.trim().take(20),
            "distanceKm" to distanceKm.coerceAtLeast(0.0).coerceAtMost(10000.0),
            "estimatedMinutes" to estimatedMinutes.coerceIn(0, 10000),
            "status" to status.code,
            "notes" to notes.trim().take(300),
            "updatedAt" to ts
        )
        upsert(col, existingId, uid, ts, payload)
    }

    suspend fun deleteTransportTrip(id: String): Result<Unit> = deleteDoc("transport_trips", id)

    // --- 5. NOTE & PDF TEMPLATES ---

    suspend fun saveNoteTemplate(
        existingId: String?,
        companyId: String,
        templateType: NoteTemplateType,
        customTitle: String,
        headerNote: String,
        introParagraph: String,
        footerNote: String,
        signatureLeftLabel: String,
        signatureRightLabel: String
    ): Result<Unit> = runFirestoreWrite("note_templates", existingId) { uid, col, ts ->
        require(companyId.isNotBlank()) { "Empresa requerida." }
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "${companyId}_${templateType.code}".take(120)
        val payload = mutableMapOf<String, Any>(
            "companyId" to companyId,
            "templateType" to templateType.code,
            "customTitle" to customTitle.trim().take(140),
            "headerNote" to headerNote.trim().take(400),
            "introText" to introParagraph.trim().take(1000),
            "footerNote" to footerNote.trim().take(500),
            "signatureLeftLabel" to signatureLeftLabel.trim().take(100),
            "signatureRightLabel" to signatureRightLabel.trim().take(100),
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
