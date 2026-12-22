package com.kalpe.app.data.market

import android.content.Context
import android.util.Log
import com.kalpe.app.data.firebase.FirestoreProvider
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale

private const val MARKET_REPO_TAG = "MarketRepository"

data class MarketListingPage(
    val items: List<MarketListing>,
    val lastSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

class MarketRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy { FirestoreProvider.get(appContext) }

    private fun requireUid(): String =
        Firebase.auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión con Google.")

    private fun buyerErpRoot(buyerWorkspaceId: String, isPersonalWorkspace: Boolean, uid: String): DocumentReference =
        if (isPersonalWorkspace || buyerWorkspaceId == uid) {
            db.collection("users").document(uid)
        } else {
            db.collection("workspaces").document(buyerWorkspaceId)
        }

    fun observeMyVendorProfiles(ownerUid: String): Flow<List<MarketVendor>> = callbackFlow {
        val reg = db.collection("market_vendors")
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(MARKET_REPO_TAG, "observeMyVendorProfiles failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketVendor.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyListings(vendorId: String): Flow<List<MarketListing>> = callbackFlow {
        if (vendorId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_listings")
            .whereEqualTo("vendorId", vendorId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(MARKET_REPO_TAG, "observeMyListings failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketListing.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeBuyerConnections(buyerWorkspaceId: String): Flow<List<MarketConnection>> = callbackFlow {
        if (buyerWorkspaceId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_connections")
            .whereEqualTo("buyerWorkspaceId", buyerWorkspaceId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(MARKET_REPO_TAG, "observeBuyerConnections failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketConnection.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveVendorProfile(
        existing: MarketVendor?,
        companyName: String,
        rif: String,
        vendorType: MarketVendorType,
        categories: List<String>,
        description: String,
        phone: String,
        emails: List<String>,
        address: String,
        mapsUrl: String,
        latitude: Double,
        longitude: Double,
        coverageZones: List<String>,
        logisticsMode: MarketLogisticsMode,
        minOrderUsd: Double,
        fixedFreightUsd: Double,
        paymentTerms: String,
        linkedWorkspaceId: String,
        active: Boolean,
        termsAccepted: Boolean
    ): Result<MarketVendor> = runCatchingSafe {
        val uid = requireUid()
        val cleanName = companyName.trim().take(120)
        val cleanRif = rif.trim().uppercase(Locale.ROOT).take(30)
        require(cleanName.length >= 2) { "Indica el nombre comercial de la empresa (mín. 2 caracteres)." }
        require(cleanRif.length >= 4) { "Indica un RIF o identificación fiscal válida." }
        if (existing == null) {
            require(termsAccepted) { "Debes aceptar los Términos de Intermediación Tecnológica para activar tu perfil." }
        }

        val cleanCats = categories.map { it.trim().take(48) }.filter { it.isNotBlank() }.distinct().take(20)
        val cleanEmails = emails.map { it.trim().lowercase(Locale.ROOT).take(120) }.filter { it.isNotBlank() }.distinct().take(5)
        val cleanZones = coverageZones.map { it.trim().take(60) }.filter { it.isNotBlank() }.distinct().take(20)
        val ts = FieldValue.serverTimestamp()

        if (existing == null) {
            val docId = "vnd_${uid.take(12)}_${System.currentTimeMillis().toString().takeLast(6)}"
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "linkedWorkspaceId" to linkedWorkspaceId.trim().take(128),
                "companyName" to cleanName,
                "rif" to cleanRif,
                "vendorType" to vendorType.code,
                "categories" to cleanCats,
                "description" to description.trim().take(400),
                "phone" to phone.trim().take(40),
                "emails" to cleanEmails,
                "address" to address.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "coverageZones" to cleanZones,
                "logisticsMode" to logisticsMode.code,
                "minOrderUsd" to minOrderUsd.coerceIn(0.0, 100000000.0),
                "fixedFreightUsd" to fixedFreightUsd.coerceIn(0.0, 10000000.0),
                "paymentTerms" to paymentTerms.trim().ifBlank { "Contado" }.take(60),
                "verifiedStatus" to MarketVerifiedStatus.PENDIENTE.code,
                "trustScore" to 500,
                "completedOrdersCount" to 0,
                "onTimeRatePercent" to 100,
                "planTier" to MarketPlanTier.FREE.code,
                "acceptedTermsAt" to ts,
                "active" to active,
                "createdAt" to ts,
                "updatedAt" to ts
            )
            val ref = db.collection("market_vendors").document(docId)
            ref.set(payload).await()
            val fresh = ref.get().await()
            MarketVendor.fromDoc(fresh)
        } else {
            val updates = hashMapOf<String, Any>(
                "linkedWorkspaceId" to linkedWorkspaceId.trim().take(128),
                "companyName" to cleanName,
                "rif" to cleanRif,
                "vendorType" to vendorType.code,
                "categories" to cleanCats,
                "description" to description.trim().take(400),
                "phone" to phone.trim().take(40),
                "emails" to cleanEmails,
                "address" to address.trim().take(250),
                "mapsUrl" to mapsUrl.trim().take(350),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "coverageZones" to cleanZones,
                "logisticsMode" to logisticsMode.code,
                "minOrderUsd" to minOrderUsd.coerceIn(0.0, 100000000.0),
                "fixedFreightUsd" to fixedFreightUsd.coerceIn(0.0, 10000000.0),
                "paymentTerms" to paymentTerms.trim().ifBlank { "Contado" }.take(60),
                "active" to active,
                "updatedAt" to ts
            )
            val ref = db.collection("market_vendors").document(existing.id)
            ref.update(updates).await()
            val fresh = ref.get().await()
            MarketVendor.fromDoc(fresh)
        }
    }

    suspend fun saveListing(
        vendor: MarketVendor,
        existing: MarketListing?,
        itemType: MarketItemType,
        sku: String,
        title: String,
        description: String,
        category: String,
        uom: String,
        priceMode: MarketPriceMode,
        publicPriceUsd: Double,
        includesIva: Boolean,
        minQty: Double,
        availability: MarketAvailability,
        coverageZones: List<String>,
        priceValidUntil: String,
        active: Boolean,
        sourceWorkspaceId: String = existing?.sourceWorkspaceId.orEmpty(),
        sourceProductId: String = existing?.sourceProductId.orEmpty(),
        salesUom: String = existing?.salesUom.orEmpty(),
        tierPricing: List<MarketTierPrice> = existing?.tierPricing.orEmpty(),
        requiresReturnableContainer: Boolean = existing?.requiresReturnableContainer ?: false,
        returnableContainerSku: String = existing?.returnableContainerSku.orEmpty()
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val cleanSku = sku.trim().uppercase(Locale.ROOT).take(40)
        val cleanTitle = title.trim().take(140)
        val cleanCat = category.trim().ifBlank { "Materiales e Insumos" }.take(60)
        val cleanUom = uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20)
        require(cleanSku.isNotBlank()) { "El código SKU es obligatorio." }
        require(cleanTitle.length >= 2) { "Indica un título descriptivo (mín. 2 caracteres)." }

        val effectiveZones = coverageZones.ifEmpty { vendor.coverageZones }
            .map { it.trim().take(60) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(20)
        val tokens = MarketSearchTokens.buildTokens(
            cleanSku,
            cleanTitle,
            cleanCat,
            description,
            vendor.companyName,
            effectiveZones.joinToString(" ")
        )
        val ts = FieldValue.serverTimestamp()
        val effectivePrice = if (priceMode == MarketPriceMode.SOLO_COTIZAR) 0.0 else publicPriceUsd.coerceIn(0.0, 100000000.0)

        val cleanSalesUom = salesUom.trim().uppercase(Locale.ROOT).take(20)
        val cleanReturnSku = if (requiresReturnableContainer) {
            returnableContainerSku.trim().uppercase(Locale.ROOT).take(40)
        } else {
            ""
        }
        val cleanTiers = tierPricing
            .filter { it.minQty >= 1.0 && it.unitPriceUsd > 0.0 }
            .sortedBy { it.minQty }
            .take(20)
            .map { it.toMap() }

        if (existing == null) {
            val ref = db.collection("market_listings").document()
            val payload = hashMapOf<String, Any>(
                "vendorId" to vendor.id,
                "ownerUid" to uid,
                "vendorName" to vendor.companyName.take(120),
                "vendorVerified" to vendor.isVerified(),
                "sourceWorkspaceId" to sourceWorkspaceId.trim().take(128),
                "sourceProductId" to sourceProductId.trim().take(128),
                "itemType" to itemType.code,
                "sku" to cleanSku,
                "title" to cleanTitle,
                "description" to description.trim().take(400),
                "category" to cleanCat,
                "uom" to cleanUom,
                "priceMode" to priceMode.code,
                "publicPriceUsd" to effectivePrice,
                "includesIva" to includesIva,
                "minQty" to minQty.coerceIn(0.01, 1000000.0),
                "availability" to availability.code,
                "coverageZones" to effectiveZones,
                "searchTokens" to tokens,
                "priceValidUntil" to priceValidUntil.trim().take(30),
                "salesUom" to cleanSalesUom,
                "tierPricing" to cleanTiers,
                "requiresReturnableContainer" to requiresReturnableContainer,
                "returnableContainerSku" to cleanReturnSku,
                "active" to active,
                "createdAt" to ts,
                "updatedAt" to ts
            )
            ref.set(payload).await()
            ref.id
        } else {
            val updates = hashMapOf<String, Any>(
                "vendorName" to vendor.companyName.take(120),
                "vendorVerified" to vendor.isVerified(),
                "sourceWorkspaceId" to sourceWorkspaceId.trim().take(128),
                "sourceProductId" to sourceProductId.trim().take(128),
                "itemType" to itemType.code,
                "sku" to cleanSku,
                "title" to cleanTitle,
                "description" to description.trim().take(400),
                "category" to cleanCat,
                "uom" to cleanUom,
                "priceMode" to priceMode.code,
                "publicPriceUsd" to effectivePrice,
                "includesIva" to includesIva,
                "minQty" to minQty.coerceIn(0.01, 1000000.0),
                "availability" to availability.code,
                "coverageZones" to effectiveZones,
                "searchTokens" to tokens,
                "priceValidUntil" to priceValidUntil.trim().take(30),
                "salesUom" to cleanSalesUom,
                "tierPricing" to cleanTiers,
                "requiresReturnableContainer" to requiresReturnableContainer,
                "returnableContainerSku" to cleanReturnSku,
                "active" to active,
                "updatedAt" to ts
            )
            db.collection("market_listings").document(existing.id).update(updates).await()
            existing.id
        }
    }

    suspend fun deleteListing(listingId: String): Result<Unit> = runCatchingSafe {
        requireUid()
        db.collection("market_listings").document(listingId).delete().await()
    }

    suspend fun bulkImportListings(
        vendor: MarketVendor,
        rows: List<MarketListingImportRow>
    ): Result<Int> = runCatchingSafe {
        val uid = requireUid()
        require(rows.isNotEmpty()) { "No se encontraron filas válidas para publicar." }
        val existingSnap = db.collection("market_listings")
            .whereEqualTo("vendorId", vendor.id)
            .get()
            .await()
        val existingBySku = existingSnap.documents
            .map { MarketListing.fromDoc(it) }
            .associateBy { it.sku.trim().uppercase(Locale.ROOT) }

        val ts = FieldValue.serverTimestamp()
        var count = 0
        rows.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { row ->
                val cleanSku = row.sku.trim().uppercase(Locale.ROOT).take(40)
                val cleanTitle = row.title.trim().take(140)
                if (cleanSku.isBlank() || cleanTitle.length < 2) return@forEach
                val cleanCat = row.category.trim().ifBlank { "Materiales e Insumos" }.take(60)
                val cleanUom = row.uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20)
                val tokens = MarketSearchTokens.buildTokens(
                    cleanSku, cleanTitle, cleanCat, row.description, vendor.companyName, vendor.coverageZones.joinToString(" ")
                )
                val price = if (row.priceMode == MarketPriceMode.SOLO_COTIZAR) 0.0 else row.publicPriceUsd.coerceIn(0.0, 100000000.0)
                val existing = existingBySku[cleanSku]
                if (existing != null) {
                    val ref = db.collection("market_listings").document(existing.id)
                    batch.update(
                        ref,
                        mapOf(
                            "vendorName" to vendor.companyName.take(120),
                            "vendorVerified" to vendor.isVerified(),
                            "itemType" to row.itemType.code,
                            "title" to cleanTitle,
                            "description" to row.description.trim().take(400),
                            "category" to cleanCat,
                            "uom" to cleanUom,
                            "priceMode" to row.priceMode.code,
                            "publicPriceUsd" to price,
                            "includesIva" to row.includesIva,
                            "minQty" to row.minQty.coerceIn(0.01, 1000000.0),
                            "availability" to row.availability.code,
                            "coverageZones" to vendor.coverageZones.take(20),
                            "searchTokens" to tokens,
                            "priceValidUntil" to row.priceValidUntil.trim().take(30),
                            "active" to true,
                            "updatedAt" to ts
                        )
                    )
                } else {
                    val ref = db.collection("market_listings").document()
                    batch.set(
                        ref,
                        mapOf(
                            "vendorId" to vendor.id,
                            "ownerUid" to uid,
                            "vendorName" to vendor.companyName.take(120),
                            "vendorVerified" to vendor.isVerified(),
                            "sourceWorkspaceId" to vendor.linkedWorkspaceId.take(128),
                            "sourceProductId" to "",
                            "itemType" to row.itemType.code,
                            "sku" to cleanSku,
                            "title" to cleanTitle,
                            "description" to row.description.trim().take(400),
                            "category" to cleanCat,
                            "uom" to cleanUom,
                            "priceMode" to row.priceMode.code,
                            "publicPriceUsd" to price,
                            "includesIva" to row.includesIva,
                            "minQty" to row.minQty.coerceIn(0.01, 1000000.0),
                            "availability" to row.availability.code,
                            "coverageZones" to vendor.coverageZones.take(20),
                            "searchTokens" to tokens,
                            "priceValidUntil" to row.priceValidUntil.trim().take(30),
                            "active" to true,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
                count++
            }
            batch.commit().await()
        }
        count
    }

    /**
     * Publishes an internal ERP product to Kálpe Market WITHOUT exposing internal averageCostUsd or exact stock.
     */
    suspend fun publishErpProductToMarket(
        vendor: MarketVendor,
        sourceWorkspaceId: String,
        product: Product,
        publicPriceUsd: Double,
        includesIva: Boolean,
        priceMode: MarketPriceMode,
        availability: MarketAvailability,
        priceValidUntil: String
    ): Result<String> = runCatchingSafe {
        val existingSnap = db.collection("market_listings")
            .whereEqualTo("vendorId", vendor.id)
            .whereEqualTo("sourceProductId", product.id)
            .limit(1)
            .get()
            .await()
        val existing = existingSnap.documents.firstOrNull()?.let { MarketListing.fromDoc(it) }
        saveListing(
            vendor = vendor,
            existing = existing,
            itemType = MarketItemType.PRODUCTO,
            sku = product.sku,
            title = product.description,
            description = product.specs,
            category = product.category.ifBlank { "Materiales e Insumos" },
            uom = product.uom,
            priceMode = priceMode,
            publicPriceUsd = publicPriceUsd,
            includesIva = includesIva,
            minQty = 1.0,
            availability = availability,
            coverageZones = vendor.coverageZones,
            priceValidUntil = priceValidUntil,
            active = true,
            sourceWorkspaceId = sourceWorkspaceId,
            sourceProductId = product.id
        ).getOrThrow()
    }

    suspend fun queryPublicListings(
        searchToken: String?,
        itemType: MarketItemType?,
        category: String?,
        onlyFixedPrice: Boolean,
        onlyVerified: Boolean,
        lastDocument: DocumentSnapshot?,
        pageSize: Int = 30
    ): Result<MarketListingPage> = runCatchingSafe {
        requireUid()
        var query: Query = db.collection("market_listings")
            .whereEqualTo("active", true)

        if (!searchToken.isNullOrBlank()) {
            query = query.whereArrayContains("searchTokens", searchToken)
        } else if (itemType != null) {
            query = query.whereEqualTo("itemType", itemType.code)
        } else if (!category.isNullOrBlank()) {
            query = query.whereEqualTo("category", category)
        }

        if (lastDocument != null) {
            query = query.startAfter(lastDocument)
        }
        val snap = query.limit(pageSize.toLong()).get().await()
        val raw = snap.documents.map { MarketListing.fromDoc(it) }
        val filtered = raw.filter { item ->
            val okType = itemType == null || item.itemTypeEnum() == itemType
            val okCat = category.isNullOrBlank() || item.category.equals(category, ignoreCase = true)
            val okPrice = !onlyFixedPrice || item.priceModeEnum() == MarketPriceMode.PRECIO_FIJO
            val okVer = !onlyVerified || item.vendorVerified
            okType && okCat && okPrice && okVer
        }
        MarketListingPage(
            items = filtered,
            lastSnapshot = snap.documents.lastOrNull(),
            hasMore = snap.documents.size >= pageSize
        )
    }

    suspend fun fetchVendorsByIds(vendorIds: List<String>): Result<Map<String, MarketVendor>> = runCatchingSafe {
        requireUid()
        val distinct = vendorIds.filter { it.isNotBlank() }.distinct()
        if (distinct.isEmpty()) return@runCatchingSafe emptyMap()
        val result = linkedMapOf<String, MarketVendor>()
        distinct.forEach { vid ->
            val snap = db.collection("market_vendors").document(vid).get().await()
            if (snap.exists()) {
                result[vid] = MarketVendor.fromDoc(snap)
            }
        }
        result
    }

    suspend fun fetchListingsForVendor(vendorId: String): Result<List<MarketListing>> = runCatchingSafe {
        requireUid()
        val snap = db.collection("market_listings")
            .whereEqualTo("vendorId", vendorId)
            .whereEqualTo("active", true)
            .get()
            .await()
        snap.documents.map { MarketListing.fromDoc(it) }.sortedBy { it.title }
    }

    suspend fun fetchLatestListingTimestampsForVendors(vendorIds: List<String>): Result<Map<String, Long>> = runCatchingSafe {
        requireUid()
        val out = linkedMapOf<String, Long>()
        vendorIds.filter { it.isNotBlank() }.distinct().forEach { vid ->
            val snap = db.collection("market_listings")
                .whereEqualTo("vendorId", vid)
                .whereEqualTo("active", true)
                .get()
                .await()
            val latest = snap.documents
                .map { MarketListing.fromDoc(it).updatedAtMillis }
                .maxOrNull() ?: 0L
            if (latest > 0L) out[vid] = latest
        }
        out
    }

    /**
     * 1-Touch "Agregar a mis Proveedores" + import selected Market listings into ERP supplier_prices.
     */
    suspend fun connectVendorAndImportToErp(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        buyerName: String,
        vendor: MarketVendor,
        selectedListings: List<MarketListing>,
        existingSuppliers: List<Supplier>,
        existingConnection: MarketConnection?
    ): Result<MarketConnectionSyncResult> = runCatchingSafe {
        val uid = requireUid()
        val erpRoot = buyerErpRoot(buyerWorkspaceId, isPersonalWorkspace, uid)
        val ts = FieldValue.serverTimestamp()

        val matchedSupplier = existingSuppliers.firstOrNull {
            (existingConnection != null && it.id == existingConnection.localSupplierId) ||
                (vendor.rif.isNotBlank() && it.rif.equals(vendor.rif, ignoreCase = true)) ||
                it.name.equals(vendor.companyName, ignoreCase = true)
        }

        val supplierRef = if (matchedSupplier != null) {
            erpRoot.collection("suppliers").document(matchedSupplier.id)
        } else {
            erpRoot.collection("suppliers").document()
        }

        val localLogistics = vendor.logisticsEnum().toLocalLogisticsMode()
        val corridorLabel = vendor.coverageZones.firstOrNull()?.take(80) ?: "Kálpe Market"
        val cleanEmails = vendor.emails.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.take(5)
        val anyIncludesIva = selectedListings.any { it.includesIva }

        val batch = db.batch()
        if (matchedSupplier == null) {
            batch.set(
                supplierRef,
                mapOf(
                    "userId" to uid,
                    "name" to vendor.companyName.take(120),
                    "rif" to vendor.rif.take(30),
                    "paymentTerms" to vendor.paymentTerms.ifBlank { "Contado" }.take(60),
                    "pricesIncludeIva" to anyIncludesIva,
                    "minOrderUsd" to vendor.minOrderUsd.coerceAtLeast(0.0),
                    "logisticsMode" to localLogistics.code,
                    "fixedFreightUsd" to vendor.fixedFreightUsd.coerceAtLeast(0.0),
                    "corridor" to corridorLabel,
                    "distanceKm" to 0.0,
                    "travelMinutes" to 0,
                    "phone" to vendor.phone.take(40),
                    "emails" to cleanEmails,
                    "address" to vendor.address.take(250),
                    "mapsUrl" to vendor.mapsUrl.take(350),
                    "latitude" to vendor.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to vendor.longitude.coerceIn(-180.0, 180.0),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        } else {
            batch.update(
                supplierRef,
                mapOf(
                    "name" to vendor.companyName.take(120),
                    "rif" to vendor.rif.take(30),
                    "paymentTerms" to vendor.paymentTerms.ifBlank { matchedSupplier.paymentTerms }.take(60),
                    "minOrderUsd" to vendor.minOrderUsd.coerceAtLeast(0.0),
                    "logisticsMode" to localLogistics.code,
                    "fixedFreightUsd" to vendor.fixedFreightUsd.coerceAtLeast(0.0),
                    "phone" to vendor.phone.ifBlank { matchedSupplier.phone }.take(40),
                    "emails" to cleanEmails.ifEmpty { matchedSupplier.emails },
                    "address" to vendor.address.ifBlank { matchedSupplier.address }.take(250),
                    "mapsUrl" to vendor.mapsUrl.ifBlank { matchedSupplier.mapsUrl }.take(350),
                    "latitude" to vendor.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to vendor.longitude.coerceIn(-180.0, 180.0),
                    "updatedAt" to ts
                )
            )
        }

        val connId = MarketConnection.deterministicId(buyerWorkspaceId, vendor.id)
        val connRef = db.collection("market_connections").document(connId)
        if (existingConnection == null) {
            batch.set(
                connRef,
                mapOf(
                    "buyerWorkspaceId" to buyerWorkspaceId,
                    "buyerName" to buyerName.trim().ifBlank { "Mi Empresa" }.take(120),
                    "vendorId" to vendor.id,
                    "vendorOwnerUid" to vendor.ownerUid,
                    "vendorName" to vendor.companyName.take(120),
                    "localSupplierId" to supplierRef.id,
                    "status" to MarketConnectionStatus.CONECTADO.code,
                    "vipDiscountPercent" to 0.0,
                    "customPrices" to emptyMap<String, Double>(),
                    "approvedCreditDays" to 0,
                    "autoSyncPrices" to true,
                    "lastSyncedAt" to ts,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        } else {
            batch.update(
                connRef,
                mapOf(
                    "buyerName" to buyerName.trim().ifBlank { existingConnection.buyerName }.take(120),
                    "vendorName" to vendor.companyName.take(120),
                    "localSupplierId" to supplierRef.id,
                    "lastSyncedAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        val existingPricesSnap = erpRoot.collection("supplier_prices")
            .whereEqualTo("supplierId", supplierRef.id)
            .get()
            .await()
        val existingPriceDocBySku = existingPricesSnap.documents.associateBy {
            (it.getString("productSku") ?: "").trim().uppercase(Locale.ROOT)
        }

        var importedCount = 0
        selectedListings
            .filter { it.priceModeEnum() == MarketPriceMode.PRECIO_FIJO && it.publicPriceUsd > 0.0 }
            .take(150)
            .forEach { listing ->
                val skuKey = listing.sku.trim().uppercase(Locale.ROOT).take(40)
                if (skuKey.isBlank()) return@forEach
                val (effectivePrice, isVip) = listing.effectivePriceFor(existingConnection)
                val noteTag = buildString {
                    append("[Market Sync]")
                    if (isVip) append(" [VIP]")
                    if (listing.priceValidUntil.isNotBlank()) append(" Vig. ${listing.priceValidUntil}")
                }.take(200)
                val existingDoc = existingPriceDocBySku[skuKey]
                if (existingDoc != null) {
                    batch.update(
                        existingDoc.reference,
                        mapOf(
                            "productDescription" to listing.title.take(140),
                            "supplierName" to vendor.companyName.take(120),
                            "unitPriceUsd" to effectivePrice.coerceAtLeast(0.01),
                            "includesIva" to listing.includesIva,
                            "presentation" to listing.uom.take(20),
                            "notes" to noteTag,
                            "updatedAt" to ts
                        )
                    )
                } else {
                    val priceRef = erpRoot.collection("supplier_prices").document()
                    batch.set(
                        priceRef,
                        mapOf(
                            "userId" to uid,
                            "productSku" to skuKey,
                            "productDescription" to listing.title.take(140),
                            "supplierId" to supplierRef.id,
                            "supplierName" to vendor.companyName.take(120),
                            "unitPriceUsd" to effectivePrice.coerceAtLeast(0.01),
                            "includesIva" to listing.includesIva,
                            "presentation" to listing.uom.take(20),
                            "notes" to noteTag,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
                importedCount++
            }

        batch.commit().await()
        MarketConnectionSyncResult(
            connectionId = connId,
            localSupplierId = supplierRef.id,
            importedPricesCount = importedCount
        )
    }

    suspend fun syncConnectionPricesToErp(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        connection: MarketConnection,
        localSupplier: Supplier
    ): Result<Int> = runCatchingSafe {
        val uid = requireUid()
        val erpRoot = buyerErpRoot(buyerWorkspaceId, isPersonalWorkspace, uid)
        val listings = fetchListingsForVendor(connection.vendorId).getOrThrow()
            .filter { it.priceModeEnum() == MarketPriceMode.PRECIO_FIJO && it.publicPriceUsd > 0.0 }
        require(listings.isNotEmpty()) { "Este proveedor no tiene precios públicos fijos activos para sincronizar." }

        val existingPricesSnap = erpRoot.collection("supplier_prices")
            .whereEqualTo("supplierId", localSupplier.id)
            .get()
            .await()
        val existingPriceDocBySku = existingPricesSnap.documents.associateBy {
            (it.getString("productSku") ?: "").trim().uppercase(Locale.ROOT)
        }

        val ts = FieldValue.serverTimestamp()
        val batch = db.batch()
        var syncedCount = 0
        listings.take(150).forEach { listing ->
            val skuKey = listing.sku.trim().uppercase(Locale.ROOT).take(40)
            if (skuKey.isBlank()) return@forEach
            val (effectivePrice, isVip) = listing.effectivePriceFor(connection)
            val noteTag = buildString {
                append("[Market Sync]")
                if (isVip) append(" [VIP]")
                if (listing.priceValidUntil.isNotBlank()) append(" Vig. ${listing.priceValidUntil}")
            }.take(200)
            val existingDoc = existingPriceDocBySku[skuKey]
            if (existingDoc != null) {
                batch.update(
                    existingDoc.reference,
                    mapOf(
                        "productDescription" to listing.title.take(140),
                        "supplierName" to localSupplier.name.take(120),
                        "unitPriceUsd" to effectivePrice.coerceAtLeast(0.01),
                        "includesIva" to listing.includesIva,
                        "presentation" to listing.uom.take(20),
                        "notes" to noteTag,
                        "updatedAt" to ts
                    )
                )
            } else {
                val priceRef = erpRoot.collection("supplier_prices").document()
                batch.set(
                    priceRef,
                    mapOf(
                        "userId" to uid,
                        "productSku" to skuKey,
                        "productDescription" to listing.title.take(140),
                        "supplierId" to localSupplier.id,
                        "supplierName" to localSupplier.name.take(120),
                        "unitPriceUsd" to effectivePrice.coerceAtLeast(0.01),
                        "includesIva" to listing.includesIva,
                        "presentation" to listing.uom.take(20),
                        "notes" to noteTag,
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
            syncedCount++
        }
        batch.update(
            db.collection("market_connections").document(connection.id),
            mapOf("lastSyncedAt" to ts, "updatedAt" to ts)
        )
        batch.commit().await()
        syncedCount
    }

    suspend fun convertMarketOrderToDsdSalesOrder(
        order: MarketOrder,
        workspaceId: String,
        actorName: String
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val cleanWs = workspaceId.trim()
        require(cleanWs.isNotBlank()) { "Vincula un Espacio Corporativo con Distribución DSD para convertir el pedido." }
        require(order.items.isNotEmpty()) { "El pedido B2B no contiene ítems." }

        val wsRoot = db.collection("workspaces").document(cleanWs)
        val settingsSnap = wsRoot.collection("settings").document("global").get().await()
        val configuredCompanyId = settingsSnap.getString("activeCompanyId")?.trim().orEmpty()
        val companyId = if (configuredCompanyId.isNotBlank()) {
            configuredCompanyId
        } else {
            wsRoot.collection("companies").limit(1).get().await().documents.firstOrNull()?.id.orEmpty()
        }
        require(companyId.isNotBlank()) { "No se encontró una empresa activa en el espacio vinculado." }

        val clientsSnap = wsRoot.collection("clients").get().await()
        val matchedClientDoc = clientsSnap.documents.firstOrNull { doc ->
            val rif = doc.getString("rif")?.trim().orEmpty()
            val name = doc.getString("name")?.trim().orEmpty()
            (order.buyerRif.isNotBlank() && rif.equals(order.buyerRif.trim(), ignoreCase = true)) ||
                name.equals(order.buyerName.trim(), ignoreCase = true)
        }
        val clientId = matchedClientDoc?.id
            ?: "mkt_${order.buyerWorkspaceId.ifBlank { order.id }.replace(Regex("[^A-Za-z0-9_-]"), "_").take(50)}"
        val clientName = (matchedClientDoc?.getString("name")?.takeIf { it.isNotBlank() }
            ?: order.buyerName.trim().ifBlank { "Cliente Market B2B" }).take(120)

        val productsSnap = wsRoot.collection("products").get().await()
        val productIdBySku = productsSnap.documents.associate { doc ->
            (doc.getString("sku") ?: "").trim().uppercase(Locale.ROOT) to doc.id
        }

        val existingOrdersCount = wsRoot.collection("sales_orders").get().await().size()
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        val orderCode = "PED-${today.take(4)}-${(existingOrdersCount + 1).toString().padStart(4, '0')}"

        val mappedItems = order.items.take(200).map { line ->
            val cleanSku = line.sku.trim().uppercase(Locale.ROOT).take(40)
            val qty = line.qty.coerceAtLeast(0.01)
            val lineTotal = if (line.subtotalUsd > 0.0) line.subtotalUsd else qty * line.unitPriceUsd
            mapOf(
                "productId" to (productIdBySku[cleanSku] ?: ""),
                "productSku" to cleanSku,
                "productName" to line.description.trim().ifBlank { cleanSku }.take(140),
                "uom" to line.uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20),
                "quantity" to qty,
                "bonusQty" to 0.0,
                "unitPriceUsd" to line.unitPriceUsd.coerceAtLeast(0.0),
                "ivaPercent" to 16,
                "lineTotalUsd" to lineTotal.coerceAtLeast(0.0)
            )
        }

        val ts = FieldValue.serverTimestamp()
        val salesOrderRef = wsRoot.collection("sales_orders").document()
        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "orderCode" to orderCode,
            "clientId" to clientId,
            "clientName" to clientName,
            "sellerName" to actorName.trim().ifBlank { "Portal Proveedor" }.take(100),
            "routeZone" to "Kálpe Market B2B",
            "priceListId" to "",
            "orderMode" to "MARKET_B2B",
            "items" to mappedItems,
            "subtotalUsd" to order.subtotalUsd.coerceAtLeast(0.0),
            "ivaUsd" to order.ivaUsd.coerceAtLeast(0.0),
            "totalUsd" to order.totalUsd.coerceAtLeast(0.0),
            "paymentType" to if (order.paymentTerms.contains("CONTAD", ignoreCase = true)) "CONTADO" else "CREDITO",
            "creditOverrideApproved" to false,
            "creditOverrideBy" to "",
            "dispatchLoadId" to "",
            "deliveryDate" to today,
            "status" to "CONFIRMADO",
            "sourceMarketOrderId" to order.id,
            "notes" to "Importado desde Kálpe Market (${order.orderCode})".take(400),
            "createdAt" to ts,
            "updatedAt" to ts
        )
        salesOrderRef.set(payload).await()

        if (order.statusEnum() == MarketOrderStatus.ENVIADA) {
            db.collection("market_orders").document(order.id).update(
                mapOf(
                    "status" to MarketOrderStatus.ACEPTADA_PROVEEDOR.code,
                    "updatedAt" to ts
                )
            ).await()
        }
        orderCode
    }

    private suspend inline fun <T> runCatchingSafe(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        Log.e(MARKET_REPO_TAG, "Firestore error: ${e.code} - ${e.message}", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "Error de permisos o red en Kálpe Market."))
    } catch (e: Exception) {
        Log.e(MARKET_REPO_TAG, "Unexpected error: ${e.message}", e)
        Result.failure(e)
    }
}
