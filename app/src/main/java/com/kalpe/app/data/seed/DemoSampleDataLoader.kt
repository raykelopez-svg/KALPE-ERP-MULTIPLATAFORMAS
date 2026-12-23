package com.kalpe.app.data.seed

import com.kalpe.app.data.model.EppCatalogData
import com.kalpe.app.data.model.EppWorkCenterCatalog
import com.kalpe.app.data.model.MachineryCatalogData
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.tasks.await
import java.util.Locale

/**
 * Initializes blank multi-tenant projects or an explicitly requested 100% fictional
 * "Demo Kálpe" sandbox dataset. Zero real customer or third-party proprietary data is bundled.
 */
object DemoSampleDataLoader {

    const val DEMO_DATA_VERSION = "kalpe_demo_v1"
    const val BLANK_DATA_VERSION = "blank_v1"
    const val DEFAULT_BCV_RATE = 52.00

    data class SpotLotSeedItem(
        val sku: String,
        val description: String,
        val category: String,
        val uom: String,
        val ivaPercent: Int,
        val quantity: Double,
        val observation: String,
        val supplierId: String,
        val unitBasePriceUsd: Double
    )

    data class LoadSummary(
        val companiesCount: Int,
        val suppliersCount: Int,
        val productsCount: Int,
        val supplierPricesCount: Int,
        val clientsCount: Int,
        val dotationsCount: Int,
        val purchaseOrdersCount: Int,
        val workersCount: Int = 0,
        val machineryCount: Int = 0,
        val maintenanceTasksCount: Int = 0
    )

    fun defaultEppCatalogs(): EppCatalogData = EppCatalogData(
        nextControlNumber = 1001,
        equipment = listOf(
            "Camisa Corporativa Manga Corta",
            "Pantalón Industrial Dril",
            "Botas de Seguridad Punta de Acero",
            "Guantes de Nitrilo Industrial",
            "Lentes de Seguridad Transparentes",
            "Mascarilla Respiratoria N95"
        ),
        workCenters = listOf(
            EppWorkCenterCatalog(name = "Sede Central", frequency = "Semestral"),
            EppWorkCenterCatalog(name = "Planta Norte", frequency = "Trimestral"),
            EppWorkCenterCatalog(name = "Centro Logístico", frequency = "Semestral")
        )
    )

    fun defaultMachineryCatalog(): MachineryCatalogData = MachineryCatalogData(
        activePeriod = "2026-01",
        nextTransferNumber = 101,
        nextReturnNumber = 101,
        technicians = listOf("Carlos Méndez (Demo)", "Laura Torres (Demo)"),
        locations = listOf("ALMACÉN PRINCIPAL", "TALLER EXTERNO", "SEDE CENTRAL", "PLANTA NORTE")
    )

    fun sampleSpotQuoteLot(): List<SpotLotSeedItem> = listOf(
        SpotLotSeedItem(
            sku = "KLP-Q001",
            description = "Desinfectante Industrial Concentrado 20L",
            category = "Químicos",
            uom = "BIDÓN",
            ivaPercent = 16,
            quantity = 12.0,
            observation = "Reposición mensual de ejemplo",
            supplierId = "demo_sup_1",
            unitBasePriceUsd = 18.50
        ),
        SpotLotSeedItem(
            sku = "KLP-E001",
            description = "Guantes de Nitrilo Reforzado (Par)",
            category = "EPP y Seguridad",
            uom = "PAR",
            ivaPercent = 16,
            quantity = 40.0,
            observation = "Dotación cuadrilla operativa",
            supplierId = "demo_sup_2",
            unitBasePriceUsd = 2.40
        ),
        SpotLotSeedItem(
            sku = "KLP-H001",
            description = "Bolsa de Basura Industrial 200L (Paq. x 10)",
            category = "Insumos de Limpieza",
            uom = "PAQ",
            ivaPercent = 16,
            quantity = 25.0,
            observation = "Consumo operativo estándar",
            supplierId = "demo_sup_1",
            unitBasePriceUsd = 4.80
        )
    )

