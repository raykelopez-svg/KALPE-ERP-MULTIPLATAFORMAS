package com.kalpe.app.data.market

import androidx.annotation.Keep
import com.kalpe.app.data.model.LogisticsMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties
import java.text.Normalizer
import java.util.Locale

enum class MarketVendorType(val code: String, val label: String) {
    PRODUCTOS("PRODUCTOS", "Productos e Insumos"),
    SERVICIOS("SERVICIOS", "Servicios"),
    MAQUINARIA("MAQUINARIA", "Maquinaria y Equipos"),
    MIXTO("MIXTO", "Mixto (Integral)");

    companion object {
        fun fromCode(raw: String?): MarketVendorType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PRODUCTOS
    }
}

enum class MarketLogisticsMode(val code: String, val label: String) {
    DELIVERY_GRATIS("DELIVERY_GRATIS", "Delivery Gratis"),
    RETIRO_PROPIO("RETIRO_PROPIO", "Retiro Propio"),
    FLETE_FIJO("FLETE_FIJO", "Flete Fijo"),
    A_CONVENIR("A_CONVENIR", "A Convenir");

    fun toLocalLogisticsMode(): LogisticsMode = when (this) {
        DELIVERY_GRATIS -> LogisticsMode.DELIVERY_GRATIS
        RETIRO_PROPIO -> LogisticsMode.RETIRO_PROPIO
        FLETE_FIJO -> LogisticsMode.FLETE_FIJO
        A_CONVENIR -> LogisticsMode.RETIRO_PROPIO
    }

    companion object {
        fun fromCode(raw: String?): MarketLogisticsMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: A_CONVENIR
    }
}

enum class MarketVerifiedStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    VERIFICADO("VERIFICADO", "Verificado"),
    SUSPENDIDO("SUSPENDIDO", "Suspendido");

    companion object {
        fun fromCode(raw: String?): MarketVerifiedStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

enum class MarketPlanTier(val code: String, val label: String) {
    FREE("FREE", "Gratuito"),
    PRO("PRO", "Pro"),
    ENTERPRISE("ENTERPRISE", "Enterprise");

    companion object {
        fun fromCode(raw: String?): MarketPlanTier =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: FREE
    }
}

enum class MarketItemType(val code: String, val label: String) {
    PRODUCTO("PRODUCTO", "Producto"),
    SERVICIO("SERVICIO", "Servicio"),
    ALQUILER_MAQUINARIA("ALQUILER_MAQUINARIA", "Alquiler Maquinaria");

    companion object {
        fun fromCode(raw: String?): MarketItemType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PRODUCTO
    }
}

enum class MarketPriceMode(val code: String, val label: String) {
    PRECIO_FIJO("PRECIO_FIJO", "Precio Fijo"),
    SOLO_COTIZAR("SOLO_COTIZAR", "Solo Cotizar");

    companion object {
        fun fromCode(raw: String?): MarketPriceMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PRECIO_FIJO
    }
}

enum class MarketAvailability(val code: String, val label: String) {
    EN_STOCK("EN_STOCK", "En Stock"),
    BAJO_PEDIDO("BAJO_PEDIDO", "Bajo Pedido"),
    AGOTADO("AGOTADO", "Agotado");

    companion object {
        fun fromCode(raw: String?): MarketAvailability =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EN_STOCK
    }
}

enum class MarketConnectionStatus(val code: String, val label: String) {
    CONECTADO("CONECTADO", "Conectado"),
    SOLICITUD_VIP("SOLICITUD_VIP", "Solicitud VIP"),
    VIP_APROBADO("VIP_APROBADO", "Tarifa VIP"),
    BLOQUEADO("BLOQUEADO", "Bloqueado");

    companion object {
        fun fromCode(raw: String?): MarketConnectionStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CONECTADO
    }
}

enum class MarketRfqStatus(val code: String, val label: String) {
    ABIERTA("ABIERTA", "Abierta"),
    EN_EVALUACION("EN_EVALUACION", "En Evaluación"),
    ADJUDICADA("ADJUDICADA", "Adjudicada"),
    CANCELADA("CANCELADA", "Cancelada");

    companion object {
        fun fromCode(raw: String?): MarketRfqStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ABIERTA
    }
}

enum class MarketQuoteStatus(val code: String, val label: String) {
    ENVIADA("ENVIADA", "Enviada"),
    SELECCIONADA("SELECCIONADA", "Seleccionada"),
    NO_SELECCIONADA("NO_SELECCIONADA", "No Seleccionada");

    companion object {
        fun fromCode(raw: String?): MarketQuoteStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ENVIADA
    }
}

enum class MarketOrderStatus(val code: String, val label: String) {
    ENVIADA("ENVIADA", "Enviada"),
    ACEPTADA_PROVEEDOR("ACEPTADA_PROVEEDOR", "Aceptada"),
    RECHAZADA_PROVEEDOR("RECHAZADA_PROVEEDOR", "Rechazada"),
    EN_DESPACHO("EN_DESPACHO", "En Despacho"),
    ENTREGADA("ENTREGADA", "Entregada"),
    FACTURADA("FACTURADA", "Facturada"),
    CANCELADA("CANCELADA", "Cancelada");

    companion object {
        fun fromCode(raw: String?): MarketOrderStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ENVIADA
    }
}

object MarketSearchTokens {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val splitRegex = Regex("[^a-z0-9]+")

    fun normalizeWord(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "")
    }

    fun buildTokens(vararg fields: String): List<String> {
        val tokens = linkedSetOf<String>()
        fields.forEach { field ->
            val norm = normalizeWord(field)
            if (norm.length in 2..40) {
                tokens.add(norm)
            }
            splitRegex.split(norm).forEach { part ->
                if (part.length >= 2) {
                    tokens.add(part.take(40))
                }
            }
        }
        return tokens.take(30)
    }

    fun firstSearchToken(query: String): String? {
        val norm = normalizeWord(query)
        return splitRegex.split(norm).firstOrNull { it.length >= 2 }?.take(40)
    }
}

