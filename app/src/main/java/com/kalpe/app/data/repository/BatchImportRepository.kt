package com.kalpe.app.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.importer.ParsedDotationRow
import com.kalpe.app.data.importer.ParsedProductRow
import com.kalpe.app.data.importer.ParsedSupplierPriceRow
import com.kalpe.app.data.importer.ParsedSupplierRow
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.SupplierPriceEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale

/**
 * Dedicated repository for bulk catalog imports (Products, Suppliers, Supplier Prices,
 * Client Dotations) and multi-supplier consolidated Purchase Order generation.
 */
class BatchImportRepository(
    private val dbProvider: Lazy<FirebaseFirestore>,
    private val workspaceSession: WorkspaceSession
) {
    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder al ERP.")

    private fun userRoot(uid: String) = workspaceSession.resolveRoot(db, uid)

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
}
