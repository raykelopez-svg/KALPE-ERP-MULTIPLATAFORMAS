package com.kalpe.app.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AssignedWorkerRef
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.util.GeoDistanceHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Dedicated repository for Special Services lifecycle, return reconciliation,
 * and dual-inventory transfers between Main Inventory and Special Service Pool.
 */
class SpecialServicesRepository(
    private val dbProvider: Lazy<FirebaseFirestore>,
    private val workspaceSession: WorkspaceSession
) {
    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder al ERP.")

    private fun userRoot(uid: String) = workspaceSession.resolveRoot(db, uid)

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

            val resolvedGeo = GeoDistanceHelper.resolveCoordinates(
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

                val compRef = company?.id?.takeIf { it.isNotBlank() }?.let { companiesCol.document(it) }
                val compSnap = compRef?.let { tx.get(it) }

                val prodIdsToRead = deltas.mapNotNull { (item, _) ->
                    val target = item.effectiveReturnTarget()
                    if (target == "MAIN" || target == "PRINCIPAL") {
                        item.productId.takeIf { it.isNotBlank() && it in productsById }
                            ?: productsById.values.firstOrNull {
                                it.companyId == svc.companyId && it.sku.equals(item.sku, ignoreCase = true)
                            }?.id
                    } else null
                }.distinct()

                val spIdsToRead = deltas.mapNotNull { (item, _) ->
                    val target = item.effectiveReturnTarget()
                    if (target == "SPECIAL_POOL" || target == "RETORNABLE") {
                        item.productId.takeIf { it.isNotBlank() && it in specialInventoryById }
                            ?: specialInventoryById.values.firstOrNull {
                                it.companyId == svc.companyId && it.code.equals(item.sku, ignoreCase = true)
                            }?.id
                    } else null
                }.distinct()

                val prodSnaps = prodIdsToRead.associateWith { tx.get(productsCol.document(it)) }
                val spSnaps = spIdsToRead.associateWith { tx.get(specialInvCol.document(it)) }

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
                            "notes" to "Transferencia desde Inventario Retornable hacia Inventario Principal${if (cleanNote.isNotBlank()) " • $cleanNote" else ""}".take(240),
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
                            "category" to specialItem.category.ifBlank { "Productos y Materiales" }.take(60),
                            "uom" to specialItem.uom.ifBlank { "UND" }.take(20),
                            "specs" to "Desde Inventario Retornable".take(160),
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

    private fun computeEndDateIso(startIso: String, durationDays: Int): String {
        if (startIso.length < 10) return ""
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(startIso.take(10)) ?: return ""
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_MONTH, (durationDays - 1).coerceAtLeast(0))
            }
            sdf.format(cal.time)
        }.getOrDefault("")
    }
}
