package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.importer.ParsedDotationRow
import com.kalpe.app.data.importer.ParsedProductRow
import com.kalpe.app.data.importer.ParsedSupplierPriceRow
import com.kalpe.app.data.importer.ParsedSupplierRow
import com.kalpe.app.data.model.AssignedWorkerRef
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DirectoryContact
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.QuoteBatchMode
import com.kalpe.app.data.model.QuoteDraftDocument
import com.kalpe.app.data.model.QuoteDraftItemPayload
import com.kalpe.app.data.model.QuoteDraftStatus
import com.kalpe.app.data.model.ReturnLineClosure
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.WorkspaceSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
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
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ErpRepository private constructor(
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
    private val specialServicesRepo by lazy { SpecialServicesRepository(dbProvider, workspaceSession) }
    private val batchImportRepo by lazy { BatchImportRepository(dbProvider, workspaceSession) }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder al ERP.")

    private fun userRoot(uid: String) = workspaceSession.resolveRoot(db, uid)

    private fun <T> observeSubcollection(
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
        flow {
            val uid = requireUserId()
            val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/$subcollection"
            emitAll(
                workspaceSession.resolveRoot(db, uid, wsId).collection(subcollection)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(ex, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }.flowOn(Dispatchers.IO)

    fun observeSettings(): Flow<WorkspaceSettings?> = workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
        flow {
            val uid = requireUserId()
            val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/settings/global"
            emitAll(
                workspaceSession.resolveRoot(db, uid, wsId).collection("settings").document("global")
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(WorkspaceSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(ex, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun <T> observeBoundedSubcollection(
        subcollection: String,
        clazz: Class<T>,
        pageSize: Long = 40L
    ): Flow<List<T>> = workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
        flow {
            val uid = requireUserId()
            val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/$subcollection"
            emitAll(
                workspaceSession.resolveRoot(db, uid, wsId)
                    .collection(subcollection)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(ex, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }.flowOn(Dispatchers.IO)

    fun observeCompanies(): Flow<List<Company>> = observeSubcollection("companies", Company::class.java)
    fun observeProducts(): Flow<List<Product>> = observeSubcollection("products", Product::class.java)
    fun observeSuppliers(): Flow<List<Supplier>> = observeSubcollection("suppliers", Supplier::class.java)
    fun observeClients(): Flow<List<ClientSite>> = observeSubcollection("clients", ClientSite::class.java)
    fun observeKardex(pageSize: Long = 40L): Flow<List<KardexMovement>> =
        observeBoundedSubcollection("kardex", KardexMovement::class.java, pageSize)
    fun observeDeliveryNotes(pageSize: Long = 40L): Flow<List<DeliveryNote>> =
        observeBoundedSubcollection("delivery_notes", DeliveryNote::class.java, pageSize)
    fun observePurchaseRequests(): Flow<List<PurchaseRequest>> = observeSubcollection("purchase_requests", PurchaseRequest::class.java)
    fun observeSupplierPrices(): Flow<List<SupplierPriceEntry>> = observeSubcollection("supplier_prices", SupplierPriceEntry::class.java)
    fun observeClientDotations(): Flow<List<ClientDotationItem>> = observeSubcollection("client_dotations", ClientDotationItem::class.java)
    fun observeSpecialServices(): Flow<List<SpecialService>> = observeSubcollection("special_services", SpecialService::class.java)
    fun observeSpecialServiceInventory(): Flow<List<SpecialServiceInventoryItem>> = observeSubcollection("special_service_inventory", SpecialServiceInventoryItem::class.java)
    fun observeQuoteDrafts(): Flow<List<QuoteDraftDocument>> = observeSubcollection("quote_drafts", QuoteDraftDocument::class.java)

    /**
     * Checks the current dataVersion stored in settings/global for a specific workspace.
     */
    suspend fun getWorkspaceDataVersion(workspaceId: String): String? {
        return try {
            val ref = db.collection("workspaces").document(workspaceId)
                .collection("settings").document("global")
            val snap = ref.get().await()
            if (!snap.exists()) null else snap.getString("dataVersion").orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Populates a workspace with the 100% fictional Demo Kálpe dataset ONLY when explicitly chosen.
     */
    suspend fun loadDemoSampleIntoWorkspace(
        workspaceId: String,
        onStatus: (String) -> Unit = {}
    ): Result<com.kalpe.app.data.seed.DemoSampleDataLoader.LoadSummary> {
        val path = "workspaces/$workspaceId"
        return try {
            val uid = requireUserId()
            val root = db.collection("workspaces").document(workspaceId)
            val summary = com.kalpe.app.data.seed.DemoSampleDataLoader.loadDemoSampleProject(
                db = db,
                root = root,
                uid = uid,
                onStatus = onStatus
            )
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Initializes a brand-new completely empty project, optionally creating the user's first company.
     */
    suspend fun hasAnyCompanyInWorkspace(workspaceId: String): Boolean {
        return try {
            requireUserId()
            val snap = db.collection("workspaces").document(workspaceId)
                .collection("companies")
                .limit(1)
                .get()
                .await()
            !snap.isEmpty
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            true // Do not destructively overwrite on transient network error
        }
    }

    suspend fun initializeBlankProjectWorkspace(
        workspaceId: String,
        projectName: String = "Mi Empresa",
        firstCompanyName: String? = null,
        firstCompanyShortName: String? = null,
        firstCompanyRif: String? = null,
        industryProfile: String? = null,
        enabledModules: List<String>? = null
    ): Result<Unit> {
        val path = "workspaces/$workspaceId/settings/global"
        return try {
            val uid = requireUserId()
            val root = db.collection("workspaces").document(workspaceId)
            com.kalpe.app.data.seed.DemoSampleDataLoader.initializeBlankProject(
                db = db,
                root = root,
                uid = uid,
                projectName = projectName,
                firstCompanyName = firstCompanyName,
                firstCompanyShortName = firstCompanyShortName,
                firstCompanyRif = firstCompanyRif,
                industryProfile = industryProfile,
                enabledModules = enabledModules
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureInitialWorkspaceSeed(actorName: String): Result<Unit> {
        var path = "users/unknown/settings/global"
        return try {
            val uid = requireUserId()
            val root = userRoot(uid)
            val settingsRef = root.collection("settings").document("global")
            path = settingsRef.path
            val existing = settingsRef.get().await()
            if (existing.exists()) return Result.success(Unit)

            com.kalpe.app.data.seed.DemoSampleDataLoader.initializeBlankProject(
                db = db,
                root = root,
                uid = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBcvRate(
        newRate: Double,
        syncDateIso: String = "",
        sourceLabel: String = "Manual"
    ): Result<Unit> {
        var path = "users/unknown/settings/global"
        return try {
            val uid = requireUserId()
            require(newRate > 0.0 && newRate <= 1_000_000.0) { "La tasa BCV debe ser mayor a 0." }
            val ref = userRoot(uid).collection("settings").document("global")
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "bcvRate" to newRate,
                "bcvSource" to sourceLabel.trim().ifBlank { "Manual" }.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (syncDateIso.isNotBlank()) {
                updates["bcvLastSyncDate"] = syncDateIso.trim().take(30)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setActiveCompany(companyId: String): Result<Unit> {
        var path = "users/unknown/settings/global"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank() && companyId.length <= 128) { "Empresa inválida." }
            val ref = userRoot(uid).collection("settings").document("global")
            path = ref.path
            ref.update(mapOf("activeCompanyId" to companyId, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomCategories(
        customStockCategories: List<String>? = null,
        customMachineryCategories: List<String>? = null
    ): Result<Unit> {
        var path = "users/unknown/settings/global"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("settings").document("global")
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (customStockCategories != null) {
                updates["customStockCategories"] = customStockCategories
                    .map { it.trim().take(72) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .take(40)
            }
            if (customMachineryCategories != null) {
                updates["customMachineryCategories"] = customMachineryCategories
                    .map { it.trim().take(72) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .take(40)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCompany(
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        mapsUrl: String = "",
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String = "",
        pdfHeaderNote: String = "",
        pdfFooterNote: String = "",
        pdfDeliveryIntro: String = "",
        pdfMachineryIntro: String = "",
        industryProfile: String? = null,
        enabledModules: List<String>? = null,
        posBusinessSubtype: String? = null,
        posEnableTablesAndKds: Boolean? = null,
        posAutoDeductBom: Boolean? = null,
        posAllowNegativeStockOverride: Boolean? = null,
        posThermalPaperWidthMm: Int? = null
    ): Result<String> {
        var path = "users/unknown/companies"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            val cleanShort = shortName.trim().take(30)
            val cleanRif = rif.trim().uppercase(Locale.ROOT).take(30)
            require(cleanName.length >= 2) { "Razón social requerida (mín. 2 caracteres)." }
            require(cleanShort.length >= 2) { "Nombre corto requerido (mín. 2 caracteres)." }
            require(cleanRif.length >= 4) { "RIF requerido (mín. 4 caracteres)." }

            val pct = if (!withholdingAgent) 0 else if (withholdingPercent == 100) 100 else 75
            val resolvedGeo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                mapsUrl = mapsUrl,
                address = fiscalAddress,
                name = cleanShort
            )
            val ref = userRoot(uid).collection("companies").document()
            path = ref.path
            val ts = FieldValue.serverTimestamp()
            val compPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to cleanName,
                "shortName" to cleanShort,
                "rif" to cleanRif,
                "fiscalAddress" to fiscalAddress.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to resolvedGeo.latitude,
                "longitude" to resolvedGeo.longitude,
                "withholdingAgent" to withholdingAgent,
                "withholdingPercent" to pct,
                "warehouseName" to warehouseName.trim().ifBlank { "Almacén Principal" }.take(80),
                "prefixOc" to prefixOc.trim().ifBlank { "OC" }.uppercase(Locale.ROOT).take(12),
                "prefixNe" to prefixNe.trim().ifBlank { "NE" }.uppercase(Locale.ROOT).take(12),
                "nextNeNumber" to 1,
                "nextOcNumber" to 1,
                "customLogoBase64" to customLogoBase64.take(245000),
                "pdfHeaderNote" to pdfHeaderNote.trim().take(300),
                "pdfFooterNote" to pdfFooterNote.trim().take(300),
                "pdfDeliveryIntro" to pdfDeliveryIntro.trim().take(600),
                "pdfMachineryIntro" to pdfMachineryIntro.trim().take(600),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            val cleanProfile = industryProfile?.trim()?.takeIf {
                it in setOf("SERVICIOS_MANTENIMIENTO", "MANUFACTURA_QUIMICA", "ALIMENTOS_BEBIDAS", "DISTRIBUIDORA_DSD", "COMERCIO_HORECA", "MULTIGIRO")
            }
            if (cleanProfile != null) compPayload["industryProfile"] = cleanProfile
            val cleanMods = enabledModules?.map { it.trim() }?.filter { it.isNotBlank() }?.take(20)
            if (!cleanMods.isNullOrEmpty()) compPayload["enabledModules"] = cleanMods
            val cleanSubtype = posBusinessSubtype?.trim()?.takeIf {
                it in setOf("", "LICORERIA_BODEGON", "CAFETERIA_RESTAURANTE", "PANADERIA_PASTELERIA", "COMERCIO_RAPIDO")
            }
            if (cleanSubtype != null) compPayload["posBusinessSubtype"] = cleanSubtype
            if (posEnableTablesAndKds != null) compPayload["posEnableTablesAndKds"] = posEnableTablesAndKds
            if (posAutoDeductBom != null) compPayload["posAutoDeductBom"] = posAutoDeductBom
            if (posAllowNegativeStockOverride != null) compPayload["posAllowNegativeStockOverride"] = posAllowNegativeStockOverride
            if (posThermalPaperWidthMm != null) {
                compPayload["posThermalPaperWidthMm"] = if (posThermalPaperWidthMm == 58) 58 else 80
            }
            ref.set(compPayload).await()

            // Auto-activate this company if settings/global is missing or has no activeCompanyId yet.
            runCatching {
                val settingsRef = userRoot(uid).collection("settings").document("global")
                val settingsSnap = settingsRef.get().await()
                if (!settingsSnap.exists()) {
                    settingsRef.set(
                        mapOf(
                            "userId" to uid,
                            "bcvRate" to com.kalpe.app.data.seed.DemoSampleDataLoader.DEFAULT_BCV_RATE,
                            "activeCompanyId" to ref.id,
                            "seeded" to true,
                            "dataVersion" to com.kalpe.app.data.seed.DemoSampleDataLoader.BLANK_DATA_VERSION,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    ).await()
                } else if (settingsSnap.getString("activeCompanyId").isNullOrBlank()) {
                    settingsRef.update(
                        mapOf(
                            "activeCompanyId" to ref.id,
                            "updatedAt" to ts
                        )
                    ).await()
                }
            }

            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCompany(
        companyId: String,
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        mapsUrl: String = "",
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String? = null,
        pdfHeaderNote: String? = null,
        pdfFooterNote: String? = null,
        pdfDeliveryIntro: String? = null,
        pdfMachineryIntro: String? = null,
        industryProfile: String? = null,
        enabledModules: List<String>? = null,
        posBusinessSubtype: String? = null,
        posEnableTablesAndKds: Boolean? = null,
        posAutoDeductBom: Boolean? = null,
        posAllowNegativeStockOverride: Boolean? = null,
        posThermalPaperWidthMm: Int? = null
    ): Result<Unit> {
        var path = "users/unknown/companies/$companyId"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa inválida." }
            val cleanName = name.trim().take(120)
            val cleanShort = shortName.trim().take(30)
            val cleanRif = rif.trim().uppercase(Locale.ROOT).take(30)
            require(cleanName.length >= 2) { "Razón social requerida (mín. 2 caracteres)." }
            require(cleanShort.length >= 2) { "Nombre corto requerido (mín. 2 caracteres)." }
            require(cleanRif.length >= 4) { "RIF requerido (mín. 4 caracteres)." }

            val pct = if (!withholdingAgent) 0 else if (withholdingPercent == 100) 100 else 75
            val resolvedGeo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                mapsUrl = mapsUrl,
                address = fiscalAddress,
                name = cleanShort
            )
            val ref = userRoot(uid).collection("companies").document(companyId)
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "shortName" to cleanShort,
                "rif" to cleanRif,
                "fiscalAddress" to fiscalAddress.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to resolvedGeo.latitude,
                "longitude" to resolvedGeo.longitude,
                "withholdingAgent" to withholdingAgent,
                "withholdingPercent" to pct,
                "warehouseName" to warehouseName.trim().ifBlank { "Almacén Principal" }.take(80),
                "prefixOc" to prefixOc.trim().ifBlank { "OC" }.uppercase(Locale.ROOT).take(12),
                "prefixNe" to prefixNe.trim().ifBlank { "NE" }.uppercase(Locale.ROOT).take(12),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (customLogoBase64 != null) payload["customLogoBase64"] = customLogoBase64.take(245000)
            if (pdfHeaderNote != null) payload["pdfHeaderNote"] = pdfHeaderNote.trim().take(300)
            if (pdfFooterNote != null) payload["pdfFooterNote"] = pdfFooterNote.trim().take(300)
            if (pdfDeliveryIntro != null) payload["pdfDeliveryIntro"] = pdfDeliveryIntro.trim().take(600)
            if (pdfMachineryIntro != null) payload["pdfMachineryIntro"] = pdfMachineryIntro.trim().take(600)
            val cleanProfile = industryProfile?.trim()?.takeIf {
                it in setOf("SERVICIOS_MANTENIMIENTO", "MANUFACTURA_QUIMICA", "ALIMENTOS_BEBIDAS", "DISTRIBUIDORA_DSD", "COMERCIO_HORECA", "MULTIGIRO")
            }
            if (cleanProfile != null) payload["industryProfile"] = cleanProfile
            if (enabledModules != null) {
                val cleanMods = enabledModules.map { it.trim() }.filter { it.isNotBlank() }.take(20)
                if (cleanMods.isNotEmpty()) payload["enabledModules"] = cleanMods
            }
            val cleanSubtype = posBusinessSubtype?.trim()?.takeIf {
                it in setOf("", "LICORERIA_BODEGON", "CAFETERIA_RESTAURANTE", "PANADERIA_PASTELERIA", "COMERCIO_RAPIDO")
            }
            if (cleanSubtype != null) payload["posBusinessSubtype"] = cleanSubtype
            if (posEnableTablesAndKds != null) payload["posEnableTablesAndKds"] = posEnableTablesAndKds
            if (posAutoDeductBom != null) payload["posAutoDeductBom"] = posAutoDeductBom
            if (posAllowNegativeStockOverride != null) payload["posAllowNegativeStockOverride"] = posAllowNegativeStockOverride
            if (posThermalPaperWidthMm != null) {
                payload["posThermalPaperWidthMm"] = if (posThermalPaperWidthMm == 58) 58 else 80
            }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(
        existingId: String?,
        companyId: String,
        sku: String,
        category: String,
        description: String,
        uom: String,
        ivaPercent: Int,
        averageCostUsd: Double,
        minStock: Double,
        initialStock: Double,
        specs: String,
        industrialExtra: com.kalpe.app.data.industrial.ProductIndustrialExtra? = null
    ): Result<Unit> {
        var path = "users/unknown/products"
        return try {
            val uid = requireUserId()
            val cleanSku = sku.trim().uppercase(Locale.ROOT).take(40)
            val cleanDesc = description.trim().take(160)
            val cleanCat = category.trim().ifBlank { "General" }.take(60)
            val cleanUom = uom.trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(16)
            val cleanIva = if (ivaPercent == 0) 0 else 16
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanSku.isNotEmpty()) { "SKU requerido." }
            require(cleanDesc.length >= 2) { "Descripción requerida." }
            require(averageCostUsd >= 0.0 && minStock >= 0.0 && initialStock >= 0.0) { "Los valores numéricos no pueden ser negativos." }

            val col = userRoot(uid).collection("products")
            val ts = FieldValue.serverTimestamp()
            val extraFields = buildMap<String, Any> {
                if (industrialExtra != null) {
                    if (industrialExtra.itemClass.isNotBlank()) put("itemClass", industrialExtra.itemClass.trim().take(32))
                    if (industrialExtra.baseUom.isNotBlank()) put("baseUom", industrialExtra.baseUom.trim().uppercase(Locale.ROOT).take(16))
                    if (industrialExtra.purchaseUom.isNotBlank()) put("purchaseUom", industrialExtra.purchaseUom.trim().uppercase(Locale.ROOT).take(16))
                    if (industrialExtra.purchaseToBaseFactor > 0.0) put("purchaseToBaseFactor", industrialExtra.purchaseToBaseFactor.coerceIn(0.0001, 1_000_000.0))
                    if (industrialExtra.salesUom.isNotBlank()) put("salesUom", industrialExtra.salesUom.trim().uppercase(Locale.ROOT).take(16))
                    if (industrialExtra.salesToBaseFactor > 0.0) put("salesToBaseFactor", industrialExtra.salesToBaseFactor.coerceIn(0.0001, 1_000_000.0))
                    if (industrialExtra.unitWeightKg >= 0.0) put("unitWeightKg", industrialExtra.unitWeightKg.coerceIn(0.0, 100_000.0))
                    put("requiresBatchControl", industrialExtra.requiresBatchControl)
                    put("requiresColdChain", industrialExtra.requiresColdChain)
                    if (industrialExtra.msdsUrl.isNotBlank()) put("msdsUrl", industrialExtra.msdsUrl.trim().take(600))
                    if (industrialExtra.hazardClass.isNotBlank()) put("hazardClass", industrialExtra.hazardClass.trim().take(40))
                    if (industrialExtra.sanitaryRegNo.isNotBlank()) put("sanitaryRegNo", industrialExtra.sanitaryRegNo.trim().take(80))
                }
            }
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                val map = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "companyId" to companyId,
                    "sku" to cleanSku,
                    "category" to cleanCat,
                    "description" to cleanDesc,
                    "uom" to cleanUom,
                    "ivaPercent" to cleanIva,
                    "averageCostUsd" to averageCostUsd,
                    "minStock" to minStock,
                    "currentStock" to initialStock,
                    "specs" to specs.trim().take(200),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
                map.putAll(extraFields)
                ref.set(map).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                val map = mutableMapOf<String, Any>(
                    "sku" to cleanSku,
                    "category" to cleanCat,
                    "description" to cleanDesc,
                    "uom" to cleanUom,
                    "ivaPercent" to cleanIva,
                    "averageCostUsd" to averageCostUsd,
                    "minStock" to minStock,
                    "specs" to specs.trim().take(200),
                    "updatedAt" to ts
                )
                map.putAll(extraFields)
                ref.update(map).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun importProductsCsv(companyId: String, csvText: String): Result<Int> {
        var path = "users/unknown/products"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Selecciona una empresa primero." }
            val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            require(lines.isNotEmpty()) { "El CSV está vacío." }

            val col = userRoot(uid).collection("products")
            path = col.path
            val batch = db.batch()
            val ts = FieldValue.serverTimestamp()
            var imported = 0

            lines.forEachIndexed { idx, line ->
                val parts = line.split(',', ';').map { it.trim() }
                if (idx == 0 && parts.firstOrNull()?.equals("SKU", ignoreCase = true) == true) return@forEachIndexed
                if (parts.size < 3) return@forEachIndexed

                val sku = parts[0].uppercase(Locale.ROOT).take(40)
                val desc = parts[1].take(160)
                val cat = parts.getOrNull(2).orEmpty().ifBlank { "General" }.take(60)
                val uom = parts.getOrNull(3).orEmpty().ifBlank { "UND" }.uppercase(Locale.ROOT).take(16)
                val cost = parts.getOrNull(4)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val minStk = parts.getOrNull(5)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
                val curStk = parts.getOrNull(6)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val iva = if (parts.getOrNull(7)?.toIntOrNull() == 0) 0 else 16

                if (sku.isNotEmpty() && desc.length >= 2 && imported < 100) {
                    val ref = col.document()
                    batch.set(ref, mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "sku" to sku,
                        "category" to cat,
                        "description" to desc,
                        "uom" to uom,
                        "ivaPercent" to iva,
                        "averageCostUsd" to cost,
                        "minStock" to minStk,
                        "currentStock" to curStk,
                        "specs" to "Importado vía CSV",
                        "createdAt" to ts,
                        "updatedAt" to ts
                    ))
                    imported++
                }
            }
            require(imported > 0) { "No se encontraron filas válidas. Formato: SKU,Descripcion,Rubro,UDM,CostoUSD,StockMin,StockActual,IVA" }
            batch.commit().await()
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSupplier(
        existingId: String?,
        name: String,
        rif: String,
        paymentTerms: String,
        pricesIncludeIva: Boolean,
        minOrderUsd: Double,
        logisticsMode: LogisticsMode,
        fixedFreightUsd: Double,
        corridor: String,
        distanceKm: Double,
        travelMinutes: Int,
        phone: String,
        emails: List<String> = emptyList(),
        address: String = "",
        mapsUrl: String = "",
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        contactName: String = "",
        whatsapp: String = "",
        category: String = "",
        bankDetails: String = "",
        notes: String = "",
        contacts: List<DirectoryContact> = emptyList()
    ): Result<Unit> {
        var path = "users/unknown/suppliers"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            val cleanRif = rif.trim().uppercase(Locale.ROOT).take(30)
            require(cleanName.length >= 2) { "Nombre del proveedor requerido." }
            require(cleanRif.length >= 4) { "RIF del proveedor requerido." }
            val cleanContacts = contacts.take(30).filter {
                it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank()
            }
            val cleanEmails = (emails + cleanContacts.map { it.email })
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.contains("@") }
                .distinct()
                .take(10)
            val resolvedPrimaryContact = contactName.trim().ifBlank {
                cleanContacts.firstOrNull { it.isPrimary }?.name ?: cleanContacts.firstOrNull()?.name.orEmpty()
            }.take(120)
            val resolvedPhone = phone.trim().ifBlank {
                cleanContacts.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
            }.take(40)
            val resolvedGeo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                explicitLat = latitude,
                explicitLng = longitude,
                mapsUrl = mapsUrl,
                address = address,
                name = cleanName
            )

            val col = userRoot(uid).collection("suppliers")
            val ts = FieldValue.serverTimestamp()
            val base = mutableMapOf<String, Any>(
                "name" to cleanName,
                "rif" to cleanRif,
                "paymentTerms" to paymentTerms.trim().ifBlank { "Contado" }.take(50),
                "pricesIncludeIva" to pricesIncludeIva,
                "minOrderUsd" to minOrderUsd.coerceAtLeast(0.0),
                "logisticsMode" to logisticsMode.code,
                "fixedFreightUsd" to fixedFreightUsd.coerceAtLeast(0.0),
                "corridor" to corridor.trim().take(80),
                "distanceKm" to distanceKm.coerceAtLeast(0.0),
                "travelMinutes" to travelMinutes.coerceAtLeast(0),
                "phone" to resolvedPhone,
                "emails" to cleanEmails,
                "address" to address.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to resolvedGeo.latitude,
                "longitude" to resolvedGeo.longitude,
                "contactName" to resolvedPrimaryContact,
                "whatsapp" to whatsapp.trim().take(40),
                "category" to category.trim().take(80),
                "bankDetails" to bankDetails.trim().take(300),
                "notes" to notes.trim().take(500),
                "contacts" to cleanContacts.map { it.toMap() },
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                base["userId"] = uid
                base["createdAt"] = ts
                ref.set(base).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(base).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveClientSite(
        existingId: String?,
        companyId: String,
        name: String,
        address: String,
        contactName: String,
        contactPhone: String,
        dotationSummary: String,
        mapsUrl: String = "",
        active: Boolean = true,
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        assignedLeaderWorkerId: String = "",
        assignedLeaderName: String = "",
        assignedLeaderUid: String = "",
        operatorCount: Int = 0,
        utilityCount: Int = 0,
        vacationerCount: Int = 0,
        uniformType: String = "",
        eppFrequency: String = "SEMESTRAL",
        eppProfileNotes: String = "",
        workStartTime: String = "07:00",
        workEndTime: String = "16:00",
        workDaysPattern: String = "Lun-Vie",
        isInterdiario: Boolean = false,
        visitDurationMinutes: Int = 60,
        rif: String = "",
        legalName: String = "",
        fiscalAddress: String = "",
        corporateEmails: List<String> = emptyList(),
        contacts: List<DirectoryContact> = emptyList(),
        paymentTerms: String = "",
        commercialNotes: String = "",
        salesChannel: String = "",
        priceListId: String = "",
        routeZone: String = "",
        visitDays: List<String> = emptyList(),
        assignedSellerName: String = "",
        creditLimitUsd: Double = 0.0,
        creditDays: Int = 0,
        currentBalanceUsd: Double = 0.0,
        creditBlocked: Boolean = false
    ): Result<Unit> {
        var path = "users/unknown/clients"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanName.length >= 2) { "Nombre de estructura o cliente requerido." }
            val cleanContacts = contacts.take(30).filter {
                it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank()
            }
            val cleanEmails = (corporateEmails + cleanContacts.map { it.email })
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.contains("@") }
                .distinct()
                .take(15)
            val resolvedContactName = contactName.trim().ifBlank {
                cleanContacts.firstOrNull { it.isPrimary }?.name ?: cleanContacts.firstOrNull()?.name.orEmpty()
            }.take(100)
            val resolvedContactPhone = contactPhone.trim().ifBlank {
                cleanContacts.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
            }.take(40)

            val resolvedGeo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                explicitLat = latitude,
                explicitLng = longitude,
                mapsUrl = mapsUrl,
                address = address,
                name = cleanName
            )
            val col = userRoot(uid).collection("clients")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "address" to address.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to resolvedGeo.latitude,
                "longitude" to resolvedGeo.longitude,
                "active" to active,
                "contactName" to resolvedContactName,
                "contactPhone" to resolvedContactPhone,
                "dotationSummary" to dotationSummary.trim().take(300),
                "assignedLeaderWorkerId" to assignedLeaderWorkerId.trim().take(128),
                "assignedLeaderName" to assignedLeaderName.trim().take(120),
                "assignedLeaderUid" to assignedLeaderUid.trim().take(128),
                "operatorCount" to operatorCount.coerceIn(0, 5000),
                "utilityCount" to utilityCount.coerceIn(0, 5000),
                "vacationerCount" to vacationerCount.coerceIn(0, 5000),
                "uniformType" to uniformType.trim().take(120),
                "eppFrequency" to eppFrequency.trim().ifBlank { "SEMESTRAL" }.take(40),
                "eppProfileNotes" to eppProfileNotes.trim().take(300),
                "workStartTime" to workStartTime.trim().ifBlank { "07:00" }.take(16),
                "workEndTime" to workEndTime.trim().ifBlank { "16:00" }.take(16),
                "workDaysPattern" to workDaysPattern.trim().ifBlank { "Lun-Vie" }.take(60),
                "isInterdiario" to isInterdiario,
                "visitDurationMinutes" to visitDurationMinutes.coerceIn(15, 480),
                "rif" to rif.trim().uppercase(Locale.ROOT).take(30),
                "legalName" to legalName.trim().take(160),
                "fiscalAddress" to fiscalAddress.trim().take(300),
                "corporateEmails" to cleanEmails,
                "contacts" to cleanContacts.map { it.toMap() },
                "paymentTerms" to paymentTerms.trim().take(80),
                "commercialNotes" to commercialNotes.trim().take(500),
                "salesChannel" to salesChannel.trim().uppercase(Locale.ROOT).take(40),
                "priceListId" to priceListId.trim().take(128),
                "routeZone" to routeZone.trim().take(80),
                "visitDays" to visitDays.map { it.trim() }.filter { it.isNotEmpty() }.take(7),
                "assignedSellerName" to assignedSellerName.trim().take(100),
                "creditLimitUsd" to creditLimitUsd.coerceAtLeast(0.0),
                "creditDays" to creditDays.coerceIn(0, 365),
                "currentBalanceUsd" to currentBalanceUsd.coerceAtLeast(0.0),
                "creditBlocked" to creditBlocked,
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["companyId"] = companyId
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

    suspend fun recordStockAdjustment(
        product: Product,
        movementType: MovementType,
        quantity: Double,
        documentRef: String,
        notes: String,
        actorName: String
    ): Result<Unit> {
        var path = "users/unknown/kardex"
        return try {
            val uid = requireUserId()
            require(quantity > 0.0) { "La cantidad debe ser mayor a 0." }
            val newStock = if (movementType.inbound) {
                product.currentStock + quantity
            } else {
                require(product.currentStock >= quantity) {
                    "Stock insuficiente para ${product.sku}. Disponible: ${product.currentStock}"
                }
                product.currentStock - quantity
            }

            val root = userRoot(uid)
            val prodRef = root.collection("products").document(product.id)
            val movRef = root.collection("kardex").document()
            path = movRef.path
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(prodRef, mapOf("currentStock" to newStock, "updatedAt" to ts))
            batch.set(movRef, mapOf(
                "userId" to uid,
                "companyId" to product.companyId,
                "productId" to product.id,
                "productSku" to product.sku,
                "productName" to product.description,
                "movementType" to movementType.code,
                "documentRef" to documentRef.trim().ifBlank { "AJ-${System.currentTimeMillis() % 10000}" }.take(60),
                "quantity" to quantity,
                "unitCostUsd" to product.averageCostUsd,
                "resultingStock" to newStock,
                "notes" to notes.trim().take(240),
                "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                "createdAt" to ts
            ))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun emitDeliveryNote(
        company: Company,
        client: ClientSite?,
        receiverName: String,
        carrierName: String,
        dispatcherName: String,
        notes: String,
        items: List<Pair<Product, Double>>,
        bcvRate: Double,
        noteType: DeliveryNoteType = DeliveryNoteType.ENTREGA,
        noteScope: DeliveryNoteScope = DeliveryNoteScope.MATERIALES,
        serviceType: ServiceModality = ServiceModality.FIJO,
        specialServiceName: String = "",
        customClientName: String = "",
        returnReason: String = "",
        referenceNoteCode: String = "",
        workerName: String = "",
        workerCedula: String = "",
        assignedWorkers: List<AssignedWorkerRef> = emptyList(),
        specialServiceId: String = "",
        specialServiceCode: String = "",
        linkedSourceNoteId: String = "",
        specialPoolItems: List<Pair<SpecialServiceInventoryItem, Double>> = emptyList(),
        returnDestinations: Map<String, Pair<String, String>> = emptyMap(),
        allProductsById: Map<String, Product> = emptyMap(),
        allSpecialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap(),
        returnClosures: Map<String, ReturnLineClosure> = emptyMap()
    ): Result<String> {
        var path = "users/unknown/delivery_notes"
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty() || specialPoolItems.isNotEmpty()) {
                "Agrega al menos un producto o material retornable a la nota."
            }
            val isReturn = noteType == DeliveryNoteType.RETORNO
            val cleanReceiver = receiverName.trim().take(100)
            require(cleanReceiver.length >= 2) {
                if (isReturn) "Indica quién entrega o devuelve el material." else "Indica el nombre de quien recibe."
            }
            require(bcvRate > 0.0) { "Tasa BCV inválida." }

            val resolvedClientId = client?.id?.takeIf { it.isNotBlank() } ?: "especial"
            val resolvedClientName = (
                client?.name?.takeIf { it.isNotBlank() }
                    ?: customClientName.trim().takeIf { it.isNotBlank() }
                    ?: specialServiceName.trim()
                ).take(120)
            require(resolvedClientName.length >= 2) { "Selecciona un cliente o indica el cliente/servicio especial." }

            items.forEach { (prod, qty) ->
                val closure = returnClosures[prod.id] ?: returnClosures[prod.sku]
                val closedQty = if (isReturn && closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                if (isReturn && qty <= 0.0) {
                    require(closure?.closedWithoutReturn == true && closedQty > 0.0 && closure.nonReturnReason.trim().length >= 3) {
                        "Indica el motivo de no retorno para cerrar ${prod.description}."
                    }
                } else {
                    require(qty > 0.0) { "Cantidad inválida para ${prod.description}." }
                }
                if (isReturn && closure?.closedWithoutReturn == true) {
                    require(closure.nonReturnReason.trim().length >= 3) {
                        "Indica el motivo de no retorno para ${prod.description}."
                    }
                }
                if (!isReturn) {
                    require(prod.currentStock >= qty) {
                        "Stock insuficiente para ${prod.description}: disponible ${prod.currentStock} vs requerido $qty ${prod.uom}."
                    }
                }
            }
            specialPoolItems.forEach { (sItem, qty) ->
                val closure = returnClosures[sItem.id] ?: returnClosures[sItem.code]
                val closedQty = if (isReturn && closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                if (isReturn && qty <= 0.0) {
                    require(closure?.closedWithoutReturn == true && closedQty > 0.0 && closure.nonReturnReason.trim().length >= 3) {
                        "Indica el motivo de no retorno para cerrar ${sItem.name}."
                    }
                } else {
                    require(qty > 0.0) { "Cantidad inválida para ${sItem.name}." }
                }
                if (isReturn && closure?.closedWithoutReturn == true) {
                    require(closure.nonReturnReason.trim().length >= 3) {
                        "Indica el motivo de no retorno para ${sItem.name}."
                    }
                }
                if (!isReturn) {
                    require(sItem.availableQuantity >= qty) {
                        "Stock insuficiente para ${sItem.name}: disponible ${sItem.availableQuantity} vs requerido $qty ${sItem.uom}."
                    }
                }
            }

            val root = userRoot(uid)
            if (isReturn) {
                require(linkedSourceNoteId.isNotBlank() || referenceNoteCode.isNotBlank()) {
                    "Toda Nota de Retorno debe vincularse a una Nota de Entrega emitida."
                }
                if (linkedSourceNoteId.isNotBlank()) {
                    val srcSnap = root.collection("delivery_notes").document(linkedSourceNoteId.trim()).get().await()
                    val srcNote = srcSnap.toObject(DeliveryNote::class.java)?.copy(id = srcSnap.id)
                    if (srcNote != null) {
                        require(!srcNote.voided() && !srcNote.isReturnNote()) {
                            "La Nota de Entrega origen no es válida para registrar retornos."
                        }
                        val deliveredByKey = mutableMapOf<String, Double>()
                        srcNote.parsedItems().forEach { dItem ->
                            if (dItem.productId.isNotBlank()) {
                                val k = "${if (dItem.isFromSpecialPool()) "SP" else "MN"}|${dItem.productId}"
                                deliveredByKey[k] = (deliveredByKey[k] ?: 0.0) + dItem.quantity
                            }
                            if (dItem.sku.isNotBlank()) {
                                val k = "${if (dItem.isFromSpecialPool()) "SP" else "MN"}|${dItem.sku.trim().uppercase(Locale.ROOT)}"
                                deliveredByKey[k] = (deliveredByKey[k] ?: 0.0) + dItem.quantity
                            }
                        }
                        items.forEach { (prod, qty) ->
                            val closure = returnClosures[prod.id] ?: returnClosures[prod.sku]
                            val closedQty = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                            val maxDelivered = maxOf(
                                deliveredByKey["MN|${prod.id}"] ?: 0.0,
                                deliveredByKey["MN|${prod.sku.trim().uppercase(Locale.ROOT)}"] ?: 0.0
                            )
                            require(maxDelivered > 0.0) {
                                "${prod.description} no pertenece a la Nota de Entrega ${srcNote.controlNumber}."
                            }
                            require(qty + closedQty <= maxDelivered + 0.0001) {
                                "La suma retornada/cerrada de ${prod.description} supera la entregada ($maxDelivered)."
                            }
                        }
                        specialPoolItems.forEach { (sItem, qty) ->
                            val closure = returnClosures[sItem.id] ?: returnClosures[sItem.code]
                            val closedQty = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                            val maxDelivered = maxOf(
                                deliveredByKey["SP|${sItem.id}"] ?: 0.0,
                                deliveredByKey["SP|${sItem.code.trim().uppercase(Locale.ROOT)}"] ?: 0.0
                            )
                            require(maxDelivered > 0.0) {
                                "${sItem.name} no pertenece a la Nota de Entrega ${srcNote.controlNumber}."
                            }
                            require(qty + closedQty <= maxDelivered + 0.0001) {
                                "La suma retornada/cerrada de ${sItem.name} supera la entregada ($maxDelivered)."
                            }
                        }
                    }
                }
            }
            val prefix = when {
                isReturn && noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NR-EPP"
                isReturn && noteScope == DeliveryNoteScope.MIXTO -> "NR-MIX"
                isReturn -> "NR-${company.prefixNe.removePrefix("NE-").ifBlank { "GRL" }}"
                serviceType == ServiceModality.SERVICIO_ESPECIAL && noteScope == DeliveryNoteScope.MIXTO -> "SE-MIX"
                serviceType == ServiceModality.SERVICIO_ESPECIAL -> "SE-${company.prefixNe}"
                serviceType == ServiceModality.SERVICIO_NO_FIJO -> "NF-${company.prefixNe}"
                noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NE-EPP"
                noteScope == DeliveryNoteScope.MIXTO -> "NE-MIX"
                else -> company.prefixNe
            }
            val controlNumber = String.format(Locale.US, "%s-2026-%04d", prefix, company.nextNeNumber)
            val noteRef = root.collection("delivery_notes").document()
            path = noteRef.path
            val ts = FieldValue.serverTimestamp()

            val effectiveWorkers = assignedWorkers
                .filter { it.workerName.isNotBlank() }
                .distinctBy { it.workerId.ifBlank { it.workerName.trim().lowercase(Locale.ROOT) } }
                .ifEmpty {
                    if (workerName.isNotBlank()) {
                        listOf(AssignedWorkerRef(workerName = workerName.trim(), workerCedula = workerCedula.trim()))
                    } else emptyList()
                }
            val resolvedWorkerName = workerName.trim().ifBlank {
                effectiveWorkers.joinToString(", ") { it.workerName }
            }.take(120)
            val resolvedWorkerCedula = workerCedula.trim().ifBlank {
                effectiveWorkers.firstOrNull()?.workerCedula.orEmpty()
            }.take(30)

            val lineItems = items.map { (prod, qty) ->
                val destInfo = returnDestinations[prod.id] ?: returnDestinations[prod.sku]
                val closure = if (isReturn) (returnClosures[prod.id] ?: returnClosures[prod.sku]) else null
                ErpLineItem(
                    productId = prod.id,
                    sku = prod.sku,
                    description = prod.description,
                    uom = prod.uom,
                    quantity = qty,
                    unitCostUsd = prod.averageCostUsd,
                    inventorySource = "MAIN",
                    returnTargetInventory = if (isReturn) (destInfo?.first ?: "MAIN") else "",
                    itemObservation = if (isReturn) (destInfo?.second.orEmpty().trim().take(240)) else "",
                    nonReturnedQty = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0,
                    closedWithoutReturn = closure?.closedWithoutReturn == true,
                    nonReturnReason = if (closure?.closedWithoutReturn == true) closure.nonReturnReason.trim().take(240) else ""
                )
            } + specialPoolItems.map { (sItem, qty) ->
                val destInfo = returnDestinations[sItem.id] ?: returnDestinations[sItem.code]
                val closure = if (isReturn) (returnClosures[sItem.id] ?: returnClosures[sItem.code]) else null
                ErpLineItem(
                    productId = sItem.id,
                    sku = sItem.code,
                    description = "${sItem.name} [Retornable]",
                    uom = sItem.uom,
                    quantity = qty,
                    unitCostUsd = sItem.unitValueUsd,
                    inventorySource = "SPECIAL_POOL",
                    returnTargetInventory = if (isReturn) (destInfo?.first ?: "SPECIAL_POOL") else "",
                    itemObservation = if (isReturn) (destInfo?.second.orEmpty().trim().take(240)) else "",
                    nonReturnedQty = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0,
                    closedWithoutReturn = closure?.closedWithoutReturn == true,
                    nonReturnReason = if (closure?.closedWithoutReturn == true) closure.nonReturnReason.trim().take(240) else ""
                )
            }
            val totalUsd = lineItems.sumOf { it.lineTotalUsd() }

            val batch = db.batch()
            batch.set(noteRef, mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "controlNumber" to controlNumber,
                "noteType" to noteType.code,
                "noteScope" to noteScope.code,
                "serviceType" to serviceType.code,
                "specialServiceName" to specialServiceName.trim().take(160),
                "specialServiceId" to specialServiceId.trim().take(80),
                "specialServiceCode" to specialServiceCode.trim().take(40),
                "linkedSourceNoteId" to linkedSourceNoteId.trim().take(80),
                "returnReason" to returnReason.trim().take(240),
                "referenceNoteCode" to referenceNoteCode.trim().take(40),
                "workerName" to resolvedWorkerName,
                "workerCedula" to resolvedWorkerCedula,
                "assignedWorkers" to effectiveWorkers.take(30).map { it.toMap() },
                "clientId" to resolvedClientId,
                "clientName" to resolvedClientName,
                "receiverName" to cleanReceiver,
                "carrierName" to carrierName.trim().take(100),
                "dispatcherName" to dispatcherName.trim().ifBlank { "Almacén" }.take(100),
                "notes" to notes.trim().take(300),
                "status" to "EMITIDA",
                "voidReason" to "",
                "items" to lineItems.map { it.toMap() },
                "totalUsd" to totalUsd,
                "bcvRateAtIssue" to bcvRate,
                "createdAt" to ts,
                "updatedAt" to ts
            ))

            batch.update(
                root.collection("companies").document(company.id),
                mapOf("nextNeNumber" to (company.nextNeNumber + 1), "updatedAt" to ts)
            )

            items.forEach { (prod, qty) ->
                if (qty <= 0.0001) return@forEach
                val destInfo = returnDestinations[prod.id] ?: returnDestinations[prod.sku]
                val targetPool = if (isReturn) (destInfo?.first ?: "MAIN") else "MAIN"
                val itemObs = if (isReturn) destInfo?.second.orEmpty().trim().take(120) else ""
                if (isReturn && (targetPool.equals("SPECIAL_POOL", true) || targetPool.equals("RETORNABLE", true))) {
                    val existingSpecial = allSpecialInventoryById.values.firstOrNull {
                        it.companyId == company.id && it.code.equals(prod.sku, ignoreCase = true)
                    }
                    if (existingSpecial != null) {
                        val nextTotal = existingSpecial.totalQuantity.coerceAtLeast(existingSpecial.availableQuantity + qty)
                        val nextAvail = existingSpecial.availableQuantity + qty
                        batch.update(
                            root.collection("special_service_inventory").document(existingSpecial.id),
                            mapOf(
                                "totalQuantity" to nextTotal,
                                "availableQuantity" to nextAvail,
                                "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                                "updatedAt" to ts
                            )
                        )
                    } else {
                        val spRef = root.collection("special_service_inventory").document()
                        batch.set(spRef, mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "code" to prod.sku.uppercase(Locale.ROOT).take(40),
                            "name" to prod.description.take(160),
                            "category" to prod.category.ifBlank { "Reutilizable" }.take(80),
                            "uom" to prod.uom.ifBlank { "UND" }.take(20),
                            "totalQuantity" to qty,
                            "availableQuantity" to qty,
                            "unitValueUsd" to prod.averageCostUsd,
                            "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                            "notes" to (if (itemObs.isNotBlank()) "Retornado de $controlNumber: $itemObs" else "Ingresado desde retorno $controlNumber").take(300),
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                    }
                } else {
                    val resultingStock = if (isReturn) {
                        prod.currentStock + qty
                    } else {
                        (prod.currentStock - qty).coerceAtLeast(0.0)
                    }
                    batch.update(
                        root.collection("products").document(prod.id),
                        mapOf("currentStock" to resultingStock, "updatedAt" to ts)
                    )
                    val movRef = root.collection("kardex").document()
                    val kardexNotes = if (isReturn) {
                        buildString {
                            append("Retorno (${noteScope.label}) desde $resolvedClientName")
                            if (referenceNoteCode.isNotBlank()) append(" • Ref: ${referenceNoteCode.trim()}")
                            if (workerName.isNotBlank()) append(" • Trab: ${workerName.trim()}")
                            if (itemObs.isNotBlank()) append(" • Obs: $itemObs")
                            else if (returnReason.isNotBlank()) append(" • ${returnReason.trim()}")
                        }.take(240)
                    } else {
                        buildString {
                            append("Despacho")
                            if (serviceType == ServiceModality.SERVICIO_ESPECIAL) append(" Serv. Especial")
                            if (serviceType == ServiceModality.SERVICIO_NO_FIJO) append(" Serv. No Fijo")
                            if (specialServiceCode.isNotBlank()) append(" (${specialServiceCode.trim()})")
                            if (noteScope == DeliveryNoteScope.EPP_UNIFORMES) append(" EPP/Uniformes")
                            if (noteScope == DeliveryNoteScope.MIXTO) append(" Mixto Prod+EPP")
                            append(" a $resolvedClientName (Recibe: $cleanReceiver)")
                        }.take(240)
                    }
                    batch.set(movRef, mapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "productId" to prod.id,
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to if (isReturn) MovementType.RETORNO.code else MovementType.SALIDA_ENTREGA.code,
                        "documentRef" to controlNumber,
                        "quantity" to qty,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to resultingStock,
                        "notes" to kardexNotes,
                        "actorName" to dispatcherName.ifBlank { "Almacén" }.take(100),
                        "createdAt" to ts
                    ))
                }
            }

            specialPoolItems.forEach { (sItem, qty) ->
                if (qty <= 0.0001) return@forEach
                val destInfo = returnDestinations[sItem.id] ?: returnDestinations[sItem.code]
                val targetPool = if (isReturn) (destInfo?.first ?: "SPECIAL_POOL") else "SPECIAL_POOL"
                val itemObs = if (isReturn) destInfo?.second.orEmpty().trim().take(120) else ""
                if (isReturn && (targetPool.equals("MAIN", true) || targetPool.equals("PRINCIPAL", true))) {
                    val existingProd = allProductsById.values.firstOrNull {
                        it.companyId == company.id && it.sku.equals(sItem.code, ignoreCase = true)
                    }
                    if (existingProd != null) {
                        val resultingStock = existingProd.currentStock + qty
                        batch.update(
                            root.collection("products").document(existingProd.id),
                            mapOf("currentStock" to resultingStock, "updatedAt" to ts)
                        )
                        val movRef = root.collection("kardex").document()
                        batch.set(movRef, mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "productId" to existingProd.id,
                            "productSku" to existingProd.sku,
                            "productName" to existingProd.description,
                            "movementType" to MovementType.RETORNO.code,
                            "documentRef" to controlNumber,
                            "quantity" to qty,
                            "unitCostUsd" to existingProd.averageCostUsd,
                            "resultingStock" to resultingStock,
                            "notes" to "Retorno desde Inv. Retornable -> Principal${if (itemObs.isNotBlank()) " • $itemObs" else ""}".take(240),
                            "actorName" to dispatcherName.ifBlank { "Almacén" }.take(100),
                            "createdAt" to ts
                        ))
                    } else {
                        val newProdRef = root.collection("products").document()
                        batch.set(newProdRef, mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "sku" to sItem.code.uppercase(Locale.ROOT).take(40),
                            "description" to sItem.name.take(160),
                            "category" to sItem.category.ifBlank { "Productos y Materiales" }.take(60),
                            "uom" to sItem.uom.ifBlank { "UND" }.take(20),
                            "specs" to "Retornado de ${sItem.code}".take(160),
                            "currentStock" to qty,
                            "minStock" to 1.0,
                            "averageCostUsd" to sItem.unitValueUsd,
                            "ivaPercent" to 16.0,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                        val movRef = root.collection("kardex").document()
                        batch.set(movRef, mapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "productId" to newProdRef.id,
                            "productSku" to sItem.code.uppercase(Locale.ROOT).take(40),
                            "productName" to sItem.name.take(160),
                            "movementType" to MovementType.RETORNO.code,
                            "documentRef" to controlNumber,
                            "quantity" to qty,
                            "unitCostUsd" to sItem.unitValueUsd,
                            "resultingStock" to qty,
                            "notes" to "Retorno desde Inv. Retornable -> Principal (nuevo ítem)${if (itemObs.isNotBlank()) " • $itemObs" else ""}".take(240),
                            "actorName" to dispatcherName.ifBlank { "Almacén" }.take(100),
                            "createdAt" to ts
                        ))
                    }
                } else {
                    val newAvailable = if (isReturn) {
                        (sItem.availableQuantity + qty).coerceAtMost(sItem.totalQuantity.coerceAtLeast(sItem.availableQuantity + qty))
                    } else {
                        (sItem.availableQuantity - qty).coerceAtLeast(0.0)
                    }
                    val newStatus = when {
                        isReturn && newAvailable > 0.0 -> SpecialInventoryStatus.DISPONIBLE.code
                        !isReturn && newAvailable <= 0.0 -> SpecialInventoryStatus.EN_SERVICIO.code
                        else -> sItem.conditionStatus
                    }
                    batch.update(
                        root.collection("special_service_inventory").document(sItem.id),
                        mapOf(
                            "availableQuantity" to newAvailable,
                            "conditionStatus" to newStatus,
                            "updatedAt" to ts
                        )
                    )
                }
            }

            if (!isReturn && specialServiceId.isNotBlank()) {
                val svcRef = root.collection("special_services").document(specialServiceId.trim())
                batch.update(
                    svcRef,
                    mapOf(
                        "dispatchedNoteId" to noteRef.id,
                        "dispatchedItems" to lineItems.take(200).map { it.toMap() },
                        "updatedAt" to ts
                    )
                )
            }

            batch.commit().await()
            Result.success(controlNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDeliveryNoteDispatchStatus(
        note: DeliveryNote,
        newDispatchStatus: String
    ): Result<Unit> {
        var path = "users/unknown/delivery_notes/${note.id}"
        return try {
            val uid = requireUserId()
            require(!note.voided()) { "No se puede modificar el despacho de una nota anulada." }
            val allowed = setOf("SIN_DESPACHO", "PROGRAMADA", "EN_RUTA", "ENTREGADA", "REPROGRAMAR")
            val normalized = newDispatchStatus.uppercase(java.util.Locale.ROOT).trim()
            require(normalized in allowed) { "Estado de despacho inválido." }
            val root = userRoot(uid)
            val noteRef = root.collection("delivery_notes").document(note.id)
            path = noteRef.path
            val clearTrip = normalized == "SIN_DESPACHO" || normalized == "REPROGRAMAR"
            noteRef.update(
                mapOf(
                    "dispatchStatus" to normalized,
                    "transportTripId" to if (clearTrip) "" else note.transportTripId,
                    "transportTripCode" to if (clearTrip) "" else note.transportTripCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun voidDeliveryNote(
        note: DeliveryNote,
        reason: String,
        productsById: Map<String, Product>,
        actorName: String,
        specialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap()
    ): Result<Unit> {
        var path = "users/unknown/delivery_notes/${note.id}"
        return try {
            val uid = requireUserId()
            require(!note.voided()) { "Esta nota ya fue anulada." }
            require(!note.hasActiveDispatch()) {
                "No se puede anular ${note.controlNumber} porque tiene un despacho activo (${note.transportTripCode.ifBlank { note.dispatchStatus }}). Cancela el viaje o libera la parada primero."
            }
            val cleanReason = reason.trim().take(240)
            require(cleanReason.length >= 3) { "Indica un motivo de anulación (mín. 3 caracteres)." }

            val root = userRoot(uid)
            val noteRef = root.collection("delivery_notes").document(note.id)
            path = noteRef.path
            val ts = FieldValue.serverTimestamp()
            val isReturn = note.isReturnNote()

            val batch = db.batch()
            batch.update(noteRef, mapOf(
                "status" to "ANULADA",
                "voidReason" to cleanReason,
                "updatedAt" to ts
            ))

            note.parsedItems().forEach { item ->
                if (item.quantity <= 0.0001) return@forEach
                if (item.isFromSpecialPool()) {
                    val sItem = specialInventoryById[item.productId]
                    if (sItem != null) {
                        val adjustedAvail = if (isReturn) {
                            (sItem.availableQuantity - item.quantity).coerceAtLeast(0.0)
                        } else {
                            (sItem.availableQuantity + item.quantity).coerceAtMost(sItem.totalQuantity)
                        }
                        val nextStatus = if (adjustedAvail > 0.0) SpecialInventoryStatus.DISPONIBLE.code else SpecialInventoryStatus.EN_SERVICIO.code
                        batch.update(
                            root.collection("special_service_inventory").document(sItem.id),
                            mapOf(
                                "availableQuantity" to adjustedAvail,
                                "conditionStatus" to nextStatus,
                                "updatedAt" to ts
                            )
                        )
                    }
                } else {
                    val prod = productsById[item.productId]
                    if (prod != null) {
                        val adjustedStock = if (isReturn) {
                            (prod.currentStock - item.quantity).coerceAtLeast(0.0)
                        } else {
                            prod.currentStock + item.quantity
                        }
                        batch.update(
                            root.collection("products").document(prod.id),
                            mapOf("currentStock" to adjustedStock, "updatedAt" to ts)
                        )
                        val movRef = root.collection("kardex").document()
                        batch.set(movRef, mapOf(
                            "userId" to uid,
                            "companyId" to note.companyId,
                            "productId" to prod.id,
                            "productSku" to prod.sku,
                            "productName" to prod.description,
                            "movementType" to if (isReturn) MovementType.AJUSTE_NEGATIVO.code else MovementType.REVERSO_ANULACION.code,
                            "documentRef" to "ANUL-${note.controlNumber}",
                            "quantity" to item.quantity,
                            "unitCostUsd" to item.unitCostUsd,
                            "resultingStock" to adjustedStock,
                            "notes" to (if (isReturn) "Reverso anulación nota de retorno: $cleanReason" else "Reverso por anulación: $cleanReason").take(240),
                            "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                            "createdAt" to ts
                        ))
                    }
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateClientAssignedLeader(
        clientId: String,
        leaderUid: String,
        leaderName: String,
        leaderWorkerId: String = ""
    ): Result<Unit> {
        var path = "users/unknown/clients/$clientId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("clients").document(clientId)
            path = ref.path
            val updateMap = mutableMapOf<String, Any>(
                "assignedLeaderUid" to leaderUid.trim().take(128),
                "assignedLeaderName" to leaderName.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (leaderWorkerId.isNotBlank()) {
                updateMap["assignedLeaderWorkerId"] = leaderWorkerId.trim().take(128)
            }
            ref.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeliveryNoteGerencia(
        note: DeliveryNote,
        reason: String,
        productsById: Map<String, Product>,
        actorName: String,
        actorRole: String,
        specialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap()
    ): Result<Unit> {
        var path = "users/unknown/delivery_notes/${note.id}"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(240)
            require(cleanReason.length >= 3) { "Indica un motivo de eliminación (mín. 3 caracteres)." }

            val root = userRoot(uid)
            val noteRef = root.collection("delivery_notes").document(note.id)
            path = noteRef.path
            val ts = FieldValue.serverTimestamp()
            val isReturn = note.isReturnNote()

            val batch = db.batch()

            // Reverse inventory only if note was still EMITIDA (not already ANULADA)
            if (!note.voided()) {
                note.parsedItems().forEach { item ->
                    if (item.quantity <= 0.0001) return@forEach
                    if (item.isFromSpecialPool()) {
                        val sItem = specialInventoryById[item.productId]
                        if (sItem != null) {
                            val adjustedAvail = if (isReturn) {
                                (sItem.availableQuantity - item.quantity).coerceAtLeast(0.0)
                            } else {
                                (sItem.availableQuantity + item.quantity).coerceAtMost(sItem.totalQuantity)
                            }
                            val nextStatus = if (adjustedAvail > 0.0) SpecialInventoryStatus.DISPONIBLE.code else SpecialInventoryStatus.EN_SERVICIO.code
                            batch.update(
                                root.collection("special_service_inventory").document(sItem.id),
                                mapOf(
                                    "availableQuantity" to adjustedAvail,
                                    "conditionStatus" to nextStatus,
                                    "updatedAt" to ts
                                )
                            )
                        }
                    } else {
                        val prod = productsById[item.productId]
                        if (prod != null) {
                            val adjustedStock = if (isReturn) {
                                (prod.currentStock - item.quantity).coerceAtLeast(0.0)
                            } else {
                                prod.currentStock + item.quantity
                            }
                            batch.update(
                                root.collection("products").document(prod.id),
                                mapOf("currentStock" to adjustedStock, "updatedAt" to ts)
                            )
                            val movRef = root.collection("kardex").document()
                            batch.set(movRef, mapOf(
                                "userId" to uid,
                                "companyId" to note.companyId,
                                "productId" to prod.id,
                                "productSku" to prod.sku,
                                "productName" to prod.description,
                                "movementType" to if (isReturn) MovementType.AJUSTE_NEGATIVO.code else MovementType.REVERSO_ANULACION.code,
                                "documentRef" to "DEL-${note.controlNumber}",
                                "quantity" to item.quantity,
                                "unitCostUsd" to item.unitCostUsd,
                                "resultingStock" to adjustedStock,
                                "notes" to "Reverso por eliminación Gerencia (${note.controlNumber}): $cleanReason".take(240),
                                "actorName" to actorName.ifBlank { "Gerencia" }.take(100),
                                "createdAt" to ts
                            ))
                        }
                    }
                }
            }

            // Delete the delivery note document
            batch.delete(noteRef)

            // Write mandatory audit trail
            val auditRef = root.collection("audit_logs").document()
            batch.set(auditRef, mapOf(
                "userId" to uid,
                "companyId" to note.companyId,
                "actorUid" to uid,
                "actorEmail" to (auth.currentUser?.email ?: ""),
                "actorName" to actorName.ifBlank { "Gerencia" }.take(100),
                "actorRole" to actorRole.ifBlank { "GERENCIA" }.take(40),
                "module" to "NOTAS_ENTREGA",
                "action" to "ELIMINAR_NOTA_GERENCIA",
                "entityId" to note.id,
                "entityLabel" to note.controlNumber.take(120),
                "details" to "Nota ${note.controlNumber} (${note.clientName}, estado previo: ${note.status}, USD ${String.format(Locale.US, "%.2f", note.totalUsd)}) eliminada por Gerencia. Motivo: $cleanReason".take(450),
                "createdAt" to ts
            ))

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createPurchaseRequest(
        company: Company,
        title: String,
        requesterName: String,
        supplier: Supplier?,
        urgency: PurchaseUrgency,
        justification: String,
        items: List<Pair<Product, Double>>,
        unitCostOverrides: Map<String, Double> = emptyMap()
    ): Result<String> {
        var path = "users/unknown/purchase_requests"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.length >= 2) { "Indica un título para la solicitud." }
            require(items.isNotEmpty()) { "Selecciona al menos un producto a comprar." }

            val lineItems = items.map { (prod, qty) ->
                require(qty > 0.0) { "Cantidad inválida para ${prod.sku}." }
                val effectiveCost = (unitCostOverrides[prod.id] ?: unitCostOverrides[prod.sku] ?: prod.averageCostUsd).coerceAtLeast(0.0)
                ErpLineItem(
                    productId = prod.id,
                    sku = prod.sku,
                    description = prod.description,
                    uom = prod.uom,
                    quantity = qty,
                    unitCostUsd = effectiveCost
                )
            }
            val subtotal = lineItems.sumOf { it.lineTotalUsd() }
            val iva = lineItems.zip(items).sumOf { (line, pair) -> line.lineTotalUsd() * (pair.first.ivaPercent / 100.0) }
            val withholding = if (company.withholdingAgent) iva * (company.withholdingPercent / 100.0) else 0.0
            val totalNet = (subtotal + iva - withholding).coerceAtLeast(0.0)

            val root = userRoot(uid)
            val requestCode = String.format(Locale.US, "%s-2026-%04d", company.prefixOc, company.nextOcNumber)
            val reqRef = root.collection("purchase_requests").document()
            path = reqRef.path
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(reqRef, mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "requestCode" to requestCode,
                "title" to cleanTitle,
                "requesterName" to requesterName.trim().ifBlank { "Compras" }.take(100),
                "supplierId" to (supplier?.id ?: ""),
                "supplierName" to (supplier?.name?.take(120) ?: "Por cotizar (sin proveedor)"),
                "urgency" to urgency.code,
                "status" to PurchaseStatus.PENDIENTE.code,
                "justification" to justification.trim().take(400),
                "items" to lineItems.map { it.toMap() },
                "subtotalUsd" to subtotal,
                "ivaUsd" to iva,
                "withholdingUsd" to withholding,
                "totalUsd" to totalNet,
                "aiRecommendation" to "",
                "aiRecommendedSupplier" to "",
                "aiDecisionScore" to 0,
                "approverNotes" to "",
                "paymentMethod" to "",
                "paymentReference" to "",
                "paymentBank" to "",
                "paymentDate" to "",
                "paidAmountUsd" to 0.0,
                "refundAmountUsd" to 0.0,
                "refundReference" to "",
                "refundReason" to "",
                "refundDate" to "",
                "createdAt" to ts,
                "updatedAt" to ts
            ))
            batch.update(
                root.collection("companies").document(company.id),
                mapOf("nextOcNumber" to (company.nextOcNumber + 1), "updatedAt" to ts)
            )
            batch.commit().await()
            Result.success(requestCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePurchaseAiAnalysis(
        requestId: String,
        recommendation: String,
        recommendedSupplierName: String,
        decisionScore: Int,
        matchedSupplierId: String,
        matchedSupplierName: String
    ): Result<Unit> {
        var path = "users/unknown/purchase_requests/$requestId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("purchase_requests").document(requestId)
            path = ref.path
            ref.update(mapOf(
                "aiRecommendation" to recommendation.trim().take(2500),
                "aiRecommendedSupplier" to recommendedSupplierName.trim().take(120),
                "aiDecisionScore" to decisionScore.coerceIn(0, 100),
                "supplierId" to matchedSupplierId.take(128),
                "supplierName" to matchedSupplierName.take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun decidePurchaseRequest(
        request: PurchaseRequest,
        approve: Boolean,
        approverNotes: String,
        supplierId: String = request.supplierId,
        supplierName: String = request.supplierName
    ): Result<Unit> {
        var path = "users/unknown/purchase_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "El identificador de la orden de compra está vacío." }
            val ref = userRoot(uid).collection("purchase_requests").document(request.id)
            path = ref.path
            val targetStatus = if (approve) PurchaseStatus.APROBADA.code else PurchaseStatus.RECHAZADA.code
            val cleanNotes = approverNotes.trim().take(300)
            val cleanSupplierId = supplierId.take(128)
            val cleanSupplierName = supplierName.take(120)
            ref.update(mapOf(
                "status" to targetStatus,
                "approverNotes" to cleanNotes,
                "supplierId" to cleanSupplierId,
                "supplierName" to cleanSupplierName,
                "updatedAt" to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Result.failure(IllegalStateException(diagnosePurchaseDecisionDenial(request, approverNotes, e), e))
            }
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun diagnosePurchaseDecisionDenial(
        request: PurchaseRequest,
        approverNotes: String,
        firestoreError: FirebaseFirestoreException? = null
    ): String {
        val uid = auth.currentUser?.uid.orEmpty()
        val wsId = workspaceSession.activeWorkspaceId.value?.takeIf { it.isNotBlank() }
        val reasons = mutableListOf<String>()
        var roleSummary = "personal"
        var ownerSummary = "n/a"

        if (uid.isBlank()) {
            return "No se pudo procesar la decisión de compra (sin sesión).\nCausa: No hay usuario autenticado.\nSolución: Inicia sesión nuevamente con Google."
        }

        if (wsId != null) {
            try {
                val wsSnap = db.collection("workspaces").document(wsId).get().await()
                if (!wsSnap.exists()) {
                    reasons += "El proyecto compartido ($wsId) no existe en la nube."
                } else {
                    val ownerUid = wsSnap.getString("ownerUid").orEmpty()
                    val members = (wsSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val roles = wsSnap.get("memberRoles") as? Map<*, *>
                    val role = roles?.get(uid) as? String ?: ""
                    val blocked = (wsSnap.get("blockedUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val isOwner = ownerUid == uid
                    ownerSummary = if (isOwner) "eres owner" else "owner distinto"
                    roleSummary = role.ifBlank { "sin rol" }
                    if (!isOwner && uid !in members) {
                        reasons += "Tu usuario no figura en memberUids del proyecto."
                    }
                    if (!isOwner && uid in blocked) {
                        reasons += "Tu usuario está bloqueado en este proyecto."
                    }
                    if (!isOwner && role != "GERENCIA") {
                        val customRoles = wsSnap.get("customRoles") as? Map<*, *>
                        val customDef = customRoles?.get(role) as? Map<*, *>
                        val canApproveCustom = customDef?.get("canApprovePurchases") == true
                        if (!canApproveCustom) {
                            reasons += "Tu rol en la nube es '$roleSummary' sin permiso canApprovePurchases."
                        }
                    }
                }
            } catch (e: Exception) {
                reasons += "No se pudo leer el proyecto en la nube (${e.javaClass.simpleName})."
            }
        }

        var docStatus = "desconocido"
        try {
            val docSnap = userRoot(uid).collection("purchase_requests").document(request.id).get().await()
            if (!docSnap.exists()) {
                reasons += "La orden (${request.id}) no existe en ${workspaceSession.resolvePathPrefix(uid)}."
            } else {
                val data = docSnap.data.orEmpty()
                docStatus = (data["status"] as? String).orEmpty()
                if (docStatus != PurchaseStatus.PENDIENTE.code) {
                    reasons += "La orden está en estado '$docStatus' (solo PENDIENTE admite aprobación/rechazo)."
                }
                val ts = data["createdAt"]
                if (ts !is com.google.firebase.Timestamp) {
                    reasons += "createdAt falta o no es timestamp."
                }
                val ownerField = data["userId"]
                if (ownerField !is String || ownerField.isBlank()) {
                    reasons += "userId falta o está vacío."
                } else if (wsId == null && ownerField != uid) {
                    reasons += "userId del documento no coincide con tu sesión en modo personal."
                }
                val companyId = data["companyId"]
                if (companyId !is String || companyId.isBlank()) {
                    reasons += "companyId falta o no es válido."
                }
                fun checkStr(field: String, min: Int, max: Int, optional: Boolean = false) {
                    if (!data.containsKey(field)) {
                        if (!optional) reasons += "Falta campo obligatorio '$field'."
                        return
                    }
                    val v = data[field]
                    if (v !is String) {
                        reasons += "Campo '$field' tiene tipo inválido (${v?.javaClass?.simpleName ?: "null"})."
                    } else if (v.length < min || v.length > max) {
                        reasons += "Campo '$field' (${v.length} chars) fuera de rango $min..$max."
                    }
                }
                fun checkNonNeg(field: String, max: Double = 100_000_000.0, optional: Boolean = false) {
                    if (!data.containsKey(field)) {
                        if (!optional) reasons += "Falta monto '$field'."
                        return
                    }
                    val v = (data[field] as? Number)?.toDouble()
                    if (v == null || v.isNaN() || v < 0.0 || v > max) {
                        reasons += "Monto '$field' inválido ($v)."
                    }
                }
                checkStr("requestCode", 2, 40)
                checkStr("title", 2, 140)
                checkStr("requesterName", 1, 100)
                checkStr("supplierId", 0, 128, optional = true)
                checkStr("supplierName", 0, 120, optional = true)
                checkStr("justification", 0, 400, optional = true)
                checkStr("aiRecommendation", 0, 2500, optional = true)
                checkStr("aiRecommendedSupplier", 0, 120, optional = true)
                checkStr("approverNotes", 0, 300, optional = true)
                checkStr("comparisonNotes", 0, 1500, optional = true)
                checkStr("selectedSupplierReason", 0, 400, optional = true)
                checkStr("paymentMethod", 0, 40, optional = true)
                checkStr("paymentReference", 0, 120, optional = true)
                checkStr("paymentBank", 0, 80, optional = true)
                checkStr("paymentDate", 0, 30, optional = true)
                checkStr("refundReference", 0, 120, optional = true)
                checkStr("refundReason", 0, 240, optional = true)
                checkStr("refundDate", 0, 30, optional = true)
                checkStr("marketOrderId", 0, 128, optional = true)
                checkNonNeg("subtotalUsd")
                checkNonNeg("ivaUsd")
                checkNonNeg("withholdingUsd")
                checkNonNeg("totalUsd")
                checkNonNeg("aiDecisionScore", max = 100.0, optional = true)
                checkNonNeg("paidAmountUsd", optional = true)
                checkNonNeg("refundAmountUsd", optional = true)
                val urgency = data["urgency"] as? String
                if (urgency !in listOf("BAJA", "MEDIA", "ALTA", "CRITICA")) {
                    reasons += "urgency inválido ('$urgency')."
                }
                val items = data["items"] as? List<*>
                if (items.isNullOrEmpty() || items.size > 200 || items.firstOrNull() !is Map<*, *>) {
                    reasons += "items inválido (cantidad=${items?.size ?: 0})."
                }
            }
        } catch (e: Exception) {
            reasons += "No se pudo leer la orden en la nube (${e.javaClass.simpleName})."
        }

        val idRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        if (!idRegex.matches(request.id)) {
            reasons += "ID de documento inválido ('${request.id}')."
        }
        if (wsId != null && !idRegex.matches(wsId)) {
            reasons += "ID de proyecto inválido ('$wsId')."
        }
        if (!idRegex.matches(request.companyId)) {
            reasons += "companyId inválido ('${request.companyId}')."
        }
        if (approverNotes.trim().length > 300) {
            reasons += "La nota de aprobación supera 300 caracteres."
        }
        val detail = if (reasons.isNotEmpty()) {
            reasons.joinToString(" ")
        } else {
            val shortErr = firestoreError?.message?.take(80).orEmpty()
            "Firestore rechazó la escritura (modo=${if (wsId != null) "equipo" else "personal"}, $ownerSummary, rol=$roleSummary, estado=$docStatus, oc=${request.requestCode}, id=${request.id}, err=$shortErr)."
        }
        return "No se pudo procesar la decisión de compra (permiso denegado).\n" +
            "Causa: $detail\n" +
            "Solución: Comparte este diagnóstico o corrige el campo indicado antes de volver a aprobar."
    }

    /**
     * Allows GERENCIA to edit an existing Purchase Request (even after approval or rejection)
     * while atomically writing an immutable audit log entry explaining the modification.
     */
    suspend fun gerenciaUpdatePurchaseRequest(
        request: PurchaseRequest,
        newTitle: String,
        newSupplierId: String,
        newSupplierName: String,
        newUrgency: PurchaseUrgency,
        newStatus: PurchaseStatus,
        newJustification: String,
        newItems: List<ErpLineItem>,
        newSubtotalUsd: Double,
        newIvaUsd: Double,
        newWithholdingUsd: Double,
        newTotalUsd: Double,
        auditReason: String,
        actorName: String
    ): Result<Unit> {
        var path = "purchase_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(auditReason.trim().length >= 3) { "Indica el motivo del cambio para la auditoría." }
            require(newItems.isNotEmpty()) { "La orden debe mantener al menos un artículo." }
            val root = userRoot(uid)
            val reqRef = root.collection("purchase_requests").document(request.id)
            path = reqRef.path
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "title" to newTitle.trim().take(140),
                    "supplierId" to newSupplierId.take(128),
                    "supplierName" to newSupplierName.trim().take(120),
                    "urgency" to newUrgency.code,
                    "status" to newStatus.code,
                    "justification" to newJustification.trim().take(400),
                    "items" to newItems.map { it.toMap() },
                    "subtotalUsd" to newSubtotalUsd.coerceAtLeast(0.0),
                    "ivaUsd" to newIvaUsd.coerceAtLeast(0.0),
                    "withholdingUsd" to newWithholdingUsd.coerceAtLeast(0.0),
                    "totalUsd" to newTotalUsd.coerceAtLeast(0.0),
                    "approverNotes" to ("Editado por Gerencia: ${auditReason.trim()}").take(300),
                    "updatedAt" to ts
                )
            )
            val logRef = root.collection("audit_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to request.companyId,
                    "module" to "COMPRAS",
                    "action" to "EDICION_GERENCIA_OC",
                    "documentRef" to request.requestCode,
                    "summary" to "Gerencia editó OC ${request.requestCode} (${request.status} -> ${newStatus.code}): ${auditReason.trim()}".take(240),
                    "actorName" to actorName.ifBlank { "Gerencia" }.take(100),
                    "actorRole" to "GERENCIA",
                    "createdAt" to ts
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Allows GERENCIA to delete an approved/rejected/pending Purchase Request with an immutable audit trail.
     */
    suspend fun gerenciaDeletePurchaseRequest(
        request: PurchaseRequest,
        auditReason: String,
        actorName: String
    ): Result<Unit> {
        var path = "purchase_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(auditReason.trim().length >= 3) { "Indica el motivo de eliminación para la auditoría." }
            val root = userRoot(uid)
            val reqRef = root.collection("purchase_requests").document(request.id)
            path = reqRef.path
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()
            batch.delete(reqRef)
            val logRef = root.collection("audit_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to request.companyId,
                    "module" to "COMPRAS",
                    "action" to "ELIMINACION_GERENCIA_OC",
                    "documentRef" to request.requestCode,
                    "summary" to "Gerencia eliminó OC ${request.requestCode} (estado ${request.status}, total $${String.format(Locale.US, "%.2f", request.totalUsd)}): ${auditReason.trim()}".take(240),
                    "actorName" to actorName.ifBlank { "Gerencia" }.take(100),
                    "actorRole" to "GERENCIA",
                    "createdAt" to ts
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun receivePurchaseRequest(
        request: PurchaseRequest,
        productsById: Map<String, Product>,
        actorName: String
    ): Result<Unit> {
        var path = "users/unknown/purchase_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "La orden de compra no tiene un identificador válido." }
            require(request.companyId.isNotBlank()) { "La orden de compra no tiene una empresa válida." }
            require(request.status == PurchaseStatus.APROBADA.code) {
                "Solo se pueden recibir solicitudes previamente aprobadas."
            }
            val root = userRoot(uid)
            val reqRef = root.collection("purchase_requests").document(request.id)
            path = reqRef.path
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.update(reqRef, mapOf(
                "status" to PurchaseStatus.RECIBIDA.code,
                "approverNotes" to (request.approverNotes.ifBlank { "Recibida en almacén" } + " • Ingresada al Kardex").take(300),
                "updatedAt" to ts
            ))

            val productsBySku = productsById.values.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
            val safeActor = actorName.trim().ifBlank { "Almacén" }.take(100)
            val safeDocRef = request.requestCode.trim().ifBlank { "OC" }.take(60)
            val safeNotes = "Recepción compra proveedor: ${request.supplierName.trim().ifBlank { "Proveedor" }}".take(240)

            request.parsedItems().forEach { item ->
                val prod = productsById[item.productId]
                    ?: item.sku.trim().uppercase(Locale.ROOT).takeIf { it.isNotBlank() }?.let { productsBySku[it] }
                if (prod != null && item.quantity.isFinite() && item.quantity > 0.0) {
                    val safeUnitCost = item.unitCostUsd.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                    val safeCurrentStock = prod.currentStock.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                    val safeCurrentAvg = prod.averageCostUsd.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                    val newStock = (safeCurrentStock + item.quantity).coerceIn(0.0, 10_000_000.0)
                    val weightedAvgCost = if (newStock > 0.0) {
                        (((safeCurrentStock * safeCurrentAvg) + (item.quantity * safeUnitCost)) / newStock)
                            .takeIf { it.isFinite() }?.coerceIn(0.0, 10_000_000.0) ?: safeUnitCost
                    } else safeUnitCost

                    batch.update(
                        root.collection("products").document(prod.id),
                        mapOf(
                            "currentStock" to newStock,
                            "averageCostUsd" to weightedAvgCost,
                            "updatedAt" to ts
                        )
                    )
                    val movRef = root.collection("kardex").document()
                    batch.set(movRef, mapOf(
                        "userId" to uid,
                        "companyId" to request.companyId,
                        "productId" to prod.id,
                        "productSku" to prod.sku.trim().ifBlank { "SKU" }.take(40),
                        "productName" to prod.description.trim().ifBlank { "Producto" }.take(160),
                        "movementType" to MovementType.ENTRADA_COMPRA.code,
                        "documentRef" to safeDocRef,
                        "quantity" to item.quantity.coerceAtMost(10_000_000.0),
                        "unitCostUsd" to safeUnitCost.coerceAtMost(10_000_000.0),
                        "resultingStock" to newStock,
                        "notes" to safeNotes,
                        "actorName" to safeActor,
                        "createdAt" to ts
                    ))
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.WRITE, path)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Result.failure(IllegalStateException(diagnosePurchaseActionDenial("recibir mercancía", request, "canReceivePurchases", e), e))
            }
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordPurchasePaymentAndRefund(
        request: PurchaseRequest,
        paymentMethod: PaymentInstrument?,
        paymentReference: String,
        paymentBank: String,
        paymentDate: String,
        paidAmountUsd: Double,
        refundAmountUsd: Double,
        refundReference: String,
        refundReason: String,
        refundDate: String
    ): Result<Unit> {
        var path = "users/unknown/purchase_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "La orden de compra no tiene un identificador válido." }
            require(request.status != PurchaseStatus.RECHAZADA.code) {
                "No se puede registrar pago o reintegro en una orden rechazada."
            }
            require(paidAmountUsd.isFinite() && paidAmountUsd >= 0.0 && refundAmountUsd.isFinite() && refundAmountUsd >= 0.0) {
                "Los montos de pago y reintegro no pueden ser negativos ni inválidos."
            }
            val ref = userRoot(uid).collection("purchase_requests").document(request.id)
            path = ref.path
            ref.update(mapOf(
                "paymentMethod" to (paymentMethod?.code ?: request.paymentMethod).trim().take(40),
                "paymentReference" to paymentReference.trim().take(100),
                "paymentBank" to paymentBank.trim().take(80),
                "paymentDate" to paymentDate.trim().take(30),
                "paidAmountUsd" to paidAmountUsd.coerceAtMost(100_000_000.0),
                "refundAmountUsd" to refundAmountUsd.coerceAtMost(100_000_000.0),
                "refundReference" to refundReference.trim().take(100),
                "refundReason" to refundReason.trim().take(240),
                "refundDate" to refundDate.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Result.failure(IllegalStateException(diagnosePurchaseActionDenial("registrar pago/reintegro", request, "canPayInvoices", e), e))
            }
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun diagnosePurchaseActionDenial(
        actionLabel: String,
        request: PurchaseRequest,
        requiredActionKey: String,
        firestoreError: FirebaseFirestoreException
    ): String {
        val uid = auth.currentUser?.uid.orEmpty()
        val wsId = workspaceSession.activeWorkspaceId.value?.takeIf { it.isNotBlank() }
        val reasons = mutableListOf<String>()
        var ownerSummary = "n/a"
        var roleSummary = "personal"
        var docStatus = request.status

        if (wsId != null && uid.isNotBlank()) {
            try {
                val wsSnap = db.collection("workspaces").document(wsId).get().await()
                if (!wsSnap.exists()) {
                    reasons += "El proyecto compartido ($wsId) no existe en la nube."
                } else {
                    val ownerUid = wsSnap.getString("ownerUid").orEmpty()
                    val members = (wsSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val roles = wsSnap.get("memberRoles") as? Map<*, *>
                    val role = (roles?.get(uid) as? String).orEmpty()
                    val blocked = (wsSnap.get("blockedUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val isOwner = ownerUid == uid
                    ownerSummary = if (isOwner) "eres owner" else "owner distinto"
                    roleSummary = role.ifBlank { "sin rol" }
                    if (!isOwner && uid !in members) reasons += "Tu usuario no figura en memberUids."
                    if (!isOwner && uid in blocked) reasons += "Tu usuario está bloqueado en este proyecto."
                    val allowedBuiltIn = if (requiredActionKey == "canReceivePurchases") {
                        setOf("GERENCIA", "ADMINISTRACION", "ALMACEN")
                    } else {
                        setOf("GERENCIA", "ADMINISTRACION", "COMPRAS")
                    }
                    if (!isOwner && role !in allowedBuiltIn) {
                        val customRoles = wsSnap.get("customRoles") as? Map<*, *>
                        val customDef = customRoles?.get(role) as? Map<*, *>
                        if (customDef?.get(requiredActionKey) != true) {
                            reasons += "Tu rol '$roleSummary' no tiene permiso $requiredActionKey."
                        }
                    }
                }
            } catch (e: Exception) {
                reasons += "No se pudo verificar el proyecto (${e.javaClass.simpleName})."
            }
        }
        if (uid.isNotBlank()) {
            try {
                val docSnap = userRoot(uid).collection("purchase_requests").document(request.id).get().await()
                if (!docSnap.exists()) {
                    reasons += "La orden (${request.id}) no existe en la ruta activa."
                } else {
                    docStatus = (docSnap.getString("status")).orEmpty()
                    val expectedStatuses = if (requiredActionKey == "canReceivePurchases") {
                        listOf("APROBADA")
                    } else {
                        listOf("PENDIENTE", "APROBADA", "RECIBIDA")
                    }
                    if (docStatus !in expectedStatuses) {
                        reasons += "Estado actual en la nube es '$docStatus' (se requiere ${expectedStatuses.joinToString("/")})."
                    }
                    if (docSnap.getString("companyId").isNullOrBlank()) {
                        reasons += "La orden no tiene companyId válido."
                    }
                }
            } catch (_: Exception) {
                // ignore secondary read error
            }
        }
        val causa = if (reasons.isNotEmpty()) {
            reasons.joinToString(" • ")
        } else {
            val mode = if (wsId != null) "equipo" else "personal"
            "Firestore rechazó la escritura ($mode, $ownerSummary, rol=$roleSummary, estado=$docStatus, oc=${request.requestCode}, err=${firestoreError.code})."
        }
        return "No se pudo $actionLabel (permiso denegado).\nCausa: $causa\nSolución: Revisa el estado de la orden, los permisos de tu puesto en Equipo y Auditoría o vuelve a intentarlo."
    }

    suspend fun saveSpecialService(
        existingId: String?,
        company: Company,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        siteMapsUrl: String = "",
        siteLatitude: Double = 0.0,
        siteLongitude: Double = 0.0,
        serviceDescription: String,
        scheduledDate: String,
        durationDays: Int = 1,
        endDate: String = "",
        supervisorName: String,
        linkedSalesId: String = "",
        linkedSalesCode: String = "",
        transportModality: String = "",
        assignedWorkers: List<AssignedWorkerRef> = emptyList(),
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        existingCount: Int,
        assignedMachineryIds: List<String> = emptyList(),
        assignedMachinerySummary: String = "",
        dispatchedItems: List<ErpLineItem> = emptyList()
    ): Result<String> {
        var path = "users/unknown/special_services"
        return try {
            val uid = requireUserId()
            val cleanClient = clientName.trim().take(120)
            val cleanDesc = serviceDescription.trim().take(300)
            require(cleanClient.length >= 2) { "Indica el nombre del cliente o empresa del servicio especial." }
            require(cleanDesc.length >= 2) { "Describe brevemente el servicio especial a realizar." }
            require(estimatedCostUsd >= 0.0 && billedAmountUsd >= 0.0) { "Los montos no pueden ser negativos." }

            val col = userRoot(uid).collection("special_services")
            val ts = FieldValue.serverTimestamp()
            val codePrefix = company.shortName.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.ROOT).ifBlank { "ERP" }
            val resolvedCode = serviceCode.trim().uppercase(Locale.ROOT).ifBlank {
                String.format(Locale.US, "SE-%s-2026-%04d", codePrefix, existingCount + 1)
            }.take(40)

            val resolvedGeo = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                explicitLat = siteLatitude,
                explicitLng = siteLongitude,
                mapsUrl = siteMapsUrl,
                address = siteLocation,
                name = cleanClient
            )
            val safeDuration = durationDays.coerceIn(1, 3650)
            val cleanStart = scheduledDate.trim().take(30)
            val resolvedEndDate = endDate.trim().take(30).ifBlank {
                computeEndDateIso(cleanStart, safeDuration)
            }

            val payload = mutableMapOf<String, Any>(
                "clientName" to cleanClient,
                "siteLocation" to siteLocation.trim().take(200),
                "siteMapsUrl" to siteMapsUrl.trim().take(350),
                "siteLatitude" to resolvedGeo.latitude.coerceIn(-90.0, 90.0),
                "siteLongitude" to resolvedGeo.longitude.coerceIn(-180.0, 180.0),
                "serviceDescription" to cleanDesc,
                "scheduledDate" to cleanStart,
                "durationDays" to safeDuration,
                "endDate" to resolvedEndDate,
                "supervisorName" to supervisorName.trim().take(100),
                "linkedSalesId" to linkedSalesId.trim().take(128),
                "linkedSalesCode" to linkedSalesCode.trim().take(40),
                "transportModality" to transportModality.trim().take(120),
                "assignedWorkers" to assignedWorkers.take(30).map { it.toMap() },
                "estimatedCostUsd" to estimatedCostUsd,
                "billedAmountUsd" to billedAmountUsd,
                "status" to status.code,
                "assignedMachineryIds" to assignedMachineryIds.take(50),
                "assignedMachinerySummary" to assignedMachinerySummary.trim().take(400),
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (dispatchedItems.isNotEmpty() || existingId.isNullOrBlank()) {
                payload["dispatchedItems"] = dispatchedItems.take(200).map { it.toMap() }
            }
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["companyId"] = company.id
                payload["serviceCode"] = resolvedCode
                payload["returnedItems"] = emptyList<Map<String, Any>>()
                payload["missingObservation"] = ""
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(resolvedCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reconcileSpecialServiceReturn(
        serviceId: String,
        returnedItems: List<ErpLineItem>,
        missingObservation: String,
        markCompleted: Boolean,
        actorName: String = "Usuario ERP",
        productsById: Map<String, Product> = emptyMap(),
        specialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap(),
        company: Company? = null,
        bcvRate: Double = 1.0
    ): Result<Unit> {
        var path = "users/unknown/special_services/$serviceId"
        return try {
            val uid = requireUserId()
            val root = userRoot(uid)
            val ref = root.collection("special_services").document(serviceId)
            val productsCol = root.collection("products")
            val specialInvCol = root.collection("special_service_inventory")
            val kardexCol = root.collection("kardex")
            val notesCol = root.collection("delivery_notes")
            val companiesCol = root.collection("companies")
            path = ref.path
            val ts = FieldValue.serverTimestamp()

            db.runTransaction { tx ->
                val svcSnap = tx.get(ref)
                val svc = svcSnap.toObject(SpecialService::class.java)
                    ?: throw IllegalStateException("Servicio especial no encontrado.")
                require(!svc.returnClosed) {
                    "El retorno de ${svc.serviceCode} ya fue cerrado definitivamente y no admite duplicados."
                }

                val prevReturned = svc.parsedReturnedItems()
                val dispatched = svc.parsedDispatchedItems()
                val prevByKey = prevReturned.associateBy { "${it.inventorySource}:${it.productId.ifBlank { it.sku }}" }
                val dispByKey = dispatched.associateBy { "${it.inventorySource}:${it.productId.ifBlank { it.sku }}" }

                // Compute positive deltas and enforce anti-double-return cap + mandatory shortage observations
                val deltas = mutableListOf<Pair<ErpLineItem, Double>>()
                returnedItems.forEach { item ->
                    val key = "${item.inventorySource}:${item.productId.ifBlank { item.sku }}"
                    val dispQty = dispByKey[key]?.quantity ?: item.quantity
                    val prevQty = prevByKey[key]?.quantity ?: 0.0
                    require(item.quantity >= 0.0 && item.quantity <= dispQty + 0.0001) {
                        "No puedes retornar más de lo despachado en ${item.description.ifBlank { item.sku }} (despachado: $dispQty)."
                    }
                    val missingQty = (dispQty - item.quantity).coerceAtLeast(0.0)
                    if (missingQty > 0.0001) {
                        require(item.itemObservation.trim().length >= 3) {
                            "Indica la observación del faltante en ${item.description.ifBlank { item.sku }}."
                        }
                    }
                    val delta = (item.quantity - prevQty).coerceAtLeast(0.0)
                    if (delta > 0.0001) {
                        deltas += item to delta
                    }
                }

                // Read any target product / special inventory / company docs BEFORE writing
                val compRef = company?.id?.takeIf { it.isNotBlank() }?.let { companiesCol.document(it) }
                val compSnap = compRef?.let { tx.get(it) }

                val prodIdsToRead = deltas.mapNotNull { (item, _) ->
                    val target = item.effectiveReturnTarget()
                    if (target == "MAIN" || target == "PRINCIPAL") {
                        val matchId = item.productId.takeIf { it.isNotBlank() && it in productsById }
                            ?: productsById.values.firstOrNull {
                                it.companyId == svc.companyId && it.sku.equals(item.sku, ignoreCase = true)
                            }?.id
                        matchId
                    } else null
                }.distinct()

                val spIdsToRead = deltas.mapNotNull { (item, _) ->
                    val target = item.effectiveReturnTarget()
                    if (target == "SPECIAL_POOL" || target == "RETORNABLE") {
                        val matchId = item.productId.takeIf { it.isNotBlank() && it in specialInventoryById }
                            ?: specialInventoryById.values.firstOrNull {
                                it.companyId == svc.companyId && it.code.equals(item.sku, ignoreCase = true)
                            }?.id
                        matchId
                    } else null
                }.distinct()

                val prodSnaps = prodIdsToRead.associateWith { tx.get(productsCol.document(it)) }
                val spSnaps = spIdsToRead.associateWith { tx.get(specialInvCol.document(it)) }

                // Emit linked RETORNO DeliveryNote atomically when items are returned
                val returnedPositiveItems = returnedItems.filter { it.quantity > 0.0001 }
                var generatedReturnControl = svc.serviceCode
                if (returnedPositiveItems.isNotEmpty() && compSnap != null && compSnap.exists() && company != null) {
                    val nextNe = (compSnap.getLong("nextNeNumber") ?: company.nextNeNumber.toLong()).toInt()
                    val nrPrefix = "NR-${company.prefixNe.removePrefix("NE-").ifBlank { "SE" }}"
                    generatedReturnControl = String.format(Locale.US, "%s-2026-%04d", nrPrefix, nextNe)
                    val noteRef = notesCol.document()
                    tx.set(noteRef, mapOf(
                        "userId" to uid,
                        "companyId" to svc.companyId,
                        "controlNumber" to generatedReturnControl,
                        "noteType" to DeliveryNoteType.RETORNO.code,
                        "noteScope" to DeliveryNoteScope.MATERIALES.code,
                        "serviceType" to ServiceModality.SERVICIO_ESPECIAL.code,
                        "specialServiceName" to svc.serviceDescription.take(160),
                        "specialServiceId" to svc.id.ifBlank { serviceId },
                        "specialServiceCode" to svc.serviceCode.take(40),
                        "linkedSourceNoteId" to svc.dispatchedNoteId.take(80),
                        "returnReason" to missingObservation.trim().ifBlank { "Conciliación y retorno de Servicio Especial ${svc.serviceCode}" }.take(240),
                        "referenceNoteCode" to svc.serviceCode.take(40),
                        "workerName" to svc.supervisorName.take(120),
                        "workerCedula" to "",
                        "assignedWorkers" to svc.parsedWorkers().take(30).map { it.toMap() },
                        "clientId" to "especial",
                        "clientName" to svc.clientName.ifBlank { "Servicio Especial" }.take(120),
                        "receiverName" to actorName.ifBlank { "Almacén" }.take(100),
                        "carrierName" to svc.supervisorName.take(100),
                        "dispatcherName" to actorName.ifBlank { "Almacén" }.take(100),
                        "notes" to missingObservation.trim().take(300),
                        "status" to "EMITIDA",
                        "voidReason" to "",
                        "items" to returnedPositiveItems.take(200).map { it.toMap() },
                        "totalUsd" to returnedPositiveItems.sumOf { it.lineTotalUsd() },
                        "bcvRateAtIssue" to bcvRate.coerceAtLeast(1.0),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    ))
                    tx.update(compSnap.reference, mapOf("nextNeNumber" to (nextNe + 1), "updatedAt" to ts))
                }

                val payload = mutableMapOf<String, Any>(
                    "returnedItems" to returnedItems.take(200).map { it.toMap() },
                    "missingObservation" to missingObservation.trim().take(400),
                    "returnClosed" to true,
                    "updatedAt" to ts
                )
                if (markCompleted) {
                    payload["status"] = SpecialServiceStatus.COMPLETADO.code
                }
                tx.update(ref, payload)

                // Commit atomic dual-inventory stock deltas
                deltas.forEach { (item, delta) ->
                    val target = item.effectiveReturnTarget()
                    val obs = item.itemObservation.trim().take(120)
                    if (target == "SPECIAL_POOL" || target == "RETORNABLE") {
                        val matchId = item.productId.takeIf { it.isNotBlank() && it in spSnaps }
                            ?: specialInventoryById.values.firstOrNull {
                                it.companyId == svc.companyId && it.code.equals(item.sku, ignoreCase = true)
                            }?.id
                        val existingSnap = matchId?.let { spSnaps[it] }
                        if (existingSnap != null && existingSnap.exists()) {
                            val curAvail = existingSnap.getDouble("availableQuantity") ?: 0.0
                            val curTotal = existingSnap.getDouble("totalQuantity") ?: curAvail
                            val nextAvail = curAvail + delta
                            val nextTotal = curTotal.coerceAtLeast(nextAvail)
                            tx.update(
                                existingSnap.reference,
                                mapOf(
                                    "availableQuantity" to nextAvail,
                                    "totalQuantity" to nextTotal,
                                    "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                                    "updatedAt" to ts
                                )
                            )
                        } else {
                            val newSpRef = specialInvCol.document()
                            tx.set(newSpRef, mapOf(
                                "userId" to uid,
                                "companyId" to svc.companyId,
                                "code" to item.sku.ifBlank { "RET-${System.currentTimeMillis() % 10000}" }.uppercase(Locale.ROOT).take(40),
                                "name" to item.description.removeSuffix(" [Retornable]").ifBlank { item.sku }.take(160),
                                "category" to "Reutilizable",
                                "uom" to item.uom.ifBlank { "UND" }.take(20),
                                "totalQuantity" to delta,
                                "availableQuantity" to delta,
                                "unitValueUsd" to item.unitCostUsd,
                                "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                                "notes" to (if (obs.isNotBlank()) "Retorno $generatedReturnControl: $obs" else "Retornado de ${svc.serviceCode}").take(300),
                                "createdAt" to ts,
                                "updatedAt" to ts
                            ))
                        }
                    } else {
                        val matchId = item.productId.takeIf { it.isNotBlank() && it in prodSnaps }
                            ?: productsById.values.firstOrNull {
                                it.companyId == svc.companyId && it.sku.equals(item.sku, ignoreCase = true)
                            }?.id
                        val existingSnap = matchId?.let { prodSnaps[it] }
                        if (existingSnap != null && existingSnap.exists()) {
                            val curStock = existingSnap.getDouble("currentStock") ?: 0.0
                            val nextStock = curStock + delta
                            tx.update(existingSnap.reference, mapOf("currentStock" to nextStock, "updatedAt" to ts))
                            val movRef = kardexCol.document()
                            tx.set(movRef, mapOf(
                                "userId" to uid,
                                "companyId" to svc.companyId,
                                "productId" to existingSnap.id,
                                "productSku" to item.sku,
                                "productName" to item.description,
                                "movementType" to MovementType.RETORNO.code,
                                "documentRef" to generatedReturnControl,
                                "quantity" to delta,
                                "unitCostUsd" to item.unitCostUsd,
                                "resultingStock" to nextStock,
                                "notes" to "Retorno/Conciliación ${svc.serviceCode}${if (obs.isNotBlank()) " • $obs" else ""}".take(240),
                                "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                                "createdAt" to ts
                            ))
                        } else {
                            // Material from Special Pool returning into Main Inventory as a real Product + Kardex entry
                            val newProdRef = productsCol.document()
                            val cleanSku = item.sku.ifBlank { "MAT-${System.currentTimeMillis() % 10000}" }.uppercase(Locale.ROOT).take(40)
                            val cleanName = item.description.removeSuffix(" [Retornable]").ifBlank { cleanSku }.take(160)
                            tx.set(newProdRef, mapOf(
                                "userId" to uid,
                                "companyId" to svc.companyId,
                                "sku" to cleanSku,
                                "description" to cleanName,
                                "category" to "Productos y Materiales",
                                "uom" to item.uom.ifBlank { "UND" }.take(20),
                                "specs" to "Ingresado desde retorno ${svc.serviceCode}".take(160),
                                "currentStock" to delta,
                                "minStock" to 1.0,
                                "averageCostUsd" to item.unitCostUsd,
                                "ivaPercent" to 16,
                                "createdAt" to ts,
                                "updatedAt" to ts
                            ))
                            val movRef = kardexCol.document()
                            tx.set(movRef, mapOf(
                                "userId" to uid,
                                "companyId" to svc.companyId,
                                "productId" to newProdRef.id,
                                "productSku" to cleanSku,
                                "productName" to cleanName,
                                "movementType" to MovementType.RETORNO.code,
                                "documentRef" to generatedReturnControl,
                                "quantity" to delta,
                                "unitCostUsd" to item.unitCostUsd,
                                "resultingStock" to delta,
                                "notes" to "Retorno/Conciliación ${svc.serviceCode} -> Principal${if (obs.isNotBlank()) " • $obs" else ""}".take(240),
                                "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                                "createdAt" to ts
                            ))
                        }
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transferBetweenMainAndSpecialPool(
        companyId: String,
        toSpecialPool: Boolean,
        product: Product?,
        specialItem: SpecialServiceInventoryItem?,
        quantity: Double,
        actorName: String,
        notes: String = ""
    ): Result<Unit> {
        var path = "users/unknown/special_service_inventory"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            require(quantity > 0.0) { "La cantidad debe ser mayor a 0." }
            val root = userRoot(uid)
            val ts = FieldValue.serverTimestamp()
            val cleanNote = notes.trim().take(200)
            db.runTransaction { tx ->
                if (toSpecialPool) {
                    requireNotNull(product) { "Selecciona un producto del Inventario Principal." }
                    val pRef = root.collection("products").document(product.id)
                    path = pRef.path
                    val pSnap = tx.get(pRef)
                    val curStock = pSnap.getDouble("currentStock") ?: 0.0
                    require(curStock >= quantity) { "Stock insuficiente en ${product.description}: disponible $curStock ${product.uom}." }
                    val spRef = if (specialItem != null && specialItem.id.isNotBlank()) {
                        root.collection("special_service_inventory").document(specialItem.id)
                    } else null
                    val spSnap = spRef?.let { tx.get(it) }
                    val nextStock = (curStock - quantity).coerceAtLeast(0.0)
                    tx.update(pRef, mapOf("currentStock" to nextStock, "updatedAt" to ts))
                    if (spSnap != null && spSnap.exists()) {
                        val curTot = spSnap.getDouble("totalQuantity") ?: 0.0
                        val curAv = spSnap.getDouble("availableQuantity") ?: 0.0
                        tx.update(spSnap.reference, mapOf(
                            "totalQuantity" to (curTot + quantity),
                            "availableQuantity" to (curAv + quantity),
                            "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                            "updatedAt" to ts
                        ))
                    } else {
                        val newSpRef = root.collection("special_service_inventory").document()
                        tx.set(newSpRef, mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "code" to product.sku.uppercase(Locale.ROOT).take(40),
                            "name" to product.description.take(160),
                            "category" to product.category.ifBlank { "Reutilizable" }.take(80),
                            "uom" to product.uom.ifBlank { "UND" }.take(20),
                            "totalQuantity" to quantity,
                            "availableQuantity" to quantity,
                            "unitValueUsd" to product.averageCostUsd,
                            "conditionStatus" to SpecialInventoryStatus.DISPONIBLE.code,
                            "notes" to (cleanNote.ifBlank { "Transferido desde Inventario Principal" }).take(300),
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                    }
                    tx.set(root.collection("kardex").document(), mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "productId" to product.id,
                        "productSku" to product.sku,
                        "productName" to product.description,
                        "movementType" to MovementType.AJUSTE_NEGATIVO.code,
                        "documentRef" to "TRF-RET",
                        "quantity" to quantity,
                        "unitCostUsd" to product.averageCostUsd,
                        "resultingStock" to nextStock,
                        "notes" to "Transferencia a Inventario Retornable (Servicio Especial)${if (cleanNote.isNotBlank()) " • $cleanNote" else ""}".take(240),
                        "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                        "createdAt" to ts
                    ))
                } else {
                    requireNotNull(specialItem) { "Selecciona un ítem del Inventario Retornable." }
                    val spRef = root.collection("special_service_inventory").document(specialItem.id)
                    path = spRef.path
                    val spSnap = tx.get(spRef)
                    val curAv = spSnap.getDouble("availableQuantity") ?: 0.0
                    val curTot = spSnap.getDouble("totalQuantity") ?: curAv
                    require(curAv >= quantity) { "Disponibilidad insuficiente en ${specialItem.name}: disponible $curAv ${specialItem.uom}." }
                    val pRef = if (product != null && product.id.isNotBlank()) {
                        root.collection("products").document(product.id)
                    } else null
                    val pSnap = pRef?.let { tx.get(it) }
                    val nextAv = (curAv - quantity).coerceAtLeast(0.0)
                    val nextTot = (curTot - quantity).coerceAtLeast(nextAv)
                    tx.update(spRef, mapOf(
                        "availableQuantity" to nextAv,
                        "totalQuantity" to nextTot,
                        "conditionStatus" to (if (nextAv > 0.0) SpecialInventoryStatus.DISPONIBLE.code else SpecialInventoryStatus.EN_SERVICIO.code),
                        "updatedAt" to ts
                    ))
                    if (pSnap != null && pSnap.exists()) {
                        val curStock = pSnap.getDouble("currentStock") ?: 0.0
                        val nextStock = curStock + quantity
                        tx.update(pSnap.reference, mapOf("currentStock" to nextStock, "updatedAt" to ts))
                        tx.set(root.collection("kardex").document(), mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "productId" to pSnap.id,
                            "productSku" to (pSnap.getString("sku") ?: specialItem.code),
                            "productName" to (pSnap.getString("description") ?: specialItem.name),
                            "movementType" to MovementType.RETORNO.code,
                            "documentRef" to "TRF-PRI",
                            "quantity" to quantity,
                            "unitCostUsd" to specialItem.unitValueUsd,
                            "resultingStock" to nextStock,
                            "notes" to "Transferencia desde Inv. Retornable -> Principal${if (cleanNote.isNotBlank()) " • $cleanNote" else ""}".take(240),
                            "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                            "createdAt" to ts
                        ))
                    } else {
                        val newPRef = root.collection("products").document()
                        tx.set(newPRef, mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "sku" to specialItem.code.uppercase(Locale.ROOT).take(40),
                            "description" to specialItem.name.take(160),
                            "category" to specialItem.category.ifBlank { "Materiales" }.take(60),
                            "uom" to specialItem.uom.ifBlank { "UND" }.take(20),
                            "specs" to "Desde Inv. Retornable".take(160),
                            "currentStock" to quantity,
                            "minStock" to 1.0,
                            "averageCostUsd" to specialItem.unitValueUsd,
                            "ivaPercent" to 16.0,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                        tx.set(root.collection("kardex").document(), mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "productId" to newPRef.id,
                            "productSku" to specialItem.code,
                            "productName" to specialItem.name,
                            "movementType" to MovementType.RETORNO.code,
                            "documentRef" to "TRF-PRI",
                            "quantity" to quantity,
                            "unitCostUsd" to specialItem.unitValueUsd,
                            "resultingStock" to quantity,
                            "notes" to "Transferencia desde Inv. Retornable -> Principal${if (cleanNote.isNotBlank()) " • $cleanNote" else ""}".take(240),
                            "actorName" to actorName.ifBlank { "Usuario ERP" }.take(100),
                            "createdAt" to ts
                        ))
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun appendSpecialServiceDispatchedOrReturned(
        serviceId: String,
        items: List<Pair<Product, Double>>,
        isReturn: Boolean,
        missingObservation: String = "",
        specialPoolItems: List<Pair<SpecialServiceInventoryItem, Double>> = emptyList()
    ) {
        if (serviceId.isBlank() || (items.isEmpty() && specialPoolItems.isEmpty())) return
        runCatching {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("special_services").document(serviceId)
            val snap = ref.get().await()
            val svc = snap.toObject(SpecialService::class.java) ?: return@runCatching
            val current = (if (isReturn) svc.parsedReturnedItems() else svc.parsedDispatchedItems()).toMutableList()
            items.forEach { (prod, qty) ->
                val idx = current.indexOfFirst {
                    !it.isFromSpecialPool() && ((it.productId.isNotBlank() && it.productId == prod.id) ||
                        it.sku.equals(prod.sku, ignoreCase = true))
                }
                if (idx >= 0) {
                    val prev = current[idx]
                    current[idx] = prev.copy(quantity = prev.quantity + qty)
                } else {
                    current += ErpLineItem(
                        productId = prod.id,
                        sku = prod.sku,
                        description = prod.description,
                        uom = prod.uom,
                        quantity = qty,
                        unitCostUsd = prod.averageCostUsd,
                        inventorySource = "MAIN"
                    )
                }
            }
            specialPoolItems.forEach { (sItem, qty) ->
                val idx = current.indexOfFirst {
                    it.isFromSpecialPool() && ((it.productId.isNotBlank() && it.productId == sItem.id) ||
                        it.sku.equals(sItem.code, ignoreCase = true))
                }
                if (idx >= 0) {
                    val prev = current[idx]
                    current[idx] = prev.copy(quantity = prev.quantity + qty)
                } else {
                    current += ErpLineItem(
                        productId = sItem.id,
                        sku = sItem.code,
                        description = "${sItem.name} [Retornable]",
                        uom = sItem.uom,
                        quantity = qty,
                        unitCostUsd = sItem.unitValueUsd,
                        inventorySource = "SPECIAL_POOL"
                    )
                }
            }
            val payload = mutableMapOf<String, Any>(
                (if (isReturn) "returnedItems" else "dispatchedItems") to current.take(200).map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isReturn && missingObservation.isNotBlank()) {
                payload["missingObservation"] = missingObservation.trim().take(400)
            }
            ref.update(payload).await()
        }
    }

    suspend fun saveSpecialServiceInventoryItem(
        existingId: String?,
        companyId: String,
        code: String,
        name: String,
        category: String,
        uom: String,
        totalQuantity: Double,
        availableQuantity: Double,
        unitValueUsd: Double,
        conditionStatus: SpecialInventoryStatus,
        notes: String
    ): Result<Unit> {
        var path = "users/unknown/special_service_inventory"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa requerida." }
            val cleanCode = code.trim().uppercase(Locale.ROOT).take(40)
            val cleanName = name.trim().take(160)
            require(cleanCode.isNotEmpty()) { "Código requerido." }
            require(cleanName.length >= 2) { "Nombre del material/equipo requerido." }
            val total = totalQuantity.coerceAtLeast(0.0)
            val avail = availableQuantity.coerceIn(0.0, total)
            val col = userRoot(uid).collection("special_service_inventory")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "code" to cleanCode,
                "name" to cleanName,
                "category" to category.trim().ifBlank { "Equipos y Materiales" }.take(80),
                "uom" to uom.trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(20),
                "totalQuantity" to total,
                "availableQuantity" to avail,
                "unitValueUsd" to unitValueUsd.coerceAtLeast(0.0),
                "conditionStatus" to conditionStatus.code,
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["companyId"] = companyId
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

    suspend fun deleteSpecialServiceInventoryItem(itemId: String): Result<Unit> {
        var path = "users/unknown/special_service_inventory/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("special_service_inventory").document(itemId)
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

    private fun computeEndDateIso(startIso: String, durationDays: Int): String {
        if (startIso.length < 10) return ""
        return runCatching {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(startIso.take(10)) ?: return ""
            val cal = java.util.Calendar.getInstance().apply {
                time = parsed
                add(java.util.Calendar.DAY_OF_MONTH, (durationDays - 1).coerceAtLeast(0))
            }
            sdf.format(cal.time)
        }.getOrDefault("")
    }

    suspend fun updateSpecialServiceStatus(
        serviceId: String,
        newStatus: SpecialServiceStatus,
        notes: String? = null
    ): Result<Unit> {
        var path = "users/unknown/special_services/$serviceId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("special_services").document(serviceId)
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "status" to newStatus.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (notes != null) payload["notes"] = notes.trim().take(300)
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSpecialService(serviceId: String): Result<Unit> {
        var path = "users/unknown/special_services/$serviceId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("special_services").document(serviceId)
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

    // --- PHASE 2: SUPPLIER PRICE MATRIX, CLIENT DOTATIONS, CATALOG EXCEL IMPORTER & MULTI-SUPPLIER POs ---

    suspend fun saveSupplierPrice(
        existingId: String?,
        productSku: String,
        productDescription: String,
        supplier: Supplier,
        unitPriceUsd: Double,
        includesIva: Boolean,
        presentation: String,
        notes: String
    ): Result<Unit> {
        var path = "users/unknown/supplier_prices"
        return try {
            val uid = requireUserId()
            val cleanSku = productSku.trim().uppercase(Locale.ROOT).take(40)
            require(cleanSku.isNotEmpty()) { "Código SKU requerido." }
            require(unitPriceUsd >= 0.0) { "El precio no puede ser negativo." }

            val col = userRoot(uid).collection("supplier_prices")
            val ts = FieldValue.serverTimestamp()
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                ref.set(mapOf(
                    "userId" to uid,
                    "productSku" to cleanSku,
                    "productDescription" to productDescription.trim().take(160),
                    "supplierId" to supplier.id,
                    "supplierName" to supplier.name.take(120),
                    "unitPriceUsd" to unitPriceUsd,
                    "includesIva" to includesIva,
                    "presentation" to presentation.trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(40),
                    "notes" to notes.trim().take(160),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(mapOf(
                    "productSku" to cleanSku,
                    "productDescription" to productDescription.trim().take(160),
                    "supplierId" to supplier.id,
                    "supplierName" to supplier.name.take(120),
                    "unitPriceUsd" to unitPriceUsd,
                    "includesIva" to includesIva,
                    "presentation" to presentation.trim().ifBlank { "UND" }.uppercase(Locale.ROOT).take(40),
                    "notes" to notes.trim().take(160),
                    "updatedAt" to ts
                )).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplierPrice(priceId: String): Result<Unit> {
        var path = "users/unknown/supplier_prices/$priceId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("supplier_prices").document(priceId)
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

    suspend fun saveClientDotation(
        existingId: String?,
        companyId: String,
        client: ClientSite,
        productSku: String,
        productDescription: String,
        monthlyQuantity: Double,
        frequency: DotationFrequency,
        nextDeliveryDate: String = ""
    ): Result<Unit> {
        var path = "users/unknown/client_dotations"
        return try {
            val uid = requireUserId()
            val cleanSku = productSku.trim().uppercase(Locale.ROOT).take(40)
            val cleanNextDate = nextDeliveryDate.trim().take(30)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanSku.isNotEmpty()) { "Código SKU requerido." }
            require(monthlyQuantity > 0.0) { "La cantidad mensual debe ser mayor a 0." }

            val col = userRoot(uid).collection("client_dotations")
            val ts = FieldValue.serverTimestamp()
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                ref.set(mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "clientId" to client.id,
                    "clientName" to client.name.take(120),
                    "productSku" to cleanSku,
                    "productDescription" to productDescription.trim().take(160),
                    "monthlyQuantity" to monthlyQuantity,
                    "frequency" to frequency.code,
                    "nextDeliveryDate" to cleanNextDate,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(mapOf(
                    "clientId" to client.id,
                    "clientName" to client.name.take(120),
                    "productSku" to cleanSku,
                    "productDescription" to productDescription.trim().take(160),
                    "monthlyQuantity" to monthlyQuantity,
                    "frequency" to frequency.code,
                    "nextDeliveryDate" to cleanNextDate,
                    "updatedAt" to ts
                )).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteClientDotation(dotationId: String): Result<Unit> {
        var path = "users/unknown/client_dotations/$dotationId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("client_dotations").document(dotationId)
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

    suspend fun importProfitProducts(
        companyId: String,
        rows: List<ParsedProductRow>,
        replaceExisting: Boolean,
        existingCompanyProducts: List<Product>
    ): Result<Pair<Int, Int>> = batchImportRepo.importProfitProducts(
        companyId = companyId,
        rows = rows,
        replaceExisting = replaceExisting,
        existingCompanyProducts = existingCompanyProducts
    )

    suspend fun importSuppliersBatch(
        rows: List<ParsedSupplierRow>,
        existingSuppliers: List<Supplier>
    ): Result<Pair<Int, Int>> = batchImportRepo.importSuppliersBatch(rows, existingSuppliers)

    suspend fun importSupplierPricesBatch(
        rows: List<ParsedSupplierPriceRow>,
        existingSuppliers: List<Supplier>,
        existingPrices: List<SupplierPriceEntry>
    ): Result<Pair<Int, Int>> = batchImportRepo.importSupplierPricesBatch(rows, existingSuppliers, existingPrices)

    suspend fun importClientDotationsBatch(
        companyId: String,
        rows: List<ParsedDotationRow>,
        existingClients: List<ClientSite>,
        existingDotations: List<ClientDotationItem>
    ): Result<Pair<Int, Int>> = batchImportRepo.importClientDotationsBatch(
        companyId = companyId,
        rows = rows,
        existingClients = existingClients,
        existingDotations = existingDotations
    )

    suspend fun createPurchaseOrdersFromQuote(
        company: Company,
        plans: List<SupplierCorridorPlan>,
        requesterName: String,
        titlePrefix: String,
        aiNotes: String,
        modeLabel: String = "Cotizador Puntual",
        comparisonNotes: String = "",
        selectedSupplierReason: String = ""
    ): Result<List<String>> = batchImportRepo.createPurchaseOrdersFromQuote(
        company = company,
        plans = plans,
        requesterName = requesterName,
        titlePrefix = titlePrefix,
        aiNotes = aiNotes,
        modeLabel = modeLabel,
        comparisonNotes = comparisonNotes,
        selectedSupplierReason = selectedSupplierReason
    )

    /**
     * Synchronizes updated product unit costs & supplier prices whenever Compras registers a
     * Vendor Invoice with a price variation relative to the original Purchase Order.
     */
    suspend fun syncProductCostsFromInvoice(
        companyId: String,
        supplierId: String,
        supplierName: String,
        editedLines: List<ErpLineItem>,
        products: List<Product>,
        existingPrices: List<SupplierPriceEntry>
    ): Result<Int> {
        var path = "products"
        return try {
            val uid = requireUserId()
            if (editedLines.isEmpty()) return Result.success(0)
            val root = userRoot(uid)
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()
            var updatedCount = 0

            editedLines.forEach { line ->
                if (line.unitCostUsd <= 0.0) return@forEach
                val prod = products.firstOrNull {
                    it.companyId == companyId && (it.id == line.productId || (line.sku.isNotBlank() && it.sku.equals(line.sku, ignoreCase = true)))
                }
                if (prod != null && kotlin.math.abs(prod.averageCostUsd - line.unitCostUsd) > 0.001) {
                    val pRef = root.collection("products").document(prod.id)
                    path = pRef.path
                    batch.update(
                        pRef,
                        mapOf("averageCostUsd" to line.unitCostUsd, "updatedAt" to ts)
                    )
                    updatedCount++
                }
                val skuToUse = prod?.sku ?: line.sku
                if (supplierId.isNotBlank() && skuToUse.isNotBlank()) {
                    val existingPrice = existingPrices.firstOrNull {
                        it.supplierId == supplierId && it.productSku.equals(skuToUse, ignoreCase = true)
                    }
                    if (existingPrice != null) {
                        if (kotlin.math.abs(existingPrice.unitPriceUsd - line.unitCostUsd) > 0.001) {
                            batch.update(
                                root.collection("supplier_prices").document(existingPrice.id),
                                mapOf("unitPriceUsd" to line.unitCostUsd, "updatedAt" to ts)
                            )
                        }
                    } else {
                        val spRef = root.collection("supplier_prices").document()
                        batch.set(
                            spRef,
                            mapOf(
                                "userId" to uid,
                                "productSku" to skuToUse.take(40),
                                "productDescription" to line.description.ifBlank { prod?.description ?: skuToUse }.take(160),
                                "supplierId" to supplierId,
                                "supplierName" to supplierName.ifBlank { "Proveedor" }.take(120),
                                "unitPriceUsd" to line.unitCostUsd,
                                "includesIva" to false,
                                "presentation" to line.uom.ifBlank { "UND" }.take(40),
                                "notes" to "Actualizado desde factura proveedor",
                                "createdAt" to ts,
                                "updatedAt" to ts
                            )
                        )
                    }
                }
            }
            if (updatedCount > 0 || supplierId.isNotBlank()) {
                batch.commit().await()
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Generates a structured RFQ (Solicitud de Cotización) from Sales straight into Purchases
     * for items missing from inventory or out of stock, so Purchases can source a supplier and catalog them.
     */
    suspend fun createSalesRfqPurchaseRequest(
        company: Company,
        proposalCode: String,
        clientName: String,
        requesterName: String,
        requestedItems: List<ErpLineItem>,
        justification: String
    ): Result<Pair<String, String>> {
        var path = "users/unknown/purchase_requests"
        return try {
            val uid = requireUserId()
            require(requestedItems.isNotEmpty()) { "Indica al menos un ítem para solicitar cotización a Compras." }
            val subtotal = requestedItems.sumOf { it.lineTotalUsd() }
            val iva = subtotal * 0.16
            val withholding = if (company.withholdingAgent) iva * (company.withholdingPercent / 100.0) else 0.0
            val totalNet = (subtotal + iva - withholding).coerceAtLeast(0.0)

            val root = userRoot(uid)
            val requestCode = String.format(Locale.US, "RFQ-%s-%04d", company.prefixOc.take(4), company.nextOcNumber)
            val reqRef = root.collection("purchase_requests").document()
            path = reqRef.path
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(reqRef, mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "requestCode" to requestCode,
                "title" to "RFQ Ventas ($proposalCode) — ${clientName.take(70)}".take(140),
                "requesterName" to requesterName.trim().ifBlank { "Ventas" }.take(100),
                "supplierId" to "",
                "supplierName" to "Por cotizar por Compras",
                "urgency" to PurchaseUrgency.ALTA.code,
                "status" to PurchaseStatus.PENDIENTE.code,
                "justification" to "Solicitud de Ventas ($proposalCode): ${justification.trim()}".take(400),
                "items" to requestedItems.map { it.toMap() },
                "subtotalUsd" to subtotal,
                "ivaUsd" to iva,
                "withholdingUsd" to withholding,
                "totalUsd" to totalNet,
                "aiRecommendation" to "",
                "aiRecommendedSupplier" to "",
                "aiDecisionScore" to 0,
                "approverNotes" to "Origen: Departamento de Ventas — Buscar proveedor y catalogar ítems faltantes.",
                "paymentMethod" to "",
                "paymentReference" to "",
                "paymentBank" to "",
                "paymentDate" to "",
                "paidAmountUsd" to 0.0,
                "refundAmountUsd" to 0.0,
                "refundReference" to "",
                "refundReason" to "",
                "refundDate" to "",
                "createdAt" to ts,
                "updatedAt" to ts
            ))
            batch.update(
                root.collection("companies").document(company.id),
                mapOf("nextOcNumber" to (company.nextOcNumber + 1), "updatedAt" to ts)
            )
            batch.commit().await()
            Result.success(reqRef.id to requestCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveOrUpdateQuoteDraft(
        existingId: String?,
        existingQuoteCode: String = "",
        existingCount: Int = 0,
        company: Company,
        title: String,
        batchMode: QuoteBatchMode,
        status: QuoteDraftStatus,
        requesterName: String,
        observation: String,
        items: List<QuoteDraftItemPayload>,
        subtotalUsd: Double,
        ivaUsd: Double,
        withholdingUsd: Double,
        totalUsd: Double,
        respectMinOrder: Boolean,
        proximityWeight: Double
    ): Result<QuoteDraftDocument> {
        var path = "users/unknown/quote_drafts"
        return try {
            val uid = requireUserId()
            require(company.id.isNotBlank()) { "Empresa activa requerida." }
            require(items.isNotEmpty()) { "Agrega al menos un producto antes de guardar la cotización." }
            val cleanTitle = title.trim().ifBlank { "Cotización ${company.shortName}" }.take(160)
            require(cleanTitle.length >= 2) { "Indica un título válido para la cotización." }

            val prefix = company.shortName.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.ROOT).ifBlank { "ERP" }
            val quoteCode = existingQuoteCode.trim().take(40).ifBlank {
                String.format(Locale.US, "COT-%s-%04d", prefix, existingCount + 1)
            }
            val safeCreateStatus = if (status == QuoteDraftStatus.POR_APROBACION) {
                QuoteDraftStatus.POR_APROBACION
            } else {
                QuoteDraftStatus.EN_PROCESO
            }
            val mappedItems = items.take(300).map { it.toMap() }
            val safeSub = subtotalUsd.coerceAtLeast(0.0)
            val safeIva = ivaUsd.coerceAtLeast(0.0)
            val safeWh = withholdingUsd.coerceAtLeast(0.0)
            val safeTot = totalUsd.coerceAtLeast(0.0)
            val safeProx = proximityWeight.coerceIn(0.0, 1.0)
            val cleanReq = requesterName.trim().ifBlank { "Compras" }.take(100)
            val cleanObs = observation.trim().take(500)

            val col = userRoot(uid).collection("quote_drafts")
            val ts = FieldValue.serverTimestamp()
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "quoteCode" to quoteCode,
                        "title" to cleanTitle,
                        "status" to safeCreateStatus.code,
                        "batchMode" to batchMode.name,
                        "requesterName" to cleanReq,
                        "observation" to cleanObs,
                        "items" to mappedItems,
                        "subtotalUsd" to safeSub,
                        "ivaUsd" to safeIva,
                        "withholdingUsd" to safeWh,
                        "totalUsd" to safeTot,
                        "respectMinOrder" to respectMinOrder,
                        "proximityWeight" to safeProx,
                        "approverNotes" to "",
                        "rejectionReason" to "",
                        "cancelReason" to "",
                        "linkedPurchaseCodes" to emptyList<String>(),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                ).await()
                Result.success(
                    QuoteDraftDocument(
                        id = ref.id,
                        userId = uid,
                        companyId = company.id,
                        quoteCode = quoteCode,
                        title = cleanTitle,
                        status = safeCreateStatus.code,
                        batchMode = batchMode.name,
                        requesterName = cleanReq,
                        observation = cleanObs,
                        items = mappedItems,
                        subtotalUsd = safeSub,
                        ivaUsd = safeIva,
                        withholdingUsd = safeWh,
                        totalUsd = safeTot,
                        respectMinOrder = respectMinOrder,
                        proximityWeight = safeProx
                    )
                )
            } else {
                val ref = col.document(existingId)
                path = ref.path
                val safeUpdateStatus = if (status in listOf(
                        QuoteDraftStatus.EN_PROCESO,
                        QuoteDraftStatus.POR_APROBACION,
                        QuoteDraftStatus.APROBADA
                    )
                ) status else QuoteDraftStatus.EN_PROCESO
                val updates = mutableMapOf<String, Any>(
                    "quoteCode" to quoteCode,
                    "title" to cleanTitle,
                    "status" to safeUpdateStatus.code,
                    "batchMode" to batchMode.name,
                    "requesterName" to cleanReq,
                    "observation" to cleanObs,
                    "items" to mappedItems,
                    "subtotalUsd" to safeSub,
                    "ivaUsd" to safeIva,
                    "withholdingUsd" to safeWh,
                    "totalUsd" to safeTot,
                    "respectMinOrder" to respectMinOrder,
                    "proximityWeight" to safeProx,
                    "updatedAt" to ts
                )
                if (safeUpdateStatus == QuoteDraftStatus.EN_PROCESO || safeUpdateStatus == QuoteDraftStatus.POR_APROBACION) {
                    updates["rejectionReason"] = ""
                }
                ref.update(updates).await()
                Result.success(
                    QuoteDraftDocument(
                        id = existingId,
                        userId = uid,
                        companyId = company.id,
                        quoteCode = quoteCode,
                        title = cleanTitle,
                        status = safeUpdateStatus.code,
                        batchMode = batchMode.name,
                        requesterName = cleanReq,
                        observation = cleanObs,
                        items = mappedItems,
                        subtotalUsd = safeSub,
                        ivaUsd = safeIva,
                        withholdingUsd = safeWh,
                        totalUsd = safeTot,
                        respectMinOrder = respectMinOrder,
                        proximityWeight = safeProx
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transitionQuoteDraftStatus(
        draftId: String,
        newStatus: QuoteDraftStatus,
        reasonOrNotes: String = ""
    ): Result<Unit> {
        var path = "users/unknown/quote_drafts/$draftId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("quote_drafts").document(draftId)
            path = ref.path
            val cleanNote = reasonOrNotes.trim().take(400)
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            when (newStatus) {
                QuoteDraftStatus.APROBADA -> {
                    updates["approverNotes"] = cleanNote.ifBlank { "Aprobada por Gerencia" }
                    updates["rejectionReason"] = ""
                }
                QuoteDraftStatus.RECHAZADA -> {
                    updates["rejectionReason"] = cleanNote.ifBlank { "Rechazada en revisión" }
                }
                QuoteDraftStatus.CANCELADA -> {
                    updates["cancelReason"] = cleanNote.ifBlank { "Cancelada por el usuario" }
                }
                QuoteDraftStatus.EN_PROCESO -> {
                    updates["rejectionReason"] = ""
                    if (cleanNote.isNotBlank()) updates["approverNotes"] = cleanNote
                }
                QuoteDraftStatus.POR_APROBACION -> {
                    updates["rejectionReason"] = ""
                    if (cleanNote.isNotBlank()) updates["observation"] = cleanNote
                }
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun linkPurchaseCodesToQuoteDraft(
        draftId: String,
        newCodes: List<String>,
        existingCodes: List<String> = emptyList(),
        approverNotes: String = "Órdenes de Compra generadas desde el cotizador"
    ): Result<Unit> {
        var path = "users/unknown/quote_drafts/$draftId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("quote_drafts").document(draftId)
            path = ref.path
            val mergedCodes = (existingCodes + newCodes)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(50)
            ref.update(
                mapOf(
                    "status" to QuoteDraftStatus.APROBADA.code,
                    "linkedPurchaseCodes" to mergedCodes,
                    "approverNotes" to approverNotes.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteQuoteDraft(draftId: String): Result<Unit> {
        var path = "users/unknown/quote_drafts/$draftId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("quote_drafts").document(draftId)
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

    suspend fun setFirestoreNetworkEnabled(enabled: Boolean): Result<Unit> {
        return try {
            if (enabled) {
                db.enableNetwork().await()
            } else {
                db.disableNetwork().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