    private class BatchWriter(private val db: FirebaseFirestore) {
        private var currentBatch: WriteBatch = db.batch()
        private var opCount = 0

        suspend fun add(block: (WriteBatch) -> Unit) {
            block(currentBatch)
            opCount++
            if (opCount >= 380) {
                flush()
            }
        }

        suspend fun flush() {
            if (opCount > 0) {
                currentBatch.commit().await()
                currentBatch = db.batch()
                opCount = 0
            }
        }
    }

    /**
     * Initializes a brand-new blank project (zero demo/sample data), optionally creating
     * the user's first custom company right away.
     */
    suspend fun initializeBlankProject(
        db: FirebaseFirestore,
        root: DocumentReference,
        uid: String,
        projectName: String = "Mi Empresa",
        firstCompanyName: String? = null,
        firstCompanyShortName: String? = null,
        firstCompanyRif: String? = null,
        bcvRate: Double = DEFAULT_BCV_RATE,
        industryProfile: String? = null,
        enabledModules: List<String>? = null
    ) {
        val ts = FieldValue.serverTimestamp()
        val batch = db.batch()

        val existingCompanyId = runCatching {
            root.collection("companies").limit(1).get().await().documents.firstOrNull()?.id
        }.getOrNull().orEmpty()

        var activeCompId = existingCompanyId

        if (activeCompId.isBlank()) {
            val fallbackName = projectName.trim().takeIf { it.length >= 2 } ?: "Mi Empresa Principal"
            val cleanCompName = firstCompanyName?.trim()
                ?.takeIf { it.length >= 2 }
                ?.take(120)
                ?: fallbackName.take(120)
            val derivedShort = cleanCompName
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString(" ")
                .ifBlank { "EMPRESA" }
                .let { if (it.length < 2) "${it}1" else it }
            val cleanCompShort = firstCompanyShortName?.trim()
                ?.takeIf { it.length >= 2 }
                ?.take(30)
                ?: derivedShort.take(30)
            val cleanCompRif = firstCompanyRif?.trim()
                ?.uppercase(Locale.ROOT)
                ?.takeIf { it.length >= 4 }
                ?.take(30)
                ?: "J-00000000-0"

            val compRef = root.collection("companies").document()
            activeCompId = compRef.id
            val compMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to cleanCompName,
                "shortName" to cleanCompShort,
                "rif" to cleanCompRif,
                "fiscalAddress" to "",
                "withholdingAgent" to false,
                "withholdingPercent" to 0,
                "warehouseName" to "Almacén Principal $cleanCompShort".take(80),
                "prefixOc" to "OC",
                "prefixNe" to "NE",
                "nextNeNumber" to 1,
                "nextOcNumber" to 1,
                "createdAt" to ts,
                "updatedAt" to ts
            )
            val cleanProfile = industryProfile?.trim()?.takeIf {
                it in setOf("SERVICIOS_MANTENIMIENTO", "MANUFACTURA_QUIMICA", "ALIMENTOS_BEBIDAS", "DISTRIBUIDORA_DSD", "COMERCIO_HORECA", "MULTIGIRO")
            }
            if (cleanProfile != null) compMap["industryProfile"] = cleanProfile
            val cleanMods = enabledModules?.map { it.trim() }?.filter { it.isNotBlank() }?.take(20)
            if (!cleanMods.isNullOrEmpty()) compMap["enabledModules"] = cleanMods
            batch.set(compRef, compMap)
        }