@Keep
@IgnoreExtraProperties
data class MarketVendor(
    val id: String = "",
    val ownerUid: String = "",
    val linkedWorkspaceId: String = "",
    val companyName: String = "",
    val rif: String = "",
    val vendorType: String = MarketVendorType.PRODUCTOS.code,
    val categories: List<String> = emptyList(),
    val description: String = "",
    val phone: String = "",
    val emails: List<String> = emptyList(),
    val address: String = "",
    val mapsUrl: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val coverageZones: List<String> = emptyList(),
    val logisticsMode: String = MarketLogisticsMode.A_CONVENIR.code,
    val minOrderUsd: Double = 0.0,
    val fixedFreightUsd: Double = 0.0,
    val paymentTerms: String = "Contado",
    val verifiedStatus: String = MarketVerifiedStatus.PENDIENTE.code,
    val trustScore: Int = 500,
    val completedOrdersCount: Int = 0,
    val onTimeRatePercent: Int = 100,
    val planTier: String = MarketPlanTier.FREE.code,
    val acceptedTermsAtMillis: Long = 0L,
    val active: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun vendorTypeEnum(): MarketVendorType = MarketVendorType.fromCode(vendorType)
    fun logisticsEnum(): MarketLogisticsMode = MarketLogisticsMode.fromCode(logisticsMode)
    fun verifiedEnum(): MarketVerifiedStatus = MarketVerifiedStatus.fromCode(verifiedStatus)
    fun isVerified(): Boolean = verifiedEnum() == MarketVerifiedStatus.VERIFICADO

    companion object {
        fun fromDoc(doc: DocumentSnapshot): MarketVendor {
            val d = doc.data.orEmpty()
            return MarketVendor(
                id = doc.id,
                ownerUid = d["ownerUid"] as? String ?: "",
                linkedWorkspaceId = d["linkedWorkspaceId"] as? String ?: "",
                companyName = d["companyName"] as? String ?: "",
                rif = d["rif"] as? String ?: "",
                vendorType = d["vendorType"] as? String ?: MarketVendorType.PRODUCTOS.code,
                categories = (d["categories"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                description = d["description"] as? String ?: "",
                phone = d["phone"] as? String ?: "",
                emails = (d["emails"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                address = d["address"] as? String ?: "",
                mapsUrl = d["mapsUrl"] as? String ?: "",
                latitude = (d["latitude"] as? Number)?.toDouble() ?: 0.0,
                longitude = (d["longitude"] as? Number)?.toDouble() ?: 0.0,
                coverageZones = (d["coverageZones"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                logisticsMode = d["logisticsMode"] as? String ?: MarketLogisticsMode.A_CONVENIR.code,
                minOrderUsd = (d["minOrderUsd"] as? Number)?.toDouble() ?: 0.0,
                fixedFreightUsd = (d["fixedFreightUsd"] as? Number)?.toDouble() ?: 0.0,
                paymentTerms = d["paymentTerms"] as? String ?: "Contado",
                verifiedStatus = d["verifiedStatus"] as? String ?: MarketVerifiedStatus.PENDIENTE.code,
                trustScore = (d["trustScore"] as? Number)?.toInt() ?: 500,
                completedOrdersCount = (d["completedOrdersCount"] as? Number)?.toInt() ?: 0,
                onTimeRatePercent = (d["onTimeRatePercent"] as? Number)?.toInt() ?: 100,
                planTier = d["planTier"] as? String ?: MarketPlanTier.FREE.code,
                acceptedTermsAtMillis = (d["acceptedTermsAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                active = d["active"] as? Boolean ?: true,
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MarketTierPrice(
    val minQty: Double = 1.0,
    val unitPriceUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "minQty" to minQty.coerceAtLeast(1.0),
        "unitPriceUsd" to unitPriceUsd.coerceAtLeast(0.0)
    )

    companion object {
        fun fromMap(raw: Map<*, *>): MarketTierPrice = MarketTierPrice(
            minQty = (raw["minQty"] as? Number)?.toDouble()?.coerceAtLeast(1.0) ?: 1.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MarketListing(
    val id: String = "",
    val vendorId: String = "",
    val ownerUid: String = "",
    val vendorName: String = "",
    val vendorVerified: Boolean = false,
    val sourceWorkspaceId: String = "",
    val sourceProductId: String = "",
    val itemType: String = MarketItemType.PRODUCTO.code,
    val sku: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "",
    val uom: String = "UND",
    val priceMode: String = MarketPriceMode.PRECIO_FIJO.code,
    val publicPriceUsd: Double = 0.0,
    val includesIva: Boolean = false,
    val minQty: Double = 1.0,
    val availability: String = MarketAvailability.EN_STOCK.code,
    val coverageZones: List<String> = emptyList(),
    val searchTokens: List<String> = emptyList(),
    val priceValidUntil: String = "",
    val salesUom: String = "",
    val tierPricing: List<MarketTierPrice> = emptyList(),
    val requiresReturnableContainer: Boolean = false,
    val returnableContainerSku: String = "",
    val active: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun itemTypeEnum(): MarketItemType = MarketItemType.fromCode(itemType)
    fun priceModeEnum(): MarketPriceMode = MarketPriceMode.fromCode(priceMode)
    fun availabilityEnum(): MarketAvailability = MarketAvailability.fromCode(availability)

    fun isPriceStale15Days(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (priceModeEnum() != MarketPriceMode.PRECIO_FIJO || updatedAtMillis <= 0L) return false
        return (nowMillis - updatedAtMillis) > 15L * 24L * 60L * 60L * 1000L
    }

    fun effectivePriceFor(connection: MarketConnection?): Pair<Double, Boolean> {
        if (connection != null && connection.statusEnum() == MarketConnectionStatus.VIP_APROBADO) {
            val custom = connection.customPrices[id]
            if (custom != null && custom > 0.0) return custom to true
            if (connection.vipDiscountPercent > 0.0 && publicPriceUsd > 0.0) {
                val discounted = publicPriceUsd * (1.0 - (connection.vipDiscountPercent / 100.0))
                return discounted.coerceAtLeast(0.0) to true
            }
        }
        return publicPriceUsd to false
    }

    companion object {
        fun fromDoc(doc: DocumentSnapshot): MarketListing {
            val d = doc.data.orEmpty()
            val parsedTiers = (d["tierPricing"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { MarketTierPrice.fromMap(it) }
                .orEmpty()
            return MarketListing(
                id = doc.id,
                vendorId = d["vendorId"] as? String ?: "",
                ownerUid = d["ownerUid"] as? String ?: "",
                vendorName = d["vendorName"] as? String ?: "",
                vendorVerified = d["vendorVerified"] as? Boolean ?: false,
                sourceWorkspaceId = d["sourceWorkspaceId"] as? String ?: "",
                sourceProductId = d["sourceProductId"] as? String ?: "",
                itemType = d["itemType"] as? String ?: MarketItemType.PRODUCTO.code,
                sku = d["sku"] as? String ?: "",
                title = d["title"] as? String ?: "",
                description = d["description"] as? String ?: "",
                category = d["category"] as? String ?: "",
                uom = d["uom"] as? String ?: "UND",
                priceMode = d["priceMode"] as? String ?: MarketPriceMode.PRECIO_FIJO.code,
                publicPriceUsd = (d["publicPriceUsd"] as? Number)?.toDouble() ?: 0.0,
                includesIva = d["includesIva"] as? Boolean ?: false,
                minQty = (d["minQty"] as? Number)?.toDouble() ?: 1.0,
                availability = d["availability"] as? String ?: MarketAvailability.EN_STOCK.code,
                coverageZones = (d["coverageZones"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                searchTokens = (d["searchTokens"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                priceValidUntil = d["priceValidUntil"] as? String ?: "",
                salesUom = d["salesUom"] as? String ?: "",
                tierPricing = parsedTiers,
                requiresReturnableContainer = d["requiresReturnableContainer"] as? Boolean ?: false,
                returnableContainerSku = d["returnableContainerSku"] as? String ?: "",
                active = d["active"] as? Boolean ?: true,
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MarketConnection(
    val id: String = "",
    val buyerWorkspaceId: String = "",
    val buyerName: String = "",
    val vendorId: String = "",
    val vendorOwnerUid: String = "",
    val vendorName: String = "",
    val localSupplierId: String = "",
    val status: String = MarketConnectionStatus.CONECTADO.code,
    val vipDiscountPercent: Double = 0.0,
    val customPrices: Map<String, Double> = emptyMap(),
    val approvedCreditDays: Int = 0,
    val autoSyncPrices: Boolean = true,
    val lastSyncedAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun statusEnum(): MarketConnectionStatus = MarketConnectionStatus.fromCode(status)

    companion object {
        fun deterministicId(buyerWorkspaceId: String, vendorId: String): String =
            "${buyerWorkspaceId.trim()}_${vendorId.trim()}"

        fun fromDoc(doc: DocumentSnapshot): MarketConnection {
            val d = doc.data.orEmpty()
            val rawCustom = d["customPrices"] as? Map<*, *>
            val parsedCustom = buildMap {
                rawCustom?.forEach { (k, v) ->
                    val key = k as? String
                    val num = (v as? Number)?.toDouble()
                    if (key != null && num != null && num >= 0.0) put(key, num)
                }
            }
            return MarketConnection(
                id = doc.id,
                buyerWorkspaceId = d["buyerWorkspaceId"] as? String ?: "",
                buyerName = d["buyerName"] as? String ?: "",
                vendorId = d["vendorId"] as? String ?: "",
                vendorOwnerUid = d["vendorOwnerUid"] as? String ?: "",
                vendorName = d["vendorName"] as? String ?: "",
                localSupplierId = d["localSupplierId"] as? String ?: "",
                status = d["status"] as? String ?: MarketConnectionStatus.CONECTADO.code,
                vipDiscountPercent = (d["vipDiscountPercent"] as? Number)?.toDouble() ?: 0.0,
                customPrices = parsedCustom,
                approvedCreditDays = (d["approvedCreditDays"] as? Number)?.toInt() ?: 0,
                autoSyncPrices = d["autoSyncPrices"] as? Boolean ?: true,
                lastSyncedAtMillis = (d["lastSyncedAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

data class MarketListingImportRow(
    val sku: String,
    val title: String,
    val category: String,
    val uom: String,
    val publicPriceUsd: Double,
    val includesIva: Boolean,
    val priceMode: MarketPriceMode,
    val itemType: MarketItemType,
    val minQty: Double,
    val availability: MarketAvailability,
    val description: String,
    val priceValidUntil: String
)

data class MarketConnectionSyncResult(
    val connectionId: String,
    val localSupplierId: String,
    val importedPricesCount: Int
)

val DEFAULT_MARKET_CATEGORIES = listOf(
    "Químicos de Limpieza",
    "Materiales e Insumos",
    "EPP y Uniformes",
    "Maquinaria Industrial",
    "Ferretería y Mantenimiento",
    "Oficina y Papelería",
    "Servicios Especiales",
    "Alquiler de Equipos",
    "Otros B2B"
)

@Keep
data class MarketRfqItem(
    val sku: String = "",
    val description: String = "",
    val uom: String = "UND",
    val quantity: Double = 1.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "sku" to sku.trim().uppercase(Locale.ROOT).take(40),
        "description" to description.trim().take(160),
        "uom" to uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20),
        "quantity" to quantity.coerceAtLeast(0.01)
    )

    companion object {
        fun fromMap(raw: Map<*, *>): MarketRfqItem = MarketRfqItem(
            sku = raw["sku"] as? String ?: "",
            description = raw["description"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 1.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MarketRfq(
    val id: String = "",
    val rfqCode: String = "",
    val buyerWorkspaceId: String = "",
    val buyerOwnerUid: String = "",
    val buyerName: String = "",
    val sourceModule: String = "COMPRAS",
    val linkedSalesOpportunityId: String = "",
    val title: String = "",
    val category: String = "",
    val deliveryZone: String = "",
    val requiredDate: String = "",
    val notes: String = "",
    val items: List<MarketRfqItem> = emptyList(),
    val invitedVendorIds: List<String> = emptyList(),
    val invitedVendorOwnerUids: List<String> = emptyList(),
    val isOpenMarket: Boolean = false,
    val status: String = MarketRfqStatus.ABIERTA.code,
    val awardedVendorId: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun statusEnum(): MarketRfqStatus = MarketRfqStatus.fromCode(status)

    companion object {
        fun fromDoc(doc: DocumentSnapshot): MarketRfq {
            val d = doc.data.orEmpty()
            val rawItems = (d["items"] as? List<*>)?.mapNotNull { it as? Map<*, *> }?.map { MarketRfqItem.fromMap(it) }.orEmpty()
            return MarketRfq(
                id = doc.id,
                rfqCode = d["rfqCode"] as? String ?: "",
                buyerWorkspaceId = d["buyerWorkspaceId"] as? String ?: "",
                buyerOwnerUid = d["buyerOwnerUid"] as? String ?: "",
                buyerName = d["buyerName"] as? String ?: "",
                sourceModule = d["sourceModule"] as? String ?: "COMPRAS",
                linkedSalesOpportunityId = d["linkedSalesOpportunityId"] as? String ?: "",
                title = d["title"] as? String ?: "",
                category = d["category"] as? String ?: "",
                deliveryZone = d["deliveryZone"] as? String ?: "",
                requiredDate = d["requiredDate"] as? String ?: "",
                notes = d["notes"] as? String ?: "",
                items = rawItems,
                invitedVendorIds = (d["invitedVendorIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                invitedVendorOwnerUids = (d["invitedVendorOwnerUids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                isOpenMarket = d["isOpenMarket"] as? Boolean ?: false,
                status = d["status"] as? String ?: MarketRfqStatus.ABIERTA.code,
                awardedVendorId = d["awardedVendorId"] as? String ?: "",
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

@Keep
data class MarketQuoteItem(
    val sku: String = "",
    val description: String = "",
    val uom: String = "UND",
    val quantity: Double = 1.0,
    val unitPriceUsd: Double = 0.0,
    val includesIva: Boolean = false,
    val subtotalUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "sku" to sku.trim().uppercase(Locale.ROOT).take(40),
        "description" to description.trim().take(160),
        "uom" to uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20),
        "quantity" to quantity.coerceAtLeast(0.01),
        "unitPriceUsd" to unitPriceUsd.coerceAtLeast(0.0),
        "includesIva" to includesIva,
        "subtotalUsd" to subtotalUsd.coerceAtLeast(0.0)
    )

    companion object {
        fun fromMap(raw: Map<*, *>): MarketQuoteItem = MarketQuoteItem(
            sku = raw["sku"] as? String ?: "",
            description = raw["description"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 1.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0,
            includesIva = raw["includesIva"] as? Boolean ?: false,
            subtotalUsd = (raw["subtotalUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MarketQuote(
    val id: String = "",
    val rfqId: String = "",
    val vendorId: String = "",
    val vendorOwnerUid: String = "",
    val vendorName: String = "",
    val items: List<MarketQuoteItem> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val freightUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val deliveryDays: Int = 1,
    val paymentTerms: String = "Contado",
    val validUntil: String = "",
    val notes: String = "",
    val status: String = MarketQuoteStatus.ENVIADA.code,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun statusEnum(): MarketQuoteStatus = MarketQuoteStatus.fromCode(status)

    companion object {
        fun fromDoc(doc: DocumentSnapshot): MarketQuote {
            val d = doc.data.orEmpty()
            val rawItems = (d["items"] as? List<*>)?.mapNotNull { it as? Map<*, *> }?.map { MarketQuoteItem.fromMap(it) }.orEmpty()
            return MarketQuote(
                id = doc.id,
                rfqId = d["rfqId"] as? String ?: "",
                vendorId = d["vendorId"] as? String ?: doc.id,
                vendorOwnerUid = d["vendorOwnerUid"] as? String ?: "",
                vendorName = d["vendorName"] as? String ?: "",
                items = rawItems,
                subtotalUsd = (d["subtotalUsd"] as? Number)?.toDouble() ?: 0.0,
                ivaUsd = (d["ivaUsd"] as? Number)?.toDouble() ?: 0.0,
                freightUsd = (d["freightUsd"] as? Number)?.toDouble() ?: 0.0,
                totalUsd = (d["totalUsd"] as? Number)?.toDouble() ?: 0.0,
                deliveryDays = (d["deliveryDays"] as? Number)?.toInt() ?: 1,
                paymentTerms = d["paymentTerms"] as? String ?: "Contado",
                validUntil = d["validUntil"] as? String ?: "",
                notes = d["notes"] as? String ?: "",
                status = d["status"] as? String ?: MarketQuoteStatus.ENVIADA.code,
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

@Keep
data class MarketOrderItem(
    val sku: String = "",
    val description: String = "",
    val uom: String = "UND",
    val qty: Double = 1.0,
    val unitPriceUsd: Double = 0.0,
    val subtotalUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "sku" to sku.trim().uppercase(Locale.ROOT).take(40),
        "description" to description.trim().take(160),
        "uom" to uom.trim().uppercase(Locale.ROOT).ifBlank { "UND" }.take(20),
        "qty" to qty.coerceAtLeast(0.01),
        "unitPriceUsd" to unitPriceUsd.coerceAtLeast(0.0),
        "subtotalUsd" to subtotalUsd.coerceAtLeast(0.0)
    )

    companion object {
        fun fromMap(raw: Map<*, *>): MarketOrderItem = MarketOrderItem(
            sku = raw["sku"] as? String ?: "",
            description = raw["description"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            qty = (raw["qty"] as? Number)?.toDouble() ?: (raw["quantity"] as? Number)?.toDouble() ?: 1.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0,
            subtotalUsd = (raw["subtotalUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MarketOrder(
    val id: String = "",
    val orderCode: String = "",
    val buyerWorkspaceId: String = "",
    val buyerName: String = "",
    val buyerRif: String = "",
    val buyerPurchaseRequestId: String = "",
    val vendorId: String = "",
    val vendorOwnerUid: String = "",
    val vendorWorkspaceId: String = "",
    val vendorName: String = "",
    val sourceRfqId: String = "",
    val items: List<MarketOrderItem> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val freightUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val deliveryAddress: String = "",
    val deliveryMapsUrl: String = "",
    val paymentTerms: String = "Contado",
    val status: String = MarketOrderStatus.ENVIADA.code,
    val vendorInvoiceNumber: String = "",
    val vendorControlNumber: String = "",
    val buyerConfirmedAtMillis: Long = 0L,
    val buyerRatingDeliveredOnTime: Boolean? = null,
    val vendorRatingPaidOnTime: Boolean? = null,
    val notes: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun statusEnum(): MarketOrderStatus = MarketOrderStatus.fromCode(status)

    companion object {
        fun fromDoc(doc: DocumentSnapshot): MarketOrder {
            val d = doc.data.orEmpty()
            val rawItems = (d["items"] as? List<*>)?.mapNotNull { it as? Map<*, *> }?.map { MarketOrderItem.fromMap(it) }.orEmpty()
            return MarketOrder(
                id = doc.id,
                orderCode = d["orderCode"] as? String ?: "",
                buyerWorkspaceId = d["buyerWorkspaceId"] as? String ?: "",
                buyerName = d["buyerName"] as? String ?: "",
                buyerRif = d["buyerRif"] as? String ?: "",
                buyerPurchaseRequestId = d["buyerPurchaseRequestId"] as? String ?: "",
                vendorId = d["vendorId"] as? String ?: "",
                vendorOwnerUid = d["vendorOwnerUid"] as? String ?: "",
                vendorWorkspaceId = d["vendorWorkspaceId"] as? String ?: "",
                vendorName = d["vendorName"] as? String ?: "",
                sourceRfqId = d["sourceRfqId"] as? String ?: "",
                items = rawItems,
                subtotalUsd = (d["subtotalUsd"] as? Number)?.toDouble() ?: 0.0,
                ivaUsd = (d["ivaUsd"] as? Number)?.toDouble() ?: 0.0,
                freightUsd = (d["freightUsd"] as? Number)?.toDouble() ?: 0.0,
                totalUsd = (d["totalUsd"] as? Number)?.toDouble() ?: 0.0,
                deliveryAddress = d["deliveryAddress"] as? String ?: "",
                deliveryMapsUrl = d["deliveryMapsUrl"] as? String ?: "",
                paymentTerms = d["paymentTerms"] as? String ?: "Contado",
                status = d["status"] as? String ?: MarketOrderStatus.ENVIADA.code,
                vendorInvoiceNumber = d["vendorInvoiceNumber"] as? String ?: "",
                vendorControlNumber = d["vendorControlNumber"] as? String ?: "",
                buyerConfirmedAtMillis = (d["buyerConfirmedAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                buyerRatingDeliveredOnTime = d["buyerRatingDeliveredOnTime"] as? Boolean,
                vendorRatingPaidOnTime = d["vendorRatingPaidOnTime"] as? Boolean,
                notes = d["notes"] as? String ?: "",
                createdAtMillis = (d["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L,
                updatedAtMillis = (d["updatedAt"] as? Timestamp)?.toDate()?.time ?: 0L
            )
        }
    }
}

