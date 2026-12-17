package com.example.data.seed

import android.content.Context
import com.example.data.model.EppCatalogData
import com.example.data.model.EppRecord
import com.example.data.model.EppRecordType
import com.example.data.model.EppWorkCenterCatalog
import com.example.data.model.MachineryCatalogData
import com.example.data.model.MachineryServiceConfig
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Loads the real corporate datasets (Proyección, Cotizador Puntual, Control EPP y Uniformes,
 * and Control de Inventario y Cronograma de Maquinarias) into Firestore strictly separated by companyId.
 */
object MansercaRealDataLoader {

    const val ARCHIVO1_DATA_VERSION = "archivo4_v23"
    const val BLANK_DATA_VERSION = "blank_v1"
    const val DEFAULT_BCV_RATE = 939.3233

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

    fun readSpotQuoteLot(context: Context): List<SpotLotSeedItem> {
        return runCatching {
            val raw = context.assets.open("manserca_archivo1.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(raw).optJSONArray("spotQuoteLot") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SpotLotSeedItem(
                            sku = o.optString("sku").trim(),
                            description = o.optString("description").trim(),
                            category = o.optString("category", "Químicos").trim(),
                            uom = o.optString("uom", "UND").trim(),
                            ivaPercent = o.optInt("ivaPercent", 16),
                            quantity = o.optDouble("quantity", 1.0),
                            observation = o.optString("observation").trim(),
                            supplierId = o.optString("supplierId").trim(),
                            unitBasePriceUsd = o.optDouble("unitBasePriceUsd", 0.0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun readArchivo3Bundle(context: Context): Pair<EppCatalogData, List<EppRecord>> {
        return runCatching {
            val raw = context.assets.open("manserca_epp_archivo3.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val root = JSONObject(raw)
            val catalogs = parseArchivo3CatalogsFromRoot(root)
            val history = parseArchivo3HistoryFromRoot(root)
            catalogs to history
        }.getOrElse { EppCatalogData() to emptyList() }
    }

    private fun parseArchivo3CatalogsFromRoot(root: JSONObject): EppCatalogData {
        val cat = root.optJSONObject("catalogs") ?: return EppCatalogData()
        fun readStrList(key: String): List<String> {
            val arr = cat.optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { arr.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        val wcArr = cat.optJSONArray("workCenters")
        val wcs = if (wcArr != null) {
            List(wcArr.length()) { i ->
                val o = wcArr.getJSONObject(i)
                EppWorkCenterCatalog(
                    name = o.optString("name").trim(),
                    frequency = o.optString("frequency", "Semestral").trim()
                )
            }.filter { it.name.isNotEmpty() }
        } else emptyList()
        return EppCatalogData(
            nextControlNumber = root.optInt("nextControlNumber", 2643),
            equipment = readStrList("equipment"),
            sizes = readStrList("sizes").ifEmpty { EppCatalogData().sizes },
            deliveryReasons = readStrList("deliveryReasons").ifEmpty { EppCatalogData().deliveryReasons },
            returnReasons = readStrList("returnReasons").ifEmpty { EppCatalogData().returnReasons },
            workCenters = wcs
        )
    }

    private fun parseArchivo3HistoryFromRoot(root: JSONObject): List<EppRecord> {
        val arr = root.optJSONArray("records") ?: return emptyList()
        val list = ArrayList<EppRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val typeCode = if (o.optString("t") == "R") EppRecordType.RETORNO.code else EppRecordType.ENTREGA.code
            list.add(
                EppRecord(
                    id = o.optString("id"),
                    companyId = o.optString("cid"),
                    controlNumber = o.optString("c"),
                    recordType = typeCode,
                    workerId = o.optString("wid"),
                    workerCedula = o.optString("ced"),
                    workerName = o.optString("wn"),
                    workerRole = o.optString("wr"),
                    workCenter = o.optString("wc"),
                    productId = "",
                    itemCode = o.optString("ic", "UN24"),
                    itemDescription = o.optString("desc"),
                    size = o.optString("sz", "U"),
                    quantity = o.optDouble("q", 1.0),
                    reason = o.optString("rs"),
                    notes = o.optString("nt"),
                    deliveredBy = "Seguridad y Salud",
                    recordDate = o.optString("d"),
                    createdAt = null
                )
            )
        }
        return list
    }

    fun readArchivo3Catalogs(context: Context): EppCatalogData {
        return runCatching {
            val raw = context.assets.open("manserca_epp_archivo3.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            parseArchivo3CatalogsFromRoot(JSONObject(raw))
        }.getOrDefault(EppCatalogData())
    }

    fun readArchivo3EppHistory(context: Context): List<EppRecord> {
        return runCatching {
            val raw = context.assets.open("manserca_epp_archivo3.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            parseArchivo3HistoryFromRoot(JSONObject(raw))
        }.getOrDefault(emptyList())
    }

    fun readArchivo4MachineryCatalog(context: Context): MachineryCatalogData {
        return runCatching {
            val raw = context.assets.open("manserca_machinery_archivo4.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val root = JSONObject(raw)
            fun readStrList(key: String): List<String> {
                val arr = root.optJSONArray(key) ?: return emptyList()
                return List(arr.length()) { arr.optString(it).trim() }.filter { it.isNotEmpty() }
            }
            val cfgArr = root.optJSONArray("serviceConfigs")
            val configs = if (cfgArr != null) {
                List(cfgArr.length()) { i ->
                    val o = cfgArr.getJSONObject(i)
                    MachineryServiceConfig(
                        location = o.optString("location").trim(),
                        included = o.optBoolean("included", false),
                        frequency = o.optString("frequency", "MENSUAL").trim(),
                        shiftV1 = o.optString("shiftV1", "MAÑANA").trim(),
                        techV1 = o.optString("techV1").trim(),
                        dayV1 = o.optInt("dayV1", 0),
                        shiftV2 = o.optString("shiftV2").trim(),
                        techV2 = o.optString("techV2").trim(),
                        dayV2 = o.optInt("dayV2", 0)
                    )
                }.filter { it.location.isNotEmpty() }
            } else emptyList()

            val defaults = MachineryCatalogData()
            MachineryCatalogData(
                activePeriod = root.optString("activePeriod", defaults.activePeriod),
                nextTransferNumber = root.optInt("nextTransferNumber", defaults.nextTransferNumber),
                nextReturnNumber = root.optInt("nextReturnNumber", defaults.nextReturnNumber),
                technicians = readStrList("technicians").ifEmpty { defaults.technicians },
                categories = readStrList("categories").ifEmpty { defaults.categories },
                locations = readStrList("locations"),
                outcomeOptions = readStrList("outcomeOptions").ifEmpty { defaults.outcomeOptions },
                serviceConfigs = configs
            )
        }.getOrDefault(MachineryCatalogData())
    }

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
     * Deletes all mutable ERP collections inside the given workspace root so old sample/mock
     * inventories, suppliers, clients, workers, machinery, and draft orders are completely wiped.
     */
    suspend fun wipeWorkspaceData(
        db: FirebaseFirestore,
        root: DocumentReference,
        onStatus: (String) -> Unit = {}
    ) {
        val deletableCollections = listOf(
            "products",
            "suppliers",
            "clients",
            "supplier_prices",
            "client_dotations",
            "purchase_requests",
            "workers",
            "machinery_assets",
            "maintenance_tasks",
            "special_services",
            "companies"
        )
        val writer = BatchWriter(db)
        for (col in deletableCollections) {
            onStatus("Limpiando $col...")
            val snap = runCatching { root.collection(col).get().await() }.getOrNull() ?: continue
            for (doc in snap.documents) {
                writer.add { it.delete(doc.reference) }
            }
        }
        // Also remove any pending unpaid sample vendor invoices
        val invoicesSnap = runCatching { root.collection("vendor_invoices").get().await() }.getOrNull()
        invoicesSnap?.documents?.forEach { doc ->
            val status = doc.getString("status").orEmpty()
            val paid = doc.getDouble("paidUsd") ?: 0.0
            if (status == "PENDIENTE" && paid == 0.0) {
                writer.add { it.delete(doc.reference) }
            }
        }
        writer.flush()
    }

    /**
     * Initializes a brand-new blank project (0 Manserca items, 0 mock data), optionally creating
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
        bcvRate: Double = DEFAULT_BCV_RATE
    ) {
        val ts = FieldValue.serverTimestamp()
        val batch = db.batch()

        // Preserve an existing company if this workspace is being healed rather than newly created.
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
            batch.set(
                compRef,
                mapOf(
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
            )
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
     * Wipes any old data in the workspace and loads the 100% real Archivo 1 dataset for
     * APT, MANSERCA, GRUPO MANSERCA, and CONSULVEN strictly separated by companyId.
     */
    suspend fun loadMansercaArchivo1(
        context: Context,
        db: FirebaseFirestore,
        root: DocumentReference,
        uid: String,
        wipeFirst: Boolean = true,
        onStatus: (String) -> Unit = {}
    ): LoadSummary {
        if (wipeFirst) {
            wipeWorkspaceData(db, root, onStatus)
        }

        onStatus("Leyendo catálogo maestro corporativo...")
        val jsonText = context.assets.open("manserca_archivo1.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val rootJson = JSONObject(jsonText)
        val bcvRate = rootJson.optDouble("bcvRate", DEFAULT_BCV_RATE)
        val ts = FieldValue.serverTimestamp()
        val writer = BatchWriter(db)

        // 1. Companies (4 real legal entities)
        onStatus("Cargando 4 empresas oficiales...")
        val companiesArr = rootJson.getJSONArray("companies")
        for (i in 0 until companiesArr.length()) {
            val c = companiesArr.getJSONObject(i)
            val docId = c.getString("id")
            val ref = root.collection("companies").document(docId)
            val data = mapOf(
                "userId" to uid,
                "name" to c.getString("name"),
                "shortName" to c.getString("shortName"),
                "rif" to c.getString("rif"),
                "fiscalAddress" to c.optString("fiscalAddress", ""),
                "withholdingAgent" to c.optBoolean("withholdingAgent", false),
                "withholdingPercent" to c.optInt("withholdingPercent", 0),
                "warehouseName" to c.optString("warehouseName", "Almacén Principal"),
                "prefixOc" to c.optString("prefixOc", "OC"),
                "prefixNe" to c.optString("prefixNe", "NE"),
                "nextNeNumber" to c.optInt("nextNeNumber", 1),
                "nextOcNumber" to c.optInt("nextOcNumber", 1),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 2. Suppliers (12 real suppliers)
        onStatus("Cargando 12 proveedores reales...")
        val suppliersArr = rootJson.getJSONArray("suppliers")
        for (i in 0 until suppliersArr.length()) {
            val s = suppliersArr.getJSONObject(i)
            val ref = root.collection("suppliers").document(s.getString("id"))
            val data = mapOf(
                "userId" to uid,
                "name" to s.getString("name"),
                "rif" to s.getString("rif"),
                "paymentTerms" to s.optString("paymentTerms", "Contado"),
                "pricesIncludeIva" to s.optBoolean("pricesIncludeIva", false),
                "minOrderUsd" to s.optDouble("minOrderUsd", 0.0),
                "logisticsMode" to s.optString("logisticsMode", "RETIRO_PROPIO"),
                "fixedFreightUsd" to s.optDouble("fixedFreightUsd", 0.0),
                "corridor" to s.optString("corridor", ""),
                "distanceKm" to s.optDouble("distanceKm", 0.0),
                "travelMinutes" to s.optInt("travelMinutes", 0),
                "phone" to s.optString("phone", ""),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 3. Products strictly separated per company
        onStatus("Cargando inventarios separados por empresa...")
        val productsArr = rootJson.getJSONArray("products")
        for (i in 0 until productsArr.length()) {
            val p = productsArr.getJSONObject(i)
            val ref = root.collection("products").document(p.getString("id"))
            val data = mapOf(
                "userId" to uid,
                "companyId" to p.getString("companyId"),
                "sku" to p.getString("sku"),
                "category" to p.optString("category", "General"),
                "description" to p.getString("description"),
                "uom" to p.optString("uom", "UND"),
                "ivaPercent" to p.optInt("ivaPercent", 16),
                "averageCostUsd" to p.optDouble("averageCostUsd", 0.0),
                "minStock" to p.optDouble("minStock", 0.0),
                "currentStock" to p.optDouble("currentStock", 0.0),
                "specs" to p.optString("specs", ""),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 4. Supplier Price Matrix (640 real quotes)
        onStatus("Cargando lista de precios de proveedores...")
        val spArr = rootJson.getJSONArray("supplierPrices")
        for (i in 0 until spArr.length()) {
            val sp = spArr.getJSONObject(i)
            val ref = root.collection("supplier_prices").document(sp.getString("id"))
            val data = mapOf(
                "userId" to uid,
                "productSku" to sp.getString("productSku"),
                "productDescription" to sp.optString("productDescription", ""),
                "supplierId" to sp.getString("supplierId"),
                "supplierName" to sp.getString("supplierName"),
                "unitPriceUsd" to sp.optDouble("unitPriceUsd", 0.0),
                "includesIva" to sp.optBoolean("includesIva", false),
                "presentation" to sp.optString("presentation", "UND"),
                "notes" to sp.optString("notes", ""),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 5. Client Sites strictly separated per company
        onStatus("Cargando clientes y sedes por empresa...")
        val clientsArr = rootJson.getJSONArray("clients")
        for (i in 0 until clientsArr.length()) {
            val cl = clientsArr.getJSONObject(i)
            val ref = root.collection("clients").document(cl.getString("id"))
            val data = mapOf(
                "userId" to uid,
                "companyId" to cl.getString("companyId"),
                "name" to cl.getString("name"),
                "address" to cl.optString("address", ""),
                "contactName" to cl.optString("contactName", ""),
                "contactPhone" to cl.optString("contactPhone", ""),
                "dotationSummary" to cl.optString("dotationSummary", ""),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 6. Client Dotations strictly separated per company
        onStatus("Cargando dotaciones MRP por cliente...")
        val dotArr = rootJson.getJSONArray("clientDotations")
        for (i in 0 until dotArr.length()) {
            val d = dotArr.getJSONObject(i)
            val ref = root.collection("client_dotations").document(d.getString("id"))
            val data = mapOf(
                "userId" to uid,
                "companyId" to d.getString("companyId"),
                "clientId" to d.getString("clientId"),
                "clientName" to d.getString("clientName"),
                "productSku" to d.getString("productSku"),
                "productDescription" to d.optString("productDescription", ""),
                "monthlyQuantity" to d.optDouble("monthlyQuantity", 1.0),
                "frequency" to d.optString("frequency", "MENSUAL"),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 7. Historical Purchase Orders (23 real OCs)
        onStatus("Cargando historial de 23 órdenes de compra...")
        val prArr = rootJson.getJSONArray("purchaseRequests")
        for (i in 0 until prArr.length()) {
            val pr = prArr.getJSONObject(i)
            val ref = root.collection("purchase_requests").document(pr.getString("id"))
            val itemsJson = pr.getJSONArray("items")
            val itemsList = buildLineItemsList(itemsJson)
            val data = mapOf(
                "userId" to uid,
                "companyId" to pr.getString("companyId"),
                "requestCode" to pr.getString("requestCode"),
                "title" to pr.getString("title"),
                "requesterName" to pr.optString("requesterName", "Almacén / Compras"),
                "supplierId" to pr.optString("supplierId", ""),
                "supplierName" to pr.optString("supplierName", ""),
                "urgency" to pr.optString("urgency", "MEDIA"),
                "status" to pr.optString("status", "APROBADA"),
                "justification" to pr.optString("justification", ""),
                "items" to itemsList,
                "subtotalUsd" to pr.optDouble("subtotalUsd", 0.0),
                "ivaUsd" to pr.optDouble("ivaUsd", 0.0),
                "withholdingUsd" to pr.optDouble("withholdingUsd", 0.0),
                "totalUsd" to pr.optDouble("totalUsd", 0.0),
                "aiRecommendation" to "",
                "aiRecommendedSupplier" to "",
                "aiDecisionScore" to 0,
                "approverNotes" to pr.optString("approverNotes", ""),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            writer.add { it.set(ref, data) }
        }

        // 8. Workers from Archivo 3 (585 real workers strictly separated per company)
        val workersArr = rootJson.optJSONArray("workers")
        val workersCount = workersArr?.length() ?: 0
        if (workersArr != null && workersCount > 0) {
            onStatus("Cargando $workersCount trabajadores reales (EPP y Uniformes)...")
            for (i in 0 until workersCount) {
                val w = workersArr.getJSONObject(i)
                val ref = root.collection("workers").document(w.getString("id"))
                val data = mapOf(
                    "userId" to uid,
                    "companyId" to w.getString("companyId"),
                    "companyName" to w.getString("companyName"),
                    "cedula" to w.getString("cedula"),
                    "fullName" to w.getString("fullName"),
                    "role" to w.optString("role", "OPERARIO DE MANTENIMIENTO"),
                    "workCenter" to w.optString("workCenter", ""),
                    "status" to w.optString("status", "ACTIVO"),
                    "hireDate" to w.optString("hireDate", ""),
                    "exitDate" to w.optString("exitDate", ""),
                    "shirtSize" to w.optString("shirtSize", "M"),
                    "pantsSize" to w.optString("pantsSize", "32"),
                    "bootSize" to w.optString("bootSize", "40"),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
                writer.add { it.set(ref, data) }
            }
        }

        // 9. Machinery Fleet from Archivo 4 (82 rows = 87 units assigned to comp_manserca)
        val machArr = rootJson.optJSONArray("machineryAssets")
        val machineryCount = machArr?.length() ?: 0
        if (machArr != null && machineryCount > 0) {
            onStatus("Cargando flota de $machineryCount registros de maquinarias...")
            for (i in 0 until machineryCount) {
                val m = machArr.getJSONObject(i)
                val ref = root.collection("machinery_assets").document(m.getString("id"))
                val data = mapOf(
                    "userId" to uid,
                    "companyId" to m.getString("companyId"),
                    "code" to m.getString("code"),
                    "previousCode" to m.optString("previousCode", ""),
                    "category" to m.optString("category", "OTROS"),
                    "description" to m.getString("description"),
                    "model" to m.optString("model", ""),
                    "quantity" to m.optDouble("quantity", 1.0),
                    "currentLocation" to m.optString("currentLocation", "ALMACEN MANSERCA"),
                    "status" to m.optString("status", "OPERATIVA"),
                    "observations" to m.optString("observations", ""),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
                writer.add { it.set(ref, data) }
            }
        }

        // 10. Historical Machinery TR/RT Movements (immutable ledger: create only if not already present)
        val movArr = rootJson.optJSONArray("machineryMovements")
        if (movArr != null && movArr.length() > 0) {
            onStatus("Sincronizando historial de notas TR/RT de maquinaria...")
            val existingMovIds = runCatching {
                root.collection("machinery_movements").get().await().documents.map { it.id }.toSet()
            }.getOrDefault(emptySet())
            for (i in 0 until movArr.length()) {
                val mv = movArr.getJSONObject(i)
                val docId = mv.getString("id")
                if (docId in existingMovIds) continue
                val ref = root.collection("machinery_movements").document(docId)
                val data = mapOf(
                    "userId" to uid,
                    "companyId" to mv.getString("companyId"),
                    "controlNumber" to mv.getString("controlNumber"),
                    "movementType" to mv.getString("movementType"),
                    "assetId" to mv.getString("assetId"),
                    "assetCode" to mv.getString("assetCode"),
                    "assetDescription" to mv.getString("assetDescription"),
                    "originLocation" to mv.getString("originLocation"),
                    "destinationLocation" to mv.getString("destinationLocation"),
                    "resultingStatus" to mv.optString("resultingStatus", "OPERATIVA"),
                    "transportName" to mv.optString("transportName", "Transporte Propio"),
                    "receiverName" to mv.getString("receiverName"),
                    "dispatcherName" to mv.optString("dispatcherName", "ING. RAYKEL LOPEZ"),
                    "reason" to mv.getString("reason"),
                    "notes" to mv.optString("notes", ""),
                    "createdAt" to ts
                )
                writer.add { it.set(ref, data) }
            }
        }

        // 11. Maintenance Schedule Tasks from Archivo 4 (34 scheduled visits assigned to comp_manserca)
        val tasksArr = rootJson.optJSONArray("maintenanceTasks")
        val maintenanceTasksCount = tasksArr?.length() ?: 0
        if (tasksArr != null && maintenanceTasksCount > 0) {
            onStatus("Cargando cronograma de $maintenanceTasksCount visitas preventivas...")
            for (i in 0 until maintenanceTasksCount) {
                val t = tasksArr.getJSONObject(i)
                val ref = root.collection("maintenance_tasks").document(t.getString("id"))
                val data = mapOf(
                    "userId" to uid,
                    "companyId" to t.getString("companyId"),
                    "assetId" to t.optString("assetId", ""),
                    "assetCode" to t.getString("assetCode"),
                    "assetDescription" to t.getString("assetDescription"),
                    "location" to t.getString("location"),
                    "technicianName" to t.getString("technicianName"),
                    "frequency" to t.optString("frequency", "MENSUAL"),
                    "shift" to t.optString("shift", "MAÑANA"),
                    "scheduledDate" to t.getString("scheduledDate"),
                    "status" to t.optString("status", "PENDIENTE"),
                    "notes" to t.optString("notes", ""),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
                writer.add { it.set(ref, data) }
            }
        }

        // 12. Global settings (BCV 939.3233, active company MANSERCA, dataVersion = archivo4_v23)
        onStatus("Finalizando sincronización del espacio corporativo...")
        val settingsRef = root.collection("settings").document("global")
        val existingSettings = runCatching { settingsRef.get().await() }.getOrNull()
        if (existingSettings?.exists() == true) {
            writer.add {
                it.update(
                    settingsRef,
                    mapOf(
                        "bcvRate" to bcvRate,
                        "activeCompanyId" to "comp_manserca",
                        "seeded" to true,
                        "dataVersion" to ARCHIVO1_DATA_VERSION,
                        "updatedAt" to ts
                    )
                )
            }
        } else {
            writer.add {
                it.set(
                    settingsRef,
                    mapOf(
                        "userId" to uid,
                        "bcvRate" to bcvRate,
                        "activeCompanyId" to "comp_manserca",
                        "seeded" to true,
                        "dataVersion" to ARCHIVO1_DATA_VERSION,
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
        }

        writer.flush()

        return LoadSummary(
            companiesCount = companiesArr.length(),
            suppliersCount = suppliersArr.length(),
            productsCount = productsArr.length(),
            supplierPricesCount = spArr.length(),
            clientsCount = clientsArr.length(),
            dotationsCount = dotArr.length(),
            purchaseOrdersCount = prArr.length(),
            workersCount = workersCount,
            machineryCount = machineryCount,
            maintenanceTasksCount = maintenanceTasksCount
        )
    }

    private fun buildLineItemsList(arr: JSONArray): List<Map<String, Any>> {
        val list = ArrayList<Map<String, Any>>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                mapOf(
                    "productId" to obj.optString("productId", ""),
                    "sku" to obj.optString("sku", ""),
                    "description" to obj.optString("description", ""),
                    "uom" to obj.optString("uom", "UND"),
                    "quantity" to obj.optDouble("quantity", 1.0),
                    "unitCostUsd" to obj.optDouble("unitCostUsd", 0.0)
                )
            )
        }
        return list
    }
}