        val settingsRef = root.collection("settings").document("global")
        val existingSettings = runCatching { settingsRef.get().await() }.getOrNull()
        if (existingSettings?.exists() == true) {
            val currentActive = existingSettings.getString("activeCompanyId").orEmpty()
            batch.update(
                settingsRef,
                mapOf(
                    "bcvRate" to bcvRate.coerceAtLeast(1.0),
                    "activeCompanyId" to currentActive.ifBlank { activeCompId },
                    "seeded" to true,
                    "dataVersion" to BLANK_DATA_VERSION,
                    "updatedAt" to ts
                )
            )
        } else {
            batch.set(
                settingsRef,
                mapOf(
                    "userId" to uid,
                    "bcvRate" to bcvRate.coerceAtLeast(1.0),
                    "activeCompanyId" to activeCompId,
                    "seeded" to true,
                    "dataVersion" to BLANK_DATA_VERSION,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }
        batch.commit().await()
    }

    /**
     * Populates a workspace ONLY when the user explicitly opts into "Explorar con Datos de Ejemplo".
     * All companies, RIFs, SKUs, people, and assets are 100% fictional Demo Kálpe records.
     */
    suspend fun loadDemoSampleProject(
        db: FirebaseFirestore,
        root: DocumentReference,
        uid: String,
        bcvRate: Double = DEFAULT_BCV_RATE,
        onStatus: (String) -> Unit = {}
    ): LoadSummary {
        val ts = FieldValue.serverTimestamp()
        val writer = BatchWriter(db)

        val compServiciosId = "demo_comp_servicios"
        val compLogisticaId = "demo_comp_logistica"

        onStatus("Creando empresas de ejemplo Kálpe Demo...")
        val demoCompanies = listOf(
            mapOf(
                "id" to compServiciosId,
                "name" to "Kálpe Demo Servicios C.A.",
                "shortName" to "Kálpe Servicios",
                "rif" to "J-00000001-0",
                "fiscalAddress" to "Av. Principal Empresarial, Torre Demo, Piso 4",
                "withholdingAgent" to true,
                "withholdingPercent" to 75,
                "warehouseName" to "Almacén Principal",
                "prefixOc" to "OC-KS",
                "prefixNe" to "NE-KS"
            ),
            mapOf(
                "id" to compLogisticaId,
                "name" to "Kálpe Demo Logística C.A.",
                "shortName" to "Kálpe Logística",
                "rif" to "J-00000002-8",
                "fiscalAddress" to "Zona Industrial Norte, Galpón 12 (Demo)",
                "withholdingAgent" to false,
                "withholdingPercent" to 0,
                "warehouseName" to "Almacén Logístico",
                "prefixOc" to "OC-KL",
                "prefixNe" to "NE-KL"
            )
        )
        demoCompanies.forEach { c ->
            val ref = root.collection("companies").document(c["id"] as String)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "name" to c["name"]!!,
                        "shortName" to c["shortName"]!!,
                        "rif" to c["rif"]!!,
                        "fiscalAddress" to c["fiscalAddress"]!!,
                        "withholdingAgent" to c["withholdingAgent"]!!,
                        "withholdingPercent" to c["withholdingPercent"]!!,
                        "warehouseName" to c["warehouseName"]!!,
                        "prefixOc" to c["prefixOc"]!!,
                        "prefixNe" to c["prefixNe"]!!,
                        "nextNeNumber" to 1,
                        "nextOcNumber" to 2,
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        onStatus("Cargando proveedores de ejemplo...")
        val demoSuppliers = listOf(
            mapOf(
                "id" to "demo_sup_1",
                "name" to "Distribuidora Químicos Norte Demo C.A.",
                "rif" to "J-00001001-1",
                "paymentTerms" to "Crédito 15 días",
                "corridor" to "Zona Industrial Norte",
                "phone" to "+58 412 0000101"
            ),
            mapOf(
                "id" to "demo_sup_2",
                "name" to "Seguridad Industrial Kálpe Demo C.A.",
                "rif" to "J-00001002-2",
                "paymentTerms" to "Contado",
                "corridor" to "Centro Metropolitano",
                "phone" to "+58 414 0000102"
            )
        )
        demoSuppliers.forEach { s ->
            val ref = root.collection("suppliers").document(s["id"]!!)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "name" to s["name"]!!,
                        "rif" to s["rif"]!!,
                        "paymentTerms" to s["paymentTerms"]!!,
                        "pricesIncludeIva" to false,
                        "minOrderUsd" to 50.0,
                        "logisticsMode" to "DESPACHO_PROVEEDOR",
                        "fixedFreightUsd" to 0.0,
                        "corridor" to s["corridor"]!!,
                        "distanceKm" to 8.5,
                        "travelMinutes" to 25,
                        "phone" to s["phone"]!!,
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        onStatus("Cargando catálogo de productos de ejemplo...")
        val demoProducts = listOf(
            mapOf("id" to "demo_prod_1", "cid" to compServiciosId, "sku" to "KLP-Q001", "cat" to "Químicos", "desc" to "Desinfectante Industrial Concentrado 20L", "uom" to "BIDÓN", "cost" to 18.50, "min" to 5.0, "stock" to 18.0),
            mapOf("id" to "demo_prod_2", "cid" to compServiciosId, "sku" to "KLP-E001", "cat" to "EPP y Seguridad", "desc" to "Guantes de Nitrilo Reforzado (Par)", "uom" to "PAR", "cost" to 2.40, "min" to 20.0, "stock" to 65.0),
            mapOf("id" to "demo_prod_3", "cid" to compServiciosId, "sku" to "KLP-H001", "cat" to "Insumos de Limpieza", "desc" to "Bolsa de Basura Industrial 200L (Paq. x 10)", "uom" to "PAQ", "cost" to 4.80, "min" to 15.0, "stock" to 42.0),
            mapOf("id" to "demo_prod_4", "cid" to compServiciosId, "sku" to "KLP-U001", "cat" to "Uniformes", "desc" to "Botas de Seguridad Punta de Acero", "uom" to "PAR", "cost" to 32.00, "min" to 6.0, "stock" to 14.0),
            mapOf("id" to "demo_prod_5", "cid" to compLogisticaId, "sku" to "KLP-L001", "cat" to "Empaque y Logística", "desc" to "Rollo Film Stretch Industrial 18\"", "uom" to "ROLLO", "cost" to 14.20, "min" to 8.0, "stock" to 24.0)
        )
        demoProducts.forEach { p ->
            val ref = root.collection("products").document(p["id"] as String)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "companyId" to p["cid"]!!,
                        "sku" to p["sku"]!!,
                        "category" to p["cat"]!!,
                        "description" to p["desc"]!!,
                        "uom" to p["uom"]!!,
                        "ivaPercent" to 16,
                        "averageCostUsd" to p["cost"]!!,
                        "minStock" to p["min"]!!,
                        "currentStock" to p["stock"]!!,
                        "specs" to "Producto de demostración Kálpe",
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        val demoPrices = listOf(
            mapOf("id" to "demo_sp_1", "sku" to "KLP-Q001", "desc" to "Desinfectante Industrial Concentrado 20L", "sid" to "demo_sup_1", "sname" to "Distribuidora Químicos Norte Demo C.A.", "price" to 18.50, "uom" to "BIDÓN"),
            mapOf("id" to "demo_sp_2", "sku" to "KLP-H001", "desc" to "Bolsa de Basura Industrial 200L (Paq. x 10)", "sid" to "demo_sup_1", "sname" to "Distribuidora Químicos Norte Demo C.A.", "price" to 4.80, "uom" to "PAQ"),
            mapOf("id" to "demo_sp_3", "sku" to "KLP-E001", "desc" to "Guantes de Nitrilo Reforzado (Par)", "sid" to "demo_sup_2", "sname" to "Seguridad Industrial Kálpe Demo C.A.", "price" to 2.40, "uom" to "PAR"),
            mapOf("id" to "demo_sp_4", "sku" to "KLP-U001", "desc" to "Botas de Seguridad Punta de Acero", "sid" to "demo_sup_2", "sname" to "Seguridad Industrial Kálpe Demo C.A.", "price" to 32.00, "uom" to "PAR")
        )
        demoPrices.forEach { sp ->
            val ref = root.collection("supplier_prices").document(sp["id"] as String)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "productSku" to sp["sku"]!!,
                        "productDescription" to sp["desc"]!!,
                        "supplierId" to sp["sid"]!!,
                        "supplierName" to sp["sname"]!!,
                        "unitPriceUsd" to sp["price"]!!,
                        "includesIva" to false,
                        "presentation" to sp["uom"]!!,
                        "notes" to "Lista de ejemplo",
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        onStatus("Cargando clientes, personal y equipos de ejemplo...")
        val demoClients = listOf(
            mapOf("id" to "demo_cli_1", "cid" to compServiciosId, "name" to "Torre Corporativa Altamira (Demo)", "addr" to "Av. Francisco de Miranda, Caracas", "contact" to "Ana Morales", "phone" to "+58 412 0000201"),
            mapOf("id" to "demo_cli_2", "cid" to compServiciosId, "name" to "Planta Industrial Este (Demo)", "addr" to "Zona Industrial Este, Parcela 8", "contact" to "Pedro Salas", "phone" to "+58 414 0000202")
        )
        demoClients.forEach { cl ->
            val ref = root.collection("clients").document(cl["id"]!!)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "companyId" to cl["cid"]!!,
                        "name" to cl["name"]!!,
                        "address" to cl["addr"]!!,
                        "contactName" to cl["contact"]!!,
                        "contactPhone" to cl["phone"]!!,
                        "dotationSummary" to "Dotación mensual estándar",
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        val dotRef = root.collection("client_dotations").document("demo_dot_1")
        writer.add {
            it.set(
                dotRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to compServiciosId,
                    "clientId" to "demo_cli_1",
                    "clientName" to "Torre Corporativa Altamira (Demo)",
                    "productSku" to "KLP-Q001",
                    "productDescription" to "Desinfectante Industrial Concentrado 20L",
                    "monthlyQuantity" to 6.0,
                    "frequency" to "MENSUAL",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        val demoWorkers = listOf(
            mapOf("id" to "demo_wrk_1", "ced" to "V-00001001", "name" to "María Elena Rojas (Demo)", "role" to "Supervisora Operativa", "wc" to "Sede Central"),
            mapOf("id" to "demo_wrk_2", "ced" to "V-00001002", "name" to "José Gregorio Díaz (Demo)", "role" to "Operario Técnico", "wc" to "Planta Norte")
        )
        demoWorkers.forEach { w ->
            val ref = root.collection("workers").document(w["id"]!!)
            writer.add {
                it.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "companyId" to compServiciosId,
                        "companyName" to "Kálpe Demo Servicios C.A.",
                        "cedula" to w["ced"]!!,
                        "fullName" to w["name"]!!,
                        "role" to w["role"]!!,
                        "workCenter" to w["wc"]!!,
                        "status" to "ACTIVO",
                        "hireDate" to "2025-01-15",
                        "exitDate" to "",
                        "shirtSize" to "M",
                        "pantsSize" to "32",
                        "bootSize" to "40",
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        val machRef = root.collection("machinery_assets").document("demo_mach_1")
        writer.add {
            it.set(
                machRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to compServiciosId,
                    "code" to "KLP-PL-001",
                    "previousCode" to "",
                    "category" to "PULIDORA",
                    "description" to "Pulidora Industrial 17 Pulgadas (Demo)",
                    "model" to "K-1700",
                    "quantity" to 1.0,
                    "currentLocation" to "ALMACÉN PRINCIPAL",
                    "status" to "OPERATIVA",
                    "observations" to "Equipo demostrativo listo para asignación",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        val settingsRef = root.collection("settings").document("global")
        writer.add {
            it.set(
                settingsRef,
                mapOf(
                    "userId" to uid,
                    "bcvRate" to bcvRate.coerceAtLeast(1.0),
                    "activeCompanyId" to compServiciosId,
                    "seeded" to true,
                    "dataVersion" to DEMO_DATA_VERSION,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        writer.flush()

        return LoadSummary(
            companiesCount = demoCompanies.size,
            suppliersCount = demoSuppliers.size,
            productsCount = demoProducts.size,
            supplierPricesCount = demoPrices.size,
            clientsCount = demoClients.size,
            dotationsCount = 1,
            purchaseOrdersCount = 0,
            workersCount = demoWorkers.size,
            machineryCount = 1,
            maintenanceTasksCount = 0
        )
    }
}
