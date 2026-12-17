package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.importer.ParsedDotationRow
import com.example.data.importer.ParsedProductRow
import com.example.data.importer.ParsedSupplierPriceRow
import com.example.data.importer.ParsedSupplierRow
import com.example.data.model.ClientDotationItem
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteScope
import com.example.data.model.DeliveryNoteType
import com.example.data.model.DotationFrequency
import com.example.data.model.ErpLineItem
import com.example.data.model.KardexMovement
import com.example.data.model.LogisticsMode
import com.example.data.model.MovementType
import com.example.data.model.PaymentInstrument
import com.example.data.model.Product
import com.example.data.model.PurchaseRequest
import com.example.data.model.PurchaseStatus
import com.example.data.model.PurchaseUrgency
import com.example.data.model.ServiceModality
import com.example.data.model.SpecialService
import com.example.data.model.SpecialServiceStatus
import com.example.data.model.Supplier
import com.example.data.model.SupplierCorridorPlan
import com.example.data.model.SupplierPriceEntry
import com.example.data.model.WorkspaceSettings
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
        lazy { com.example.data.firebase.FirestoreProvider.get(context) },
        workspaceSession
    )

    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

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

    fun observeCompanies(): Flow<List<Company>> = observeSubcollection("companies", Company::class.java)
    fun observeProducts(): Flow<List<Product>> = observeSubcollection("products", Product::class.java)
    fun observeSuppliers(): Flow<List<Supplier>> = observeSubcollection("suppliers", Supplier::class.java)
    fun observeClients(): Flow<List<ClientSite>> = observeSubcollection("clients", ClientSite::class.java)
    fun observeKardex(): Flow<List<KardexMovement>> = observeSubcollection("kardex", KardexMovement::class.java)
    fun observeDeliveryNotes(): Flow<List<DeliveryNote>> = observeSubcollection("delivery_notes", DeliveryNote::class.java)
    fun observePurchaseRequests(): Flow<List<PurchaseRequest>> = observeSubcollection("purchase_requests", PurchaseRequest::class.java)
    fun observeSupplierPrices(): Flow<List<SupplierPriceEntry>> = observeSubcollection("supplier_prices", SupplierPriceEntry::class.java)
    fun observeClientDotations(): Flow<List<ClientDotationItem>> = observeSubcollection("client_dotations", ClientDotationItem::class.java)
    fun observeSpecialServices(): Flow<List<SpecialService>> = observeSubcollection("special_services", SpecialService::class.java)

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
     * Wipes any previous/mock data in the given workspace and loads the 100% real
     * Archivo 1 dataset strictly separated across APT, MANSERCA, GRUPO MANSERCA, and CONSULVEN.
     */
    suspend fun loadMansercaArchivo1IntoWorkspace(
        context: Context,
        workspaceId: String,
        wipeFirst: Boolean = true,
        onStatus: (String) -> Unit = {}
    ): Result<com.example.data.seed.MansercaRealDataLoader.LoadSummary> {
        val path = "workspaces/$workspaceId"
        return try {
            val uid = requireUserId()
            val root = db.collection("workspaces").document(workspaceId)
            val summary = com.example.data.seed.MansercaRealDataLoader.loadMansercaArchivo1(
                context = context,
                db = db,
                root = root,
                uid = uid,
                wipeFirst = wipeFirst,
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
     * Initializes a brand-new completely empty project (0 mock items, 0 Manserca items),
     * optionally creating the user's first custom company.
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
        firstCompanyRif: String? = null
    ): Result<Unit> {
        val path = "workspaces/$workspaceId/settings/global"
        return try {
            val uid = requireUserId()
            val root = db.collection("workspaces").document(workspaceId)
            com.example.data.seed.MansercaRealDataLoader.initializeBlankProject(
                db = db,
                root = root,
                uid = uid,
                projectName = projectName,
                firstCompanyName = firstCompanyName,
                firstCompanyShortName = firstCompanyShortName,
                firstCompanyRif = firstCompanyRif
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

            com.example.data.seed.MansercaRealDataLoader.initializeBlankProject(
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

    suspend fun createCompany(
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String = "",
        pdfHeaderNote: String = "",
        pdfFooterNote: String = "",
        pdfDeliveryIntro: String = "",
        pdfMachineryIntro: String = ""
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
            val ref = userRoot(uid).collection("companies").document()
            path = ref.path
            val ts = FieldValue.serverTimestamp()
            ref.set(mapOf(
                "userId" to uid,
                "name" to cleanName,
                "shortName" to cleanShort,
                "rif" to cleanRif,
                "fiscalAddress" to fiscalAddress.trim().take(250),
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
            )).await()

            // Auto-activate this company if settings/global is missing or has no activeCompanyId yet.
            runCatching {
                val settingsRef = userRoot(uid).collection("settings").document("global")
                val settingsSnap = settingsRef.get().await()
                if (!settingsSnap.exists()) {
                    settingsRef.set(
                        mapOf(
                            "userId" to uid,
                            "bcvRate" to com.example.data.seed.MansercaRealDataLoader.DEFAULT_BCV_RATE,
                            "activeCompanyId" to ref.id,
                            "seeded" to true,
                            "dataVersion" to com.example.data.seed.MansercaRealDataLoader.BLANK_DATA_VERSION,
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
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String? = null,
        pdfHeaderNote: String? = null,
        pdfFooterNote: String? = null,
        pdfDeliveryIntro: String? = null,
        pdfMachineryIntro: String? = null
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
            val ref = userRoot(uid).collection("companies").document(companyId)
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "shortName" to cleanShort,
                "rif" to cleanRif,
                "fiscalAddress" to fiscalAddress.trim().take(250),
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
        specs: String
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
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                ref.set(mapOf(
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
                )).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(mapOf(
                    "sku" to cleanSku,
                    "category" to cleanCat,
                    "description" to cleanDesc,
                    "uom" to cleanUom,
                    "ivaPercent" to cleanIva,
                    "averageCostUsd" to averageCostUsd,
                    "minStock" to minStock,
                    "specs" to specs.trim().take(200),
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
        mapsUrl: String = ""
    ): Result<Unit> {
        var path = "users/unknown/suppliers"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            val cleanRif = rif.trim().uppercase(Locale.ROOT).take(30)
            require(cleanName.length >= 2) { "Nombre del proveedor requerido." }
            require(cleanRif.length >= 4) { "RIF del proveedor requerido." }
            val cleanEmails = emails.map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.contains("@") }
                .distinct()
                .take(10)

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
                "phone" to phone.trim().take(40),
                "emails" to cleanEmails,
                "address" to address.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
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
        operatorCount: Int = 0,
        utilityCount: Int = 0,
        vacationerCount: Int = 0,
        uniformType: String = "",
        eppFrequency: String = "SEMESTRAL",
        eppProfileNotes: String = ""
    ): Result<Unit> {
        var path = "users/unknown/clients"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanName.length >= 2) { "Nombre de estructura o cliente requerido." }

            val resolvedGeo = com.example.data.util.GeoDistanceHelper.resolveCoordinates(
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
                "contactName" to contactName.trim().take(100),
                "contactPhone" to contactPhone.trim().take(40),
                "dotationSummary" to dotationSummary.trim().take(300),
                "assignedLeaderWorkerId" to assignedLeaderWorkerId.trim().take(128),
                "assignedLeaderName" to assignedLeaderName.trim().take(120),
                "operatorCount" to operatorCount.coerceIn(0, 5000),
                "utilityCount" to utilityCount.coerceIn(0, 5000),
                "vacationerCount" to vacationerCount.coerceIn(0, 5000),
                "uniformType" to uniformType.trim().take(120),
                "eppFrequency" to eppFrequency.trim().ifBlank { "SEMESTRAL" }.take(40),
                "eppProfileNotes" to eppProfileNotes.trim().take(300),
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
        specialServiceId: String = "",
        specialServiceCode: String = "",
        linkedSourceNoteId: String = ""
    ): Result<String> {
        var path = "users/unknown/delivery_notes"
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty()) { "Agrega al menos un producto a la nota." }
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
                require(qty > 0.0) { "Cantidad inválida para ${prod.description}." }
                if (!isReturn) {
                    require(prod.currentStock >= qty) {
                        "Stock insuficiente en ${prod.description} (${prod.sku}): disponible ${prod.currentStock} ${prod.uom}."
                    }
                }
            }

            val root = userRoot(uid)
            val prefix = when {
                isReturn && noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NR-EPP"
                isReturn && noteScope == DeliveryNoteScope.MIXTO -> "NR-MIX"
                isReturn -> "NR-${company.prefixNe.removePrefix("NE-").ifBlank { "GRL" }}"
                serviceType == ServiceModality.SERVICIO_ESPECIAL && noteScope == DeliveryNoteScope.MIXTO -> "SE-MIX"
                serviceType == ServiceModality.SERVICIO_ESPECIAL -> "SE-${company.prefixNe}"
                noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NE-EPP"
                noteScope == DeliveryNoteScope.MIXTO -> "NE-MIX"
                else -> company.prefixNe
            }
            val controlNumber = String.format(Locale.US, "%s-2026-%04d", prefix, company.nextNeNumber)
            val noteRef = root.collection("delivery_notes").document()
            path = noteRef.path
            val ts = FieldValue.serverTimestamp()

            val lineItems = items.map { (prod, qty) ->
                ErpLineItem(
                    productId = prod.id,
                    sku = prod.sku,
                    description = prod.description,
                    uom = prod.uom,
                    quantity = qty,
                    unitCostUsd = prod.averageCostUsd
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
                "workerName" to workerName.trim().take(120),
                "workerCedula" to workerCedula.trim().take(30),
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
                        if (returnReason.isNotBlank()) append(" • ${returnReason.trim()}")
                    }.take(240)
                } else {
                    buildString {
                        append("Despacho")
                        if (serviceType == ServiceModality.SERVICIO_ESPECIAL) append(" Serv. Especial")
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

            batch.commit().await()
            Result.success(controlNumber)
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
        actorName: String
    ): Result<Unit> {
        var path = "users/unknown/delivery_notes/${note.id}"
        return try {
            val uid = requireUserId()
            require(!note.voided()) { "Esta nota ya fue anulada." }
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

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
        items: List<Pair<Product, Double>>
    ): Result<String> {
        var path = "users/unknown/purchase_requests"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.length >= 2) { "Indica un título para la solicitud." }
            require(items.isNotEmpty()) { "Selecciona al menos un producto a comprar." }

            val lineItems = items.map { (prod, qty) ->
                require(qty > 0.0) { "Cantidad inválida para ${prod.sku}." }
                ErpLineItem(
                    productId = prod.id,
                    sku = prod.sku,
                    description = prod.description,
                    uom = prod.uom,
                    quantity = qty,
                    unitCostUsd = prod.averageCostUsd
                )
            }
            val subtotal = lineItems.sumOf { it.lineTotalUsd() }
            val iva = items.sumOf { (prod, qty) -> qty * prod.averageCostUsd * (prod.ivaPercent / 100.0) }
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
                "supplierName" to (supplier?.name ?: "Por definir con IA"),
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
            val ref = userRoot(uid).collection("purchase_requests").document(request.id)
            path = ref.path
            val targetStatus = if (approve) PurchaseStatus.APROBADA.code else PurchaseStatus.RECHAZADA.code
            ref.update(mapOf(
                "status" to targetStatus,
                "approverNotes" to approverNotes.trim().take(300),
                "supplierId" to supplierId.take(128),
                "supplierName" to supplierName.take(120),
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

            request.parsedItems().forEach { item ->
                val prod = productsById[item.productId]
                if (prod != null) {
                    val newStock = prod.currentStock + item.quantity
                    val weightedAvgCost = if (newStock > 0.0) {
                        ((prod.currentStock * prod.averageCostUsd) + (item.quantity * item.unitCostUsd)) / newStock
                    } else item.unitCostUsd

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
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to MovementType.ENTRADA_COMPRA.code,
                        "documentRef" to request.requestCode,
                        "quantity" to item.quantity,
                        "unitCostUsd" to item.unitCostUsd,
                        "resultingStock" to newStock,
                        "notes" to "Recepción compra proveedor: ${request.supplierName}",
                        "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                        "createdAt" to ts
                    ))
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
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
            require(request.status != PurchaseStatus.RECHAZADA.code) {
                "No se puede registrar pago o reintegro en una orden rechazada."
            }
            require(paidAmountUsd >= 0.0 && refundAmountUsd >= 0.0) {
                "Los montos de pago y reintegro no pueden ser negativos."
            }
            val ref = userRoot(uid).collection("purchase_requests").document(request.id)
            path = ref.path
            ref.update(mapOf(
                "paymentMethod" to (paymentMethod?.code ?: request.paymentMethod).take(40),
                "paymentReference" to paymentReference.trim().take(100),
                "paymentBank" to paymentBank.trim().take(80),
                "paymentDate" to paymentDate.trim().take(30),
                "paidAmountUsd" to paidAmountUsd,
                "refundAmountUsd" to refundAmountUsd,
                "refundReference" to refundReference.trim().take(100),
                "refundReason" to refundReason.trim().take(240),
                "refundDate" to refundDate.trim().take(30),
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

    suspend fun saveSpecialService(
        existingId: String?,
        company: Company,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        serviceDescription: String,
        scheduledDate: String,
        supervisorName: String,
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        existingCount: Int,
        assignedMachineryIds: List<String> = emptyList(),
        assignedMachinerySummary: String = ""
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

            val payload = mutableMapOf<String, Any>(
                "clientName" to cleanClient,
                "siteLocation" to siteLocation.trim().take(200),
                "serviceDescription" to cleanDesc,
                "scheduledDate" to scheduledDate.trim().take(30),
                "supervisorName" to supervisorName.trim().take(100),
                "estimatedCostUsd" to estimatedCostUsd,
                "billedAmountUsd" to billedAmountUsd,
                "status" to status.code,
                "assignedMachineryIds" to assignedMachineryIds.take(50),
                "assignedMachinerySummary" to assignedMachinerySummary.trim().take(400),
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["companyId"] = company.id
                payload["serviceCode"] = resolvedCode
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
        frequency: DotationFrequency
    ): Result<Unit> {
        var path = "users/unknown/client_dotations"
        return try {
            val uid = requireUserId()
            val cleanSku = productSku.trim().uppercase(Locale.ROOT).take(40)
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
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/products"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Selecciona una empresa activa primero." }
            require(rows.isNotEmpty()) { "No hay productos válidos para importar." }

            val col = userRoot(uid).collection("products")
            path = col.path
            val ts = FieldValue.serverTimestamp()

            if (replaceExisting && existingCompanyProducts.isNotEmpty()) {
                existingCompanyProducts.chunked(380).forEach { chunk ->
                    val delBatch = db.batch()
                    chunk.forEach { prod -> delBatch.delete(col.document(prod.id)) }
                    delBatch.commit().await()
                }
            }

            val existingBySku = if (replaceExisting) emptyMap() else {
                existingCompanyProducts.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
            }
            val deduped = linkedMapOf<String, ParsedProductRow>()
            rows.forEach { row -> deduped[row.sku.trim().uppercase(Locale.ROOT)] = row }

            var created = 0
            var updated = 0
            deduped.values.toList().chunked(380).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val existing = existingBySku[row.sku]
                    if (existing != null) {
                        batch.update(
                            col.document(existing.id),
                            mapOf(
                                "sku" to row.sku,
                                "category" to row.category,
                                "description" to row.description,
                                "uom" to row.uom,
                                "ivaPercent" to row.ivaPercent,
                                "averageCostUsd" to row.averageCostUsd,
                                "minStock" to row.minStock,
                                "currentStock" to row.currentStock,
                                "specs" to row.specs,
                                "updatedAt" to ts
                            )
                        )
                        updated++
                    } else {
                        batch.set(
                            col.document(),
                            mapOf(
                                "userId" to uid,
                                "companyId" to companyId,
                                "sku" to row.sku,
                                "category" to row.category,
                                "description" to row.description,
                                "uom" to row.uom,
                                "ivaPercent" to row.ivaPercent,
                                "averageCostUsd" to row.averageCostUsd,
                                "minStock" to row.minStock,
                                "currentStock" to row.currentStock,
                                "specs" to row.specs,
                                "createdAt" to ts,
                                "updatedAt" to ts
                            )
                        )
                        created++
                    }
                }
                batch.commit().await()
            }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importSuppliersBatch(
        rows: List<ParsedSupplierRow>,
        existingSuppliers: List<Supplier>
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/suppliers"
        return try {
            val uid = requireUserId()
            require(rows.isNotEmpty()) { "No hay proveedores válidos para importar." }

            val col = userRoot(uid).collection("suppliers")
            path = col.path
            val ts = FieldValue.serverTimestamp()
            val byName = existingSuppliers.associateBy { it.name.trim().lowercase(Locale.ROOT) }

            var created = 0
            var updated = 0
            rows.chunked(380).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val existing = byName[row.name.trim().lowercase(Locale.ROOT)]
                    val payload = mutableMapOf<String, Any>(
                        "name" to row.name,
                        "rif" to row.rif,
                        "paymentTerms" to row.paymentTerms,
                        "pricesIncludeIva" to row.pricesIncludeIva,
                        "minOrderUsd" to row.minOrderUsd,
                        "logisticsMode" to row.logisticsMode.code,
                        "fixedFreightUsd" to row.fixedFreightUsd,
                        "corridor" to row.corridor,
                        "distanceKm" to row.distanceKm,
                        "travelMinutes" to row.travelMinutes,
                        "phone" to row.phone,
                        "updatedAt" to ts
                    )
                    if (existing != null) {
                        batch.update(col.document(existing.id), payload)
                        updated++
                    } else {
                        payload["userId"] = uid
                        payload["createdAt"] = ts
                        batch.set(col.document(), payload)
                        created++
                    }
                }
                batch.commit().await()
            }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importSupplierPricesBatch(
        rows: List<ParsedSupplierPriceRow>,
        existingSuppliers: List<Supplier>,
        existingPrices: List<SupplierPriceEntry>
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/supplier_prices"
        return try {
            val uid = requireUserId()
            require(rows.isNotEmpty()) { "No hay precios de proveedor válidos para importar." }

            val root = userRoot(uid)
            val supCol = root.collection("suppliers")
            val priceCol = root.collection("supplier_prices")
            path = priceCol.path
            val ts = FieldValue.serverTimestamp()

            // Ensure every referenced supplier name exists in directory
            val supplierIdByLowerName = existingSuppliers
                .associate { it.name.trim().lowercase(Locale.ROOT) to (it.id to it.name) }
                .toMutableMap()

            val missingSuppliers = rows.map { it.supplierName.trim() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .filter { !supplierIdByLowerName.containsKey(it.lowercase(Locale.ROOT)) }

            if (missingSuppliers.isNotEmpty()) {
                missingSuppliers.chunked(350).forEach { chunk ->
                    val supBatch = db.batch()
                    chunk.forEach { supName ->
                        val ref = supCol.document()
                        supBatch.set(ref, mapOf(
                            "userId" to uid,
                            "name" to supName.take(120),
                            "rif" to "J-000000000",
                            "paymentTerms" to "Contado",
                            "pricesIncludeIva" to false,
                            "minOrderUsd" to 0.0,
                            "logisticsMode" to LogisticsMode.RETIRO_PROPIO.code,
                            "fixedFreightUsd" to 0.0,
                            "corridor" to "",
                            "distanceKm" to 0.0,
                            "travelMinutes" to 0,
                            "phone" to "",
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                        supplierIdByLowerName[supName.lowercase(Locale.ROOT)] = ref.id to supName.take(120)
                    }
                    supBatch.commit().await()
                }
            }

            val existingByKey = existingPrices.associateBy {
                "${it.productSku.trim().uppercase(Locale.ROOT)}|${it.supplierId}"
            }

            val deduped = linkedMapOf<String, Pair<ParsedSupplierPriceRow, Pair<String, String>>>()
            rows.forEach { row ->
                val supMatch = supplierIdByLowerName[row.supplierName.trim().lowercase(Locale.ROOT)] ?: return@forEach
                val key = "${row.productSku.trim().uppercase(Locale.ROOT)}|${supMatch.first}"
                deduped[key] = row to supMatch
            }

            var created = 0
            var updated = 0
            deduped.entries.toList().chunked(380).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (key, pair) ->
                    val (row, supMatch) = pair
                    val (supId, supName) = supMatch
                    val existing = existingByKey[key]
                    if (existing != null) {
                        batch.update(
                            priceCol.document(existing.id),
                            mapOf(
                                "productSku" to row.productSku,
                                "productDescription" to row.productDescription.ifBlank { existing.productDescription },
                                "supplierId" to supId,
                                "supplierName" to supName,
                                "unitPriceUsd" to row.unitPriceUsd,
                                "includesIva" to row.includesIva,
                                "presentation" to row.presentation,
                                "notes" to row.notes,
                                "updatedAt" to ts
                            )
                        )
                        updated++
                    } else {
                        batch.set(
                            priceCol.document(),
                            mapOf(
                                "userId" to uid,
                                "productSku" to row.productSku,
                                "productDescription" to row.productDescription,
                                "supplierId" to supId,
                                "supplierName" to supName,
                                "unitPriceUsd" to row.unitPriceUsd,
                                "includesIva" to row.includesIva,
                                "presentation" to row.presentation,
                                "notes" to row.notes,
                                "createdAt" to ts,
                                "updatedAt" to ts
                            )
                        )
                        created++
                    }
                }
                batch.commit().await()
            }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importClientDotationsBatch(
        companyId: String,
        rows: List<ParsedDotationRow>,
        existingClients: List<ClientSite>,
        existingDotations: List<ClientDotationItem>
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/client_dotations"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(rows.isNotEmpty()) { "No hay dotaciones válidas para importar." }

            val root = userRoot(uid)
            val cliCol = root.collection("clients")
            val dotCol = root.collection("client_dotations")
            path = dotCol.path
            val ts = FieldValue.serverTimestamp()

            val clientIdByLowerName = existingClients
                .filter { it.companyId == companyId }
                .associate { it.name.trim().lowercase(Locale.ROOT) to (it.id to it.name) }
                .toMutableMap()

            val missingClients = rows.map { it.clientName.trim() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .filter { !clientIdByLowerName.containsKey(it.lowercase(Locale.ROOT)) }

            if (missingClients.isNotEmpty()) {
                missingClients.chunked(350).forEach { chunk ->
                    val cliBatch = db.batch()
                    chunk.forEach { cliName ->
                        val ref = cliCol.document()
                        cliBatch.set(ref, mapOf(
                            "userId" to uid,
                            "companyId" to companyId,
                            "name" to cliName.take(120),
                            "address" to "",
                            "contactName" to "",
                            "contactPhone" to "",
                            "dotationSummary" to "Importado desde Excel MRP",
                            "createdAt" to ts,
                            "updatedAt" to ts
                        ))
                        clientIdByLowerName[cliName.lowercase(Locale.ROOT)] = ref.id to cliName.take(120)
                    }
                    cliBatch.commit().await()
                }
            }

            val existingByKey = existingDotations
                .filter { it.companyId == companyId }
                .associateBy { "${it.clientId}|${it.productSku.trim().uppercase(Locale.ROOT)}" }

            val deduped = linkedMapOf<String, Pair<ParsedDotationRow, Pair<String, String>>>()
            rows.forEach { row ->
                val cliMatch = clientIdByLowerName[row.clientName.trim().lowercase(Locale.ROOT)] ?: return@forEach
                val key = "${cliMatch.first}|${row.productSku.trim().uppercase(Locale.ROOT)}"
                deduped[key] = row to cliMatch
            }

            var created = 0
            var updated = 0
            deduped.entries.toList().chunked(380).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (key, pair) ->
                    val (row, cliMatch) = pair
                    val (cliId, cliName) = cliMatch
                    val existing = existingByKey[key]
                    if (existing != null) {
                        batch.update(
                            dotCol.document(existing.id),
                            mapOf(
                                "clientId" to cliId,
                                "clientName" to cliName,
                                "productSku" to row.productSku,
                                "productDescription" to row.productDescription.ifBlank { existing.productDescription },
                                "monthlyQuantity" to row.monthlyQuantity,
                                "frequency" to row.frequency.code,
                                "updatedAt" to ts
                            )
                        )
                        updated++
                    } else {
                        batch.set(
                            dotCol.document(),
                            mapOf(
                                "userId" to uid,
                                "companyId" to companyId,
                                "clientId" to cliId,
                                "clientName" to cliName,
                                "productSku" to row.productSku,
                                "productDescription" to row.productDescription,
                                "monthlyQuantity" to row.monthlyQuantity,
                                "frequency" to row.frequency.code,
                                "createdAt" to ts,
                                "updatedAt" to ts
                            )
                        )
                        created++
                    }
                }
                batch.commit().await()
            }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createPurchaseOrdersFromQuote(
        company: Company,
        plans: List<SupplierCorridorPlan>,
        requesterName: String,
        titlePrefix: String,
        aiNotes: String,
        modeLabel: String = "Cotizador Puntual",
        comparisonNotes: String = "",
        selectedSupplierReason: String = ""
    ): Result<List<String>> {
        var path = "users/unknown/purchase_requests"
        return try {
            val uid = requireUserId()
            val nonEmpty = plans.filter { it.lines.isNotEmpty() }
            require(nonEmpty.isNotEmpty()) { "Asigna al menos un ítem a un proveedor antes de generar las órdenes." }

            val root = userRoot(uid)
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()
            val createdCodes = mutableListOf<String>()
            var nextNum = company.nextOcNumber

            nonEmpty.forEach { plan ->
                val code = String.format(Locale.US, "%s-2026-%04d", company.prefixOc, nextNum)
                nextNum++
                createdCodes.add(code)

                val reqRef = root.collection("purchase_requests").document()
                path = reqRef.path
                val lineMaps = plan.lines.map { line ->
                    val descWithPack = if (line.packsToBuy > 0 && line.presentation.isNotBlank()) {
                        "${line.product.description} (${line.packsToBuy}× ${line.presentation})"
                    } else {
                        line.product.description
                    }
                    ErpLineItem(
                        productId = line.product.id,
                        sku = line.product.sku,
                        description = descWithPack.take(160),
                        uom = line.product.uom,
                        quantity = line.realQuantity,
                        unitCostUsd = line.unitBasePriceUsd
                    ).toMap()
                }
                val logisticsTag = when {
                    plan.meetsFreeDelivery -> "Delivery Gratis cumplido"
                    plan.freightUsd > 0.0 -> "Transporte consolidado $${String.format(Locale.US, "%.2f", plan.freightUsd)} (${plan.supplier.corridor.ifBlank { "Ruta" }})"
                    else -> "${plan.supplier.logisticsEnum().label} (Corredor: ${plan.supplier.corridor.ifBlank { "Por coordinar" }})"
                }
                val just = buildString {
                    append("Generada desde $modeLabel • $logisticsTag")
                    if (plan.logisticsSavingsUsd > 0.01) {
                        append(" • Ahorro logístico $${String.format(Locale.US, "%.2f", plan.logisticsSavingsUsd)}")
                    }
                    if (plan.missingForFreeDeliveryUsd > 0.0) {
                        append(" • Faltan $${String.format(Locale.US, "%.2f", plan.missingForFreeDeliveryUsd)} para Delivery Gratis")
                    }
                }.take(400)

                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "companyId" to company.id,
                    "requestCode" to code,
                    "title" to "${titlePrefix.trim().ifBlank { "Compra Cotizada" }} — ${plan.supplier.name}".take(140),
                    "requesterName" to requesterName.trim().ifBlank { "Compras" }.take(100),
                    "supplierId" to plan.supplier.id,
                    "supplierName" to plan.supplier.name.take(120),
                    "urgency" to PurchaseUrgency.ALTA.code,
                    "status" to PurchaseStatus.PENDIENTE.code,
                    "justification" to just,
                    "items" to lineMaps,
                    "subtotalUsd" to plan.subtotalUsd,
                    "ivaUsd" to plan.ivaUsd,
                    "withholdingUsd" to plan.withholdingUsd,
                    "totalUsd" to plan.netPayableUsd,
                    "aiRecommendation" to aiNotes.trim().take(2500),
                    "aiRecommendedSupplier" to plan.supplier.name.take(120),
                    "aiDecisionScore" to if (plan.meetsFreeDelivery) 94 else if (plan.meetsMinOrder) 84 else 72,
                    "approverNotes" to "",
                    "comparisonNotes" to comparisonNotes.trim().take(1500),
                    "selectedSupplierReason" to selectedSupplierReason.trim().take(400),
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
                )
                batch.set(reqRef, payload)
            }

            batch.update(
                root.collection("companies").document(company.id),
                mapOf("nextOcNumber" to nextNum, "updatedAt" to ts)
            )
            batch.commit().await()
            Result.success(createdCodes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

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
}
