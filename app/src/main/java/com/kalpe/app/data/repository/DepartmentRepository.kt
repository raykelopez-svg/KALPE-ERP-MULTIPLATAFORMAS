package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import java.util.Locale
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AccountingEntry
import com.kalpe.app.data.model.AccountingEntryType
import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.FixedAssetStatus
import com.kalpe.app.data.model.OperationSupervision
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.RecruitmentCandidate
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SalesOpportunityType
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.SupervisionStatus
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

@OptIn(ExperimentalCoroutinesApi::class)
class DepartmentRepository private constructor(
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
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder a los departamentos.")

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

    fun observePayrollRecords(): Flow<List<PayrollRecord>> =
        observeCollection("payroll_records", PayrollRecord::class.java)

    fun observeRecruitmentCandidates(): Flow<List<RecruitmentCandidate>> =
        observeCollection("recruitment_candidates", RecruitmentCandidate::class.java)

    fun observeOperationSupervisions(): Flow<List<OperationSupervision>> =
        observeCollection("operation_supervisions", OperationSupervision::class.java)

    fun observeSalesOpportunities(): Flow<List<SalesOpportunity>> =
        observeCollection("sales_opportunities", SalesOpportunity::class.java)

    fun observeAccountingEntries(): Flow<List<AccountingEntry>> =
        observeCollection("accounting_entries", AccountingEntry::class.java)

    fun observeCompanyFixedAssets(): Flow<List<CompanyFixedAsset>> =
        observeCollection("company_fixed_assets", CompanyFixedAsset::class.java)

    // --- 1. NOMINA Y SELECCION (RRHH) ---

    suspend fun savePayrollRecord(
        existingId: String?,
        companyId: String,
        workerId: String,
        workerCedula: String,
        workerName: String,
        role: String,
        workCenter: String,
        periodLabel: String,
        baseSalaryUsd: Double,
        bonusesUsd: Double,
        deductionsUsd: Double,
        bcvRate: Double,
        paymentRef: String,
        status: PayrollStatus,
        notes: String,
        cestaticketUsd: Double = 0.0,
        nonSalaryBonusesUsd: Double = 0.0,
        weekendHolidayBonusUsd: Double = 0.0,
        vacationPayUsd: Double = 0.0,
        prestacionesUsd: Double = 0.0,
        liquidationUsd: Double = 0.0,
        settlementReason: com.kalpe.app.data.model.PayrollSettlementReason = com.kalpe.app.data.model.PayrollSettlementReason.REGULAR,
        weekendDaysWorked: Int = 0,
        holidaysWorked: Int = 0,
        periodMonth: String = ""
    ): Result<Unit> {
        var path = "payroll_records"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(workerName.trim().length >= 2) { "Indica el nombre del trabajador." }
            require(periodLabel.trim().length >= 2) { "Indica el período de nómina." }
            val totalAdditions = bonusesUsd.coerceAtLeast(0.0) +
                cestaticketUsd.coerceAtLeast(0.0) +
                nonSalaryBonusesUsd.coerceAtLeast(0.0) +
                weekendHolidayBonusUsd.coerceAtLeast(0.0) +
                vacationPayUsd.coerceAtLeast(0.0) +
                prestacionesUsd.coerceAtLeast(0.0) +
                liquidationUsd.coerceAtLeast(0.0)
            val netPay = (baseSalaryUsd.coerceAtLeast(0.0) + totalAdditions - deductionsUsd.coerceAtLeast(0.0)).coerceAtLeast(0.0)
            val col = root(uid).collection("payroll_records")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "workerId" to workerId.take(128),
                "workerCedula" to workerCedula.trim().take(30),
                "workerName" to workerName.trim().take(120),
                "role" to role.trim().take(100),
                "workCenter" to workCenter.trim().take(120),
                "periodLabel" to periodLabel.trim().take(60),
                "periodMonth" to periodMonth.trim().take(20),
                "baseSalaryUsd" to baseSalaryUsd.coerceAtLeast(0.0),
                "cestaticketUsd" to cestaticketUsd.coerceAtLeast(0.0),
                "nonSalaryBonusesUsd" to nonSalaryBonusesUsd.coerceAtLeast(0.0),
                "weekendHolidayBonusUsd" to weekendHolidayBonusUsd.coerceAtLeast(0.0),
                "vacationPayUsd" to vacationPayUsd.coerceAtLeast(0.0),
                "prestacionesUsd" to prestacionesUsd.coerceAtLeast(0.0),
                "liquidationUsd" to liquidationUsd.coerceAtLeast(0.0),
                "bonusesUsd" to bonusesUsd.coerceAtLeast(0.0),
                "deductionsUsd" to deductionsUsd.coerceAtLeast(0.0),
                "netPayUsd" to netPay,
                "bcvRate" to bcvRate.coerceAtLeast(1.0),
                "settlementReason" to settlementReason.code,
                "weekendDaysWorked" to weekendDaysWorked.coerceIn(0, 31),
                "holidaysWorked" to holidaysWorked.coerceIn(0, 31),
                "paymentRef" to paymentRef.trim().take(120),
                "status" to status.code,
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            val targetRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
            path = targetRef.path
            val batch = db.batch()
            if (existingId.isNullOrBlank()) {
                payload["userId"] = uid
                payload["createdAt"] = ts
                batch.set(targetRef, payload)
            } else {
                batch.update(targetRef, payload)
            }
            if (status == PayrollStatus.PAGADA && netPay > 0.0) {
                val accId = com.kalpe.app.data.util.SafeDeletionPolicy.payrollPaymentAccountingId(targetRef.id)
                val entryDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                batch.set(
                    root(uid).collection("accounting_entries").document(accId),
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "entryDate" to entryDate,
                        "entryType" to "EGRESO",
                        "category" to "Nómina y Personal",
                        "concept" to "Pago nómina ${workerName.trim()} ($periodLabel)".take(200),
                        "documentRef" to paymentRef.trim().ifBlank { targetRef.id.take(16) }.take(60),
                        "paymentMethod" to "TRANSFERENCIA_BS",
                        "amountUsd" to netPay,
                        "bcvRate" to bcvRate.coerceAtLeast(1.0),
                        "linkedServiceId" to targetRef.id.take(128),
                        "notes" to "Asiento automático desde Nómina • ${settlementReason.label}".take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun voidPayrollRecord(
        record: PayrollRecord,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(record.statusEnum() != PayrollStatus.ANULADA) { "Este recibo de nómina ya está anulado." }
        val cleanReason = reason.trim().take(240)
        require(cleanReason.length >= 3) { "Indica el motivo de la anulación (mínimo 3 caracteres)." }

        val r = root(uid)
        val ts = FieldValue.serverTimestamp()
        val updatedNotes = buildString {
            if (record.notes.isNotBlank()) append(record.notes.trim()).append(" • ")
            append("ANULADA: $cleanReason")
        }.take(300)
        val batch = db.batch()
        batch.update(
            r.collection("payroll_records").document(record.id),
            mapOf(
                "status" to PayrollStatus.ANULADA.code,
                "voidReason" to cleanReason,
                "notes" to updatedNotes,
                "updatedAt" to ts
            )
        )
        batch.set(
            r.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to record.companyId,
                "module" to "NOMINA_RRHH",
                "action" to "ANULACION",
                "documentRef" to record.periodLabel.take(60),
                "summary" to "Anulado recibo de nómina de ${record.workerName} (${record.periodLabel}): $cleanReason".take(240),
                "actorName" to actorName.take(100).ifBlank { "Recursos Humanos" },
                "actorRole" to actorRole.trim().uppercase(java.util.Locale.ROOT).ifBlank { "RRHH" },
                "createdAt" to ts
            )
        )
        if (record.statusEnum() == PayrollStatus.PAGADA && record.netPayUsd > 0.0) {
            val revId = com.kalpe.app.data.util.SafeDeletionPolicy.payrollVoidReversalAccountingId(record.id)
            val revDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            batch.set(
                r.collection("accounting_entries").document(revId),
                mapOf(
                    "userId" to uid,
                    "companyId" to record.companyId,
                    "entryDate" to revDate,
                    "entryType" to "INGRESO",
                    "category" to "Reverso Nómina",
                    "concept" to "Reverso por anulación nómina ${record.workerName} (${record.periodLabel})".take(200),
                    "documentRef" to record.paymentRef.ifBlank { record.id.take(16) }.take(60),
                    "paymentMethod" to "TRANSFERENCIA_BS",
                    "amountUsd" to record.netPayUsd,
                    "bcvRate" to record.bcvRate.coerceAtLeast(1.0),
                    "linkedServiceId" to record.id.take(128),
                    "notes" to "Reverso contable automático: $cleanReason".take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "payroll_records/${record.id}")
        Result.failure(e)
    }

    suspend fun deletePayrollRecord(recordId: String): Result<Unit> = deleteDoc("payroll_records", recordId)

    suspend fun saveRecruitmentCandidate(
        existingId: String?,
        companyId: String,
        fullName: String,
        cedula: String,
        phone: String,
        email: String,
        targetRole: String,
        targetWorkCenter: String,
        stage: CandidateStage,
        interviewNotes: String,
        salaryExpectationUsd: Double,
        address: String = "",
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        decisionReason: String = "",
        interviewDate: String = "",
        technicalTestScore: Int = 0,
        technicalTestNotes: String = "",
        medicalExamStatus: String = "PENDIENTE",
        medicalExamNotes: String = "",
        declaredShirtSize: String = "M",
        declaredPantsSize: String = "32",
        declaredBootSize: String = "40",
        fittedShirtSize: String = "",
        fittedPantsSize: String = "",
        fittedBootSize: String = "",
        uniformCondition: String = "NUEVO",
        uniformRequestedToWarehouse: Boolean = false
    ): Result<Unit> {
        var path = "recruitment_candidates"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(fullName.trim().length >= 2) { "Indica el nombre del candidato." }
            require(targetRole.trim().length >= 2) { "Indica el cargo o vacante." }
            val geo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                explicitLat = latitude,
                explicitLng = longitude,
                address = address,
                name = fullName
            )
            val col = root(uid).collection("recruitment_candidates")
            val ts = FieldValue.serverTimestamp()
            val cleanCondition = when (uniformCondition.trim().uppercase(Locale.ROOT)) {
                "USADO", "UM24" -> "USADO"
                else -> "NUEVO"
            }
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "fullName" to fullName.trim().take(120),
                "cedula" to cedula.trim().take(30),
                "phone" to phone.trim().take(40),
                "email" to email.trim().take(120),
                "address" to address.trim().take(250),
                "latitude" to geo.latitude,
                "longitude" to geo.longitude,
                "targetRole" to targetRole.trim().take(100),
                "targetWorkCenter" to targetWorkCenter.trim().take(120),
                "stage" to stage.code,
                "interviewNotes" to interviewNotes.trim().take(600),
                "decisionReason" to decisionReason.trim().take(400),
                "interviewDate" to interviewDate.trim().take(30),
                "salaryExpectationUsd" to salaryExpectationUsd.coerceAtLeast(0.0),
                "technicalTestScore" to technicalTestScore.coerceIn(0, 100),
                "technicalTestNotes" to technicalTestNotes.trim().take(300),
                "medicalExamStatus" to medicalExamStatus.trim().ifBlank { "PENDIENTE" }.take(30),
                "medicalExamNotes" to medicalExamNotes.trim().take(300),
                "declaredShirtSize" to declaredShirtSize.trim().take(12),
                "declaredPantsSize" to declaredPantsSize.trim().take(12),
                "declaredBootSize" to declaredBootSize.trim().take(12),
                "fittedShirtSize" to fittedShirtSize.trim().take(12),
                "fittedPantsSize" to fittedPantsSize.trim().take(12),
                "fittedBootSize" to fittedBootSize.trim().take(12),
                "uniformCondition" to cleanCondition,
                "uniformRequestedToWarehouse" to uniformRequestedToWarehouse,
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecruitmentCandidate(candidateId: String): Result<Unit> =
        deleteDoc("recruitment_candidates", candidateId)

    // --- 2. OPERACIONES Y LIDERES DE PROYECTO ---

    suspend fun saveOperationSupervision(
        existingId: String?,
        companyId: String,
        leaderName: String,
        leaderPhone: String,
        clientId: String,
        clientName: String,
        reportDate: String,
        shift: String,
        assignedOperators: Int,
        presentOperators: Int,
        serviceStatus: SupervisionStatus,
        checklistSummary: String,
        incidents: String,
        actionsTaken: String
    ): Result<Unit> {
        var path = "operation_supervisions"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(leaderName.trim().length >= 2) { "Indica el nombre del líder de proyecto." }
            require(clientName.trim().length >= 2) { "Indica el servicio o cliente." }
            val col = root(uid).collection("operation_supervisions")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "leaderName" to leaderName.trim().take(100),
                "leaderPhone" to leaderPhone.trim().take(40),
                "clientId" to clientId.take(128),
                "clientName" to clientName.trim().take(120),
                "reportDate" to reportDate.trim().ifBlank { "2026-01-01" }.take(30),
                "shift" to shift.trim().ifBlank { "Diurno" }.take(30),
                "assignedOperators" to assignedOperators.coerceIn(0, 5000),
                "presentOperators" to presentOperators.coerceIn(0, 5000),
                "serviceStatus" to serviceStatus.code,
                "checklistSummary" to checklistSummary.trim().take(400),
                "incidents" to incidents.trim().take(400),
                "actionsTaken" to actionsTaken.trim().take(400),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOperationSupervision(reportId: String): Result<Unit> =
        deleteDoc("operation_supervisions", reportId)

    // --- 3. VENTAS, LICITACIONES Y PROPUESTAS ---

    suspend fun saveSalesOpportunity(
        existingId: String?,
        companyId: String,
        proposalCode: String,
        clientName: String,
        contactName: String,
        contactPhone: String,
        opportunityType: SalesOpportunityType,
        stage: SalesStage,
        estimatedAmountUsd: Double,
        monthlyRecurringUsd: Double,
        probabilityPercent: Int,
        expectedCloseDate: String,
        scopeDescription: String,
        notes: String,
        items: List<com.kalpe.app.data.model.ErpLineItem> = emptyList(),
        linkedRfqId: String = "",
        linkedRfqCode: String = "",
        billingNotified: Boolean = false,
        warehouseNotified: Boolean = false,
        transportNotified: Boolean = false,
        recruitmentNotified: Boolean = false,
        costBaseUsd: Double = 0.0,
        marginPercent: Double = 30.0,
        pricingMode: String = "AUTO_MARGIN",
        linkedQuoteTitle: String = "",
        selectedSupplierName: String = "",
        clientId: String = "",
        clientRif: String = "",
        clientLegalName: String = "",
        clientAddress: String = "",
        clientMapsUrl: String = "",
        corporateEmails: List<String> = emptyList(),
        contacts: List<com.kalpe.app.data.model.DirectoryContact> = emptyList(),
        paymentTerms: String = ""
    ): Result<Unit> {
        var path = "sales_opportunities"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(clientName.trim().length >= 2) { "Indica el nombre del cliente o prospecto." }
            val cleanCode = proposalCode.trim().ifBlank { "PROP-${System.currentTimeMillis() % 10000}" }.take(40)
            val cleanPricingMode = if (pricingMode.equals("MANUAL_PRICE", ignoreCase = true)) "MANUAL_PRICE" else "AUTO_MARGIN"
            val cleanContacts = contacts.take(30).filter {
                it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank()
            }
            val cleanEmails = (corporateEmails + cleanContacts.map { it.email })
                .map { it.trim().lowercase() }
                .filter { it.contains("@") }
                .distinct()
                .take(15)
            val resolvedContactName = contactName.trim().ifBlank {
                cleanContacts.firstOrNull { it.isPrimary }?.name ?: cleanContacts.firstOrNull()?.name.orEmpty()
            }.take(100)
            val resolvedContactPhone = contactPhone.trim().ifBlank {
                cleanContacts.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
            }.take(40)
            val col = root(uid).collection("sales_opportunities")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "proposalCode" to cleanCode,
                "clientName" to clientName.trim().take(120),
                "contactName" to resolvedContactName,
                "contactPhone" to resolvedContactPhone,
                "opportunityType" to opportunityType.code,
                "stage" to stage.code,
                "estimatedAmountUsd" to estimatedAmountUsd.coerceAtLeast(0.0),
                "monthlyRecurringUsd" to monthlyRecurringUsd.coerceAtLeast(0.0),
                "probabilityPercent" to probabilityPercent.coerceIn(0, 100),
                "expectedCloseDate" to expectedCloseDate.trim().take(30),
                "scopeDescription" to scopeDescription.trim().take(500),
                "items" to items.take(100).map { it.toMap() },
                "linkedRfqId" to linkedRfqId.trim().take(128),
                "linkedRfqCode" to linkedRfqCode.trim().take(60),
                "costBaseUsd" to costBaseUsd.coerceAtLeast(0.0),
                "marginPercent" to marginPercent.coerceIn(-100.0, 10000.0),
                "pricingMode" to cleanPricingMode,
                "linkedQuoteTitle" to linkedQuoteTitle.trim().take(120),
                "selectedSupplierName" to selectedSupplierName.trim().take(100),
                "clientId" to clientId.trim().take(128),
                "clientRif" to clientRif.trim().uppercase().take(30),
                "clientLegalName" to clientLegalName.trim().take(160),
                "clientAddress" to clientAddress.trim().take(300),
                "clientMapsUrl" to clientMapsUrl.trim().take(350),
                "corporateEmails" to cleanEmails,
                "contacts" to cleanContacts.map { it.toMap() },
                "paymentTerms" to paymentTerms.trim().take(80),
                "billingNotified" to billingNotified,
                "warehouseNotified" to warehouseNotified,
                "transportNotified" to transportNotified,
                "recruitmentNotified" to recruitmentNotified,
                "notes" to notes.trim().take(400),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSalesOpportunity(oppId: String): Result<Unit> =
        deleteDoc("sales_opportunities", oppId)

    // --- 4. CONTABILIDAD / FLUJO DE CAJA ---

    suspend fun saveAccountingEntry(
        existingId: String?,
        companyId: String,
        entryDate: String,
        entryType: AccountingEntryType,
        category: String,
        concept: String,
        documentRef: String,
        paymentMethod: PaymentInstrument,
        amountUsd: Double,
        bcvRate: Double,
        linkedServiceId: String,
        notes: String
    ): Result<Unit> {
        var path = "accounting_entries"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(concept.trim().length >= 2) { "Indica el concepto del asiento." }
            require(amountUsd > 0.0) { "El monto debe ser mayor a 0." }
            val col = root(uid).collection("accounting_entries")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "entryDate" to entryDate.trim().ifBlank { "2026-01-01" }.take(30),
                "entryType" to entryType.code,
                "category" to category.trim().ifBlank { "Servicios" }.take(80),
                "concept" to concept.trim().take(200),
                "documentRef" to documentRef.trim().take(60),
                "paymentMethod" to paymentMethod.code,
                "amountUsd" to amountUsd,
                "bcvRate" to bcvRate.coerceAtLeast(1.0),
                "linkedServiceId" to linkedServiceId.take(128),
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountingEntry(entryId: String): Result<Unit> =
        deleteDoc("accounting_entries", entryId)

    // --- 5. MOBILIARIO Y EQUIPOS DE EMPRESA (ACTIVOS FIJOS CONTABLES) ---

    suspend fun saveCompanyFixedAsset(
        existingId: String?,
        companyId: String,
        assetCode: String,
        name: String,
        category: String,
        locationArea: String,
        assignedResponsible: String,
        brandModelSerial: String,
        acquisitionDate: String,
        acquisitionCostUsd: Double,
        status: FixedAssetStatus,
        notes: String
    ): Result<Unit> {
        var path = "company_fixed_assets"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(name.trim().length >= 2) { "Indica el nombre o descripción del bien." }
            val cleanCategory = category.trim().ifBlank { "Mobiliario de Oficina" }.take(80)
            require(cleanCategory.length >= 2) { "Indica una categoría válida." }
            val cleanLocation = locationArea.trim().ifBlank { "Oficina Principal" }.take(120)
            val prefix = if (cleanCategory.contains("equipo", ignoreCase = true) ||
                cleanCategory.contains("comput", ignoreCase = true) ||
                cleanCategory.contains("tecnolog", ignoreCase = true) ||
                cleanCategory.contains("herram", ignoreCase = true)
            ) "EQP" else "MOB"
            val cleanCode = assetCode.trim()
                .ifBlank { "$prefix-${(System.currentTimeMillis() % 10000).toString().padStart(3, '0')}" }
                .uppercase(java.util.Locale.ROOT)
                .take(40)
            val col = root(uid).collection("company_fixed_assets")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "assetCode" to cleanCode,
                "name" to name.trim().take(160),
                "category" to cleanCategory,
                "locationArea" to cleanLocation,
                "assignedResponsible" to assignedResponsible.trim().take(120),
                "brandModelSerial" to brandModelSerial.trim().take(160),
                "acquisitionDate" to acquisitionDate.trim().take(30),
                "acquisitionCostUsd" to acquisitionCostUsd.coerceIn(0.0, 100_000_000.0),
                "status" to status.code,
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCompanyFixedAsset(assetId: String): Result<Unit> =
        deleteDoc("company_fixed_assets", assetId)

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
